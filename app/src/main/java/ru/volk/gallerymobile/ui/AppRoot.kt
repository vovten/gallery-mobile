package ru.volk.gallerymobile.ui

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.delay
import ru.volk.gallerymobile.data.Album
import ru.volk.gallerymobile.data.ApiFactory
import ru.volk.gallerymobile.data.Folder
import ru.volk.gallerymobile.data.MonthEntry
import ru.volk.gallerymobile.data.Photo
import ru.volk.gallerymobile.data.ShareResponse
import ru.volk.gallerymobile.data.YearEntry

internal enum class Tab { PHOTOS, ALBUMS, SETTINGS }

private val MONTHS = listOf(
    "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
    "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"
)

private val SORTS = listOf(
    "taken_desc" to "Сначала новые",
    "taken_asc" to "Сначала старые",
    "name_asc" to "По имени",
    "size_desc" to "По размеру"
)

private fun fmtNum(n: Int): String =
    n.toString().reversed().chunked(3).joinToString(" ").reversed()

@Composable
fun AppRoot(viewModel: GalleryViewModel) {
    val state = viewModel.state
    var tab by remember { mutableStateOf(Tab.PHOTOS) }
    var viewing by remember { mutableStateOf<Photo?>(null) }
    var shareTarget by remember { mutableStateOf<Photo?>(null) }
    var shareResult by remember { mutableStateOf<ShareResponse?>(null) }
    var shareBusy by remember { mutableStateOf(false) }

    // ---- строка поиска: живёт в шапке, как #searchForm в веб-версии
    var searchText by remember { mutableStateOf("") }
    // ---- папки скрыты по умолчанию, раскрываются кнопкой 📁 — как body.folders-collapsed
    var foldersOpen by rememberSaveable { mutableStateOf(false) }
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

    // пауза 1.2 с после последнего символа — как SEARCH_DELAY в веб-версии
    var debounceReady by remember { mutableStateOf(false) }
    LaunchedEffect(searchText) {
        if (!debounceReady) {
            debounceReady = true
            return@LaunchedEffect
        }
        delay(1200)
        viewModel.setQuery(searchText)
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    NavTab("Фото", Tab.PHOTOS, tab, Icons.Filled.Home) { tab = it }
                    NavTab("Альбомы", Tab.ALBUMS, tab, Icons.AutoMirrored.Filled.List) { tab = it }
                    NavTab("Настройки", Tab.SETTINGS, tab, Icons.Filled.Settings) { tab = it }
                }
            }
        ) { pad ->
            Box(Modifier.fillMaxSize().padding(pad)) {
                when (tab) {
                    Tab.PHOTOS -> PhotosTab(
                        state = state,
                        viewModel = viewModel,
                        searchText = searchText,
                        onSearchText = { searchText = it },
                        onVoice = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Что искать?")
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
                        onToggleFolders = { foldersOpen = !foldersOpen }
                    )

                    Tab.ALBUMS -> AlbumsTab(
                        albums = viewModel.albums,
                        years = viewModel.timeline,
                        busy = viewModel.facetsLoading,
                        activeDir = state.dir,
                        activeYear = state.year,
                        onLoad = { viewModel.reloadFacets() },
                        onPick = { album ->
                            viewModel.toggleDir(album.id)
                            tab = Tab.PHOTOS
                        },
                        onPickYear = { year ->
                            viewModel.toggleYear(year)
                            tab = Tab.PHOTOS
                        }
                    )

                    Tab.SETTINGS -> SettingsScreen(
                        onSaved = {
                            viewModel.resetAndRefresh()
                            searchText = ""
                            tab = Tab.PHOTOS
                        }
                    )
                }
            }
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
                }
            )
        }

        // ---- окно «Поделиться» — поверх просмотрщика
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
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.NavTab(
    label: String,
    value: Tab,
    current: Tab,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: (Tab) -> Unit
) {
    NavigationBarItem(
        selected = current == value,
        onClick = { onClick(value) },
        icon = { Icon(icon, contentDescription = null) },
        label = { Text(label, fontSize = 12.sp) }
    )
}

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
    onToggleFolders: () -> Unit
) {
    val gridState = rememberLazyGridState()

    LaunchedEffect(gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index, state.photos.size) {
        val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        if (last >= state.photos.size - 12 && state.photos.isNotEmpty()) onLoadMore()
    }

    Column(Modifier.fillMaxSize()) {
        // ---------------- шапка с поиском
        Column(
            Modifier
                .fillMaxWidth()
                .background(WebColors.Bg)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SortMenu(
                    current = state.sort,
                    hidden = state.query.isNotEmpty(), // в поиске сервер сам решает порядок
                    onPick = { viewModel.setSort(it) }
                )
                Spacer(Modifier.width(7.dp))
                // кнопка 📁 — прячет/показывает окно папок, как .foldersBtn в вебе
                FoldersToggle(open = foldersOpen, onClick = onToggleFolders)
                Spacer(Modifier.weight(1f))
                Icon(
                    Icons.Filled.Refresh,
                    contentDescription = "Обновить",
                    tint = WebColors.Muted,
                    modifier = Modifier.size(22.dp).clickable { viewModel.refresh() }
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
                        "Имя человека или описание фото…",
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (searchText.isNotEmpty()) {
                            Icon(
                                Icons.Filled.Clear,
                                contentDescription = "Очистить",
                                modifier = Modifier
                                    .size(22.dp)
                                    .clickable {
                                        onSearchText("")
                                        viewModel.setQuery("")
                                    }
                            )
                            Spacer(Modifier.width(10.dp))
                        }
                        Text(
                            "🎤",
                            fontSize = 18.sp,
                            modifier = Modifier.clickable { onVoice() }
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(9.dp), // как `.search__input`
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

        // ---------------- окно папок (.folderbar) — раскрывается кнопкой 📁
        if (foldersOpen) {
            FolderPanel(
                dir = state.dir,
                folders = viewModel.folders,
                onUp = { viewModel.goUp() },
                onSelf = { viewModel.setDir(state.dir) },
                onPick = { path -> viewModel.setDir(path) }
            )
        }

        // ---------------- фильтр дат: прибит к верху, не уезжает с фото
        val selectedYear = state.year
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = if (foldersOpen) 300.dp else 340.dp)
                .verticalScroll(rememberScrollState())
                .padding(start = 12.dp, end = 12.dp)
        ) {
            Box(Modifier.padding(top = 4.dp, bottom = 7.dp)) {
                Crumbs(
                    dir = state.dir,
                    year = state.year,
                    month = state.month,
                    onRoot = { viewModel.setDir("") },
                    onClearDir = { viewModel.setDir("") },
                    onClearYear = { viewModel.clearYear() },
                    onClearMonth = { viewModel.clearMonth() }
                )
            }

            // полоса лет (.timeline)
            if (viewModel.timeline.isNotEmpty() && state.query.isEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    item {
                        YearCard(
                            label = "Все",
                            count = viewModel.timelineTotal,
                            active = state.year == null
                        ) { viewModel.clearYear() }
                    }
                    items(viewModel.timeline) { y ->
                        YearCard(
                            label = y.year.toString(),
                            count = y.count,
                            active = state.year == y.year
                        ) { viewModel.toggleYear(y.year) }
                    }
                }
                Spacer(Modifier.height(7.dp))
            }

            // месяцы выбранного года (.months)
            if (selectedYear != null && viewModel.currentMonths.isNotEmpty()) {
                MonthGrid(
                    year = selectedYear,
                    yearCount = viewModel.timeline.firstOrNull { it.year == selectedYear }?.count ?: 0,
                    months = viewModel.currentMonths,
                    activeMonth = state.month,
                    onAll = { viewModel.clearMonth() },
                    onPick = { viewModel.toggleMonth(it) }
                )
                Spacer(Modifier.height(7.dp))
            }

            // папки-чипы убраны: папки живут в отдельном окне (.folderbar)
            if (gridStatusText(state) != null) StatusBar(state, onClearDir = { viewModel.setDir("") })
        }

        // ---------------- только фотографии скроллятся
        if (state.loading && state.photos.isEmpty()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = WebColors.Accent)
            }
        } else if (state.photos.isEmpty()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.TopCenter
            ) {
                Text(
                    text = state.error ?: "Ничего не найдено",
                    color = WebColors.Muted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 24.dp)
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 110.dp),
                state = gridState,
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                items(state.photos, key = { it.id }) { photo ->
                    PhotoTile(photo = photo, onClick = { onOpen(photo) })
                }
            }
        }
    }
}

