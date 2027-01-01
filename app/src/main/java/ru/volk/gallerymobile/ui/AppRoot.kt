package ru.volk.gallerymobile.ui

import ru.volk.gallerymobile.logic.albumFolders
import ru.volk.gallerymobile.logic.fmtNum
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.volk.gallerymobile.R
import ru.volk.gallerymobile.data.Album
import ru.volk.gallerymobile.data.AskInfo
import ru.volk.gallerymobile.data.AlbumLink
import ru.volk.gallerymobile.data.GalleryRepository
import ru.volk.gallerymobile.data.ApiFactory
import ru.volk.gallerymobile.data.EventChip
import ru.volk.gallerymobile.data.Folder
import ru.volk.gallerymobile.data.MemoryYear
import ru.volk.gallerymobile.data.MonthEntry
import ru.volk.gallerymobile.data.Photo
import ru.volk.gallerymobile.data.CrashLog
import ru.volk.gallerymobile.data.Settings
import ru.volk.gallerymobile.data.VAlbum
import ru.volk.gallerymobile.data.ShareResponse
import ru.volk.gallerymobile.data.YearEntry

internal enum class Tab { PHOTOS, SETTINGS, ADMIN }

/** Высота окна папок: три строки, дальше своя прокрутка. */
private val FOLDER_PANEL_MAX = 118.dp

private val MONTHS: List<String>
    get() = Lang.months()

private val SORTS: List<Pair<String, String>>
    get() = listOf(
        "taken_desc" to t("Сначала новые", "Newest first"),
        "taken_asc" to t("Сначала старые", "Oldest first"),
        "name_asc" to t("По имени", "By name"),
        "size_desc" to t("По размеру", "By size")
    )

