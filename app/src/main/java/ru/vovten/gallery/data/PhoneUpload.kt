package ru.vovten.gallery.data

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
import ru.vovten.gallery.ui.t
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * Uploading photos and videos from the phone to the server.
 *
 * How it works: we read MediaStore for the last months, compute sha256, ask the
 * server "which of these do you already have", and push the rest in 4 MB chunks
 * with resume (the server says how much it took, so a broken connection does not
 * restart a file).
 *
 * Why it began without WorkManager: that drags Room and kapt into the build,
 * while the first step of the feature was to check the scheme itself — "scan →
 * hash → chunks → done". The upload ran while the process was alive; closing the
 * app started it over, but whatever was already uploaded was recognised by hash
 * and skipped. Background work arrived once the scheme settled, see
 * [PhoneUploadWorker].
 */
object PhoneUpload {
    // A 2 MB chunk, not 8: on home Wi-Fi eight-megabyte bodies regularly broke
    // mid-way (the server saw "got less than Content-Length") and every break
    // cost a whole file. Short chunks survive to the end.
    private const val PART = 2 * 1024 * 1024

    /** The "bad" file list was built by this build; when it changes — clean up. */
    private const val BAD_RESET = "1.13.4"
    private const val WORK = "phone-upload"
    private const val WORK_PERIODIC = "phone-upload-periodic"

    /** Batch size: fingerprints → check → upload, so the counter moves at once. */
    private const val BATCH = 40

    /** How many files we start per run: the phone must not get hot for hours. */
    private const val PER_RUN = 400

