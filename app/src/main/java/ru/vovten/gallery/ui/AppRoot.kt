package ru.vovten.gallery.ui

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.vovten.gallery.R
import ru.vovten.gallery.data.AlbumLink
import ru.vovten.gallery.data.ApiFactory
import ru.vovten.gallery.data.AskInfo
import ru.vovten.gallery.data.CrashLog
import ru.vovten.gallery.data.EventChip
import ru.vovten.gallery.data.Folder
import ru.vovten.gallery.data.GalleryRepository
import ru.vovten.gallery.data.MemoryYear
import ru.vovten.gallery.data.MonthEntry
import ru.vovten.gallery.data.Photo
import ru.vovten.gallery.data.Settings
import ru.vovten.gallery.data.ShareResponse
import ru.vovten.gallery.data.VAlbum
import ru.vovten.gallery.logic.albumFolders
import ru.vovten.gallery.logic.fmtNum
import kotlin.math.roundToInt

internal enum class Tab { PHOTOS, SETTINGS, ADMIN }

/** The height of the folders window: three rows, then its own scroll. */
private val FOLDER_PANEL_MAX = 118.dp

private val MONTHS: List<String>
    get() = Lang.months()

private val SORTS: List<Pair<String, String>>
    get() =
        listOf(
            "taken_desc" to t("Сначала новые", "Newest first"),
            "taken_asc" to t("Сначала старые", "Oldest first"),
            "name_asc" to t("По имени", "By name"),
            "size_desc" to t("По размеру", "By size"),
        )