@Composable
fun AppRoot(viewModel: GalleryViewModel) {
    val state = viewModel.state
    val context = LocalContext.current
    var tab by remember { mutableStateOf(Tab.PHOTOS) }
    // Есть ли адрес сервера. Держим в состоянии, чтобы экран сам
    // переключался сразу после сохранения адреса.
    var hasAddress by remember { mutableStateOf(Settings.hasAddress(context)) }
    var viewing by remember { mutableStateOf<Photo?>(null) }
    var shareTarget by remember { mutableStateOf<Photo?>(null) }
    var shareResult by remember { mutableStateOf<ShareResponse?>(null) }
    var shareBusy by remember { mutableStateOf(false) }

    // ---- строка поиска: живёт в шапке, как #searchForm в веб-версии
    var searchText by remember { mutableStateOf("") }
    // ---- папки скрыты по умолчанию, раскрываются кнопкой 📁 — как body.folders-collapsed
    var foldersOpen by rememberSaveable { mutableStateOf(false) }
    // ---- подборки живут в своей панели под своей кнопкой 🖼: раньше они
    // делили одно окно с папками, и на управление альбомами оставалось
    // три строки. Открываются по очереди — иначе сетка уезжает вниз.
    var albumsOpen by rememberSaveable { mutableStateOf(false) }
    // «назад» на главном экране: первый раз предупреждаем, второй — выходим.
    // exitArmed живёт ровно столько, сколько висит подсказка.
    var exitArmed by remember { mutableStateOf(false) }
    var exitHint by remember { mutableStateOf(false) }
    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val said = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
        if (!said.isNullOrBlank()) {
            searchText = said
            viewModel.setQuery(said)
        }
    }

    // Прошлый краш — на сервер: устройство у Вовы, стектрейс нужен здесь.
    // Автопредложения залить фото больше нет: выгрузка включается только
    // галочкой в настройках, осознанно.
    LaunchedEffect(Unit) {
        if (Settings.hasAddress(context)) {
            CrashLog.flush(context)
            // версия — в журнал на сервере: иначе не понять, какой APK стоит
            CrashLog.hello(context)
        }
    }

    // пауза после конца ввода — величина из настроек (по умолчанию 1.5 с)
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
        // системная «назад» из настроек и админки — в галерею
        BackHandler(enabled = tab != Tab.PHOTOS) { tab = Tab.PHOTOS }

        // Кнопка «назад» на телефоне закрывала приложение с одного нажатия:
        // промах по «домой» стоил перезапуска и потерянного места в ленте.
        // Теперь первый раз — подсказка по центру, второй в течение 1,4 с — выход.
        val activity = context as? Activity
        BackHandler(
            enabled = tab == Tab.PHOTOS && hasAddress && !viewModel.mustChange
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

        // нижней панели больше нет: навигация целиком в тулбаре
        when {
            // Адреса нет вообще — вместо пустой сетки короткая инструкция
            // и одна кнопка. Если адрес есть, а логин/пароль плохие, это уже
            // ошибка входа и показывается текстом в самой ленте.
            !hasAddress && tab != Tab.SETTINGS -> SetupScreen(
                onOpenSettings = { tab = Tab.SETTINGS }
            )

            // Временный пароль из админки: сервер закрывает всё, кроме смены пароля,
            // поэтому перекрываем приложение целиком, а не диалогом.
            viewModel.mustChange -> PwdGateScreen(viewModel)

            tab == Tab.PHOTOS -> PhotosTab(
                state = state,
                viewModel = viewModel,
                searchText = searchText,
                onSearchText = { searchText = it },
                onVoice = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (Lang.isRu) "ru-RU" else "en-US")
                        putExtra(RecognizerIntent.EXTRA_PROMPT, t("Что искать?", "What to search?"))
                        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    }
                    try {
                        voiceLauncher.launch(intent)
                    } catch (e: Exception) {
                        /* распознавателя нет — остаёмся с клавиатурой */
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
                    // дом = полный сброс к корню: папка, год, месяц, поиск
                    viewModel.goHome()
                    if (searchText.isNotEmpty()) searchText = ""
                    foldersOpen = false
                    albumsOpen = false
                },
                onSettings = { tab = Tab.SETTINGS },
                onAdmin = { tab = Tab.ADMIN }
            )

            tab == Tab.ADMIN -> AdminScreen(
                onBack = { tab = Tab.PHOTOS },
                onChanged = { /* список учёток живёт внутри экрана */ }
            )

            else -> SettingsScreen(
                onBack = {
                    tab = Tab.PHOTOS
                    // галочки полок могли поменять: полка обязана исчезнуть сразу
                    viewModel.reloadViewPrefs()
                },
                onCredsChanged = {
                    // сменили адрес/логин/пароль — перелогиниваемся и обновляем ленту
                    hasAddress = Settings.hasAddress(context)
                    searchText = ""
                    if (hasAddress) viewModel.resetAndRefresh()
                },
                onUploadEnabled = {
                    // появилась личная папка на сервере — сразу показываем её в ленте
                    viewModel.resetAndRefresh()
                },
                onDelayChanged = {
                    searchDelay = Settings.searchDelayMs(context)
                },
                // Вышли из аккаунта: остаёмся в настройках (вводить пароль
                // больше негде), а лента под этим человеком гасится.
                onLogout = {
                    viewModel.loggedOut()
                    searchText = ""
                    viewing = null
                }
            )
        }

        // Сообщение живёт 2,6 с и уходит само: за 1,6 с короткий текст
        // не прочитать, если в этот момент смотришь на фото.
    LaunchedEffect(Notice.seq) {
        if (Notice.seq == 0) return@LaunchedEffect
        delay(2600)
        Notice.clear()
    }

    // ---- просмотрщик фото: отдельный слой поверх сетки,
        // сетка остаётся в памяти и не теряет позицию скролла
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
                    // «покажи папку» — уходим из просмотра на главный экран с фильтром
                    viewModel.openFolderFromViewer(path)
                    viewing = null
                },
                onVideoFix = { id -> viewModel.requestVideoFix(id) },
                // «только альбомы»: строка «📁 каталог» вела бы в пустую ленту
                showFolder = viewModel.showFolders,
                onOpenPlace = { place ->
                    // «покажи всё оттуда» — уходим из просмотра в ленту с поиском по городу
                    viewModel.openPlaceFromViewer(place)
                    searchText = place
                    viewing = null
                    tab = Tab.PHOTOS
                },
                onSimilar = { p ->
                    // «похожие» — уходим из просмотра в ленту соседей
                    viewModel.openSimilar(p)
                    viewing = null
                    tab = Tab.PHOTOS
                },
                onOpenDate = { year, month ->
                    // «покажи этот день» — лента переезжает на год и месяц файла
                    viewModel.openDateFromViewer(year, month)
                    viewing = null
                    tab = Tab.PHOTOS
                },
                onDeleted = { p ->
                    // открытым остаётся сосед: следующее фото, а если удалили
                    // последнее — предыдущее. Список пуст → закрываем просмотр.
                    val list = viewModel.state.photos
                    val idx = list.indexOfFirst { it.id == p.id }
                    val next = list.getOrNull(idx + 1) ?: list.getOrNull(idx - 1)
                    viewModel.forget(p.id)
                    viewing = next
                }
            )
        }

        // Плашка «Сохранение…» — последним слоем, поверх любого экрана:
        // считается не экраном, а сетью, поэтому работает и в диалогах,
        // и в настройках, и в админке.
        SavingOverlay()

        // «Ещё раз — выход»: по центру поверх сетки. Тапы не пропускаем —
        // иначе случайное касание во время подсказки открыло бы фото.
        if (exitHint) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) { detectTapGestures { } },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    t("Ещё раз — выход", "Press again to exit"),
                    color = WebColors.Text,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(WebColors.Panel.copy(alpha = 0.95f))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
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
                }
            )
        }

        // Сообщение — внизу экрана и на подложке. По центру оно наезжало на
        // «Сохранение…» с крутилкой, и два текста сливались в один; а без
        // подложки светлые буквы терялись на светлом кадре.
        val noticeAlpha by animateFloatAsState(
            targetValue = if (Notice.text.isEmpty()) 0f else 1f,
            animationSpec = tween(durationMillis = if (Notice.text.isEmpty()) 220 else 120),
            label = "notice"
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
                    .alpha(noticeAlpha)
            ) {
                Text(
                    Notice.text,
                    color = WebColors.Text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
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
    onAdmin: () -> Unit
) {
    val gridState = rememberLazyGridState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // ---- режим выбора, как в Google Фото: долгое нажатие по плитке включает
    // его, кружки появляются на всех плитках, сверху счётчик и «Все», снизу
    // панель действий. Только админу: удалять и скрывать может лишь он.
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var confirmBulkDelete by remember { mutableStateOf(false) }
    var bulkBusy by remember { mutableStateOf(false) }

    // ---- альбомы: null — диалог закрыт, пустой список — «создать новый»,
    // иначе это ids, которые надо положить в выбранный альбом
    var albumPick by remember { mutableStateOf<List<Long>?>(null) }
    var albumBusy by remember { mutableStateOf(false) }
    // Имя по умолчанию для «альбома из выборки»: место или запрос, из которых
    // человек пришёл. null — обычный выбор плиток, подсказки нет.
    var albumSuggest by remember { mutableStateOf<String?>(null) }
    var albumToDelete by remember { mutableStateOf<VAlbum?>(null) }
    /** Настройки своего альбома: открыт всем или снова только для владельца. */
    var albumSettings by remember { mutableStateOf<VAlbum?>(null) }

    fun exitSelection() {
        selecting = false
        selected = emptySet()
    }

    // Сообщение одно на всё приложение — лёгкий текст по центру (см. Notice).
    // Прежние имена оставлены: вызовов много, и все они хотят одного и того же.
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
                    if (hide) t("Скрыто: ${ids.size}", "Hidden: ${ids.size}")
                    else t("Возвращено: ${ids.size}", "Restored: ${ids.size}")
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

    // потеряли админские права — выходим из выбора, кнопки не для нас
    // (выбор теперь доступен всем: альбомы — не админская забава, поэтому
    // выход по смене прав убран — иначе гость терял бы выбор на ровном месте)

    // ---------------- альбомы

    /** Положить выделенное в альбом из списка. */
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

    /** Создать альбом прямо в диалоге. Выделенное — сразу внутрь. */
    fun runCreateAlbum(title: String, shared: Boolean) {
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
                // из панели альбомов: сразу открываем созданный
                viewModel.openAlbum(album)
                return@launch
            }
            val addErr = viewModel.addToAlbum(album.id, ids)
            albumBusy = false
            albumPick = null
            exitSelection()
            if (addErr != null) toast(addErr)
            else toast(t("В «${album.displayName}»: ${ids.size}", "To “${album.displayName}”: ${ids.size}"))
        }
    }

    /** Убрать выделенное из открытого альбома (на диске файлы остаются). */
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
            if (err != null) toast(err)
            else toast(t("Альбом удалён", "Album deleted"))
        }
    }

    // месяцы выбранного года: раскрыты по умолчанию, можно свернуть
    var monthsOpen by rememberSaveable { mutableStateOf(true) }
    // выбрали другой год — раскрываем месяцы снова
    LaunchedEffect(state.year) {
        if (state.year != null) monthsOpen = true
    }

    // свайп вниз = обновить (стандартное решение вместо кнопки ↻)
    val refreshing = state.loading && state.photos.isNotEmpty()
    val pullState = rememberPullRefreshState(
        refreshing = refreshing,
        onRefresh = { viewModel.refresh() }
    )

    // сменили фильтр/поиск/сортировку — возвращаемся к началу ленты
    // similarId в ключах: вход в «похожие» из просмотра не меняет ни один фильтр,
    // и лента оставалась прокрученной там, где человек её оставил — новые соседи
    // начинались с середины, будто ничего не открылось.
    LaunchedEffect(
        state.dir, state.year, state.month, state.day, state.query,
        state.sort, state.kind, state.album, viewModel.similarId
    ) {
        gridState.scrollToItem(0)
        // другой набор файлов — прежнее выделение к нему не относится
        selecting = false
        selected = emptySet()
    }

    // шапка фильтра — ОДИН заголовочный элемент сетки, поэтому уезжает вместе с фото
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
            .navigationBarsPadding()
    ) {
        // системная «назад» в режиме выбора снимает выбор, а не закрывает экран
        BackHandler(enabled = selecting) { exitSelection() }

        // ---------------- несгибаемая шапка: тулбар + поиск
        // (в режиме выбора вместо неё — строка «Выбрано N»)
        if (selecting) {
            SelectionBar(
                count = selected.size,
                allSelected = state.photos.isNotEmpty() && selected.size == state.photos.size,
                onClose = { exitSelection() },
                onAll = {
                    selected = if (state.photos.isNotEmpty() && selected.size == state.photos.size)
                        emptySet() else state.photos.map { it.id }.toSet()
                }
            )
        } else Column(
            Modifier
                .fillMaxWidth()
                .background(WebColors.Bg)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Home,
                    contentDescription = t("В начало", "Home"),
                    // Синий только на главной: открытый альбом — это уже не
                    // начало, и подсвеченный домик там обманывал.
                    tint = if (state.dir.isBlank() && state.album == null &&
                        state.year == null && state.month == null &&
                        state.query.isEmpty() && state.place.isBlank())
                        WebColors.Accent else WebColors.Muted,
                    modifier = Modifier.size(22.dp).clickable { onHome() }
                )
                Spacer(Modifier.width(14.dp))
                // порядок как просил Вова: домик → воронка → полоски → папки
                KindMenu(
                    current = state.kind,
                    isAdmin = viewModel.isAdmin,
                    allowed = viewModel.funnelKinds,
                    counts = viewModel.kindCounts,
                    onPick = { viewModel.setKind(it) }
                )
                Spacer(Modifier.width(14.dp))
                SortMenu(
                    current = state.sort,
                    onPick = { viewModel.setSort(it) }
                )
                // «только альбомы»: папок на диске у человека нет, панель была бы
                // пустой — кнопку не показываем вовсе
                if (viewModel.showFolders) {
                    Spacer(Modifier.width(14.dp))
                    FoldersToggle(
                        open = foldersOpen,
                        // синий и когда панель раскрыта, и когда включён фильтр
                        // папки — иначе не видно, что смотришь не всё
                        active = state.dir.isNotBlank(),
                        onClick = onToggleFolders
                    )
                }
                Spacer(Modifier.width(14.dp))
                AlbumsToggle(
                    open = albumsOpen,
                    active = state.album != null,
                    onClick = onToggleAlbums
                )
                Spacer(Modifier.weight(1f))
                // гаечный ключ — только админу: список учёток и доступов.
                // Сам значок мельче шестерёнки, зато площадка под палец — больше.
                if (viewModel.isAdmin) {
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onAdmin() },
                        contentAlignment = Alignment.Center
                    ) {
                        WrenchIcon(
                            tint = WebColors.Muted,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                }
                Icon(
                    Icons.Filled.Settings,
                    contentDescription = t("Настройки", "Settings"),
                    tint = WebColors.Muted,
                    modifier = Modifier.size(22.dp).clickable { onSettings() }
                )
            }
            Spacer(Modifier.height(8.dp))
            TextField(
                value = searchText,
                onValueChange = onSearchText,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                placeholder = {
                    Text(
                        t("Имя человека или описание фото…", "Person name or photo description…"),
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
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
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable {
                                        onSearchText("")
                                        viewModel.setQuery("")
                                    }
                            )
                            Spacer(Modifier.width(10.dp))
                        }
                        Icon(
                            painterResource(R.drawable.ic_mic),
                            contentDescription = t("Голосовой поиск", "Voice search"),
                            tint = if (searchText.isEmpty()) WebColors.Muted else WebColors.Accent,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable { onVoice() }
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(9.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = WebColors.Panel2,
                    unfocusedContainerColor = WebColors.Panel2,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                    focusedTextColor = WebColors.Text,
                    unfocusedTextColor = WebColors.Text,
                    cursorColor = WebColors.Accent,
                    focusedPlaceholderColor = WebColors.Muted,
                    unfocusedPlaceholderColor = WebColors.Muted
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    viewModel.setQuery(searchText)
                })
            )
        }

        // ---------------- сетка: фильтр дат — её первый элемент, уезжает вверх при прокрутке
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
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
                    modifier = Modifier
                        .fillMaxSize()
                        .pullRefresh(pullState)
                ) {
                    item(key = "filter", span = { GridItemSpan(maxLineSpan) }) {
                        FilterHeader(
                            state = state,
                            viewModel = viewModel,
                            monthsOpen = monthsOpen,
                            onToggleMonths = { monthsOpen = !monthsOpen },
                            foldersOpen = foldersOpen,
                            albumsOpen = albumsOpen,
                            onNewAlbum = { albumPick = emptyList(); albumSuggest = null },
                            onDeleteAlbum = { albumToDelete = it },
                            onAlbumSettings = { albumSettings = it },
                            onAlbumFromView = {
                                // id всей выборки берём у сервера: в ленте только
                                // первая страница, а альбом должен собраться из всего
                                scope.launch {
                                    val ids = viewModel.viewIds()
                                    if (ids.isEmpty()) {
                                        // молчаливый тап — тупик: говорим, что пусто
                                        toast(t("В выборке нет файлов", "Nothing in this selection"))
                                    } else {
                                        albumSuggest = state.place.ifBlank { state.query }
                                        albumPick = ids
                                    }
                                }
                            }
                        )
                    }

                    // «Собрать альбом?»: предложения сборки, только на чистой главной
                    if (viewModel.eventsVisible) {
                        item(key = "events", span = { GridItemSpan(maxLineSpan) }) {
                            EventBand(
                                chips = viewModel.eventChips,
                                collapsed = viewModel.eventsCollapsed,
                                onCollapse = { viewModel.changeEventsCollapsed(it) },
                                onClose = {
                                    // крестик = снять галочку в настройках, иначе
                                    // полка вернулась бы после перезапуска
                                    Settings.setEventsOn(context, false)
                                    viewModel.reloadViewPrefs()
                                    notice(
                                        t(
                                            "Вернуть можно в настройках",
                                            "You can turn it back on in settings"
                                        )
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
                                onSkip = { chip -> viewModel.skipEvent(chip.key) }
                            )
                        }
                    }

                    // «В этот день»: полка под шапкой, только на чистой главной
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
                                            "You can turn it back on in settings"
                                        )
                                    )
                                }
                            )
                        }
                    }

                    if (state.photos.isEmpty()) {
                        item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = state.error ?: if (state.album != null) {
                                    t(
                                        "В альбоме пока пусто — выделите файлы и нажмите «В альбом»",
                                        "The album is empty — select files and tap “To album”"
                                    )
                                } else if (state.kind == "fav") {
                                    t(
                                        "В избранном пока пусто — откройте файл и нажмите ♥",
                                        "No favorites yet — open a file and tap ♥"
                                    )
                                } else if (state.kind == "notes") {
                                    t(
                                        "Заметок пока нет — откройте файл и добавьте текст",
                                        "No notes yet — open a file and add text"
                                    )
                                } else {
                                    t("Ничего не найдено", "Nothing found")
                                },
                                color = WebColors.Muted,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(top = 24.dp)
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
                                    // в режиме выбора тап = поставить/снять галочку
                                    selected = if (photo.id in selected) selected - photo.id
                                    else selected + photo.id
                                } else {
                                    onOpen(photo)
                                }
                            },
                            onLongClick = {
                                // долгое нажатие включает выбор — теперь всем: альбомы
                                // собирает не только админ
                                selecting = true
                                selected = selected + photo.id
                            }
                        )
                    }
                }
            }

            // кольцо по центру вместо кольца у кромки экрана
            RefreshSpinner(rememberHeldRefreshing(refreshing))
        }

        // ---------------- панель действий над выделенным (как в Google Фото)
        if (selecting) {
            val chosen = state.photos.filter { it.id in selected }
            // если всё выделенное уже скрыто — предлагаем вернуть, и наоборот
            val willHide = chosen.isEmpty() || chosen.any { !it.hidden }
            BulkBar(
                count = selected.size,
                hideLabel = if (willHide) t("Скрыть", "Hide") else t("Показать", "Show"),
                willHide = willHide,
                busy = bulkBusy || albumBusy,
                // Право скрывать и право удалять — не одно и то же и не
                // «админ». Человек с разрешением на скрытие раньше видел в
                // мультивыборе только «В альбом», хотя одиночное фото скрыть мог.
                canHide = viewModel.isAdmin || viewModel.canHide,
                canDelete = viewModel.isAdmin || viewModel.canDelete,
                inAlbum = state.album != null,
                onAlbum = { albumPick = selected.toList(); albumSuggest = null },
                onRemoveFromAlbum = { runRemoveFromAlbum() },
                onHide = { runHideMany(willHide) },
                onDelete = { confirmBulkDelete = true }
            )
        }
    }

    if (confirmBulkDelete) {
        val n = selected.size
        AlertDialog(
            onDismissRequest = { if (!bulkBusy) confirmBulkDelete = false },
            title = {
                Text(
                    if (n == 1) t("Удалить файл?", "Delete this file?")
                    else t("Удалить файлы: $n?", "Delete $n files?")
                )
            },
            text = {
                Text(
                    t(
                        "Файлы уедут в корзину на сервере — оттуда их ещё можно вернуть.",
                        "The files go to the server trash — you can still restore them from there."
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { runDeleteMany() },
                    enabled = !bulkBusy
                ) { Text(t("Удалить", "Delete"), color = Color(0xFFFF6B6B)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmBulkDelete = false },
                    enabled = !bulkBusy
                ) { Text(t("Отмена", "Cancel")) }
            }
        )
    }

    // ---- диалог альбомов: и выбор существующего, и создание нового
    albumPick?.let { ids ->
        AlbumPickerDialog(
            albums = viewModel.vAlbums,
            count = ids.size,
            canShare = viewModel.isAdmin,
            busy = albumBusy,
            suggestedTitle = albumSuggest.orEmpty(),
            onCreate = { title, shared -> runCreateAlbum(title, shared) },
            onPick = { runAddToAlbum(it) },
            onDismiss = { if (!albumBusy) { albumPick = null; albumSuggest = null } }
        )
    }

    // ---- удаление альбома (сами фото остаются на месте)
    albumToDelete?.let { a ->
        AlertDialog(
            onDismissRequest = { if (!albumBusy) albumToDelete = null },
            title = { Text(t("Удалить альбом?", "Delete the album?")) },
            text = {
                Text(
                    t(
                        "«${a.displayName}» исчезнет из подборок. Сами фото останутся в галерее.",
                        "“${a.displayName}” will be removed. The photos themselves stay in the gallery."
                    )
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
            }
        )
    }

    // Настройки альбома: пока одно — «виден всем». Галочка сохраняется сразу,
    // кнопки «Сохранить» нет: это свойство, а не форма.
    val setAlbum = albumSettings
    if (setAlbum != null) {
        AlbumSettingsDialog(
            album = setAlbum,
            onHide = {
                scope.launch {
                    val err = viewModel.hideAlbum(setAlbum, true)
                    albumSettings = null
                    toast(
                        if (err != null) err
                        else t(
                            "Альбом скрыт — вернуть можно в настройках",
                            "Album hidden — you can restore it in settings"
                        )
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
                            if (on) t("Альбом открыт всем", "Album is visible to everyone")
                            else t("Альбом снова только ваш", "The album is private again")
                        )
                    }
                }
            },
            onRename = { text -> viewModel.renameAlbum(setAlbum.id, text) },
            onDelete = {
                albumSettings = null
                albumToDelete = setAlbum
            },
            onDismiss = { albumSettings = null }
        )
    }
}

