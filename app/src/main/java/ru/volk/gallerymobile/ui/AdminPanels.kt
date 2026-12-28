package ru.volk.gallerymobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import ru.volk.gallerymobile.data.AdminScanConfig
import ru.volk.gallerymobile.data.AdminSettingsRequest
import ru.volk.gallerymobile.data.FaceCluster
import ru.volk.gallerymobile.data.GalleryRepository
import ru.volk.gallerymobile.data.TrashCounts
import ru.volk.gallerymobile.data.TrashPhoto
import ru.volk.gallerymobile.data.ApiFactory

/**
 * Три панели админки, которые в вебе живут отдельными кнопками: «Настройки»,
 * «Мусор и документы» и «Люди на фото». Смысл тот же, но под палец:
 * те же ручки, только сетка и поля компактнее.
 */

/* ------------------------------------------------------------------ настройки */

/** Глобальные ручки: задержка поиска и скрытие документов. Действуют на всех. */
@Composable
fun AdminSettingsPane(repo: GalleryRepository, onMsg: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var delay by remember { mutableStateOf("") }
    var min by remember { mutableStateOf(0) }
    var max by remember { mutableStateOf(0) }
    var hideDocs by remember { mutableStateOf(false) }
    var hiddenCount by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var scanBusy by remember { mutableStateOf(false) }
    var scanCfg by remember { mutableStateOf<AdminScanConfig?>(null) }

    suspend fun load() {
        loading = true
        val (d, err) = repo.adminSettings()
        loading = false
        if (d == null) {
            error = err
            return
        }
        error = null
        delay = d.searchDelayMs.toString()
        min = d.min
        max = d.max
        hideDocs = d.hideDocuments
        hiddenCount = d.docsFlagged?.hidden ?: 0
        scanCfg = repo.adminScanConfig()
    }

    LaunchedEffect(Unit) { load() }

    if (loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = WebColors.Accent)
        }
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        error?.let {
            Text(it, color = WebColors.Bad, fontSize = 13.sp)
            TextButton(onClick = { scope.launch { load() } }) { Text(t("Повторить", "Retry")) }
            Spacer(Modifier.height(8.dp))
        }

        AdminPanelTitle(t("Поиск", "Search"))
        Text(
            t(
                "Сколько ждать после последней буквы. Допустимо $min–$max мс. Действует на всех.",
                "How long to wait after the last letter. Allowed $min–$max ms. Applies to everyone."
            ),
            color = WebColors.Muted,
            fontSize = 11.sp
        )
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = delay,
                onValueChange = { v -> delay = v.filter { it.isDigit() }.take(5) },
                singleLine = true,
                label = { Text(t("Задержка, мс", "Delay, ms"), fontSize = 11.sp) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.width(140.dp)
            )
            Spacer(Modifier.width(10.dp))
            AdminButton(t("Сохранить", "Save"), !busy) {
                val v = delay.toIntOrNull()
                if (v == null) {
                    onMsg(t("Нужно число", "A number is required"))
                    return@AdminButton
                }
                busy = true
                scope.launch {
                    val (d, err) = repo.saveSettings(AdminSettingsRequest(searchDelayMs = v))
                    busy = false
                    if (d == null) onMsg(err ?: t("Ошибка", "Error"))
                    else {
                        delay = d.searchDelayMs.toString()
                        onMsg(t("Задержка: ${d.searchDelayMs} мс", "Delay: ${d.searchDelayMs} ms"))
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        AdminPanelTitle(t("Полное сканирование", "Full scan"))
        Text(
            t(
                "Скан обходит все фото-корни: подхватывает новые файлы и убирает записи " +
                    "удалённых. Идёт фоном, галереей можно пользоваться. Расписание " +
                    "задаётся в веб-админке.",
                "The scan walks every photo root: it picks up new files and drops records " +
                    "of deleted ones. It runs in the background, the gallery stays usable. " +
                    "The schedule is set in the web admin."
            ),
            color = WebColors.Muted,
            fontSize = 11.sp
        )
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            AdminButton(
                if (scanBusy) t("Запускаю…", "Starting…") else t("🔍 Сканировать сейчас", "🔍 Scan now"),
                !scanBusy
            ) {
                scanBusy = true
                scope.launch {
                    val (ok, err) = repo.scanNow()
                    scanBusy = false
                    if (ok) onMsg(t("Скан запущен", "The scan has started"))
                    else onMsg(err ?: t("Ошибка", "Error"))
                }
            }
        }

        val whenText = scanWhenText(scanCfg)
        if (whenText != null) {
            Text(
                whenText,
                color = WebColors.Muted,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        Spacer(Modifier.height(18.dp))
        AdminPanelTitle(t("Документы и мусор", "Documents and junk"))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = hideDocs,
                onCheckedChange = { on ->
                    hideDocs = on
                    busy = true
                    scope.launch {
                        val (d, err) = repo.saveSettings(AdminSettingsRequest(hideDocuments = on))
                        busy = false
                        if (d == null) {
                            hideDocs = !on
                            onMsg(err ?: t("Ошибка", "Error"))
                        } else {
                            hideDocs = d.hideDocuments
                            onMsg(
                                if (d.hideDocuments) t("Документы скрыты", "Documents are hidden")
                                else t("Документы показываются", "Documents are shown")
                            )
                        }
                    }
                }
            )
            Column(Modifier.weight(1f)) {
                Text(t("Скрывать документы", "Hide documents"), fontSize = 13.sp, color = WebColors.Text)
                Text(
                    if (hiddenCount > 0) {
                        t(
                            "Сканы, фото бумаг, квитанции, схемы. Сейчас распознано $hiddenCount фото.",
                            "Scans, papers, receipts, schemes. $hiddenCount photos recognised so far."
                        )
                    } else {
                        t(
                            "Сканы, фото бумаг, квитанции, схемы. Действует на всех.",
                            "Scans, papers, receipts, schemes. Applies to everyone."
                        )
                    },
                    color = WebColors.Muted,
                    fontSize = 11.sp
                )
            }
        }
        Text(
            t(
                "Порог и разметка «мусора» — на вкладке «Мусор».",
                "The junk threshold and labelling live on the “Junk” tab."
            ),
            color = WebColors.Muted,
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 10.dp)
        )
    }
}