@Composable
fun AppRoot(viewModel: GalleryViewModel) {
    val state = viewModel.state
    val context = LocalContext.current
    var tab by remember { mutableStateOf(Tab.PHOTOS) }
    // Whether there is a server address. Kept in state so the screen switches itself
    // right after the address is saved.
    var hasAddress by remember { mutableStateOf(Settings.hasAddress(context)) }
    var viewing by remember { mutableStateOf<Photo?>(null) }
    var shareTarget by remember { mutableStateOf<Photo?>(null) }
    var shareResult by remember { mutableStateOf<ShareResponse?>(null) }
    var shareBusy by remember { mutableStateOf(false) }

    // ---- the search line: lives in the header, like #searchForm in the web version
    var searchText by remember { mutableStateOf("") }
    // ---- folders are hidden by default, expanded with the 📁 button — like body.folders-collapsed
    var foldersOpen by rememberSaveable { mutableStateOf(false) }
    // ---- collections live in their own panel under their own 🖼 button: they used
    // to share one window with the folders, and only three rows were left for album
    // management. They open one at a time — otherwise the grid slides down.
    var albumsOpen by rememberSaveable { mutableStateOf(false) }
    // "back" on the main screen: the first time we warn, the second time we exit.
    // exitArmed lives exactly as long as the hint is shown.
    var exitArmed by remember { mutableStateOf(false) }
    var exitHint by remember { mutableStateOf(false) }
    val voiceLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.StartActivityForResult(),
        ) { result ->
            val said =
                result.data
                    ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                    ?.firstOrNull()
            if (!said.isNullOrBlank()) {
                searchText = said
                viewModel.setQuery(said)
            }
        }

    // The last crash — to the server: it is Vova's device, the stack trace is needed
    // here. Auto-offering to upload photos is gone: uploading is enabled only with a
    // tick in the settings, deliberately.
    LaunchedEffect(Unit) {
        if (Settings.hasAddress(context)) {
            CrashLog.flush(context)
            // the version — into the server journal: otherwise one cannot tell which APK is installed
            CrashLog.hello(context)
        }
    }

    // the pause after the end of typing — a value from the settings (1.5 s by default)
    var searchDelay by remember { mutableStateOf(Settings.searchDelayMs(context)) }
    var debounceReady by remember { mutableStateOf(false) }
    LaunchedEffect(searchText) {
        if (!debounceReady) {
            debounceReady = true
            return@LaunchedEffect
        }
        delay(searchDelay)
        viewModel.setQuery(searchText)
    }

    Box(Modifier.fillMaxSize()) {
        // the system "back" from the settings and the admin section — to the gallery
        BackHandler(enabled = tab != Tab.PHOTOS) { tab = Tab.PHOTOS }

        // The phone's "back" button closed the app with one press: a miss past "home"
        // cost a restart and a lost place in the feed. Now the first time — a hint in
        // the middle, the second within 1.4 s — exit.
        val activity = context as? Activity
        BackHandler(
            enabled = tab == Tab.PHOTOS && hasAddress && !viewModel.mustChange,
        ) {
            if (exitArmed) {
                activity?.finish()
            } else {
                exitArmed = true
                exitHint = true
            }
        }
        LaunchedEffect(exitHint) {
            if (exitHint) {
                delay(1400)
                exitHint = false
                exitArmed = false
            }
        }

        // there is no bottom panel any more: navigation is entirely in the toolbar
        when {
            // There is no address at all — a short instruction and one button instead of
            // an empty grid. If there is an address but the login/password are bad, that
            // is already a sign-in error and is shown as text in the feed itself.
            !hasAddress && tab != Tab.SETTINGS ->
                SetupScreen(
                    onOpenSettings = { tab = Tab.SETTINGS },
                )

            // A temporary password from the admin section: the server closes everything
            // but the password change, so we cover the whole app, not with a dialog.
            viewModel.mustChange -> PwdGateScreen(viewModel)

            tab == Tab.PHOTOS ->
                PhotosTab(
                    state = state,
                    viewModel = viewModel,
                    searchText = searchText,
                    onSearchText = { searchText = it },
                    onVoice = {
                        val intent =
                            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (Lang.isRu) "ru-RU" else "en-US")
                                putExtra(RecognizerIntent.EXTRA_PROMPT, t("Что искать?", "What to search?"))
                                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                            }
                        try {
                            voiceLauncher.launch(intent)
                        } catch (e: Exception) {
                            // there is no recogniser — we stay with the keyboard
                        }
                    },
                    onOpen = { viewing = it },
                    onLoadMore = { viewModel.loadMore() },
                    foldersOpen = foldersOpen,
                    onToggleFolders = {
                        foldersOpen = !foldersOpen
                        if (foldersOpen) albumsOpen = false
                    },
                    albumsOpen = albumsOpen,
                    onToggleAlbums = {
                        albumsOpen = !albumsOpen
                        if (albumsOpen) foldersOpen = false
                    },
                    onHome = {
                        // home = a full reset to the root: folder, year, month, search
                        viewModel.goHome()
                        if (searchText.isNotEmpty()) searchText = ""
                        foldersOpen = false
                        albumsOpen = false
                    },
                    onSettings = { tab = Tab.SETTINGS },
                    onAdmin = { tab = Tab.ADMIN },
                )

            tab == Tab.ADMIN ->
                AdminScreen(
                    onBack = { tab = Tab.PHOTOS },
                    onChanged = { /* список учёток живёт внутри экрана */ },
                )

            else ->
                SettingsScreen(
                    onBack = {
                        tab = Tab.PHOTOS
                        // the shelf ticks could have changed: the shelf must disappear at once
                        viewModel.reloadViewPrefs()
                    },
                    onCredsChanged = {
                        // changed the address/login/password — we sign in again and refresh the feed
                        hasAddress = Settings.hasAddress(context)
                        searchText = ""
                        if (hasAddress) viewModel.resetAndRefresh()
                    },
                    onUploadEnabled = {
                        // a personal folder appeared on the server — we show it in the feed at once
                        viewModel.resetAndRefresh()
                    },
                    onDelayChanged = {
                        searchDelay = Settings.searchDelayMs(context)
                    },
                    // Signed out: we stay in the settings (there is nowhere else to enter a
                    // password), while the feed under this person is cleared.
                    onLogout = {
                        viewModel.loggedOut()
                        searchText = ""
                        viewing = null
                    },
                )
        }

        // The message lives 2.6 s and goes away by itself: 1.6 s is not enough to read
        // a short text while you are looking at a photo.
        LaunchedEffect(Notice.seq) {
            if (Notice.seq == 0) return@LaunchedEffect
            delay(2600)
            Notice.clear()
        }

        // ---- the photo viewer: a separate layer over the grid, the grid stays in memory
        // and does not lose its scroll position
        val opened = viewing
        if (opened != null) {
            ViewerScreen(
                photos = state.photos,
                start = opened,
                onClose = { viewing = null },
                onEndReached = { viewModel.loadMore() },
                onShare = { p ->
                    shareTarget = p
                    shareResult = null
                },
                canDelete = viewModel.canDelete,
                canHide = viewModel.canHide,
                canEditDate = viewModel.isAdmin,
                onDelete = { p -> viewModel.delete(p) },
                onToggleFav = { p -> viewModel.toggleFavorite(p) },
                onNotes = { p -> viewModel.photoNotes(p) },
                onSaveNote = { p, text, note, del -> viewModel.saveNote(p, text, note, del) },
                onToggleHidden = { p -> viewModel.toggleHidden(p) },
                onSetDate = { p, date, reset -> viewModel.editDate(p, date, reset) },
                onOpenFolder = { path ->
                    // "show the folder" — we leave the viewer for the main screen with the filter
                    viewModel.openFolderFromViewer(path)
                    viewing = null
                },
                onVideoFix = { id -> viewModel.requestVideoFix(id) },
                // "albums only": the "📁 folder" line would lead to an empty feed
                showFolder = viewModel.showFolders,
                onOpenPlace = { place ->
                    // "show everything from there" — we leave the viewer for the feed with a search by city
                    viewModel.openPlaceFromViewer(place)
                    searchText = place
                    viewing = null
                    tab = Tab.PHOTOS
                },
                onSimilar = { p ->
                    // "similar" — we leave the viewer for the neighbours feed
                    viewModel.openSimilar(p)
                    viewing = null
                    tab = Tab.PHOTOS
                },
                onOpenDate = { year, month ->
                    // "show this day" — the feed moves to the year and month of the file
                    viewModel.openDateFromViewer(year, month)
                    viewing = null
                    tab = Tab.PHOTOS
                },
                onDeleted = { p ->
                    // the neighbour stays open: the next photo, and if the last one was
                    // deleted — the previous one. The list is empty → we close the viewer.
                    val list = viewModel.state.photos
                    val idx = list.indexOfFirst { it.id == p.id }
                    val next = list.getOrNull(idx + 1) ?: list.getOrNull(idx - 1)
                    viewModel.forget(p.id)
                    viewing = next
                },
            )
        }

        // The "Saving…" plate — as the last layer, over any screen: it counts the
        // network rather than the screen, so it works in dialogs too, and in the
        // settings, and in the admin section.
        SavingOverlay()

        // "Press again to exit": in the middle over the grid. We do not let taps
        // through — otherwise an accidental touch during the hint would open a photo.
        if (exitHint) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) { detectTapGestures { } },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    t("Ещё раз — выход", "Press again to exit"),
                    color = WebColors.Text,
                    fontSize = 14.sp,
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(WebColors.Panel.copy(alpha = 0.95f))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }

        val target = shareTarget
        if (target != null) {
            LaunchedEffect(target.id) {
                shareBusy = true
                shareResult = viewModel.share(target)
                shareBusy = false
            }
            ShareSheet(
                photo = target,
                link = shareResult?.url,
                daysLeft = shareResult?.daysLeft ?: 0,
                busy = shareBusy,
                onClose = {
                    shareTarget = null
                    shareResult = null
                },
            )
        }

        // The message — at the bottom of the screen and on a backing. In the middle it
        // ran into the "Saving…" spinner and the two texts merged into one; and without
        // a backing the light letters got lost on a light frame.
        val noticeAlpha by animateFloatAsState(
            targetValue = if (Notice.text.isEmpty()) 0f else 1f,
            animationSpec = tween(durationMillis = if (Notice.text.isEmpty()) 220 else 120),
            label = "notice",
        )
        if (noticeAlpha > 0f) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 96.dp)
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(WebColors.Panel.copy(alpha = 0.96f))
                    .border(1.dp, WebColors.Line, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 9.dp)
                    .alpha(noticeAlpha),
            ) {
                Text(
                    Notice.text,
                    color = WebColors.Text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterialApi::class)
@Composable
private fun PhotosTab(
    state: UiState,
    viewModel: GalleryViewModel,
    searchText: String,
    onSearchText: (String) -> Unit,
    onVoice: () -> Unit,
    onOpen: (Photo) -> Unit,
    onLoadMore: () -> Unit,
    foldersOpen: Boolean,
    onToggleFolders: () -> Unit,
    albumsOpen: Boolean,
    onToggleAlbums: () -> Unit,
    onHome: () -> Unit,
    onSettings: () -> Unit,
    onAdmin: () -> Unit,
) {
    val gridState = rememberLazyGridState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // ---- selection mode, like in Google Photos: a long press on a tile turns it on,
    // the circles appear on all tiles, a counter and "All" on top, the action panel at
    // the bottom. Admin only: only they can delete and hide.
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var confirmBulkDelete by remember { mutableStateOf(false) }
    var bulkBusy by remember { mutableStateOf(false) }

    // ---- albums: null — the dialog is closed, an empty list — "create a new one",
    // otherwise it is the ids that must be put into the chosen album
    var albumPick by remember { mutableStateOf<List<Long>?>(null) }
    var albumBusy by remember { mutableStateOf(false) }
    // The default name for "an album from the selection": the place or the query the
    // person came from. null — the ordinary tile selection, no hint.
    var albumSuggest by remember { mutableStateOf<String?>(null) }
    var albumToDelete by remember { mutableStateOf<VAlbum?>(null) }

    /** Settings of one's own album: open to everyone or only to the owner again. */
    var albumSettings by remember { mutableStateOf<VAlbum?>(null) }

    fun exitSelection() {
        selecting = false
        selected = emptySet()
    }

    // One message for the whole app — a light text in the middle (see Notice).
    // The old names are kept: there are many calls, and they all want the same thing.
    fun toast(text: String) = Notice.say(text)

    fun notice(text: String) = Notice.say(text)

    fun runHideMany(hide: Boolean) {
        val ids = selected.toList()
        if (ids.isEmpty() || bulkBusy) return
        scope.launch {
            bulkBusy = true
            val err = viewModel.setHiddenMany(ids, hide)
            bulkBusy = false
            if (err != null) {
                toast(err)
            } else {
                exitSelection()
                toast(
                    if (hide) {
                        t("Скрыто: ${ids.size}", "Hidden: ${ids.size}")
                    } else {
                        t("Возвращено: ${ids.size}", "Restored: ${ids.size}")
                    },
                )
            }
        }
    }

    fun runDeleteMany() {
        val ids = selected.toList()
        if (ids.isEmpty() || bulkBusy) return
        scope.launch {
            bulkBusy = true
            val err = viewModel.deleteMany(ids)
            bulkBusy = false
            confirmBulkDelete = false
            if (err != null) {
                toast(err)
            } else {
                exitSelection()
                toast(t("Удалено: ${ids.size}", "Deleted: ${ids.size}"))
            }
        }
    }

    // admin rights lost — we exit the selection, the buttons are not for us
    // (the selection is now available to everyone: albums are not an admin amusement,
    // so the exit on a rights change was removed — otherwise a guest would lose the
    // selection for no reason)

    // ---------------- albums

    /** Put the selected files into an album from the list. */
    fun runAddToAlbum(album: VAlbum) {
        val ids = albumPick ?: return
        if (ids.isEmpty() || albumBusy) return
        scope.launch {
            albumBusy = true
            val err = viewModel.addToAlbum(album.id, ids)
            albumBusy = false
            if (err != null) {
                toast(err)
            } else {
                albumPick = null
                exitSelection()
                toast(t("В «${album.displayName}»: ${ids.size}", "To “${album.displayName}”: ${ids.size}"))
            }
        }
    }

    /** Create an album right in the dialog. The selected files go inside at once. */
    fun runCreateAlbum(
        title: String,
        shared: Boolean,
    ) {
        if (albumBusy) return
        val ids = albumPick ?: emptyList()
        scope.launch {
            albumBusy = true
            val (album, err) = viewModel.createAlbum(title, shared)
            if (album == null || err != null) {
                albumBusy = false
                toast(err ?: t("Не удалось создать альбом", "Could not create the album"))
                return@launch
            }
            if (ids.isEmpty()) {
                albumBusy = false
                albumPick = null
                // from the albums panel: we open the created one at once
                viewModel.openAlbum(album)
                return@launch
            }
            val addErr = viewModel.addToAlbum(album.id, ids)
            albumBusy = false
            albumPick = null
            exitSelection()
            if (addErr != null) {
                toast(addErr)
            } else {
                toast(t("В «${album.displayName}»: ${ids.size}", "To “${album.displayName}”: ${ids.size}"))
            }
        }
    }

    /** Remove the selected files from the open album (the files stay on disk). */
    fun runRemoveFromAlbum() {
        val albumId = state.album ?: return
        val ids = selected.toList()
        if (ids.isEmpty() || albumBusy) return
        scope.launch {
            albumBusy = true
            val err = viewModel.removeFromAlbum(albumId, ids)
            albumBusy = false
            if (err != null) {
                toast(err)
            } else {
                exitSelection()
                toast(t("Убрано из альбома: ${ids.size}", "Removed from the album: ${ids.size}"))
            }
        }
    }

    fun runDeleteAlbum(album: VAlbum) {
        if (albumBusy) return
        scope.launch {
            albumBusy = true
            val err = viewModel.deleteAlbum(album.id)
            albumBusy = false
            albumToDelete = null
            if (err != null) {
                toast(err)
            } else {
                toast(t("Альбом удалён", "Album deleted"))
            }
        }
    }

    // the months of the chosen year: expanded by default, can be collapsed
    var monthsOpen by rememberSaveable { mutableStateOf(true) }
    // another year was chosen — we expand the months again
    LaunchedEffect(state.year) {
        if (state.year != null) monthsOpen = true
    }

    // swipe down = refresh (the standard solution instead of a ↻ button)
    val refreshing = state.loading && state.photos.isNotEmpty()
    val pullState =
        rememberPullRefreshState(
            refreshing = refreshing,
            onRefresh = { viewModel.refresh() },
        )

    // changed the filter/search/sorting — we return to the start of the feed
    // similarId in the keys: entering "similar" from the viewer does not change any
    // filter, and the feed stayed scrolled where the person left it — the new
    // neighbours started from the middle, as if nothing had opened.
    LaunchedEffect(
        state.dir,
        state.year,
        state.month,
        state.day,
        state.query,
        state.sort,
        state.kind,
        state.album,
        viewModel.similarId,
    ) {
        gridState.scrollToItem(0)
        // a different set of files — the previous selection does not apply to it
        selecting = false
        selected = emptySet()
    }

    // the filter header is ONE heading element of the grid, so it scrolls away with the photos
    val filterHeaderCount = 1
    LaunchedEffect(gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index, state.photos.size) {
        val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        if (last >= filterHeaderCount + state.photos.size - 12 && state.photos.isNotEmpty()) onLoadMore()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(WebColors.Bg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // the system "back" in selection mode clears the selection instead of closing the screen
        BackHandler(enabled = selecting) { exitSelection() }

        // ---------------- the rigid header: toolbar + search
        // (in selection mode the "N selected" line takes its place)
        if (selecting) {
            SelectionBar(
                count = selected.size,
                allSelected = state.photos.isNotEmpty() && selected.size == state.photos.size,
                onClose = { exitSelection() },
                onAll = {
                    selected =
                        if (state.photos.isNotEmpty() && selected.size == state.photos.size) {
                            emptySet()
                        } else {
                            state.photos.map { it.id }.toSet()
                        }
                },
            )
        } else {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(WebColors.Bg)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Home,
                        contentDescription = t("В начало", "Home"),
                        // Blue only on the main screen: an open album is no longer the
                        // beginning, and a highlighted home button there was misleading.
                        tint =
                            if (state.dir.isBlank() && state.album == null &&
                                state.year == null && state.month == null &&
                                state.query.isEmpty() && state.place.isBlank()
                            ) {
                                WebColors.Accent
                            } else {
                                WebColors.Muted
                            },
                        modifier = Modifier.size(22.dp).clickable { onHome() },
                    )
                    Spacer(Modifier.width(14.dp))
                    // the order Vova asked for: home → funnel → strips → folders
                    KindMenu(
                        current = state.kind,
                        isAdmin = viewModel.isAdmin,
                        allowed = viewModel.funnelKinds,
                        counts = viewModel.kindCounts,
                        onPick = { viewModel.setKind(it) },
                    )
                    Spacer(Modifier.width(14.dp))
                    SortMenu(
                        current = state.sort,
                        onPick = { viewModel.setSort(it) },
                    )
                    // "albums only": the person has no folders on disk, the panel would be
                    // empty — we do not show the button at all
                    if (viewModel.showFolders) {
                        Spacer(Modifier.width(14.dp))
                        FoldersToggle(
                            open = foldersOpen,
                            // blue both when the panel is expanded and when the folder filter
                            // is on — otherwise one cannot see that not everything is shown
                            active = state.dir.isNotBlank(),
                            onClick = onToggleFolders,
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    AlbumsToggle(
                        open = albumsOpen,
                        active = state.album != null,
                        onClick = onToggleAlbums,
                    )
                    Spacer(Modifier.weight(1f))
                    // the wrench — admin only: the list of accounts and accesses. The icon
                    // itself is smaller than the gear, but the target for a finger is bigger.
                    if (viewModel.isAdmin) {
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onAdmin() },
                            contentAlignment = Alignment.Center,
                        ) {
                            WrenchIcon(
                                tint = WebColors.Muted,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    Icon(
                        Icons.Filled.Settings,
                        contentDescription = t("Настройки", "Settings"),
                        tint = WebColors.Muted,
                        modifier = Modifier.size(22.dp).clickable { onSettings() },
                    )
                }
                Spacer(Modifier.height(8.dp))
                TextField(
                    value = searchText,
                    onValueChange = onSearchText,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    placeholder = {
                        Text(
                            t("Имя человека или описание фото…", "Person name or photo description…"),
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    leadingIcon = null,
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (searchText.isNotEmpty()) {
                                Icon(
                                    Icons.Filled.Clear,
                                    contentDescription = t("Очистить", "Clear"),
                                    tint = WebColors.Muted,
                                    modifier =
                                        Modifier
                                            .size(20.dp)
                                            .clickable {
                                                onSearchText("")
                                                viewModel.setQuery("")
                                            },
                                )
                                Spacer(Modifier.width(10.dp))
                            }
                            Icon(
                                painterResource(R.drawable.ic_mic),
                                contentDescription = t("Голосовой поиск", "Voice search"),
                                tint = if (searchText.isEmpty()) WebColors.Muted else WebColors.Accent,
                                modifier =
                                    Modifier
                                        .size(20.dp)
                                        .clickable { onVoice() },
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(9.dp),
                    colors =
                        TextFieldDefaults.colors(
                            focusedContainerColor = WebColors.Panel2,
                            unfocusedContainerColor = WebColors.Panel2,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent,
                            focusedTextColor = WebColors.Text,
                            unfocusedTextColor = WebColors.Text,
                            cursorColor = WebColors.Accent,
                            focusedPlaceholderColor = WebColors.Muted,
                            unfocusedPlaceholderColor = WebColors.Muted,
                        ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions =
                        KeyboardActions(onSearch = {
                            viewModel.setQuery(searchText)
                        }),
                )
            }
        }

        // ---------------- the grid: the date filter is its first element, scrolls up
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            if (state.loading && state.photos.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = WebColors.Accent)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 110.dp),
                    state = gridState,
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .pullRefresh(pullState),
                ) {
                    item(key = "filter", span = { GridItemSpan(maxLineSpan) }) {
                        FilterHeader(
                            state = state,
                            viewModel = viewModel,
                            monthsOpen = monthsOpen,
                            onToggleMonths = { monthsOpen = !monthsOpen },
                            foldersOpen = foldersOpen,
                            albumsOpen = albumsOpen,
                            onNewAlbum = {
                                albumPick = emptyList()
                                albumSuggest = null
                            },
                            onDeleteAlbum = { albumToDelete = it },
                            onAlbumSettings = { albumSettings = it },
                            onAlbumFromView = {
                                // we take the id of the whole selection from the server: the
                                // feed has only the first page, while the album must be
                                // assembled from everything
                                scope.launch {
                                    val ids = viewModel.viewIds()
                                    if (ids.isEmpty()) {
                                        // a silent tap is a dead end: we say it is empty
                                        toast(t("В выборке нет файлов", "Nothing in this selection"))
                                    } else {
                                        albumSuggest = state.place.ifBlank { state.query }
                                        albumPick = ids
                                    }
                                }
                            },
                        )
                    }

                    // "Make an album?": collection suggestions, only on a clean main screen
                    if (viewModel.eventsVisible) {
                        item(key = "events", span = { GridItemSpan(maxLineSpan) }) {
                            EventBand(
                                chips = viewModel.eventChips,
                                collapsed = viewModel.eventsCollapsed,
                                onCollapse = { viewModel.changeEventsCollapsed(it) },
                                onClose = {
                                    // the cross = drop the tick in the settings, otherwise
                                    // the shelf would come back after a restart
                                    Settings.setEventsOn(context, false)
                                    viewModel.reloadViewPrefs()
                                    notice(
                                        t(
                                            "Вернуть можно в настройках",
                                            "You can turn it back on in settings",
                                        ),
                                    )
                                },
                                onAccept = { chip ->
                                    scope.launch {
                                        val res = viewModel.acceptEvent(chip.key)
                                        if (res == null || !res.ok) {
                                            toast(t("Не получилось собрать альбом", "Could not build the album"))
                                        } else {
                                            toast(t("Готово: «${res.title}» · ${res.added}", "Done: “${res.title}” · ${res.added}"))
                                        }
                                    }
                                },
                                onSkip = { chip -> viewModel.skipEvent(chip.key) },
                            )
                        }
                    }

                    // "On this day": the shelf under the header, only on a clean main screen
                    if (viewModel.memoriesVisible) {
                        item(key = "mems", span = { GridItemSpan(maxLineSpan) }) {
                            MemoryBand(
                                day = viewModel.memoriesDay,
                                total = viewModel.memoriesTotal,
                                years = viewModel.memories,
                                open = viewModel.memsOpen,
                                onOpen = { d, y -> viewModel.openMemoryDay(d, y) },
                                onOpenChange = { viewModel.changeMemsOpen(it) },
                                onClose = {
                                    Settings.setMemsOn(context, false)
                                    viewModel.reloadViewPrefs()
                                    notice(
                                        t(
                                            "Вернуть можно в настройках",
                                            "You can turn it back on in settings",
                                        ),
                                    )
                                },
                            )
                        }
                    }

                    if (state.photos.isEmpty()) {
                        item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text =
                                    state.error ?: if (state.album != null) {
                                        t(
                                            "В альбоме пока пусто — выделите файлы и нажмите «В альбом»",
                                            "The album is empty — select files and tap “To album”",
                                        )
                                    } else if (state.kind == "fav") {
                                        t(
                                            "В избранном пока пусто — откройте файл и нажмите ♥",
                                            "No favorites yet — open a file and tap ♥",
                                        )
                                    } else if (state.kind == "notes") {
                                        t(
                                            "Заметок пока нет — откройте файл и добавьте текст",
                                            "No notes yet — open a file and add text",
                                        )
                                    } else {
                                        t("Ничего не найдено", "Nothing found")
                                    },
                                color = WebColors.Muted,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(top = 24.dp),
                            )
                        }
                    }

                    items(state.photos, key = { it.id }) { photo ->
                        PhotoTile(
                            photo = photo,
                            selecting = selecting,
                            checked = photo.id in selected,
                            onClick = {
                                if (selecting) {
                                    // in selection mode a tap = tick or untick
                                    selected =
                                        if (photo.id in selected) {
                                            selected - photo.id
                                        } else {
                                            selected + photo.id
                                        }
                                } else {
                                    onOpen(photo)
                                }
                            },
                            onLongClick = {
                                // a long press turns selection on — now for everyone: albums
                                // are collected not only by the admin
                                selecting = true
                                selected = selected + photo.id
                            },
                        )
                    }
                }
            }

            // a ring in the centre instead of a ring at the screen edge
            RefreshSpinner(rememberHeldRefreshing(refreshing))
        }

        // ---------------- the action panel over the selection (like in Google Photos)
        if (selecting) {
            val chosen = state.photos.filter { it.id in selected }
            // if everything selected is already hidden — we offer to restore it, and vice versa
            val willHide = chosen.isEmpty() || chosen.any { !it.hidden }
            BulkBar(
                count = selected.size,
                hideLabel = if (willHide) t("Скрыть", "Hide") else t("Показать", "Show"),
                willHide = willHide,
                busy = bulkBusy || albumBusy,
                // The right to hide and the right to delete are not the same thing and not
                // "admin". A person with hide permission used to see only "To album" in
                // the multi-selection, although they could hide a single photo.
                canHide = viewModel.isAdmin || viewModel.canHide,
                canDelete = viewModel.isAdmin || viewModel.canDelete,
                inAlbum = state.album != null,
                onAlbum = {
                    albumPick = selected.toList()
                    albumSuggest = null
                },
                onRemoveFromAlbum = { runRemoveFromAlbum() },
                onHide = { runHideMany(willHide) },
                onDelete = { confirmBulkDelete = true },
            )
        }
    }

    if (confirmBulkDelete) {
        val n = selected.size
        AlertDialog(
            onDismissRequest = { if (!bulkBusy) confirmBulkDelete = false },
            title = {
                Text(
                    if (n == 1) {
                        t("Удалить файл?", "Delete this file?")
                    } else {
                        t("Удалить файлы: $n?", "Delete $n files?")
                    },
                )
            },
            text = {
                Text(
                    t(
                        "Файлы уедут в корзину на сервере — оттуда их ещё можно вернуть.",
                        "The files go to the server trash — you can still restore them from there.",
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { runDeleteMany() },
                    enabled = !bulkBusy,
                ) { Text(t("Удалить", "Delete"), color = Color(0xFFFF6B6B)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmBulkDelete = false },
                    enabled = !bulkBusy,
                ) { Text(t("Отмена", "Cancel")) }
            },
        )
    }

    // ---- the albums dialog: both choosing an existing one and creating a new one
    albumPick?.let { ids ->
        AlbumPickerDialog(
            albums = viewModel.vAlbums,
            count = ids.size,
            canShare = viewModel.isAdmin,
            busy = albumBusy,
            suggestedTitle = albumSuggest.orEmpty(),
            onCreate = { title, shared -> runCreateAlbum(title, shared) },
            onPick = { runAddToAlbum(it) },
            onDismiss = {
                if (!albumBusy) {
                    albumPick = null
                    albumSuggest = null
                }
            },
        )
    }

    // ---- deleting an album (the photos themselves stay in place)
    albumToDelete?.let { a ->
        AlertDialog(
            onDismissRequest = { if (!albumBusy) albumToDelete = null },
            title = { Text(t("Удалить альбом?", "Delete the album?")) },
            text = {
                Text(
                    t(
                        "«${a.displayName}» исчезнет из подборок. Сами фото останутся в галерее.",
                        "“${a.displayName}” will be removed. The photos themselves stay in the gallery.",
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = { runDeleteAlbum(a) }, enabled = !albumBusy) {
                    Text(t("Удалить", "Delete"), color = Color(0xFFFF6B6B))
                }
            },
            dismissButton = {
                TextButton(onClick = { albumToDelete = null }, enabled = !albumBusy) {
                    Text(t("Отмена", "Cancel"))
                }
            },
        )
    }

    // The album settings: so far only one — "visible to everyone". The tick is saved
    // at once, there is no "Save" button: this is a property, not a form.
    val setAlbum = albumSettings
    if (setAlbum != null) {
        AlbumSettingsDialog(
            album = setAlbum,
            onHide = {
                scope.launch {
                    val err = viewModel.hideAlbum(setAlbum, true)
                    albumSettings = null
                    toast(
                        if (err != null) {
                            err
                        } else {
                            t(
                                "Альбом скрыт — вернуть можно в настройках",
                                "Album hidden — you can restore it in settings",
                            )
                        },
                    )
                }
            },
            onToggle = { on ->
                scope.launch {
                    val err = viewModel.setAlbumShared(setAlbum.id, on)
                    if (err != null) {
                        toast(err)
                    } else {
                        albumSettings = setAlbum.copy(visibleAll = on)
                        toast(
                            if (on) {
                                t("Альбом открыт всем", "Album is visible to everyone")
                            } else {
                                t("Альбом снова только ваш", "The album is private again")
                            },
                        )
                    }
                }
            },
            onRename = { text -> viewModel.renameAlbum(setAlbum.id, text) },
            onDelete = {
                albumSettings = null
                albumToDelete = setAlbum
            },
            onDismiss = { albumSettings = null },
        )
    }
}

/**
 * Choosing an album for the selected files — and creating a new one along the way.
 * There is no separate screen: an album is a label, not a place on disk.
 */
@Composable
private fun AlbumPickerDialog(
    albums: List<VAlbum>,
    count: Int,
    canShare: Boolean,
    busy: Boolean,
    suggestedTitle: String = "",
    onCreate: (title: String, shared: Boolean) -> Unit,
    onPick: (VAlbum) -> Unit,
    onDismiss: () -> Unit,
) {
    // The default name for "an album from the selection": the place or the query. The
    // person will correct it, but there is no need to invent from scratch.
    var title by remember { mutableStateOf(suggestedTitle) }
    var shared by remember { mutableStateOf(false) }
    val titleFocus = remember { FocusRequester() }
    // "+ New" was opened — the cursor goes into the field at once: there is no point
    // in aiming a finger at an empty field every time. When adding to an existing
    // album we do not raise the keyboard, there one first chooses the album.
    LaunchedEffect(Unit) {
        if (count == 0) {
            delay(180)
            runCatching { titleFocus.requestFocus() }
        }
    }
    // The name must not coincide with an existing one (case-insensitive): two "Рыбки"
    // cannot be told apart on the shelf. The server checks too — in case of a race.
    val dup =
        albums.firstOrNull {
            title.isNotBlank() &&
                (it.title ?: "").trim().equals(title.trim(), ignoreCase = true)
        }
    // The same folders as on the shelf and in the admin section: one long shelf as a
    // single sheet made one scroll at random. Collapsed by default.
    val groups = remember(albums) { albumFolders(albums.map { it.displayName }) }
    var openFolders by rememberSaveable { mutableStateOf(listOf<String>()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (count > 0) {
                    t("В альбом: $count", "To album: $count")
                } else {
                    t("Новый альбом", "New album")
                },
            )
        },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                // The field and "Create" — on top, above the album list. They used to
                // stand under the list, and on a long shelf they had to be looked for by
                // scrolling: the person opened the dialog and did not see where to write.
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(t("Название альбома", "Album title")) },
                    singleLine = true,
                    enabled = !busy,
                    isError = dup != null,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .focusRequester(titleFocus),
                )
                if (dup != null) {
                    Text(
                        t(
                            "Альбом «${dup.displayName}» уже есть — введите другое имя",
                            "Album “${dup.displayName}” already exists — pick another name",
                        ),
                        color = Color(0xFFFF6B6B),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (canShare) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { shared = !shared }
                            .padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = shared,
                            onCheckedChange = { shared = it },
                            enabled = !busy,
                        )
                        Text(t("Общий для всех", "Shared with everyone"), fontSize = 13.sp)
                    }
                }
                TextButton(
                    onClick = { onCreate(title, shared) },
                    enabled = title.isNotBlank() && dup == null && !busy,
                ) {
                    Text(
                        if (count > 0) {
                            t("Создать и добавить", "Create and add")
                        } else {
                            t("Создать", "Create")
                        },
                    )
                }

                // The list of existing albums — below: it is needed only when the files
                // are added to a ready-made album.
                if (count > 0) {
                    Spacer(Modifier.height(6.dp))
                    HorizontalDivider(color = WebColors.Line)
                    Spacer(Modifier.height(8.dp))
                    val one: @Composable (VAlbum, Boolean) -> Unit = { a, nested ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = if (nested) 14.dp else 0.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = a.canEdit && count > 0 && !busy) { onPick(a) }
                                .padding(vertical = 9.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(if (a.shared) "📚" else "🖼", fontSize = 13.sp)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                a.displayName,
                                color = if (a.canEdit) WebColors.Text else WebColors.Muted,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (a.count > 0) {
                                Text(fmtNum(a.count), color = WebColors.Muted, fontSize = 12.sp)
                            }
                        }
                    }
                    groups.forEach { g ->
                        if (g.key.isNotEmpty() && g.indexes.size > 1) {
                            val open = g.key in openFolders
                            AlbumFolderHeader(
                                title = g.key,
                                count = g.indexes.size,
                                open = open,
                                hasActive = false,
                            ) {
                                openFolders =
                                    if (open) {
                                        openFolders - g.key
                                    } else {
                                        openFolders + g.key
                                    }
                            }
                            if (open) g.indexes.forEach { i -> one(albums[i], true) }
                        } else {
                            one(albums[g.indexes[0]], false)
                        }
                    }
                    if (albums.isEmpty()) {
                        Text(
                            t("Альбомов пока нет", "No albums yet"),
                            color = WebColors.Muted,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(vertical = 6.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text(t("Закрыть", "Close")) }
        },
    )
}