/**
 * Выбор альбома для выделенных файлов — заодно и создание нового.
 * Отдельного экрана нет: альбом — это метка, а не место на диске.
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
    onDismiss: () -> Unit
) {
    // Имя по умолчанию для «альбома из выборки»: место или запрос. Человек
    // его поправит, но придумывать с нуля не придётся.
    var title by remember { mutableStateOf(suggestedTitle) }
    var shared by remember { mutableStateOf(false) }
    val titleFocus = remember { FocusRequester() }
    // Открыли «+ Новый» — курсор сразу в поле: целиться пальцем в пустое
    // поле каждый раз незачем. При добавлении в существующий альбом
    // клавиатуру не выдвигаем, там сначала выбирают альбом.
    LaunchedEffect(Unit) {
        if (count == 0) {
            delay(180)
            runCatching { titleFocus.requestFocus() }
        }
    }
    // Имя не должно совпадать с уже существующим (без учёта регистра):
    // двух «Рыбок» в полке не различить. Сервер тоже проверяет — на случай гонки.
    val dup = albums.firstOrNull {
        title.isNotBlank() &&
            (it.title ?: "").trim().equals(title.trim(), ignoreCase = true)
    }
    // Те же папки, что в полке и в админке: длинная полка одним полотном
    // заставляла листать наугад. Свёрнуто по умолчанию.
    val groups = remember(albums) { albumFolders(albums.map { it.displayName }) }
    var openFolders by rememberSaveable { mutableStateOf(listOf<String>()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (count > 0) t("В альбом: $count", "To album: $count")
                else t("Новый альбом", "New album")
            )
        },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                // Поле и «Создать» — сверху, над списком альбомов. Раньше они
                // стояли под списком, и на длинной полке их приходилось искать
                // прокруткой: человек открывал диалог и не видел, куда писать.
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(t("Название альбома", "Album title")) },
                    singleLine = true,
                    enabled = !busy,
                    isError = dup != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(titleFocus)
                )
                if (dup != null) {
                    Text(
                        t("Альбом «${dup.displayName}» уже есть — введите другое имя",
                          "Album “${dup.displayName}” already exists — pick another name"),
                        color = Color(0xFFFF6B6B),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                if (canShare) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { shared = !shared }
                            .padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = shared,
                            onCheckedChange = { shared = it },
                            enabled = !busy
                        )
                        Text(t("Общий для всех", "Shared with everyone"), fontSize = 13.sp)
                    }
                }
                TextButton(
                    onClick = { onCreate(title, shared) },
                    enabled = title.isNotBlank() && dup == null && !busy
                ) {
                    Text(
                        if (count > 0) t("Создать и добавить", "Create and add")
                        else t("Создать", "Create")
                    )
                }

                // Список существующих альбомов — ниже: он нужен, только когда
                // файлы добавляют в готовый альбом.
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
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (a.shared) "📚" else "🖼", fontSize = 13.sp)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                a.displayName,
                                color = if (a.canEdit) WebColors.Text else WebColors.Muted,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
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
                                hasActive = false
                            ) {
                                openFolders = if (open) openFolders - g.key
                                else openFolders + g.key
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
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text(t("Закрыть", "Close")) }
        }
    )
}

/**
 * Строка режима выбора: ✕, сколько выбрано, «Все» / «Снять все».
 * Заменяет обычную шапку с поиском — как верхняя панель в Google Фото.
 */
@Composable
private fun SelectionBar(
    count: Int,
    allSelected: Boolean,
    onClose: () -> Unit,
    onAll: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(WebColors.Bg)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .height(52.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Filled.Clear,
            contentDescription = t("Отменить выбор", "Cancel selection"),
            tint = WebColors.Text,
            modifier = Modifier
                .size(22.dp)
                .clickable { onClose() }
        )
        Spacer(Modifier.width(16.dp))
        Text(
            if (count == 0) t("Выберите файлы", "Select files")
            else t("Выбрано: $count", "Selected: $count"),
            color = WebColors.Text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.weight(1f))
        Text(
            if (allSelected) t("Снять все", "Clear all") else t("Все", "All"),
            color = WebColors.Accent,
            fontSize = 14.sp,
            modifier = Modifier
                .clickable { onAll() }
                .padding(horizontal = 6.dp, vertical = 4.dp)
        )
    }
}

