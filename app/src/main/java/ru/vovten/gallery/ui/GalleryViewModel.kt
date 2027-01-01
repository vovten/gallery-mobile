package ru.vovten.gallery.ui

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
import ru.vovten.gallery.data.AdminSettingsRequest
import ru.vovten.gallery.data.Album
import ru.vovten.gallery.data.ApiFactory
import ru.vovten.gallery.data.AskInfo
import ru.vovten.gallery.data.EventAcceptResponse
import ru.vovten.gallery.data.EventChip
import ru.vovten.gallery.data.Folder
import ru.vovten.gallery.data.GalleryRepository
import ru.vovten.gallery.data.LoginResponse
import ru.vovten.gallery.data.MemoryYear
import ru.vovten.gallery.data.MonthEntry
import ru.vovten.gallery.data.Photo
import ru.vovten.gallery.data.PhotoNote
import ru.vovten.gallery.data.ShareResponse
import ru.vovten.gallery.data.VAlbum
import ru.vovten.gallery.data.YearEntry
import java.util.TimeZone

/** Funnel items the admin enables one by one ("all" — the senior tick).
 *  "hidden" is not here: "everything" does not include hidden files, that is
 *  a separate opt-in tick. */
private val FUNNEL_SUB = listOf("photo", "video", "fav", "notes")

data class UiState(
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val photos: List<Photo> = emptyList(),
    val total: Int = 0,
    val query: String = "",
    /**
     * An exact match by place: `?place=` on the server (`place_fold = fold(place)`).
     *
     * Separate from [query], because a text search mixes in semantic matches from
     * other cities: tapping "Санкт-Петербург" in the viewer showed photos from
     * other places with captions about Petersburg, but not all of them.
     */
    val place: String = "",
    val sort: String = "taken_desc",
    /**
     * "" — everything, "photo" — photos only, "video" — videos only,
     * "fav" — favourites, "hidden" — hidden ones (admin only).
     */
    val kind: String = "",
    val dir: String = "",
    val year: Int? = null,
    val month: Int? = null,
    /**
     * "On this day": MM-DD. Separate from the year — it is the same day in
     * different years, so it has its own parameter and its own crumb.
     */
    val day: String = "",
    /** A virtual album: null — the ordinary feed, otherwise only its files. */
    val album: Long? = null,
    val albumTitle: String = "",
    val truncated: Boolean = false,
    /** How the server understood the query: a person's name and the rest of the description. */
    val person: String = "",
    val personRest: String = "",
    val personKind: String = "",
    /** The birthdays (MM-DD) and the "whole day shown" flag from the server answer. */
    val birthdays: List<String> = emptyList(),
    val birthLoose: String = "",
    /** "Mom's birthday" without shots of that day: what the holidays were searched by. */
    val birthSem: String = "",
    /** How many shots were found exactly on the calendar day. */
    val birthExact: Int = 0,
    /** The birthday months (MM) — the semantic part of the search runs in those only. */
    val birthMonths: List<String> = emptyList(),
    /** The month was empty — all months were looked at. */
    val birthWide: Int = 0,
    /** How many days after the date count as the holiday (usually a week). */
    val birthWindow: Int = 0,
    /** Where it searched: window / month / day / wide. */
    val birthScope: String = "",
    /** Only the holiday-like ones were kept. */
    val birthFiltered: Boolean = false,
    /** How many shots look like "a birthday" semantically. */
    val birthSimilar: Int = 0,
    /** A kinship term nobody is assigned to ("папа"). */
    val kinTerm: String = "",
    /** A name or term that is not in "People" ("Пети"). */
    val notFound: String = "",
    /** Neither dates nor meaning: all photos of the person are shown. */
    val birthMissed: Boolean = false,
    val personMany: Int = 0,
    /** No description was found — all photos of the person are shown. */
    val narrowMissed: String = "",
    /** "Understood as": the phrase split into person, time, place and description. */
    val ask: AskInfo? = null,
    val error: String? = null,
) {
    val hasMore: Boolean
        get() = photos.size < total || (truncated && photos.isNotEmpty())
}

