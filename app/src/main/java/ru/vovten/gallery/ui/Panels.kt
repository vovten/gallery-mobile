package ru.vovten.gallery.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import ru.vovten.gallery.data.AskInfo
import ru.vovten.gallery.data.Folder
import ru.vovten.gallery.data.MonthEntry
import ru.vovten.gallery.data.VAlbum
import ru.vovten.gallery.logic.albumFolders
import ru.vovten.gallery.logic.fmtNum
import kotlin.math.roundToInt

/**
 * The folders window — like `.folderbar` in the web, but about the disk: a separate
 * panel under the toolbar, two columns, its OWN vertical scroll, "↰ Up" when inside.
 * The collections live in the neighbouring window [AlbumsPanel] — they are edited by
 * hand, and they need air.
 * Hidden entirely by the 📁 button (body.folders-collapsed).
 */
@Composable
internal fun FolderPanel(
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
internal fun AutoScrollText(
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
internal fun AlbumsPanel(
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
internal fun AlbumFolderHeader(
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
internal fun AlbumItem(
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

/** A folder row — like `.folder`: an icon, the name with an ellipsis, the counter on the right. */
@Composable
internal fun FolderItem(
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
internal fun YearCard(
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
internal fun MonthGrid(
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
internal fun MonthCard(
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
internal fun AskRow(
    ask: AskInfo,
    onClear: () -> Unit,
) {
    val chips = ArrayList<Pair<String, Color>>()
    if (ask.person.isNotBlank()) {
        chips.add(t("👤 ${ask.person}", "👤 ${ask.person}") to WebColors.ChipWho)
    }
    val whenText = askTimeRu(ask)
    if (whenText.isNotBlank()) {
        chips.add("🗓 $whenText" to WebColors.ChipWhen)
    }
    if (ask.place.isNotBlank()) {
        chips.add("📍 ${ask.place}" to WebColors.ChipWhere)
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
internal fun askTimeRu(ask: AskInfo): String {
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