/** Нижняя панель действий над выделением: в альбом, скрыть/показать и удалить. */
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
    onDelete: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(WebColors.Panel)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // альбомы — общая функция, не админская: папка — по кнопке
        BulkAction(
            label = t("В альбом", "To album"),
            tint = WebColors.Text,
            enabled = count > 0 && !busy,
            modifier = Modifier.weight(1f),
            onClick = onAlbum
        ) {
            Icon(
                painterResource(R.drawable.ic_folder),
                contentDescription = null,
                tint = WebColors.Text,
                modifier = Modifier.size(22.dp)
            )
        }
        if (inAlbum) {
            BulkAction(
                label = t("Убрать", "Remove"),
                tint = WebColors.Text,
                enabled = count > 0 && !busy,
                modifier = Modifier.weight(1f),
                onClick = onRemoveFromAlbum
            ) {
                Icon(
                    Icons.Filled.Clear,
                    contentDescription = null,
                    tint = WebColors.Text,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        if (canHide) {
            BulkAction(
                label = hideLabel,
                tint = WebColors.Text,
                enabled = count > 0 && !busy,
                modifier = Modifier.weight(1f),
                onClick = onHide
            ) {
                HiddenEyeIcon(
                    hidden = willHide,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        if (canDelete) {
            BulkAction(
                label = t("Удалить", "Delete"),
                tint = Color(0xFFFF6B6B),
                enabled = count > 0 && !busy,
                modifier = Modifier.weight(1f),
                onClick = onDelete
            ) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = null,
                    tint = Color(0xFFFF6B6B),
                    modifier = Modifier.size(22.dp)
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
    icon: @Composable () -> Unit
) {
    Column(
        modifier
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.alpha(if (enabled) 1f else 0.45f)) { icon() }
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            color = tint,
            fontSize = 12.sp,
            modifier = Modifier.alpha(if (enabled) 1f else 0.45f)
        )
    }
}

/** Кружок выбора на плитке: пустой — не выбрано, залитый с ✓ — выбрано. */
@Composable
internal fun SelectCircle(checked: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(22.dp)
            .background(
                if (checked) WebColors.Accent else Color.Black.copy(alpha = 0.35f),
                CircleShape
            )
            .border(1.5.dp, if (checked) WebColors.Accent else Color.White, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (checked) {
            Text(
                "✓",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * Блок фильтра по датам: крошки, полоса лет и месяцы.
 * Живёт первым элементом сетки — то есть прокручивается вместе с фотографиями.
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
    onAlbumFromView: () -> Unit
) {
    val selectedYear = state.year
    // окно папок по умолчанию в три строки, можно развернуть вдвое — как месяцы
    var foldersExpanded by rememberSaveable { mutableStateOf(false) }
    // У альбомов птичка другая: своей прокрутки у списка нет, поэтому здесь
    // она прячет строки целиком (как ⌄ у папок в вебе).
    var albumsListOpen by rememberSaveable { mutableStateOf(true) }

    Column(Modifier.fillMaxWidth()) {
        // окно папок — тоже часть прокручиваемого блока, уезжает вместе с датами.
        // Подборки переехали в своё окно 🖼: в общем на них оставалось три строки,
        // а альбомы — это то, что правят руками чаще всего.
        if (foldersOpen && viewModel.showFolders) {
            FolderPanel(
                dir = state.dir,
                folders = viewModel.folders,
                expanded = foldersExpanded,
                onToggleExpand = { foldersExpanded = !foldersExpanded },
                onUp = { viewModel.goUp() },
                onSelf = { viewModel.setDir(state.dir) },
                onPick = { path -> viewModel.setDir(path) },
                onFind = { text -> viewModel.findFolders(text) }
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
                onAlbumSettings = onAlbumSettings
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
                // корневая крошка называет воронку и означает «всё сначала»:
                // раньше она сбрасывала только папку, и в «похожих» тап по
                // тексту «Фото и видео» не делал ничего вообще
                onRoot = { viewModel.goHome() },
                onPickDir = { viewModel.setDir(it) },
                onClearYear = { viewModel.clearYear() },
                onClearMonth = { viewModel.clearMonth() },
                onClearDay = { viewModel.clearDay() },
                onClearAlbum = { viewModel.closeAlbum() },
                onClearSimilar = { viewModel.exitSimilar() },
                onClearPlace = { viewModel.clearPlace() }
            )
        }

        // полоса лет (.timeline) — при поиске тоже, иначе дату не выбрать
        if (viewModel.timeline.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                item {
                    YearCard(
                        label = t("Все", "All"),
                        count = viewModel.timelineTotal,
                        active = state.year == null
                    ) { viewModel.clearYear() }
                }
                items(viewModel.timeline) { y ->
                    YearCard(
                        label = y.year.toString(),
                        count = y.count,
                        active = state.year == y.year
                    ) {
                        if (state.year == y.year) {
                            // повторный тап по активному году — свернуть/раскрыть месяцы
                            onToggleMonths()
                        } else {
                            viewModel.toggleYear(y.year)
                        }
                    }
                }
            }
            Spacer(Modifier.height(7.dp))
        }

        // месяцы выбранного года
        if (selectedYear != null) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(WebColors.Panel2)
                        .border(1.dp, WebColors.Line, RoundedCornerShape(7.dp))
                        .clickable { onToggleMonths() }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        if (monthsOpen) "⌃" else "⌄",
                        color = if (monthsOpen) WebColors.Accent else WebColors.Muted,
                        fontSize = 12.sp
                    )
                }
            }
            Spacer(Modifier.height(5.dp))

            if (monthsOpen && viewModel.currentMonths.isNotEmpty()) {
                MonthGrid(
                    months = viewModel.currentMonths,
                    activeMonth = state.month,
                    onPick = { viewModel.toggleMonth(it) }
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

        // «＋ Альбом» из выборки. Раньше жила внутри блока месяцев, а он
        // рисуется только при выбранном годе: поиск без года оставлял без
        // кнопки вообще. Теперь стоит под строкой итога («найдено · показано»,
        // «имён совпало: N») — там, где человек уже прочитал, что нашлось.
        if (state.query.isNotBlank() || state.place.isNotBlank()) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(WebColors.Panel2)
                        .border(1.dp, WebColors.Line, RoundedCornerShape(7.dp))
                        .clickable { onAlbumFromView() }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        t("＋ Альбом", "＋ Album"),
                        color = WebColors.Text,
                        fontSize = 12.sp
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        Spacer(Modifier.height(4.dp))
    }
}

private fun gridStatusText(state: UiState): String? = when {
    // текст ошибки уже показывается в самой сетке — второй раз не дублируем
    state.error != null -> null
    // сервер понял запрос как человека (возможно, плюс описание)
    state.person.isNotEmpty() -> personStatus(state)
    state.query.isNotEmpty() -> t(
        "найдено ${fmtNum(state.total)} · показано ${fmtNum(state.photos.size)}",
        "${fmtNum(state.total)} found · ${fmtNum(state.photos.size)} shown"
    )
    state.total > 0 -> t(
        "найдено ${fmtNum(state.total)} · показано ${fmtNum(state.photos.size)}",
        "${fmtNum(state.total)} found · ${fmtNum(state.photos.size)} shown"
    )
    else -> null
}

/**
 * Как понят запрос: «Человек: тёща · «шашлыки» · 54». Отдельно от обычного
 * «найдено / показано» — человек и описание внутри его фото ищутся по-другому.
 */
private fun personStatus(state: UiState): String {
    // «День рождения мамы»: дата задаёт рамку, смысл решает, что показать
    // первым. window — фото в окне «дата + неделя»; month — в окне его нет,
    // взяли его фото за месяц рождения; day — снимки этих дней, похожие на
    // праздник; wide — даты в карточке нет.
    // Такого человека в «Людях» нет — говорим прямо, без советов.
    if (state.kinTerm.isNotEmpty() || state.notFound.isNotEmpty()) {
        val term = state.kinTerm.ifEmpty { state.notFound }
        return t("Не нашёл такого человека: «$term»", "No such person: “$term”")
    }
    // День рождения: никаких пояснений про алгоритм — только сколько нашлось.
    if (state.birthMissed || state.birthSem.isNotEmpty() ||
        state.birthLoose.isNotEmpty() || state.birthdays.isNotEmpty()
    ) {
        return if (state.total > 0) t(
            "Найдено: ${fmtNum(state.total)}",
            "${fmtNum(state.total)} found"
        ) else t("Ничего не найдено", "Nothing found")
    }
    var label = t("Человек: ${state.person}", "Person: ${state.person}")
    if (state.personMany > 1) {
        label += t(" · имён совпало: ${state.personMany}", " · ${state.personMany} names matched")
    }
    if (state.personRest.isNotEmpty()) label += " · «${state.personRest}»"
    if (state.narrowMissed.isNotEmpty()) {
        return label + t(
            " · по «${state.narrowMissed}» не нашлось, показываю все",
            " · nothing for “${state.narrowMissed}”, showing all"
        )
    }
    return label + " · " + fmtNum(state.total)
}

/**
 * Хлебные крошки — как `.crumbs` в вебе: серый текст, ссылки акцентные,
 * разделители полупрозрачные, 13 px.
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
    onClearPlace: () -> Unit
) {
    // Крошки показывали только последнюю папку: уйдя на два уровня вглубь,
    // человек не видел, откуда пришёл. Теперь вся цепочка от корня диска,
    // каждое звено кликабельно — прыжок на два уровня вверх одним тапом.
    // Длинную цепочку подрезаем с начала: «… › phone › 2026 › 11».
    val chain = dirChain(dir)
    val visible = if (chain.size > 3) chain.takeLast(3) else chain
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CrumbLink(
            rootCrumbText(kind, isAdmin),
            bold = dir.isBlank() && year == null && albumTitle.isEmpty()
        ) { onRoot() }
        // альбом — не папка: показываем отдельной крошкой с 🖼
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
        // Место: точная выборка «всё, что снято здесь», крестик снимает её
        if (place.isNotBlank()) {
            CrumbSep("›")
            CrumbLink("📍 " + place + " ✕", bold = true) { onClearPlace() }
        }
        // «Похожие на …»: режим, а не фильтр — крестик возвращает всю ленту
        if (similarName.isNotBlank()) {
            CrumbSep("›")
            CrumbLink(
                t("Похожие на «", "Similar to «") + similarName + "» ✕",
                bold = true
            ) { onClearSimilar() }
        }
        // «В этот день»: своя крошка, потому что это число, а не месяц.
        if (day.isNotBlank()) {
            CrumbSep("›")
            CrumbLink(Lang.dayLabel(day) + " ✕", bold = true) { onClearDay() }
        }
    }
}

/**
 * Цепочка папок по пути: («vova», /photos/user/vova) → («2024», …/2024).
 *
 * Первые две части пути технические — `photos` и точка монтирования (`user`,
 * `public`, `media`): человек мыслит именами своих папок, а не точками входа.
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
 * Первая крошка называет то, что выбрано воронкой: с «Видео» писать
 * «Все фото» неправильно — человек видит только видео.
 */
private fun rootCrumbText(kind: String, isAdmin: Boolean): String = when (kind) {
    "photo" -> t("Фото", "Photos")
    "video" -> t("Видео", "Videos")
    "hidden" -> t("Скрытые", "Hidden")
    "fav" -> t("Избранное", "Favorites")
    "notes" -> t("С заметками", "With notes")
    // Корень зовётся так же, как первый пункт воронки: у админа «Фото и
    // видео» (это всё, кроме спрятанного), у обычного человека — «Всё».
    // «Фото и видео» для всех: слово «Всё» и путало, и требовало буквы ё,
    // а этот пункт всё равно значит «всё, что видно», без спрятанного.
    else -> t("Фото и видео", "Photos & videos")
}

@Composable
private fun CrumbLink(text: String, bold: Boolean, onClick: () -> Unit) {
    Text(
        text,
        color = if (bold) WebColors.AccentText else WebColors.Accent,
        fontSize = 13.sp,
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .clickable { onClick() }
            .padding(horizontal = 2.dp, vertical = 2.dp)
    )
}

@Composable
private fun CrumbSep(s: String) {
    Text(
        s,
        color = WebColors.Muted.copy(alpha = 0.5f),
        fontSize = 13.sp,
        modifier = Modifier.padding(horizontal = 5.dp)
    )
}

/**
 * Фильтр по типу — воронка, как `#kindBtn` в вебе, но в мобильном стиле:
 * иконка в тулбаре + выпадающее меню. Акцентная, когда выбран не «Всё».
 */
@Composable
private fun KindMenu(
    current: String,
    isAdmin: Boolean,
    allowed: List<String>,
    /** Сколько файлов даст пункт при текущих фильтрах; пусто — цифр не будет. */
    counts: Map<String, Int> = emptyMap(),
    onPick: (String) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    // Тройка «код — подпись — иконка»: те же значки, что в меню веба,
    // чтобы пункт узнавался по картинке, а не только по слову.
    // Первый пункт: у админа «Фото и видео» (всё, кроме спрятанного), у
    // обычного человека — «Всё». Скрытое ему не выдаётся по правам, и
    // уточнение в названии только сбивало.
    // В воронке — «Все», в крошке на главной — «Фото и видео»: так просил
    // Вова. Это разные места, и путаницы между ними нет.
    val defLabel = t("Все", "All")
    val defIcon = R.drawable.ic_kind_all
    val all = listOf(
        Triple("", defLabel, defIcon),
        // «Всё» с показом спрятанного — только админу
        Triple("all", t("Все", "All"), R.drawable.ic_kind_all),
        Triple("photo", t("Фото", "Photos"), R.drawable.ic_kind_photo),
        Triple("video", t("Видео", "Videos"), R.drawable.ic_kind_video),
        // скрытое по умолчанию видит только админ; пункт идёт перед избранным
        Triple("hidden", t("Скрытые", "Hidden"), R.drawable.ic_kind_hidden),
        Triple("fav", t("Избранное", "Favorites"), R.drawable.ic_kind_fav)
        // «С заметками» из меню убрали (30.12): пункт дублировал поиск,
        // а меню из семи строк читалось хуже. Сам код kind=notes сервер
        // по-прежнему понимает.
    )
    // Код пункта в настройке: у «Всё» пустая строка, в настройке она зовётся "all".
    fun codeOf(kind: String) = if (kind.isBlank()) "all" else kind
    // «Всё» — старшая галочка: включена = разрешено всё (кроме скрытых), а
    // поштучные галочки стоят серыми и неактивными.
    val allOn = allowed.contains("all")
    fun enabled(code: String) = when (code) {
        // «Скрытые» — отдельная опт-ин галочка, «всё» её не включает
        "hidden" -> allowed.contains("hidden")
        "all" -> true
        else -> allOn || allowed.contains(code)
    }
    // Обычный пользователь видит только разрешённые пункты. Если сервер старый
    // и ничего не прислал, allowed = ["all"] → разрешено всё.
    // «Всё» с показом спрятанного — только админу: обычному пользователю
    // скрытое недоступно, и пункт был бы копией первого
    val options = if (isAdmin) all else all.filter {
        it.first != "all" && enabled(codeOf(it.first))
    }
    Box {
        Icon(
            painterResource(R.drawable.ic_filter),
            contentDescription = t("Тип файлов", "File type"),
            tint = if (current.isBlank()) WebColors.Muted else WebColors.Accent,
            // воронка заполняет холст почти целиком и рядом с полосками/папкой
            // кажется крупнее — чуть уменьшаем, чтобы оптика совпала
            modifier = Modifier
                .size(18.dp)
                .clickable { open = true }
        )
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.background(WebColors.Panel2)
        ) {
            options.forEach { (code, name, icon) ->
                val on = enabled(codeOf(code))
                DropdownMenuItem(
                    leadingIcon = {
                        Icon(
                            painterResource(icon),
                            contentDescription = null,
                            tint = when {
                                code == current -> WebColors.Accent
                                // «Скрытые» — не «выключенный» пункт, а отдельная
                                // галочка: серым его показывать не надо
                                isAdmin && !on && code != "hidden" ->
                                    WebColors.Muted.copy(alpha = 0.55f)
                                else -> WebColors.Muted
                            },
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            name,
                            fontSize = 14.sp,
                            color = when {
                                code == current -> WebColors.Accent
                                // у админа «Скрытые» всегда обычного цвета: это
                                // не то же самое, что пункт, запрещённый настройкой
                                isAdmin && !on && code != "hidden" -> WebColors.Muted
                                else -> WebColors.Text
                            }
                        )
                        // цифра справа: видно, что «Фото и видео» = «Фото» + «Видео»
                        val n = counts[if (code.isEmpty()) "visible" else code]
                        if (n != null) {
                            Spacer(Modifier.width(10.dp))
                            Text(
                                fmtCount(n),
                                fontSize = 12.sp,
                                color = WebColors.Muted
                            )
                        }
                        }
                    },
                    // Галочек «что видят остальные» больше нет — от идеи отказались,
                    // воронка стала обычным выбором. Раздачей прав занимается
                    // админка, а не меню фильтра.
                    onClick = {
                        open = false
                        // выключенный пункт обычному пользователю недоступен
                        if (isAdmin || on) onPick(code)
                    }
                )
            }
        }
    }
}

/**
 * Сортировка — стандартная пиктограмма (три полоски).
 * Акцентная, когда порядок отличается от «сначала новые».
 */
/** 26958 → «26 958»: разряды через узкий пробел, как в вебе. */
private fun fmtCount(n: Int): String {
    val s = n.toString()
    val out = StringBuilder()
    for ((i, ch) in s.withIndex()) {
        if (i > 0 && (s.length - i) % 3 == 0) out.append('\u00A0')
        out.append(ch)
    }
    return out.toString()
}

@Composable
private fun SortMenu(current: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }

    Box {
        Icon(
            painterResource(R.drawable.ic_sort),
            contentDescription = t("Порядок фото", "Photo order"),
            tint = if (current == "taken_desc") WebColors.Muted else WebColors.Accent,
            modifier = Modifier
                .size(22.dp)
                .clickable { open = true }
        )
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.background(WebColors.Panel2)
        ) {
            SORTS.forEach { (code, name) ->
                DropdownMenuItem(
                    text = {
                        Text(
                            name,
                            fontSize = 14.sp,
                            color = if (code == current) WebColors.Accent else WebColors.Text
                        )
                    },
                    onClick = {
                        open = false
                        onPick(code)
                    }
                )
            }
        }
    }
}

/** Кнопка 📁 в тулбаре — как `.foldersBtn`: раскрыто или включён фильтр — акцентная. */
@Composable
private fun FoldersToggle(open: Boolean, active: Boolean, onClick: () -> Unit) {
    Icon(
        painterResource(R.drawable.ic_folder),
        contentDescription = t("Папки", "Folders"),
        tint = if (open || active) WebColors.Accent else WebColors.Muted,
        modifier = Modifier
            .size(22.dp)
            .clickable { onClick() }
    )
}

/** Кнопка подборок: своя иконка-стопка, чтобы её не путали с папками. */
@Composable
private fun AlbumsToggle(open: Boolean, active: Boolean, onClick: () -> Unit) {
    Icon(
        painterResource(R.drawable.ic_album),
        contentDescription = t("Альбомы", "Albums"),
        tint = if (open || active) WebColors.Accent else WebColors.Muted,
        modifier = Modifier
            .size(22.dp)
            .clickable { onClick() }
    )
}

/**
 * Окно папок — как `.folderbar` в вебе, только про диск: отдельная панель
 * под тулбаром, две колонки, СВОЯ вертикальная прокрутка, «↰ Наверх» при заходе внутрь.
 * Подборки живут в соседнем окне [AlbumsPanel] — их правят руками, и им нужен воздух.
 * Скрывается целиком кнопкой 📁 (body.folders-collapsed).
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
    onFind: suspend (String) -> List<Folder>
) {
    // поиск по имени на любой глубине: в дереве из сотен каталогов листать
    // вглубь руками — это минуты, а человек обычно помнит имя папки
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
        delay(350)              // пауза после конца ввода, как у поиска фото
        searching = true
        found = onFind(text)
        searching = false
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(WebColors.Panel)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        // ---- папки на диске
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                t("Папки", "Folders") + if (folders.isEmpty()) "" else " · ${folders.size}",
                color = WebColors.Muted,
                fontSize = 11.sp,
                maxLines = 1
            )
            // Поиск живёт в шапке — между «Папки · N» и уголком разворота:
            // отдельная строка съедала высоту списка, а справа было пусто.
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = q,
                onValueChange = { q = it },
                singleLine = true,
                textStyle = TextStyle(color = WebColors.Text, fontSize = 12.sp),
                cursorBrush = SolidColor(WebColors.Accent),
                modifier = Modifier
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
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            inner()
                        }
                        if (q.isNotEmpty()) {
                            Icon(
                                Icons.Filled.Clear,
                                contentDescription = t("Очистить", "Clear"),
                                tint = WebColors.Muted,
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable { q = "" }
                            )
                        }
                    }
                }
            )
            Spacer(Modifier.width(6.dp))
            // Квадрат 26 dp — ровно как у «+» в альбомах: две кнопки в одной
            // строке разной высоты читались как небрежность.
            Box(
                Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(WebColors.Panel2)
                    .border(1.dp, WebColors.Line, RoundedCornerShape(7.dp))
                    .clickable { onToggleExpand() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (expanded) "\u2303" else "\u2304",
                    color = if (expanded) WebColors.Accent else WebColors.Muted,
                    fontSize = 15.sp
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = if (expanded) FOLDER_PANEL_MAX * 2 else FOLDER_PANEL_MAX)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val items = if (q.isNotBlank()) {
                // в результатах видно весь путь от корня, иначе «2024» ничего не говорит
                found.map { f ->
                    FolderRow("\ud83d\udcc1", f.rel ?: f.name, f.count, false) { onPick(f.path) }
                }
            } else buildList<FolderRow> {
                if (dir.isNotBlank()) {
                    add(FolderRow("\u21b0", t("Наверх", "Up"), null, false) { onUp() })
                    add(FolderRow("\ud83d\udcc1", t("Все альбомы", "All albums"), null, true) { onSelf() })
                }
                folders.forEach { f ->
                    add(FolderRow("\ud83d\udcc1", f.name, f.count, false) { onPick(f.path) })
                }
            }
            // две колонки, как в вебе на телефоне (flex-wrap)
            items.chunked(2).forEach { pair ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                        if (searching) t("Ищу…", "Searching…")
                        else t("Папок с таким именем нет", "No folders with that name")
                    } else {
                        t("Нет папок с фото", "No folders with photos")
                    },
                    color = WebColors.Muted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            }
        }
    }
}

/**
 * Название, которое не влезает целиком, едет туда-обратно.
 *
 * Многоточие в узкой панели оставляло три буквы из названия — прочитать
 * альбом было нельзя. Скорость постоянная (≈25 dp/с), поэтому длинное имя
 * не проносится мимо глаз, а короткое вообще не двигается.
 */
@Composable
private fun AutoScrollText(
    text: String,
    color: Color,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    // false — строка едет сама; true — стоит на месте, пока её не потянут
    // пальцем (так живут названия альбомов: в списке из восьми строк
    // бесконечное движение раздражает и мешает попасть пальцем по строке).
    manual: Boolean = false
) {
    // Ширину текста меряем отдельно и БЕЗ ограничений: onTextLayout отдаёт
    // layout.width, а он уже обрезан родителем, поэтому переполнение всегда
    // выходило нулевым и название не ехало.
    var boxW by remember { mutableStateOf(0) }
    val measurer = rememberTextMeasurer()
    val baseStyle = LocalTextStyle.current
    val textW = remember(text, fontSize) {
        measurer.measure(
            text = AnnotatedString(text),
            style = baseStyle.merge(TextStyle(fontSize = fontSize)),
            maxLines = 1,
            softWrap = false,
            constraints = Constraints()
        ).size.width
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    // 8 dp «воздуха» после последней буквы — как у веб-бегущей строки: без
    // него текст упирается в край и обрывается на середине слова.
    val gapPx = with(density) { 8.dp.toPx() }
    val overPx = (textW + gapPx - boxW).coerceAtLeast(0f)
    val shift = with(density) { overPx.toDp() }
    // Скорость постоянная — 75 dp в секунду: короткое название едет медленно,
    // длинное не превращается в титры. Раньше длительность упиралась в потолок
    // и скорость скакала от строки к строке.
    if (manual) {
        // Тянем влево — видим хвост названия; обратно вправо — начало.
        // Дальше нуля не уезжаем: пустого места справа быть не должно.
        var offPx by remember(text) { mutableStateOf(0f) }
        Box(
            modifier
                .clipToBounds()
                .onSizeChanged { boxW = it.width }
                .draggable(
                    state = rememberDraggableState { d ->
                        offPx = (offPx + d).coerceIn(-overPx, 0f)
                    },
                    orientation = Orientation.Horizontal,
                    // строка не «догоняет» палец сразу: тап по названию
                    // по-прежнему открывает альбом
                    startDragImmediately = false
                ),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text,
                color = color,
                fontSize = fontSize,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.offset { IntOffset(offPx.roundToInt(), 0) }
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
        animationSpec = infiniteRepeatable(
            animation = tween(cycle, easing = LinearEasing),
            // Только вперёд: туда-обратно читается как дёрганье, а не как
            // «строка едет». Та же логика, что в вебе.
            repeatMode = RepeatMode.Restart
        ),
        label = "albumNameShift"
    )
    Box(
        modifier
            .clipToBounds()
            .onSizeChanged { boxW = it.width },
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text,
            color = color,
            fontSize = fontSize,
            maxLines = 1,
            softWrap = false,
            // движение занимает 82 % цикла: 9 % стоим в начале, 9 % — в конце,
            // чтобы глаз успел поймать первую букву
            modifier = Modifier.offset(
                x = -(shift * ((phase - 0.09f) / 0.82f).coerceIn(0f, 1f))
            )
        )
    }
}

/**
 * Окно подборок — отдельная панель под своей кнопкой 🖼.
 *
 * Своё сворачивание (по умолчанию развёрнуто на шесть строк: альбомы — то,
 * что правят чаще всего) и своя прокрутка. Папки сюда не подмешиваются:
 * это разные способы разложить фото, и вместе они не помещались.
 */
@Composable
private fun AlbumsPanel(
    albums: List<VAlbum>,
    activeAlbum: Long?,
    /** Развёрнут ли список; свернуть можно птичкой в шапке — как у папок. */
    open: Boolean,
    onToggleOpen: () -> Unit,
    /** Свернуть список: зовём, когда человек уже выбрал подборку. */
    onCollapse: () -> Unit,
    onOpenAlbum: (VAlbum) -> Unit,
    onNewAlbum: () -> Unit,
    onAlbumSettings: (VAlbum) -> Unit
) {
    // Поиск по названию: альбомы уже все загружены, поэтому фильтруем локально —
    // без запроса на каждую букву.
    var q by rememberSaveable { mutableStateOf("") }
    val shown = if (q.isBlank()) albums else albums.filter { a ->
        a.displayName.lowercase().contains(q.trim().lowercase())
    }
    // Однотипные подборки собираем в папки тем же правилом, что и в админке
    // («Новый год · 2009» + «Новый год · 2012» → папка «Новый год»). Поиск
    // фильтрует список до группировки — иначе в папке висели бы не найденные.
    val groups = remember(shown) { albumFolders(shown.map { it.displayName }) }
    // Открытые папки — один список ключей и обычный переключатель. Два набора
    // («открытые» и «закрытые») когда-то уже разъехались: состояние врало.
    // По умолчанию всё свёрнуто — просил Вова 01.01.
    var openFolders by rememberSaveable { mutableStateOf(listOf<String>()) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(WebColors.Panel)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                t("Альбомы", "Albums") + if (albums.isEmpty()) "" else " · ${albums.size}",
                color = WebColors.Muted,
                fontSize = 11.sp,
                maxLines = 1
            )
            // Поле поиска — там же, где у папок: между названием и кнопками.
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = q,
                onValueChange = { q = it },
                singleLine = true,
                textStyle = TextStyle(color = WebColors.Text, fontSize = 12.sp),
                cursorBrush = SolidColor(WebColors.Accent),
                modifier = Modifier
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
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            inner()
                        }
                        if (q.isNotEmpty()) {
                            Icon(
                                Icons.Filled.Clear,
                                contentDescription = t("Очистить", "Clear"),
                                tint = WebColors.Muted,
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable { q = "" }
                            )
                        }
                    }
                }
            )
            Spacer(Modifier.width(6.dp))
            // «+» вместо «+ Новый»: слово отнимало у поиска половину шапки
            Box(
                Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(WebColors.Panel2)
                    .border(1.dp, WebColors.Line, RoundedCornerShape(7.dp))
                    .clickable { onNewAlbum() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "+",
                    color = WebColors.Accent,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Spacer(Modifier.width(6.dp))
            // Та же птичка, что у папок: ⌃ развёрнуто, ⌄ свёрнуто. Список
            // альбомов без своей прокрутки, поэтому «свернуть» = спрятать строки.
            // Тот же квадрат 26 dp, что у «+»: одинаковые кнопки — одинаковая
            // ширина, и поиск не прыгает при сворачивании.
            Box(
                Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(WebColors.Panel2)
                    .border(1.dp, WebColors.Line, RoundedCornerShape(7.dp))
                    .clickable { onToggleOpen() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (open) "\u2303" else "\u2304",
                    color = if (open) WebColors.Accent else WebColors.Muted,
                    fontSize = 15.sp
                )
            }
        }
        // Свёрнуто — три строки, развёрнуто — восемь: полностью прятать
        // подборки оказалось неудобно, а простыня из всех альбомов съедала
        // весь экран. Высоту строки узнаём у первой: шрифт и плотность
        // у людей разные, жёсткое «30 dp» на крупном шрифте режет буквы.
        // 30 — стартовая догадка: с нулём heightIn(max = 0.dp) схлопнул бы
        // список до первой отрисовки. Настоящую высоту узнаём сразу после.
        var rowH by remember { mutableStateOf(30) }
        var rowMeasured by remember { mutableStateOf(false) }
        val rowLimit = if (open) 8 else 3
        Spacer(Modifier.height(6.dp))
        if (albums.isEmpty()) {
            Text(
                t(
                    "Подборок пока нет — выделите фото и нажмите «В альбом»",
                    "No albums yet — select photos and tap “To album”"
                ),
                color = WebColors.Muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        } else if (shown.isEmpty()) {
            Text(
                t("Альбомов с таким именем нет", "No albums with that name"),
                color = WebColors.Muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        } else {
            // Прокрутки внутри окна нет: список показывает все подборки, а
            // страница едет целиком. Длинное название читают пальцем, потянув
            // его влево, — в списке из восьми строк бегущая строка мешала.
            Column(
                Modifier
                    .fillMaxWidth()
                    .then(
                        Modifier.heightIn(
                            max = (rowH * rowLimit + 4 * (rowLimit - 1)).dp
                        )
                    )
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Один альбом в строке: у людей длинные названия, и в двух
                // колонках они не влезали даже с прокруткой. Строка целиком —
                // и текст читается, и ⚙ не приходится искать вслепую.
                // Высота строки меряется один раз по первой подборке —
                // остальные такие же, а мерить каждую значит перерисовывать
                // список на каждое измерение.
                val density = androidx.compose.ui.platform.LocalDensity.current
                var firstRowSeen by remember { mutableStateOf(false) }
                val pick = { a: VAlbum ->
                    onCollapse()
                    onOpenAlbum(a)
                }
                groups.forEach { g ->
                    // Папка из одного альбома — не папка: лишний клик ради
                    // одной строки. Так же решено в админке.
                    if (g.key.isNotEmpty() && g.indexes.size > 1) {
                        val open = g.key in openFolders
                        val hasActive = g.indexes.any { shown[it].id == activeAlbum }
                        AlbumFolderHeader(
                            title = g.key,
                            count = g.indexes.size,
                            open = open,
                            hasActive = hasActive
                        ) {
                            openFolders = if (open) openFolders - g.key
                            else openFolders + g.key
                        }
                        if (open) {
                            g.indexes.forEach { i ->
                                val a = shown[i]
                                AlbumItem(
                                    album = a,
                                    active = a.id == activeAlbum,
                                    onOpen = { pick(a) },
                                    onSettings = { onAlbumSettings(a) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp)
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (!firstRowSeen && !rowMeasured)
                                        Modifier.onGloballyPositioned {
                                            val h = with(density) {
                                                it.size.height.toDp().value.roundToInt()
                                            }
                                            if (h > 0) {
                                                rowH = h
                                                rowMeasured = true
                                                firstRowSeen = true
                                            }
                                        }
                                    else Modifier
                                )
                        )
                    }
                }
            }
        }
    }
}

/**
 * Шапка папки подборок в полке: ▸/▾, название, сколько внутри.
 *
 * Точка справа загорается, когда открытый сейчас альбом лежит в этой
 * свёрнутой папке: иначе после выбора альбома папка схлопнута и непонятно,
 * откуда взялись фотографии в ленте.
 */
@Composable
private fun AlbumFolderHeader(
    title: String,
    count: Int,
    open: Boolean,
    hasActive: Boolean,
    onToggle: () -> Unit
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
                    // Раскрытая папка тоже подсвечивается рамкой: треугольника
                    // больше нет, и без неё состояние читалось бы только по
                    // строкам внутри.
                    open -> WebColors.Accent.copy(alpha = 0.25f)
                    else -> WebColors.Line
                },
                RoundedCornerShape(9.dp)
            )
            .clickable { onToggle() }
            .padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Треугольника слева нет — Вова просил убрать совсем. Раскрытие и
        // сворачивание остаётся тапом по всей строке, а открытость видна по
        // тому, что под папкой стоят альбомы.
        Text("📁", fontSize = 12.sp, color = WebColors.Muted)
        Spacer(Modifier.width(7.dp))
        Text(
            title,
            color = WebColors.Text,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(count.toString(), color = WebColors.Muted, fontSize = 11.5.sp)
    }
}

