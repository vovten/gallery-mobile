package ru.vovten.gallery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.vovten.gallery.data.AlbumLink
import ru.vovten.gallery.data.GalleryRepository
import ru.vovten.gallery.data.VAlbum
import ru.vovten.gallery.logic.albumFolders
import ru.vovten.gallery.logic.fmtNum

/**
 * Choosing an album for the selected files — and creating a new one along the way.
 * There is no separate screen: an album is a label, not a place on disk.
 */
@Composable
internal fun AlbumPickerDialog(
    albums: List<VAlbum>,
    count: Int,
    canShare: Boolean,
    busy: Boolean,
    suggestedTitle: String = "",
    onCreate: (title: String, shared: Boolean) -> Unit,
    onPick: (VAlbum) -> Unit,
    onDismiss: () -> Unit,
) {
    // The default name for "an album from the selection": the place or the query. The
    // person will correct it, but there is no need to invent from scratch.
    var title by remember { mutableStateOf(suggestedTitle) }
    var shared by remember { mutableStateOf(false) }
    val titleFocus = remember { FocusRequester() }
    // "+ New" was opened — the cursor goes into the field at once: there is no point
    // in aiming a finger at an empty field every time. When adding to an existing
    // album we do not raise the keyboard, there one first chooses the album.
    LaunchedEffect(Unit) {
        if (count == 0) {
            delay(180)
            runCatching { titleFocus.requestFocus() }
        }
    }
    // The name must not coincide with an existing one (case-insensitive): two "Рыбки"
    // cannot be told apart on the shelf. The server checks too — in case of a race.
    val dup =
        albums.firstOrNull {
            title.isNotBlank() &&
                (it.title ?: "").trim().equals(title.trim(), ignoreCase = true)
        }
    // The same folders as on the shelf and in the admin section: one long shelf as a
    // single sheet made one scroll at random. Collapsed by default.
    val groups = remember(albums) { albumFolders(albums.map { it.displayName }) }
    var openFolders by rememberSaveable { mutableStateOf(listOf<String>()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (count > 0) {
                    t("В альбом: $count", "To album: $count")
                } else {
                    t("Новый альбом", "New album")
                },
            )
        },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                // The field and "Create" — on top, above the album list. They used to
                // stand under the list, and on a long shelf they had to be looked for by
                // scrolling: the person opened the dialog and did not see where to write.
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(t("Название альбома", "Album title")) },
                    singleLine = true,
                    enabled = !busy,
                    isError = dup != null,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .focusRequester(titleFocus),
                )
                if (dup != null) {
                    Text(
                        t(
                            "Альбом «${dup.displayName}» уже есть — введите другое имя",
                            "Album “${dup.displayName}” already exists — pick another name",
                        ),
                        color = WebColors.Danger,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (canShare) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { shared = !shared }
                            .padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = shared,
                            onCheckedChange = { shared = it },
                            enabled = !busy,
                        )
                        Text(t("Общий для всех", "Shared with everyone"), fontSize = 13.sp)
                    }
                }
                TextButton(
                    onClick = { onCreate(title, shared) },
                    enabled = title.isNotBlank() && dup == null && !busy,
                ) {
                    Text(
                        if (count > 0) {
                            t("Создать и добавить", "Create and add")
                        } else {
                            t("Создать", "Create")
                        },
                    )
                }

                // The list of existing albums — below: it is needed only when the files
                // are added to a ready-made album.
                if (count > 0) {
                    Spacer(Modifier.height(6.dp))
                    HorizontalDivider(color = WebColors.Line)
                    Spacer(Modifier.height(8.dp))
                    val one: @Composable (VAlbum, Boolean) -> Unit = { a, nested ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = if (nested) 14.dp else 0.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = a.canEdit && count > 0 && !busy) { onPick(a) }
                                .padding(vertical = 9.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(if (a.shared) "📚" else "🖼", fontSize = 13.sp)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                a.displayName,
                                color = if (a.canEdit) WebColors.Text else WebColors.Muted,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (a.count > 0) {
                                Text(fmtNum(a.count), color = WebColors.Muted, fontSize = 12.sp)
                            }
                        }
                    }
                    groups.forEach { g ->
                        if (g.key.isNotEmpty() && g.indexes.size > 1) {
                            val open = g.key in openFolders
                            AlbumFolderHeader(
                                title = g.key,
                                count = g.indexes.size,
                                open = open,
                                hasActive = false,
                            ) {
                                openFolders =
                                    if (open) {
                                        openFolders - g.key
                                    } else {
                                        openFolders + g.key
                                    }
                            }
                            if (open) g.indexes.forEach { i -> one(albums[i], true) }
                        } else {
                            one(albums[g.indexes[0]], false)
                        }
                    }
                    if (albums.isEmpty()) {
                        Text(
                            t("Альбомов пока нет", "No albums yet"),
                            color = WebColors.Muted,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(vertical = 6.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text(t("Закрыть", "Close")) }
        },
    )
}