/**
 * The selection mode line: ✕, how many are selected, "All" / "Clear all".
 * Replaces the ordinary header with the search — like the top panel in Google Photos.
 */
@Composable
private fun SelectionBar(
    count: Int,
    allSelected: Boolean,
    onClose: () -> Unit,
    onAll: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(WebColors.Bg)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .height(52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.Clear,
            contentDescription = t("Отменить выбор", "Cancel selection"),
            tint = WebColors.Text,
            modifier =
                Modifier
                    .size(22.dp)
                    .clickable { onClose() },
        )
        Spacer(Modifier.width(16.dp))
        Text(
            if (count == 0) {
                t("Выберите файлы", "Select files")
            } else {
                t("Выбрано: $count", "Selected: $count")
            },
            color = WebColors.Text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.weight(1f))
        Text(
            if (allSelected) t("Снять все", "Clear all") else t("Все", "All"),
            color = WebColors.Accent,
            fontSize = 14.sp,
            modifier =
                Modifier
                    .clickable { onAll() }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
        )
    }
}

/** The bottom action panel over the selection: to album, hide/show and delete. */
@Composable
private fun BulkBar(
    count: Int,
    hideLabel: String,
    willHide: Boolean,
    busy: Boolean,
    canHide: Boolean,
    canDelete: Boolean,
    inAlbum: Boolean,
    onAlbum: () -> Unit,
    onRemoveFromAlbum: () -> Unit,
    onHide: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(WebColors.Panel)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // albums are a common feature, not an admin one: the folder — by a button
        BulkAction(
            label = t("В альбом", "To album"),
            tint = WebColors.Text,
            enabled = count > 0 && !busy,
            modifier = Modifier.weight(1f),
            onClick = onAlbum,
        ) {
            Icon(
                painterResource(R.drawable.ic_folder),
                contentDescription = null,
                tint = WebColors.Text,
                modifier = Modifier.size(22.dp),
            )
        }
        if (inAlbum) {
            BulkAction(
                label = t("Убрать", "Remove"),
                tint = WebColors.Text,
                enabled = count > 0 && !busy,
                modifier = Modifier.weight(1f),
                onClick = onRemoveFromAlbum,
            ) {
                Icon(
                    Icons.Filled.Clear,
                    contentDescription = null,
                    tint = WebColors.Text,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        if (canHide) {
            BulkAction(
                label = hideLabel,
                tint = WebColors.Text,
                enabled = count > 0 && !busy,
                modifier = Modifier.weight(1f),
                onClick = onHide,
            ) {
                HiddenEyeIcon(
                    hidden = willHide,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        if (canDelete) {
            BulkAction(
                label = t("Удалить", "Delete"),
                tint = Color(0xFFFF6B6B),
                enabled = count > 0 && !busy,
                modifier = Modifier.weight(1f),
                onClick = onDelete,
            ) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = null,
                    tint = Color(0xFFFF6B6B),
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun BulkAction(
    label: String,
    tint: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    Column(
        modifier
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.alpha(if (enabled) 1f else 0.45f)) { icon() }
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            color = tint,
            fontSize = 12.sp,
            modifier = Modifier.alpha(if (enabled) 1f else 0.45f),
        )
    }
}

/** The selection circle on a tile: empty — not selected, filled with ✓ — selected. */
@Composable
internal fun SelectCircle(
    checked: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .size(22.dp)
            .background(
                if (checked) WebColors.Accent else Color.Black.copy(alpha = 0.35f),
                CircleShape,
            )
            .border(1.5.dp, if (checked) WebColors.Accent else Color.White, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Text(
                "✓",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/**
 * The date filter block: crumbs, the year strip and the months.
 * Lives as the first element of the grid — that is, scrolls together with the photos.
 */
@Composable
private fun FilterHeader(
    state: UiState,
    viewModel: GalleryViewModel,
    monthsOpen: Boolean,
    onToggleMonths: () -> Unit,
    foldersOpen: Boolean,
    albumsOpen: Boolean,
    onNewAlbum: () -> Unit,
    onDeleteAlbum: (VAlbum) -> Unit,
    onAlbumSettings: (VAlbum) -> Unit,
    onAlbumFromView: () -> Unit,
) {
    val selectedYear = state.year
    // the folders window is three rows by default, can be expanded twofold — like the months
    var foldersExpanded by rememberSaveable { mutableStateOf(false) }
    // The albums have a different little arrow: the list has no scroll of its own, so
    // here it hides the rows entirely (like the ⌄ of folders in the web).
    var albumsListOpen by rememberSaveable { mutableStateOf(true) }

    Column(Modifier.fillMaxWidth()) {
        // the folders window is also part of the scrollable block, it goes away with
        // the dates. The collections moved to their own 🖼 window: in the shared one only
        // three rows were left for them,
        if (foldersOpen && viewModel.showFolders) {
            FolderPanel(
                dir = state.dir,
                folders = viewModel.folders,
                expanded = foldersExpanded,
                onToggleExpand = { foldersExpanded = !foldersExpanded },
                onUp = { viewModel.goUp() },
                onSelf = { viewModel.setDir(state.dir) },
                onPick = { path -> viewModel.setDir(path) },
                onFind = { text -> viewModel.findFolders(text) },
            )
            Spacer(Modifier.height(8.dp))
        } else if (albumsOpen) {
            AlbumsPanel(
                albums = viewModel.vAlbums,
                activeAlbum = state.album,
                open = albumsListOpen,
                onToggleOpen = { albumsListOpen = !albumsListOpen },
                onCollapse = { albumsListOpen = false },
                onOpenAlbum = { viewModel.openAlbum(it) },
                onNewAlbum = onNewAlbum,
                onAlbumSettings = onAlbumSettings,
            )
            Spacer(Modifier.height(8.dp))
        }

        Box(Modifier.padding(top = 4.dp, bottom = 7.dp)) {
            Crumbs(
                dir = state.dir,
                year = state.year,
                month = state.month,
                day = state.day,
                albumTitle = state.albumTitle,
                kind = state.kind,
                isAdmin = viewModel.isAdmin,
                similarName = viewModel.similarName,
                place = state.place,
                // the root crumb names the funnel and means "everything from the start":
                // it used to reset only the folder, and in "similar" a tap on the text
                // "Photos and video" did nothing at all
                onRoot = { viewModel.goHome() },
                onPickDir = { viewModel.setDir(it) },
                onClearYear = { viewModel.clearYear() },
                onClearMonth = { viewModel.clearMonth() },
                onClearDay = { viewModel.clearDay() },
                onClearAlbum = { viewModel.closeAlbum() },
                onClearSimilar = { viewModel.exitSimilar() },
                onClearPlace = { viewModel.clearPlace() },
            )
        }

        // the year strip (.timeline) — also when searching, otherwise the date cannot be chosen
        if (viewModel.timeline.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                item {
                    YearCard(
                        label = t("Все", "All"),
                        count = viewModel.timelineTotal,
                        active = state.year == null,
                    ) { viewModel.clearYear() }
                }
                items(viewModel.timeline) { y ->
                    YearCard(
                        label = y.year.toString(),
                        count = y.count,
                        active = state.year == y.year,
                    ) {
                        if (state.year == y.year) {
                            // a second tap on the active year — collapse/expand the months
                            onToggleMonths()
                        } else {
                            viewModel.toggleYear(y.year)
                        }
                    }
                }
            }
            Spacer(Modifier.height(7.dp))
        }

        // the months of the chosen year
        if (selectedYear != null) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(WebColors.Panel2)
                        .border(1.dp, WebColors.Line, RoundedCornerShape(7.dp))
                        .clickable { onToggleMonths() }
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        if (monthsOpen) "⌃" else "⌄",
                        color = if (monthsOpen) WebColors.Accent else WebColors.Muted,
                        fontSize = 12.sp,
                    )
                }
            }
            Spacer(Modifier.height(5.dp))

            if (monthsOpen && viewModel.currentMonths.isNotEmpty()) {
                MonthGrid(
                    months = viewModel.currentMonths,
                    activeMonth = state.month,
                    onPick = { viewModel.toggleMonth(it) },
                )
                Spacer(Modifier.height(7.dp))
            }
        }

        if (state.ask != null && state.query.isNotBlank()) {
            AskRow(state.ask, onClear = { viewModel.setQuery("") })
        }
        if (gridStatusText(state) != null) {
            StatusBar(state, onClearDir = { viewModel.setDir("") })
        }

        // "＋ Album" from the selection. It used to live inside the months block, and
        // that is drawn only when a year is chosen: a search without a year left one
        // without the button at all. Now it stands under the total line ("found · shown",
        // "names matched: N") — where the person has already read what was found.
        if (state.query.isNotBlank() || state.place.isNotBlank()) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(WebColors.Panel2)
                        .border(1.dp, WebColors.Line, RoundedCornerShape(7.dp))
                        .clickable { onAlbumFromView() }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        t("＋ Альбом", "＋ Album"),
                        color = WebColors.Text,
                        fontSize = 12.sp,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        Spacer(Modifier.height(4.dp))
    }
}

private fun gridStatusText(state: UiState): String? =
    when {
        // the error text is already shown in the grid itself — we do not duplicate it
        state.error != null -> null
        // the server understood the query as a person (possibly plus a description)
        state.person.isNotEmpty() -> personStatus(state)
        state.query.isNotEmpty() ->
            t(
                "найдено ${fmtNum(state.total)} · показано ${fmtNum(state.photos.size)}",
                "${fmtNum(state.total)} found · ${fmtNum(state.photos.size)} shown",
            )
        state.total > 0 ->
            t(
                "найдено ${fmtNum(state.total)} · показано ${fmtNum(state.photos.size)}",
                "${fmtNum(state.total)} found · ${fmtNum(state.photos.size)} shown",
            )
        else -> null
    }

/**
 * How the query was understood: "Person: тёща · «шашлыки» · 54". Separately from the
 * usual "found / shown" — a person and a description inside their photos are searched
 * differently.
 */
private fun personStatus(state: UiState): String {
    // "Mum's birthday": the date sets the frame, the meaning decides what to show first.
    // window — photos in the "date + week" window; month — there are none in the window,
    // so we took their photos for the birth month; day — shots of those days that look
    // like a holiday; wide — there is no date in the card.
    // There is no such person in "People" — we say so plainly, without advice.
    if (state.kinTerm.isNotEmpty() || state.notFound.isNotEmpty()) {
        val term = state.kinTerm.ifEmpty { state.notFound }
        return t("Не нашёл такого человека: «$term»", "No such person: “$term”")
    }
    // Birthday: no explanations about the algorithm — only how many were found.
    if (state.birthMissed || state.birthSem.isNotEmpty() ||
        state.birthLoose.isNotEmpty() || state.birthdays.isNotEmpty()
    ) {
        return if (state.total > 0) {
            t(
                "Найдено: ${fmtNum(state.total)}",
                "${fmtNum(state.total)} found",
            )
        } else {
            t("Ничего не найдено", "Nothing found")
        }
    }
    var label = t("Человек: ${state.person}", "Person: ${state.person}")
    if (state.personMany > 1) {
        label += t(" · имён совпало: ${state.personMany}", " · ${state.personMany} names matched")
    }
    if (state.personRest.isNotEmpty()) label += " · «${state.personRest}»"
    if (state.narrowMissed.isNotEmpty()) {
        return label +
            t(
                " · по «${state.narrowMissed}» не нашлось, показываю все",
                " · nothing for “${state.narrowMissed}”, showing all",
            )
    }
    return label + " · " + fmtNum(state.total)
}

/**
 * Breadcrumbs — like `.crumbs` in the web: grey text, links accented,
 * separators translucent, 13 px.
 */
@Composable
private fun Crumbs(
    dir: String,
    year: Int?,
    month: Int?,
    day: String,
    albumTitle: String,
    kind: String,
    isAdmin: Boolean,
    similarName: String,
    place: String,
    onRoot: () -> Unit,
    onPickDir: (String) -> Unit,
    onClearYear: () -> Unit,
    onClearMonth: () -> Unit,
    onClearDay: () -> Unit,
    onClearAlbum: () -> Unit,
    onClearSimilar: () -> Unit,
    onClearPlace: () -> Unit,
) {
    // The crumbs showed only the last folder: having gone two levels deep, the person
    // did not see where they came from. Now the whole chain from the disk root, every
    // link clickable — a jump of two levels up with one tap.
    // We trim a long chain from the beginning: "… › phone › 2026 › 11".
    val chain = dirChain(dir)
    val visible = if (chain.size > 3) chain.takeLast(3) else chain
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CrumbLink(
            rootCrumbText(kind, isAdmin),
            bold = dir.isBlank() && year == null && albumTitle.isEmpty(),
        ) { onRoot() }
        // an album is not a folder: we show it as a separate crumb with 🖼
        if (albumTitle.isNotEmpty()) {
            CrumbSep("›")
            CrumbLink("🖼 $albumTitle", bold = true) { onClearAlbum() }
        }
        if (chain.size > visible.size) {
            CrumbSep("›")
            CrumbLink("…", bold = false) { onPickDir(chain.first().second) }
        }
        visible.forEachIndexed { i, node ->
            CrumbSep("›")
            CrumbLink(node.first, bold = i == visible.lastIndex) { onPickDir(node.second) }
        }
        if (year != null) {
            CrumbSep("·")
            CrumbLink(year.toString(), bold = month == null) { onClearYear() }
            if (month != null) {
                CrumbSep("›")
                CrumbLink(MONTHS.getOrElse(month - 1) { month.toString() }, bold = true) {
                    onClearMonth()
                }
            }
        }
        // The place: the exact selection "everything shot here", the cross removes it
        if (place.isNotBlank()) {
            CrumbSep("›")
            CrumbLink("📍 " + place + " ✕", bold = true) { onClearPlace() }
        }
        // "Similar to …": a mode, not a filter — the cross brings the whole feed back
        if (similarName.isNotBlank()) {
            CrumbSep("›")
            CrumbLink(
                t("Похожие на «", "Similar to «") + similarName + "» ✕",
                bold = true,
            ) { onClearSimilar() }
        }
        // "On this day": its own crumb, because it is a number, not a month.
        if (day.isNotBlank()) {
            CrumbSep("›")
            CrumbLink(Lang.dayLabel(day) + " ✕", bold = true) { onClearDay() }
        }
    }
}

/**
 * The chain of folders along the path: ("vova", /photos/user/vova) → ("2024", …/2024).
 *
 * The first two parts of the path are technical — `photos` and the mount point
 * (`user`, `public`, `media`): a person thinks in the names of their folders, not in
 * entry points.
 */
private fun dirChain(dir: String): List<Pair<String, String>> {
    val parts = dir.trimEnd('/').split('/').filter { it.isNotEmpty() }
    if (parts.size < 3) return emptyList()
    val out = mutableListOf<Pair<String, String>>()
    var acc = ""
    parts.forEachIndexed { i, name ->
        acc += "/" + name
        if (i >= 2) out += name to acc
    }
    return out
}

@Composable
/**
 * The first crumb names what is chosen in the funnel: with "Video" written as
 * "All photos" is wrong — the person sees only video.
 */
private fun rootCrumbText(
    kind: String,
    isAdmin: Boolean,
): String =
    when (kind) {
        "photo" -> t("Фото", "Photos")
        "video" -> t("Видео", "Videos")
        "hidden" -> t("Скрытые", "Hidden")
        "fav" -> t("Избранное", "Favorites")
        "notes" -> t("С заметками", "With notes")
        // The root is named the same as the first item of the funnel: for the admin
        // "Photos and video" (that is everything but the hidden), for an ordinary person —
        // "All". "Photos and video" for everyone: the word "All" both confused and demanded
        // the letter ё, while this item means "everything visible" anyway, without the hidden.
        else -> t("Фото и видео", "Photos & videos")
    }

@Composable
private fun CrumbLink(
    text: String,
    bold: Boolean,
    onClick: () -> Unit,
) {
    Text(
        text,
        color = if (bold) WebColors.AccentText else WebColors.Accent,
        fontSize = 13.sp,
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            Modifier
                .clip(RoundedCornerShape(4.dp))
                .clickable { onClick() }
                .padding(horizontal = 2.dp, vertical = 2.dp),
    )
}

@Composable
private fun CrumbSep(s: String) {
    Text(
        s,
        color = WebColors.Muted.copy(alpha = 0.5f),
        fontSize = 13.sp,
        modifier = Modifier.padding(horizontal = 5.dp),
    )
}

/**
 * The type filter — a funnel, like `#kindBtn` in the web, but in the mobile style:
 * an icon in the toolbar + a drop-down menu. Accented when not "All" is chosen.
 */
@Composable
private fun KindMenu(
    current: String,
    isAdmin: Boolean,
    allowed: List<String>,
    /** How many files the item will give under the current filters; empty — no digits. */
    counts: Map<String, Int> = emptyMap(),
    onPick: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    // The triple "code — label — icon": the same symbols as in the web menu, so that
    // the item is recognised by the picture, not only by the word.
    // The first item: for the admin "Photos and video" (everything but the hidden), for
    // an ordinary person — "All". The hidden files are not given to them by rights, and
    // the clarification in the name only confused.
    // In the funnel — "All", in the crumb on the main screen — "Photos and video": that
    // is what Vova asked for. These are different places, and there is no confusion.
    val defLabel = t("Все", "All")
    val defIcon = R.drawable.ic_kind_all
    val all =
        listOf(
            Triple("", defLabel, defIcon),
            // "All" with the hidden shown — admin only
            Triple("all", t("Все", "All"), R.drawable.ic_kind_all),
            Triple("photo", t("Фото", "Photos"), R.drawable.ic_kind_photo),
            Triple("video", t("Видео", "Videos"), R.drawable.ic_kind_video),
            // by default only the admin sees the hidden; the item goes before the favourites
            Triple("hidden", t("Скрытые", "Hidden"), R.drawable.ic_kind_hidden),
            Triple("fav", t("Избранное", "Favorites"), R.drawable.ic_kind_fav),
            // "With notes" was removed from the menu (30.12): the item duplicated the search,
            // and a menu of seven rows read worse. The server still understands the
            // kind=notes code itself.
        )

    // The item code in the setting: for "All" it is an empty string, in the setting it is called "all".
    fun codeOf(kind: String) = if (kind.isBlank()) "all" else kind
    // "All" — the senior tick: on = everything is allowed (except the hidden), while the
    // individual ticks are grey and inactive.
    val allOn = allowed.contains("all")

    fun enabled(code: String) =
        when (code) {
            // "Hidden" — a separate opt-in tick, "all" does not turn it on
            "hidden" -> allowed.contains("hidden")
            "all" -> true
            else -> allOn || allowed.contains(code)
        }
    // An ordinary user sees only the allowed items. If the server is old and sent
    // nothing, allowed = ["all"] → everything is allowed.
    // "All" with the hidden shown — admin only: the hidden is not available to an
    // ordinary user, and the item would be a copy of the first one
    val options =
        if (isAdmin) {
            all
        } else {
            all.filter {
                it.first != "all" && enabled(codeOf(it.first))
            }
        }
    Box {
        Icon(
            painterResource(R.drawable.ic_filter),
            contentDescription = t("Тип файлов", "File type"),
            tint = if (current.isBlank()) WebColors.Muted else WebColors.Accent,
            // the funnel fills almost the whole canvas and looks bigger next to the
            // strips/folder — we shrink it a little so that the optics match
            modifier =
                Modifier
                    .size(18.dp)
                    .clickable { open = true },
        )
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.background(WebColors.Panel2),
        ) {
            options.forEach { (code, name, icon) ->
                val on = enabled(codeOf(code))
                DropdownMenuItem(
                    leadingIcon = {
                        Icon(
                            painterResource(icon),
                            contentDescription = null,
                            tint =
                                when {
                                    code == current -> WebColors.Accent
                                    // "Hidden" is not a "disabled" item but a separate tick:
                                    // there is no need to show it grey
                                    isAdmin && !on && code != "hidden" ->
                                        WebColors.Muted.copy(alpha = 0.55f)
                                    else -> WebColors.Muted
                                },
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                name,
                                fontSize = 14.sp,
                                color =
                                    when {
                                        code == current -> WebColors.Accent
                                        // for the admin "Hidden" is always of the normal colour: it
                                        // is not the same as an item forbidden by the setting
                                        isAdmin && !on && code != "hidden" -> WebColors.Muted
                                        else -> WebColors.Text
                                    },
                            )
                            // the digit on the right: one can see that "Photos and video" = "Photos" + "Video"
                            val n = counts[if (code.isEmpty()) "visible" else code]
                            if (n != null) {
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    fmtCount(n),
                                    fontSize = 12.sp,
                                    color = WebColors.Muted,
                                )
                            }
                        }
                    },
                    // The "what others see" ticks are gone — the idea was dropped, the
                    // funnel became an ordinary choice. Rights are handed out by the admin
                    // section, not by the filter menu.
                    onClick = {
                        open = false
                        // a disabled item is not available to an ordinary user
                        if (isAdmin || on) onPick(code)
                    },
                )
            }
        }
    }
}

