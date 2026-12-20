package ru.volk.gallerymobile.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.volk.gallerymobile.data.Album
import ru.volk.gallerymobile.data.ApiFactory
import ru.volk.gallerymobile.data.Folder
import ru.volk.gallerymobile.data.GalleryRepository
import ru.volk.gallerymobile.data.Photo
import ru.volk.gallerymobile.data.YearEntry

data class UiState(
    val loading: Boolean = false,
    val photos: List<Photo> = emptyList(),
    val total: Int = 0,
    val query: String = "",
    val sort: String = "taken_desc",
    val dir: String = "",
    val year: Int? = null,
    val month: Int? = null,
    val error: String? = null,
    val statsLine: String? = null
) {
    val subtitle: String?
        get() {
            if (query.isNotEmpty()) return "поиск: $query"
            val parts = buildList {
                if (dir.isNotBlank()) add(dir.substringAfterLast('/'))
                if (year != null) {
                    add(if (month != null) "$year/${month.toString().padStart(2, '0')}" else "$year")
                }
            }
            return parts.joinToString(" / ").takeIf { it.isNotBlank() }
        }
}

class GalleryViewModel : ViewModel() {

    var state by mutableStateOf(UiState())
        private set

    private var repo: GalleryRepository? = null
    private var cursorDir: String? = null

    fun attach(repository: GalleryRepository) {
        if (repo == null) {
            repo = repository
            refresh()
        }
    }

    fun refresh() {
        val r = repo ?: return
        viewModelScope.launch {
            state = state.copy(loading = true, error = null)
            val auth = withContext(Dispatchers.IO) { r.ensureAuth() }
            if (auth != null) {
                state = state.copy(loading = false, error = auth)
                return@launch
            }
            val page = withContext(Dispatchers.IO) {
                r.loadPhotos(
                    offset = 0,
                    limit = PAGE,
                    sort = state.sort,
                    dir = state.dir.ifBlank { null },
                    year = state.year,
                    month = state.month
                )
            }
            val st = withContext(Dispatchers.IO) { r.stats() }
            state = state.copy(
                loading = false,
                photos = page?.items ?: emptyList(),
                total = page?.total ?: 0,
                statsLine = st?.let { "${it.photos} фото · ${it.humanBytes ?: ""}".trim() },
                error = if (page == null) "Сервер не отвечает. Проверь адрес в настройках." else null
            )
        }
    }

    fun loadMore() {
        val r = repo ?: return
        if (state.loading || state.query.isNotEmpty()) return
        if (state.photos.size >= state.total) return
        viewModelScope.launch {
            state = state.copy(loading = true)
            val page = withContext(Dispatchers.IO) {
                r.loadPhotos(
                    offset = state.photos.size,
                    limit = PAGE,
                    sort = state.sort,
                    dir = state.dir.ifBlank { null },
                    year = state.year,
                    month = state.month
                )
            }
            val more = page?.items ?: emptyList()
            state = state.copy(
                loading = false,
                photos = state.photos + more.filter { np -> state.photos.none { it.id == np.id } },
                total = page?.total ?: state.total
            )
        }
    }

    fun search(query: String) {
        val r = repo ?: return
        val q = query.trim()
        if (q.isEmpty()) {
            clearSearch()
            return
        }
        viewModelScope.launch {
            state = state.copy(loading = true, query = q, error = null)
            val auth = withContext(Dispatchers.IO) { r.ensureAuth() }
            if (auth != null) {
                state = state.copy(loading = false, error = auth)
                return@launch
            }
            val page = withContext(Dispatchers.IO) {
                r.search(q, limit = PAGE, dir = state.dir.ifBlank { null })
            }
            state = state.copy(
                loading = false,
                photos = page?.items ?: emptyList(),
                total = page?.total ?: 0,
                error = when {
                    page == null -> "Поиск не ответил"
                    page.items.isEmpty() -> "По запросу «$q» ничего не нашлось"
                    else -> null
                }
            )
        }
    }

    fun clearSearch() {
        state = state.copy(query = "")
        refresh()
    }

    fun setSort(code: String) {
        if (state.sort == code) return
        state = state.copy(sort = code, query = "")
        refresh()
    }

    fun setDir(path: String?) {
        state = state.copy(dir = path ?: "", query = "", year = null, month = null)
        refresh()
    }

    fun setYearMonth(year: Int?, month: Int?) {
        state = state.copy(year = year, month = month, query = "")
        refresh()
    }

    suspend fun folders(parent: String? = null): List<Folder> {
        val r = repo ?: return emptyList()
        r.ensureAuth()
        return withContext(Dispatchers.IO) { r.folders(parent) }
    }

    suspend fun timeline(): List<YearEntry> {
        val r = repo ?: return emptyList()
        r.ensureAuth()
        return withContext(Dispatchers.IO) { r.timeline(dir = state.dir.ifBlank { null }, q = null) }
    }

    suspend fun albums(): List<Album> {
        val r = repo ?: return emptyList()
        r.ensureAuth()
        return withContext(Dispatchers.IO) { r.albums() }
    }

    /** id фото, которое сейчас открыто (для перелистывания). */
    fun indexOf(photo: Photo): Int = state.photos.indexOfFirst { it.id == photo.id }

    fun resetAndRefresh() {
        ApiFactory.invalidate()
        state = UiState()
        refresh()
    }

    private companion object {
        const val PAGE = 60
    }
}
