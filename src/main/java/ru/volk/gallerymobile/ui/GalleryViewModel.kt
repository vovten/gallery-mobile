package ru.volk.gallerymobile.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.volk.gallerymobile.data.AdminSettingsRequest
import ru.volk.gallerymobile.data.Album
import ru.volk.gallerymobile.data.AskInfo
import ru.volk.gallerymobile.data.ApiFactory
import ru.volk.gallerymobile.data.Folder
import ru.volk.gallerymobile.data.EventAcceptResponse
import ru.volk.gallerymobile.data.EventChip
import ru.volk.gallerymobile.data.GalleryRepository
import ru.volk.gallerymobile.data.LoginResponse
import ru.volk.gallerymobile.data.MemoryYear
import ru.volk.gallerymobile.data.MonthEntry
import ru.volk.gallerymobile.data.Photo
import ru.volk.gallerymobile.data.PhotoNote
import ru.volk.gallerymobile.data.ShareResponse
import ru.volk.gallerymobile.data.YearEntry
import ru.volk.gallerymobile.data.VAlbum
import java.util.TimeZone

/** Пункты воронки, которые админ включает поштучно ("all" — старшая галочка).
 *  "hidden" сюда не входит: «всё» скрытые не включает, это отдельная опт-ин галочка. */
private val FUNNEL_SUB = listOf("photo", "video", "fav", "notes")

data class UiState(
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val photos: List<Photo> = emptyList(),
    val total: Int = 0,
    val query: String = "",
    /**
     * Точная выборка по месту: `?place=` на сервере (`place_fold = fold(place)`).
     *
     * Отдельно от [query], потому что текстовый поиск подмешивает смысловые
     * совпадения из других городов: тап по «Санкт-Петербург» в просмотре
     * показывал питерские фото с подписями про Петербург, но не все подряд.
     */
    val place: String = "",
    val sort: String = "taken_desc",
    /**
     * "" — всё, "photo" — только снимки, "video" — только видео,
     * "fav" — избранное, "hidden" — скрытые (только у админа).
     */
    val kind: String = "",
    val dir: String = "",
    val year: Int? = null,
    val month: Int? = null,
    /**
     * «В этот день»: MM-DD. Отдельно от года — это одно и то же число
     * в разных годах, поэтому у него свой параметр и своя крошка.
     */
    val day: String = "",
    /** Виртуальный альбом: null — обычная лента, иначе только его файлы. */
    val album: Long? = null,
    val albumTitle: String = "",
    val truncated: Boolean = false,
    /** Как сервер понял запрос: имя человека и остаток описания. */
    val person: String = "",
    val personRest: String = "",
    val personKind: String = "",
    /** Дни рождения (ММ-ДД) и признак «показан весь день» из ответа сервера. */
    val birthdays: List<String> = emptyList(),
    val birthLoose: String = "",
    /** «День рождения мамы» без снимков этого дня: чем искали праздники. */
    val birthSem: String = "",
    /** Сколько снимков нашлось ровно в календарный день. */
    val birthExact: Int = 0,
    /** Месяцы дня рождения (ММ) — смысл праздника ищется только в них. */
    val birthMonths: List<String> = emptyList(),
    /** В месяце пусто — смотрели все месяцы. */
    val birthWide: Int = 0,
    /** Сколько дней после даты считаем праздником (обычно неделя). */
    val birthWindow: Int = 0,
    /** Где искали: window / month / day / wide. */
    val birthScope: String = "",
    /** Оставили только похожие на праздник. */
    val birthFiltered: Boolean = false,
    /** Сколько снимков похожи на «день рождения» по смыслу. */
    val birthSimilar: Int = 0,
    /** Термин родни, который ни за кем не закреплён («папа»). */
    val kinTerm: String = "",
    /** Имя или термин, которого нет в «Людях» («Пети»). */
    val notFound: String = "",
    /** Ни даты, ни смысла: показаны все фото человека. */
    val birthMissed: Boolean = false,
    val personMany: Int = 0,
    /** Описание не нашлось — показаны все фото человека. */
    val narrowMissed: String = "",
    /** «Понял так»: разбор фразы на человека, время, место и описание. */
    val ask: AskInfo? = null,
    val error: String? = null
) {
    val hasMore: Boolean
        get() = photos.size < total || (truncated && photos.isNotEmpty())
}

/**
 * Состояние экрана. Повторяет логику веб-версии:
 * один поиск на всё (сервер сам решает — имя или описание),
 * годы и месяцы — фильтры таймлайна, папки — отдельная полоса.
 */
class GalleryViewModel : ViewModel() {

    var state by mutableStateOf(UiState())
        private set

    var timeline by mutableStateOf<List<YearEntry>>(emptyList())
        private set

    var timelineTotal by mutableStateOf(0)
        private set

    var folders by mutableStateOf<List<Folder>>(emptyList())
    /**
     * Цифры у пунктов воронки. Пустая карта — сервер не ответил или идёт
     * поиск: во время поиска цифры воронки к результату не относятся.
     */
    var kindCounts by mutableStateOf<Map<String, Int>>(emptyMap())
        private set

    var albums by mutableStateOf<List<Album>>(emptyList())
        private set

    /** Полка «Собрать альбом?»: события без альбома. Пусто — полки нет. */
    var eventChips by mutableStateOf<List<EventChip>>(emptyList())
        private set

    /** Полка «В этот день»: годы с этим числом. Пусто — полки нет. */
    var memories by mutableStateOf<List<MemoryYear>>(emptyList())
        private set
    var memoriesDay by mutableStateOf("")
        private set
    var memoriesTotal by mutableStateOf(0)
        private set

    /**
     * «Похожие на это фото»: id исходного кадра и подпись для крошки.
     * Режим, а не фильтр: соседи считаются по всей библиотеке, поэтому любой
     * другой фильтр его выключает (см. [loadPage] и обработчики фильтров).
     */
    var similarId by mutableStateOf<Long?>(null)
        private set
    var similarName by mutableStateOf("")
        private set

    /** Полка развёрнута: крестик сворачивает её в одну строку, строка — обратно. */
    var memsOpen by mutableStateOf(true)
        private set

    fun changeMemsOpen(value: Boolean) {
        memsOpen = value
        repo?.setMemsOpen(value)
    }

    /** Виртуальные альбомы (подборки), а не папки: отдельное поле. */
    var vAlbums by mutableStateOf<List<VAlbum>>(emptyList())
        private set

