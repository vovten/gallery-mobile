package ru.volk.gallerymobile.ui

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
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
import ru.volk.gallerymobile.data.Photo
import ru.volk.gallerymobile.data.ShareResponse

internal enum class Tab { PHOTOS, ALBUMS, SETTINGS }

private val MONTHS = listOf(
    "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
    "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"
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

    // ---- строкa поиска: живёт в шапке, как в веб-версии
    var searchText by remember { mutableStateOf("") }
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

    // ---- просмотрщик фото
    viewing?.let { photo ->
        val list = state.photos
        ViewerScreen(
            photos = list,
            start = photo,
            onClose = { viewing = null },
            onEndReached = { viewModel.loadMore() },
            onShare = { p ->
                shareTarget = p
                shareResult = null
                shareBusy = true
            }
        )
    }

    // ---- окно «Поделиться»
    shareTarget?.let { photo ->
        LaunchedEffect(photo.id) {
            shareBusy = true
            shareResult = viewModel.share(photo)
            shareBusy = false
        }
        ShareSheet(
            photo = photo,
            link = shareResult?.url,
            daysLeft = shareResult?.daysLeft ?: 0,
            busy = shareBusy,
            onClose = {
                shareTarget = null
                shareResult = null
            }
        )
    }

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
                            /* распознавателя нет — молча остаёмся с клавиатурой */
                        }
                    },
                    onOpen = { viewing = it },
                    onLoadMore = { viewModel.loadMore() }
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
    onLoadMore: () -> Unit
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
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Фотографии",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    Icons.Filled.Refresh,
                    contentDescription = "Обновить",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp).clickable { viewModel.refresh() }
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
                shape = RoundedCornerShape(26.dp),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    viewModel.setQuery(searchText)
                })
            )
        }

        // ---------------- полоса лет
        if (viewModel.timeline.isNotEmpty() && state.query.isEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Chip("Все · ${fmtNum(viewModel.timelineTotal)}", state.year == null) {
                        viewModel.clearYear()
                    }
                }
                items(viewModel.timeline) { y ->
                    Chip("${y.year} · ${fmtNum(y.count)}", state.year == y.year) {
                        viewModel.toggleYear(y.year)
                    }
                }
            }
        }

        // ---------------- месяцы выбранного года
        if (state.year != null && viewModel.currentMonths.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Chip("Весь ${state.year}", state.month == null) { viewModel.clearMonth() }
                }
                items(viewModel.currentMonths) { m ->
                    val empty = m.count == 0
                    Chip(
                        label = "${MONTHS.getOrElse(m.month - 1) { m.month.toString() }} · ${if (empty) "—" else fmtNum(m.count)}",
                        active = state.month == m.month,
                        enabled = !empty
                    ) { if (!empty) viewModel.toggleMonth(m.month) }
                }
            }
        }

        // ---------------- папки
        if (state.query.isEmpty() && viewModel.folders.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(viewModel.folders) { f ->
                    Chip(
                        "📁 ${f.name} · ${fmtNum(f.count)}",
                        state.dir == f.path
                    ) { viewModel.toggleDir(f.path) }
                }
            }
        }

        // ---------------- статус
        StatusBar(state, onClearDir = { viewModel.clearDir() })

        when {
            state.loading && state.photos.isEmpty() -> Center {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }

            state.photos.isEmpty() -> Center {
                Text(
                    text = state.error ?: "Ничего не найдено",
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 16.sp,
                    modifier = Modifier.padding(24.dp)
                )
            }

            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 108.dp),
                state = gridState,
                contentPadding = PaddingValues(8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(state.photos, key = { it.id }) { photo ->
                    PhotoTile(photo = photo, onClick = { onOpen(photo) })
                }
            }
        }
    }
}

@Composable
private fun StatusBar(state: UiState, onClearDir: () -> Unit) {
    val text = when {
        state.error != null -> state.error
        state.query.isNotEmpty() -> "Поиск · найдено ${fmtNum(state.total)} · показано ${fmtNum(state.photos.size)}"
        state.total > 0 -> "Найдено: ${fmtNum(state.total)} · показано ${fmtNum(state.photos.size)}"
        else -> null
    } ?: return

    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (state.dir.isNotBlank()) {
            Text(
                "✕ папка",
                color = MaterialTheme.colorScheme.primary,
                fontSize = 12.sp,
                modifier = Modifier.clickable { onClearDir() }
            )
        }
    }
}

@Composable
internal fun Chip(
    label: String,
    active: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val bg = when {
        active -> MaterialTheme.colorScheme.primary
        !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = when {
        active -> MaterialTheme.colorScheme.onPrimary
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(onClick = { if (enabled) onClick() }, shape = RoundedCornerShape(16.dp), color = bg) {
        Text(label, color = fg, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp))
    }
}

@Composable
private fun PhotoTile(photo: Photo, onClick: () -> Unit) {
    val context = LocalContext.current
    val src = ApiFactory.absolute(context, photo.thumb ?: photo.full)

    Box(
        Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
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
        photo.score?.takeIf { it > 0 }?.let {
            Text(
                "${Math.round(it)}%",
                color = Color.White,
                fontSize = 11.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .background(Color.Black.copy(alpha = 0.5f))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }
        photo.faces?.takeIf { it > 0 }?.let {
            Text(
                "👤$it",
                color = Color.White,
                fontSize = 11.sp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .background(Color.Black.copy(alpha = 0.5f))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun AlbumsTab(
    albums: List<Album>,
    years: List<ru.volk.gallerymobile.data.YearEntry>,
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
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(years) { y ->
                    Chip("${y.year} · ${fmtNum(y.count)}", activeYear == y.year) { onPickYear(y.year) }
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