/** 26958 → "26 958": digits in groups with a narrow space, like in the web. */
private fun fmtCount(n: Int): String {
    val s = n.toString()
    val out = StringBuilder()
    for ((i, ch) in s.withIndex()) {
        if (i > 0 && (s.length - i) % 3 == 0) out.append('\u00A0')
        out.append(ch)
    }
    return out.toString()
}

/**
 * Sorting — the standard pictogram (three strips).
 * Accented when the order differs from "newest first".
 */
@Composable
private fun SortMenu(
    current: String,
    onPick: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }

    Box {
        Icon(
            painterResource(R.drawable.ic_sort),
            contentDescription = t("Порядок фото", "Photo order"),
            tint = if (current == "taken_desc") WebColors.Muted else WebColors.Accent,
            modifier =
                Modifier
                    .size(22.dp)
                    .clickable { open = true },
        )
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.background(WebColors.Panel2),
        ) {
            SORTS.forEach { (code, name) ->
                DropdownMenuItem(
                    text = {
                        Text(
                            name,
                            fontSize = 14.sp,
                            color = if (code == current) WebColors.Accent else WebColors.Text,
                        )
                    },
                    onClick = {
                        open = false
                        onPick(code)
                    },
                )
            }
        }
    }
}

/** The 📁 button in the toolbar — like `.foldersBtn`: expanded or the filter is on — accented. */
@Composable
private fun FoldersToggle(
    open: Boolean,
    active: Boolean,
    onClick: () -> Unit,
) {
    Icon(
        painterResource(R.drawable.ic_folder),
        contentDescription = t("Папки", "Folders"),
        tint = if (open || active) WebColors.Accent else WebColors.Muted,
        modifier =
            Modifier
                .size(22.dp)
                .clickable { onClick() },
    )
}