/** Плитка альбома: 🖼, название, счётчик и ✕ для тех, что можно править. */
@Composable
private fun AlbumItem(
    album: VAlbum,
    active: Boolean,
    onOpen: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (active) WebColors.AccentSoft else WebColors.Panel2)
            .border(
                1.dp,
                if (active) WebColors.Accent.copy(alpha = 0.45f) else WebColors.Line,
                RoundedCornerShape(9.dp)
            )
            .clickable { onOpen() }
            .padding(start = 10.dp, end = 0.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("🖼", fontSize = 12.sp, color = WebColors.Muted)
        Spacer(Modifier.width(7.dp))
        // Название занимает всю свободную ширину. Раньше рядом с ним стояло
        // число, и строка делилась на «начало текста … цифра» — длинное имя
        // обрывалось посередине, хотя справа было пусто.
        AutoScrollText(
            album.displayName,
            color = if (active) WebColors.AccentText else WebColors.Text,
            fontSize = 12.5.sp,
            modifier = Modifier.weight(1f),
            manual = true
        )
        Spacer(Modifier.width(6.dp))
        // Число — у правого края, перед значками: «сколько фото» читают уже
        // после того, как узнали название.
        if (album.count > 0) {
            Text(
                fmtNum(album.count),
                color = WebColors.Muted,
                fontSize = 11.sp,
                maxLines = 1
            )
            Spacer(Modifier.width(4.dp))
        }
        // «Открыт всем» — отдельный значок, он ничего не делает, только говорит,
        // что альбом общий. Стоит ПЕРЕД шестерёнкой: шестерёнка всегда последняя
        // и прижата к правому краю, иначе её ищут не там, где она есть (30.12).
        if (album.visibleAll) {
            Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                Text("👥", fontSize = 14.sp, color = WebColors.Accent, maxLines = 1)
            }
        }
        // ⚙ — настройки своего альбома. Шестерёнка всегда шестерёнка: раньше
        // у общего альбома она превращалась в 👥, и кнопку настроек переставали
        // узнавать. Значки были 11 sp, попасть пальцем было нельзя: теперь
        // каждый — в квадратной площадке 32 dp, а сам значок прижат к правому
        // краю площадки: строка не раздувается, шестерёнка стоит у кромки.
        // У чужого альбома шестерёнка тоже нужна: в ней «Скрыть из моих
        // подборок», иначе альбом, которым поделились, не убрать.
        if (album.canShare || album.canEdit || album.canHide) {
            Box(
                Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSettings() }
                    .padding(end = 3.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Text("⚙", fontSize = 16.sp, color = WebColors.Muted)
            }
        }
        // Удаления в строке нет: оно в настройках альбома. В списке на корзину
        // легко попасть пальцем вместо «открыть», а удаляют редко.
    }
}