/**
 * The screen state. It repeats the logic of the web version:
 * one search for everything (the server decides — a name or a description),
 * years and months are timeline filters, folders are a separate strip.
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
     * The funnel counters. An empty map means the server did not answer or a
     * search is running: during a search the funnel numbers have nothing to do
     * with the result.
     */
    var kindCounts by mutableStateOf<Map<String, Int>>(emptyMap())
        private set

    var albums by mutableStateOf<List<Album>>(emptyList())
        private set

    /** The "Make an album?" shelf: events without an album. Empty — no shelf. */
    var eventChips by mutableStateOf<List<EventChip>>(emptyList())
        private set

    /** The "On this day" shelf: the years with this day. Empty — no shelf. */
    var memories by mutableStateOf<List<MemoryYear>>(emptyList())
        private set
    var memoriesDay by mutableStateOf("")
        private set
    var memoriesTotal by mutableStateOf(0)
        private set

    /**
     * "Similar to this photo": the id of the source frame and the caption for the
     * crumb. A mode rather than a filter: the neighbours are computed over the
     * whole library, so any other filter turns it off (see [loadPage] and the
     * filter handlers).
     */
    var similarId by mutableStateOf<Long?>(null)
        private set
    var similarName by mutableStateOf("")
        private set

    /** Is the shelf expanded: the cross collapses it into one line, the line expands it back. */
    var memsOpen by mutableStateOf(true)
        private set

    fun changeMemsOpen(value: Boolean) {
        memsOpen = value
        repo?.setMemsOpen(value)
    }

    /** Virtual albums (collections), not folders: a separate field. */
    var vAlbums by mutableStateOf<List<VAlbum>>(emptyList())
        private set

    /**
     * Other people's collections hidden locally. Kept apart from [vAlbums]: they
     * are not in the feed, while settings → "View" must show them, or what was
     * hidden cannot be brought back.
     */
    var hiddenVAlbums by mutableStateOf<List<VAlbum>>(emptyList())
        private set

    var facetsLoading by mutableStateOf(false)
        private set

    var authError by mutableStateOf<String?>(null)
        private set

    /** Is the current user the admin? The delete button in the viewer depends on it. */
    var isAdmin by mutableStateOf(false)
        private set

    /** The right to hide photos: admin or a separate tick in the account. The eye in the viewer. */
    var canHide by mutableStateOf(false)
        private set

    /** The right to delete photos (the file goes to the server's trash). The bin in the viewer. */
    var canDelete by mutableStateOf(false)
        private set

    /**
     * "Albums only": the person has no folders on disk. The 📁 button and the
     * folder panel are useless to them — they would open an empty list.
     */
    var albumsOnly by mutableStateOf(false)
        private set

    /** Upload from the phone is on — which means there is a folder of their own on disk. */
    var phoneUpload by mutableStateOf(false)
        private set

    /**
     * Whether to show folders. "Albums only" without uploads — no folders at all.
     * With uploads the person gets their own directory, and it must be visible.
     */
    val showFolders: Boolean
        get() = !albumsOnly || phoneUpload

    /**
     * Which funnel items to show an ordinary user. The admin sees all of them and
     * can switch them off with ticks; the list is stored globally on the server.
     * "all" in the list means everything is enabled: the other ticks are set and
     * disabled.
     */
    var funnelKinds by mutableStateOf(listOf("all"))
        private set

    /**
     * The first sign-in with a temporary password: until the person sets their
     * own, the server gives neither photos nor settings. The "change the
     * password" screen covers the app.
     */
    var mustChange by mutableStateOf(false)
        private set

    private var repo: GalleryRepository? = null

    /** When /api/me was last read — a latch against extra requests. */
    private var meAt = 0L
    private var pendingReset: Boolean? = null

    /** The feed request generation number: stale answers are dropped by it. */
    private var feedGen = 0

    /** The current feed request — it can be dropped when the person picks something else. */
    private var feedJob: Job? = null

    /** The months of the chosen year (an empty list when no year is chosen). */
    val currentMonths: List<MonthEntry>
        get() = timeline.firstOrNull { it.year == state.year }?.months ?: emptyList()

    fun attach(repository: GalleryRepository) {
        if (repo == null) {
            repo = repository
            memsOpen = repository.memsOpen()
            memsOn = repository.memsOn()
            eventsOn = repository.eventsOn()
            // While there is no address there is nothing to load: the screen shows
            // the instructions. A bad login or password, though, is a sign-in error
            // and must be shown in the feed, so we only check the address.
            if (!repository.hasAddress()) return
            reloadFacets()
            refresh(reset = true)
            loadMe()
            loadVAlbums()
        }
    }

    /**
     * A trace of the action in the server journal. It shows whether a tap reached
     * its handler: without it "the button does not work" and "the tap never
     * arrived" are the same thing.
     */
    private fun note(text: String) {
        val r = repo ?: return
        viewModelScope.launch(Dispatchers.IO) { r.note(text) }
    }

    /**
     * Re-read one's own rights. Needed because the admin edits the account on the
     * fly: uploads enabled — the person must get the folder, not "after a
     * restart". There is no point asking often, so there is a time latch;
     * returning to the app (onResume) asks without delay.
     */
    fun reloadMe(minGapMs: Long = 15_000L) {
        val now = System.currentTimeMillis()
        if (minGapMs > 0 && now - meAt < minGapMs) return
        meAt = now
        loadMe()
    }

    /** Find out whether the signed-in person is the admin: the server answers this in /api/me. */
    fun loadMe() {
        meAt = System.currentTimeMillis()
        val r = repo ?: return
        viewModelScope.launch {
            // A failed request is not "not an admin". An IP block (429), a network
            // flap or a 5xx used to switch the wrench off for good until an app
            // restart — the person was left without the admin panel and did not
            // know why. Now three attempts with a pause, and only an explicit
            // server answer changes the flag.
            var info: LoginResponse? = null
            var attempt = 0
            while (info == null && attempt < 3) {
                if (attempt > 0) delay(1500L * attempt)
                info = withContext(Dispatchers.IO) { r.meInfo() }
                attempt++
            }
            if (info == null) return@launch // спросить не удалось: оставляем как было
            // folders were hidden and are visible now (the admin enabled uploads or
            // cleared "albums only") — the folder list must be re-read, or the panel
            // opens empty until a manual refresh
            val foldersWere = showFolders
            info.user?.isAdmin?.let { isAdmin = it }
            info.user?.mustChange?.let { mustChange = it }
            // The media rights come ready-made: always true for the admin, a tick in
            // the account card for an ordinary person.
            albumsOnly = info.user?.albumsOnly == true && info.user?.isAdmin != true
            phoneUpload = info.user?.phoneUpload == true
            canHide = info.user?.isAdmin == true || info.canHide
            canDelete = info.user?.isAdmin == true || info.canDelete
            info.funnelKinds?.takeIf { it.isNotEmpty() }?.let { funnelKinds = it }
            if (!foldersWere && showFolders) reloadFacets()
        }
    }

    /**
     * Change one's own password on the first sign-in. The old one comes from the
     * settings: the person has just signed in with it, no reason to type it again.
     * Returns an error text or null.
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

    /** Whether an ordinary user is allowed the item: "everything enabled" allows all. */
    fun funnelAllows(code: String): Boolean = funnelKinds.contains("all") || funnelKinds.contains(code)

    /**
     * Enable or disable a funnel item for ordinary users (admin only).
     * Optimistic: local state first, then the request; on an error we roll back.
     *
     * "Everything" is the senior tick: enabled means all items are allowed and the
     * others are greyed out. Cleared — all items stay enabled but become
     * individually manageable.
     */
    fun setFunnelKind(
        code: String,
        enabled: Boolean,
    ) {
        val r = repo ?: return
        val before = funnelKinds
        val next =
            when {
                code == "hidden" -> {
                    // "Hidden" is a separate opt-in tick: "everything" does not include
                    // it, so it works even with "Everything" ticked
                    if (enabled) (before + "hidden").distinct() else before - "hidden"
                }
                code == "all" -> {
                    if (enabled) {
                        listOf("all") + before.filter { it == "hidden" }
                    } else {
                        FUNNEL_SUB.toList() + before.filter { it == "hidden" }
                    }
                }
                // while "everything" is on, the per-item ticks are disabled — leave them
                before.contains("all") -> return
                else -> {
                    val after = if (enabled) before + code else before - code
                    // we do not switch off the last item: a funnel without a single item
                    // is meaningless, so we fall back to "everything enabled"
                    if (after.isEmpty()) {
                        listOf("all")
                    } else {
                        after.sortedBy {
                            FUNNEL_SUB.indexOf(it).coerceAtLeast(9)
                        }
                    }
                }
            }
        if (next == before) return
        funnelKinds = next
        viewModelScope.launch {
            val (_, err) =
                withContext(Dispatchers.IO) {
                    r.saveSettings(AdminSettingsRequest(funnelKinds = next))
                }
            if (err != null) funnelKinds = before
        }
    }

    /**
     * @param ignoreSimilar a tap on the funnel or the sorting is a choice over the
     * whole library. Such a request must go to the ordinary feed, even if the
     * "similar" mode is still on for some reason: the screen used to stay on the
     * collection when things got out of sync, and only a restart helped.
     */
    fun refresh(
        reset: Boolean = true,
        ignoreSimilar: Boolean = false,
        force: Boolean = false,
    ) {
        val r = repo ?: return
        // re-read the rights along the way: the admin may have changed the account while the screen is open
        reloadMe()
        if (state.loading && !force) {
            // "show more" waits for the current answer: the offset matters to it
            note("refresh → очередь (reset=$reset)")
            pendingReset = reset
            return
        }
        if (force) {
            // "The last tap wins": a filter choice does not queue behind a request
            // that is no longer needed. A tap during loading used to be silently
            // postponed, and the screen looked dead until an app restart.
            feedJob?.cancel()
            pendingReset = null
        }
        val gen = ++feedGen
        note("refresh старт: no=$ignoreSimilar reset=$reset force=$force")
        feedJob =
            viewModelScope.launch {
                state = state.copy(loading = true, error = null)
                val auth = withContext(Dispatchers.IO) { r.ensureAuth() }
                // while we waited the person chose something else: this answer is not needed any more
                if (gen != feedGen) {
                    return@launch
                }
                if (auth != null) {
                    authError = auth
                    state = state.copy(loading = false, error = auth)
                    return@launch
                }
                authError = null
                val offset = if (reset) 0 else state.photos.size
                val page = withContext(Dispatchers.IO) { loadPage(r, offset, ignoreSimilar) }
                if (gen != feedGen) {
                    return@launch
                }
                if (page == null) {
                    state =
                        state.copy(
                            loading = false,
                            error =
                                if (state.query.isNotEmpty()) {
                                    t("Поиск не ответил", "Search did not respond")
                                } else {
                                    t("Сервер не отвечает", "Server is not responding")
                                },
                        )
                } else {
                    val merged =
                        if (reset) {
                            page.items
                        } else {
                            (state.photos + page.items).distinctBy { it.id }
                        }
                    // The year strip is computed by a separate request. After an upload
                    // from the phone it stayed stale: the "found" counter grew, while the
                    // date filter kept the old numbers.
                    if (reset) {
                        reloadFacets()
                        // the shelf lives on the main screen and changes with the day
                        loadMemories()
                        loadEvents()
                    }
                    state =
                        state.copy(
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
                            error =
                                if (merged.isEmpty() && similarId != null) {
                                    t("Похожего не нашлось", "Nothing similar found")
                                } else if (merged.isEmpty() && state.query.isNotEmpty()) {
                                    val where =
                                        when {
                                            state.month != null ->
                                                t(
                                                    " за ${MONTH_NAMES.getOrElse(state.month!! - 1) { "" }} ${state.year}",
                                                    " in ${Lang.month(state.month!!)} ${state.year}",
                                                )
                                            state.year != null -> t(" за ${state.year} год", " in ${state.year}")
                                            else -> ""
                                        }
                                    // We respect the funnel filter: "Videos" chosen — do not mix in photos.
                                    val scope =
                                        when (state.kind) {
                                            "photo" -> t(" среди фото", " among photos")
                                            "video" -> t(" среди видео", " among videos")
                                            else -> ""
                                        }
                                    t(
                                        "По запросу «${state.query}»$where ничего не нашлось$scope",
                                        "Nothing found for “${state.query}”$where$scope",
                                    )
                                } else {
                                    null
                                },
                        )
                }
                if (gen != feedGen) {
                    return@launch
                }
                pendingReset?.let {
                    pendingReset = null
                    refresh(it, ignoreSimilar = ignoreSimilar)
                }
            }
    }

    /**
     * The type filter in the server's terms. "Favourites" is not a kind but
     * ?fav=1: it holds both photos and videos, so it does not fit into one
     * parameter.
     */
    private val kindParam: String?
        get() = state.kind.takeIf { it == "photo" || it == "video" }

    private val favParam: Boolean?
        get() = if (state.kind == "fav") true else null

    /** Hidden files are not a kind either but a separate flag: photos and videos alike. */
    private val hiddenParam: Boolean?
        get() = if (state.kind == "hidden") true else null

    /** "With notes" is the fourth such flag: both photos and videos with text. */
    private val notesParam: Boolean?
        get() = if (state.kind == "notes") true else null

    /**
     * "Everything" (kind=all) — literally everything, including what was hidden by
     * hand and by models; the server gives that mode to the admin only. An empty
     * kind is "Photos and videos": the ordinary feed without hidden files.
     */
    private val scopeParam: String?
        get() = if (state.kind == "all") "all" else null

    /** "On this day" — only together with the day; the server needs the offset (it lives in UTC). */
    private val dayParam: String?
        get() = state.day.takeIf { it.isNotBlank() }

    private val tzParam: Int?
        get() =
            if (state.day.isNotBlank()) {
                (TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60000)
            } else {
                null
            }

    /**
     * A "clean" main screen: no search, folder, year, album or type. The "On this
     * day" shelf is shown only here: with a search, folder, year, month, album or
     * day it would be noise and would not match the filter.
     */
    private val cleanMain: Boolean
        get() =
            state.dir.isBlank() && state.query.isBlank() && state.place.isBlank() &&
                state.album == null && state.year == null && state.month == null &&
                state.day.isBlank() && state.kind.isBlank() && similarId == null

    /**
     * The feed already shows the default view: no folder, year, month, search,
     * album, place or type, and the sorting is "newest first". "Home" has nothing
     * to reset then.
     */
    private fun atDefaultView(): Boolean =
        state.dir.isBlank() &&
            state.year == null &&
            state.month == null &&
            state.query.isEmpty() &&
            state.sort == "taken_desc" &&
            state.kind.isBlank() &&
            state.album == null &&
            state.place.isBlank()

    /** The "Make an album?" tick in the settings: switched off — no shelf at all. */
    var eventsOn by mutableStateOf(true)
        private set

    /** The "On this day" tick in the settings. */
    var memsOn by mutableStateOf(true)
        private set

    /**
     * The "Make an album?" shelf collapsed into a narrow strip. This is a taste for
     * now, not a setting: removing it for good is the cross, and that lives in the
     * settings.
     */
    var eventsCollapsed by mutableStateOf(false)
        private set

    fun changeEventsCollapsed(value: Boolean) {
        eventsCollapsed = value
    }

    /**
     * Re-read the shelf ticks: they are set in the settings, while the view model
     * lives on and would otherwise show a shelf the person has just switched off.
     */
    fun reloadViewPrefs() {
        val r = repo ?: return
        val wasMems = memsOn
        val wasEvents = eventsOn
        memsOn = r.memsOn()
        eventsOn = r.eventsOn()
        if (!wasMems && memsOn && memories.isEmpty()) loadMemories()
        // The "Make an album?" tick is back — the suggestions themselves are
        // needed: without them the shelf has nothing to show, and the block did not
        // appear even after a feed refresh (the cross did not drop them, but a
        // fresh launch with the tick off did).
        if (!wasEvents && eventsOn && eventChips.isEmpty()) loadEvents()
    }

    /** The "Make an album?" shelf: only on a clean main screen and when there is something to offer. */
    val eventsVisible: Boolean
        get() = eventsOn && cleanMain && eventChips.isNotEmpty()

    val memoriesVisible: Boolean
        get() =
            memsOn && state.dir.isBlank() && state.query.isBlank() &&
                state.place.isBlank() && state.album == null &&
                state.year == null && state.month == null && state.day.isBlank() &&
                state.kind.isBlank() && similarId == null && memories.isNotEmpty()

    private suspend fun loadPage(
        r: GalleryRepository,
        offset: Int,
        ignoreSimilar: Boolean = false,
    ) = if (!ignoreSimilar && similarId != null) {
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
            // we send the sorting only when it is not the default: otherwise the
            // descriptive search must keep relevance on the server
            sort = state.sort.takeIf { it != "taken_desc" },
            valbum = state.album,
            place = state.place.ifBlank { null },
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
            place = state.place.ifBlank { null },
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
            state =
                state.copy(
                    loadingMore = false,
                    photos = (state.photos + more).distinctBy { it.id },
                    total = page?.total ?: state.total,
                    truncated = page?.truncated ?: false,
                )
        }
    }

    /**
     * Any filter turns "similar" off: the neighbours are computed over the whole
     * library, and a chosen folder with a year would only pretend to filter.
     */
    private fun dropSimilar(): Boolean {
        if (similarId == null) return false
        similarId = null
        similarName = ""
        return true
    }

    /**
     * Search: the string from the header. An empty string is the ordinary feed.
     * The date filter is NOT cleared: the query searches inside the chosen
     * year/month, and the year strip is recomputed for the query itself
     * (`/api/timeline?q=`).
     */
    fun setQuery(text: String) {
        dropSimilar()
        val q = text.trim()
        if (q == state.query) return
        // Typed text means searching by words, not "in this city"
        state = state.copy(query = q, place = "")
        reloadFacets()
        refresh(reset = true, force = true)
    }

    /** The type filter: everything / photos only / videos only / favourites. */
    fun setKind(code: String) {
        // A tap on the funnel is always a choice over the whole library. "Photos and
        // videos" does not change the kind, and the early return used to leave the
        // similar collection on screen; so we clear the mode and force the feed load.
        note("воронка: «$code» similar=${similarId != null} loading=${state.loading}")
        dropSimilar()
        if (state.kind != code) {
            state = state.copy(kind = code)
        }
        reloadFacets()
        refresh(reset = true, ignoreSimilar = true, force = true)
    }

    fun setSort(code: String) {
        // sorting does not work in "similar": the server has its own order. So a
        // tap here is also an exit to the ordinary feed.
        dropSimilar()
        if (state.sort != code) {
            state = state.copy(sort = code)
        }
        refresh(reset = true, ignoreSimilar = true, force = true)
    }

    /** A folder: tapping the same one again clears the filter. */
    fun toggleDir(path: String) {
        val next = if (state.dir == path) "" else path
        setDir(next)
    }

    /**
     * Folders by name at any depth. The folder dialog needs it: walking down a
     * tree of hundreds of directories by hand takes minutes.
     */
    suspend fun findFolders(text: String): List<Folder> {
        val r = repo ?: return emptyList()
        if (text.isBlank()) return emptyList()
        return r.folders(null, text.trim())
    }

    /** Go to a folder (an empty path is the root) — like clicking `.folder` in the web. */
    fun setDir(path: String) {
        dropSimilar()
        // no change of filter — do not bother the server
        if (state.dir == path && state.year == null && state.month == null &&
            state.album == null
        ) {
            return
        }
        // entering a folder always leaves the album: these are two different slices of the feed
        state =
            state.copy(
                dir = path,
                year = null,
                month = null,
                album = null,
                albumTitle = "",
                place = "",
            )
        reloadFacets()
        refresh(reset = true, force = true)
    }

    /**
     * From the photo viewer: show its folder in the feed.
     *
     * Unlike [setDir] we drop everything extra: the search, the funnel type, the
     * album and the years. Otherwise, after "show the folder", people landed in
     * emptiness — there is no video in the folder, while the funnel stayed on
     * "Videos".
     */
    fun openFolderFromViewer(path: String) {
        dropSimilar()
        state =
            state.copy(
                dir = path,
                year = null,
                month = null,
                album = null,
                albumTitle = "",
                query = "",
                kind = "",
            )
        reloadFacets()
        refresh(reset = true, force = true)
    }

    /**
     * From the file viewer: search everything shot in this city.
     *
     * The city travels as a separate `?place=` parameter: this is an exact
     * selection of "all photos shot here". A text search will not do — it mixes
     * in semantic matches and other cities. We drop the folder, the album and the
     * date: otherwise the selection runs "inside" a random month and comes back
     * empty.
     */
    fun openPlaceFromViewer(place: String) {
        dropSimilar()
        val q = place.trim()
        if (q.isEmpty()) return
        state =
            state.copy(
                dir = "",
                year = null,
                month = null,
                album = null,
                albumTitle = "",
                query = "",
                kind = "",
                place = q,
            )
        reloadFacets()
        refresh(reset = true, force = true)
    }

    /** The cross on the place crumb: back to the whole gallery. */
    fun clearPlace() {
        dropSimilar()
        if (state.place.isBlank()) return
        state = state.copy(place = "")
        reloadFacets()
        refresh(reset = true, force = true)
    }

    /** The id of the current selection — "＋ Album" from a place or a query. */
    suspend fun viewIds(): List<Long> {
        val r = repo ?: return emptyList()
        return withContext(Dispatchers.IO) {
            r.viewIds(
                q = state.query.ifBlank { null },
                dir = state.dir.ifBlank { null },
                year = state.year,
                month = state.month,
                kind = kindParam,
                valbum = state.album,
                place = state.place.ifBlank { null },
            )
        }
    }

    /**
     * From the file viewer: move the feed to its date (year plus month).
     *
     * We drop everything else — same as entering a folder from the viewer: the
     * search, the funnel, the folder and the album. Otherwise one easily lands in
     * emptiness: there is no video in this month, while the funnel stayed on
     * "Videos".
     */
    fun openDateFromViewer(
        year: Int,
        month: Int,
    ) {
        dropSimilar()
        if (month !in 1..12) return
        state =
            state.copy(
                dir = "",
                album = null,
                albumTitle = "",
                query = "",
                kind = "",
                place = "",
                year = year,
                month = month,
            )
        reloadFacets()
        refresh(reset = true, force = true)
    }

    /**
     * From the viewer: show similar frames.
     *
     * We drop the filters — the neighbours are computed over the whole library. A
     * kept year or folder would silently cut half of them, and the person would
     * decide there is nothing similar.
     */
    fun openSimilar(p: Photo) {
        similarId = p.id
        similarName = p.displayTitle.ifBlank { t("фото", "photo") }
        state =
            state.copy(
                dir = "",
                year = null,
                month = null,
                day = "",
                album = null,
                albumTitle = "",
                query = "",
                kind = "",
                place = "",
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
     * The "On this day" shelf: what was shot on the same day in past years.
     * We pass the offset explicitly — the server lives in UTC and without it the
     * day shifts.
     */
    fun loadMemories() {
        val r = repo ?: return
        if (!memoriesVisible && memories.isNotEmpty()) {
            // the conditions are gone — do not show the shelf, but do not throw the
            // photos away either: coming back to the main screen should not reload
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
     * The "Make an album?" shelf. The server decides what to offer: events are
     * computed by dates and places, and what is already collected or declined does
     * not surface.
     */
    fun loadEvents() {
        val r = repo ?: return
        if (!cleanMain && eventChips.isNotEmpty()) return
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { r.eventChips(20) }
            eventChips = list
        }
    }

    /** "Make it": the server creates the album and returns its name. */
    suspend fun acceptEvent(key: String): EventAcceptResponse? {
        val r = repo ?: return null
        val res = withContext(Dispatchers.IO) { r.acceptEvent(key) }
        if (res != null && res.ok) {
            // the event went into an album — it must leave the shelf at once, without
            // waiting for the next visit to the main screen
            eventChips = eventChips.filterNot { it.key == key }
            loadEvents()
            loadVAlbums()
        }
        return res
    }

    /** "Not needed": a refusal, not a deletion. The files stay in place. */
    fun skipEvent(key: String) {
        val r = repo ?: return
        eventChips = eventChips.filterNot { it.key == key }
        viewModelScope.launch(Dispatchers.IO) { r.skipEvent(key) }
    }

    /** A tap on a year card (or "All"): the feed for that day, optionally with a year. */
    fun openMemoryDay(
        day: String,
        year: Int?,
    ) {
        dropSimilar()
        if (day.isBlank()) return
        state =
            state.copy(
                day = day,
                year = year,
                month = null,
                dir = "",
                album = null,
                albumTitle = "",
                query = "",
                kind = "",
                place = "",
            )
        reloadFacets()
        refresh(reset = true, force = true)
    }

    /** A day crumb: back to the ordinary feed. */
    fun clearDay() {
        dropSimilar()
        if (state.day.isBlank()) return
        state = state.copy(day = "", year = null, month = null)
        refresh(reset = true, force = true)
    }

    /** Go one level up. */
    fun goUp() {
        val idx = state.dir.lastIndexOf('/')
        setDir(if (idx > 0) state.dir.substring(0, idx) else "")
    }

    /** A year: tapping again clears the filter and the months. */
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

    /** A month: tapping again clears it. */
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

    // ---------------- virtual albums (collections)

    /** Re-read the collection list: counters and covers change after every edit. */
    fun loadVAlbums() {
        val r = repo ?: return
        viewModelScope.launch {
            val d = withContext(Dispatchers.IO) { r.vAlbumsData() }
            vAlbums = d.list
            hiddenVAlbums = d.hidden
        }
    }

    /**
     * Hide someone else's album locally or restore it. null — success.
     * If the open one was hidden, the feed goes back to the common list.
     */
    suspend fun hideAlbum(
        album: VAlbum,
        on: Boolean,
    ): String? {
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

    /** Open an album: this is a feed filter, not a separate screen. */
    fun openAlbum(album: VAlbum) {
        dropSimilar()
        state =
            state.copy(
                album = album.id,
                albumTitle = album.displayName,
                dir = "",
                year = null,
                month = null,
                place = "",
            )
        reloadFacets()
        refresh(reset = true, force = true)
    }

    /** Leave the album — back to all photos. */
    fun closeAlbum() {
        if (state.album == null) return
        state = state.copy(album = null, albumTitle = "")
        reloadFacets()
        refresh(reset = true, force = true)
    }

    /** Create an album: (the new album, error). The list is refreshed on success. */
    suspend fun createAlbum(
        title: String,
        shared: Boolean,
    ): Pair<VAlbum?, String?> {
        val r = repo ?: return null to t("Нет подключения к серверу", "No connection to the server")
        val name = title.trim()
        if (name.isEmpty()) return null to t("Введите название", "Enter a title")
        val res = withContext(Dispatchers.IO) { r.createVAlbum(name, shared) }
        if (res.second == null) loadVAlbums()
        return res
    }

    /** Put files into an album. null — success, otherwise an error text. */
    suspend fun addToAlbum(
        albumId: Long,
        ids: List<Long>,
    ): String? {
        if (ids.isEmpty()) return null
        val r = repo ?: return t("Нет подключения к серверу", "No connection to the server")
        val err = withContext(Dispatchers.IO) { r.addToAlbum(albumId, ids.toList()) }
        if (err == null) {
            loadVAlbums()
            // we added to the album that is open now — its contents changed
            if (state.album == albumId) refresh(reset = true, force = true)
        }
        return err
    }

    /** Remove files from the open album (the files stay on disk). */
    suspend fun removeFromAlbum(
        albumId: Long,
        ids: List<Long>,
    ): String? {
        if (ids.isEmpty()) return null
        val r = repo ?: return t("Нет подключения к серверу", "No connection to the server")
        val err = withContext(Dispatchers.IO) { r.removeFromAlbum(albumId, ids.toList()) }
        if (err == null) {
            forgetMany(ids)
            loadVAlbums()
        }
        return err
    }

    /** Rename an album. null — success; the name is updated locally at once. */
    suspend fun renameAlbum(
        albumId: Long,
        title: String,
    ): String? {
        val r = repo ?: return t("Нет подключения к серверу", "No connection to the server")
        val (err, name) = withContext(Dispatchers.IO) { r.renameVAlbum(albumId, title) }
        if (err == null) {
            if (name != null) {
                vAlbums =
                    vAlbums.map {
                        if (it.id == albumId) it.copy(title = name) else it
                    }
                // the open album is named in the crumbs — the new name goes there too
                if (state.album == albumId) {
                    state = state.copy(albumTitle = name)
                }
            }
            loadVAlbums()
        }
        return err
    }

    /**
     * Open your album to everyone or close it again. null — success.
     * The list is re-read: it will appear or disappear for other users too.
     */
    suspend fun setAlbumShared(
        albumId: Long,
        on: Boolean,
    ): String? {
        val r = repo ?: return t("Нет подключения к серверу", "No connection to the server")
        val err = withContext(Dispatchers.IO) { r.shareVAlbum(albumId, on) }
        if (err == null) {
            vAlbums =
                vAlbums.map {
                    if (it.id == albumId) it.copy(visibleAll = on) else it
                }
            loadVAlbums()
        }
        return err
    }

    /** Delete a whole album. The files stay in place. */
    suspend fun deleteAlbum(albumId: Long): String? {
        val r = repo ?: return t("Нет подключения к серверу", "No connection to the server")
        val err = withContext(Dispatchers.IO) { r.deleteVAlbum(albumId) }
        if (err == null) {
            if (state.album == albumId) closeAlbum()
            loadVAlbums()
        }
        return err
    }

    /** Home — the fullest reset: folder, year, month, search, sorting. */
    fun goHome() {
        // "Home" also means leaving "similar". The early return used to look only
        // at the filters: in a collection they are empty, and the home button did
        // nothing although someone else's neighbours were on screen.
        note(
            "домик: similar=${similarId != null} loading=${state.loading} " +
                "dir=${state.dir.ifBlank { "-" }} kind=${state.kind.ifBlank { "-" }}",
        )
        val wasSimilar = dropSimilar()
        if (!wasSimilar && atDefaultView()) {
            return
        }
        state =
            state.copy(
                dir = "",
                year = null,
                month = null,
                query = "",
                sort = "taken_desc",
                kind = "",
                album = null,
                albumTitle = "",
                place = "",
            )
        reloadFacets()
        refresh(reset = true, force = true)
    }

    /** Years, folders and albums for the filter strips. */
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
            // Years, folders and albums are three independent NAS requests. They
            // used to run strictly one after another, and the "home" waited for
            // their sum: on a cold cache that is two or three seconds instead of the
            // longest of the three.
            val tlJob =
                async(Dispatchers.IO) {
                    r.timeline(
                        dir = state.dir.ifBlank { null },
                        q = state.query.ifBlank { null },
                        kind = kindParam,
                        fav = favParam,
                        hidden = hiddenParam,
                        notes = notesParam,
                        scope = scopeParam,
                        valbum = state.album,
                        place = state.place.ifBlank { null },
                    )
                }
            // The folder list is the children of the current folder (`?parent=`), like the web.
            val fdJob = async(Dispatchers.IO) { r.folders(state.dir.ifBlank { null }) }
            // The funnel counters: we do not show them during a search — they are about
            // the whole section, not the found items, and would be confused with "found N".
            val cntJob =
                async(Dispatchers.IO) {
                    if (state.query.isNotBlank()) {
                        emptyMap()
                    } else {
                        r.kindCounts(
                            dir = state.dir.ifBlank { null },
                            year = state.year,
                            month = state.month,
                            valbum = state.album,
                        )
                    }
                }
            // Folder albums change only on a scan or an upload, so we fetch them once
            // per session instead of on every filter choice.
            val alJob =
                if (albums.isEmpty()) {
                    async(Dispatchers.IO) { r.albums() }
                } else {
                    null
                }
            var tl = tlJob.await()
            // the server builds the timeline by file name; for a semantic query it can
            // be empty — then we show the general year list so a date can still be picked
            if (tl.isEmpty() && state.query.isNotBlank()) {
                tl =
                    withContext(Dispatchers.IO) {
                        r.timeline(
                            dir = state.dir.ifBlank { null },
                            kind = kindParam,
                            fav = favParam,
                            hidden = hiddenParam,
                            notes = notesParam,
                            scope = scopeParam,
                            valbum = state.album,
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

    /** The phone could not play the video — ask the server for a compatible copy. */
    fun requestVideoFix(id: Long) {
        val r = repo ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { r.ensureVideoFix(id) }
        }
    }

    /** Notes of this photo. Empty when the server is unreachable: an empty list does not lie. */
    suspend fun photoNotes(photo: Photo): List<PhotoNote> {
        val r = repo ?: return emptyList()
        return withContext(Dispatchers.IO) { r.notes(photo.id) }
    }

    /** Create, fix or delete a note. null — the server did not accept it. */
    suspend fun saveNote(
        photo: Photo,
        text: String?,
        note: Long?,
        delete: Boolean,
    ): List<PhotoNote>? {
        val r = repo ?: return null
        val res = withContext(Dispatchers.IO) { r.saveNote(photo.id, text, note, delete) }
        if (res == null || res.error != null) return null
        return res.notes
    }

    /**
     * The heart in the viewer: toggle the favourite.
     *
     * The list is refreshed at once without waiting for the answer: the server is
     * the only source of truth, but the delay on the NAS is noticeable, and without
     * optimistic rendering the heart "sticks". If the request failed, we put it
     * back. Returns the new state, or null when the server did not answer.
     */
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
     * Hide the file from everyone or bring it back (admin only).
     * null — success, otherwise a ready error text. The flag is set at once so the
     * eye does not blink: a request to the NAS takes fractions of a second, but the
     * eye notices.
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
     * Editing the shot date (admin only). date is "YYYY-MM-DDTHH:MM" by the
     * phone's clock, reset = true — take the date from the file. null — success,
     * otherwise an error text. After success we update both ts and the ready ISO
     * string: the caption, the year and the month for jumping by date are drawn
     * from it.
     */
    suspend fun editDate(
        photo: Photo,
        date: String?,
        reset: Boolean = false,
    ): String? {
        val r = repo ?: return t("Нет подключения к серверу", "No connection to the server")
        val res = withContext(Dispatchers.IO) { r.setPhotoDate(photo.id, date, reset) }
        if (res.error == null) markDate(photo.id, res.ts, res.date)
        return res.error
    }

    /** Put the new date everywhere this file is held. */
    private fun markDate(
        id: Long,
        ts: Double?,
        date: String?,
    ) {
        if (ts == null && date == null) return
        state =
            state.copy(
                photos =
                    state.photos.map {
                        if (it.id == id) it.copy(ts = ts ?: it.ts, date = date ?: it.date) else it
                    },
            )
    }

    /**
     * Hide or restore the selected files in bulk. null — success, otherwise an
     * error text. The flags are set at once: the action panel closes instantly
     * instead of after a few seconds while the NAS updates the rows.
     */
    suspend fun setHiddenMany(
        ids: List<Long>,
        on: Boolean,
    ): String? {
        if (ids.isEmpty()) return null
        val r = repo ?: return t("Нет подключения к серверу", "No connection to the server")
        for (id in ids) markHidden(id, on)
        val err = withContext(Dispatchers.IO) { r.setHiddenMany(ids, on) }
        if (err != null) for (id in ids) markHidden(id, !on)
        return err
    }

    /** Delete the selected files in bulk. null — success, otherwise an error text. */
    suspend fun deleteMany(ids: List<Long>): String? {
        if (ids.isEmpty()) return null
        val r = repo ?: return t("Нет подключения к серверу", "No connection to the server")
        val err = withContext(Dispatchers.IO) { r.deletePhotos(ids) }
        if (err == null) forgetMany(ids)
        return err
    }

    /** Remove several files from the feed at once — with a single recount of the counters. */
    fun forgetMany(ids: List<Long>) {
        if (ids.isEmpty()) return
        val gone = ids.toSet()
        val left = state.photos.filterNot { it.id in gone }
        val removed = state.photos.size - left.size
        state = state.copy(photos = left, total = (state.total - removed).coerceAtLeast(0))
        reloadFacets()
    }

    private fun markHidden(
        id: Long,
        on: Boolean,
    ) {
        state =
            state.copy(
                photos =
                    state.photos.map {
                        if (it.id == id) it.copy(hidden = on) else it
                    },
            )
        // in the "Hidden" list the restored file disappears at once — as in "Favourites"
        if (state.kind == "hidden" && !on) forget(id)
    }

    /** Set the favourite flag everywhere this file is held. */
    private fun markFav(
        id: Long,
        on: Boolean,
    ) {
        state =
            state.copy(
                photos =
                    state.photos.map {
                        if (it.id == id) it.copy(fav = on) else it
                    },
            )
        // a file removed from "Favourites" must leave the feed at once
        if (state.kind == "fav" && !on) forget(id)
    }

    /**
     * Delete a photo from the server. The file goes to the server's trash, the
     * database row is removed. null — success, otherwise a ready error text for
     * the dialog.
     */
    suspend fun delete(photo: Photo): String? {
        val r = repo ?: return t("Нет подключения к серверу", "No connection to the server")
        return withContext(Dispatchers.IO) { r.deletePhoto(photo.id) }
    }

    /** Remove the deleted photo from the list and recount the counters, years and folders. */
    fun forget(photoId: Long) {
        state =
            state.copy(
                photos = state.photos.filterNot { it.id == photoId },
                total = (state.total - 1).coerceAtLeast(0),
            )
        reloadFacets()
    }

    /**
     * The person signed out: we drop everything loaded under them, but do not knock
     * anywhere — there is no password any more, and any request would return 401.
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
        // signed in as another person — admin buttons go off at once, without waiting for /api/me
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

        private val MONTH_NAMES =
            arrayOf(
                "январь",
                "февраль",
                "март",
                "апрель",
                "май",
                "июнь",
                "июль",
                "август",
                "сентябрь",
                "октябрь",
                "ноябрь",
                "декабрь",
            )
    }
}