/** The collections button: its own stack icon, so that it is not confused with folders. */
@Composable
private fun AlbumsToggle(
    open: Boolean,
    active: Boolean,
    onClick: () -> Unit,
) {
    Icon(
        painterResource(R.drawable.ic_album),
        contentDescription = t("Альбомы", "Albums"),
        tint = if (open || active) WebColors.Accent else WebColors.Muted,
        modifier =
            Modifier
                .size(22.dp)
                .clickable { onClick() },
    )
}

/**
 * The folders window — like `.folderbar` in the web, but about the disk: a separate
 * panel under the toolbar, two columns, its OWN vertical scroll, "↰ Up" when inside.
 * The collections live in the neighbouring window [AlbumsPanel] — they are edited by
 * hand, and they need air.
 * Hidden entirely by the 📁 button (body.folders-collapsed).
 */
@Composable
private fun FolderPanel(
    dir: String,
    folders: List<Folder>,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onUp: () -> Unit,
    onSelf: () -> Unit,
    onPick: (String) -> Unit,
    onFind: suspend (String) -> List<Folder>,
) {
    // search by name at any depth: in a tree of hundreds of directories, leafing
    // deeper by hand is a matter of minutes, while a person usually remembers the name
    var q by rememberSaveable { mutableStateOf("") }
    var found by remember { mutableStateOf<List<Folder>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    LaunchedEffect(q) {
        val text = q.trim()
        if (text.isEmpty()) {
            found = emptyList()
            searching = false
            return@LaunchedEffect
        }
        delay(350) // пауза после конца ввода, как у поиска фото
        searching = true
        found = onFind(text)
        searching = false
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(WebColors.Panel)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        // ---- folders on disk
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                t("Папки", "Folders") + if (folders.isEmpty()) "" else " · ${folders.size}",
                color = WebColors.Muted,
                fontSize = 11.sp,
                maxLines = 1,
            )
            // The search lives in the header — between "Folders · N" and the expand
            // arrow: a separate row ate the height of the list, and the right side was empty.
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = q,
                onValueChange = { q = it },
                singleLine = true,
                textStyle = TextStyle(color = WebColors.Text, fontSize = 12.sp),
                cursorBrush = SolidColor(WebColors.Accent),
                modifier =
                    Modifier
                        .weight(1f)
                        .height(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(WebColors.Panel2)
                        .border(1.dp, WebColors.Line, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp),
                decorationBox = { inner ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (q.isEmpty()) {
                                Text(
                                    t("Поиск папок…", "Search folders…"),
                                    color = WebColors.Muted,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            inner()
                        }
                        if (q.isNotEmpty()) {
                            Icon(
                                Icons.Filled.Clear,
                                contentDescription = t("Очистить", "Clear"),
                                tint = WebColors.Muted,
                                modifier =
                                    Modifier
                                        .size(14.dp)
                                        .clickable { q = "" },
                            )
                        }
                    }
                },
            )
            Spacer(Modifier.width(6.dp))
            // A 26 dp square — exactly like the "+" in the albums: two buttons in one
            // row of different heights read as sloppiness.
            Box(
                Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(WebColors.Panel2)
                    .border(1.dp, WebColors.Line, RoundedCornerShape(7.dp))
                    .clickable { onToggleExpand() },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (expanded) "\u2303" else "\u2304",
                    color = if (expanded) WebColors.Accent else WebColors.Muted,
                    fontSize = 15.sp,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = if (expanded) FOLDER_PANEL_MAX * 2 else FOLDER_PANEL_MAX)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val items =
                if (q.isNotBlank()) {
                    // in the results the whole path from the root is visible, otherwise "2024" says nothing
                    found.map { f ->
                        FolderRow("\ud83d\udcc1", f.rel ?: f.name, f.count, false) { onPick(f.path) }
                    }
                } else {
                    buildList<FolderRow> {
                        if (dir.isNotBlank()) {
                            add(FolderRow("\u21b0", t("Наверх", "Up"), null, false) { onUp() })
                            add(FolderRow("\ud83d\udcc1", t("Все альбомы", "All albums"), null, true) { onSelf() })
                        }
                        folders.forEach { f ->
                            add(FolderRow("\ud83d\udcc1", f.name, f.count, false) { onPick(f.path) })
                        }
                    }
                }
            // two columns, like in the web on a phone (flex-wrap)
            items.chunked(2).forEach { pair ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    pair.forEach { item ->
                        FolderItem(item, Modifier.weight(1f))
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            if (items.isEmpty()) {
                Text(
                    if (q.isNotBlank()) {
                        if (searching) {
                            t("Ищу…", "Searching…")
                        } else {
                            t("Папок с таким именем нет", "No folders with that name")
                        }
                    } else {
                        t("Нет папок с фото", "No folders with photos")
                    },
                    color = WebColors.Muted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }
        }
    }
}

/**
 * A name that does not fit entirely travels back and forth.
 *
 * An ellipsis in a narrow panel left three letters of the name — the album could not
 * be read. The speed is constant (≈25 dp/s), so a long name does not flash past the
 * eyes, while a short one does not move at all.
 */
@Composable
private fun AutoScrollText(
    text: String,
    color: Color,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    // false — the line travels by itself; true — it stays put until it is pulled by a
    // finger (that is how album names live: in a list of eight rows endless motion
    // irritates and makes it hard to hit the row with a finger).
    manual: Boolean = false,
) {
    // We measure the width of the text separately and WITHOUT constraints: onTextLayout
    // gives layout.width, and that is already clipped by the parent, so the overflow
    // always came out zero and the name did not travel.
    var boxW by remember { mutableStateOf(0) }
    val measurer = rememberTextMeasurer()
    val baseStyle = LocalTextStyle.current
    val textW =
        remember(text, fontSize) {
            measurer.measure(
                text = AnnotatedString(text),
                style = baseStyle.merge(TextStyle(fontSize = fontSize)),
                maxLines = 1,
                softWrap = false,
                constraints = Constraints(),
            ).size.width
        }
    val density = androidx.compose.ui.platform.LocalDensity.current
    // 8 dp of "air" after the last letter — like in a web marquee: without it the
    // text runs into the edge and breaks in the middle of a word.
    val gapPx = with(density) { 8.dp.toPx() }
    val overPx = (textW + gapPx - boxW).coerceAtLeast(0f)
    val shift = with(density) { overPx.toDp() }
    // The speed is constant — 75 dp per second: a short name travels slowly, a long
    // one does not turn into credits. Previously the duration hit a ceiling and the
    // speed jumped from row to row.
    if (manual) {
        // Pull left — we see the tail of the name; back to the right — the beginning.
        // We do not go past zero: there must be no empty space on the right.
        var offPx by remember(text) { mutableStateOf(0f) }
        Box(
            modifier
                .clipToBounds()
                .onSizeChanged { boxW = it.width }
                .draggable(
                    state =
                        rememberDraggableState { d ->
                            offPx = (offPx + d).coerceIn(-overPx, 0f)
                        },
                    orientation = Orientation.Horizontal,
                    // the line does not "catch up" with the finger at once: a tap on
                    // the name still opens the album
                    startDragImmediately = false,
                ),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text,
                color = color,
                fontSize = fontSize,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.offset { IntOffset(offPx.roundToInt(), 0) },
            )
        }
        return
    }
    val moveMs = (overPx / with(density) { 75.dp.toPx() } * 1000f).toInt()
    val cycle = (moveMs / 0.82f).toInt().coerceIn(1200, 60000)
    val transition = rememberInfiniteTransition(label = "albumName")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(cycle, easing = LinearEasing),
                // Forward only: back and forth reads as twitching, not as "the line
                // travels". The same logic as in the web.
                repeatMode = RepeatMode.Restart,
            ),
        label = "albumNameShift",
    )
    Box(
        modifier
            .clipToBounds()
            .onSizeChanged { boxW = it.width },
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text,
            color = color,
            fontSize = fontSize,
            maxLines = 1,
            softWrap = false,
            // the movement takes 82 % of the cycle: we stand for 9 % at the beginning
            // and 9 % at the end, so that the eye catches the first letter
            modifier =
                Modifier.offset(
                    x = -(shift * ((phase - 0.09f) / 0.82f).coerceIn(0f, 1f)),
                ),
        )
    }
}

/**
 * The collections window — a separate panel under its own 🖼 button.
 *
 * Its own collapsing (expanded to six rows by default: albums are what is edited
 * most often) and its own scroll. Folders are not mixed in here: these are different
 * ways of arranging photos, and together they did not fit.
 */
