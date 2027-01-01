package ru.vovten.gallery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import ru.vovten.gallery.data.ApiFactory
import ru.vovten.gallery.data.DupGroup
import ru.vovten.gallery.data.GalleryRepository
import ru.vovten.gallery.logic.humanSizeRu as fmtSizeRu

/**
 * "Duplicates and series": groups of near-identical frames.
 *
 * Computed by the search service on the PC (SigLIP cosine above a threshold);
 * the gallery only serves the groups with names and sizes. The screen is for
 * the admin: deletion moves the file to the trash on the NAS, and an ordinary
 * person does not need such a button.
 *
 * The "best" file in a group is the heaviest one: in a burst that is usually
 * the one a messenger has not recompressed.
 */
@Composable
fun AdminDupsPane(
    repo: GalleryRepository,
    onMsg: (String) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    var groups by remember { mutableStateOf<List<DupGroup>>(emptyList()) }
    var sel by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var totalGroups by remember { mutableStateOf(0) }
    var totalPhotos by remember { mutableStateOf(0) }
    var extra by remember { mutableStateOf(0) }
    var extraBytes by remember { mutableStateOf(0L) }
    var offset by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf(false) }
    // a separate confirmation for "Hide": deleting and hiding are different things
    var hideAsk by remember { mutableStateOf(false) }
    // sizes of the ticked files that are not on the loaded pages: they come
    // together with the server's "all duplicates" set
    var sizes by remember { mutableStateOf<Map<Long, Long>>(emptyMap()) }
    // a long cleanup goes in batches — we show how far it has gone
    var progress by remember { mutableStateOf<String?>(null) }

    suspend fun load(reset: Boolean) {
        loading = true
        val off = if (reset) 0 else offset
        val (d, err) = repo.duplicates(offset = off)
        loading = false
        if (d == null) {
            error = err
            if (reset) {
                groups = emptyList()
                sel = emptySet()
            }
            return
        }
        error = null
        totalGroups = d.totalGroups
        totalPhotos = d.totalPhotos
        extra = d.extra
        extraBytes = d.extraBytes
        groups = if (reset) d.groups else groups + d.groups
        offset = off + d.groups.size
        if (reset) {
            sel = emptySet()
            sizes = emptyMap()
        }
    }

    LaunchedEffect(Unit) { load(true) }

    /** In a group we keep the biggest file, the rest go to deletion. */
    fun pickAll(
        g: DupGroup,
        only: Boolean,
    ) {
        var best = 0
        for (i in g.items.indices) {
            if (g.items[i].size > g.items[best].size) best = i
        }
        val add = g.items.filterIndexed { i, _ -> i != best }.map { it.id }.toSet()
        sel = if (only) sel + add else add
    }

    /**
     * Tick the extras in ALL groups. There are thousands of groups and 40 per
     * page on screen: the server computes the set (auto=1) from its own cache
     * and returns parallel lists of ids and sizes.
     */
    fun pickAllGroups() {
        if (busy) return
        busy = true
        progress =
            t(
                "Считаю лишние файлы по всем группам…",
                "Counting extras in all groups…",
            )
        scope.launch {
            val (d, err) = repo.duplicates(offset = 0, limit = 0, auto = 1)
            busy = false
            progress = null
            if (d == null) {
                onMsg(err ?: t("Не получилось", "Failed"))
                return@launch
            }
            val a = d.auto
            if (a == null || a.ids.isEmpty()) {
                onMsg(t("Лишних файлов не нашлось", "Nothing to clean"))
                return@launch
            }
            val map = HashMap<Long, Long>(a.ids.size)
            a.ids.forEachIndexed { i, id -> map[id] = a.sizes.getOrElse(i) { 0L } }
            sizes = map
            sel = a.ids.toSet()
            onMsg(
                t(
                    "Отмечено ${a.count} из ${d.totalGroups} групп",
                    "Selected ${a.count} in ${d.totalGroups} groups",
                ),
            )
        }
    }

    fun pickedBytes(): Long {
        var sum = 0L
        groups.forEach { g -> g.items.forEach { if (it.id in sel) sum += it.size } }
        // ticked outside the loaded pages: only the server knows the size
        val onScreen = HashMap<Long, Boolean>()
        groups.forEach { g -> g.items.forEach { onScreen[it.id] = true } }
        sel.forEach { id -> if (!onScreen.containsKey(id)) sum += sizes[id] ?: 0L }
        return sum
    }

    Column(Modifier.fillMaxSize()) {
        val sub =
            when {
                progress != null -> progress ?: ""
                loading && groups.isEmpty() -> t("Ищу дубликаты… это несколько секунд", "Looking for duplicates…")
                error != null -> error ?: ""
                totalGroups == 0 -> t("Дубликатов не нашлось", "No duplicates found")
                else ->
                    t(
                        "Групп: $totalGroups · фото: $totalPhotos · лишнего: $extra (${
                            fmtSizeRu(extraBytes)
                        })",
                        "$totalGroups groups · $totalPhotos photos · extra ${fmtSizeRu(extraBytes)}",
                    )
            }
        Text(
            sub,
            color = if (error != null) WebColors.Bad else WebColors.Muted,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        )

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                if (sel.isEmpty()) {
                    t("Ничего не отмечено", "Nothing selected")
                } else {
                    t("Отмечено: ${sel.size} · ${fmtSizeRu(pickedBytes())}", "Selected: ${sel.size}")
                },
                color = WebColors.Muted,
                fontSize = 12.sp,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SmallBtn(
                label =
                    if (busy) {
                        t("Считаю…", "Counting…")
                    } else {
                        t("Отметить дубли", "Mark duplicates")
                    },
                enabled = groups.isNotEmpty() && !busy,
                onClick = { pickAllGroups() },
            )
            SmallBtn(
                label =
                    if (sel.isEmpty()) {
                        t("Скрыть", "Hide")
                    } else {
                        t("Скрыть (${sel.size})", "Hide (${sel.size})")
                    },
                enabled = sel.isNotEmpty() && !busy,
                onClick = { hideAsk = true },
            )
            SmallBtn(
                label =
                    if (sel.isEmpty()) {
                        t("Удалить", "Delete")
                    } else {
                        t("Удалить (${sel.size})", "Delete (${sel.size})")
                    },
                enabled = sel.isNotEmpty() && !busy,
                bad = true,
                onClick = { ask = true },
            )
        }

        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
        ) {
            items(groups) { g ->
                DupGroupCard(
                    g = g,
                    sel = sel,
                    onToggle = { id ->
                        sel = if (id in sel) sel - id else sel + id
                    },
                    onPickOne = { pickAll(g, only = true) },
                )
            }
            item {
                if (offset < totalGroups) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        SmallBtn(
                            label =
                                if (loading) {
                                    t("Загружаю…", "Loading…")
                                } else {
                                    t("Показать ещё", "Show more")
                                },
                            enabled = !loading,
                            onClick = { scope.launch { load(false) } },
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }

    if (hideAsk) {
        AlertDialog(
            onDismissRequest = { hideAsk = false },
            title = { Text(t("Скрыть отмеченные фото?", "Hide the selected photos?")) },
            text = {
                Text(
                    t(
                        "Выбрано ${sel.size} шт. (${fmtSizeRu(pickedBytes())})." +
                            " Файлы останутся на NAS — просто пропадут из галереи.",
                        "${sel.size} files (${fmtSizeRu(pickedBytes())}) will stay on the NAS and just disappear from the gallery.",
                    ),
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    hideAsk = false
                    busy = true
                    val ids = sel.toList()
                    scope.launch {
                        var done = 0
                        var firstErr: String? = null
                        ids.chunked(200).forEach { part ->
                            progress =
                                t(
                                    "Скрываю… $done из ${ids.size}",
                                    "Hiding… $done of ${ids.size}",
                                )
                            val err = repo.setHiddenMany(part, true)
                            if (err != null) {
                                if (firstErr == null) firstErr = err
                            } else {
                                done += part.size
                            }
                        }
                        progress = null
                        busy = false
                        if (firstErr != null) {
                            onMsg(firstErr + t(" (успело $done)", " (done $done)"))
                        } else {
                            onMsg(t("Скрыто: $done", "Hidden: $done"))
                        }
                        sel = emptySet()
                        sizes = emptyMap()
                        load(true)
                    }
                }) { Text(t("Скрыть", "Hide"), color = WebColors.Text) }
            },
            dismissButton = {
                TextButton(onClick = { hideAsk = false }) { Text(t("Отмена", "Cancel")) }
            },
        )
    }

    if (ask) {
        AlertDialog(
            onDismissRequest = { ask = false },
            title = { Text(t("Удалить фото с сервера?", "Delete photos from the server?")) },
            text = {
                Text(
                    t(
                        "Выбрано ${sel.size} шт. (${fmtSizeRu(pickedBytes())})." +
                            " Файлы уедут в корзину на NAS — вернуть можно оттуда.",
                        "${sel.size} files (${fmtSizeRu(pickedBytes())}) will be moved to the NAS trash.",
                    ),
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    ask = false
                    busy = true
                    val ids = sel.toList()
                    scope.launch {
                        // In batches of 200: a single request for 3.5 thousand
                        // files takes a minute, while reading the answer waits no
                        // longer than two seconds.
                        var done = 0
                        var firstErr: String? = null
                        ids.chunked(200).forEach { part ->
                            progress =
                                t(
                                    "Удаляю… $done из ${ids.size}",
                                    "Deleting… $done of ${ids.size}",
                                )
                            val err = repo.deletePhotos(part)
                            if (err != null) {
                                if (firstErr == null) firstErr = err
                            } else {
                                done += part.size
                            }
                        }
                        progress = null
                        busy = false
                        if (firstErr != null) {
                            onMsg(firstErr + t(" (успело $done)", " (done $done)"))
                        } else {
                            onMsg(t("Удалено: $done", "Deleted: $done"))
                        }
                        load(true)
                    }
                }) { Text(t("Удалить", "Delete"), color = WebColors.Bad) }
            },
            dismissButton = {
                TextButton(onClick = { ask = false }) { Text(t("Отмена", "Cancel")) }
            },
        )
    }
}

