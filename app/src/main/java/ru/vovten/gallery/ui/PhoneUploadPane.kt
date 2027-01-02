package ru.vovten.gallery.ui

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalMinimumInteractiveComponentEnforcement
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.vovten.gallery.data.CrashLog
import ru.vovten.gallery.data.MediaFolder
import ru.vovten.gallery.data.MediaFolders
import ru.vovten.gallery.data.PhoneUpload
import ru.vovten.gallery.data.Settings
import ru.vovten.gallery.logic.humanSizeShort as humanSize

/**
 * The sign-out icon: a half-open door and an arrow out — the same sign as the
 * "Sign out" button in the web. We draw it ourselves: there is no
 * material-icons-extended in the project, and adding a dependency for one icon
 * is not allowed (the build runs offline).
 */
@Composable
internal fun LogoutIcon(
    tint: Color,
    mod: Modifier = Modifier.size(22.dp),
) {
    // the parameter is not named size: inside Canvas(size) DrawScope has its own
    // size field, and referring to it is shadowed — the compiler complains at width()
    Canvas(mod) {
        val w = size.width
        val h = size.height
        val sw = w * 0.10f
        // the door: three sides of the frame, the right one open
        drawLine(tint, Offset(w * 0.12f, h * 0.10f), Offset(w * 0.12f, h * 0.90f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.12f, h * 0.10f), Offset(w * 0.48f, h * 0.10f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.12f, h * 0.90f), Offset(w * 0.48f, h * 0.90f), sw, StrokeCap.Round)
        // the arrow out
        drawLine(tint, Offset(w * 0.44f, h * 0.50f), Offset(w * 0.90f, h * 0.50f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.70f, h * 0.29f), Offset(w * 0.90f, h * 0.50f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.70f, h * 0.71f), Offset(w * 0.90f, h * 0.50f), sw, StrokeCap.Round)
    }
}