@Composable
private fun AlbumsPanel(
    albums: List<VAlbum>,
    activeAlbum: Long?,
    /** Whether the list is expanded; it can be collapsed with the arrow in the header — like folders. */
    open: Boolean,
    onToggleOpen: () -> Unit,
    /** Collapse the list: we call it when the person has already chosen a collection. */
    onCollapse: () -> Unit,
    onOpenAlbum: (VAlbum) -> Unit,
    onNewAlbum: () -> Unit,
    onAlbumSettings: (VAlbum) -> Unit,
) {
    // Search by name: the albums are all loaded already, so we filter locally —
    // without a request for every letter.
    var q by rememberSaveable { mutableStateOf("") }
    val shown =
        if (q.isBlank()) {
            albums
        } else {
            albums.filter { a ->
                a.displayName.lowercase().contains(q.trim().lowercase())
            }
        }
    // We gather similar collections into folders by the same rule as in the admin
    // section ("Новый год · 2009" + "Новый год · 2012" → the folder "Новый год"). The
    // search filters the list before grouping — otherwise the not-found ones would hang in the folder.
    val groups = remember(shown) { albumFolders(shown.map { it.displayName }) }
    // Open folders — one list of keys and an ordinary toggle. Two sets ("open" and
    // "closed") once drifted apart already: the state lied.
    // Everything is collapsed by default — Vova asked for that on 01.01.
    var openFolders by rememberSaveable { mutableStateOf(listOf<String>()) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(WebColors.Panel)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                t("Альбомы", "Albums") + if (albums.isEmpty()) "" else " · ${albums.size}",
                color = WebColors.Muted,
                fontSize = 11.sp,
                maxLines = 1,
            )
            // The search field — in the same place as for folders: between the title and the buttons.
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = q,
                onValueChange = { q = it },
                singleLine = true,
                textStyle = TextStyle(color = WebColors.Text, fontSize = 12.sp),
                cursorBrush = SolidColor(WebColors.Accent),
                modifier =
                    Modifier
                        .weight(1f)
                        .height(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(WebColors.Panel2)
                        .border(1.dp, WebColors.Line, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp),
                decorationBox = { inner ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (q.isEmpty()) {
                                Text(
                                    t("Поиск альбомов…", "Search albums…"),
                                    color = WebColors.Muted,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            inner()
                        }
                        if (q.isNotEmpty()) {
                            Icon(
                                Icons.Filled.Clear,
                                contentDescription = t("Очистить", "Clear"),
                                tint = WebColors.Muted,
                                modifier =
                                    Modifier
                                        .size(14.dp)
                                        .clickable { q = "" },
                            )
                        }
                    }
                },
            )
            Spacer(Modifier.width(6.dp))
            // "+" instead of "+ New": the word took half of the header away from the search
            Box(
                Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(WebColors.Panel2)
                    .border(1.dp, WebColors.Line, RoundedCornerShape(7.dp))
                    .clickable { onNewAlbum() },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "+",
                    color = WebColors.Accent,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(Modifier.width(6.dp))
            // The same arrow as for folders: ⌃ expanded, ⌄ collapsed. The album list has
            // no scroll of its own, so "collapse" = hide the rows.
            // The same 26 dp square as the "+": equal buttons — equal width, and the search
            // does not jump when collapsing.
            Box(
                Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(WebColors.Panel2)
                    .border(1.dp, WebColors.Line, RoundedCornerShape(7.dp))
                    .clickable { onToggleOpen() },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (open) "\u2303" else "\u2304",
                    color = if (open) WebColors.Accent else WebColors.Muted,
                    fontSize = 15.sp,
                )
            }
        }
        // Collapsed — three rows, expanded — eight: hiding the collections entirely proved
        // inconvenient, while a sheet of all albums ate the whole screen. We learn the row
        // height from the first one: fonts and density differ between people, and a hard
        // "30 dp" cuts letters at a large font.
        // 30 — a starting guess: with a zero heightIn(max = 0.dp) the list would collapse
        // before the first draw. We learn the real height right after.
        var rowH by remember { mutableStateOf(30) }
        var rowMeasured by remember { mutableStateOf(false) }
        val rowLimit = if (open) 8 else 3
        Spacer(Modifier.height(6.dp))
        if (albums.isEmpty()) {
            Text(
                t(
                    "Подборок пока нет — выделите фото и нажмите «В альбом»",
                    "No albums yet — select photos and tap “To album”",
                ),
                color = WebColors.Muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        } else if (shown.isEmpty()) {
            Text(
                t("Альбомов с таким именем нет", "No albums with that name"),
                color = WebColors.Muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        } else {
            // There is no scroll inside the window: the list shows all collections, while
            // the page moves as a whole. A long name is read with a finger by pulling it
            // left — in a list of eight rows a marquee got in the way.
            Column(
                Modifier
                    .fillMaxWidth()
                    .then(
                        Modifier.heightIn(
                            max = (rowH * rowLimit + 4 * (rowLimit - 1)).dp,
                        ),
                    )
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // One album per row: people have long names, and in two columns they did
                // not fit even with scrolling. A whole row — both the text is readable and
                // the ⚙ does not have to be looked for blindly.
                // The row height is measured once by the first collection — the rest are
                // the same, and measuring each one means redrawing the list on every
                // measurement.
                val density = androidx.compose.ui.platform.LocalDensity.current
                var firstRowSeen by remember { mutableStateOf(false) }
                val pick = { a: VAlbum ->
                    onCollapse()
                    onOpenAlbum(a)
                }
                groups.forEach { g ->
                    // A folder of one album is not a folder: an extra click for one row.
                    // The same decision was made in the admin section.
                    if (g.key.isNotEmpty() && g.indexes.size > 1) {
                        val open = g.key in openFolders
                        val hasActive = g.indexes.any { shown[it].id == activeAlbum }
                        AlbumFolderHeader(
                            title = g.key,
                            count = g.indexes.size,
                            open = open,
                            hasActive = hasActive,
                        ) {
                            openFolders =
                                if (open) {
                                    openFolders - g.key
                                } else {
                                    openFolders + g.key
                                }
                        }
                        if (open) {
                            g.indexes.forEach { i ->
                                val a = shown[i]
                                AlbumItem(
                                    album = a,
                                    active = a.id == activeAlbum,
                                    onOpen = { pick(a) },
                                    onSettings = { onAlbumSettings(a) },
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(start = 14.dp),
                                )
                            }
                        }
                    } else {
                        val a = shown[g.indexes[0]]
                        AlbumItem(
                            album = a,
                            active = a.id == activeAlbum,
                            onOpen = { pick(a) },
                            onSettings = { onAlbumSettings(a) },
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (!firstRowSeen && !rowMeasured) {
                                            Modifier.onGloballyPositioned {
                                                val h =
                                                    with(density) {
                                                        it.size.height.toDp().value.roundToInt()
                                                    }
                                                if (h > 0) {
                                                    rowH = h
                                                    rowMeasured = true
                                                    firstRowSeen = true
                                                }
                                            }
                                        } else {
                                            Modifier
                                        },
                                    ),
                        )
                    }
                }
            }
        }
    }
}

/**
 * The header of an album folder on the shelf: ▸/▾, the title, how many are inside.
 *
 * The dot on the right lights up when the album open right now lies in this
 * collapsed folder: otherwise, after choosing an album, the folder is collapsed and
 * it is unclear where the photos in the feed came from.
 */
@Composable
private fun AlbumFolderHeader(
    title: String,
    count: Int,
    open: Boolean,
    hasActive: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(if (hasActive) WebColors.AccentSoft else WebColors.Panel2)
            .border(
                1.dp,
                when {
                    hasActive -> WebColors.Accent.copy(alpha = 0.45f)
                    // An expanded folder is highlighted with a frame too: the triangle is
                    // gone, and without it the state would be readable only by the rows
                    // inside.
                    open -> WebColors.Accent.copy(alpha = 0.25f)
                    else -> WebColors.Line
                },
                RoundedCornerShape(9.dp),
            )
            .clickable { onToggle() }
            .padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // There is no triangle on the left — Vova asked to remove it entirely. Expanding
        // and collapsing is still a tap on the whole row, while openness is visible by
        // the albums standing under the folder.
        Text("📁", fontSize = 12.sp, color = WebColors.Muted)
        Spacer(Modifier.width(7.dp))
        Text(
            title,
            color = WebColors.Text,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(count.toString(), color = WebColors.Muted, fontSize = 11.5.sp)
    }
}

/** An album tile: 🖼, the title, the counter and a ✕ for those that can be edited. */
@Composable
private fun AlbumItem(
    album: VAlbum,
    active: Boolean,
    onOpen: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (active) WebColors.AccentSoft else WebColors.Panel2)
            .border(
                1.dp,
                if (active) WebColors.Accent.copy(alpha = 0.45f) else WebColors.Line,
                RoundedCornerShape(9.dp),
            )
            .clickable { onOpen() }
            .padding(start = 10.dp, end = 0.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("🖼", fontSize = 12.sp, color = WebColors.Muted)
        Spacer(Modifier.width(7.dp))
        // The title takes all the free width. It used to have a number next to it, and
        // the row split into "start of text … digit" — a long name broke in the middle,
        // although the right side was empty.
        AutoScrollText(
            album.displayName,
            color = if (active) WebColors.AccentText else WebColors.Text,
            fontSize = 12.5.sp,
            modifier = Modifier.weight(1f),
            manual = true,
        )
        Spacer(Modifier.width(6.dp))
        // The number — at the right edge, before the icons: "how many photos" is read
        // after the title has been learned.
        if (album.count > 0) {
            Text(
                fmtNum(album.count),
                color = WebColors.Muted,
                fontSize = 11.sp,
                maxLines = 1,
            )
            Spacer(Modifier.width(4.dp))
        }
        // "Open to everyone" — a separate icon, it does nothing, it only says that the
        // album is shared. It stands BEFORE the gear: the gear is always last and
        // pressed to the right edge, otherwise it is looked for where it is not (30.12).
        if (album.visibleAll) {
            Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                Text("👥", fontSize = 14.sp, color = WebColors.Accent, maxLines = 1)
            }
        }
        // ⚙ — the settings of one's own album. A gear is always a gear: it used to
        // turn into 👥 for a shared album, and the settings button stopped being
        // recognised. The icons were 11 sp, a finger could not hit them: now each is in
        // a 32 dp square target, while the icon itself is pressed to the right edge of
        // the target — the row does not swell, the gear stands at the edge.
        // A stranger's album needs a gear too: it holds "Hide from my collections",
        // otherwise a shared album cannot be removed.
        if (album.canShare || album.canEdit || album.canHide) {
            Box(
                Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSettings() }
                    .padding(end = 3.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text("⚙", fontSize = 16.sp, color = WebColors.Muted)
            }
        }
        // There is no deletion in the row: it is in the album settings. In the list a
        // finger easily hits the bin instead of "open", while deletion is rare.
    }
}

/**
 * The settings of one's own album. So far there is one knob — "visible to
 * everyone": by default an album is personal, and the person decides whether to show
 * it to the others. The tick is the action itself, there is no separate "Save" button.
 */
