package ru.vovten.gallery.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.vovten.gallery.data.AdminScanConfig
import ru.vovten.gallery.data.AdminSettingsRequest
import ru.vovten.gallery.data.AdminTrashConfig
import ru.vovten.gallery.data.ApiFactory
import ru.vovten.gallery.data.FaceCluster
import ru.vovten.gallery.data.GalleryRepository
import ru.vovten.gallery.data.TrashCounts
import ru.vovten.gallery.data.TrashPhoto

/*
 * Three admin panels that live as separate buttons in the web: "Settings",
 * "Junk and documents" and "People in photos". The meaning is the same, but made
 * for a finger: the same handles, only the grid and the fields are more compact.
 */

// ------------------------------------------------------------------ settings

/**
 * Global settings: search, the full scan, documents, trash cleanup.
 *
 * The explanations moved into the "i" icon: they used to be paragraphs of grey
 * text that made the tab look like a help page. There is no "Save" button here —
 * the value saves itself 900 ms after an edit, and the "Saving…" plate in the
 * middle is drawn by the request interceptor (ui/Saving.kt).
 */
@Composable
fun AdminSettingsPane(
    repo: GalleryRepository,
    onMsg: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    /** While false, the screen still holds server data and autosave stays quiet. */
    var ready by remember { mutableStateOf(false) }

    var delayMs by remember { mutableStateOf("") }
    var savedDelayMs by remember { mutableStateOf("") }
    var min by remember { mutableStateOf(0) }
    var max by remember { mutableStateOf(0) }

    var hideDocs by remember { mutableStateOf(false) }
    var docsThr by remember { mutableStateOf("") }
    var savedDocsThr by remember { mutableStateOf("") }
    var docsFlagged by remember { mutableStateOf(0) }

    var scanCfg by remember { mutableStateOf<AdminScanConfig?>(null) }
    var scanAt by remember { mutableStateOf("04:00") }
    var savedScanAt by remember { mutableStateOf("04:00") }
    var scanBusy by remember { mutableStateOf(false) }
    // The full scan percentage next to the button: the scan runs in the background,
    // and the "Saving…" plate would lie here — one would wait for its end instead
    // of the work itself.
    var scanPct by remember { mutableStateOf<Int?>(null) }

    var trashCfg by remember { mutableStateOf<AdminTrashConfig?>(null) }
    var trashAt by remember { mutableStateOf("05:00") }
    var savedTrashAt by remember { mutableStateOf("05:00") }
    var trashDays by remember { mutableStateOf("30") }
    var savedTrashDays by remember { mutableStateOf("30") }

    val timeRe = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")

    suspend fun load() {
        loading = true
        ready = false
        val (d, err) = repo.adminSettings()
        if (d == null) {
            loading = false
            error = err
            return
        }
        val cfg = repo.adminScanConfig()
        loading = false
        error = null
        delayMs = d.searchDelayMs.toString()
        savedDelayMs = delayMs
        min = d.min
        max = d.max
        hideDocs = d.hideDocuments
        docsThr = "%.2f".format(d.docsThreshold)
        savedDocsThr = docsThr
        docsFlagged = d.docsFlagged?.docs ?: 0
        scanCfg = cfg
        scanAt = cfg?.at ?: "04:00"
        savedScanAt = scanAt
        trashCfg = cfg?.trash
        cfg?.trash?.let { tc ->
            trashAt = tc.at
            savedTrashAt = tc.at
            trashDays = tc.days.toString()
            savedTrashDays = trashDays
        }
        ready = true
    }

    LaunchedEffect(Unit) { load() }

    /** Save the scan schedule: whatever is not passed is taken from the current one. */
    suspend fun pushScan(
        mode: String? = null,
        every: Int? = null,
        at: String? = null,
    ) {
        val cfg = scanCfg ?: return
        val next =
            cfg.copy(
                mode = mode ?: cfg.mode,
                everySec = every ?: cfg.everySec,
                at = at ?: scanAt,
            )
        val (res, err) = repo.saveScanConfig(next, null)
        if (res == null) {
            onMsg(err ?: t("Ошибка", "Error"))
            scanAt = savedScanAt
            return
        }
        scanCfg = res
        scanAt = res.at
        savedScanAt = res.at
    }

    /** Save the trash cleanup schedule (the trash block travels with the scan). */
    suspend fun pushTrash(
        mode: String? = null,
        every: Int? = null,
        at: String? = null,
        days: Int? = null,
    ) {
        val tc = trashCfg ?: return
        val cfg = scanCfg ?: return
        val next =
            tc.copy(
                mode = mode ?: tc.mode,
                everySec = every ?: tc.everySec,
                at = at ?: trashAt,
                days = days ?: trashDays.toIntOrNull() ?: tc.days,
            )
        val (res, err) = repo.saveScanConfig(cfg.copy(at = scanAt), next)
        if (res == null) {
            onMsg(err ?: t("Ошибка", "Error"))
            trashAt = savedTrashAt
            trashDays = savedTrashDays
            return
        }
        scanCfg = res
        res.trash?.let { r ->
            trashCfg = r
            trashAt = r.at
            savedTrashAt = r.at
            trashDays = r.days.toString()
            savedTrashDays = trashDays
        }
    }

    // Search delay: we write after a pause, and on an error we put the old number back.
    LaunchedEffect(delayMs, ready) {
        if (!ready || delayMs == savedDelayMs) return@LaunchedEffect
        val v = delayMs.toIntOrNull() ?: return@LaunchedEffect
        if (v < min || v > max) return@LaunchedEffect
        delay(900)
        val (d, err) = repo.saveSettings(AdminSettingsRequest(searchDelayMs = v))
        if (d == null) {
            onMsg(err ?: t("Ошибка", "Error"))
            delayMs = savedDelayMs
        } else {
            savedDelayMs = d.searchDelayMs.toString()
            delayMs = savedDelayMs
        }
    }

    // The documents threshold is its own setting, apart from the junk threshold.
    LaunchedEffect(docsThr, ready) {
        if (!ready || docsThr == savedDocsThr) return@LaunchedEffect
        val v = docsThr.replace(',', '.').toDoubleOrNull() ?: return@LaunchedEffect
        if (v < -1.0 || v > 1.0) return@LaunchedEffect
        delay(900)
        val (d, err) = repo.saveSettings(AdminSettingsRequest(docsThreshold = v))
        if (d == null) {
            onMsg(err ?: t("Ошибка", "Error"))
            docsThr = savedDocsThr
        } else {
            savedDocsThr = "%.2f".format(d.docsThreshold)
            docsThr = savedDocsThr
            docsFlagged = d.docsFlagged?.docs ?: docsFlagged
        }
    }

    LaunchedEffect(scanAt, ready) {
        if (!ready || scanAt == savedScanAt || !timeRe.matches(scanAt)) return@LaunchedEffect
        delay(900)
        pushScan(at = scanAt)
    }

    LaunchedEffect(trashAt, ready) {
        if (!ready || trashAt == savedTrashAt || !timeRe.matches(trashAt)) return@LaunchedEffect
        delay(900)
        pushTrash(at = trashAt)
    }

    LaunchedEffect(trashDays, ready) {
        if (!ready || trashDays == savedTrashDays) return@LaunchedEffect
        val v = trashDays.toIntOrNull() ?: return@LaunchedEffect
        if (v < 1) return@LaunchedEffect
        delay(900)
        pushTrash(days = v)
    }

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
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        error?.let {
            Text(it, color = WebColors.Bad, fontSize = 13.sp)
            TextButton(onClick = { scope.launch { load() } }) { Text(t("Повторить", "Retry")) }
            Spacer(Modifier.height(8.dp))
        }

        // ----------------------------------------------------------------- search
        AdminSectionTitle(
            t("Поиск", "Search"),
            t(
                "Сколько ждать после последней буквы, прежде чем искать. " +
                    "Допустимо $min–$max мс. Действует на всех.",
                "How long to wait after the last letter before searching. " +
                    "Allowed $min–$max ms. Applies to everyone.",
            ),
        )
        OutlinedTextField(
            value = delayMs,
            onValueChange = { v -> delayMs = v.filter { it.isDigit() }.take(5) },
            singleLine = true,
            label = { Text(t("Задержка, мс", "Delay, ms"), fontSize = 11.sp) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier =
                Modifier
                    .width(150.dp)
                    .padding(top = 4.dp),
        )

        Spacer(Modifier.height(18.dp))

        // ------------------------------------------------ full scan
        AdminSectionTitle(
            t("Полное сканирование", "Full scan"),
            t(
                "Скан обходит все фото-корни: подхватывает новые файлы и убирает записи " +
                    "удалённых. Идёт фоном, галереей можно пользоваться.",
                "The scan walks every photo root: it picks up new files and drops records " +
                    "of deleted ones. It runs in the background, the gallery stays usable.",
            ),
        )
        val scanMode = scanCfg?.mode ?: "off"
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AdminChip(t("Выключено", "Off"), scanMode == "off") {
                scope.launch { pushScan(mode = "off") }
            }
            AdminChip(t("Каждые N", "Every N"), scanMode == "interval") {
                scope.launch {
                    pushScan(
                        mode = "interval",
                        every = scanCfg?.everySec?.takeIf { it > 0 } ?: 21600,
                    )
                }
            }
            AdminChip(t("Каждый день", "Daily"), scanMode == "daily") {
                scope.launch { pushScan(mode = "daily") }
            }
        }
        if (scanMode == "interval") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SCAN_EVERY_CHOICES.forEach { sec ->
                    AdminChip(everyChipText(sec), scanCfg?.everySec == sec) {
                        scope.launch { pushScan(mode = "interval", every = sec) }
                    }
                }
            }
        }
        if (scanMode == "daily") {
            OutlinedTextField(
                value = scanAt,
                onValueChange = { v -> scanAt = timeFilter(v) },
                singleLine = true,
                label = { Text(t("Время", "Time"), fontSize = 11.sp) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier =
                    Modifier
                        .width(120.dp)
                        .padding(top = 6.dp),
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val pctNow = scanPct
            AdminButton(
                when {
                    pctNow != null -> t("Сканирую… $pctNow %", "Scanning… $pctNow %")
                    scanBusy -> t("Запускаю…", "Starting…")
                    else -> t("🔍 Сканировать сейчас", "🔍 Scan now")
                },
                !scanBusy,
            ) {
                scanBusy = true
                scanPct = 0
                scope.launch {
                    val (ok, err) = repo.scanNow()
                    if (!ok) {
                        scanBusy = false
                        scanPct = null
                        onMsg(err ?: t("Ошибка", "Error"))
                        return@launch
                    }
                    // The scan lives on the server: we ask for the percentage while it
                    // runs. The fuse is one hour: a full scan does not last longer, and
                    // an endless poll would leave the button busy forever.
                    var guard = 0
                    while (guard < 4000) {
                        delay(900)
                        guard++
                        val p = repo.scanProgress() ?: continue
                        scanPct = p.pct
                        if (!p.running) break
                    }
                    scanBusy = false
                    scanPct = null
                    onMsg(t("Скан завершён", "Scan finished"))
                    load()
                }
            }
        }
        scanWhenText(scanCfg)?.let {
            Text(
                it,
                color = WebColors.Muted,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        Spacer(Modifier.height(18.dp))

        // ------------------------------------------------------- documents
        // The "Documents" heading was redundant here: "Hide documents" follows
        // right after it — needless repetition, so only the explanation is left.
        Text(
            t(
                "Сканы и фото бумаг: квитанции, бланки, схемы, распечатки. " +
                    "Порог — насколько уверенно модель должна их узнать.",
                "Scans and photos of papers: receipts, forms, schemes, printouts. " +
                    "The threshold is how sure the model must be.",
            ),
            color = WebColors.Muted,
            fontSize = 11.sp,
        )
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = hideDocs,
                onCheckedChange = { on ->
                    hideDocs = on
                    scope.launch {
                        val (d, err) = repo.saveSettings(AdminSettingsRequest(hideDocuments = on))
                        if (d == null) {
                            hideDocs = !on
                            onMsg(err ?: t("Ошибка", "Error"))
                        } else {
                            hideDocs = d.hideDocuments
                            onMsg(
                                if (d.hideDocuments) {
                                    t("Документы скрыты", "Documents are hidden")
                                } else {
                                    t("Документы показываются", "Documents are shown")
                                },
                            )
                        }
                    }
                },
            )
            Text(t("Скрыть документы", "Hide documents"), fontSize = 13.sp, color = WebColors.Text)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = docsThr,
                onValueChange = { v ->
                    docsThr = v.filter { it.isDigit() || it == '.' || it == ',' }.take(6)
                },
                singleLine = true,
                label = { Text(t("Порог", "Threshold"), fontSize = 11.sp) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.width(110.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                t("распознано $docsFlagged", "recognised $docsFlagged"),
                color = WebColors.Muted,
                fontSize = 11.sp,
            )
        }

        Spacer(Modifier.height(18.dp))

        // ------------------------------------------- trash cleanup
        AdminSectionTitle(
            t("Очистка корзины", "Trash cleanup"),
            t(
                "Удалённые в галерее фото лежат в корзине на сервере и занимают место. " +
                    "Здесь задаётся, когда её чистить и сколько дней хранить файлы: " +
                    "старые удаляются безвозвратно, свежие остаются.",
                "Photos deleted in the gallery sit in the server trash and take space. " +
                    "Here you set when to clean it and how many days to keep files: " +
                    "older ones are deleted for good, recent ones stay.",
            ),
        )
        val trashMode = trashCfg?.mode ?: "off"
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AdminChip(t("Выключена", "Off"), trashMode == "off") {
                scope.launch { pushTrash(mode = "off") }
            }
            AdminChip(t("Каждые N", "Every N"), trashMode == "interval") {
                scope.launch {
                    pushTrash(
                        mode = "interval",
                        every = trashCfg?.everySec?.takeIf { it > 0 } ?: 604800,
                    )
                }
            }
            AdminChip(t("Каждый день", "Daily"), trashMode == "daily") {
                scope.launch { pushTrash(mode = "daily") }
            }
        }
        if (trashMode == "interval") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TRASH_EVERY_CHOICES.forEach { sec ->
                    AdminChip(everyChipText(sec), trashCfg?.everySec == sec) {
                        scope.launch { pushTrash(mode = "interval", every = sec) }
                    }
                }
            }
        }
        if (trashMode == "daily") {
            OutlinedTextField(
                value = trashAt,
                onValueChange = { v -> trashAt = timeFilter(v) },
                singleLine = true,
                label = { Text(t("Время", "Time"), fontSize = 11.sp) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier =
                    Modifier
                        .width(120.dp)
                        .padding(top = 6.dp),
            )
        }
        OutlinedTextField(
            value = trashDays,
            onValueChange = { v -> trashDays = v.filter { it.isDigit() }.take(4) },
            singleLine = true,
            label = { Text(t("Хранить, дней", "Keep, days"), fontSize = 11.sp) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier =
                Modifier
                    .width(130.dp)
                    .padding(top = 8.dp),
        )
        trashWhenText(trashCfg)?.let {
            Text(
                it,
                color = WebColors.Muted,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        val lastPurge = trashCfg?.last ?: 0.0
        Text(
            if (lastPurge > 0) {
                t(
                    "Прошлая очистка: ${dateShort(lastPurge)} · убрано ${trashCfg?.lastFiles ?: 0} файлов.",
                    "Last cleanup: ${dateShort(lastPurge)} · ${trashCfg?.lastFiles ?: 0} files removed.",
                )
            } else {
                t("Ещё ни разу не запускалась.", "Has not run yet.")
            },
            color = WebColors.Muted,
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** Interval chips for the scan: the NAS will not survive anything more often than every half hour. */
private val SCAN_EVERY_CHOICES = listOf(1800, 3600, 10800, 21600, 43200, 86400)

/** Interval chips for the trash cleanup. */
private val TRASH_EVERY_CHOICES = listOf(3600, 10800, 86400, 604800)

/** "6 h" / "30 min" / "a day" — the caption of the frequency chip. */
internal fun everyChipText(sec: Int): String {
    if (sec == 86400) return t("сутки", "day")
    if (sec == 604800) return t("неделя", "week")
    val m = sec / 60
    return if (m % 60 == 0) t("${m / 60} ч", "${m / 60} h") else t("$m мин", "$m min")
}

/** In the time field we only let digits and a colon through, no longer than HH:MM. */
internal fun timeFilter(v: String): String {
    val clean = v.filter { it.isDigit() || it == ':' }.take(5)
    return clean
}

/** The "i" icon: an explanation on tap instead of a paragraph of text on screen. */
@Composable
internal fun InfoDot(
    text: String,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Box(
        modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(WebColors.AccentSoft)
            .clickable { open = true },
        contentAlignment = Alignment.Center,
    ) {
        Text("i", color = WebColors.AccentText, fontSize = 11.sp)
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = { open = false }) { Text(t("Понятно", "Got it")) }
            },
            text = { Text(text, fontSize = 13.sp) },
        )
    }
}

/** A section heading with the "i" on the right. */
@Composable
internal fun AdminSectionTitle(
    text: String,
    hint: String,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text,
            color = WebColors.Text,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f),
        )
        InfoDot(hint)
    }
}