/**
 * Настройки своего альбома. Сейчас ручка одна — «виден всем»: по умолчанию
 * альбом личный, и человек сам решает, показать его остальным или нет.
 * Галочка — само действие, отдельной кнопки «Сохранить» нет.
 */
@Composable
private fun AlbumSettingsDialog(
    album: VAlbum,
    onHide: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onRename: suspend (String) -> String?,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    // Имя сохраняется само, как остальные настройки: 900 мс после конца ввода.
    // Кнопки «Сохранить» нет — она нужна действиям, а не свойствам.
    var name by rememberSaveable(album.id) { mutableStateOf(album.displayName) }
    var hint by remember { mutableStateOf("") }
    var hintBad by remember { mutableStateOf(false) }
    // Пояснение к галочке спрятано под «i»: абзац текста под переключателем
    // отодвигал кнопки, а нужен он один раз.
    var showNote by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // Гостевая ссылка — отдельный диалог: в карточку настроек она не влезает,
    // а список ссылок растёт вниз и должен прокручиваться.
    var showGuest by remember { mutableStateOf(false) }
    var showHideNote by remember { mutableStateOf(false) }
    var showGuestNote by remember { mutableStateOf(false) }

    // Имя уходит на сервер одной функцией: и по паузе, и сразу по потере
    // фокуса. Диалог могли закрыть раньше конца паузы — правка терялась.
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
    // Второе окно поверх первого Android показывает, но вернуться из него
    // в настройки уже не получится — поэтому показываем ровно одно.
    if (showGuest) {
        AlbumLinkDialog(album = album, onClose = { showGuest = false })
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Настройки альбома", "Album settings"), fontSize = 16.sp, color = WebColors.Text) },
        text = {
            // Плашка «Сохранение…» живёт в общем слое поверх экрана, но диалог —
            // отдельное окно, поэтому рисуем пилюлю ещё и здесь, по центру.
            Box {
            if (Saving.visible) {
                Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) {
                    SavingPill()
                }
            }
            Column {
                // Чужой альбом переименовывать и раздавать нельзя — в его
                // настройках остаётся ровно одно действие: спрятать у себя.
                if (album.canEdit) {
                Text(t("Название", "Name"), color = WebColors.Muted, fontSize = 11.sp)
                Spacer(Modifier.height(4.dp))
                BasicTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    singleLine = true,
                    textStyle = TextStyle(color = WebColors.Text, fontSize = 14.sp),
                    cursorBrush = SolidColor(WebColors.Accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(WebColors.Panel2)
                        .border(1.dp, WebColors.Line, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp)
                        // Ушёл из поля — сохраняем сразу, не дожидаясь паузы:
                        // диалог закрывают быстрее, чем пройдут 900 мс.
                        .onFocusChanged { if (!it.hasFocus) scope.launch { pushName() } },
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) { inner() }
                    }
                )
                if (hint.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        hint,
                        color = if (hintBad) WebColors.Bad else WebColors.Muted,
                        fontSize = 11.5.sp
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onToggle(!album.visibleAll) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = album.visibleAll,
                        onCheckedChange = { onToggle(it) },
                        // чуть меньше стандартного: галочка тут не главный
                        // элемент, а строка и без неё высокая
                        modifier = Modifier.size(18.dp)
                    )
                    // квадратик вплотную к тексту читался как одна слипшаяся
                    // строка — держим зазор
                    Spacer(Modifier.width(10.dp))
                    Text(
                        t("Доступен всем", "Visible to all"),
                        color = WebColors.Text,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f)
                    )
                    // Серая заливка на тёмной панели сливалась с фоном. Теперь
                    // кружок акцентный: синий контур, синеватая подложка и
                    // светлая буква — видно, что это кнопка.
                    Box(
                        Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(
                                WebColors.Accent.copy(alpha = if (showNote) 0.34f else 0.16f)
                            )
                            .border(1.dp, WebColors.Accent.copy(alpha = 0.65f), CircleShape)
                            .clickable { showNote = !showNote },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "i",
                            color = WebColors.Text,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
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
                                "Only you can change what is inside."
                        ),
                        color = WebColors.Muted,
                        fontSize = 12.sp
                    )
                }
                }
                if (album.canHide) {
                    Spacer(Modifier.height(10.dp))
                    // Птичка «›» обещала переход на другой экран, а строка
                    // просто скрывает альбом. Пояснение ушло под «i»: абзац
                    // под строкой отодвигал «Готово» и «Удалить».
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            t("Скрыть из моих подборок", "Hide from my albums"),
                            color = WebColors.Accent,
                            fontSize = 14.sp,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onHide() }
                                .padding(vertical = 6.dp)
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
                                    "settings → “View”."
                            ),
                            color = WebColors.Muted,
                            fontSize = 11.5.sp
                        )
                    }
                }
                // Ссылка нужна и на закрытый альбом: именно её и отправляют
                // гостю. Поэтому строка стоит отдельно от галочки «Доступен всем».
                if (album.canEdit) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            t("Ссылка для гостей", "Guest link"),
                            color = WebColors.Accent,
                            fontSize = 14.sp,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showGuest = true }
                                .padding(vertical = 6.dp)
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
                                    "and allow uploads."
                            ),
                            color = WebColors.Muted,
                            fontSize = 11.5.sp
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
            // Удаление — редкое и необратимое, поэтому в настройках, а не
            // в строке списка: там на корзину легко попасть пальцем.
            if (album.canEdit) {
                TextButton(onClick = onDelete) {
                    Text(t("Удалить", "Delete"), color = WebColors.Bad)
                }
            }
        }
    )
}