@Composable
private fun AlbumSettingsDialog(
    album: VAlbum,
    onHide: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onRename: suspend (String) -> String?,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    // The name saves itself, like the other settings: 900 ms after the end of typing.
    // There is no "Save" button — it is needed by actions, not by properties.
    var name by rememberSaveable(album.id) { mutableStateOf(album.displayName) }
    var hint by remember { mutableStateOf("") }
    var hintBad by remember { mutableStateOf(false) }
    // The explanation for the tick is hidden under "i": a paragraph of text under the
    // switch pushed the buttons away, while it is needed once.
    var showNote by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // The guest link — a separate dialog: it does not fit into the settings card, while
    // the list of links grows downwards and must scroll.
    var showGuest by remember { mutableStateOf(false) }
    var showHideNote by remember { mutableStateOf(false) }
    var showGuestNote by remember { mutableStateOf(false) }

    // The name goes to the server by one function: both on the pause and immediately on
    // losing focus. The dialog could be closed before the pause ended — the edit was lost.
    suspend fun pushName() {
        val text = name.trim()
        if (busy || text.isEmpty() || text == album.displayName) return
        busy = true
        hint = t("Сохраняю…", "Saving…")
        hintBad = false
        val err = onRename(text)
        busy = false
        if (err == null) {
            hint = t("Сохранено", "Saved")
        } else {
            hint = err
            hintBad = true
        }
    }

    LaunchedEffect(name) {
        val text = name.trim()
        if (text.isEmpty() || text == album.displayName) {
            hint = ""
            hintBad = false
            return@LaunchedEffect
        }
        delay(900)
        pushName()
    }
    // Android shows a second window over the first, but returning from it to the
    // settings will no longer work — so we show exactly one.
    if (showGuest) {
        AlbumLinkDialog(album = album, onClose = { showGuest = false })
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Настройки альбома", "Album settings"), fontSize = 16.sp, color = WebColors.Text) },
        text = {
            // The "Saving…" plate lives in the common layer over the screen, but a dialog
            // is a separate window, so we draw the pill here as well, in the centre.
            Box {
                if (Saving.visible) {
                    Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) {
                        SavingPill()
                    }
                }
                Column {
                    // A stranger's album cannot be renamed or shared — in its settings exactly
                    // one action remains: hide it at home.
                    if (album.canEdit) {
                        Text(t("Название", "Name"), color = WebColors.Muted, fontSize = 11.sp)
                        Spacer(Modifier.height(4.dp))
                        BasicTextField(
                            value = name,
                            onValueChange = { name = it.take(60) },
                            singleLine = true,
                            textStyle = TextStyle(color = WebColors.Text, fontSize = 14.sp),
                            cursorBrush = SolidColor(WebColors.Accent),
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(WebColors.Panel2)
                                    .border(1.dp, WebColors.Line, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp)
                                    // Left the field — we save at once, without waiting for the pause: the
                                    // dialog is closed faster than 900 ms pass.
                                    .onFocusChanged { if (!it.hasFocus) scope.launch { pushName() } },
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.CenterStart) { inner() }
                            },
                        )
                        if (hint.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                hint,
                                color = if (hintBad) WebColors.Bad else WebColors.Muted,
                                fontSize = 11.5.sp,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onToggle(!album.visibleAll) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = album.visibleAll,
                                onCheckedChange = { onToggle(it) },
                                // a little smaller than the standard: the tick is not the main
                                // element here, and the row is tall without it
                                modifier = Modifier.size(18.dp),
                            )
                            // a little square right against the text read as one stuck-together
                            // row — we keep a gap
                            Spacer(Modifier.width(10.dp))
                            Text(
                                t("Доступен всем", "Visible to all"),
                                color = WebColors.Text,
                                fontSize = 14.sp,
                                modifier = Modifier.weight(1f),
                            )
                            // A grey fill on a dark panel merged with the background. Now the
                            // circle is accented: a blue outline, a bluish backing and a light
                            // letter — one can see that it is a button.
                            Box(
                                Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(
                                        WebColors.Accent.copy(alpha = if (showNote) 0.34f else 0.16f),
                                    )
                                    .border(1.dp, WebColors.Accent.copy(alpha = 0.65f), CircleShape)
                                    .clickable { showNote = !showNote },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "i",
                                    color = WebColors.Text,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        if (showNote) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                t(
                                    "Пока галочки нет, альбом видите только вы. С галочкой он " +
                                        "появится в полке альбомов у остальных, и они смогут " +
                                        "смотреть файлы. Менять состав по-прежнему сможете только вы.",
                                    "Without the check the album is yours only. With it, everyone " +
                                        "sees the album in their list and can view the files. " +
                                        "Only you can change what is inside.",
                                ),
                                color = WebColors.Muted,
                                fontSize = 12.sp,
                            )
                        }
                    }
                    if (album.canHide) {
                        Spacer(Modifier.height(10.dp))
                        // The "›" arrow promised a transition to another screen, while the
                        // row simply hides the album. The explanation moved under "i": a
                        // paragraph under the row pushed "Done" and "Delete" away.
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                t("Скрыть из моих подборок", "Hide from my albums"),
                                color = WebColors.Accent,
                                fontSize = 14.sp,
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onHide() }
                                        .padding(vertical = 6.dp),
                            )
                            InfoDot(on = showHideNote) { showHideNote = !showHideNote }
                        }
                        if (showHideNote) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                t(
                                    "Альбом исчезнет из списка у вас, у владельца " +
                                        "останется. Вернуть его можно в настройках → " +
                                        "«Просмотр».",
                                    "The album disappears from your list but stays " +
                                        "with its owner. You can bring it back in " +
                                        "settings → “View”.",
                                ),
                                color = WebColors.Muted,
                                fontSize = 11.5.sp,
                            )
                        }
                    }
                    // The link is needed for a private album too: that is exactly what is
                    // sent to a guest. So the row stands apart from the "Available to everyone" tick.
                    if (album.canEdit) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                t("Ссылка для гостей", "Guest link"),
                                color = WebColors.Accent,
                                fontSize = 14.sp,
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { showGuest = true }
                                        .padding(vertical = 6.dp),
                            )
                            InfoDot(on = showGuestNote) { showGuestNote = !showGuestNote }
                        }
                        if (showGuestNote) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                t(
                                    "Открывается без входа и пароля от галереи. Гость " +
                                        "увидит только этот альбом. Ссылку можно закрыть " +
                                        "паролем, ограничить сроком и разрешить загрузку.",
                                    "Opens without signing in. The guest sees only this " +
                                        "album. You can add a password, set an expiry " +
                                        "and allow uploads.",
                                ),
                                color = WebColors.Muted,
                                fontSize = 11.5.sp,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(t("Готово", "Done")) }
        },
        dismissButton = {
            // Deletion is rare and irreversible, hence in the settings rather than in
            // the row of the list: there a finger easily hits the bin.
            if (album.canEdit) {
                TextButton(onClick = onDelete) {
                    Text(t("Удалить", "Delete"), color = WebColors.Bad)
                }
            }
        },
    )
}

/**
 * A guest link to an album. The guest opens the address in a browser and sees only
 * this album: without signing in to the gallery, without a password for their account.
 * The link lives as a row in the database — "Revoke" deletes the row and the link is
 * dead at once.
 */
