package ru.vovten.gallery.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import ru.vovten.gallery.R
import ru.vovten.gallery.data.GalleryRepository
import ru.vovten.gallery.data.VAlbum
import ru.vovten.gallery.logic.coveredBy
import ru.vovten.gallery.logic.deniedBy
import ru.vovten.gallery.logic.rootTitle
import ru.vovten.gallery.logic.topRoots
import ru.vovten.gallery.logic.albumFolders as albumFoldersByTitle

/**
 * A folder tree with ticks — like in the web admin (`/api/admin/tree`).
 * Subfolders are loaded on demand, when expanded: the tree can be large, and
 * there is no point in dragging all of it to the phone at once.
 */
@Composable
internal fun RootsTree(
    repo: GalleryRepository,
    allRoots: List<String>,
    initial: Set<String>,
    initialDeny: Set<String>,
    enabled: Boolean,
    onChange: (Set<String>, Set<String>) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var checked by remember { mutableStateOf(initial) }
    var deny by remember { mutableStateOf(initialDeny) }
    // By default the tree is collapsed: there are many folders, and an expanded tree
    // pushed the album list two or three screens down. So that it does not look like
    // "everything fell off all folders", a collapsed branch shows how many marks are
    // inside (the counter is drawn by RootNode).
    var expanded by remember { mutableStateOf(emptySet<String>()) }
    var children by remember { mutableStateOf<Map<String, List<String>>>(emptyMap()) }

    fun toggleExpand(path: String) {
        if (path in expanded) {
            expanded = expanded - path
            return
        }
        expanded = expanded + path
        // children are cached: a repeated expansion needs no request
        if (children[path] == null) {
            scope.launch {
                val list = repo.adminTree(path)
                children = children + (path to list)
            }
        }
    }

    /**
     * A parent's tick propagates to subfolders, but the subfolders stay live ticks:
     * any of them can be crossed out individually.
     */
    fun toggleCheck(
        path: String,
        on: Boolean,
    ) {
        var c = checked
        var d = deny
        if (on) {
            // enabling: we remove the cross from itself and from all descendants
            d = d.filterNot { it == path || it.startsWith("$path/") }.toSet()
            if (coveredBy(path, c) == null) c = c + path
        } else if (path in c) {
            // it had its own tick — we remove it (the descendants become unavailable)
            c = c - path
        } else if (coveredBy(path, c) != null) {
            // enabled by the parent — we cross out exactly this folder
            d = d + path
        }
        checked = c
        deny = d
        onChange(c, d)
    }

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ToolChip(t("✓ Все", "✓ All"), enabled) {
                val all = allRoots.toSet()
                checked = all
                deny = emptySet()
                onChange(all, emptySet())
            }
            Spacer(Modifier.width(6.dp))
            ToolChip(t("✕ Ничего", "✕ None"), enabled) {
                checked = emptySet()
                deny = emptySet()
                onChange(emptySet(), emptySet())
            }
            Spacer(Modifier.weight(1f))
            val n = topRoots(checked).size
            val ex = deny.size
            Text(
                when {
                    n == 0 -> t("доступа нет", "no access")
                    ex > 0 -> t("выбрано: $n · исключено: $ex", "selected: $n · excluded: $ex")
                    else -> t("выбрано: $n", "selected: $n")
                },
                color = WebColors.Muted,
                fontSize = 11.sp,
            )
        }

        allRoots.forEach { root ->
            RootNode(
                path = root,
                level = 0,
                checked = checked,
                deny = deny,
                expanded = expanded,
                children = children,
                enabled = enabled,
                onToggleExpand = { toggleExpand(it) },
                onToggleCheck = { p, on -> toggleCheck(p, on) },
            )
        }
    }
}

/** One tree row: an arrow, a tick, the name, the full path. */
@Composable
internal fun RootNode(
    path: String,
    level: Int,
    checked: Set<String>,
    deny: Set<String>,
    expanded: Set<String>,
    children: Map<String, List<String>>,
    enabled: Boolean,
    onToggleExpand: (String) -> Unit,
    onToggleCheck: (String, Boolean) -> Unit,
) {
    val isOpen = path in expanded
    val cov = coveredBy(path, checked)
    val den = deniedBy(path, deny)
    val isChecked = (path in checked || cov != null) && den == null

    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = (level * 14).dp)
            .clip(RoundedCornerShape(7.dp))
            .clickable(enabled = enabled) { onToggleCheck(path, !isChecked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // the triangle is larger and has a 36dp target: the small one was hard to hit with a finger
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable { onToggleExpand(path) },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (isOpen) "\u25BE" else "\u25B8",
                color = if (isOpen) WebColors.Accent else WebColors.Muted,
                fontSize = 19.sp,
            )
        }
        Checkbox(
            checked = isChecked,
            onCheckedChange = { onToggleCheck(path, it) },
            enabled = enabled,
        )
        // A collapsed branch with marks inside: we show their number, otherwise it is
        // unclear where exactly access was granted.
        val insideMarks =
            if (isOpen) {
                0
            } else {
                (
                    checked.count { it.startsWith("$path/") } +
                        deny.count { it.startsWith("$path/") }
                )
            }
        Column(Modifier.weight(1f)) {
            Text(
                if (insideMarks > 0) "${rootTitle(path)} · $insideMarks" else rootTitle(path),
                fontSize = 13.sp,
                textDecoration = if (den != null) TextDecoration.LineThrough else null,
                color =
                    when {
                        den != null -> WebColors.Bad
                        cov != null -> WebColors.Muted
                        else -> WebColors.Text
                    },
            )
            if (level == 0) {
                Text(path, fontSize = 10.sp, color = WebColors.Muted)
            }
        }
    }

    if (isOpen) {
        val kids = children[path]
        if (kids.isNullOrEmpty()) {
            Text(
                t("пусто", "empty"),
                color = WebColors.Muted,
                fontSize = 11.sp,
                modifier = Modifier.padding(start = ((level + 1) * 14 + 26).dp, top = 2.dp, bottom = 2.dp),
            )
        } else {
            kids.forEach { child ->
                RootNode(
                    path = child,
                    level = level + 1,
                    checked = checked,
                    deny = deny,
                    expanded = expanded,
                    children = children,
                    enabled = enabled,
                    onToggleExpand = onToggleExpand,
                    onToggleCheck = onToggleCheck,
                )
            }
        }
    }
}