/**
 * The settings of one's own album. So far there is one knob — "visible to
 * everyone": by default an album is personal, and the person decides whether to show
 * it to the others. The tick is the action itself, there is no separate "Save" button.
 */
@Composable
internal fun AlbumSettingsDialog(
    album: VAlbum,
    onHide: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onRename: suspend (String) -> String?,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    // The name saves itself, like the other settings: 900 ms after the end of typing.
    // There is no "Save" button — it is needed by actions, not by properties.
    var name by rememberSaveable(album.id) { mutableStateOf(album.displayName) }
    var hint by remember { mutableStateOf("") }
    var hintBad by remember { mutableStateOf(false) }
    // The explanation for the tick is hidden under "i": a paragraph of text under the
    // switch pushed the buttons away, while it is needed once.
    var showNote by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // The guest link — a separate dialog: it does not fit into the settings card, while
    // the list of links grows downwards and must scroll.
    var showGuest by remember { mutableStateOf(false) }
    var showHideNote by remember { mutableStateOf(false) }
    var showGuestNote by remember { mutableStateOf(false) }

    // The name goes to the server by one function: both on the pause and immediately on
    // losing focus. The dialog could be closed before the pause ended — the edit was lost.
    suspend fun pushName() {
        val text = name.trim()
        if (busy || text.isEmpty() || text == album.displayName) return
        busy = true
        hint = t("Сохраняю…", "Saving…")
        hintBad = false
        val err = onRename(text)
        busy = false
        if (err == null) {
            hint = t("Сохранено", "Saved")
        } else {
            hint = err
            hintBad = true
        }
    }

    LaunchedEffect(name) {
        val text = name.trim()
        if (text.isEmpty() || text == album.displayName) {
            hint = ""
            hintBad = false
            return@LaunchedEffect
        }
        delay(900)
        pushName()
    }
    // Android shows a second window over the first, but returning from it to the
    // settings will no longer work — so we show exactly one.
    if (showGuest) {
        AlbumLinkDialog(album = album, onClose = { showGuest = false })
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Настройки альбома", "Album settings"), fontSize = 16.sp, color = WebColors.Text) },
        text = {
            // The "Saving…" plate lives in the common layer over the screen, but a dialog
            // is a separate window, so we draw the pill here as well, in the centre.
            Box {
                if (Saving.visible) {
                    Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) {
                        SavingPill()
                    }
                }
                Column {
                    // A stranger's album cannot be renamed or shared — in its settings exactly
                    // one action remains: hide it at home.
                    if (album.canEdit) {
                        Text(t("Название", "Name"), color = WebColors.Muted, fontSize = 11.sp)
                        Spacer(Modifier.height(4.dp))
                        BasicTextField(
                            value = name,
                            onValueChange = { name = it.take(60) },
                            singleLine = true,
                            textStyle = TextStyle(color = WebColors.Text, fontSize = 14.sp),
                            cursorBrush = SolidColor(WebColors.Accent),
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(WebColors.Panel2)
                                    .border(1.dp, WebColors.Line, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp)
                                    // Left the field — we save at once, without waiting for the pause: the
                                    // dialog is closed faster than 900 ms pass.
                                    .onFocusChanged { if (!it.hasFocus) scope.launch { pushName() } },
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.CenterStart) { inner() }
                            },
                        )
                        if (hint.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                hint,
                                color = if (hintBad) WebColors.Bad else WebColors.Muted,
                                fontSize = 11.5.sp,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onToggle(!album.visibleAll) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = album.visibleAll,
                                onCheckedChange = { onToggle(it) },
                                // a little smaller than the standard: the tick is not the main
                                // element here, and the row is tall without it
                                modifier = Modifier.size(18.dp),
                            )
                            // a little square right against the text read as one stuck-together
                            // row — we keep a gap
                            Spacer(Modifier.width(10.dp))
                            Text(
                                t("Доступен всем", "Visible to all"),
                                color = WebColors.Text,
                                fontSize = 14.sp,
                                modifier = Modifier.weight(1f),
                            )
                            // A grey fill on a dark panel merged with the background. Now the
                            // circle is accented: a blue outline, a bluish backing and a light
                            // letter — one can see that it is a button.
                            Box(
                                Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(
                                        WebColors.Accent.copy(alpha = if (showNote) 0.34f else 0.16f),
                                    )
                                    .border(1.dp, WebColors.Accent.copy(alpha = 0.65f), CircleShape)
                                    .clickable { showNote = !showNote },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "i",
                                    color = WebColors.Text,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        if (showNote) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                t(
                                    "Пока галочки нет, альбом видите только вы. С галочкой он " +
                                        "появится в полке альбомов у остальных, и они смогут " +
                                        "смотреть файлы. Менять состав по-прежнему сможете только вы.",
                                    "Without the check the album is yours only. With it, everyone " +
                                        "sees the album in their list and can view the files. " +
                                        "Only you can change what is inside.",
                                ),
                                color = WebColors.Muted,
                                fontSize = 12.sp,
                            )
                        }
                    }
                    if (album.canHide) {
                        Spacer(Modifier.height(10.dp))
                        // The "›" arrow promised a transition to another screen, while the
                        // row simply hides the album. The explanation moved under "i": a
                        // paragraph under the row pushed "Done" and "Delete" away.
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                t("Скрыть из моих подборок", "Hide from my albums"),
                                color = WebColors.Accent,
                                fontSize = 14.sp,
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onHide() }
                                        .padding(vertical = 6.dp),
                            )
                            InfoDot(on = showHideNote) { showHideNote = !showHideNote }
                        }
                        if (showHideNote) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                t(
                                    "Альбом исчезнет из списка у вас, у владельца " +
                                        "останется. Вернуть его можно в настройках → " +
                                        "«Просмотр».",
                                    "The album disappears from your list but stays " +
                                        "with its owner. You can bring it back in " +
                                        "settings → “View”.",
                                ),
                                color = WebColors.Muted,
                                fontSize = 11.5.sp,
                            )
                        }
                    }
                    // The link is needed for a private album too: that is exactly what is
                    // sent to a guest. So the row stands apart from the "Available to everyone" tick.
                    if (album.canEdit) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                t("Ссылка для гостей", "Guest link"),
                                color = WebColors.Accent,
                                fontSize = 14.sp,
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { showGuest = true }
                                        .padding(vertical = 6.dp),
                            )
                            InfoDot(on = showGuestNote) { showGuestNote = !showGuestNote }
                        }
                        if (showGuestNote) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                t(
                                    "Открывается без входа и пароля от галереи. Гость " +
                                        "увидит только этот альбом. Ссылку можно закрыть " +
                                        "паролем, ограничить сроком и разрешить загрузку.",
                                    "Opens without signing in. The guest sees only this " +
                                        "album. You can add a password, set an expiry " +
                                        "and allow uploads.",
                                ),
                                color = WebColors.Muted,
                                fontSize = 11.5.sp,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(t("Готово", "Done")) }
        },
        dismissButton = {
            // Deletion is rare and irreversible, hence in the settings rather than in
            // the row of the list: there a finger easily hits the bin.
            if (album.canEdit) {
                TextButton(onClick = onDelete) {
                    Text(t("Удалить", "Delete"), color = WebColors.Bad)
                }
            }
        },
    )
}