/** "every 6 h" / "every day at 05:00" / "off" for the trash cleanup. */
internal fun trashWhenText(cfg: AdminTrashConfig?): String? {
    if (cfg == null) return null
    if (cfg.mode == "off") return t("Сейчас: очистка выключена.", "Now: cleanup is off.")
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

// --------------------------------------------------------------------- junk

private val TRASH_VIEWS =
    listOf(
        "all" to t("Все", "All"),
        "marked" to t("Мусор", "Junk"),
        "unmarked" to t("Без метки", "Unmarked"),
        "hidden" to t("Скрытые", "Hidden"),
        "visible" to t("Видимые", "Visible"),
    )

/**
 * The junk layout: a photo grid with two buttons on each card, the auto-hide
 * threshold and the training button. The search service does the counting, the
 * phone only passes the labels.
 */
@Composable
fun AdminTrashPane(
    repo: GalleryRepository,
    onMsg: (String) -> Unit,
) {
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
    // A separate tick: "similar junk" is not documents, each has its own flag.
    var junkOn by remember { mutableStateOf(true) }
    var junkBusy by remember { mutableStateOf(false) }
    var threshold by remember { mutableStateOf("") }

    /** What is on the server right now: from it we can tell whether there is anything to save. */
    var thrSaved by remember { mutableStateOf("") }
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
        junkOn = d.hideOn
        d.threshold?.let { v ->
            val txt = "%.2f".format(v)
            if (threshold.isBlank()) {
                threshold = txt
                thrSaved = txt
            }
        }
        photos = if (reset) d.photos else photos + d.photos
    }

    LaunchedEffect(view, applied, key) { load(true) }

    // The junk threshold saves itself, like everything else in the admin section:
    // it is a value, not an action, and a "Save" button would be out of place here.
    LaunchedEffect(threshold) {
        if (thrSaved.isBlank() || threshold == thrSaved) return@LaunchedEffect
        val v = threshold.replace(',', '.').toDoubleOrNull() ?: return@LaunchedEffect
        if (v < -1.0 || v > 1.0) return@LaunchedEffect
        delay(900)
        val (_, err) = repo.saveSettings(AdminSettingsRequest(docThreshold = v))
        if (err != null) {
            onMsg(err)
            threshold = thrSaved
        } else {
            thrSaved = threshold
            key++
        }
    }

    Column(Modifier.fillMaxSize()) {
        // ---- counters and the auto-hide hint
        counts?.let { c ->
            Text(
                t(
                    "$total фото · мусор: ${c.trash} · не мусор: ${c.keep} · спрячется: ${c.auto}",
                    "$total photos · junk: ${c.trash} · kept: ${c.keep} · will hide: ${c.auto}",
                ) + if (hideOn) "" else t(" · автоскрытие выключено", " · auto-hide is off"),
                color = WebColors.Muted,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            )
        }

        // ---- filters
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TRASH_VIEWS.forEach { (id, label) ->
                AdminChip(label, view == id) { view = id }
            }
        }

        // ---- search by file name
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                label = { Text(t("Имя файла", "File name"), fontSize = 11.sp) },
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            AdminButton(t("Найти", "Find"), true) { applied = query.trim() }
        }

        // ---- threshold and training
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = threshold,
                onValueChange = { v ->
                    threshold = v.filter { it.isDigit() || it == '.' || it == ',' }.take(6)
                },
                singleLine = true,
                label = { Text(t("Порог", "Threshold"), fontSize = 11.sp) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.width(100.dp),
            )
            Spacer(Modifier.width(8.dp))
            InfoDot(
                t(
                    "Порог сохраняется сам, через паузу после правки: чем выше значение, " +
                        "тем увереннее модель должна быть, чтобы спрятать фото. Обучение " +
                        "идёт по вашим меткам — отметьте несколько фото как мусор.",
                    "The threshold saves itself after a pause: the higher it is, the more " +
                        "sure the model must be to hide a photo. Training uses your labels — " +
                        "mark a few photos as junk.",
                ),
            )
            Spacer(Modifier.weight(1f))
        }
        // A tick separate from documents: one switch used to hide both scans of
        // papers and plain junk — two different things under one flag.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = junkOn,
                enabled = !junkBusy,
                onCheckedChange = { on ->
                    junkOn = on
                    junkBusy = true
                    scope.launch {
                        val (d, err) = repo.saveSettings(AdminSettingsRequest(hideJunk = on))
                        junkBusy = false
                        if (d == null) {
                            junkOn = !on
                            onMsg(err ?: t("Ошибка", "Error"))
                        } else {
                            junkOn = d.hideJunk
                            key++
                            onMsg(
                                if (d.hideJunk) {
                                    t("Мусор прячется", "Junk is hidden")
                                } else {
                                    t("Мусор показывается", "Junk is shown")
                                },
                            )
                        }
                    }
                },
            )
            Text(
                t("Прятать похожий мусор", "Hide similar junk"),
                fontSize = 13.sp,
                color = WebColors.Text,
            )
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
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
                        trainHint =
                            t(
                                "Готово: оценено ${s?.total ?: 0} · спрячется ${s?.hiddenNow ?: 0} · " +
                                    "попало ${s?.wouldHit ?: 0} из ${s?.pos ?: 0} · ${s?.ms ?: 0} мс",
                                "Done: scored ${s?.total ?: 0} · will hide ${s?.hiddenNow ?: 0} · " +
                                    "hit ${s?.wouldHit ?: 0} of ${s?.pos ?: 0} · ${s?.ms ?: 0} ms",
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
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }

        error?.let {
            Text(
                it,
                color = WebColors.Bad,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }

        // ---- grid
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            state = rememberLazyGridState(),
            contentPadding = PaddingValues(8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxSize(),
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
                                photos =
                                    photos.map { item ->
                                        if (item.id == p.id) {
                                            item.copy(
                                                label = r.label,
                                                score = r.score,
                                                hidden = r.hidden,
                                            )
                                        } else {
                                            item
                                        }
                                    }
                                r.counts?.let { c -> counts = c }
                            }
                        }
                    },
                )
            }

            if (photos.size < total) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (loading) {
                            CircularProgressIndicator(
                                color = WebColors.Accent,
                                modifier = Modifier.size(22.dp),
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
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
    }

    // the full-size view: telling junk from not by a thumbnail is hard
    preview?.let { url ->
        Dialog(onDismissRequest = { preview = null }) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(WebColors.Panel)
                    .clickable { preview = null },
            ) {
                AsyncImage(
                    model = url,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** A junk card: a thumbnail, a colour tag and two buttons. */
@Composable
private fun TrashCard(
    photo: TrashPhoto,
    onClickImage: () -> Unit,
    onLabel: (Int?) -> Unit,
) {
    val context = LocalContext.current
    val src = ApiFactory.absolute(context, "/img/thumb/?p=" + photo.path)
    val border =
        when (photo.label) {
            1 -> WebColors.Bad
            0 -> WebColors.Ok
            else -> WebColors.Line
        }
    Column(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(WebColors.Panel)
            .border(1.dp, border, RoundedCornerShape(8.dp)),
    ) {
        Box {
            AsyncImage(
                model = src,
                contentDescription = photo.name,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clickable { onClickImage() },
            )
            if (photo.hidden) {
                Text(
                    t("скрыто", "hidden"),
                    color = WebColors.Bg,
                    fontSize = 9.sp,
                    modifier =
                        Modifier
                            .padding(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(WebColors.Bad)
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (photo.label == 1) "🚫✓" else "🚫",
                fontSize = 13.sp,
                color = if (photo.label == 1) WebColors.Bad else WebColors.Muted,
                modifier =
                    Modifier
                        .clickable { onLabel(if (photo.label == 1) null else 1) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
            )
            Text(
                if (photo.label == 0) "✅✓" else "✅",
                fontSize = 13.sp,
                color = if (photo.label == 0) WebColors.Ok else WebColors.Muted,
                modifier =
                    Modifier
                        .clickable { onLabel(if (photo.label == 0) null else 0) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
    }
}

// --------------------------------------------------------------------- people

/**
 * Face clusters: a name (several are possible, comma-separated — those are
 * aliases), the "no name only" filter and the minimum cluster size.
 */
@Composable
fun AdminFacesPane(
    repo: GalleryRepository,
    onMsg: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var clusters by remember { mutableStateOf<List<FaceCluster>>(emptyList()) }
    var total by remember { mutableStateOf(0) }
    var unnamed by remember { mutableStateOf(0) }
    var minSize by remember { mutableStateOf("3") }
    var unnamedOnly by remember { mutableStateOf(false) }
    // search by name and aliases — on the server, otherwise we only search the loaded page
    var nameQuery by remember { mutableStateOf("") }
    var queryApplied by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var key by remember { mutableStateOf(0) }
    // Selecting clusters uses the same gesture as selecting photos on the main
    // screen: a long press turns the mode on, then a tap ticks or unticks.
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var merging by remember { mutableStateOf(false) }
    // The cluster whose card is being typed in right now: while it is here, the
    // "no name" filter does not drop it.
    var editingId by remember { mutableStateOf<Long?>(null) }

    fun dropCluster(id: Long) {
        clusters = clusters.filter { it.id != id }
        total = (total - 1).coerceAtLeast(0)
        unnamed = (unnamed - 1).coerceAtLeast(0)
    }

    suspend fun load(reset: Boolean) {
        loading = true
        val offset = if (reset) 0 else clusters.size
        val (d, err) =
            repo.adminFaces(
                minSize = minSize.toIntOrNull() ?: 3,
                unnamedOnly = unnamedOnly,
                offset = offset,
                q = queryApplied,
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

    // Min. photos and "No name" apply themselves, with the same pause as typing a
    // name: a separate "Apply" button is no longer needed. The first launch does
    // not count.
    var filtersReady by remember { mutableStateOf(false) }
    LaunchedEffect(minSize, unnamedOnly) {
        if (!filtersReady) {
            filtersReady = true
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(350)
        key++
    }

    // after the merge the selected clusters are gone — we switch the selection mode
    // off (done right in the handler, not needed here: otherwise any re-request by
    // filter would reset the selection)

    // A pause after input: otherwise a request flies off on every letter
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
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            )

            // The search gets its own full-width line: in the shared row with "Min.
            // photos", the tick and "Apply" only a narrow slit was left for the field.
            OutlinedTextField(
                value = nameQuery,
                onValueChange = { nameQuery = it },
                singleLine = true,
                label = { Text(t("Имя или псевдоним", "Name or alias"), fontSize = 11.sp) },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
            )

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = minSize,
                    onValueChange = { v -> minSize = v.filter { it.isDigit() }.take(3) },
                    singleLine = true,
                    label = { Text(t("Мин. фото", "Min photos"), fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.width(96.dp),
                )
                Spacer(Modifier.width(10.dp))
                Checkbox(checked = unnamedOnly, onCheckedChange = { unnamedOnly = it })
                Text(
                    t("Без имени", "Unnamed"),
                    fontSize = 12.sp,
                    color = WebColors.Text,
                    modifier = Modifier.clickable { unnamedOnly = !unnamedOnly },
                )
                // The "Merge" button is no longer needed here: it lives in the
                // selection bar at the bottom, and in the header it only confused —
                // two identical buttons, one of them always grey.
            }

            error?.let {
                Text(
                    it,
                    color = WebColors.Bad,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
            ) {
                items(clusters, key = { it.id }) { c ->
                    if (selecting) {
                        FacePickCard(
                            cluster = c,
                            cover = ApiFactory.absolute(context, "/api/face/cover/" + c.id)!!,
                            checked = c.id in selected,
                            onClick = {
                                selected =
                                    if (c.id in selected) {
                                        selected - c.id
                                    } else {
                                        selected + c.id
                                    }
                            },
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
                            clusters =
                                clusters.map {
                                    if (it.id == c.id) it.copy(name = name, aliases = aliases) else it
                                }
                            // The "no name" filter removes a card only if nothing is
                            // being typed in it. Otherwise it vanished between letters:
                            // the name saves itself 900 ms later.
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
                                if (unnamedOnly && nm.isNotBlank()) {
                                    dropCluster(c.id)
                                }
                            }
                        },
                        repo = repo,
                        onMsg = onMsg,
                    )
                }

                if (clusters.size < total) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (loading) {
                                CircularProgressIndicator(
                                    color = WebColors.Accent,
                                    modifier = Modifier.size(22.dp),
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
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }
        }

        // ---------- the "merge" panel at the bottom, like the selection panel on the main screen
        if (selecting) {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(WebColors.Panel2)
                    // The system navigation bar EATS the bottom edge of the screen:
                    // without this inset the panel ended up underneath it and was
                    // simply invisible.
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    t("выбрано: ${selected.size}", "selected: ${selected.size}"),
                    color = WebColors.Text,
                    fontSize = 12.sp,
                )
                Spacer(Modifier.width(6.dp))
                AdminButton(t("Все", "All"), !merging) {
                    selected =
                        if (clusters.isNotEmpty() && selected.size == clusters.size) {
                            emptySet()
                        } else {
                            clusters.map { it.id }.toSet()
                        }
                }
                Spacer(Modifier.weight(1f))
                AdminButton(
                    t("Объединить", "Merge"),
                    selected.size >= 2 && !merging,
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
                                    "Merged: ${d.merged}, photos now: ${d.size}",
                                ),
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

/** A card in selection mode: only the cover, a counter and a circle. */
@Composable
private fun FacePickCard(
    cluster: FaceCluster,
    cover: String,
    checked: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(WebColors.Panel)
            .border(
                1.dp,
                if (checked) WebColors.Accent else WebColors.Line,
                RoundedCornerShape(8.dp),
            )
            .clickable(onClick = onClick)
            .padding(5.dp),
    ) {
        Column {
            Box {
                AsyncImage(
                    model = cover,
                    contentDescription = cluster.name,
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(6.dp)),
                )
                SelectCircle(
                    checked = checked,
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(5.dp),
                )
            }
            Text(
                t("${cluster.count} фото", "${cluster.count} photos"),
                color = WebColors.Muted,
                fontSize = 10.sp,
                modifier = Modifier.padding(top = 3.dp),
            )
            Text(
                cluster.name?.takeIf { it.isNotBlank() } ?: t("без имени", "unnamed"),
                color = if (cluster.name.isNullOrBlank()) WebColors.Muted else WebColors.Text,
                fontSize = 11.sp,
                maxLines = 1,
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
    // The card announces that something is being typed in it. With the "no name"
    // filter this matters: the name saves on a 900 ms pause, and the card used to
    // disappear from under the finger in the middle of a word.
    onEditing: (Boolean) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val initial =
        if (cluster.aliases.isNotEmpty()) {
            cluster.aliases.joinToString(", ")
        } else {
            cluster.name ?: ""
        }
    var text by remember(cluster.id) { mutableStateOf(initial) }
    // The last value confirmed by the server: both the status and "dirtiness" come from it.
    var saved by remember(cluster.id) { mutableStateOf(initial) }
    // The birth date lives on the person, not on the role: it is filled in here too.
    var birthText by remember(cluster.id) { mutableStateOf(birthFmt(cluster.birth)) }
    var birthSaved by remember(cluster.id) { mutableStateOf(birthFmt(cluster.birth)) }
    // An edit made just before leaving the screen must not be lost: the 900 ms
    // pause is cancelled together with the screen. So on losing focus we send it
    // at once, without waiting for the pause to end.
    var busyName by remember(cluster.id) { mutableStateOf(false) }
    var busyBirth by remember(cluster.id) { mutableStateOf(false) }
    // Where the cursor is now. While the field is being typed in, the server answer
    // does NOT overwrite the text: otherwise the trailing comma ("Петя," — we wait
    // for "Пётр") disappeared from the field on autosave 900 ms later, and the
    // second alias could not be typed.
    var nameFocused by remember(cluster.id) { mutableStateOf(false) }
    var birthFocused by remember(cluster.id) { mutableStateOf(false) }

    // "Петя," and "Петя" are the same name: a comma without a second word is not a
    // change yet, but an unfinished alias.
    fun norm(v: String): String = v.split(',').map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ")

    suspend fun pushName(raw: String) {
        if (busyName) return
        busyName = true
        val (d, err) = repo.faceName(cluster.id, raw)
        busyName = false
        if (d == null) {
            onMsg(err ?: t("Ошибка", "Error"))
        } else {
            val fresh = if (d.aliases.isNotEmpty()) d.aliases.joinToString(", ") else (d.name ?: "")
            saved = fresh
            // While the request was running the person could keep typing — then the
            // server answer must not overwrite the input. That is exactly what
            // bothered Vova: letters vanished in the middle of typing. While the field
            // is focused we do not overwrite it at all: the server normalises commas
            // and turned "Петя," into "Петя".
            if (!nameFocused && norm(text) == norm(raw)) text = fresh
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
            if (!birthFocused) birthText = birthSaved
            onMsg(
                if (d.birth.isBlank()) {
                    t("Дата рождения стёрта", "Birthday cleared")
                } else {
                    t("Дата рождения сохранена", "Birthday saved")
                },
            )
        } else if (err != null) {
            onMsg(err)
        }
    }

    Column(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(WebColors.Panel)
            .border(1.dp, WebColors.Line, RoundedCornerShape(8.dp))
            // hasFocus on the whole card: moving from "Name" to "Birth date" is still
            // work with this card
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
            .padding(6.dp),
    ) {
        AsyncImage(
            model = cover,
            contentDescription = cluster.name,
            contentScale = ContentScale.Crop,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(6.dp))
                    // a long press on the cover — start selecting (like photos)
                    .combinedClickable(onClick = {}, onLongClick = onStartSelect),
        )
        Text(
            t("${cluster.count} фото", "${cluster.count} photos"),
            color = WebColors.Muted,
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 4.dp),
        )
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.take(200) },
            singleLine = true,
            label = { Text(t("Имя", "Name"), fontSize = 11.sp) },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .onFocusChanged { nameFocused = it.isFocused },
        )
        OutlinedTextField(
            value = birthText,
            onValueChange = { birthText = it.take(10) },
            singleLine = true,
            label = { Text(t("День рождения", "Birthday"), fontSize = 10.sp) },
            placeholder = { Text(t("дд.мм.гггг", "dd.mm.yyyy"), fontSize = 12.sp) },
            keyboardOptions =
                KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .onFocusChanged { birthFocused = it.isFocused },
        )
        // A pause after typing — and then to the server: a date takes long to type, no point on every character.
        LaunchedEffect(birthText) {
            if (birthText == birthSaved) return@LaunchedEffect
            kotlinx.coroutines.delay(900)
            pushBirth(birthText.trim())
        }
        // There is no "Save" button: the name goes off by itself 900 ms after an
        // edit, like the other settings. Only an honest status here.
        // While sending — "saving…", at rest there is no caption at all
        // (the hint "changes save themselves" only got in the way).
        if (norm(text) != norm(saved)) {
            Text(
                t("сохраняю…", "saving…"),
                color = WebColors.Muted,
                fontSize = 10.sp,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
        // Autosave of the name: the same pause as for the date and the settings.
        LaunchedEffect(text) {
            if (norm(text) == norm(saved)) return@LaunchedEffect
            kotlinx.coroutines.delay(900)
            pushName(text.trim())
        }
    }
}

// ----------------------------------------------------------------- tools

@Composable
private fun AdminPanelTitle(text: String) {
    Text(
        text,
        color = WebColors.Text,
        fontSize = 14.sp,
        modifier = Modifier.padding(bottom = 2.dp),
    )
}

/** A compact chip button: there are many of them in the panels, full-size buttons do not fit. */
@Composable
internal fun AdminChip(
    text: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (active) WebColors.AccentSoft else WebColors.Panel2)
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(
            text,
            color = if (active) WebColors.AccentText else WebColors.Muted,
            fontSize = 11.sp,
        )
    }
}

/** "every 6 h" / "every day at 04:00" / "off" — the caption under the scan button. */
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

/** epoch seconds → "28.12 05:30" by the phone's clock. */
internal fun dateShort(epoch: Double): String {
    return java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.getDefault())
        .format(java.util.Date((epoch * 1000).toLong()))
}

/** An action button of the panels; inactive — grey and not clickable. */
@Composable
internal fun AdminButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (enabled) WebColors.AccentSoft else WebColors.Panel2)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(
            text,
            color = if (enabled) WebColors.AccentText else WebColors.Muted,
            fontSize = 12.sp,
        )
    }
}

/** Month name by "MM" from the server answer ("01" → January). */
internal fun monthNameRu(mm: String?): String {
    val n = (mm ?: "").toIntOrNull() ?: return ""
    return listOf(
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
    ).getOrNull(n - 1).orEmpty()
}

internal fun monthNameEn(mm: String?): String {
    val n = (mm ?: "").toIntOrNull() ?: return ""
    return listOf(
        "January",
        "February",
        "March",
        "April",
        "May",
        "June",
        "July",
        "August",
        "September",
        "October",
        "November",
        "December",
    ).getOrNull(n - 1).orEmpty()
}

/**
 * The birth date the way a person expects it in their language:
 * Russian — "28.11.1981", English — "1981-11-28".
 * With no year at all: "28.11" and "--11-28".
 */
internal fun birthFmt(iso: String?): String {
    return if (Lang.isRu) birthRu(iso) else (iso ?: "").trim()
}

/** The Russian look of a date: day.month[.year], "1985-05-14" → "14.05.1985", "--05-14" →
 * "14.05": the year is optional. We cut the leading dashes by hand: "--05-14".split("-")
 * gives four pieces, not three — which is why a date without a year used to be shown as
 * a raw "--11-11". */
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
