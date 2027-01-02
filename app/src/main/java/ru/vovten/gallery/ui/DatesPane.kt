package ru.vovten.gallery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import ru.vovten.gallery.data.DateGroup
import ru.vovten.gallery.data.GalleryRepository

/**
 * Folders whose dates look wrong: the date in the folder name disagrees with the
 * database, or the whole folder sits on 1 January because the EXIF date was lost.
 *
 * One date is set for the whole folder at once; the time of day of each shot stays
 * as it was, and the files on disk are not touched. If the folder name holds a
 * range ("15-16.07.06"), the photos are spread over that many days in the order
 * they were taken.
 */
@Composable
fun AdminDatesPane(
    repo: GalleryRepository,
    onMsg: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var groups by remember { mutableStateOf<List<DateGroup>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var total by remember { mutableStateOf(0) }
    var key by remember { mutableStateOf(0) }
    // Which folders are being written right now: the button of that card shows "Ставлю…".
    var busy by remember { mutableStateOf<Set<String>>(emptySet()) }

    // The server decides which calendar day a shot belongs to by the phone's offset,
    // so the list and the write must use the same one.
    val tz = remember { java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60000 }

    LaunchedEffect(key) {
        loading = true
        val (d, err) = repo.datesSuspect(tz)
        loading = false
        if (d == null) {
            error = err
            return@LaunchedEffect
        }
        error = null
        groups = d.groups
        total = d.total
    }

    fun apply(
        g: DateGroup,
        date: String,
        days: Int,
    ) {
        if (busy.contains(g.key)) return
        busy = busy + g.key
        scope.launch {
            val (r, err) = repo.datesApply(g.root, g.rel, date, days, tz)
            busy = busy - g.key
            if (r == null) {
                onMsg(err ?: t("Не получилось", "Failed"))
                return@launch
            }
            onMsg(t("Дата поставлена: ${r.count} фото", "Date set: ${r.count} photos"))
            groups = groups.filterNot { it.key == g.key }
        }
    }

    Column(Modifier.fillMaxSize()) {
        // Short explanation first: without it the list of folders reads as a bug report.
        Text(
            t(
                "Дата ставится всей папке сразу. Время суток у каждого снимка остаётся своё, " +
                    "файлы не меняются — правку можно снять в просмотрщике кнопкой «Дата из файла».",
                "One date is set for the whole folder at once. Every shot keeps its own time of day, " +
                    "the files stay untouched — the change can be undone in the viewer with «From file».",
            ),
            color = WebColors.Muted,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
        )

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                when {
                    loading -> t("Считаю…", "Counting…")
                    groups.isEmpty() -> t("Подозрительных папок нет", "No suspicious folders")
                    else -> t("Папок: $total", "Folders: $total")
                },
                color = WebColors.Muted,
                fontSize = 11.sp,
                modifier = Modifier.weight(1f),
            )
            AdminButton(t("Пересчитать", "Recount"), !loading) { key++ }
        }

        error?.let {
            Text(it, color = WebColors.Bad, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp))
        }

        if (loading && groups.isEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(24.dp),
                horizontalArrangement = Arrangement.Center,
            ) { CircularProgressIndicator(color = WebColors.Accent, strokeWidth = 2.dp) }
            return@Column
        }

        if (groups.isEmpty() && !loading) {
            Text(
                t(
                    "Все даты выглядят правдоподобно.",
                    "All dates look plausible.",
                ),
                color = WebColors.Muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(12.dp),
            )
            return@Column
        }

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(groups, key = { it.key }) { g ->
                DateCard(
                    group = g,
                    busy = busy.contains(g.key),
                    onApply = { date, days -> apply(g, date, days) },
                )
            }
        }
    }
}

/** One folder: what it has now, which date to put, over how many days to spread it. */
@Composable
private fun DateCard(
    group: DateGroup,
    busy: Boolean,
    onApply: (String, Int) -> Unit,
) {
    var date by remember(group.key) { mutableStateOf(group.suggest.ifBlank { group.have }) }
    var days by remember(group.key) { mutableStateOf(if (group.days > 0) group.days else 1) }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(WebColors.Panel2)
            .padding(10.dp),
    ) {
        Text(group.title, color = WebColors.Text, fontSize = 13.sp)
        Spacer(Modifier.height(2.dp))
        Text(
            group.rel + " · " + t("${group.count} фото", "${group.count} photos") +
                " · " + t("сейчас ", "now ") + dotted(group.have) +
                if (group.kind == "stub") t(" (похоже, EXIF потерян)", " (EXIF seems lost)") else "",
            color = WebColors.Muted,
            fontSize = 11.sp,
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = date,
                onValueChange = { v -> date = v.filter { it.isDigit() || it == '-' }.take(10) },
                singleLine = true,
                label = { Text(t("Дата", "Date"), fontSize = 11.sp) },
                placeholder = { Text("2026-07-15", fontSize = 13.sp) },
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            OutlinedTextField(
                value = days.toString(),
                onValueChange = { v -> days = (v.filter { it.isDigit() }.take(2).toIntOrNull() ?: 1).coerceIn(1, 31) },
                singleLine = true,
                label = { Text(t("Дней", "Days"), fontSize = 11.sp) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.width(80.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        val valid = Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(date)
        AdminButton(if (busy) t("Ставлю…", "Setting…") else t("Поставить", "Set"), valid && !busy) {
            onApply(date, days)
        }
    }
}

/** "2019-07-15" → "15.07.2019" — the way dates read in Russian. */
private fun dotted(iso: String): String {
    val p = iso.split("-")
    return if (p.size == 3) "${p[2]}.${p[1]}.${p[0]}" else iso
}