/* --------------------------------------------------------------------- мусор */

private val TRASH_VIEWS = listOf(
    "all" to t("Все", "All"),
    "marked" to t("Мусор", "Junk"),
    "unmarked" to t("Без метки", "Unmarked"),
    "hidden" to t("Скрытые", "Hidden"),
    "visible" to t("Видимые", "Visible")
)

/**
 * Разметка мусора: сетка фото с двумя кнопками на карточке, порог автоскрытия
 * и кнопка обучения. Считает сервис поиска, телефон только передаёт метки.
 */
@Composable
fun AdminTrashPane(repo: GalleryRepository, onMsg: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var view by remember { mutableStateOf("all") }
    var query by remember { mutableStateOf("") }
    var applied by remember { mutableStateOf("") }
    var key by remember { mutableStateOf(0) }

    var photos by remember { mutableStateOf<List<TrashPhoto>>(emptyList()) }
    var total by remember { mutableStateOf(0) }
    var counts by remember { mutableStateOf<TrashCounts?>(null) }
    var hideOn by remember { mutableStateOf(true) }
    var threshold by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var trainHint by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<String?>(null) }

    suspend fun load(reset: Boolean) {
        loading = true
        val offset = if (reset) 0 else photos.size
        val (d, err) = repo.adminTrash(view = view, offset = offset, q = applied)
        loading = false
        if (d == null) {
            error = err
            return
        }
        error = null
        total = d.total
        counts = d.counts
        hideOn = d.hideOn
        d.threshold?.let { if (threshold.isBlank()) threshold = "%.2f".format(it) }
        photos = if (reset) d.photos else photos + d.photos
    }

    LaunchedEffect(view, applied, key) { load(true) }

    Column(Modifier.fillMaxSize()) {
        // ---- счётчики и подсказка про автоскрытие
        counts?.let { c ->
            Text(
                t(
                    "$total фото · мусор: ${c.trash} · не мусор: ${c.keep} · спрячется: ${c.auto}",
                    "$total photos · junk: ${c.trash} · kept: ${c.keep} · will hide: ${c.auto}"
                ) + if (hideOn) "" else t(" · автоскрытие выключено", " · auto-hide is off"),
                color = WebColors.Muted,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
            )
        }

        // ---- фильтры
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TRASH_VIEWS.forEach { (id, label) ->
                AdminChip(label, view == id) { view = id }
            }
        }

        // ---- поиск по имени файла
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                label = { Text(t("Имя файла", "File name"), fontSize = 11.sp) },
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            AdminButton(t("Найти", "Find"), true) { applied = query.trim() }
        }

        // ---- порог и обучение
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = threshold,
                onValueChange = { v ->
                    threshold = v.filter { it.isDigit() || it == '.' || it == ',' }.take(6)
                },
                singleLine = true,
                label = { Text(t("Порог", "Threshold"), fontSize = 11.sp) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.width(100.dp)
            )
            Spacer(Modifier.width(8.dp))
            AdminButton(t("Сохранить", "Save"), !busy) {
                val v = threshold.replace(',', '.').toDoubleOrNull()
                if (v == null) {
                    onMsg(t("Порог: нужно число", "Threshold: a number is required"))
                    return@AdminButton
                }
                busy = true
                scope.launch {
                    val (_, err) = repo.saveSettings(AdminSettingsRequest(docThreshold = v))
                    busy = false
                    if (err != null) onMsg(err)
                    else {
                        onMsg(t("Порог сохранён: $v", "Threshold saved: $v"))
                        key++
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            AdminButton(t("Убрать похожий мусор", "Remove similar junk"), !busy) {
                busy = true
                trainHint = t("Считаю…", "Calculating…")
                scope.launch {
                    val (d, err) = repo.trashTrain()
                    busy = false
                    if (d == null) {
                        trainHint = null
                        onMsg(err ?: t("Ошибка", "Error"))
                    } else {
                        val s = d.stats
                        trainHint = t(
                            "Готово: оценено ${s?.total ?: 0} · спрячется ${s?.hiddenNow ?: 0} · " +
                                "попало ${s?.wouldHit ?: 0} из ${s?.pos ?: 0} · ${s?.ms ?: 0} мс",
                            "Done: scored ${s?.total ?: 0} · will hide ${s?.hiddenNow ?: 0} · " +
                                "hit ${s?.wouldHit ?: 0} of ${s?.pos ?: 0} · ${s?.ms ?: 0} ms"
                        )
                        key++
                    }
                }
            }
        }
        trainHint?.let {
            Text(
                it,
                color = WebColors.Muted,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }

        error?.let {
            Text(
                it,
                color = WebColors.Bad,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }

        // ---- сетка
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            state = rememberLazyGridState(),
            contentPadding = PaddingValues(8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(photos, key = { it.id }) { p ->
                TrashCard(
                    photo = p,
                    onClickImage = {
                        preview = ApiFactory.absolute(context, "/img/full/?p=" + p.path)
                    },
                    onLabel = { label ->
                        scope.launch {
                            val (r, err) = repo.trashLabel(p.id, label)
                            if (r == null) {
                                onMsg(err ?: t("Ошибка", "Error"))
                            } else {
                                photos = photos.map { item ->
                                    if (item.id == p.id) {
                                        item.copy(
                                            label = r.label,
                                            score = r.score,
                                            hidden = r.hidden
                                        )
                                    } else {
                                        item
                                    }
                                }
                                r.counts?.let { c -> counts = c }
                            }
                        }
                    }
                )
            }

            if (photos.size < total) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (loading) {
                            CircularProgressIndicator(
                                color = WebColors.Accent,
                                modifier = Modifier.size(22.dp)
                            )
                        } else {
                            AdminButton(t("Показать ещё", "Show more"), true) {
                                scope.launch { load(false) }
                            }
                        }
                    }
                }
            } else if (photos.isEmpty() && !loading) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        t("Ничего не нашлось", "Nothing found"),
                        color = WebColors.Muted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }

    // полноразмерный просмотр: оценить, мусор это или нет, по миниатюре сложно
    preview?.let { url ->
        Dialog(onDismissRequest = { preview = null }) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(WebColors.Panel)
                    .clickable { preview = null }
            ) {
                AsyncImage(
                    model = url,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/** Карточка мусора: миниатюра, цветовая метка и две кнопки. */
@Composable
private fun TrashCard(
    photo: TrashPhoto,
    onClickImage: () -> Unit,
    onLabel: (Int?) -> Unit
) {
    val context = LocalContext.current
    val src = ApiFactory.absolute(context, "/img/thumb/?p=" + photo.path)
    val border = when (photo.label) {
        1 -> WebColors.Bad
        0 -> WebColors.Ok
        else -> WebColors.Line
    }
    Column(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(WebColors.Panel)
            .border(1.dp, border, RoundedCornerShape(8.dp))
    ) {
        Box {
            AsyncImage(
                model = src,
                contentDescription = photo.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clickable { onClickImage() }
            )
            if (photo.hidden) {
                Text(
                    t("скрыто", "hidden"),
                    color = WebColors.Bg,
                    fontSize = 9.sp,
                    modifier = Modifier
                        .padding(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(WebColors.Bad)
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (photo.label == 1) "🚫✓" else "🚫",
                fontSize = 13.sp,
                color = if (photo.label == 1) WebColors.Bad else WebColors.Muted,
                modifier = Modifier
                    .clickable { onLabel(if (photo.label == 1) null else 1) }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
            Text(
                if (photo.label == 0) "✅✓" else "✅",
                fontSize = 13.sp,
                color = if (photo.label == 0) WebColors.Ok else WebColors.Muted,
                modifier = Modifier
                    .clickable { onLabel(if (photo.label == 0) null else 0) }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
    }
}

/* --------------------------------------------------------------------- люди */

/**
 * Кластеры лиц: имя (можно несколько через запятую — это псевдонимы),
 * фильтр «только без имени» и минимальный размер кластера.
 */
@Composable
fun AdminFacesPane(repo: GalleryRepository, onMsg: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var clusters by remember { mutableStateOf<List<FaceCluster>>(emptyList()) }
    var total by remember { mutableStateOf(0) }
    var unnamed by remember { mutableStateOf(0) }
    var minSize by remember { mutableStateOf("3") }
    var unnamedOnly by remember { mutableStateOf(false) }
    // поиск по имени и псевдонимам — на сервере, иначе ищем только в загруженной странице
    var nameQuery by remember { mutableStateOf("") }
    var queryApplied by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var key by remember { mutableStateOf(0) }
    // Выбор кластеров — тем же жестом, что и выбор фото на главном экране:
    // долгое нажатие включает режим, дальше тап ставит/снимает галочки.
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var merging by remember { mutableStateOf(false) }
    // Кластер, в карточке которого сейчас печатают: пока он тут, фильтр
    // «без имени» его не выкидывает.
    var editingId by remember { mutableStateOf<Long?>(null) }

    fun dropCluster(id: Long) {
        clusters = clusters.filter { it.id != id }
        total = (total - 1).coerceAtLeast(0)
        unnamed = (unnamed - 1).coerceAtLeast(0)
    }

    suspend fun load(reset: Boolean) {
        loading = true
        val offset = if (reset) 0 else clusters.size
        val (d, err) = repo.adminFaces(
            minSize = minSize.toIntOrNull() ?: 3,
            unnamedOnly = unnamedOnly,
            offset = offset,
            q = queryApplied
        )
        loading = false
        if (d == null) {
            error = err
            return
        }
        error = null
        total = d.total
        unnamed = d.unnamed
        clusters = if (reset) d.clusters else clusters + d.clusters
    }

    LaunchedEffect(key) { load(true) }

    // Мин. фото и «Без имени» применяются сами, с той же паузой, что и набор имени:
    // отдельная кнопка «Применить» больше не нужна. Первый запуск — не в счёт.
    var filtersReady by remember { mutableStateOf(false) }
    LaunchedEffect(minSize, unnamedOnly) {
        if (!filtersReady) {
            filtersReady = true
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(350)
        key++
    }

    // после слияния выбранные кластеры исчезли — гасим режим выбора
    // (делается прямо в обработчике, здесь не нужно: иначе любой перезапрос
    // по фильтру сбрасывал бы выбор)

    // Пауза после ввода: иначе на каждую букву летит запрос
    LaunchedEffect(nameQuery) {
        if (nameQuery.trim() == queryApplied.trim()) return@LaunchedEffect
        kotlinx.coroutines.delay(350)
        queryApplied = nameQuery.trim()
    }

    LaunchedEffect(queryApplied) {
        if (nameQuery.trim() != queryApplied.trim()) return@LaunchedEffect
        load(true)
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {

            Text(
                t("$total кластеров · без имени: $unnamed", "$total clusters · unnamed: $unnamed"),
                color = WebColors.Muted,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
            )

            // Поиск — отдельной строкой на всю ширину: в общей строке с «Мин. фото»,
            // галочкой и «Применить» от поля оставалась узкая щель.
            OutlinedTextField(
                value = nameQuery,
                onValueChange = { nameQuery = it },
                singleLine = true,
                label = { Text(t("Имя или псевдоним", "Name or alias"), fontSize = 11.sp) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp)
            )

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = minSize,
                    onValueChange = { v -> minSize = v.filter { it.isDigit() }.take(3) },
                    singleLine = true,
                    label = { Text(t("Мин. фото", "Min photos"), fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.width(96.dp)
                )
                Spacer(Modifier.width(10.dp))
                Checkbox(checked = unnamedOnly, onCheckedChange = { unnamedOnly = it })
                Text(
                    t("Без имени", "Unnamed"),
                    fontSize = 12.sp,
                    color = WebColors.Text,
                    modifier = Modifier.clickable { unnamedOnly = !unnamedOnly }
                )
                // Кнопка «Объединить» тут больше не нужна: она есть в полосе
                // выбора внизу, а в шапке только путала — две одинаковые кнопки,
                // одна из которых всё время серая.
            }

            error?.let {
                Text(
                    it,
                    color = WebColors.Bad,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                items(clusters, key = { it.id }) { c ->
                    if (selecting) {
                        FacePickCard(
                            cluster = c,
                            cover = ApiFactory.absolute(context, "/api/face/cover/" + c.id)!!,
                            checked = c.id in selected,
                            onClick = {
                                selected = if (c.id in selected) selected - c.id
                                else selected + c.id
                            }
                        )
                        return@items
                    }
                    FaceCard(
                        cluster = c,
                        cover = ApiFactory.absolute(context, "/api/face/cover/" + c.id)!!,
                        onStartSelect = {
                            selecting = true
                            selected = setOf(c.id)
                        },
                        onSaved = { name, aliases ->
                            clusters = clusters.map {
                                if (it.id == c.id) it.copy(name = name, aliases = aliases) else it
                            }
                            // Фильтр «без имени» убирает карточку, только если в ней
                            // уже не печатают. Иначе она исчезала между буквами:
                            // имя сохраняется само через 900 мс.
                            if (unnamedOnly && name.isNotBlank() && editingId != c.id) {
                                dropCluster(c.id)
                            }
                        },
                        onEditing = { focused ->
                            if (focused) {
                                editingId = c.id
                            } else if (editingId == c.id) {
                                editingId = null
                                val nm = clusters.firstOrNull { it.id == c.id }?.name.orEmpty()
                                if (unnamedOnly && nm.isNotBlank()) { dropCluster(c.id) }
                            }
                        },
                        repo = repo,
                        onMsg = onMsg
                    )
                }

                if (clusters.size < total) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (loading) {
                                CircularProgressIndicator(
                                    color = WebColors.Accent,
                                    modifier = Modifier.size(22.dp)
                                )
                            } else {
                                AdminButton(t("Показать ещё", "Show more"), true) {
                                    scope.launch { load(false) }
                                }
                            }
                        }
                    }
                } else if (clusters.isEmpty() && !loading) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            t("Кластеров нет", "No clusters"),
                            color = WebColors.Muted,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
    
        }

        // ---------- панель «объединить» внизу, как панель выбора на главном экране
        if (selecting) {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(WebColors.Panel2)
                    // Системная полоса навигации ЖРЕТ нижний край экрана: без этого
                    // отступа панель оказывалась под ней и её просто не было видно.
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                    Text(
                        t("выбрано: ${selected.size}", "selected: ${selected.size}"),
                        color = WebColors.Text,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.width(6.dp))
                    AdminButton(t("Все", "All"), !merging) {
                        selected = if (clusters.isNotEmpty() && selected.size == clusters.size) {
                            emptySet()
                        } else {
                            clusters.map { it.id }.toSet()
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    AdminButton(
                        t("Объединить", "Merge"),
                        selected.size >= 2 && !merging
                    ) {
                        merging = true
                        scope.launch {
                            val (d, err) = repo.facesMerge(selected.toList())
                            merging = false
                            if (d == null) {
                                onMsg(err ?: t("Ошибка", "Error"))
                            } else {
                                onMsg(
                                    t(
                                        "Объединено: ${d.merged}, теперь фото: ${d.size}",
                                        "Merged: ${d.merged}, photos now: ${d.size}"
                                    )
                                )
                                selecting = false
                                selected = emptySet()
                                key++
                            }
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    AdminButton(t("Отмена", "Cancel"), !merging) {
                        selecting = false
                        selected = emptySet()
                    }
            }
        }

    }
}

/** Карточка в режиме выбора: только обложка, счётчик и кружок. */
@Composable
private fun FacePickCard(
    cluster: FaceCluster,
    cover: String,
    checked: Boolean,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(WebColors.Panel)
            .border(
                1.dp,
                if (checked) WebColors.Accent else WebColors.Line,
                RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(5.dp)
    ) {
        Column {
            Box {
                AsyncImage(
                    model = cover,
                    contentDescription = cluster.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(6.dp))
                )
                SelectCircle(
                    checked = checked,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                )
            }
            Text(
                t("${cluster.count} фото", "${cluster.count} photos"),
                color = WebColors.Muted,
                fontSize = 10.sp,
                modifier = Modifier.padding(top = 3.dp)
            )
            Text(
                cluster.name?.takeIf { it.isNotBlank() } ?: t("без имени", "unnamed"),
                color = if (cluster.name.isNullOrBlank()) WebColors.Muted else WebColors.Text,
                fontSize = 11.sp,
                maxLines = 1
            )
        }
    }
}
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FaceCard(
    cluster: FaceCluster,
    cover: String,
    repo: GalleryRepository,
    onSaved: (String, List<String>) -> Unit,
    onMsg: (String) -> Unit,
    onStartSelect: () -> Unit = {},
    // Карточка сообщает, что в ней печатают. С фильтром «без имени» это
    // важно: имя сохраняется на паузе в 900 мс, и раньше карточка исчезала
    // из-под пальца на середине слова.
    onEditing: (Boolean) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val initial = if (cluster.aliases.isNotEmpty()) {
        cluster.aliases.joinToString(", ")
    } else {
        cluster.name ?: ""
    }
    var text by remember(cluster.id) { mutableStateOf(initial) }
    // Последнее значение, подтверждённое сервером: по нему и статус, и «грязность».
    var saved by remember(cluster.id) { mutableStateOf(initial) }
    // Дата рождения живёт на человеке, а не на роли: заполняется здесь же.
    var birthText by remember(cluster.id) { mutableStateOf(birthFmt(cluster.birth)) }
    var birthSaved by remember(cluster.id) { mutableStateOf(birthFmt(cluster.birth)) }
    // Правка, сделанная перед уходом с экрана, не должна теряться: пауза
    // в 900 мс отменяется вместе с экраном. Поэтому по потере фокуса
    // отправляем сразу, не дожидаясь конца паузы.
    var busyName by remember(cluster.id) { mutableStateOf(false) }
    var busyBirth by remember(cluster.id) { mutableStateOf(false) }

    suspend fun pushName(raw: String) {
        if (busyName) return
        busyName = true
        val (d, err) = repo.faceName(cluster.id, raw)
        busyName = false
        if (d == null) {
            onMsg(err ?: t("Ошибка", "Error"))
        } else {
            text = if (d.aliases.isNotEmpty()) d.aliases.joinToString(", ") else (d.name ?: "")
            saved = text
            onSaved(d.name ?: "", d.aliases)
        }
    }

    suspend fun pushBirth(raw: String) {
        if (busyBirth) return
        busyBirth = true
        val (d, err) = repo.faceBirth(cluster.id, raw)
        busyBirth = false
        if (d != null) {
            birthSaved = birthFmt(d.birth)
            birthText = birthSaved
            onMsg(
                if (d.birth.isBlank()) t("Дата рождения стёрта", "Birthday cleared")
                else t("Дата рождения сохранена", "Birthday saved")
            )
        } else if (err != null) {
            onMsg(err)
        }
    }

    Column(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(WebColors.Panel)
            .border(1.dp, if (cluster.name.isNullOrBlank()) WebColors.Line else WebColors.Accent, RoundedCornerShape(8.dp))
            // hasFocus на всей карточке: переход из «Имя» в «День рождения» —
            // это всё ещё работа с этой карточкой
            .onFocusChanged {
                onEditing(it.hasFocus)
                if (!it.hasFocus) {
                    val nm = text.trim()
                    val bt = birthText.trim()
                    scope.launch {
                        if (nm != saved.trim()) pushName(nm)
                        if (bt != birthSaved.trim()) pushBirth(bt)
                    }
                }
            }
            .padding(6.dp)
    ) {
        AsyncImage(
            model = cover,
            contentDescription = cluster.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(6.dp))
                // долгое нажатие на обложку — начать выбор (как у фото)
                .combinedClickable(onClick = {}, onLongClick = onStartSelect)
        )
        Text(
            t("${cluster.count} фото", "${cluster.count} photos"),
            color = WebColors.Muted,
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 4.dp)
        )
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.take(200) },
            singleLine = true,
            label = { Text(t("Имя", "Name"), fontSize = 11.sp) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = birthText,
            onValueChange = { birthText = it.take(10) },
            singleLine = true,
            label = { Text(t("День рождения", "Birthday"), fontSize = 10.sp) },
            placeholder = { Text(t("дд.мм.гггг", "dd.mm.yyyy"), fontSize = 12.sp) },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done
            ),
            modifier = Modifier.fillMaxWidth()
        )
        // Пауза после набора — и на сервер: печатать дату долго, каждый символ ни к чему.
        LaunchedEffect(birthText) {
            if (birthText == birthSaved) return@LaunchedEffect
            kotlinx.coroutines.delay(900)
            pushBirth(birthText.trim())
        }
        // Кнопки «Сохранить» нет: имя уходит само через 900 мс после правки,
        // как и остальные настройки. Здесь только честный статус.
        // Пока идёт отправка — «сохраняю…», в покое подписи нет вовсе
        // (подсказка «изменения сохраняются сами» только мешала).
        if (text.trim() != saved.trim()) {
            Text(
                t("сохраняю…", "saving…"),
                color = WebColors.Muted,
                fontSize = 10.sp,
                modifier = Modifier.padding(top = 3.dp)
            )
        }
        // Автосохранение имени: та же пауза, что у даты и у настроек.
        LaunchedEffect(text) {
            if (text.trim() == saved.trim()) return@LaunchedEffect
            kotlinx.coroutines.delay(900)
            pushName(text.trim())
        }
    }
}

/* ----------------------------------------------------------------- инструменты */

@Composable
private fun AdminPanelTitle(text: String) {
    Text(
        text,
        color = WebColors.Text,
        fontSize = 14.sp,
        modifier = Modifier.padding(bottom = 2.dp)
    )
}

/** Компактная кнопка-чип: в панелях их много, полноразмерные кнопки не влезают. */
@Composable
internal fun AdminChip(text: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (active) WebColors.AccentSoft else WebColors.Panel2)
            .border(1.dp, if (active) WebColors.Accent else WebColors.Line, RoundedCornerShape(7.dp))
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text,
            color = if (active) WebColors.AccentText else WebColors.Muted,
            fontSize = 11.sp
        )
    }
}

/** «каждые 6 ч» / «каждый день в 04:00» / «выключен» — подпись под кнопкой скана. */
internal fun scanWhenText(cfg: AdminScanConfig?): String? {
    if (cfg == null) return null
    if (cfg.mode == "off") return t("Сейчас: автоматический скан выключен.", "Now: automatic scan is off.")
    if (cfg.mode == "daily") {
        return t("Сейчас: каждый день в ${cfg.at}.", "Now: every day at ${cfg.at}.")
    }
    if (cfg.everySec <= 0) return null
    val m = cfg.everySec / 60
    return if (m % 60 == 0) {
        t("Сейчас: каждые ${m / 60} ч.", "Now: every ${m / 60} h.")
    } else {
        t("Сейчас: каждые $m мин.", "Now: every $m min.")
    }
}

/** Кнопка-действие панелей; неактивная — серая и не нажимается. */
@Composable
internal fun AdminButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (enabled) WebColors.AccentSoft else WebColors.Panel2)
            .border(1.dp, if (enabled) WebColors.Accent else WebColors.Line, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text,
            color = if (enabled) WebColors.AccentText else WebColors.Muted,
            fontSize = 12.sp
        )
    }
}