/**
 * Гостевая ссылка на альбом. Гость открывает адрес в браузере и видит только
 * этот альбом: без входа в галерею, без пароля от своей учётки. Ссылка живёт
 * строкой в базе — «Отозвать» удаляет строку и ссылка сразу мертва.
 */
@Composable
private fun AlbumLinkDialog(album: VAlbum, onClose: () -> Unit) {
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
    // какой токен сейчас отзывается — чтобы заблокировать только его кнопку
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

    // «ещё 7 дн.» / «бессрочно» / «истекла» — как в вебе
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
        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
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
                            "No sign-in needed."
                    ),
                    color = WebColors.Muted,
                    fontSize = 11.5.sp
                )

                Spacer(Modifier.height(10.dp))
                Text(t("Срок", "Expiry"), color = WebColors.Muted, fontSize = 11.sp)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // 0 = бессрочно: сервер понимает и null, и ноль
                    listOf(7, 30, 90, 0).forEach { d ->
                        val on = days == d
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (on) WebColors.Accent.copy(alpha = 0.26f) else WebColors.Panel2
                                )
                                .border(
                                    1.dp,
                                    if (on) WebColors.Accent.copy(alpha = 0.7f) else WebColors.Line,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { days = d }
                                .padding(horizontal = 9.dp, vertical = 6.dp)
                        ) {
                            Text(
                                if (d == 0) t("Бессрочно", "Never")
                                else t("$d дн.", "$d d."),
                                color = if (on) WebColors.Text else WebColors.Muted,
                                fontSize = 12.sp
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(WebColors.Panel2)
                        .border(1.dp, WebColors.Line, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp),
                    decorationBox = { inner -> Box(contentAlignment = Alignment.CenterStart) { inner() } }
                )

                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { allowUp = !allowUp }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = allowUp,
                        onCheckedChange = { allowUp = it },
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        t("Разрешить загрузку", "Allow uploads"),
                        color = WebColors.Text,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f)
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
                            val (link, err) = repo.createAlbumLink(
                                album.id, days, pwd.trim().ifBlank { null }, allowUp
                            )
                            busy = false
                            if (link == null) {
                                hint = err ?: t("Не получилось", "Failed")
                                hintBad = true
                            } else {
                                pwd = ""
                                // сразу в буфер: ссылку тут же кому-то отправляют
                                copy(link.url)
                                reload()
                            }
                        }
                    },
                    enabled = !busy
                ) {
                    Text(t("Создать ссылку", "Create link"), color = WebColors.Accent, fontSize = 14.sp)
                }

                if (hint.isNotEmpty()) {
                    Text(
                        hint,
                        color = if (hintBad) WebColors.Bad else WebColors.Muted,
                        fontSize = 11.5.sp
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
                                overflow = TextOverflow.Ellipsis
                            )
                            val bits = mutableListOf(daysText(link.expires))
                            if (link.password) bits.add(t("с паролем", "password"))
                            bits.add(if (link.upload) t("можно загружать", "upload on")
                            else t("только просмотр", "view only"))
                            if (link.views > 0) bits.add(t("открыли ${link.views}", "${link.views} views"))
                            if (link.uploads > 0) bits.add(t("загружено ${link.uploads}", "${link.uploads} files"))
                            Text(
                                bits.joinToString(" · "),
                                color = WebColors.Muted,
                                fontSize = 11.sp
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
                                    enabled = killing != link.token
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
        }
    )
}

private class FolderRow(
    val icon: String,
    val name: String,
    val count: Int?,
    val self: Boolean,
    val onClick: () -> Unit
)

/** Строка папки — как `.folder`: иконка, имя с ellipsis, счётчик справа. */
@Composable
private fun FolderItem(item: FolderRow, modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (item.self) WebColors.AccentSoft else WebColors.Panel2)
            .border(
                1.dp,
                if (item.self) WebColors.Accent.copy(alpha = 0.45f) else WebColors.Line,
                RoundedCornerShape(9.dp)
            )
            .clickable { item.onClick() }
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(item.icon, fontSize = 12.sp, color = WebColors.Muted)
        Spacer(Modifier.width(7.dp))
        Text(
            item.name,
            color = when {
                item.self -> WebColors.AccentText
                item.icon == "↰" -> WebColors.Muted
                else -> WebColors.Text
            },
            fontSize = 12.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        item.count?.let {
            Spacer(Modifier.width(6.dp))
            Text(fmtNum(it), color = WebColors.Muted, fontSize = 11.5.sp)
        }
    }
}

/** Карточка года — как `.year`: подпись 14 px semibold, счётчик 11 px muted. */
@Composable
private fun YearCard(label: String, count: Int, active: Boolean, onClick: () -> Unit) {
    val bg = if (active) WebColors.AccentSoft else WebColors.Panel
    val line = if (active) WebColors.Accent else WebColors.Line
    Column(
        Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .border(1.dp, line, RoundedCornerShape(9.dp))
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            label,
            color = if (active) WebColors.AccentText else WebColors.Text,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            fmtNum(count),
            color = if (active) WebColors.AccentMuted else WebColors.Muted,
            fontSize = 11.sp
        )
    }
}

/**
 * Месяцы выбранного года: сетка карточек 3 в ряд, название слева, счётчик справа,
 * пустые месяцы приглушены — как `.months` / `.month` в веб-версии.
 */