    /** "Everything on the phone" — ten years with a margin. */
    const val ALL_DAYS = 3650
    private val CT = "application/octet-stream".toMediaType()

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
        /** Where we upload on the server — so the person sees an address, not just a counter. */
        val folder: String = "",
        /** Where we read from right now: DCIM/Camera and the like. */
        val from: String = "",
        /** How many files are hopeless: unreadable from the phone. */
        val skipped: Int = 0,
        /** How many bytes of the current file are already on the server and how big it is overall. */
        val currentPart: Long = 0,
        val currentSize: Long = 0,
        /** What failed: the file and the reason. The person must see it and be able to copy it. */
        val errors: List<String> = emptyList(),
        /** The last line is about a problem, it must be shown prominently. */
        val problem: Boolean = false,
    )

    private data class Item(
        val uri: Uri,
        val name: String,
        val size: Long,
        /** Epoch seconds; 0 means unknown (the server takes EXIF or mtime). */
        val taken: Double,
        val path: String,
    )

    private var running = false
    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status

    fun isRunning(): Boolean = running

    /**
     * Someone else signed in while the upload belonged to the previous person.
     *
     * The task used to keep running and put the phone's photos into the folder of
     * whoever signed in: foreign photos in a foreign folder. Now the upload goes
     * off together with the tick, and only the new user can enable it again.
     */
    fun onAccountChanged(context: Context) {
        val app = context.applicationContext
        val owner = Settings.phoneOwner(app)
        if (owner.isBlank()) return
        if (owner == Settings.username(app)) return
        disable(app)
        _status.value =
            _status.value.copy(
                running = false,
                current = "",
                problem = false,
                message =
                    t(
                        "Выгрузка выключена: вошли другим пользователем",
                        "Upload switched off: another user signed in",
                    ),
            )
    }

    /** Does the upload owner differ from the current user? */
    private fun ownerChanged(context: Context): Boolean {
        val owner = Settings.phoneOwner(context)
        return owner.isNotBlank() && owner != Settings.username(context)
    }

    /** Switch the upload off because the user changed. */
    private fun stopForOwner(context: Context) {
        _status.value =
            _status.value.copy(
                running = false,
                current = "",
                problem = false,
                message =
                    t(
                        "Выгрузка выключена: вошли другим пользователем",
                        "Upload switched off: another user signed in",
                    ),
            )
        disable(context)
    }

    /** Are we still wanted? A stop must break the work at any step. */
    private suspend fun alive(): Boolean = currentCoroutineContext().isActive

    /**
     * Queue the upload in WorkManager.
     *
     * WorkManager and not a screen coroutine: the person locks the phone and puts
     * it in a pocket, while there are hundreds of files. The task survives both
     * backgrounding and a process restart; tapping again does not start a second
     * copy.
     */
    fun start(
        context: Context,
        days: Int = ALL_DAYS,
        delayMinutes: Long = 0,
    ) {
        val app = context.applicationContext
        PhoneUploadWorker.ensureChannel(app)
        val builder =
            OneTimeWorkRequestBuilder<PhoneUploadWorker>()
                .setInputData(workDataOf(PhoneUploadWorker.KEY_DAYS to days))
                // Unmetered networks only: phone photos must not eat mobile traffic.
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build(),
                )
        val req =
            (
                if (delayMinutes > 0) {
                    builder.setInitialDelay(delayMinutes, TimeUnit.MINUTES)
                } else {
                    builder
                }
            ).build()
        // On some firmware WorkManager throws right here (no initialisation,
        // background work forbidden). We must not crash the screen — write to the status.
        try {
            workManager(app).enqueueUniqueWork(WORK, ExistingWorkPolicy.KEEP, req)
        } catch (e: Exception) {
            CrashLog.save(app, Thread.currentThread(), e)
            _status.value =
                _status.value.copy(
                    running = false,
                    message =
                        t("Не удалось запустить: ", "Could not start: ") +
                            (e.message ?: e.javaClass.simpleName),
                )
        }
    }

    /**
     * WorkManager, initialised when needed.
     *
     * The automatic androidx.startup initialiser is switched off in the manifest
     * (two initialisations of the same singleton are a race), so here is the only
     * place that brings WorkManager up: normally [GalleryApp]'s configuration is
     * used, and if the platform refused we try the stock defaults.
     */
    private fun workManager(context: Context): WorkManager {
        val app = context.applicationContext
        return try {
            WorkManager.getInstance(app)
        } catch (e: IllegalStateException) {
            val cfg =
                (app as? Configuration.Provider)?.workManagerConfiguration
                    ?: Configuration.Builder().build()
            runCatching { WorkManager.initialize(app, cfg) }
            WorkManager.getInstance(app)
        }
    }

    /** Work is left — the worker queues the next run by itself. */
    @Volatile
    var hasMore: Boolean = false
        private set

    /**
     * Enable the upload: from now on, until it is switched off, the phone quietly
     * hands its photos and videos to the server. A periodic task picks up new
     * shots every 2 hours, the first run starts immediately.
     */
    fun enable(context: Context) {
        val app = context.applicationContext
        Settings.setPhoneSyncOn(app, true)
        // Remember whose upload this is: switching the account turns the upload
        // off instead of carrying it into another person's folder.
        Settings.setPhoneOwner(app, Settings.username(app))
        schedule(app)
        start(app, ALL_DAYS)
    }

    /** Disable: cancel both the current work and the periodic check. */
    fun disable(context: Context) {
        val app = context.applicationContext
        Settings.setPhoneSyncOn(app, false)
        Settings.setPhoneOwner(app, "")
        try {
            workManager(app).cancelUniqueWork(WORK_PERIODIC)
        } catch (e: Exception) {
            // the cancel failed — no problem, the periodic task sees the flag itself
        }
        cancel(app)
    }

    /** Periodic check for new shots: on Wi-Fi and with a live battery. */
    fun schedule(context: Context) {
        val app = context.applicationContext
        PhoneUploadWorker.ensureChannel(app)
        // Every two hours, not six: new photos must leave the same day, not
        // "someday". The media store observer catches fresh files immediately;
        // this task is a safety net for when the process was killed.
        val req =
            PeriodicWorkRequestBuilder<PhoneUploadWorker>(2, TimeUnit.HOURS)
                // Without a window: "everything from the phone" mode, not "last three months".
                .setInputData(workDataOf(PhoneUploadWorker.KEY_DAYS to ALL_DAYS))
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.UNMETERED)
                        .setRequiresBatteryNotLow(true)
                        .build(),
                )
                .build()
        try {
            workManager(app).enqueueUniquePeriodicWork(
                WORK_PERIODIC,
                ExistingPeriodicWorkPolicy.UPDATE,
                req,
            )
        } catch (e: Exception) {
            CrashLog.save(app, Thread.currentThread(), e)
        }
    }

    /** Stop: both the queued task and the current work. */
    fun cancel(context: Context) {
        try {
            workManager(context.applicationContext).cancelUniqueWork(WORK)
        } catch (e: Exception) {
            // the cancel failed — we still show "stopped"
        }
        _status.value =
            _status.value.copy(
                running = false,
                current = "",
                message = t("Остановлено", "Stopped"),
            )
    }

    /** How much is taken and whether it is allowed — for the settings screen. */
    suspend fun refreshState(context: Context): UploadState? =
        try {
            val st = ApiFactory.api(context).uploadState()
            _status.value =
                _status.value.copy(
                    enabled = st.enabled,
                    used = st.used,
                    quota = st.quota,
                    folder = st.folder,
                )
            st
        } catch (e: Exception) {
            null
        }

    /**
     * Here we go. [days] is the depth of the archive: the first run takes 3
     * months, "everything" takes 3650 (beyond that it is just the whole feed —
     * nothing is older than ten years).
     *
     * The work itself. Called from [PhoneUploadWorker]; kept apart from the queue
     * so it can be run in a test without bringing WorkManager up.
     */
    suspend fun execute(
        context: Context,
        days: Int,
    ) {
        if (running) return
        running = true
        _status.value = Status(running = true, message = t("Смотрю, что есть", "Scanning"))
        try {
            run(context, days)
        } catch (e: OwnerChanged) {
            // The user changed in the middle of the work — switch the whole upload off.
            running = false
            stopForOwner(context)
            return
        } catch (e: NetworkGone) {
            // When the network comes back we come back too. The files are not marked, we start with them.
            val dns =
                e.why.contains("resolve", true) ||
                    e.why.contains("host", true)
            _status.value =
                _status.value.copy(
                    running = false,
                    problem = true,
                    message =
                        if (dns) {
                            t(
                                "Сервер не находится по имени (DNS): %s. Проверю снова через 3 минуты",
                                "Cannot resolve the server name (DNS): %s. Will retry in 3 minutes",
                            ).format(e.why)
                        } else {
                            t(
                                "Нет связи с сервером: %s. Продолжу, когда сеть вернётся",
                                "No connection to the server: %s. Will continue when it returns",
                            ).format(e.why)
                        },
                )
            running = false
            try {
                ApiFactory.api(context).clientLog(
                    ClientLogRequest("phone upload: сеть пропала — " + e.why),
                )
            } catch (ignored: Exception) {
            }
            if (Settings.phoneSyncOn(context)) start(context, days, delayMinutes = 3)
            return
        } catch (e: Exception) {
            _status.value =
                _status.value.copy(
                    running = false,
                    message = e.message ?: t("Не получилось", "Failed"),
                )
            running = false
            return
        }
        running = false
        _status.value = _status.value.copy(running = false)
    }

    /** The failure reason in one line: an HTTP code or the exception text. */
    private fun reason(e: Exception?): String =
        when {
            e == null -> t("нет ответа", "no answer")
            e is UploadFail -> "HTTP ${e.code}" + if (e.body.isBlank()) "" else ": " + e.body.take(200)
            e is retrofit2.HttpException -> "HTTP ${e.code()}"
            e.message.isNullOrBlank() -> e.javaClass.simpleName
            else -> e.message!!
        }

    private suspend fun run(
        context: Context,
        days: Int,
    ) {
        if (!Settings.phoneSyncOn(context)) {
            // The person cleared the tick while the task was already queued — exit quietly.
            _status.value = _status.value.copy(running = false)
            return
        }
        // The upload belongs to whoever enabled it. If the account changed, not a
        // single file may travel into a foreign folder.
        if (ownerChanged(context)) {
            stopForOwner(context)
            return
        }
        // In the background the process may have started again — there is no token
        // in memory. We sign in with the saved credentials, or the upload dies on 401.
        GalleryRepository(context).ensureAuth()?.let { err ->
            _status.value =
                _status.value.copy(
                    running = false,
                    problem = true,
                    message = t("Не удалось войти: %s", "Cannot sign in: %s").format(err),
                )
            return
        }
        val api = ApiFactory.api(context)
        // A single retry: the server may have been busy scanning — no reason to give up.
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
            _status.value =
                _status.value.copy(
                    running = false,
                    problem = true,
                    message =
                        t("Сервер не ответил (%s)", "Server did not answer (%s)")
                            .format(reason(last)),
                )
            return
        }
        val state = st
        if (!state.enabled) {
            _status.value =
                _status.value.copy(
                    enabled = false,
                    running = false,
                    problem = true,
                    message = t("Администратор не разрешил загрузку", "Upload is not allowed by admin"),
                )
            return
        }
        if (!wifiOk(context)) {
            _status.value =
                _status.value.copy(
                    running = false,
                    message =
                        t(
                            "Жду Wi-Fi, чтобы не жечь мобильный трафик",
                            "Waiting for Wi-Fi to save mobile data",
                        ),
                )
            return
        }
        val cr = context.contentResolver
        // Hopeless files are dropped right away: otherwise every run starts with
        // them and the counter stands at zero.
        // The "bad" list was built by the previous build. If it was wrong (network,
        // chunk size), these files would otherwise never be tried again.
        val ver = BAD_RESET
        if (Settings.phoneBadVer(context) != ver) {
            Settings.setPhoneBad(context, emptySet())
            Settings.setPhoneBadVer(context, ver)
        }
        val bad = Settings.phoneBad(context)
        // Small files first: the person sees that things are moving instead of
        // staring at zeros while a half-gigabyte video uploads.
        val dirs = Settings.phoneDirs(context)
        if (dirs.isEmpty()) {
            _status.value =
                _status.value.copy(
                    running = false,
                    problem = true,
                    total = 0,
                    done = 0,
                    message =
                        t(
                            "Не выбраны каталоги для выгрузки",
                            "No folders selected for upload",
                        ),
                )
            return
        }
        val scanned = scan(context, days, dirs).sortedBy { it.size }
        val items = scanned.filter { badKey(it) !in bad }
        _status.value = _status.value.copy(skipped = scanned.size - items.size)
        _status.value =
            _status.value.copy(
                enabled = true,
                total = items.size,
                bytesTotal = items.sumOf { it.size },
                used = state.used,
                quota = state.quota,
                message = t("Считаю отпечатки", "Hashing"),
            )

        // We work in batches: fingerprints → "what do you already have" → upload.
        // So the counter moves from the first files, not after a thousand of them.
        val known = HashSet<String>()
        var errs = emptyList<String>()
        var bytesDone = 0L
        var started = 0
        hasMore = false
        // Why it failed — by reason, not one number: without it "47 failed" can
        // only be cured by guessing.
        val why = LinkedHashMap<String, Int>()
        var index = 0
        for (batch in items.chunked(BATCH)) {
            if (!alive()) return
            val hashed = ArrayList<Pair<Item, String>>(batch.size)
            for (item in batch) {
                if (!alive()) return
                if (ownerChanged(context)) throw OwnerChanged()
                index++
                _status.value =
                    _status.value.copy(
                        current = item.name,
                        from = item.path,
                        message =
                            t("Отпечаток %d из %d", "Hash %d of %d")
                                .format(index, items.size),
                    )
                try {
                    hashed.add(item to sha256(cr, item.uri))
                } catch (e: kotlinx.coroutines.CancellationException) {
                    // Stopped — that is not a file failure and must not land in the errors.
                    throw e
                } catch (e: Exception) {
                    _status.value = _status.value.copy(failed = _status.value.failed + 1)
                    val key = describe(e)
                    why[key] = (why[key] ?: 0) + 1
                }
            }
            if (hashed.isEmpty()) continue
            try {
                known.addAll(
                    api.uploadCheck(
                        UploadCheckRequest(hashed.map { it.second }),
                    ).known,
                )
            } catch (e: Exception) {
                // Could not ask — no big deal: begin itself says "exists".
            }
            _status.value = _status.value.copy(known = known.size)
            for ((item, hash) in hashed) {
                if (!alive()) return
                if (ownerChanged(context)) throw OwnerChanged()
                if (known.contains(hash)) {
                    bytesDone += item.size
                    _status.value =
                        _status.value.copy(
                            done = _status.value.done + 1,
                            bytesDone = bytesDone,
                            current = item.name,
                            from = item.path,
                            message = t("Уже на сервере", "Already on the server"),
                        )
                    continue
                }
                if (started >= PER_RUN) {
                    // The rest next run: the phone must not get hot.
                    hasMore = true
                    break
                }
                started++
                _status.value =
                    _status.value.copy(
                        current = item.name,
                        from = item.path,
                        currentPart = 0,
                        currentSize = item.size,
                        message = t("Загружаю", "Uploading"),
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
                            // The network blinked (DNS, a break): a couple of retries
                            // are cheaper than stopping the whole upload over one file.
                            if (!isNetwork(e) || attempt >= 2) throw e
                            attempt++
                            _status.value =
                                _status.value.copy(
                                    message =
                                        t(
                                            "Нет связи, повтор %d из 2",
                                            "No connection, retry %d of 2",
                                        ).format(attempt),
                                )
                            delay(3000L * attempt)
                        }
                    }
                    bad.remove(badKey(item))
                    bytesDone += item.size
                    _status.value =
                        _status.value.copy(
                            done = _status.value.done + 1,
                            bytesDone = bytesDone,
                            used = if (sent > 0) sent else _status.value.used,
                        )
                } catch (e: OwnerChanged) {
                    // The user changed — we switch the upload off, the file is not to blame.
                    throw e
                } catch (e: kotlinx.coroutines.CancellationException) {
                    // Stopped — that is not a file failure and must not land in the errors.
                    throw e
                } catch (e: Exception) {
                    // No network — we do not mark the file unreadable and do not
                    // count it as a failure: a single lost DNS used to write thirty
                    // photos in a row into "bad", and they were never tried again.
                    if (isNetwork(e)) throw NetworkGone(describe(e))
                    // The link breaks on chunks — the file is not to blame: pause and
                    // retry later, otherwise one bad Wi-Fi day wrote everything that
                    // had not left yet into "bad".
                    if (e is BrokenLink) throw NetworkGone(describe(e))
                    _status.value = _status.value.copy(failed = _status.value.failed + 1)
                    val key = describe(e)
                    why[key] = (why[key] ?: 0) + 1
                    // Only genuine file defects go into "bad": no access, the file is
                    // shorter than declared, the server did not accept the format or
                    // the size. Everything else is retried next time.
                    val code =
                        when {
                            e is retrofit2.HttpException -> e.code()
                            e is UploadFail -> e.code
                            else -> 0
                        }
                    val defect =
                        e is SecurityException ||
                            e is java.io.FileNotFoundException || e is FileBroken ||
                            code == 413 || code == 415
                    if (defect) bad.add(badKey(item))
                    errs =
                        (errs + (item.path.trimEnd('/') + "/" + item.name + " — " + key))
                            .takeLast(30)
                    _status.value = _status.value.copy(errors = errs)
                }
            }
            if (hasMore) break
        }
        val s = _status.value
        val top =
            why.entries.sortedByDescending { it.value }.take(3)
                .joinToString("; ") { (r, n) -> "$n × $r" }
        _status.value =
            s.copy(
                running = false,
                current = "",
                problem = s.failed > 0,
                message =
                    when {
                        s.failed > 0 -> t("Ошибка: %d. %s", "Error: %d. %s").format(s.failed, top)
                        hasMore -> t("Продолжу позже", "Will continue later")
                        else -> t("Всё с телефона уже на сервере", "Everything is on the server")
                    },
            )
        Settings.setPhoneBad(context, bad)
        // A report for every run — even a successful one: otherwise "the upload is
        // not moving" turns into guesswork. The device is at the person's place, the
        // log is needed right here.
        val text =
            buildString {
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

    /** The "this file" key for the unreadable list: uri plus size. */
    private fun badKey(item: Item): String = item.uri.toString() + ":" + item.size

    /** The failure reason in one line, without a stack trace. */
    private fun describe(e: Exception): String {
        if (e is UploadFail) {
            return "HTTP ${e.code}" + if (e.body.isBlank()) "" else " " + e.body.take(160)
        }
        if (e is retrofit2.HttpException) {
            val body =
                try {
                    e.response()?.errorBody()?.string()?.take(160) ?: ""
                } catch (x: Exception) {
                    ""
                }
            return "HTTP ${e.code()}" + if (body.isBlank()) "" else " " + body
        }
        val m = e.message ?: ""
        return if (m.isBlank()) e.javaClass.simpleName else m.take(160)
    }

    /** One file: begin → chunks → done. Returns the "taken" from the server (0 — unknown). */
    private suspend fun sendOne(
        api: GalleryApi,
        cr: ContentResolver,
        item: Item,
        hash: String,
        context: Context,
    ): Long {
        var last: Exception? = null
        // A file broken mid-way starts from zero instead of being stitched by
        // offsets: any mistake in the offset arithmetic produces "the file got
        // corrupted in transit", and debugging that on a phone is impossible.
        for (attempt in 0 until 2) {
            val begin =
                api.uploadBegin(
                    UploadBeginRequest(
                        name = item.name,
                        size = item.size,
                        hash = hash,
                        taken = if (item.taken > 0) item.taken else null,
                    ),
                )
            if (begin.exists) return 0
            val id = begin.id ?: throw IOException("сервер не дал номер загрузки")
            try {
                return sendParts(api, cr, item, id, context)
            } catch (e: kotlinx.coroutines.CancellationException) {
                try {
                    api.uploadAbort(UploadDoneRequest(id))
                } catch (ignored: Exception) {
                }
                throw e
            } catch (e: Exception) {
                // An unfinished session is closed right away: otherwise it hangs in
                // the database and occupies space with chunks.
                try {
                    api.uploadAbort(UploadDoneRequest(id))
                } catch (ignored: Exception) {
                }
                // The network disappeared or the server refused on the merits
                // (rights, quota, format) — restarting from zero is pointless, go up:
                // there is a pause or a clear reason on screen. We only retry "broken".
                if (e is OwnerChanged) throw e
                if (isNetwork(e) || (e is UploadFail && e.code != 400)) throw e
                last = e
                delay(700L)
            }
        }
        throw last ?: IOException("не удалось загрузить файл")
    }

    /**
     * Chunks of one file with resume from the break point.
     *
     * When a chunk is not fully accepted the server cuts the tail and returns the
     * honest `received` in the body — that is the point to continue from. So a
     * broken connection costs one short chunk, not a whole file: we reopen the
     * stream, seek to `received` and carry on.
     */
    private suspend fun sendParts(
        api: GalleryApi,
        cr: ContentResolver,
        item: Item,
        id: String,
        context: Context,
    ): Long {
        var position = 0L
        var stalls = 0
        val buf = ByteArray(PART)
        while (position < item.size) {
            val ins =
                cr.openInputStream(item.uri)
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
                    // The file is shorter than the gallery said: that is about the
                    // file, not the link — retrying is pointless.
                    if (read == 0) throw FileBroken("файл короче, чем показала галерея")
                    // We compare with the buffer size, not with "how much we wanted":
                    // for a file smaller than a chunk read == want, and the whole
                    // buffer used to go into the body — the server answered "the
                    // chunk goes past the size".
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
                        // The server answer is read once and straight into text:
                        // otherwise the screen keeps a bare "HTTP 400" with no reason.
                        val got: Long?
                        if (e is retrofit2.HttpException) {
                            val body = bodyOfOnce(e)
                            got = receivedIn(body)
                            // The server refused on the merits (rights, quota, chunk
                            // size) — there is nothing to resume, show the reason.
                            if (got == null) throw UploadFail(e.code(), body)
                        } else {
                            got = null
                        }
                        // The link broke on a chunk. The server said how much it
                        // holds — continue from there, not from zero.
                        val next = if (got != null && got in position..(position + read)) got else position
                        if (next == position) stalls++ else stalls = 0
                        if (isNetwork(e) && stalls > 2) throw e
                        if (stalls > 25) throw BrokenLink("связь рвётся на каждом куске")
                        position = next
                        reopen = true
                        delay(400L)
                    }
                    _status.value =
                        _status.value.copy(
                            currentPart = position,
                            currentSize = item.size,
                        )
                }
            }
        }
        val done = api.uploadDone(UploadDoneRequest(id))
        return done.used
    }

    /** Seek the stream to an offset: the file is reopened after a break. */
    private fun skipTo(
        stream: java.io.InputStream,
        offset: Long,
    ) {
        if (offset <= 0L) return
        if (stream is java.io.FileInputStream) {
            try {
                stream.channel.position(offset)
                return
            } catch (ignored: Exception) {
                // Seeking through the channel failed — get there by reading.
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

    /** The response body is read once — after that we carry it as text. */
    private class UploadFail(val code: Int, val body: String) :
        IOException("HTTP $code" + if (body.isBlank()) "" else " " + body.take(200))

    private fun bodyOfOnce(e: retrofit2.HttpException): String =
        try {
            e.response()?.errorBody()?.string() ?: ""
        } catch (x: Exception) {
            ""
        }

    /** How many bytes the server has already taken — from the body of a 400/409. */
    private fun receivedIn(body: String): Long? {
        if (body.isBlank()) return null
        return try {
            com.google.gson.JsonParser.parseString(body).asJsonObject
                .get("received")?.asLong
        } catch (x: Exception) {
            null
        }
    }

    /** The link is gone: the file is not to blame, just wait for the network. */
    private class NetworkGone(val why: String) : IOException(why)

    /** The file itself is to blame: shorter than declared or unreadable. */
    private class FileBroken(why: String) : IOException(why)

    /** Signed in as another user: the upload must switch off, not change folders. */
    private class OwnerChanged : IOException("вошли другим пользователем")

    /** The link breaks so badly that resume does not help — pause, not file damage. */
    private class BrokenLink(why: String) : IOException(why)

    /** An error cured by waiting for the network, not by the file's fate. */
    private fun isNetwork(e: Throwable?): Boolean {
        var c: Throwable? = e
        var depth = 0
        while (c != null && depth < 6) {
            if (c is java.net.UnknownHostException ||
                c is java.net.ConnectException ||
                c is java.net.NoRouteToHostException ||
                c is java.net.SocketTimeoutException
            ) {
                return true
            }
            c = c.cause
            depth++
        }
        return false
    }

    private fun sha256(
        cr: ContentResolver,
        uri: Uri,
    ): String {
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
     * How many photos and videos will travel: (photos, videos). A counter only,
     * no names — that is enough for the "found N photos and M videos" dialog and
     * it is fast.
     */
    fun countMedia(
        context: Context,
        days: Int,
    ): Pair<Int, Int> {
        val since = (System.currentTimeMillis() - days * 86400_000L) / 1000
        val sel =
            MediaStore.MediaColumns.DATE_ADDED + " >= ? AND " +
                MediaStore.MediaColumns.SIZE + " > 0"

        fun count(base: Uri): Int =
            try {
                context.contentResolver.query(
                    base,
                    arrayOf(MediaStore.MediaColumns._ID),
                    sel,
                    arrayOf(since.toString()),
                    null,
                )?.use { it.count } ?: 0
            } catch (e: Exception) {
                0
            }
        return count(MediaStore.Images.Media.EXTERNAL_CONTENT_URI) to
            count(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
    }

    /** Only the folders the person picked: no initiative of our own. */
    private fun scan(
        context: Context,
        days: Int,
        dirs: Set<String>,
    ): List<Item> {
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
        out: MutableList<Item>,
    ) {
        val relCol =
            if (Build.VERSION.SDK_INT >= 29) {
                MediaStore.MediaColumns.RELATIVE_PATH
            } else {
                MediaStore.MediaColumns.DATA
            }
        val cols =
            arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.DATE_ADDED,
                MediaStore.MediaColumns.DATE_TAKEN,
                relCol,
            )
        val sel =
            MediaStore.MediaColumns.DATE_ADDED + " >= ? AND " +
                MediaStore.MediaColumns.SIZE + " > 0"
        try {
            context.contentResolver.query(
                base,
                cols,
                sel,
                arrayOf(since.toString()),
                MediaStore.MediaColumns.DATE_ADDED + " ASC",
            )?.use { c ->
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
                    // "DCIM/Camera" is chosen — take only it; "DCIM" is chosen —
                    // take the subfolders too.
                    val dir = rel.trimEnd('/')
                    if (!dirs.any { dir == it || dir.startsWith("$it/") }) continue
                    val taken = c.getLong(iTak)
                    val sec =
                        when {
                            taken > 0 -> taken / 1000.0
                            else -> c.getLong(iAdd).toDouble()
                        }
                    // The server decides "photo or video" by the extension, so a file
                    // without one is useless to us: it would land in the wrong folder.
                    if (!name.contains(".")) continue
                    out.add(Item(ContentUris.withAppendedId(base, id), name, size, sec, rel))
                }
            }
        } catch (e: Exception) {
            // No permission or the provider complained — we simply found nothing.
        }
    }

    /**
     * Are we on a "real" network (Wi-Fi or cable) rather than mobile data?
     *
     * `activeNetwork`/`getNetworkCapabilities` appeared only in API 23, while the
     * app still runs on Android 5/6: there the old `activeNetworkInfo` is the only
     * way to ask, and calling the new API unconditionally would crash with
     * NoSuchMethodError.
     */
    private fun wifiOk(context: Context): Boolean {
        val cm =
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        }
        @Suppress("DEPRECATION")
        val info = cm.activeNetworkInfo ?: return false
        @Suppress("DEPRECATION")
        return info.type == ConnectivityManager.TYPE_WIFI || info.type == ConnectivityManager.TYPE_ETHERNET
    }
}