    /**
     * Чужие подборки, спрятанные у себя. Держим отдельно от [vAlbums]:
     * в ленте их нет, а в настройках → «Просмотр» они должны быть видны,
     * иначе спрятанное не вернуть.
     */
    var hiddenVAlbums by mutableStateOf<List<VAlbum>>(emptyList())
        private set

    var facetsLoading by mutableStateOf(false)
        private set

    var authError by mutableStateOf<String?>(null)
        private set

    /** Текущий пользователь — админ? От этого зависит кнопка удаления в просмотре. */
    var isAdmin by mutableStateOf(false)
        private set

    /** Право скрывать фото: админ или отдельная галочка в учётке. Глазик в просмотре. */
    var canHide by mutableStateOf(false)
        private set

    /** Право удалять фото (файл уезжает в корзину на сервере). Корзина в просмотре. */
    var canDelete by mutableStateOf(false)
        private set

    /**
     * «Только альбомы»: папок на диске у человека нет. Кнопка 📁 и панель папок
     * ему не нужны — они открывались бы в пустой список.
     */
    var albumsOnly by mutableStateOf(false)
        private set

    /** Выгрузка с телефона включена — значит, своя папка на диске есть. */
    var phoneUpload by mutableStateOf(false)
        private set

    /**
     * Показывать ли папки. «Только альбомы» без выгрузки — папок нет вовсе.
     * С выгрузкой у человека появляется его собственный каталог, его надо видеть.
     */
    val showFolders: Boolean
        get() = !albumsOnly || phoneUpload

    /**
     * Какие пункты воронки показывать обычному пользователю. Админ видит все
     * и может выключать их галочками; список хранится на сервере глобально.
     * "all" в списке = включено всё: остальные галочки стоят и неактивны.
     */
    var funnelKinds by mutableStateOf(listOf("all"))
        private set

    /**
     * Первый вход с временным паролем: пока человек не задал свой, сервер не отдаёт
     * ни фото, ни настройки. Экран входа в приложение перекрывает «смените пароль».
     */
    var mustChange by mutableStateOf(false)
        private set

    private var repo: GalleryRepository? = null
    /** Когда последний раз читали /api/me — защёлка против лишних запросов. */
    private var meAt = 0L
    private var pendingReset: Boolean? = null
    /** Номер поколения запроса ленты: по нему отбрасываем устаревшие ответы. */
    private var feedGen = 0
    /** Текущий запрос ленты — его можно бросить, когда человек выбрал другое. */
    private var feedJob: Job? = null

    /** Месяцы выбранного года (пустой список, если год не выбран). */
    val currentMonths: List<MonthEntry>
        get() = timeline.firstOrNull { it.year == state.year }?.months ?: emptyList()

    fun attach(repository: GalleryRepository) {
        if (repo == null) {
            repo = repository
            memsOpen = repository.memsOpen()
            memsOn = repository.memsOn()
            eventsOn = repository.eventsOn()
            // Пока адреса нет, грузить нечего: экран покажет инструкцию.
            // А вот плохой логин/пароль — это уже ошибка входа, её надо
            // показать в ленте, поэтому проверяем только адрес.
            if (!repository.hasAddress()) return
            reloadFacets()
            refresh(reset = true)
            loadMe()
            loadVAlbums()
        }
    }

    /**
     * Перечитать свои права. Нужно потому, что админ правит учётку на лету:
     * включил выгрузку — у человека должна появиться папка, а не «после
     * перезапуска». Часто дёргать незачем, поэтому есть защёлка по времени;
     * возвращение в приложение (onResume) просит без задержки.
     */
    /**
     * След действия в журнале сервера. По нему видно, дошёл ли тап до
     * обработчика: без этого «кнопка не работает» и «тап не дошёл» — одно и то же.
     */
    private fun note(text: String) {
        val r = repo ?: return
        viewModelScope.launch(Dispatchers.IO) { r.note(text) }
    }

    fun reloadMe(minGapMs: Long = 15_000L) {
        val now = System.currentTimeMillis()
        if (minGapMs > 0 && now - meAt < minGapMs) return
        meAt = now
        loadMe()
    }

    /** Узнать, админ ли вошедший: сервер отвечает этим в /api/me. */
    fun loadMe() {
        meAt = System.currentTimeMillis()
        val r = repo ?: return
        viewModelScope.launch {
            // Неудачный запрос ≠ «не админ». Блокировка IP (429), флап сети или
            // 5xx раньше насовсем гасили гаечный ключ до перезапуска приложения —
            // человек оставался без админки и не понимал почему. Теперь три
            // попытки с паузой, и только явный ответ сервера меняет флаг.
            var info: LoginResponse? = null
            var attempt = 0
            while (info == null && attempt < 3) {
                if (attempt > 0) delay(1500L * attempt)
                info = withContext(Dispatchers.IO) { r.meInfo() }
                attempt++
            }
            if (info == null) return@launch // спросить не удалось: оставляем как было
            // папки были скрыты, а теперь их видно (админ включил выгрузку или
            // снял «только альбомы») — список каталогов надо перечитать,
            // иначе панель откроется пустой до ручного обновления
            val foldersWere = showFolders
            info.user?.isAdmin?.let { isAdmin = it }
            info.user?.mustChange?.let { mustChange = it }
            // Права на медиа сервер отдаёт готовыми: админ всегда true,
            // обычному человеку — по галочке в карточке учётки.
            albumsOnly = info.user?.albumsOnly == true && info.user?.isAdmin != true
            phoneUpload = info.user?.phoneUpload == true
            canHide = info.user?.isAdmin == true || info.canHide
            canDelete = info.user?.isAdmin == true || info.canDelete
            info.funnelKinds?.takeIf { it.isNotEmpty() }?.let { funnelKinds = it }
            if (!foldersWere && showFolders) reloadFacets()
        }
    }

    /**
     * Сменить свой пароль при первом входе. Старый берём из настроек: человек только
     * что вошёл с ним, второй раз набирать незачем. Возвращает текст ошибки или null.
     */
    suspend fun changeOwnPassword(new: String): String? {
        val r = repo ?: return null
        val err = withContext(Dispatchers.IO) { r.changePassword(new) }
        if (err == null) {
            mustChange = false
            loadMe()
        }
        return err
    }

    /** Разрешён ли пункт обычному пользователю: «включено всё» разрешает всё. */
    fun funnelAllows(code: String): Boolean =
        funnelKinds.contains("all") || funnelKinds.contains(code)