/** The used-space bar on the server: used / total / free. */
@Composable
internal fun SpaceBar(
    used: Long,
    quota: Long,
) {
    if (quota <= 0L) return
    val frac = (used.toFloat() / quota.toFloat()).coerceIn(0f, 1f)
    val pct = (frac * 100f).toInt()
    val left = (quota - used).coerceAtLeast(0L)
    // We change the colour in advance: right at the border the server will start
    // refusing uploads, and it is better to see it before files rain errors.
    val barColor =
        when {
            frac >= 0.95f -> WebColors.Bad
            frac >= 0.85f -> WebColors.AccentText
            else -> WebColors.Accent
        }
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                t("Место на сервере", "Server space"),
                fontSize = 12.sp,
                color = WebColors.Muted,
            )
            Spacer(Modifier.weight(1f))
            Text(
                humanSize(used) + " " + t("из", "of") + " " + humanSize(quota),
                fontSize = 12.sp,
                color = WebColors.Muted,
            )
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(WebColors.Line),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(frac)
                    .fillMaxHeight()
                    .background(barColor),
            )
        }
        Text(
            t("занято %d%% · свободно ", "%d%% used · ").format(pct) + humanSize(left),
            fontSize = 11.sp,
            color = if (frac >= 0.85f) barColor else WebColors.Muted,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

/**
 * "Uploading photos and videos": a separate tab in the settings.
 *
 * The rules are simple and explicit: the tick turns uploading on, the person picks
 * the folders themselves (the app does not decide for them), the progress shows
 * the current file, its folder and the percentage, and errors are visible as a
 * list and can be copied.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PhoneUploadSection(
    context: Context,
    onEnabled: () -> Unit = {},
) {
    val st by PhoneUpload.status.collectAsState()
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var server by remember { mutableStateOf<Boolean?>(null) }
    var used by remember { mutableStateOf(0L) }
    var quota by remember { mutableStateOf(0L) }
    // The tick is the only switch: on, and the phone quietly hands over the chosen
    // folders; off, and everything stops.
    var syncOn by remember { mutableStateOf(Settings.phoneSyncOn(context)) }
    // The chosen folders live in the screen state: an unsaved choice must be visible
    // at once, not after coming back.
    var dirs by remember { mutableStateOf(Settings.phoneDirs(context)) }
    var folders by remember { mutableStateOf<List<MediaFolder>>(emptyList()) }
    var foldersLoaded by remember { mutableStateOf(false) }
    var showFolders by remember { mutableStateOf(false) }
    var wantEnable by remember { mutableStateOf(false) }
    var launcherError by remember { mutableStateOf("") }
    var showInfo by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }

    fun saveDirs(next: Set<String>) {
        dirs = next
        Settings.setPhoneDirs(context, next)
    }

    fun loadFolders() {
        scope.launch {
            val list =
                withContext(Dispatchers.IO) {
                    runCatching { MediaFolders.list(context) }.getOrElse { emptyList() }
                }
            folders = list
            foldersLoaded = true
        }
    }

    fun hasPerms(): Boolean {
        val list =
            if (Build.VERSION.SDK_INT >= 33) {
                arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
            } else {
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        return list.all {
            ContextCompat.checkSelfPermission(context, it) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        }
    }

    val perms =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions(),
        ) { granted ->
            if (granted.values.any { it }) {
                // Permission granted — we show the folders at once, otherwise it is unclear
                // what to do next.
                loadFolders()
                showFolders = true
                if (wantEnable) {
                    PhoneUpload.enable(context)
                    syncOn = true
                    onEnabled()
                }
            } else if (wantEnable) {
                launcherError =
                    t(
                        "Без доступа к фото выгрузка невозможна",
                        "Upload needs access to your photos",
                    )
            }
            wantEnable = false
        }

    fun askPerms() {
        val list =
            if (Build.VERSION.SDK_INT >= 33) {
                arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
            } else {
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        perms.launch(list)
    }

    fun toggle(on: Boolean) {
        // Any trouble at launch goes to the screen, not into "the app has closed".
        try {
            if (!on) {
                PhoneUpload.disable(context)
                syncOn = false
                return
            }
            if (!hasPerms()) {
                wantEnable = true
                askPerms()
                return
            }
            if (!foldersLoaded) loadFolders()
            PhoneUpload.enable(context)
            syncOn = true
            onEnabled()
            // No folders chosen — we offer to choose right away: otherwise the tick is
            // on while there is nothing to upload, and that looks like a breakdown.
            if (dirs.isEmpty()) showFolders = true
        } catch (e: Exception) {
            CrashLog.save(context, Thread.currentThread(), e)
            launcherError = e.javaClass.simpleName + ": " + (e.message ?: "")
        }
    }

    LaunchedEffect(Unit) {
        val s = PhoneUpload.refreshState(context)
        server = s?.enabled
        used = s?.used ?: 0
        quota = s?.quota ?: 0
        if (hasPerms()) loadFolders()
        // The admin stopped allowing it — we also drop our tick, otherwise it lies.
        // But only when the server said so explicitly: `s == null` means "we did not
        // ask" (network/session), and dropping it because of that is not allowed —
        // otherwise the tick cleared itself after installation and uploads stalled.
        if (s != null && s.enabled == false && Settings.phoneSyncOn(context)) {
            PhoneUpload.disable(context)
            syncOn = false
        } else if (Settings.phoneSyncOn(context)) {
            // The tick is on — the upload runs by itself, and the block shows the
            // schedule right away instead of staying silent until the box is reticked.
            PhoneUpload.schedule(context)
            if (Settings.phoneDirs(context).isNotEmpty() &&
                !PhoneUpload.status.value.running
            ) {
                PhoneUpload.start(context)
            }
        }
    }

    // Three states, not two. Until the server answers it is "checking", and not the
    // block itself: the upload UI must not flash for half a second for those who are
    // not allowed it. A refusal is said in words, not with an empty tab.
    if (server == null) {
        Text(
            t("Проверяю доступ к выгрузке…", "Checking upload access…"),
            color = WebColors.Muted,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 4.dp),
        )
        return
    }
    if (server == false) {
        Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text(
                t(
                    "Выгрузка фото и видео на сервер недоступна",
                    "Uploading photos and videos to the server is not available",
                ),
                color = WebColors.Text,
                fontSize = 14.sp,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                t(
                    "Обратитесь к администратору — он может включить её для вашей учётной записи.",
                    "Ask the administrator — they can enable it for your account.",
                ),
                color = WebColors.Muted,
                fontSize = 12.sp,
            )
        }
        return
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        // The same trick as in the "View" rows: without a minimum 48 dp target the
        // tick shifted to the right and did not align to the left edge.
        CompositionLocalProvider(
            LocalMinimumInteractiveComponentEnforcement provides false,
        ) {
            Checkbox(
                checked = syncOn,
                onCheckedChange = { toggle(it) },
                colors = CheckboxDefaults.colors(checkedColor = WebColors.Accent),
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            t("Выгружать фото и видео на сервер", "Upload photos and videos to the server"),
            fontSize = 14.sp,
            color = WebColors.Text,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { showInfo = true }) {
            Text("ⓘ", fontSize = 18.sp, color = WebColors.Muted)
        }
    }

    // ---------- folders: what exactly goes
    val chosen = folders.filter { dirs.contains(it.path) }
    val chosenCount = chosen.sumOf { it.photos + it.videos }
    val chosenSize = chosen.sumOf { it.size }

    TextButton(
        onClick = {
            if (!hasPerms()) {
                launcherError = ""
                askPerms()
            } else {
                if (!foldersLoaded) loadFolders()
                showFolders = true
            }
        },
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
    ) {
        Text(
            if (dirs.isEmpty()) {
                t("Выбрать каталоги", "Choose folders")
            } else {
                t(
                    "Каталоги: %d · %d файлов · %s",
                    "Folders: %d · %d files · %s",
                ).format(dirs.size, chosenCount, humanSize(chosenSize))
            },
            fontSize = 13.sp,
            color = WebColors.Accent,
        )
    }
    if (dirs.isEmpty()) {
        Text(
            t(
                "Пока не отмечено ни одного каталога — выгружать нечего.",
                "No folders selected yet — nothing to upload.",
            ),
            fontSize = 11.sp,
            color = WebColors.Muted,
        )
    }

    // ---------- progress
    if (st.running) {
        val total = st.total.coerceAtLeast(1)
        LinearProgressIndicator(
            progress = (st.done.toFloat() / total).coerceIn(0f, 1f),
            modifier = Modifier.fillMaxWidth().height(6.dp).padding(top = 4.dp),
            color = WebColors.Accent,
        )
        // The percentage of the current file: one video of half a gigabyte otherwise
        // looks like "stuck", even when everything is going.
        val pct =
            if (st.currentSize > 0) {
                (st.currentPart * 100 / st.currentSize).toInt().coerceIn(0, 100)
            } else {
                0
            }
        Text(
            t("%d из %d · %s", "%d of %d · %s")
                .format(st.done, st.total, st.message.ifBlank { t("Работаю", "Working") }) +
                (if (st.currentSize > 0) " · $pct%" else "") +
                (if (st.skipped > 0) t(" · пропущено %d", " · skipped %d").format(st.skipped) else ""),
            fontSize = 12.sp,
            color = WebColors.Muted,
        )
        if (st.current.isNotBlank()) {
            Text(t("Файл: ", "File: ") + st.current, fontSize = 11.sp, color = WebColors.Muted)
        }
        if (st.from.isNotBlank()) {
            Text(
                t("Каталог: ", "Folder: ") + st.from.trimEnd('/'),
                fontSize = 11.sp,
                color = WebColors.Muted,
            )
        }
        if (st.folder.isNotBlank()) {
            Text(t("Куда: ", "To: ") + st.folder, fontSize = 11.sp, color = WebColors.Muted)
        }
    } else {
        if (st.folder.isNotBlank()) {
            Text(t("Куда: ", "To: ") + st.folder, fontSize = 11.sp, color = WebColors.Muted)
        }
        if (st.message.isNotBlank()) {
            Text(
                st.message,
                fontSize = 12.sp,
                color = if (st.problem) WebColors.Bad else WebColors.Muted,
            )
        }
        if (syncOn && dirs.isNotEmpty() && (st.failed > 0 || (st.total > 0 && st.done < st.total))) {
            TextButton(onClick = {
                launcherError = ""
                PhoneUpload.start(context)
            }) { Text(t("Повторить сейчас", "Retry now"), fontSize = 13.sp) }
        }
        if (launcherError.isNotBlank()) {
            Text(launcherError, fontSize = 11.sp, color = WebColors.Bad)
        }
    }

    // ---------- space on the server
    // Always shown, including during an upload: otherwise it is unclear how much
    // more will fit and whether it is time to free some space.
    SpaceBar(
        used = maxOf(used, st.used),
        quota = if (st.quota > 0) st.quota else quota,
    )

    // ---------- errors: as a list and with copying
    if (st.errors.isNotEmpty()) {
        Spacer(Modifier.height(4.dp))
        Text(
            t("Ошибки (%d):", "Errors (%d):").format(st.errors.size),
            fontSize = 12.sp,
            color = WebColors.Bad,
        )
        st.errors.takeLast(8).forEach { line ->
            Text("• " + line, fontSize = 11.sp, color = WebColors.Bad)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = {
                clipboard.setText(AnnotatedString(st.errors.joinToString("\n")))
                copied = true
            }) {
                Text(
                    if (copied) t("Скопировано", "Copied") else t("Скопировать ошибки", "Copy errors"),
                    fontSize = 12.sp,
                    color = WebColors.Accent,
                )
            }
            if (st.errors.size > 8) {
                Text(
                    t("показаны последние 8 из %d", "showing last 8 of %d").format(st.errors.size),
                    fontSize = 10.sp,
                    color = WebColors.Muted,
                )
            }
        }
    }

    // ---------- choosing folders
    if (showFolders) {
        AlertDialog(
            onDismissRequest = { showFolders = false },
            title = { Text(t("Каталоги телефона", "Phone folders")) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        t(
                            "Отметьте, откуда выгружать. Внутри отмеченного каталога берутся все фото и видео.",
                            "Tick the folders to upload from. Everything inside a ticked folder is taken.",
                        ),
                        fontSize = 12.sp,
                        color = WebColors.Muted,
                    )
                    Spacer(Modifier.height(6.dp))
                    if (!foldersLoaded) {
                        Text(t("Читаю каталоги…", "Reading folders…"), fontSize = 12.sp)
                    } else if (folders.isEmpty()) {
                        Text(
                            t(
                                "Каталогов не видно. Проверьте доступ к фото.",
                                "No folders visible. Check photo access.",
                            ),
                            fontSize = 12.sp,
                            color = WebColors.Bad,
                        )
                    }
                    folders.forEach { f ->
                        val on = dirs.contains(f.path)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier =
                                Modifier.fillMaxWidth().clickable {
                                    saveDirs(if (on) dirs - f.path else dirs + f.path)
                                },
                        ) {
                            Checkbox(
                                checked = on,
                                onCheckedChange = { saveDirs(if (on) dirs - f.path else dirs + f.path) },
                                colors = CheckboxDefaults.colors(checkedColor = WebColors.Accent),
                            )
                            Spacer(Modifier.width(6.dp))
                            Column(Modifier.weight(1f)) {
                                Text(f.path, fontSize = 13.sp, color = WebColors.Text)
                                Text(
                                    t("%d фото · %d видео · %s", "%d photos · %d videos · %s")
                                        .format(f.photos, f.videos, humanSize(f.size)),
                                    fontSize = 11.sp,
                                    color = WebColors.Muted,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row {
                        TextButton(onClick = { saveDirs(folders.map { it.path }.toSet()) }) {
                            Text(t("Отметить все", "Select all"), fontSize = 12.sp)
                        }
                        TextButton(onClick = { saveDirs(emptySet()) }) {
                            Text(t("Снять все", "Clear all"), fontSize = 12.sp)
                        }
                        TextButton(onClick = { loadFolders() }) {
                            Text(t("Обновить", "Refresh"), fontSize = 12.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showFolders = false
                    // Folders were picked with the tick on — let it start at once.
                    if (syncOn && dirs.isNotEmpty()) PhoneUpload.start(context)
                }) { Text(t("Готово", "Done")) }
            },
        )
    }

    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            title = { Text(t("Выгрузка с телефона", "Upload from phone")) },
            text = {
                Column {
                    Text(
                        t(
                            "Пока галочка включена, приложение потихоньку копирует " +
                                "фото и видео из выбранных вами каталогов на сервер — " +
                                "в фоне, небольшими порциями, только по Wi-Fi и когда " +
                                "аккумулятор не на нуле.",
                            "While the box is ticked, the app quietly copies photos and " +
                                "videos from the folders you chose to the server — in the " +
                                "background, in small batches, Wi-Fi only and when the " +
                                "battery is not low.",
                        ),
                        fontSize = 13.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        t(
                            "• Выгружаются только отмеченные каталоги — другие не трогаем.\n" +
                                "• На телефоне ничего не удаляется — файлы только копируются.\n" +
                                "• Как только файл доехал, он появляется в галерее и находится " +
                                "поиском, в том числе смысловым.\n" +
                                "• Вам доступно %1\$s. Нужно больше — попросите администратора.",
                            "• Only ticked folders are uploaded — the rest is untouched.\n" +
                                "• Nothing is deleted from the phone — files are only copied.\n" +
                                "• Once a file arrives it shows up in the gallery and in search, " +
                                "including semantic search.\n" +
                                "• You have %1\$s available. Need more — ask the administrator.",
                        ).format(humanSize(quota)),
                        fontSize = 13.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showInfo = false }) { Text(t("Понятно", "Got it")) }
            },
        )
    }
}

/**
 * The eye for the password field — it repeats the icon from the web sign-in form:
 * a closed eye with lashes when the password is hidden, an open one with a pupil
 * when it is shown. Drawn by hand on a 24×24 grid, so we do not pull in an extra
 * icon library.
 */
@Composable
internal fun EyeIcon(open: Boolean) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.size(22.dp)) {
        val k = size.width / 24f
        val st = Stroke(width = 2f * k, cap = StrokeCap.Round)

        fun o(
            x: Float,
            y: Float,
        ) = Offset(x * k, y * k)
        if (!open) {
            // the eyelid: an arc downwards from (2,8) to (22,8)
            val lid =
                Path().apply {
                    moveTo(2f * k, 8f * k)
                    quadraticBezierTo(12f * k, 19f * k, 22f * k, 8f * k)
                }
            drawPath(lid, tint, style = st)
            // four lashes
            drawLine(tint, o(4f, 14.2f), o(5.7f, 12.2f), strokeWidth = 2f * k, cap = StrokeCap.Round)
            drawLine(tint, o(20f, 14.2f), o(18.3f, 12.2f), strokeWidth = 2f * k, cap = StrokeCap.Round)
            drawLine(tint, o(8.6f, 17f), o(9.3f, 14.2f), strokeWidth = 2f * k, cap = StrokeCap.Round)
            drawLine(tint, o(15.4f, 17f), o(14.7f, 14.2f), strokeWidth = 2f * k, cap = StrokeCap.Round)
        } else {
            // the open eye: two eyelids plus a pupil
            val upper =
                Path().apply {
                    moveTo(2f * k, 12f * k)
                    quadraticBezierTo(12f * k, 2.5f * k, 22f * k, 12f * k)
                }
            val lower =
                Path().apply {
                    moveTo(2f * k, 12f * k)
                    quadraticBezierTo(12f * k, 21.5f * k, 22f * k, 12f * k)
                }
            drawPath(upper, tint, style = st)
            drawPath(lower, tint, style = st)
            drawCircle(tint, radius = 3f * k, center = o(12f, 12f), style = st)
        }
    }
}

