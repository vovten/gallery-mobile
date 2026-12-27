package ru.volk.gallerymobile.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.work.Configuration
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import ru.volk.gallerymobile.ui.t
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * Загрузка фото и видео с телефона на сервер.
 *
 * Как работает: читаем MediaStore за последние месяцы, считаем sha256, спрашиваем
 * сервер «что из этого у тебя уже есть», остальное льём кусками по 4 МБ с докачкой
 * (сервер отвечает, сколько принял, — обрыв сети не начинает файл заново).
 *
 * Почему без WorkManager: он тянет Room и kapt в сборку, а первый шаг фичи —
 * проверить саму схему «скан → хеш → куски → done». Пока процесс жив, заливка идёт;
 * закрыл приложение — начнётся заново, но уже залитое сервер узнает по хешу
 * и пропустит. Фоновую работу добавим, когда схема устоится.
 */
object PhoneUpload {

    // Кусок 2 МБ, а не 8: на домашнем Wi-Fi восьмимегабайтные тела регулярно
    // обрывались на середине (сервер видел «got меньше Content-Length»),
    // и каждый обрыв стоил целого файла. Короткие куски доживают до конца.
    private const val PART = 2 * 1024 * 1024

    /** Список «плохих» файлов собирался этой сборкой; при смене — чистим. */
    private const val BAD_RESET = "1.13.4"
    private const val CHECK_BATCH = 200
    private const val WORK = "phone-upload"
    private const val WORK_PERIODIC = "phone-upload-periodic"

    /** Размер пачки: отпечатки → проверка → заливка, чтобы счётчик шёл сразу. */
    private const val BATCH = 40

    /** Сколько файлов начинаем за один заход: телефон не должен греться часами. */
    private const val PER_RUN = 400

    /** «Всё, что есть на телефоне» — десять лет с запасом. */
    const val ALL_DAYS = 3650
    private val CT = "application/octet-stream".toMediaType()

    /** Где не ищем: чужие мессенджеры и скриншоты — это не «фото с телефона». */
    private val SKIP = listOf(
        "telegram", "whatsapp", "screenshots", "viber", "instagram",
        "android/data", ".thumbnails", "download/"
    )

    data class Status(
        val running: Boolean = false,
        val enabled: Boolean = false,
        val known: Int = 0,
        val total: Int = 0,
        val done: Int = 0,
        val failed: Int = 0,
        val bytesTotal: Long = 0,
        val bytesDone: Long = 0,
        val current: String = "",
        val message: String = "",
        val used: Long = 0,
        val quota: Long = 0,
        /** Куда льём на сервере — чтобы человек видел адрес, а не только счётчик. */
        val folder: String = "",
        /** Откуда берём сейчас: DCIM/Camera и подобное. */
        val from: String = "",
        /** Сколько файлов трогать бесполезно: не читаются с телефона. */
        val skipped: Int = 0,
        /** Сколько байт текущего файла уже на сервере и каков он целиком. */
        val currentPart: Long = 0,
        val currentSize: Long = 0,
        /** Что не вышло: файл и причина. Человек должен увидеть и скопировать. */
        val errors: List<String> = emptyList(),
        /** Последняя строка — про проблему, её надо показать заметно. */
        val problem: Boolean = false
    )

    private data class Item(
        val uri: Uri,
        val name: String,
        val size: Long,
        /** Секунды эпохи; 0 — неизвестно (сервер возьмёт EXIF или mtime). */
        val taken: Double,
        val path: String
    )

    private var running = false
    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status

    fun isRunning(): Boolean = running

    /**
     * Вошли другим пользователем, а выгрузка была включена прошлым.
     *
     * Раньше задача продолжала работать и складывала снимки телефона в папку
     * того, кто вошёл: чужие фото в чужом каталоге. Теперь выгрузка гаснет
     * вместе с галочкой, а включить её может только новый пользователь сам.
     */
    fun onAccountChanged(context: Context) {
        val app = context.applicationContext
        val owner = Settings.phoneOwner(app)
        if (owner.isBlank()) return
        if (owner == Settings.username(app)) return
        disable(app)
        _status.value = _status.value.copy(
            running = false, current = "", problem = false,
            message = t("Выгрузка выключена: вошли другим пользователем",
                        "Upload switched off: another user signed in")
        )
    }