    /**
     * Включить/выключить пункт воронки для обычных пользователей (только админ).
     * Оптимистично: сначала местное состояние, потом запрос; при ошибке откат.
     *
     * «Всё» — старшая галочка: включена = все пункты разрешены, остальные стоят
     * серыми. Снял её — все пункты остаются включёнными, но поштучно управляемыми.
     */
    fun setFunnelKind(code: String, enabled: Boolean) {
        val r = repo ?: return
        val before = funnelKinds
        val next = when {
            code == "hidden" -> {
                // «Скрытые» — отдельная опт-ин галочка: «всё» их не включает,
                // поэтому она работает даже при отмеченном «Всё»
                if (enabled) (before + "hidden").distinct() else before - "hidden"
            }
            code == "all" -> {
                if (enabled) listOf("all") + before.filter { it == "hidden" }
                else FUNNEL_SUB.toList() + before.filter { it == "hidden" }
            }
            // пока включено «всё», поштучные галочки неактивны — не трогаем
            before.contains("all") -> return
            else -> {
                val after = if (enabled) before + code else before - code
                // последний пункт не выключаем: воронка без единого пункта бессмысленна,
                // тогда возвращаемся к «всё включено»
                if (after.isEmpty()) listOf("all") else after.sortedBy {
                    FUNNEL_SUB.indexOf(it).coerceAtLeast(9)
                }
            }
        }
        if (next == before) return
        funnelKinds = next
        viewModelScope.launch {
            val (_, err) = withContext(Dispatchers.IO) {
                r.saveSettings(AdminSettingsRequest(funnelKinds = next))
            }
            if (err != null) funnelKinds = before
        }
    }

    /**
     * @param ignoreSimilar тап по воронке или сортировке — это выбор по всей
     * библиотеке. Такой запрос обязан идти в обычную ленту, даже если режим
     * «похожих» почему-то ещё не снят: раньше при рассинхроне экран оставался
     * с подборкой и помогала только перезагрузка.
     */
    fun refresh(
        reset: Boolean = true,
        ignoreSimilar: Boolean = false,
        force: Boolean = false
    ) {
        val r = repo ?: return
        // заодно перечитываем права: админ мог изменить учётку, пока экран открыт
        reloadMe()
        if (state.loading && !force) {
            // «показать ещё» ждёт текущий ответ: для него важен offset
            note("refresh → очередь (reset=$reset)")
            pendingReset = reset
            return
        }
        if (force) {
            // «Последний тап побеждает»: выбор фильтра не встаёт в очередь к
            // запросу, который уже не нужен. Раньше тап во время загрузки молча
            // откладывался, и экран выглядел мёртвым до перезапуска приложения.
            feedJob?.cancel()
            pendingReset = null
        }
        val gen = ++feedGen
        note("refresh старт: no=$ignoreSimilar reset=$reset force=$force")
        feedJob = viewModelScope.launch {
            state = state.copy(loading = true, error = null)
            val auth = withContext(Dispatchers.IO) { r.ensureAuth() }
            // пока ждали — человек выбрал другое: этот ответ уже не нужен
            if (gen != feedGen) { return@launch }
            if (auth != null) {
                authError = auth
                state = state.copy(loading = false, error = auth)
                return@launch
            }
            authError = null
            val offset = if (reset) 0 else state.photos.size
            val page = withContext(Dispatchers.IO) { loadPage(r, offset, ignoreSimilar) }
            if (gen != feedGen) { return@launch }
            if (page == null) {
                state = state.copy(
                    loading = false,
                    error = if (state.query.isNotEmpty())
                        t("Поиск не ответил", "Search did not respond")
                    else t("Сервер не отвечает", "Server is not responding")
                )
            } else {
                val merged = if (reset) {
                    page.items
                } else {
                    (state.photos + page.items).distinctBy { it.id }
                }
                // Полоса годов считается отдельным запросом. После выгрузки
                // с телефона она оставалась старой: счётчик «найдено» рос,
                // а в фильтре по датам висели прежние числа.
                if (reset) {
                    reloadFacets()
                    // полка живёт на главной и меняется вместе с днём
                    loadMemories()
                    loadEvents()
                }
                state = state.copy(
                    loading = false,
                    photos = merged,
                    total = page.total,
                    truncated = page.truncated,
                    person = page.person.orEmpty(),
                    personRest = page.rest.orEmpty(),
                    personKind = page.personKind.orEmpty(),
                    birthdays = page.birthdays,
                    birthLoose = page.birthLoose.orEmpty(),
                    birthSem = page.birthSem.orEmpty(),
                    birthExact = page.birthExact,
                    birthMonths = page.birthMonths,
                    birthWide = page.birthWide,
                    birthWindow = page.birthWindow,
                    birthScope = page.birthScope.orEmpty(),
                    birthFiltered = page.birthFiltered != 0,
                    birthSimilar = page.birthSimilar,
                    kinTerm = page.kinTerm.orEmpty(),
                    notFound = page.notFound.orEmpty(),
                    birthMissed = page.birthMissed,
                    personMany = page.clusters.size,
                    narrowMissed = page.narrowMissed.orEmpty(),
                    ask = page.ask,
                    error = if (merged.isEmpty() && similarId != null) {
                        t("Похожего не нашлось", "Nothing similar found")
                    } else if (merged.isEmpty() && state.query.isNotEmpty()) {
                        val where = when {
                            state.month != null -> t(
                                " за ${MONTH_NAMES.getOrElse(state.month!! - 1) { "" }} ${state.year}",
                                " in ${Lang.month(state.month!!)} ${state.year}"
                            )
                            state.year != null -> t(" за ${state.year} год", " in ${state.year}")
                            else -> ""
                        }
                        // Фильтр воронки уважаем: выбрано «Видео» — фото не подмешиваем.
                        val scope = when (state.kind) {
                            "photo" -> t(" среди фото", " among photos")
                            "video" -> t(" среди видео", " among videos")
                            else -> ""
                        }
                        t(
                            "По запросу «${state.query}»$where ничего не нашлось$scope",
                            "Nothing found for “${state.query}”$where$scope"
                        )
                    } else null
                )
            }
            if (gen != feedGen) { return@launch }
            pendingReset?.let {
                pendingReset = null
                refresh(it, ignoreSimilar = ignoreSimilar)
            }
        }
    }