/** The connection status line: a green dot — ok, red — an error, a spinner — checking. */
@Composable
internal fun LinkStatus(
    link: LinkState,
    typing: Boolean,
    fresh: Boolean,
    incomplete: Boolean,
) {
    // No address or login — there is nothing to check, and no check can be promised.
    // A grey "I will check in a couple of seconds…" would hang there forever.
    if (incomplete) {
        val msg =
            if (typing) {
                t("Заполни адрес и логин — тогда проверю связь", "Fill in address and login to test the connection")
            } else {
                t("Адрес или логин пустой — проверять нечего", "Address or login is empty — nothing to check")
            }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(WebColors.Muted))
            Spacer(Modifier.width(10.dp))
            Text(msg, color = WebColors.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
        }
        return
    }

    // There is a ready verdict for the current data — we show it, even if the person
    // is still sitting in the field. Otherwise they watch the line turn red without
    // seeing the reason.
    val showResult = fresh && (link is LinkState.Ok || link is LinkState.Fail)
    val color =
        when {
            showResult && link is LinkState.Ok -> WebColors.Ok
            showResult && link is LinkState.Fail -> WebColors.Bad
            else -> WebColors.Muted
        }
    val text =
        when {
            showResult && link is LinkState.Ok -> t("Соединение установлено", "Connected")
            showResult && link is LinkState.Fail -> (link as LinkState.Fail).text
            link is LinkState.Checking -> t("Проверяю…", "Checking…")
            typing -> t("Проверю через пару секунд…", "Will check in a couple of seconds…")
            link is LinkState.Idle -> t("Состояние связи неизвестно", "Connection state unknown")
            else -> t("Данные изменены, проверю…", "Credentials changed, checking…")
        }

    // no panel: the status line is just a label on the common background
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (link is LinkState.Checking && !typing) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 2.dp,
                color = WebColors.Muted,
            )
        } else {
            Box(Modifier.size(9.dp).clip(CircleShape).background(color))
        }
        Spacer(Modifier.width(10.dp))
        Text(text, color = color, fontSize = 13.sp, modifier = Modifier.weight(1f))
    }
}