    /** Хозяин выгрузки не совпадает с текущим пользователем? */
    private fun ownerChanged(context: Context): Boolean {
        val owner = Settings.phoneOwner(context)
        return owner.isNotBlank() && owner != Settings.username(context)
    }

    /** Погасить выгрузку из-за смены пользователя. */
    private fun stopForOwner(context: Context) {
        _status.value = _status.value.copy(
            running = false, current = "", problem = false,
            message = t("Выгрузка выключена: вошли другим пользователем",
                        "Upload switched off: another user signed in")
        )
        disable(context)
    }

    /** Мы ещё нужны? Остановка должна прекращать работу на любом шаге. */
    private suspend fun alive(): Boolean = currentCoroutineContext().isActive

    /**
     * Поставить заливку в очередь WorkManager.
     *
     * Именно WorkManager, а не корутина экрана: человек блокирует телефон и
     * убирает его в карман, а файлов сотни. Задача переживёт и сворачивание,
     * и перезапуск процесса; повторное нажатие не запускает вторую копию.
     */
    fun start(context: Context, days: Int = ALL_DAYS, delayMinutes: Long = 0) {
        val app = context.applicationContext
        PhoneUploadWorker.ensureChannel(app)
        val builder = OneTimeWorkRequestBuilder<PhoneUploadWorker>()
            .setInputData(workDataOf(PhoneUploadWorker.KEY_DAYS to days))
            // Только безлимитная сеть: фото с телефона не должны съедать трафик.
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build()
            )
        val req = (if (delayMinutes > 0) {
            builder.setInitialDelay(delayMinutes, TimeUnit.MINUTES)
        } else {
            builder
        }).build()
        // WorkManager на некоторых прошивках падает прямо здесь (нет инициализации,
        // запрет фоновой работы). Ронять из-за этого экран нельзя — пишем в статус.
        try {
            workManager(app).enqueueUniqueWork(WORK, ExistingWorkPolicy.KEEP, req)
        } catch (e: Exception) {
            CrashLog.save(app, Thread.currentThread(), e)
            _status.value = _status.value.copy(
                running = false,
                message = t("Не удалось запустить: ", "Could not start: ") +
                    (e.message ?: e.javaClass.simpleName)
            )
        }
    }

    /**
     * WorkManager, инициализированный при необходимости.
     *
     * Обычно он поднимается сам через androidx.startup, но на части прошивок
     * инициализатор не срабатывает, и `getInstance` бросает IllegalStateException.
     * Тогда поднимаем вручную тем же способом, что и штатный инициализатор.
     */
    private fun workManager(context: Context): WorkManager {
        val app = context.applicationContext
        return try {
            WorkManager.getInstance(app)
        } catch (e: IllegalStateException) {
            runCatching { WorkManager.initialize(app, Configuration.Builder().build()) }
            WorkManager.getInstance(app)
        }
    }

    /** Осталось что выгружать — воркер поставит следующий заход сам. */
    @Volatile
    var hasMore: Boolean = false
        private set

    /**
     * Включить выгрузку: с этого момента и до выключения телефон потихоньку
     * отдаёт серверу свои фото и видео. Периодическая задача раз в 2 часа
     * подхватывает новые снимки, первый заход стартует сразу.
     */
    fun enable(context: Context) {
        val app = context.applicationContext
        Settings.setPhoneSyncOn(app, true)
        // Запоминаем, чья это выгрузка: сменили аккаунт — выгрузка гаснет,
        // а не уезжает в каталог другого человека.
        Settings.setPhoneOwner(app, Settings.username(app))
        schedule(app)
        start(app, ALL_DAYS)
    }

    /** Выключить: снять и текущую работу, и периодическую проверку. */
    fun disable(context: Context) {
        val app = context.applicationContext
        Settings.setPhoneSyncOn(app, false)
        Settings.setPhoneOwner(app, "")
        try {
            workManager(app).cancelUniqueWork(WORK_PERIODIC)
        } catch (e: Exception) {
            // отменить не вышло — не беда, периодическая задача сама увидит флаг
        }
        cancel(app)
    }

    /** Периодическая проверка новых снимков: по Wi-Fi и при живом аккумуляторе. */
    fun schedule(context: Context) {
        val app = context.applicationContext
        PhoneUploadWorker.ensureChannel(app)
        // Раз в два часа, а не в шесть: новые снимки должны уезжать в тот же
        // день, а не «когда-нибудь». Наблюдатель за медиатекой ловит свежие
        // файлы сразу, эта задача — страховка на случай, если процесс убили.
        val req = PeriodicWorkRequestBuilder<PhoneUploadWorker>(2, TimeUnit.HOURS)
            // Без окна: режим «всё с телефона», а не «последние три месяца».
            .setInputData(workDataOf(PhoneUploadWorker.KEY_DAYS to ALL_DAYS))
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.UNMETERED)
                    .setRequiresBatteryNotLow(true)
                    .build()
            )
            .build()
        try {
            workManager(app).enqueueUniquePeriodicWork(
                WORK_PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, req
            )
        } catch (e: Exception) {
            CrashLog.save(app, Thread.currentThread(), e)
        }
    }

    /** Остановить: и задачу в очереди, и текущую работу. */
    fun cancel(context: Context) {
        try {
            workManager(context.applicationContext).cancelUniqueWork(WORK)
        } catch (e: Exception) {
            // отменить не вышло — всё равно показываем «остановлено»
        }
        _status.value = _status.value.copy(
            running = false, current = "",
            message = t("Остановлено", "Stopped")
        )
    }

    /** Сколько занято и разрешено ли — для экрана настроек. */
    suspend fun refreshState(context: Context): UploadState? = try {
        val st = ApiFactory.api(context).uploadState()
        _status.value = _status.value.copy(
            enabled = st.enabled, used = st.used, quota = st.quota, folder = st.folder
        )
        st
    } catch (e: Exception) {
        null
    }

    /**
     * Поехали. [days] — глубина архива: первый запуск берёт 3 месяца,
     * «всё» — 3650 (дальше просто вся лента, старее десяти лет не бывает).
     */
    /**
     * Сама работа. Вызывается из [PhoneUploadWorker]; отдельно от очереди —
     * чтобы её можно было прогнать в тесте, не поднимая WorkManager.
     */
    suspend fun execute(context: Context, days: Int) {
        if (running) return
        running = true
        _status.value = Status(running = true, message = t("Смотрю, что есть", "Scanning"))
        try {
            run(context, days)
        } catch (e: OwnerChanged) {
            // Пользователь сменился посреди работы — гасим выгрузку целиком.
            running = false
            stopForOwner(context)
            return
        } catch (e: NetworkGone) {
            // Сеть вернётся — вернёмся и мы. Файлы не помечены, начнём с них же.
            val dns = e.why.contains("resolve", true) ||
                e.why.contains("host", true)
            _status.value = _status.value.copy(
                running = false, problem = true,
                message = if (dns) t(
                    "Сервер не находится по имени (DNS): %s. Проверю снова через 3 минуты",
                    "Cannot resolve the server name (DNS): %s. Will retry in 3 minutes"
                ).format(e.why) else t(
                    "Нет связи с сервером: %s. Продолжу, когда сеть вернётся",
                    "No connection to the server: %s. Will continue when it returns"
                ).format(e.why)
            )
            running = false
            try {
                ApiFactory.api(context).clientLog(
                    ClientLogRequest("phone upload: сеть пропала — " + e.why)
                )
            } catch (ignored: Exception) {
            }
            if (Settings.phoneSyncOn(context)) start(context, days, delayMinutes = 3)
            return
        } catch (e: Exception) {
            _status.value = _status.value.copy(
                running = false,
                message = e.message ?: t("Не получилось", "Failed")
            )
            running = false
            return
        }
        running = false
        _status.value = _status.value.copy(running = false)
    }

    /** Причина сбоя одной строкой: код HTTP или текст исключения. */
    private fun reason(e: Exception?): String = when {
        e == null -> t("нет ответа", "no answer")
        e is UploadFail -> "HTTP ${e.code}" + if (e.body.isBlank()) "" else ": " + e.body.take(200)
        e is retrofit2.HttpException -> "HTTP ${e.code()}"
        e.message.isNullOrBlank() -> e.javaClass.simpleName
        else -> e.message!!
    }

    private suspend fun run(context: Context, days: Int) {
        if (!Settings.phoneSyncOn(context)) {
            // Человек выключил галочку, а задача уже была в очереди — тихо выходим.
            _status.value = _status.value.copy(running = false)
            return
        }
        // Выгрузка принадлежит тому, кто её включил. Если аккаунт сменился —
        // ни один файл не должен уехать в чужой каталог.
        if (ownerChanged(context)) {
            stopForOwner(context)
            return
        }
        // В фоне процесс мог подняться заново — токена в памяти нет.
        // Входим по сохранённым данным, иначе выгрузка умирает на 401.
        GalleryRepository(context).ensureAuth()?.let { err ->
            _status.value = _status.value.copy(
                running = false, problem = true,
                message = t("Не удалось войти: %s", "Cannot sign in: %s").format(err)
            )
            return
        }
        val api = ApiFactory.api(context)
        // Один повтор: сервер мог быть занят сканом — это не повод сдаваться.
        var st: UploadState? = null
        var last: Exception? = null
        for (attempt in 0 until 2) {
            try {
                st = api.uploadState()
                break
            } catch (e: Exception) {
                last = e
                if (attempt == 0) delay(1500)
            }
        }
        if (st == null) {
            last?.let { CrashLog.save(context, Thread.currentThread(), it) }
            _status.value = _status.value.copy(
                running = false, problem = true,
                message = t("Сервер не ответил (%s)", "Server did not answer (%s)")
                    .format(reason(last))
            )
            return
        }
        val state = st
        if (!state.enabled) {
            _status.value = _status.value.copy(
                enabled = false, running = false, problem = true,
                message = t("Администратор не разрешил загрузку", "Upload is not allowed by admin")
            )
            return
        }
        if (!wifiOk(context)) {
            _status.value = _status.value.copy(
                running = false,
                message = t("Жду Wi-Fi, чтобы не жечь мобильный трафик",
                    "Waiting for Wi-Fi to save mobile data")
            )
            return
        }
        val cr = context.contentResolver
        // Заведомо нечитаемые файлы выкидываем сразу: иначе каждый заход
        // начинается с них и счётчик стоит на нуле.
        // Список «плохих» файлов собран прошлой сборкой. Если она ошибалась
        // (сеть, размер куска), эти файлы иначе не попробуются уже никогда.
        val ver = BAD_RESET
        if (Settings.phoneBadVer(context) != ver) {
            Settings.setPhoneBad(context, emptySet())
            Settings.setPhoneBadVer(context, ver)
        }
        val bad = Settings.phoneBad(context)
        // Сначала мелочь: человек видит, что дело пошло, а не ждёт полугиговое
        // видео, глядя на нули.
        val dirs = Settings.phoneDirs(context)
        if (dirs.isEmpty()) {
            _status.value = _status.value.copy(
                running = false, problem = true, total = 0, done = 0,
                message = t("Не выбраны каталоги для выгрузки",
                            "No folders selected for upload")
            )
            return
        }
        val scanned = scan(context, days, dirs).sortedBy { it.size }
        val items = scanned.filter { badKey(it) !in bad }
        _status.value = _status.value.copy(skipped = scanned.size - items.size)
        _status.value = _status.value.copy(
            enabled = true,
            total = items.size,
            bytesTotal = items.sumOf { it.size },
            used = state.used,
            quota = state.quota,
            message = t("Считаю отпечатки", "Hashing")
        )

        // Работаем пачками: отпечатки → «что уже есть» → заливка. Так счётчик
        // двигается с первых файлов, а не после того, как переберём тысячу.
        val known = HashSet<String>()
        var errs = emptyList<String>()
        var bytesDone = 0L
        var started = 0
        hasMore = false
        // Почему не вышло — по причинам, а не одним числом: без этого
        // «не вышло 47» лечится только гаданием.
        val why = LinkedHashMap<String, Int>()
        var index = 0
        for (batch in items.chunked(BATCH)) {
            if (!alive()) return
            val hashed = ArrayList<Pair<Item, String>>(batch.size)
            for (item in batch) {
                if (!alive()) return
                if (ownerChanged(context)) throw OwnerChanged()
                index++
                _status.value = _status.value.copy(
                    current = item.name,
                    from = item.path,
                    message = t("Отпечаток %d из %d", "Hash %d of %d")
                        .format(index, items.size)
                )
                try {
                    hashed.add(item to sha256(cr, item.uri))
                } catch (e: kotlinx.coroutines.CancellationException) {
                    // Остановили — это не сбой файла, и в ошибки он попадать не должен.
                    throw e
                } catch (e: Exception) {
                    _status.value = _status.value.copy(failed = _status.value.failed + 1)
                    val key = describe(e)
                    why[key] = (why[key] ?: 0) + 1
                }
            }
            if (hashed.isEmpty()) continue
            try {
                known.addAll(api.uploadCheck(
                    UploadCheckRequest(hashed.map { it.second })
                ).known)
            } catch (e: Exception) {
                // Не смогли спросить — не страшно: begin сам скажет «exists».
            }
            _status.value = _status.value.copy(known = known.size)
            for ((item, hash) in hashed) {
                if (!alive()) return
                if (ownerChanged(context)) throw OwnerChanged()
                if (known.contains(hash)) {
                    bytesDone += item.size
                    _status.value = _status.value.copy(
                        done = _status.value.done + 1,
                        bytesDone = bytesDone,
                        current = item.name,
                        from = item.path,
                        message = t("Уже на сервере", "Already on the server")
                    )
                    continue
                }
                if (started >= PER_RUN) {
                    // Остальное — следующим заходом: телефон не должен греться.
                    hasMore = true
                    break
                }
                started++
                _status.value = _status.value.copy(
                    current = item.name, from = item.path,
                    currentPart = 0, currentSize = item.size,
                    message = t("Загружаю", "Uploading")
                )
                try {
                    var sent = 0L
                    var attempt = 0
                    while (true) {
                        try {
                            sent = sendOne(api, cr, item, hash, context)
                            break
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            // Сеть моргнула (DNS, обрыв): пара повторов дешевле,
                            // чем остановка всей выгрузки из-за одного файла.
                            if (!isNetwork(e) || attempt >= 2) throw e
                            attempt++
                            _status.value = _status.value.copy(
                                message = t("Нет связи, повтор %d из 2",
                                            "No connection, retry %d of 2").format(attempt)
                            )
                            delay(3000L * attempt)
                        }
                    }
                    bad.remove(badKey(item))
                    bytesDone += item.size
                    _status.value = _status.value.copy(
                        done = _status.value.done + 1,
                        bytesDone = bytesDone,
                        used = if (sent > 0) sent else _status.value.used
                    )
                } catch (e: OwnerChanged) {
                    // Сменился пользователь — выгрузку гасим, файл не виноват.
                    throw e
                } catch (e: kotlinx.coroutines.CancellationException) {
                    // Остановили — это не сбой файла, и в ошибки он попадать не должен.
                    throw e
                } catch (e: Exception) {
                    // Нет сети — не помечаем файл нечитаемым и не считаем сбоем:
                    // раньше один пропавший DNS записывал в «плохие» тридцать
                    // снимков подряд, и они больше никогда не пробовались.
                    if (isNetwork(e)) throw NetworkGone(describe(e))
                    // Связь рвётся на кусках — файл тут не виноват: пауза и
                    // повтор позже, иначе один плохой Wi-Fi день записывал
                    // в «плохие» всё, что не успело уехать.
                    if (e is BrokenLink) throw NetworkGone(describe(e))
                    _status.value = _status.value.copy(failed = _status.value.failed + 1)
                    val key = describe(e)
                    why[key] = (why[key] ?: 0) + 1
                    // В «плохие» пишем только настоящие дефекты файла: нет
                    // доступа, файл короче заявленного, сервер не принял
                    // формат или размер. Всё остальное — повторим в следующий раз.
                    val code = when {
                        e is retrofit2.HttpException -> e.code()
                        e is UploadFail -> e.code
                        else -> 0
                    }
                    val defect = e is SecurityException ||
                        e is java.io.FileNotFoundException || e is FileBroken ||
                        code == 413 || code == 415
                    if (defect) bad.add(badKey(item))
                    errs = (errs + (item.path.trimEnd('/') + "/" + item.name + " — " + key))
                        .takeLast(30)
                    _status.value = _status.value.copy(errors = errs)
                }
            }
            if (hasMore) break
        }
        val s = _status.value
        val top = why.entries.sortedByDescending { it.value }.take(3)
            .joinToString("; ") { (r, n) -> "$n × $r" }
        _status.value = s.copy(
            running = false,
            current = "",
            problem = s.failed > 0,
            message = when {
                s.failed > 0 -> t("Ошибка: %d. %s", "Error: %d. %s").format(s.failed, top)
                hasMore -> t("Продолжу позже", "Will continue later")
                else -> t("Всё с телефона уже на сервере", "Everything is on the server")
            }
        )
        Settings.setPhoneBad(context, bad)
        // Отчёт о каждом заходе — даже удачном: иначе «загрузка не идёт»
        // превращается в гадание. Устройство у человека, лог нужен здесь.
        val text = buildString {
            append("phone upload run: days=").append(days)
            append(" total=").append(s.total)
            append(" done=").append(s.done)
            append(" failed=").append(s.failed)
            append(" known=").append(known.size)
            append(" more=").append(hasMore).append('\n')
            for ((r, n) in why) append(n).append(" × ").append(r).append('\n')
        }
        try {
            ApiFactory.api(context).clientLog(ClientLogRequest(text))
        } catch (e: Exception) {
            CrashLog.save(context, Thread.currentThread(), e)
        }
    }

    /** Ключ «этот файл» для списка нечитаемых: uri + размер. */
    private fun badKey(item: Item): String = item.uri.toString() + ":" + item.size

    /** Причина сбоя одной строкой, без стектрейса. */
    private fun describe(e: Exception): String {
        if (e is UploadFail) {
            return "HTTP ${e.code}" + if (e.body.isBlank()) "" else " " + e.body.take(160)
        }
        if (e is retrofit2.HttpException) {
            val body = try {
                e.response()?.errorBody()?.string()?.take(160) ?: ""
            } catch (x: Exception) {
                ""
            }
            return "HTTP ${e.code()}" + if (body.isBlank()) "" else " " + body
        }
        val m = e.message ?: ""
        return if (m.isBlank()) e.javaClass.simpleName else m.take(160)
    }

    /** Один файл: begin → куски → done. Возвращает «занято» с сервера (0 — не знаю). */
    private suspend fun sendOne(
        api: GalleryApi,
        cr: ContentResolver,
        item: Item,
        hash: String,
        context: Context
    ): Long {
        var last: Exception? = null
        // Файл, порвавшийся на середине, начинаем заново с нуля, а не подклеиваем
        // по смещениям: любая ошибка в арифметике смещений даёт «файл побился
        // при передаче», а разбираться в этом на телефоне невозможно.
        for (attempt in 0 until 2) {
            val begin = api.uploadBegin(
                UploadBeginRequest(
                    name = item.name,
                    size = item.size,
                    hash = hash,
                    taken = if (item.taken > 0) item.taken else null
                )
            )
            if (begin.exists) return 0
            val id = begin.id ?: throw IOException("сервер не дал номер загрузки")
            try {
                return sendParts(api, cr, item, id, context)
            } catch (e: kotlinx.coroutines.CancellationException) {
                try { api.uploadAbort(UploadDoneRequest(id)) } catch (ignored: Exception) {}
                throw e
            } catch (e: Exception) {
                // Недоделанную сессию закрываем сразу: иначе она висит в базе
                // и занимает место кусками.
                try { api.uploadAbort(UploadDoneRequest(id)) } catch (ignored: Exception) {}
                // Сеть пропала или сервер отказал по существу (права, квота,
                // формат) — повторять с нуля бессмысленно, наверх: там пауза
                // или понятная причина на экране. Повторяем только «побился».
                if (e is OwnerChanged) throw e
                if (isNetwork(e) || (e is UploadFail && e.code != 400)) throw e
                last = e
                delay(700L)
            }
        }
        throw last ?: IOException("не удалось загрузить файл")
    }

    /**
     * Куски одного файла с догрузкой с места обрыва.
     *
     * Сервер при недопринятом куске отрезает хвост и отдаёт в теле ответа
     * честное `received` — это и есть точка, с которой можно продолжать.
     * Поэтому обрыв связи стоит не целого файла, а одного короткого куска:
     * переоткрываем поток, мотаем до `received` и едем дальше.
     */
    private suspend fun sendParts(
        api: GalleryApi,
        cr: ContentResolver,
        item: Item,
        id: String,
        context: Context
    ): Long {
        var position = 0L
        var stalls = 0
        val buf = ByteArray(PART)
        while (position < item.size) {
            val ins = cr.openInputStream(item.uri)
                ?: throw java.io.FileNotFoundException("нет доступа к файлу")
            var reopen = false
            ins.use { stream ->
                skipTo(stream, position)
                while (position < item.size && !reopen) {
                    if (!alive()) throw IOException("остановлено")
                    if (ownerChanged(context)) throw OwnerChanged()
                    val want = min(PART.toLong(), item.size - position).toInt()
                    var read = 0
                    while (read < want) {
                        val n = stream.read(buf, read, want - read)
                        if (n <= 0) break
                        read += n
                    }
                    // Файл короче, чем сказала галерея: это уже про файл,
                    // а не про связь — повторять бессмысленно.
                    if (read == 0) throw FileBroken("файл короче, чем показала галерея")
                    // Сравниваем с размером буфера, а не с «сколько хотели»:
                    // у файла меньше куска read == want, и раньше в тело уезжал
                    // весь буфер — сервер отвечал «кусок вылезает за размер».
                    val bytes = if (read == buf.size) buf else buf.copyOf(read)
                    try {
                        val reply = api.uploadPart(id, position, bytes.toRequestBody(CT))
                        if (reply.received !in position..(position + read)) {
                            throw BrokenLink("сервер сбил смещение")
                        }
                        position = reply.received
                        stalls = 0
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // Ответ сервера читаем один раз и сразу в текст: иначе
                        // на экране останется голый «HTTP 400» без причины.
                        val got: Long?
                        if (e is retrofit2.HttpException) {
                            val body = bodyOfOnce(e)
                            got = receivedIn(body)
                            // Сервер отказал по существу (права, квота, размер
                            // куска) — догружать нечего, показываем причину.
                            if (got == null) throw UploadFail(e.code(), body)
                        } else {
                            got = null
                        }
                        // Связь порвалась на куске. Сервер сказал, сколько у него
                        // лежит — продолжаем оттуда, а не с нуля.
                        val next = if (got != null && got in position..(position + read)) got else position
                        if (next == position) stalls++ else stalls = 0
                        if (isNetwork(e) && stalls > 2) throw e
                        if (stalls > 25) throw BrokenLink("связь рвётся на каждом куске")
                        position = next
                        reopen = true
                        delay(400L)
                    }
                    _status.value = _status.value.copy(
                        currentPart = position,
                        currentSize = item.size
                    )
                }
            }
        }
        val done = api.uploadDone(UploadDoneRequest(id))
        return done.used
    }

    /** Перемотать поток на смещение: файл открывается заново после обрыва. */
    private fun skipTo(stream: java.io.InputStream, offset: Long) {
        if (offset <= 0L) return
        if (stream is java.io.FileInputStream) {
            try {
                stream.channel.position(offset)
                return
            } catch (ignored: Exception) {
                // Не вышло через канал — домотаем чтением.
            }
        }
        val junk = ByteArray(1 shl 16)
        var pos = 0L
        while (pos < offset) {
            val n = stream.read(junk, 0, min(junk.size.toLong(), offset - pos).toInt())
            if (n <= 0) throw FileBroken("файл короче, чем показала галерея")
            pos += n
        }
    }

    /** Тело ответа читается один раз — дальше несём его текстом. */
    private class UploadFail(val code: Int, val body: String) :
        IOException("HTTP $code" + if (body.isBlank()) "" else " " + body.take(200))

    private fun bodyOfOnce(e: retrofit2.HttpException): String = try {
        e.response()?.errorBody()?.string() ?: ""
    } catch (x: Exception) {
        ""
    }

    /** Сколько байт сервер уже принял — из тела ответа 400/409. */
    private fun receivedIn(body: String): Long? {
        if (body.isBlank()) return null
        return try {
            com.google.gson.JsonParser.parseString(body).asJsonObject
                .get("received")?.asLong
        } catch (x: Exception) {
            null
        }
    }

    /** Связь пропала: файл тут не виноват, надо просто подождать сеть. */
    private class NetworkGone(val why: String) : IOException(why)

    /** Файл сам виноват: короче заявленного или недоступен. */
    private class FileBroken(why: String) : IOException(why)

    /** Вошли другим пользователем: выгрузка должна погаснуть, а не сменить каталог. */
    private class OwnerChanged : IOException("вошли другим пользователем")

    /** Связь рвётся так, что и догрузка не помогает — пауза, а не порча файла. */
    private class BrokenLink(why: String) : IOException(why)

    /** Ошибка, которая лечится ожиданием сети, а не судьбой файла. */
    private fun isNetwork(e: Throwable?): Boolean {
        var c: Throwable? = e
        var depth = 0
        while (c != null && depth < 6) {
            if (c is java.net.UnknownHostException ||
                c is java.net.ConnectException ||
                c is java.net.NoRouteToHostException ||
                c is java.net.SocketTimeoutException
            ) return true
            c = c.cause
            depth++
        }
        return false
    }

    private fun sha256(cr: ContentResolver, uri: Uri): String {
        val md = MessageDigest.getInstance("SHA-256")
        val ins = cr.openInputStream(uri) ?: throw IOException("нет доступа к файлу")
        ins.use {
            val buf = ByteArray(1 shl 16)
            while (true) {
                val n = it.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        val d = md.digest()
        val sb = StringBuilder(d.size * 2)
        for (b in d) sb.append("%02x".format(b.toInt() and 0xff))
        return sb.toString()
    }

    /**
     * Сколько снимков и видео уедет: (фото, видео). Только счётчик, без имён —
     * для окна «нашёл N фото и M видео» этого достаточно и это быстро.
     */
    fun countMedia(context: Context, days: Int): Pair<Int, Int> {
        val since = (System.currentTimeMillis() - days * 86400_000L) / 1000
        val sel = MediaStore.MediaColumns.DATE_ADDED + " >= ? AND " +
            MediaStore.MediaColumns.SIZE + " > 0"
        fun count(base: Uri): Int = try {
            context.contentResolver.query(
                base, arrayOf(MediaStore.MediaColumns._ID), sel,
                arrayOf(since.toString()), null
            )?.use { it.count } ?: 0
        } catch (e: Exception) {
            0
        }
        return count(MediaStore.Images.Media.EXTERNAL_CONTENT_URI) to
            count(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
    }

    /** Только выбранные человеком каталоги: никакой самодеятельности. */
    private fun scan(context: Context, days: Int, dirs: Set<String>): List<Item> {
        val since = (System.currentTimeMillis() - days * 86400_000L) / 1000
        val out = ArrayList<Item>()
        collect(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, since, dirs, out)
        collect(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, since, dirs, out)
        return out.sortedBy { it.taken }
    }

    private fun collect(
        context: Context,
        base: Uri,
        since: Long,
        dirs: Set<String>,
        out: MutableList<Item>
    ) {
        val relCol = if (Build.VERSION.SDK_INT >= 29) {
            MediaStore.MediaColumns.RELATIVE_PATH
        } else {
            MediaStore.MediaColumns.DATA
        }
        val cols = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.DATE_TAKEN,
            relCol
        )
        val sel = MediaStore.MediaColumns.DATE_ADDED + " >= ? AND " +
            MediaStore.MediaColumns.SIZE + " > 0"
        try {
            context.contentResolver.query(base, cols, sel, arrayOf(since.toString()),
                MediaStore.MediaColumns.DATE_ADDED + " ASC")?.use { c ->
                val iId = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val iName = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val iSize = c.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val iAdd = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                val iTak = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_TAKEN)
                val iPath = c.getColumnIndex(relCol)
                while (c.moveToNext()) {
                    val id = c.getLong(iId)
                    val name = c.getString(iName) ?: continue
                    val size = c.getLong(iSize)
                    val rel = if (iPath >= 0) (c.getString(iPath) ?: "") else ""
                    // Выбрано «DCIM/Camera» — берём только его; выбрано «DCIM» —
                    // берём и вложенные.
                    val dir = rel.trimEnd('/')
                    if (!dirs.any { dir == it || dir.startsWith("$it/") }) continue
                    val taken = c.getLong(iTak)
                    val sec = when {
                        taken > 0 -> taken / 1000.0
                        else -> c.getLong(iAdd).toDouble()
                    }
                    // Сервер решает «фото или видео» по расширению, поэтому файл
                    // без него нам не нужен: он всё равно ляжет не в ту папку.
                    if (!name.contains(".")) continue
                    out.add(Item(ContentUris.withAppendedId(base, id), name, size, sec, rel))
                }
            }
        } catch (e: Exception) {
            // Нет разрешения или провайдер ругнулся — просто ничего не нашли.
        }
    }

    private fun wifiOk(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }
}