    /**
     * Фильтр по типу в терминах сервера. «Избранное» — это не kind, а ?fav=1:
     * там могут быть и снимки, и ролики, поэтому в один параметр оно не лезет.
     */
    private val kindParam: String?
        get() = state.kind.takeIf { it == "photo" || it == "video" }

    private val favParam: Boolean?
        get() = if (state.kind == "fav") true else null

    /** Скрытые — тоже не kind, а отдельный флаг: там и фото, и видео. */
    private val hiddenParam: Boolean?
        get() = if (state.kind == "hidden") true else null

    /** «С заметками» — четвёртый такой флаг: и снимки, и ролики с текстом. */
    private val notesParam: Boolean?
        get() = if (state.kind == "notes") true else null

    /**
     * «Всё» (kind=all) — буквально всё, включая спрятанное руками и моделями;
     * сервер отдаёт такой режим только админу. Пустой kind — «Фото и видео»:
     * обычная лента без скрытого.
     */
    private val scopeParam: String?
        get() = if (state.kind == "all") "all" else null

    /** «В этот день» — только вместе с днём; пояс нужен серверу (он в UTC). */
    private val dayParam: String?
        get() = state.day.takeIf { it.isNotBlank() }

    private val tzParam: Int?
        get() = if (state.day.isNotBlank()) {
            (TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60000)
        } else null

    /**
     * Полку показываем только на «чистой» главной: при поиске, папке, годе,
     * месяце, альбоме или дне она была бы шумом и не отвечала бы фильтру.
     */
    /** «Чистая» главная: ни поиска, ни папки, ни года, ни альбома, ни типа. */
    private val cleanMain: Boolean
        get() = state.dir.isBlank() && state.query.isBlank() && state.place.isBlank() &&
            state.album == null && state.year == null && state.month == null &&
            state.day.isBlank() && state.kind.isBlank() && similarId == null

    /** Галочка «Собрать альбом?» в настройках: выключили — полки нет вовсе. */
    var eventsOn by mutableStateOf(true)
        private set

    /** Галочка «В этот день» в настройках. */
    var memsOn by mutableStateOf(true)
        private set

    /**
     * Полка «Собрать альбом?» свёрнута в узкую полоску. Это вкус на сейчас,
     * а не настройка: совсем убрать — это крестик, он живёт в настройках.
     */
    var eventsCollapsed by mutableStateOf(false)
        private set

    fun changeEventsCollapsed(value: Boolean) {
        eventsCollapsed = value
    }

    /**
     * Перечитать галочки полок: их ставят в настройках, а вьюмодель живёт
     * дальше и иначе показывала бы полку, которую человек только что выключил.
     */
    fun reloadViewPrefs() {
        val r = repo ?: return
        val wasMems = memsOn
        val wasEvents = eventsOn
        memsOn = r.memsOn()
        eventsOn = r.eventsOn()
        if (!wasMems && memsOn && memories.isEmpty()) loadMemories()
        // Вернули галочку «Собрать альбом?» — нужны сами предложения: без них
        // полке нечего показывать, и блок не появлялся даже после обновления
        // ленты (крестик их не выбрасывал, а свежий запуск с выключенной
        // галочкой — выбрасывал).
        if (!wasEvents && eventsOn && eventChips.isEmpty()) loadEvents()
    }

    /** Полка «Собрать альбом?»: только на чистой главной и когда есть что предложить. */
    val eventsVisible: Boolean
        get() = eventsOn && cleanMain && eventChips.isNotEmpty()

    val memoriesVisible: Boolean
        get() = memsOn && state.dir.isBlank() && state.query.isBlank() &&
            state.place.isBlank() && state.album == null &&
            state.year == null && state.month == null && state.day.isBlank() &&
            state.kind.isBlank() && similarId == null && memories.isNotEmpty()

    private suspend fun loadPage(
        r: GalleryRepository,
        offset: Int,
        ignoreSimilar: Boolean = false
    ) =
        if (!ignoreSimilar && similarId != null) {
            r.similar(id = similarId!!, limit = PAGE, offset = offset)
        } else if (state.query.isNotEmpty()) {
            r.search(
                query = state.query,
                limit = PAGE,
                offset = offset,
                dir = state.dir.ifBlank { null },
                year = state.year,
                month = state.month,
                kind = kindParam,
                fav = favParam,
                hidden = hiddenParam,
                notes = notesParam,
                // сортировку шлём только если она не «по умолчанию»: иначе
                // в описательном поиске сервер должен держать релевантность
                sort = state.sort.takeIf { it != "taken_desc" },
                valbum = state.album,
                place = state.place.ifBlank { null }
            )
        } else {
            r.loadPhotos(
                offset = offset,
                limit = PAGE,
                sort = state.sort,
                dir = state.dir.ifBlank { null },
                year = state.year,
                month = state.month,
                kind = kindParam,
                fav = favParam,
                hidden = hiddenParam,
                notes = notesParam,
                scope = scopeParam,
                valbum = state.album,
                day = dayParam,
                tz = tzParam,
                place = state.place.ifBlank { null }
            )
        }

    fun loadMore() {
        if (state.loading || state.loadingMore || !state.hasMore) return
        val r = repo ?: return
        if (state.query.isNotEmpty() && !state.truncated) return
        viewModelScope.launch {
            state = state.copy(loadingMore = true)
            val page = withContext(Dispatchers.IO) { loadPage(r, state.photos.size) }
            val more = page?.items ?: emptyList()
            state = state.copy(
                loadingMore = false,
                photos = (state.photos + more).distinctBy { it.id },
                total = page?.total ?: state.total,
                truncated = page?.truncated ?: false
            )
        }
    }

    /**
     * Поиск: строка из шапки. Пустая строка = обычная лента.
     * Фильтр по дате НЕ сбрасываем: запрос ищется внутри выбранного года/месяца,
     * а полоса лет пересчитывается под сам запрос (`/api/timeline?q=`).
     */
    /**
     * Любой фильтр выключает «похожие»: соседи считаются по всей библиотеке,
     * и включённая папка с годом только делали бы вид, что фильтруют.
     */
    private fun dropSimilar(): Boolean {
        if (similarId == null) return false
        similarId = null
        similarName = ""
        return true
    }

    fun setQuery(text: String) {
        dropSimilar()
        val q = text.trim()
        if (q == state.query) return
        // Набрал текст — значит ищет словами, а не «в этом городе»
        state = state.copy(query = q, place = "")
        reloadFacets()
        refresh(reset = true, force = true)
    }