/** The version from the manifest: BuildConfig is not enabled, but PackageManager is always there. */
internal fun appVersion(context: android.content.Context): String =
    runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull() ?: ""

/** A settings section heading — small, grey, without decorations. */
@Composable
internal fun SectionTitle(
    text: String,
    /** A bit larger: "View" has only two sections, and they got lost. */
    big: Boolean = false,
    /** The "i" circle next to a heading: the explanation opens in a dialog. */
    onInfo: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            fontSize = if (big) 13.5.sp else 12.sp,
            color = if (big) WebColors.Text else WebColors.Muted,
        )
        if (onInfo != null) {
            Spacer(Modifier.width(6.dp))
            InfoMark(onInfo)
        }
    }
}

/**
 * The "i" next to a label — the same grey "ⓘ" as on the "Upload" tab.
 * The accent circle is gone: it read as an action button, and the letter inside
 * was not centred. The touch target is 34 dp — a finger hits it without aiming.
 */
@Composable
internal fun InfoMark(onClick: () -> Unit) {
    Box(
        Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text("ⓘ", fontSize = 18.sp, color = WebColors.Muted)
    }
}

/**
 * A row of toggle buttons (theme, language). Exactly like the chips in the
 * gallery: Panel2 + Line, the active one — AccentSoft + AccentText.
 */