/**
 * «1985-05-14» → «14.05.1985», «--05-14» → «14.05»: год необязателен.
 *
 * Ведущие дефисы отрезаем руками: «--05-14».split("-") даёт четыре куска,
 * а не три, — из-за этого дата без года раньше показывалась сырым «--11-11».
 */
/** Название месяца по «ММ» из ответа сервера («01» → январь). */
internal fun monthNameRu(mm: String?): String {
    val n = (mm ?: "").toIntOrNull() ?: return ""
    return listOf(
        "январь", "февраль", "март", "апрель", "май", "июнь",
        "июль", "август", "сентябрь", "октябрь", "ноябрь", "декабрь"
    ).getOrNull(n - 1).orEmpty()
}

internal fun monthNameEn(mm: String?): String {
    val n = (mm ?: "").toIntOrNull() ?: return ""
    return listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    ).getOrNull(n - 1).orEmpty()
}

/**
 * Дата рождения так, как её ждёт человек в своём языке:
 * русский — «28.11.1981», английский — «1981-11-28».
 * Совсем без года: «28.11» и «--11-28».
 */
internal fun birthFmt(iso: String?): String {
    return if (Lang.isRu) birthRu(iso) else (iso ?: "").trim()
}

/** Русский вид даты: день.месяц[.год]. */
internal fun birthRu(iso: String?): String {
    if (iso.isNullOrBlank()) return ""
    var s = iso.trim()
    var year = ""
    if (s.startsWith("--")) {
        s = s.substring(2)
    } else {
        val m = Regex("^(\\d{4})-").find(s)
        if (m != null) {
            year = "." + m.groupValues[1]
            s = s.substring(5)
        }
    }
    val p = s.split("-")
    if (p.size != 2) return iso
    return p[1] + "." + p[0] + year
}