private fun gridStatusText(state: UiState): String? = when {
    state.error != null -> state.error
    state.query.isNotEmpty() -> "найдено ${fmtNum(state.total)} · показано ${fmtNum(state.photos.size)}"
    state.total > 0 -> "найдено ${fmtNum(state.total)} · показано ${fmtNum(state.photos.size)}"
    else -> null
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
    onRoot: () -> Unit,
    onClearDir: () -> Unit,
    onClearYear: () -> Unit,
    onClearMonth: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CrumbLink("Все фото", bold = dir.isBlank() && year == null) { onRoot() }
        if (dir.isNotBlank()) {
            CrumbSep("›")
            CrumbLink(dir.trimEnd('/').substringAfterLast('/'), bold = true) { onClearDir() }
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
    }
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

/** Сортировка — как `<select id="sort">` в вебе; в поиске прячется. */
@Composable
private fun SortMenu(current: String, hidden: Boolean, onPick: (String) -> Unit) {
    if (hidden) return
    var open by remember { mutableStateOf(false) }
    val label = SORTS.firstOrNull { it.first == current }?.second ?: "Сначала новые"

    Box {
        Row(
            Modifier
                .clip(RoundedCornerShape(9.dp))
                .background(WebColors.Panel2)
                .border(1.dp, WebColors.Line, RoundedCornerShape(9.dp))
                .clickable { open = true }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = WebColors.Text, fontSize = 13.5.sp)
            Spacer(Modifier.width(6.dp))
            Text("▾", color = WebColors.Muted, fontSize = 11.sp)
        }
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

/** Кнопка 📁 в тулбаре — как `.foldersBtn`: раскрыто — акцентная, стрелка вниз. */
@Composable
private fun FoldersToggle(open: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(WebColors.Panel2)
            .border(
                1.dp,
                if (open) WebColors.Accent else WebColors.Line,
                RoundedCornerShape(9.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("📁", fontSize = 14.sp)
        Spacer(Modifier.width(3.dp))
        Text(
            if (open) "▾" else "▸",
            color = if (open) WebColors.Accent else WebColors.Muted,
            fontSize = 12.sp
        )
    }
}

/**
 * Окно папок — как `.folderbar` в вебе: отдельная панель под тулбаром,
 * две колонки, СВОЯ вертикальная прокрутка, «↰ Наверх» при заходе внутрь.
 * Скрывается целиком кнопкой 📁 (body.folders-collapsed).
 */
@Composable
private fun FolderPanel(
    dir: String,
    folders: List<Folder>,
    onUp: () -> Unit,
    onSelf: () -> Unit,
    onPick: (String) -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(WebColors.Panel)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                // как `.folderbar__list { max-height: 96px }` на телефоне
                .heightIn(max = 150.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val items = buildList<FolderRow> {
                if (dir.isNotBlank()) {
                    add(FolderRow("↰", "Наверх", null, false) { onUp() })
                    add(FolderRow("📁", "Вся папка", null, true) { onSelf() })
                }
                folders.forEach { f ->
                    add(FolderRow("📁", f.name, f.count, false) { onPick(f.path) })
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
                    "Нет папок с фото",
                    color = WebColors.Muted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            }
        }
    }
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
    year: Int,
    yearCount: Int,
    months: List<MonthEntry>,
    activeMonth: Int?,
    onAll: () -> Unit,
    onPick: (Int) -> Unit
) {
    val all = listOf(MonthEntry(month = 0, count = yearCount)) + months

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // как в вебе на узком экране: minmax(104px), gap 6
        val gap = 6.dp
        val cols = (((maxWidth + gap) / (104.dp + gap)).toInt()).coerceIn(2, 4)

        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            all.chunked(cols).forEach { row ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap)
                ) {
                    row.forEach { m ->
                        val isAll = m.month == 0
                        val empty = !isAll && m.count == 0
                        val active = if (isAll) activeMonth == null else activeMonth == m.month
                        MonthCard(
                            name = if (isAll) "Весь $year" else MONTHS.getOrElse(m.month - 1) { m.month.toString() },
                            count = m.count,
                            active = active,
                            enabled = !empty,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isAll) onAll() else onPick(m.month)
                        }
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
                "✕ папка",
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

@Composable
private fun PhotoTile(photo: Photo, onClick: () -> Unit) {
    val context = LocalContext.current
    val src = ApiFactory.absolute(context, photo.thumb ?: photo.full)

    Box(
        Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(WebColors.Panel2)
            .clickable { onClick() }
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
    }
}

@Composable
private fun AlbumsTab(
    albums: List<Album>,
    years: List<YearEntry>,
    busy: Boolean,
    activeDir: String,
    activeYear: Int?,
    onLoad: () -> Unit,
    onPick: (Album) -> Unit,
    onPickYear: (Int) -> Unit
) {
    val context = LocalContext.current

    LaunchedEffect(Unit) { if (albums.isEmpty()) onLoad() }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Альбомы",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Icon(
                Icons.Filled.Refresh,
                contentDescription = "Обновить",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp).clickable { onLoad() }
            )
        }

        if (busy && albums.isEmpty()) {
            Center { CircularProgressIndicator(color = MaterialTheme.colorScheme.primary) }
            return
        }

        if (years.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(years) { y ->
                    YearCard("${y.year}", y.count, activeYear == y.year) { onPickYear(y.year) }
                }
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 150.dp),
            contentPadding = PaddingValues(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(albums, key = { it.id }) { album ->
                val src = ApiFactory.absolute(context, album.cover)
                val selected = activeDir == album.id
                Column(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                            else MaterialTheme.colorScheme.surface
                        )
                        .clickable { onPick(album) }
                        .padding(6.dp)
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1.2f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        if (src != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(src).crossfade(true).build(),
                                contentDescription = album.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        album.displayName,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${album.photoCount} фото",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
internal fun Center(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}