@Composable
internal fun SegmentedRow(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    /** Small font: for when there are four tabs and the labels are long. */
    small: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (key, label) ->
            val active = key == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (active) WebColors.AccentSoft else WebColors.Panel2)
                    .border(
                        1.dp,
                        if (active) WebColors.Accent.copy(alpha = 0.45f) else WebColors.Line,
                        RoundedCornerShape(9.dp),
                    )
                    .clickable { onSelect(key) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    fontSize = if (small) 12.sp else 13.sp,
                    maxLines = 1,
                    color = if (active) WebColors.AccentText else WebColors.Text,
                )
            }
        }
    }
}

/**
 * A short tick: a small box and a label. The whole row is clickable — aiming a
 * finger at an 18-pixel box is pointless.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CheckRow(
    label: String,
    checked: Boolean,
    onChecked: (Boolean) -> Unit,
    /** An explanation for an item: the "i" stands on the right, opposite the row itself. */
    onInfo: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onChecked(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // By default the tick takes a 48 dp target and does not sit at the left edge
        // — we drop the minimum touch size, the row itself provides the target.
        CompositionLocalProvider(
            LocalMinimumInteractiveComponentEnforcement provides false,
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = { onChecked(it) },
                colors = CheckboxDefaults.colors(checkedColor = WebColors.Accent),
            )
        }
        // The tick carries no gap of its own and the label stuck to its frame.
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            fontSize = 14.sp,
            color = WebColors.Text,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (onInfo != null) {
            // The same right edge on every row: the label stretches, the "i" does not.
            InfoMark(onInfo)
        }
    }
}