    /** Фильтр по типу: всё / только фото / только видео / избранное. */
    fun setKind(code: String) {
        // Тап по воронке — всегда выбор по всей библиотеке. «Фото и видео»
        // не меняет kind, и раньше ранний выход оставлял на экране подборку
        // похожих; поэтому режим снимаем и грузим ленту принудительно.
        note("воронка: «$code» similar=${similarId != null} loading=${state.loading}")
        dropSimilar()
        if (state.kind != code) { state = state.copy(kind = code) }
        reloadFacets()
        refresh(reset = true, ignoreSimilar = true, force = true)
    }

    fun setSort(code: String) {
        // сортировка в «похожих» не работает: сервер отдаёт свой порядок.
        // Значит тап — это тоже выход в обычную ленту.
        dropSimilar()
        if (state.sort != code) { state = state.copy(sort = code) }
        refresh(reset = true, ignoreSimilar = true, force = true)
    }

    /** Папка: повторный тап по той же снимает фильтр. */
    fun toggleDir(path: String) {
        val next = if (state.dir == path) "" else path
        setDir(next)
    }

    /** Перейти в папку (пустой path — корень) — как клик по `.folder` в вебе. */
    /**
     * Папки по имени на любой глубине. Нужен окну папок: в дереве из сотен
     * каталогов листать вглубь руками — это минуты.
     */
    suspend fun findFolders(text: String): List<Folder> {
        val r = repo ?: return emptyList()
        if (text.isBlank()) return emptyList()
        return r.folders(null, text.trim())
    }

    fun setDir(path: String) {
        dropSimilar()
        // без изменений фильтра — не дёргаем сервер
        if (state.dir == path && state.year == null && state.month == null &&
            state.album == null
        ) return
        // заход в папку всегда выводит из альбома: это два разных разреза ленты
        state = state.copy(
            dir = path, year = null, month = null, album = null, albumTitle = "",
            place = ""
        )
        reloadFacets()
        refresh(reset = true, force = true)
    }

    /**
     * Из просмотра фото: показать его каталог в ленте.
     *
     * В отличие от [setDir] сбрасываем всё лишнее: поиск, тип из воронки,
     * альбом и годы. Иначе после «покажи папку» человек попадал в пустоту —
     * в папке нет ни одного ролика, а воронка осталась на «Видео».
     */
    fun openFolderFromViewer(path: String) {
        dropSimilar()
        state = state.copy(
            dir = path, year = null, month = null,
            album = null, albumTitle = "",
            query = "", kind = ""
        )
        reloadFacets()
        refresh(reset = true, force = true)
    }

    /**
     * Из просмотра файла: перенести ленту на его дату (год + месяц).
     *
     * Сбрасываем всё остальное — как при заходе в каталог из просмотра:
     * поиск, воронку, папку и альбом. Иначе легко попасть в пустоту: в этом
     * месяце нет роликов, а воронка осталась на «Видео».
     */
    /**
     * Из просмотра файла: искать всё, что снято в этом городе.
     *
     * Город уходит отдельным параметром `?place=`: это точная выборка
     * «все фото, снятые здесь». Текстовый поиск для этого не годится —
     * он подмешивает смысловые совпадения и чужие города.
     * Папку, альбом и дату сбрасываем: иначе выборка пойдёт «внутри»
     * случайного месяца и вернёт пустоту.
     */
    fun openPlaceFromViewer(place: String) {
        dropSimilar()
        val q = place.trim()
        if (q.isEmpty()) return
        state = state.copy(
            dir = "", year = null, month = null,
            album = null, albumTitle = "",
            query = "", kind = "", place = q
        )
        reloadFacets()
        refresh(reset = true, force = true)
    }

    /** Крестик на крошке места: обратно ко всей галерее. */
    fun clearPlace() {
        dropSimilar()
        if (state.place.isBlank()) return
        state = state.copy(place = "")
        reloadFacets()
        refresh(reset = true, force = true)
    }

    /** id текущей выборки — «＋ Альбом» из места или запроса. */
    suspend fun viewIds(): List<Long> {
        val r = repo ?: return emptyList()
        return withContext(Dispatchers.IO) {
            r.viewIds(
                q = state.query.ifBlank { null },
                dir = state.dir.ifBlank { null },
                year = state.year, month = state.month,
                kind = kindParam, valbum = state.album,
                place = state.place.ifBlank { null }
            )
        }
    }

    fun openDateFromViewer(year: Int, month: Int) {
        dropSimilar()
        if (month !in 1..12) return
        state = state.copy(
            dir = "", album = null, albumTitle = "",
            query = "", kind = "", place = "",
            year = year, month = month
        )
        reloadFacets()
        refresh(reset = true, force = true)
    }

    /**
     * Из просмотра: показать похожие кадры.
     *
     * Фильтры сбрасываем — соседи считаются по всей библиотеке. Оставленный
     * год или папка молча вырезали бы половину и человек решил бы, что
     * похожего нет.
     */
    fun openSimilar(p: Photo) {
        similarId = p.id
        similarName = p.displayTitle.ifBlank { t("фото", "photo") }
        state = state.copy(
            dir = "", year = null, month = null, day = "",
            album = null, albumTitle = "",
            query = "", kind = "", place = ""
        )
        refresh(reset = true, force = true)
    }

    fun exitSimilar() {
        note("показать всё: loading=${state.loading} similar=${similarId != null}")
        similarId = null
        similarName = ""
        refresh(reset = true, force = true)
    }

    /**
     * Полка «В этот день»: что снимали в это же число в прошлые годы.
     * Пояс отдаём явно — сервер живёт в UTC и без него день съезжает.
     */
    fun loadMemories() {
        val r = repo ?: return
        if (!memoriesVisible && memories.isNotEmpty()) {
            // условия исчезли — полку не показываем, но снимки не выбрасываем:
            // вернувшись на главную, человек не должен ждать загрузку заново
            return
        }
        val tz = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60000
        viewModelScope.launch {
            val m = withContext(Dispatchers.IO) { r.memories(tz) }
            val years = m?.years ?: emptyList()
            memories = years
            memoriesDay = m?.day.orEmpty()
            memoriesTotal = m?.total ?: 0
        }
    }