/** A group: a header row and a grid of thumbnails with ticks. */
@Composable
private fun DupGroupCard(
    g: DupGroup,
    sel: Set<Long>,
    onToggle: (Long) -> Unit,
    onPickOne: () -> Unit,
) {
    Column(Modifier.padding(bottom = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                t(
                    "${g.n} фото · лишнего ${fmtSizeRu(g.extraBytes)}",
                    "${g.n} photos · ${fmtSizeRu(g.extraBytes)} extra",
                ),
                color = WebColors.Muted,
                fontSize = 12.sp,
                modifier = Modifier.weight(1f),
            )
            SmallBtn(
                label = t("По одному", "Keep one"),
                enabled = true,
                onClick = onPickOne,
            )
        }
        Spacer(Modifier.height(6.dp))
        // up to three thumbnails per row: 96 dp is readable, more does not fit a phone
        val rows = g.items.chunked(3)
        rows.forEach { line ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                line.forEach { it ->
                    DupThumb(
                        id = it.id,
                        thumb = it.thumb,
                        size = it.size,
                        picked = it.id in sel,
                        hidden = it.hidden,
                        modifier = Modifier.weight(1f),
                        onClick = { onToggle(it.id) },
                    )
                }
                // pad the empty cells so the thumbnails do not stretch
                repeat(3 - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun DupThumb(
    id: Long,
    thumb: String,
    size: Long,
    picked: Boolean,
    hidden: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    // Coil: remember the address and the request by id, otherwise the picture
    // reloads on every redraw of a tick.
    val src = remember(id, thumb) { ApiFactory.absolute(context, thumb) }
    Box(
        modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(WebColors.Panel)
            .border(
                if (picked) 2.dp else 1.dp,
                if (picked) WebColors.Bad else WebColors.Line,
                RoundedCornerShape(8.dp),
            )
            .clickable { onClick() },
    ) {
        AsyncImage(
            model = src,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier =
                Modifier
                    .fillMaxSize()
                    .alpha(if (hidden) 0.45f else 1f),
        )
        Text(
            fmtSizeRu(size),
            color = WebColors.Text,
            fontSize = 9.sp,
            modifier =
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(WebColors.Bg.copy(alpha = 0.72f))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
        )
        if (hidden) {
            Text(
                t("скрыто", "hidden"),
                color = WebColors.Text,
                fontSize = 9.sp,
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(WebColors.Accent.copy(alpha = 0.75f))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
        if (picked) {
            Text(
                "✕",
                color = WebColors.Text,
                fontSize = 22.sp,
                modifier =
                    Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(20.dp))
                        .background(WebColors.Bad.copy(alpha = 0.55f))
                        .padding(horizontal = 8.dp),
            )
        }
    }
}

/** A small section button: in the admin panel big buttons take up half a screen. */
@Composable
private fun SmallBtn(
    label: String,
    enabled: Boolean,
    bad: Boolean = false,
    onClick: () -> Unit,
) {
    val color =
        when {
            !enabled -> WebColors.Muted.copy(alpha = 0.5f)
            bad -> WebColors.Bad
            else -> WebColors.Text
        }
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .border(
                1.dp,
                if (enabled) WebColors.Line else WebColors.Line.copy(alpha = 0.4f),
                RoundedCornerShape(8.dp),
            )
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(label, color = color, fontSize = 12.sp)
    }
}