@Composable
private fun MonthGrid(
    months: List<MonthEntry>,
    activeMonth: Int?,
    onPick: (Int) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // как в вебе на узком экране: minmax(104px), gap 6
        val gap = 6.dp
        val cols = (((maxWidth + gap) / (104.dp + gap)).toInt()).coerceIn(2, 4)

        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            months.chunked(cols).forEach { row ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap)
                ) {
                    row.forEach { m ->
                        MonthCard(
                            name = MONTHS.getOrElse(m.month - 1) { m.month.toString() },
                            count = m.count,
                            // повторный тап по выбранному месяцу снимает выбор = весь год
                            active = activeMonth == m.month,
                            enabled = m.count > 0,
                            modifier = Modifier.weight(1f)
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
    onClick: () -> Unit
) {
    val bg = if (active) WebColors.AccentSoft else WebColors.Panel
    val line = if (active) WebColors.Accent else WebColors.Line
    val fg = when {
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
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            name,
            color = fg,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            if (count > 0) fmtNum(count) else "—",
            color = when {
                active -> WebColors.AccentMuted
                enabled -> WebColors.Muted
                else -> WebColors.Muted.copy(alpha = 0.3f)
            },
            fontSize = 11.sp
        )
    }
}

/**
 * «Понял так»: фраза разобрана на человека, время, место и описание.
 *
 * Без этой строки умный разбор выглядит как поломка: человек ввёл
 * «Ксюша на море в 2019», а в ленте фотографии за один год — и непонятно,
 * почему. Крестик сбрасывает поиск целиком, а не прячет плашку: скрытая
 * плашка при живом фильтре — худший из вариантов.
 */
@Composable
private fun AskRow(ask: AskInfo, onClear: () -> Unit) {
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
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            t("Понял так:", "Understood as:"),
            color = WebColors.Muted,
            fontSize = 12.5.sp
        )
        chips.forEach { (label, color) ->
            Spacer(Modifier.width(6.dp))
            Text(
                label,
                color = color,
                fontSize = 12.5.sp,
                maxLines = 1,
                modifier = Modifier
                    .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            "✕",
            color = WebColors.Muted,
            fontSize = 14.sp,
            modifier = Modifier
                .clickable { onClear() }
                .padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

/** Сезон словом, если месяцы сложились в сезон, иначе название месяца. */
@Composable
private fun askTimeRu(ask: AskInfo): String {
    val mons = ask.months.sorted()
    val season = when (mons) {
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
        // свой список: MONTH_NAMES живёт в приватном companion ViewModel
        val names = arrayOf(
            "январь", "февраль", "март", "апрель", "май", "июнь",
            "июль", "август", "сентябрь", "октябрь", "ноябрь", "декабрь"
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
private fun StatusBar(state: UiState, onClearDir: () -> Unit) {
    val text = gridStatusText(state) ?: return

    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            color = WebColors.Muted,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (state.dir.isNotBlank()) {
            Text(
                t("✕ альбом", "✕ album"),
                color = WebColors.Accent,
                fontSize = 13.sp,
                modifier = Modifier.clickable { onClearDir() }
            )
        }
    }
}

/** Плашка-папка — как `.folder`: тёмная панель, рамка, активная — синеватая. */
@Composable
internal fun Chip(
    label: String,
    active: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val bg = when {
        active -> WebColors.AccentSoft
        !enabled -> WebColors.Panel2.copy(alpha = 0.5f)
        else -> WebColors.Panel2
    }
    val line = if (active) WebColors.Accent.copy(alpha = 0.45f) else WebColors.Line
    val fg = when {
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
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = fg, fontSize = 13.sp, maxLines = 1)
    }
}

/**
 * Полка «Собрать альбом?»: горизонтальный список событий.
 *
 * Каждое событие — один день и одно место. «Собрать» создаёт альбом на
 * сервере, «Не надо» просто просит больше не предлагать: файлы не трогаем.
 */
@Composable
private fun EventBand(
    chips: List<EventChip>,
    collapsed: Boolean,
    onCollapse: (Boolean) -> Unit,
    onClose: () -> Unit,
    onAccept: (EventChip) -> Unit,
    onSkip: (EventChip) -> Unit
) {
    val context = LocalContext.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(WebColors.Panel)
            .border(1.dp, WebColors.Line, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = if (collapsed) 8.dp else 10.dp)
    ) {
        Row(
            // Тап по шапке — свернуть и развернуть. Отдельного минуса больше
            // нет: рядом с крестиком он читался как второй способ убрать
            // блок, и человек путался, что из них «совсем».
            Modifier
                .fillMaxWidth()
                .clickable { onCollapse(!collapsed) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Ширину забирает заголовок, а не промежуточный Spacer: иначе
            // в свёрнутом виде счётчик тянул крестик за собой, и он уезжал
            // влево — ровно на ширину разницы «Собрать альбом?» и «▸ 3».
            Text(
                t("Собрать альбом?", "Build an album?"),
                color = WebColors.Text,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            if (collapsed) {
                Text(
                    "▸ " + fmtNum(chips.size),
                    color = WebColors.Muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(start = 6.dp, end = 2.dp)
                )
            }
            // Крестик — ровно как у полки «В этот день»: тот же BandBtn с
            // atEdge и без сдвигов. Любая добавка смещала его от кромки.
            BandBtn("✕", t("Скрыть", "Hide"), atEdge = true) { onClose() }
        }
        // свёрнутая полка на этом заканчивается: только строка заголовка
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
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(WebColors.Panel2)
                    ) {
                        if (src != null) {
                            AsyncImage(
                                // ImageRequest не собираем в теле композиции:
                                // без remember он пересоздавался на каждый кадр
                                // прокрутки и картинка мигала
                                model = remember(chip.cover) {
                                    ImageRequest.Builder(context)
                                        .data(src).crossfade(true).build()
                                },
                                contentDescription = chip.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.width(178.dp)) {
                        // Название едет в одну сторону, как в вебе: обрезанное
                        // «Санкт-Петербург, 5–11 авгус…» ничего не говорит
                        AutoScrollText(
                            chip.title,
                            color = WebColors.Text,
                            fontSize = 13.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            fmtNum(chip.photos) + t(" фото", " photos") +
                                if (chip.videos > 0) " · " + fmtNum(chip.videos) + t(" видео", " videos") else "",
                            color = WebColors.Muted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            modifier = Modifier.padding(top = 1.dp, bottom = 5.dp)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            // «Собрать» и «Не надо» — близнецы: раньше первая
                            // была жирной и с заливкой, и читалась как «главная
                            // кнопка экрана», хотя это равный выбор.
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .border(1.dp, WebColors.Line, RoundedCornerShape(7.dp))
                                    // 34 dp — палец, а не курсор
                                    .clickable { onAccept(chip) }
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    t("Собрать", "Build"),
                                    color = WebColors.Text,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                            }
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .border(1.dp, WebColors.Line, RoundedCornerShape(7.dp))
                                    .clickable { onSkip(chip) }
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    t("Не надо", "Skip"),
                                    color = WebColors.Text,
                                    fontSize = 12.sp,
                                    maxLines = 1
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
 * Кружок «i»: кнопка «показать пояснение». Один размер на все карточки —
 * раньше в настройках альбома он был нарисован руками внутри места.
 */
@Composable
private fun InfoDot(on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(start = 8.dp)
            .size(19.dp)
            .clip(CircleShape)
            .background(
                if (on) WebColors.Accent.copy(alpha = 0.38f)
                else WebColors.Accent.copy(alpha = 0.18f)
            )
            .border(1.dp, WebColors.Accent.copy(alpha = 0.65f), CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text("i", color = WebColors.Text, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

/**
 * Значок-кнопка полки: крестик убирает блок до захода в настройки.
 *
 * atEdge — кнопка последняя в строке: внутренний отступ справа убираем, иначе
 * значок отходит от кромки карточки и кажется сдвинутым влево.
 */
@Composable
private fun BandBtn(
    glyph: String,
    hint: String,
    atEdge: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier
            .padding(start = 2.dp)
            .clip(RoundedCornerShape(7.dp))
            .clickable { onClick() }
            .padding(start = 8.dp, end = if (atEdge) 3.dp else 8.dp, top = 5.dp, bottom = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(glyph, color = WebColors.Muted, fontSize = 14.sp, maxLines = 1)
    }
}

/**
 * «В этот день»: карточка на год, внутри до шести миниатюр.
 *
 * Тап по карточке — лента этого числа в этом году, «Все» — все годы.
 * Полку рисуем только на главной без фильтров: под папкой или в поиске
 * она не соответствует тому, что человек видит в сетке.
 */
@Composable
private fun MemoryBand(
    day: String,
    total: Int,
    years: List<MemoryYear>,
    open: Boolean,
    onOpen: (String, Int?) -> Unit,
    onOpenChange: (Boolean) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(WebColors.Panel)
            .border(1.dp, WebColors.Line, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = if (open) 10.dp else 8.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                // шапка — один жест: открытая полка сворачивается, свёрнутая
                // разворачивается. Отдельный минус убран.
                .clickable { onOpenChange(!open) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                t("В этот день · ", "On this day · ") + Lang.dayLabel(day),
                color = WebColors.Text,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (!open) {
                Text(
                    "▸ " + fmtNum(total),
                    color = WebColors.Muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                )
                BandBtn("✕", t("Скрыть блок", "Hide"), atEdge = true) { onClose() }
            } else {
                Text(
                    t("Все ", "All ") + fmtNum(total),
                    color = WebColors.Muted,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, WebColors.Line, RoundedCornerShape(8.dp))
                        .clickable { onOpen(day, null) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                )
                BandBtn("✕", t("Скрыть блок", "Hide"), atEdge = true) { onClose() }
            }
        }
        // свёрнутая полка на этом заканчивается: только строка заголовка
        if (!open) return
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(years, key = { it.year }) { g ->
                Column(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(WebColors.Panel2)
                        .clickable { onOpen(day, g.year) }
                ) {
                    Row {
                        g.photos.forEach { p ->
                            val src = ApiFactory.absolute(context, p.thumb ?: p.full)
                            Box(Modifier.size(58.dp).background(WebColors.Panel2)) {
                                if (src != null) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(src).crossfade(true).build(),
                                        contentDescription = p.displayTitle,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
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
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

/**
 * «Сколько лет назад» по-русски: 1 год, 2 года, 3 года, 4 года, 5 лет …
 *
 * Сокращение «г.» экономит два знака, но читается как дата. Исключение
 * 11–14 — «лет», хотя последняя цифра там 1–4.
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
    onLongClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val src = ApiFactory.absolute(context, photo.thumb ?: photo.full)

    Box(
        Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(WebColors.Panel2)
            // скрытое от всех видит только админ — приглушаем, чтобы отличать с ходу
            .alpha(if (photo.hidden) 0.45f else 1f)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        if (src != null) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(src).crossfade(true).build(),
                contentDescription = photo.displayTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        // в поиске по смыслу показываем относительную похожесть — как `.tile__score`
        photo.score?.takeIf { it > 0 }?.let {
            Text(
                "${Math.round(it)}%",
                color = Color(0xFFB8F5CF),
                fontSize = 11.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.62f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
        // выбранная плитка подсвечивается акцентом — видно, что войдёт в действие
        if (checked) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(WebColors.Accent.copy(alpha = 0.28f))
            )
        }
        // скрытый файл помечаем перечёркнутым глазиком — плитка уже приглушена,
        // но по одному тону не понять, почему. В режиме выбора тут живёт кружок.
        if (photo.hidden && !selecting) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp)
                    .size(14.dp)
            ) {
                HiddenEyeIcon(hidden = true, outline = true, modifier = Modifier.fillMaxSize())
            }
        }
        // кружок выбора — в левом верхнем углу, как в Google Фото
        if (selecting) {
            SelectCircle(
                checked = checked,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
            )
        }
        // избранное: только сердечко без плашки — тень даёт контраст на светлых кадрах,
        // но не закрывает само фото серым прямоугольником
        if (photo.fav) {
            Text(
                "♥",
                color = Color(0xFFFF4D6D),
                fontSize = 10.sp,
                style = TextStyle(
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.55f),
                        offset = Offset(0f, 1f),
                        blurRadius = 5f
                    )
                ),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(7.dp)
            )
        }
        // видео: треугольник в центре и длительность в углу, как в вебе
        if (photo.isVideo) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(34.dp)
                    .background(Color.Black.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("▶", color = Color.White, fontSize = 13.sp)
            }
            photo.durationText?.let {
                Text(
                    it,
                    color = Color.White,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .background(Color.Black.copy(alpha = 0.62f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        }
    }
}

@Composable
internal fun Center(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}
