package ru.volk.gallerymobile.ui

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.launch
import ru.volk.gallerymobile.data.Album
import ru.volk.gallerymobile.data.ApiFactory
import ru.volk.gallerymobile.data.Folder
import ru.volk.gallerymobile.data.Photo
import ru.volk.gallerymobile.data.Settings

internal enum class Tab { PHOTOS, SEARCH, ALBUMS, SETTINGS }

@Composable
fun AppRoot(viewModel: GalleryViewModel) {
    val state = viewModel.state
    var tab by remember { mutableStateOf(Tab.PHOTOS) }
    var viewing by remember { mutableStateOf<Photo?>(null) }
    var albums by remember { mutableStateOf<List<Album>>(emptyList()) }
    var years by remember { mutableStateOf<List<ru.volk.gallerymobile.data.YearEntry>>(emptyList()) }
    var albumBusy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    viewing?.let { photo ->
        ViewerScreen(
            photos = state.photos,
            start = photo,
            onClose = { viewing = null }
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                NavTab("Фото", Tab.PHOTOS, tab, Icons.Filled.Home) { tab = it }
                NavTab("Поиск", Tab.SEARCH, tab, Icons.Filled.Search) { tab = it }
                NavTab("Альбомы", Tab.ALBUMS, tab, Icons.AutoMirrored.Filled.List) { tab = it }
                NavTab("Настройки", Tab.SETTINGS, tab, Icons.Filled.Settings) { tab = it }
            }
        }
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            when (tab) {
                Tab.PHOTOS -> PhotosTab(
                    state = state,
                    onOpen = { viewing = it },
                    onRefresh = { viewModel.refresh() },
                    onLoadMore = { viewModel.loadMore() },
                    onSort = { viewModel.setSort(it) },
                    onClearFilter = { viewModel.setDir(null) }
                )

                Tab.SEARCH -> SearchTab(
                    state = state,
                    onSearch = { viewModel.search(it) },
                    onClear = { viewModel.clearSearch() },
                    onOpen = { viewing = it }
                )

                Tab.ALBUMS -> AlbumsTab(
                    albums = albums,
                    years = years,
                    busy = albumBusy,
                    activeDir = state.dir,
                    activeYear = state.year,
                    onLoad = {
                        albumBusy = true
                        scope.launch {
                            albums = viewModel.albums()
                            years = viewModel.timeline()
                            albumBusy = false
                        }
                    },
                    onPick = { album ->
                        viewModel.setDir(album.id)
                        tab = Tab.PHOTOS
                    },
                    onPickYearMonth = { y, m ->
                        viewModel.setYearMonth(y, m)
                        tab = Tab.PHOTOS
                    }
                )

                Tab.SETTINGS -> SettingsScreen(
                    onSaved = {
                        viewModel.resetAndRefresh()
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
    onOpen: (Photo) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onSort: (String) -> Unit,
    onClearFilter: () -> Unit
) {
    val gridState = rememberLazyGridState()

    LaunchedEffect(gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index, state.photos.size) {
        val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        if (last >= state.photos.size - 12 && state.photos.isNotEmpty() &&
            !state.loading && state.total > state.photos.size
        ) {
            onLoadMore()
        }
    }

    Column(Modifier.fillMaxSize()) {
        Header(
            title = if (state.query.isEmpty()) "Галерея" else "Поиск",
            subtitle = state.subtitle ?: state.statsLine,
            onRefresh = onRefresh
        )

        if (state.query.isEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(SORTS) { (code, label) ->
                    Chip(label = label, active = state.sort == code) { onSort(code) }
                }
                if (state.dir.isNotBlank() || state.year != null) {
                    item { Chip(label = "Сбросить", active = false) { onClearFilter() } }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        when {
            state.loading && state.photos.isEmpty() -> Center {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }

            state.photos.isEmpty() -> Center {
                Text(
                    text = state.error ?: "Пусто",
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
private fun Header(title: String, subtitle: String?, onRefresh: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent))
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
            subtitle?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            Icons.Filled.Refresh,
            contentDescription = "Обновить",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(26.dp).clickable { onRefresh() }
        )
    }
}

private val SORTS = listOf(
    "taken_desc" to "Новые",
    "taken_asc" to "Старые",
    "name_asc" to "По имени",
    "size_desc" to "По размеру"
)

@Composable
internal fun Chip(label: String, active: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            label,
            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
        )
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
    onPickYearMonth: (Int, Int) -> Unit
) {
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        if (albums.isEmpty()) onLoad()
    }

    Column(Modifier.fillMaxSize()) {
        Header(
            title = "Альбомы",
            subtitle = if (albums.isEmpty()) null else "${albums.size} папок",
            onRefresh = onLoad
        )

        if (busy && albums.isEmpty()) {
            Center { CircularProgressIndicator(color = MaterialTheme.colorScheme.primary) }
            return
        }

        if (years.isNotEmpty()) {
            Text(
                "По годам",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                modifier = Modifier.padding(start = 14.dp, top = 2.dp, bottom = 4.dp)
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(years) { y ->
                    Chip(
                        label = "${y.year} · ${y.count}",
                        active = activeYear == y.year
                    ) { onPickYearMonth(y.year, 1) }
                }
            }
            Spacer(Modifier.height(10.dp))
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