@Composable
private fun AlbumLinkDialog(
    album: VAlbum,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val repo = remember { GalleryRepository(context) }
    val scope = rememberCoroutineScope()

    var links by remember { mutableStateOf<List<AlbumLink>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var days by rememberSaveable(album.id) { mutableStateOf(7) }
    var pwd by rememberSaveable(album.id) { mutableStateOf("") }
    var allowUp by rememberSaveable(album.id) { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf("") }
    var hintBad by remember { mutableStateOf(false) }
    // which token is being revoked right now — so as to block only its button
    var killing by remember { mutableStateOf("") }

    suspend fun reload() {
        val (list, err) = repo.albumLinks(album.id)
        links = list
        loading = false
        if (err != null) {
            hint = err
            hintBad = true
        }
    }
    LaunchedEffect(album.id) { reload() }

    // "7 more days" / "permanent" / "expired" — like in the web
    fun daysText(expires: Double?): String {
        if (expires == null || expires <= 0.0) return t("бессрочно", "no expiry")
        val left = expires - System.currentTimeMillis() / 1000.0
        if (left <= 0) return t("истекла", "expired")
        val d = Math.round(left / 86400.0).toInt()
        if (d < 1) return t("меньше суток", "less than a day")
        if (d == 1) return t("ещё сутки", "1 day left")
        return t("ещё $d дн.", "$d days left")
    }

    fun copy(text: String) {
        val cm =
            context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText(t("Ссылка", "Link"), text))
        hint = t("Ссылка скопирована", "Link copied")
        hintBad = false
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(t("Ссылка для гостей", "Guest link"), fontSize = 16.sp, color = WebColors.Text) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(
                    t(
                        "Гость откроет ссылку в браузере и увидит только этот альбом. " +
                            "Вход в галерею не нужен.",
                        "The guest opens the link in a browser and sees only this album. " +
                            "No sign-in needed.",
                    ),
                    color = WebColors.Muted,
                    fontSize = 11.5.sp,
                )

                Spacer(Modifier.height(10.dp))
                Text(t("Срок", "Expiry"), color = WebColors.Muted, fontSize = 11.sp)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // 0 = permanent: the server understands both null and zero
                    listOf(7, 30, 90, 0).forEach { d ->
                        val on = days == d
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (on) WebColors.Accent.copy(alpha = 0.26f) else WebColors.Panel2,
                                )
                                .border(
                                    1.dp,
                                    if (on) WebColors.Accent.copy(alpha = 0.7f) else WebColors.Line,
                                    RoundedCornerShape(8.dp),
                                )
                                .clickable { days = d }
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                        ) {
                            Text(
                                if (d == 0) {
                                    t("Бессрочно", "Never")
                                } else {
                                    t("$d дн.", "$d d.")
                                },
                                color = if (on) WebColors.Text else WebColors.Muted,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(t("Пароль (необязательно)", "Password (optional)"), color = WebColors.Muted, fontSize = 11.sp)
                Spacer(Modifier.height(4.dp))
                BasicTextField(
                    value = pwd,
                    onValueChange = { pwd = it.take(40) },
                    singleLine = true,
                    textStyle = TextStyle(color = WebColors.Text, fontSize = 14.sp),
                    cursorBrush = SolidColor(WebColors.Accent),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(WebColors.Panel2)
                            .border(1.dp, WebColors.Line, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp),
                    decorationBox = { inner -> Box(contentAlignment = Alignment.CenterStart) { inner() } },
                )

                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { allowUp = !allowUp }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = allowUp,
                        onCheckedChange = { allowUp = it },
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        t("Разрешить загрузку", "Allow uploads"),
                        color = WebColors.Text,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = {
                        if (busy) return@TextButton
                        busy = true
                        hint = t("Создаю…", "Creating…")
                        hintBad = false
                        scope.launch {
                            val (link, err) =
                                repo.createAlbumLink(
                                    album.id,
                                    days,
                                    pwd.trim().ifBlank { null },
                                    allowUp,
                                )
                            busy = false
                            if (link == null) {
                                hint = err ?: t("Не получилось", "Failed")
                                hintBad = true
                            } else {
                                pwd = ""
                                // straight into the clipboard: the link is sent to someone at once
                                copy(link.url)
                                reload()
                            }
                        }
                    },
                    enabled = !busy,
                ) {
                    Text(t("Создать ссылку", "Create link"), color = WebColors.Accent, fontSize = 14.sp)
                }

                if (hint.isNotEmpty()) {
                    Text(
                        hint,
                        color = if (hintBad) WebColors.Bad else WebColors.Muted,
                        fontSize = 11.5.sp,
                    )
                }

                Spacer(Modifier.height(6.dp))
                HorizontalDivider(color = WebColors.Line)
                Spacer(Modifier.height(6.dp))

                if (loading) {
                    Text(t("Загрузка…", "Loading…"), color = WebColors.Muted, fontSize = 12.sp)
                } else if (links.isEmpty()) {
                    Text(t("Ссылок пока нет", "No links yet"), color = WebColors.Muted, fontSize = 12.sp)
                } else {
                    links.forEach { link ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Text(
                                link.url,
                                color = WebColors.Accent,
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val bits = mutableListOf(daysText(link.expires))
                            if (link.password) bits.add(t("с паролем", "password"))
                            bits.add(
                                if (link.upload) {
                                    t("можно загружать", "upload on")
                                } else {
                                    t("только просмотр", "view only")
                                },
                            )
                            if (link.views > 0) bits.add(t("открыли ${link.views}", "${link.views} views"))
                            if (link.uploads > 0) bits.add(t("загружено ${link.uploads}", "${link.uploads} files"))
                            Text(
                                bits.joinToString(" · "),
                                color = WebColors.Muted,
                                fontSize = 11.sp,
                            )
                            Row {
                                TextButton(onClick = { copy(link.url) }) {
                                    Text(t("Копировать", "Copy"), color = WebColors.Accent, fontSize = 12.5.sp)
                                }
                                TextButton(
                                    onClick = {
                                        if (killing.isNotEmpty()) return@TextButton
                                        killing = link.token
                                        scope.launch {
                                            val err = repo.revokeAlbumLink(link.token)
                                            killing = ""
                                            if (err == null) {
                                                hint = t("Ссылка отозвана", "Link revoked")
                                                hintBad = false
                                                reload()
                                            } else {
                                                hint = err
                                                hintBad = true
                                            }
                                        }
                                    },
                                    enabled = killing != link.token,
                                ) {
                                    Text(t("Отозвать", "Revoke"), color = WebColors.Bad, fontSize = 12.5.sp)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onClose) { Text(t("Закрыть", "Close")) }
        },
    )
}

private class FolderRow(
    val icon: String,
    val name: String,
    val count: Int?,
    val self: Boolean,
    val onClick: () -> Unit,
)

/** A folder row — like `.folder`: an icon, the name with an ellipsis, the counter on the right. */
@Composable
private fun FolderItem(
    item: FolderRow,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (item.self) WebColors.AccentSoft else WebColors.Panel2)
            .border(
                1.dp,
                if (item.self) WebColors.Accent.copy(alpha = 0.45f) else WebColors.Line,
                RoundedCornerShape(9.dp),
            )
            .clickable { item.onClick() }
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(item.icon, fontSize = 12.sp, color = WebColors.Muted)
        Spacer(Modifier.width(7.dp))
        Text(
            item.name,
            color =
                when {
                    item.self -> WebColors.AccentText
                    item.icon == "↰" -> WebColors.Muted
                    else -> WebColors.Text
                },
            fontSize = 12.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        item.count?.let {
            Spacer(Modifier.width(6.dp))
            Text(fmtNum(it), color = WebColors.Muted, fontSize = 11.5.sp)
        }
    }
}

/** A year card — like `.year`: a 14 px semibold label, an 11 px muted counter. */
@Composable
private fun YearCard(
    label: String,
    count: Int,
    active: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (active) WebColors.AccentSoft else WebColors.Panel
    val line = if (active) WebColors.Accent else WebColors.Line
    Column(
        Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .border(1.dp, line, RoundedCornerShape(9.dp))
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            label,
            color = if (active) WebColors.AccentText else WebColors.Text,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            fmtNum(count),
            color = if (active) WebColors.AccentMuted else WebColors.Muted,
            fontSize = 11.sp,
        )
    }
}

/**
 * The months of the chosen year: a grid of cards, 3 in a row, the name on the left,
 * the counter on the right, empty months dimmed — like `.months` / `.month` in the web
 * version.
 */
@Composable
private fun MonthGrid(
    months: List<MonthEntry>,
    activeMonth: Int?,
    onPick: (Int) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // like in the web on a narrow screen: minmax(104px), gap 6
        val gap = 6.dp
        val cols = (((maxWidth + gap) / (104.dp + gap)).toInt()).coerceIn(2, 4)

        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            months.chunked(cols).forEach { row ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                ) {
                    row.forEach { m ->
                        MonthCard(
                            name = MONTHS.getOrElse(m.month - 1) { m.month.toString() },
                            count = m.count,
                            // a second tap on the chosen month clears the choice = the whole year
                            active = activeMonth == m.month,
                            enabled = m.count > 0,
                            modifier = Modifier.weight(1f),
                        ) { onPick(m.month) }
                    }
                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun MonthCard(
    name: String,
    count: Int,
    active: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val bg = if (active) WebColors.AccentSoft else WebColors.Panel
    val line = if (active) WebColors.Accent else WebColors.Line
    val fg =
        when {
            !enabled -> WebColors.Text.copy(alpha = 0.3f)
            active -> WebColors.AccentText
            else -> WebColors.Text
        }
    Row(
        modifier
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .border(1.dp, line, RoundedCornerShape(9.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            name,
            color = fg,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            if (count > 0) fmtNum(count) else "—",
            color =
                when {
                    active -> WebColors.AccentMuted
                    enabled -> WebColors.Muted
                    else -> WebColors.Muted.copy(alpha = 0.3f)
                },
            fontSize = 11.sp,
        )
    }
}

/**
 * "Understood as": the phrase was split into a person, a time, a place and a
 * description.
 *
 * Without this line the smart parsing looks like a breakdown: the person entered
 * "Ксюша на море в 2019", while the feed shows photos for one year — and it is unclear
 * why. The cross resets the search entirely instead of hiding the plate: a hidden
 * plate with a live filter is the worst of the options.
 */
@Composable
private fun AskRow(
    ask: AskInfo,
    onClear: () -> Unit,
) {
    val chips = ArrayList<Pair<String, Color>>()
    if (ask.person.isNotBlank()) {
        chips.add(t("👤 ${ask.person}", "👤 ${ask.person}") to Color(0xFF9FC0FF))
    }
    val whenText = askTimeRu(ask)
    if (whenText.isNotBlank()) {
        chips.add("🗓 $whenText" to Color(0xFFFFD479))
    }
    if (ask.place.isNotBlank()) {
        chips.add("📍 ${ask.place}" to Color(0xFF8FD7B0))
    }
    if (ask.rest.isNotBlank()) {
        chips.add("🔎 ${ask.rest}" to WebColors.Text)
    }
    if (chips.isEmpty()) return

    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            t("Понял так:", "Understood as:"),
            color = WebColors.Muted,
            fontSize = 12.5.sp,
        )
        chips.forEach { (label, color) ->
            Spacer(Modifier.width(6.dp))
            Text(
                label,
                color = color,
                fontSize = 12.5.sp,
                maxLines = 1,
                modifier =
                    Modifier
                        .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 9.dp, vertical = 3.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            "✕",
            color = WebColors.Muted,
            fontSize = 14.sp,
            modifier =
                Modifier
                    .clickable { onClear() }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/** The season as a word, if the months added up to a season, otherwise the name of the month. */
@Composable
private fun askTimeRu(ask: AskInfo): String {
    val mons = ask.months.sorted()
    val season =
        when (mons) {
            listOf(1, 2, 12) -> t("зима", "winter")
            listOf(3, 4, 5) -> t("весна", "spring")
            listOf(6, 7, 8) -> t("лето", "summer")
            listOf(9, 10, 11) -> t("осень", "autumn")
            else -> ""
        }
    val parts = ArrayList<String>()
    if (season.isNotEmpty()) {
        parts.add(season)
    } else if (mons.size == 1) {
        // its own list: MONTH_NAMES lives in the private companion of the ViewModel
        val names =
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
        parts.add(t(names[mons[0] - 1], Lang.month(mons[0])))
    } else if (mons.isNotEmpty()) {
        parts.add(mons.joinToString(", "))
    }
    if (ask.years.isNotEmpty()) {
        parts.add(ask.years.joinToString(", "))
    }
    return parts.joinToString(" ")
}

@Composable
private fun StatusBar(
    state: UiState,
    onClearDir: () -> Unit,
) {
    val text = gridStatusText(state) ?: return

    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            color = WebColors.Muted,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (state.dir.isNotBlank()) {
            Text(
                t("✕ альбом", "✕ album"),
                color = WebColors.Accent,
                fontSize = 13.sp,
                modifier = Modifier.clickable { onClearDir() },
            )
        }
    }
}

/** A folder plate — like `.folder`: a dark panel, a frame, bluish when active. */
@Composable
internal fun Chip(
    label: String,
    active: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val bg =
        when {
            active -> WebColors.AccentSoft
            !enabled -> WebColors.Panel2.copy(alpha = 0.5f)
            else -> WebColors.Panel2
        }
    val line = if (active) WebColors.Accent.copy(alpha = 0.45f) else WebColors.Line
    val fg =
        when {
            active -> WebColors.AccentText
            !enabled -> WebColors.Muted.copy(alpha = 0.45f)
            else -> WebColors.Text
        }
    Row(
        Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .border(1.dp, line, RoundedCornerShape(9.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = fg, fontSize = 13.sp, maxLines = 1)
    }
}

/**
 * The "Make an album?" shelf: a horizontal list of events.
 *
 * Each event is one day and one place. "Make" creates an album on the server, "No
 * thanks" simply asks not to suggest it again: we do not touch the files.
 */
@Composable
private fun EventBand(
    chips: List<EventChip>,
    collapsed: Boolean,
    onCollapse: (Boolean) -> Unit,
    onClose: () -> Unit,
    onAccept: (EventChip) -> Unit,
    onSkip: (EventChip) -> Unit,
) {
    val context = LocalContext.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(WebColors.Panel)
            .border(1.dp, WebColors.Line, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = if (collapsed) 8.dp else 10.dp),
    ) {
        Row(
            // A tap on the header — collapse and expand. There is no separate minus
            // any more: next to the cross it read as a second way to remove the block,
            // and the person got confused about which of them was "for good".
            Modifier
                .fillMaxWidth()
                .clickable { onCollapse(!collapsed) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The width is taken by the title, not by an intermediate Spacer: otherwise
            // in the collapsed state the counter pulled the cross along, and it slid
            // left — exactly by the width difference of "Make an album?" and "▸ 3".
            Text(
                t("Собрать альбом?", "Build an album?"),
                color = WebColors.Text,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            if (collapsed) {
                Text(
                    "▸ " + fmtNum(chips.size),
                    color = WebColors.Muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(start = 6.dp, end = 2.dp),
                )
            }
            // The cross — exactly like on the "On this day" shelf: the same BandBtn
            // with atEdge and no shifts. Any addition moved it away from the edge.
            BandBtn("✕", t("Скрыть", "Hide"), atEdge = true) { onClose() }
        }
        // a collapsed shelf ends here: only the header row
        if (collapsed) return
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(chips, key = { it.key }) { chip ->
                val src = ApiFactory.absolute(context, chip.cover)
                Row(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(WebColors.Panel2)
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(WebColors.Panel2),
                    ) {
                        if (src != null) {
                            AsyncImage(
                                // we do not build the ImageRequest in the composition
                                // body: without remember it was recreated on every frame
                                // of scrolling and the picture flickered
                                model =
                                    remember(chip.cover) {
                                        ImageRequest.Builder(context)
                                            .data(src).crossfade(true).build()
                                    },
                                contentDescription = chip.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.width(178.dp)) {
                        // The title travels in one direction, like in the web: a cut-off
                        // "Санкт-Петербург, 5–11 авгус…" says nothing
                        AutoScrollText(
                            chip.title,
                            color = WebColors.Text,
                            fontSize = 13.sp,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            fmtNum(chip.photos) + t(" фото", " photos") +
                                if (chip.videos > 0) " · " + fmtNum(chip.videos) + t(" видео", " videos") else "",
                            color = WebColors.Muted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            modifier = Modifier.padding(top = 1.dp, bottom = 5.dp),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            // "Make" and "No thanks" are twins: the first used to be
                            // bold and filled, and read as "the main button of the screen",
                            // although it is an equal choice.
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .border(1.dp, WebColors.Line, RoundedCornerShape(7.dp))
                                    // 34 dp — a finger, not a cursor
                                    .clickable { onAccept(chip) }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                            ) {
                                Text(
                                    t("Собрать", "Build"),
                                    color = WebColors.Text,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                )
                            }
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .border(1.dp, WebColors.Line, RoundedCornerShape(7.dp))
                                    .clickable { onSkip(chip) }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                            ) {
                                Text(
                                    t("Не надо", "Skip"),
                                    color = WebColors.Text,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The "i" circle: a "show the explanation" button. One size for all cards — it
 * used to be drawn by hand inside its place in the album settings.
 */
@Composable
private fun InfoDot(
    on: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .padding(start = 8.dp)
            .size(19.dp)
            .clip(CircleShape)
            .background(
                if (on) {
                    WebColors.Accent.copy(alpha = 0.38f)
                } else {
                    WebColors.Accent.copy(alpha = 0.18f)
                },
            )
            .border(1.dp, WebColors.Accent.copy(alpha = 0.65f), CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text("i", color = WebColors.Text, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

/**
 * The shelf's icon button: the cross removes the block until one enters the settings.
 *
 * atEdge — the button is the last in the row: we drop the inner right padding,
 * otherwise the icon moves away from the edge of the card and looks shifted left.
 */
@Composable
private fun BandBtn(
    glyph: String,
    hint: String,
    atEdge: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .padding(start = 2.dp)
            .clip(RoundedCornerShape(7.dp))
            .clickable { onClick() }
            .padding(start = 8.dp, end = if (atEdge) 3.dp else 8.dp, top = 5.dp, bottom = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(glyph, color = WebColors.Muted, fontSize = 14.sp, maxLines = 1)
    }
}

/**
 * "On this day": a card for a year, with up to six thumbnails inside.
 *
 * A tap on the card — the feed of this date in this year, "All" — all years.
 * We draw the shelf only on the main screen without filters: under a folder or in a
 * search it does not match what the person sees in the grid.
 */
@Composable
private fun MemoryBand(
    day: String,
    total: Int,
    years: List<MemoryYear>,
    open: Boolean,
    onOpen: (String, Int?) -> Unit,
    onOpenChange: (Boolean) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(WebColors.Panel)
            .border(1.dp, WebColors.Line, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = if (open) 10.dp else 8.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                // the header is one gesture: an open shelf collapses, a collapsed one
                // expands. The separate minus is gone.
                .clickable { onOpenChange(!open) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                t("В этот день · ", "On this day · ") + Lang.dayLabel(day),
                color = WebColors.Text,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (!open) {
                Text(
                    "▸ " + fmtNum(total),
                    color = WebColors.Muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                )
                BandBtn("✕", t("Скрыть блок", "Hide"), atEdge = true) { onClose() }
            } else {
                Text(
                    t("Все ", "All ") + fmtNum(total),
                    color = WebColors.Muted,
                    fontSize = 12.sp,
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, WebColors.Line, RoundedCornerShape(8.dp))
                            .clickable { onOpen(day, null) }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                )
                BandBtn("✕", t("Скрыть блок", "Hide"), atEdge = true) { onClose() }
            }
        }
        // a collapsed shelf ends here: only the header row
        if (!open) return
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(years, key = { it.year }) { g ->
                Column(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(WebColors.Panel2)
                        .clickable { onOpen(day, g.year) },
                ) {
                    Row {
                        g.photos.forEach { p ->
                            val src = ApiFactory.absolute(context, p.thumb ?: p.full)
                            Box(Modifier.size(58.dp).background(WebColors.Panel2)) {
                                if (src != null) {
                                    AsyncImage(
                                        model =
                                            ImageRequest.Builder(context)
                                                .data(src).crossfade(true).build(),
                                        contentDescription = p.displayTitle,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        agoLabel(g.ago) + " · " + fmtNum(g.count),
                        color = WebColors.Muted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}

/**
 * "How many years ago" in Russian: 1 год, 2 года, 3 года, 4 года, 5 лет …
 *
 * The abbreviation "г." saves two characters but reads as a date. The exception of
 * 11–14 is "лет", although the last digit there is 1–4.
 */
private fun agoLabel(n: Int): String {
    if (n == 1) return t("год назад", "1 year ago")
    val tail = n % 100
    val ru = if (tail in 11..14 || n % 10 !in 2..4) "лет" else "года"
    return t("$n $ru назад", "$n years ago")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhotoTile(
    photo: Photo,
    selecting: Boolean = false,
    checked: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
) {
    val context = LocalContext.current
    val src = ApiFactory.absolute(context, photo.thumb ?: photo.full)

    Box(
        Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(WebColors.Panel2)
            // what is hidden from everyone is seen only by the admin — we dim it to tell at a glance
            .alpha(if (photo.hidden) 0.45f else 1f)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        if (src != null) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(src).crossfade(true).build(),
                contentDescription = photo.displayTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        // in a semantic search we show the relative similarity — like `.tile__score`
        photo.score?.takeIf { it > 0 }?.let {
            Text(
                "${Math.round(it)}%",
                color = Color(0xFFB8F5CF),
                fontSize = 11.sp,
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .background(Color.Black.copy(alpha = 0.62f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        // the chosen tile is highlighted with an accent — one can see what will be acted on
        if (checked) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(WebColors.Accent.copy(alpha = 0.28f)),
            )
        }
        // a hidden file is marked with a crossed-out eye — the tile is already dimmed,
        // but by one tone alone one cannot tell why. In selection mode the circle lives here.
        if (photo.hidden && !selecting) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp)
                    .size(14.dp),
            ) {
                HiddenEyeIcon(hidden = true, outline = true, modifier = Modifier.fillMaxSize())
            }
        }
        // the selection circle — in the top left corner, like in Google Photos
        if (selecting) {
            SelectCircle(
                checked = checked,
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
            )
        }
        // favourite: only a heart without a plate — the shadow gives contrast on light
        // frames but does not cover the photo itself with a grey rectangle
        if (photo.fav) {
            Text(
                "♥",
                color = Color(0xFFFF4D6D),
                fontSize = 10.sp,
                style =
                    TextStyle(
                        shadow =
                            Shadow(
                                color = Color.Black.copy(alpha = 0.55f),
                                offset = Offset(0f, 1f),
                                blurRadius = 5f,
                            ),
                    ),
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(7.dp),
            )
        }
        // video: a triangle in the centre and the duration in the corner, like in the web
        if (photo.isVideo) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(34.dp)
                    .background(Color.Black.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text("▶", color = Color.White, fontSize = 13.sp)
            }
            photo.durationText?.let {
                Text(
                    it,
                    color = Color.White,
                    fontSize = 10.sp,
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .background(Color.Black.copy(alpha = 0.62f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
        }
    }
}

@Composable
internal fun Center(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}