    /**
     * Полка «Собрать альбом?». Сервер сам решает, что предлагать: события
     * считаются по датам и местам, уже собранное и отклонённое не всплывает.
     */
    fun loadEvents() {
        val r = repo ?: return
        if (!cleanMain && eventChips.isNotEmpty()) return
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { r.eventChips(20) }
            eventChips = list
        }
    }

    /** «Собрать»: сервер создаёт альбом и возвращает его имя. */
    suspend fun acceptEvent(key: String): EventAcceptResponse? {
        val r = repo ?: return null
        val res = withContext(Dispatchers.IO) { r.acceptEvent(key) }
        if (res != null && res.ok) {
            // событие ушло в альбом — из полки его надо убрать сразу, не ждём
            // следующего захода на главную
            eventChips = eventChips.filterNot { it.key == key }
            loadEvents()
            loadVAlbums()
        }
        return res
    }

    /** «Не надо»: отказ, а не удаление. Файлы остаются на месте. */
    fun skipEvent(key: String) {
        val r = repo ?: return
        eventChips = eventChips.filterNot { it.key == key }
        viewModelScope.launch(Dispatchers.IO) { r.skipEvent(key) }
    }

    /** Тап по карточке года (или «Все»): лента этого дня, можно с годом. */
    fun openMemoryDay(day: String, year: Int?) {
        dropSimilar()
        if (day.isBlank()) return
        state = state.copy(
            day = day, year = year, month = null,
            dir = "", album = null, albumTitle = "",
            query = "", kind = "", place = ""
        )
        reloadFacets()
        refresh(reset = true, force = true)
    }

    /** Крошка дня: вернуть обычную ленту. */
    fun clearDay() {
        dropSimilar()
        if (state.day.isBlank()) return
        state = state.copy(day = "", year = null, month = null)
        refresh(reset = true, force = true)
    }

    /** Подняться на уровень выше. */
    fun goUp() {
        val idx = state.dir.lastIndexOf('/')
        setDir(if (idx > 0) state.dir.substring(0, idx) else "")
    }

    /** Год: повторный тап снимает фильтр и месяцы. */
    fun toggleYear(year: Int) {
        if (state.year == year) {
            state = state.copy(year = null, month = null)
        } else {
            state = state.copy(year = year, month = null)
        }
        refresh(reset = true, force = true)
    }

    fun clearYear() {
        dropSimilar()
        if (state.year == null) return
        state = state.copy(year = null, month = null)
        refresh(reset = true, force = true)
    }

    /** Месяц: повторный тап снимает. */
    fun toggleMonth(month: Int) {
        if (state.year == null) return
        state = state.copy(month = if (state.month == month) null else month)
        refresh(reset = true, force = true)
    }

    fun clearMonth() {
        dropSimilar()
        if (state.month == null) return
        state = state.copy(month = null)
        refresh(reset = true, force = true)
    }

    // ---------------- виртуальные альбомы (подборки)

    /** Перечитать список подборок: счётчики и обложки меняются после каждой правки. */
    fun loadVAlbums() {
        val r = repo ?: return
        viewModelScope.launch {
            val d = withContext(Dispatchers.IO) { r.vAlbumsData() }
            vAlbums = d.list
            hiddenVAlbums = d.hidden
        }
    }

    /**
     * Спрятать чужой альбом у себя или вернуть. null — успех.
     * Если спрятали тот, что открыт, лента возвращается к общему списку.
     */
    suspend fun hideAlbum(album: VAlbum, on: Boolean): String? {
        val r = repo ?: return t("Нет подключения к серверу", "No connection to the server")
        val err = withContext(Dispatchers.IO) { r.hideVAlbum(album.id, on) }
        if (err == null) {
            if (on && state.album == album.id) {
                state = state.copy(album = null, albumTitle = "")
                reloadFacets()
                refresh(reset = true, force = true)
            }
            loadVAlbums()
        }
        return err
    }

    /** Открыть альбом: это фильтр ленты, а не отдельный экран. */
    fun openAlbum(album: VAlbum) {
        dropSimilar()
        state = state.copy(
            album = album.id,
            albumTitle = album.displayName,
            dir = "", year = null, month = null, place = ""
        )
        reloadFacets()
        refresh(reset = true, force = true)
    }

    /** Выйти из альбома — обратно ко всем фото. */
    fun closeAlbum() {
        if (state.album == null) return
        state = state.copy(album = null, albumTitle = "")
        reloadFacets()
        refresh(reset = true, force = true)
    }

    /** Создать альбом: (новый альбом, ошибка). Список обновляем при успехе. */
    suspend fun createAlbum(title: String, shared: Boolean): Pair<VAlbum?, String?> {
        val r = repo ?: return null to t("Нет подключения к серверу", "No connection to the server")
        val name = title.trim()
        if (name.isEmpty()) return null to t("Введите название", "Enter a title")
        val res = withContext(Dispatchers.IO) { r.createVAlbum(name, shared) }
        if (res.second == null) loadVAlbums()
        return res
    }

    /** Положить файлы в альбом. null — успех, иначе текст ошибки. */
    suspend fun addToAlbum(albumId: Long, ids: List<Long>): String? {
        if (ids.isEmpty()) return null
        val r = repo ?: return t("Нет подключения к серверу", "No connection to the server")
        val err = withContext(Dispatchers.IO) { r.addToAlbum(albumId, ids.toList()) }
        if (err == null) {
            loadVAlbums()
            // добавили в альбом, который сейчас открыт, — состав поменялся
            if (state.album == albumId) refresh(reset = true, force = true)
        }
        return err
    }

    /** Убрать файлы из открытого альбома (сами файлы остаются на диске). */
    suspend fun removeFromAlbum(albumId: Long, ids: List<Long>): String? {
        if (ids.isEmpty()) return null
        val r = repo ?: return t("Нет подключения к серверу", "No connection to the server")
        val err = withContext(Dispatchers.IO) { r.removeFromAlbum(albumId, ids.toList()) }
        if (err == null) {
            forgetMany(ids)
            loadVAlbums()
        }
        return err
    }

    /**
     * Открыть свой альбом всем или снова закрыть. null — успех.
     * Список перечитываем: у других пользователей он тоже появится/исчезнет.
     */
    /** Переименовать альбом. null — успех; имя обновляем локально сразу. */
    suspend fun renameAlbum(albumId: Long, title: String): String? {
        val r = repo ?: return t("Нет подключения к серверу", "No connection to the server")
        val (err, name) = withContext(Dispatchers.IO) { r.renameVAlbum(albumId, title) }
        if (err == null) {
            if (name != null) {
                vAlbums = vAlbums.map {
                    if (it.id == albumId) it.copy(title = name) else it
                }
                // открытый альбом подписан в крошках — там тоже новое имя
                if (state.album == albumId) {
                    state = state.copy(albumTitle = name)
                }
            }
            loadVAlbums()
        }
        return err
    }

    suspend fun setAlbumShared(albumId: Long, on: Boolean): String? {
        val r = repo ?: return t("Нет подключения к серверу", "No connection to the server")
        val err = withContext(Dispatchers.IO) { r.shareVAlbum(albumId, on) }
        if (err == null) {
            vAlbums = vAlbums.map {
                if (it.id == albumId) it.copy(visibleAll = on) else it
            }
            loadVAlbums()
        }
        return err
    }

    /** Удалить альбом целиком. Файлы остаются на месте. */
    suspend fun deleteAlbum(albumId: Long): String? {
        val r = repo ?: return t("Нет подключения к серверу", "No connection to the server")
        val err = withContext(Dispatchers.IO) { r.deleteVAlbum(albumId) }
        if (err == null) {
            if (state.album == albumId) closeAlbum()
            loadVAlbums()
        }
        return err
    }

    /** Домой — самый полный сброс: папка, год, месяц, поиск, сортировка. */
    fun goHome() {
        // «Домой» — это в том числе выход из «похожих». Раньше ранний выход
        // смотрел только на фильтры: в подборке они пусты, и домик не делал
        // ничего, хотя на экране были чужие соседи.
        note("домик: similar=${similarId != null} loading=${state.loading} " +
            "dir=${state.dir.ifBlank { "-" }} kind=${state.kind.ifBlank { "-" }}")
        val wasSimilar = dropSimilar()
        if (!wasSimilar &&
            state.dir.isBlank() && state.year == null && state.month == null &&
            state.query.isEmpty() && state.sort == "taken_desc" && state.kind.isBlank() &&
            state.album == null && state.place.isBlank()
        ) return
        state = state.copy(
            dir = "", year = null, month = null, query = "",
            sort = "taken_desc", kind = "", album = null, albumTitle = "", place = ""
        )
        reloadFacets()
        refresh(reset = true, force = true)
    }

    /** Годы, папки и альбомы для полос фильтров. */
    fun reloadFacets() {
        val r = repo ?: return
        viewModelScope.launch {
            facetsLoading = true
            val auth = withContext(Dispatchers.IO) { r.ensureAuth() }
            if (auth != null) {
                facetsLoading = false
                authError = auth
                return@launch
            }
            // Годы, папки и альбомы — три независимых запроса к NAS. Раньше они
            // шли строго друг за другом, и «домик» ждал их сумму: на холодном
            // кэше это два-три секунды вместо самой долгой из трёх.
            val tlJob = async(Dispatchers.IO) {
                r.timeline(
                    dir = state.dir.ifBlank { null },
                    q = state.query.ifBlank { null },
                    kind = kindParam,
                    fav = favParam,
                    hidden = hiddenParam,
                    notes = notesParam,
                    scope = scopeParam,
                    valbum = state.album,
                    place = state.place.ifBlank { null }
                )
            }
            // Список папок — дети текущей папки (`?parent=`), как в вебе.
            val fdJob = async(Dispatchers.IO) { r.folders(state.dir.ifBlank { null }) }
            // Цифры воронки: во время поиска их не показываем — они про весь
            // раздел, а не про найденное, и путали бы с «найдено N».
            val cntJob = async(Dispatchers.IO) {
                if (state.query.isNotBlank()) emptyMap()
                else r.kindCounts(
                    dir = state.dir.ifBlank { null },
                    year = state.year,
                    month = state.month,
                    valbum = state.album
                )
            }
            // Папки-альбомы меняются только сканом или выгрузкой, поэтому
            // дёргаем их один раз за сессию, а не на каждый выбор фильтра.
            val alJob = if (albums.isEmpty()) {
                async(Dispatchers.IO) { r.albums() }
            } else null
            var tl = tlJob.await()
            // сервер строит таймлайн по имени файла; для смыслового запроса он бывает пуст —
            // тогда показываем общий список лет, чтобы дату всё равно можно было выбрать
            if (tl.isEmpty() && state.query.isNotBlank()) {
                tl = withContext(Dispatchers.IO) {
                    r.timeline(
                        dir = state.dir.ifBlank { null },
                        kind = kindParam,
                        fav = favParam,
                        hidden = hiddenParam,
                        notes = notesParam,
                        scope = scopeParam,
                        valbum = state.album
                    )
                }
            }
            val fd = fdJob.await()
            val al = alJob?.await() ?: emptyList()
            timeline = tl
            timelineTotal = tl.sumOf { it.count }
            folders = fd
            kindCounts = cntJob.await()
            if (al.isNotEmpty()) albums = al
            facetsLoading = false
        }
    }

    suspend fun share(photo: Photo): ShareResponse? {
        val r = repo ?: return null
        val path = photo.path ?: return null
        if (r.ensureAuth() != null) return null
        return withContext(Dispatchers.IO) { r.share(path) }
    }

    /**
     * Сердечко в просмотре: переключить избранное.
     *
     * Список обновляем сразу, не дожидаясь ответа: сервер — единственный
     * источник правды, но задержка на NAS ощутима, и без оптимистичной
     * отрисовки сердечко «залипает». Если запрос не прошёл — возвращаем как было.
     * Возвращает новое состояние или null, если сервер не ответил.
     */
    /** Телефон не смог проиграть ролик — просим сервер сделать совместимую копию. */
    fun requestVideoFix(id: Long) {
        val r = repo ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { r.ensureVideoFix(id) }
        }
    }

    /** Заметки этого фото. Пусто — когда сервер недоступен: пустой список не врёт. */
    suspend fun photoNotes(photo: Photo): List<PhotoNote> {
        val r = repo ?: return emptyList()
        return withContext(Dispatchers.IO) { r.notes(photo.id) }
    }

    /** Создать, поправить или удалить заметку. null — сервер не принял. */
    suspend fun saveNote(photo: Photo, text: String?, note: Long?,
                         delete: Boolean): List<PhotoNote>? {
        val r = repo ?: return null
        val res = withContext(Dispatchers.IO) { r.saveNote(photo.id, text, note, delete) }
        if (res == null || res.error != null) return null
        return res.notes
    }

    suspend fun toggleFavorite(photo: Photo): Boolean? {
        val r = repo ?: return null
        val want = !photo.fav
        markFav(photo.id, want)
        val res = withContext(Dispatchers.IO) { r.setFavorite(photo.id, want) }
        if (res == null || res.error != null) {
            markFav(photo.id, !want)
            return null
        }
        markFav(photo.id, res.fav)
        return res.fav
    }

    /**
     * Скрыть файл от всех или вернуть (только админ).
     * null — успех, иначе готовый текст ошибки. Флаг ставим сразу, чтобы глазик
     * не мигал: запрос к NAS занимает доли секунды, но глаз это замечает.
     */
    suspend fun toggleHidden(photo: Photo): String? {
        val r = repo ?: return t("Нет подключения к серверу", "No connection to the server")
        val want = !photo.hidden
        markHidden(photo.id, want)
        val err = withContext(Dispatchers.IO) { r.setHidden(photo.id, want) }
        if (err != null) markHidden(photo.id, !want)
        return err
    }

    /**
     * Правка даты съёмки (только админ). date — «ГГГГ-ММ-ДДTЧЧ:ММ» по часам телефона,
     * reset = true — вернуть дату из файла. null — успех, иначе текст ошибки.
     * После успеха обновляем и ts, и готовую ISO-строку: из неё рисуется подпись,
     * год и месяц для перехода по дате.
     */
    suspend fun editDate(photo: Photo, date: String?, reset: Boolean = false): String? {
        val r = repo ?: return t("Нет подключения к серверу", "No connection to the server")
        val res = withContext(Dispatchers.IO) { r.setPhotoDate(photo.id, date, reset) }
        if (res.error == null) markDate(photo.id, res.ts, res.date)
        return res.error
    }

    /** Проставить новую дату во всех местах, где лежит этот файл. */
    private fun markDate(id: Long, ts: Double?, date: String?) {
        if (ts == null && date == null) return
        state = state.copy(photos = state.photos.map {
            if (it.id == id) it.copy(ts = ts ?: it.ts, date = date ?: it.date) else it
        })
    }

    /**
     * Пакетно скрыть или вернуть выделенные. null — успех, иначе текст ошибки.
     * Флаги ставим сразу: панель действий закрывается мгновенно, а не через
     * несколько секунд, пока NAS обновляет строки.
     */
    suspend fun setHiddenMany(ids: List<Long>, on: Boolean): String? {
        if (ids.isEmpty()) return null
        val r = repo ?: return t("Нет подключения к серверу", "No connection to the server")
        for (id in ids) markHidden(id, on)
        val err = withContext(Dispatchers.IO) { r.setHiddenMany(ids, on) }
        if (err != null) for (id in ids) markHidden(id, !on)
        return err
    }

    /** Пакетно удалить выделенные. null — успех, иначе текст ошибки. */
    suspend fun deleteMany(ids: List<Long>): String? {
        if (ids.isEmpty()) return null
        val r = repo ?: return t("Нет подключения к серверу", "No connection to the server")
        val err = withContext(Dispatchers.IO) { r.deletePhotos(ids) }
        if (err == null) forgetMany(ids)
        return err
    }

    /** Убрать из ленты сразу несколько файлов — одним пересчётом счётчиков. */
    fun forgetMany(ids: List<Long>) {
        if (ids.isEmpty()) return
        val gone = ids.toSet()
        val left = state.photos.filterNot { it.id in gone }
        val removed = state.photos.size - left.size
        state = state.copy(photos = left, total = (state.total - removed).coerceAtLeast(0))
        reloadFacets()
    }

    private fun markHidden(id: Long, on: Boolean) {
        state = state.copy(photos = state.photos.map {
            if (it.id == id) it.copy(hidden = on) else it
        })
        // в списке «Скрытые» возвращённый файл сразу исчезает — как в «Избранном»
        if (state.kind == "hidden" && !on) forget(id)
    }

    /** Проставить флаг избранного во всех местах, где лежит этот файл. */
    private fun markFav(id: Long, on: Boolean) {
        state = state.copy(photos = state.photos.map {
            if (it.id == id) it.copy(fav = on) else it
        })
        // из «Избранного» убранный файл должен сразу исчезнуть из ленты
        if (state.kind == "fav" && !on) forget(id)
    }
    /**
     * Удалить фото с сервера. Файл уезжает в корзину сервера, запись из базы убирается.
     * null — успех, иначе готовый текст ошибки для диалога.
     */
    suspend fun delete(photo: Photo): String? {
        val r = repo ?: return t("Нет подключения к серверу", "No connection to the server")
        return withContext(Dispatchers.IO) { r.deletePhoto(photo.id) }
    }

    /** Убрать удалённое фото из списка и пересчитать счётчики/годы/папки. */
    fun forget(photoId: Long) {
        state = state.copy(
            photos = state.photos.filterNot { it.id == photoId },
            total = (state.total - 1).coerceAtLeast(0)
        )
        reloadFacets()
    }

    /**
     * Человек вышел из аккаунта: гасим всё, что было загружено под ним, но
     * никуда не стучимся — пароля ведь уже нет, любой запрос вернул бы 401.
     */
    fun loggedOut() {
        ApiFactory.invalidate()
        isAdmin = false
        albumsOnly = false
        phoneUpload = false
        canHide = false
        canDelete = false
        mustChange = false
        timeline = emptyList()
        folders = emptyList()
        kindCounts = emptyMap()
        albums = emptyList()
        vAlbums = emptyList()
        memories = emptyList()
        memoriesDay = ""
        memoriesTotal = 0
        eventChips = emptyList()
        similarId = null
        similarName = ""
        authError = null
        state = UiState()
    }

    fun resetAndRefresh() {
        ApiFactory.invalidate()
        // вошли под другим человеком — админские кнопки гасим сразу, не ждём /api/me
        isAdmin = false
        albumsOnly = false
        phoneUpload = false
        canHide = false
        canDelete = false
        timeline = emptyList()
        folders = emptyList()
        kindCounts = emptyMap()
        albums = emptyList()
        vAlbums = emptyList()
        state = UiState()
        reloadFacets()
        refresh(reset = true, force = true)
        loadMe()
        loadVAlbums()
    }

    companion object {
        const val PAGE = 120

        private val MONTH_NAMES = arrayOf(
            "январь", "февраль", "март", "апрель", "май", "июнь",
            "июль", "август", "сентябрь", "октябрь", "ноябрь", "декабрь"
        )
    }
}