/**
 * A guest link to an album. The guest opens the address in a browser and sees only
 * this album: without signing in to the gallery, without a password for their account.
 * The link lives as a row in the database — "Revoke" deletes the row and the link is
 * dead at once.
 */
@Composable
internal fun AlbumLinkDialog(
    album: VAlbum,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val repo = remember { GalleryRepository(context) }
    val scope = rememberCoroutineScope()

    var links by remember { mutableStateOf<List<AlbumLink>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var days by rememberSaveable(album.id) { mutableStateOf(7) }
    var pwd by rememberSaveable(album.id) { mutableStateOf("") }
    var allowUp by rememberSaveable(album.id) { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf("") }
    var hintBad by remember { mutableStateOf(false) }
    // which token is being revoked right now — so as to block only its button
    var killing by remember { mutableStateOf("") }

    suspend fun reload() {
        val (list, err) = repo.albumLinks(album.id)
        links = list
        loading = false
        if (err != null) {
            hint = err
            hintBad = true
        }
    }
    LaunchedEffect(album.id) { reload() }

    // "7 more days" / "permanent" / "expired" — like in the web
    fun daysText(expires: Double?): String {
        if (expires == null || expires <= 0.0) return t("бессрочно", "no expiry")
        val left = expires - System.currentTimeMillis() / 1000.0
        if (left <= 0) return t("истекла", "expired")
        val d = Math.round(left / 86400.0).toInt()
        if (d < 1) return t("меньше суток", "less than a day")
        if (d == 1) return t("ещё сутки", "1 day left")
        return t("ещё $d дн.", "$d days left")
    }

    fun copy(text: String) {
        val cm =
            context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText(t("Ссылка", "Link"), text))
        hint = t("Ссылка скопирована", "Link copied")
        hintBad = false
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(t("Ссылка для гостей", "Guest link"), fontSize = 16.sp, color = WebColors.Text) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(
                    t(
                        "Гость откроет ссылку в браузере и увидит только этот альбом. " +
                            "Вход в галерею не нужен.",
                        "The guest opens the link in a browser and sees only this album. " +
                            "No sign-in needed.",
                    ),
                    color = WebColors.Muted,
                    fontSize = 11.5.sp,
                )

                Spacer(Modifier.height(10.dp))
                Text(t("Срок", "Expiry"), color = WebColors.Muted, fontSize = 11.sp)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // 0 = permanent: the server understands both null and zero
                    listOf(7, 30, 90, 0).forEach { d ->
                        val on = days == d
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (on) WebColors.Accent.copy(alpha = 0.26f) else WebColors.Panel2,
                                )
                                .border(
                                    1.dp,
                                    if (on) WebColors.Accent.copy(alpha = 0.7f) else WebColors.Line,
                                    RoundedCornerShape(8.dp),
                                )
                                .clickable { days = d }
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                        ) {
                            Text(
                                if (d == 0) {
                                    t("Бессрочно", "Never")
                                } else {
                                    t("$d дн.", "$d d.")
                                },
                                color = if (on) WebColors.Text else WebColors.Muted,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(t("Пароль (необязательно)", "Password (optional)"), color = WebColors.Muted, fontSize = 11.sp)
                Spacer(Modifier.height(4.dp))
                BasicTextField(
                    value = pwd,
                    onValueChange = { pwd = it.take(40) },
                    singleLine = true,
                    textStyle = TextStyle(color = WebColors.Text, fontSize = 14.sp),
                    cursorBrush = SolidColor(WebColors.Accent),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(WebColors.Panel2)
                            .border(1.dp, WebColors.Line, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp),
                    decorationBox = { inner -> Box(contentAlignment = Alignment.CenterStart) { inner() } },
                )

                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { allowUp = !allowUp }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = allowUp,
                        onCheckedChange = { allowUp = it },
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        t("Разрешить загрузку", "Allow uploads"),
                        color = WebColors.Text,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = {
                        if (busy) return@TextButton
                        busy = true
                        hint = t("Создаю…", "Creating…")
                        hintBad = false
                        scope.launch {
                            val (link, err) =
                                repo.createAlbumLink(
                                    album.id,
                                    days,
                                    pwd.trim().ifBlank { null },
                                    allowUp,
                                )
                            busy = false
                            if (link == null) {
                                hint = err ?: t("Не получилось", "Failed")
                                hintBad = true
                            } else {
                                pwd = ""
                                // straight into the clipboard: the link is sent to someone at once
                                copy(link.url)
                                reload()
                            }
                        }
                    },
                    enabled = !busy,
                ) {
                    Text(t("Создать ссылку", "Create link"), color = WebColors.Accent, fontSize = 14.sp)
                }

                if (hint.isNotEmpty()) {
                    Text(
                        hint,
                        color = if (hintBad) WebColors.Bad else WebColors.Muted,
                        fontSize = 11.5.sp,
                    )
                }

                Spacer(Modifier.height(6.dp))
                HorizontalDivider(color = WebColors.Line)
                Spacer(Modifier.height(6.dp))

                if (loading) {
                    Text(t("Загрузка…", "Loading…"), color = WebColors.Muted, fontSize = 12.sp)
                } else if (links.isEmpty()) {
                    Text(t("Ссылок пока нет", "No links yet"), color = WebColors.Muted, fontSize = 12.sp)
                } else {
                    links.forEach { link ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Text(
                                link.url,
                                color = WebColors.Accent,
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val bits = mutableListOf(daysText(link.expires))
                            if (link.password) bits.add(t("с паролем", "password"))
                            bits.add(
                                if (link.upload) {
                                    t("можно загружать", "upload on")
                                } else {
                                    t("только просмотр", "view only")
                                },
                            )
                            if (link.views > 0) bits.add(t("открыли ${link.views}", "${link.views} views"))
                            if (link.uploads > 0) bits.add(t("загружено ${link.uploads}", "${link.uploads} files"))
                            Text(
                                bits.joinToString(" · "),
                                color = WebColors.Muted,
                                fontSize = 11.sp,
                            )
                            Row {
                                TextButton(onClick = { copy(link.url) }) {
                                    Text(t("Копировать", "Copy"), color = WebColors.Accent, fontSize = 12.5.sp)
                                }
                                TextButton(
                                    onClick = {
                                        if (killing.isNotEmpty()) return@TextButton
                                        killing = link.token
                                        scope.launch {
                                            val err = repo.revokeAlbumLink(link.token)
                                            killing = ""
                                            if (err == null) {
                                                hint = t("Ссылка отозвана", "Link revoked")
                                                hintBad = false
                                                reload()
                                            } else {
                                                hint = err
                                                hintBad = true
                                            }
                                        }
                                    },
                                    enabled = killing != link.token,
                                ) {
                                    Text(t("Отозвать", "Revoke"), color = WebColors.Bad, fontSize = 12.5.sp)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onClose) { Text(t("Закрыть", "Close")) }
        },
    )
}