/** A small chip button in the tree toolbar row. */
@Composable
internal fun ToolChip(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(WebColors.Panel2)
            .border(1.dp, WebColors.Line, RoundedCornerShape(7.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(
            text,
            color = if (enabled) WebColors.Accent else WebColors.Muted,
            fontSize = 11.sp,
        )
    }
}

@Composable
internal fun SectionLabel(text: String) {
    Text(text, fontSize = 12.sp, color = WebColors.Muted)
}

/** A row with a checkbox; hint — the second line in small grey. */
@Composable
internal fun CheckRow(
    title: String,
    checked: Boolean,
    enabled: Boolean,
    hint: String? = null,
    small: Boolean = false,
    onCheck: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheck(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = { onCheck(it) },
            enabled = enabled,
        )
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = if (small) 12.5.sp else 14.sp,
                color = if (enabled) WebColors.Text else WebColors.Muted,
            )
            hint?.let { Text(it, fontSize = 11.sp, color = WebColors.Muted) }
        }
    }
}

/**
 * The wrench for entering the admin section. We draw it ourselves: the basic
 * Material icon set has no "Build", and pulling material-icons-extended into the
 * build for one icon is not allowed (we already did that with the heart).
 */
@Composable
fun WrenchIcon(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    // A real wrench from the resource: a handle plus an open head. Our own drawn
    // version read as "a key to something unclear".
    Icon(
        painter = painterResource(R.drawable.ic_wrench),
        contentDescription = null,
        tint = tint,
        modifier = modifier,
    )
}

/**
 * The "show password" eye. The geometry repeats the web version (lucide): closed
 * — an eyelid with four lashes, open — an eye outline with a pupil. Drawn on
 * Canvas because we do not pull material-icons-extended into the build.
 */
@Composable
internal fun EyeGlyph(
    open: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val s = size.minDimension / 24f
        val w = 1.9f * s

        fun pt(
            x: Float,
            y: Float,
        ) = Offset(x * s, y * s)
        val st = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)
        if (open) {
            val eye =
                Path().apply {
                    moveTo(2.2f * s, 12f * s)
                    cubicTo(6.4f * s, 6.4f * s, 17.6f * s, 6.4f * s, 21.8f * s, 12f * s)
                    cubicTo(17.6f * s, 17.6f * s, 6.4f * s, 17.6f * s, 2.2f * s, 12f * s)
                    close()
                }
            drawPath(eye, tint, style = st)
            drawCircle(tint, radius = 3f * s, center = pt(12f, 12f), style = st)
        } else {
            val lid =
                Path().apply {
                    moveTo(2f * s, 8.2f * s)
                    cubicTo(6f * s, 18.4f * s, 18f * s, 18.4f * s, 22f * s, 8.2f * s)
                }
            drawPath(lid, tint, style = st)
            val from = arrayOf(4f to 15.2f, 20f to 15.2f, 9f to 18f, 15f to 18f)
            val to = arrayOf(5.7f to 13f, 18.3f to 13f, 9.7f to 14.8f, 14.3f to 14.8f)
            for (i in from.indices) {
                drawLine(
                    tint,
                    pt(from[i].first, from[i].second),
                    pt(to[i].first, to[i].second),
                    strokeWidth = w,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

/** The album layout into folders: the rule lives in logic, the UI model here. */
internal fun albumFolders(albums: List<VAlbum>): List<AlbumFolder> =
    albumFoldersByTitle(albums.map { it.displayName })
        .map { f -> AlbumFolder(f.key, f.indexes.map(albums::get)) }

/** A folder row: a triangle, the name and how many ticks are inside. */
@Composable
internal fun FolderRow(
    title: String,
    chosen: Int,
    total: Int,
    open: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(7.dp))
            .clickable { onToggle() }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
            Text(
                if (open) "\u25BE" else "\u25B8",
                color = if (open) WebColors.Accent else WebColors.Muted,
                fontSize = 17.sp,
            )
        }
        Text(title, fontSize = 13.sp, color = WebColors.Text)
        Spacer(Modifier.weight(1f))
        Text(
            if (chosen > 0) "$chosen / $total" else "$total",
            color = WebColors.Muted,
            fontSize = 11.sp,
            modifier = Modifier.padding(end = 6.dp),
        )
    }
}
