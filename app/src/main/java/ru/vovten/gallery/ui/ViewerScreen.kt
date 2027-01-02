package ru.vovten.gallery.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import ru.vovten.gallery.data.Photo
import ru.vovten.gallery.data.PhotoNote

/**
 * Full-screen viewing: a finger swipe left/right switches photos
 * (HorizontalPager), a pinch zooms 1..5x. In the header — a counter, "Delete"
 * (admin only) and "Share", at the bottom — the caption of the frame.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ViewerScreen(
    photos: List<Photo>,
    start: Photo,
    onClose: () -> Unit,
    onEndReached: () -> Unit = {},
    onShare: (Photo) -> Unit = {},
    /** Whether to show the bin. The server checks the rights itself, but an ordinary eye has nothing to see. */
    canDelete: Boolean = false,
    /** The "hide from everyone" eye: the right is granted by a tick in the account. */
    canHide: Boolean = false,
    /** The pencil for editing the date — admin only: this is not about media but metadata. */
    canEditDate: Boolean = false,
    /** The delete request itself: null — success, otherwise an error text. */
    onDelete: suspend (Photo) -> String? = { null },
    /** The photo is deleted — it must be removed from the feed and we must decide what to show next. */
    onDeleted: (Photo) -> Unit = {},
    /** The heart: toggle the favourite. Returns the new state or null. */
    onToggleFav: suspend (Photo) -> Boolean? = { null },
    /** "Similar": a collection of neighbours of this frame, computed by meaning. */
    onSimilar: (Photo) -> Unit = {},
    /** Notes on the file: the server returns the full list (shared by the family). */
    onNotes: suspend (Photo) -> List<PhotoNote> = { emptyList() },
    /**
     * Write a note: text — a new one or an edit of one's own, note — whose we edit,
     * delete — remove it. Returns the new list, or null when it did not work.
     */
    onSaveNote: suspend (Photo, String?, Long?, Boolean) -> List<PhotoNote>? =
        { _, _, _, _ -> null },
    /** The eye: hide the file from everyone or bring it back. null — success, otherwise an error text. */
    onToggleHidden: suspend (Photo) -> String? = { null },
    /** A tap on the folder line: show this folder in the feed (the main screen). */
    onOpenFolder: (String) -> Unit = {},
    /** Whether to show the "📁 folder" line. "Albums only" has no folders — we drop the line. */
    showFolder: Boolean = true,
    /** A tap on the date: move the feed to this year and month of the file. */
    onOpenDate: (Int, Int) -> Unit = { _, _ -> },
    /** A tap on the shooting place: search the feed for everything shot in this city. */
    onOpenPlace: (String) -> Unit = {},
    /** The phone could not play the video — we ask the server to transcode it. */
    onVideoFix: (Long) -> Unit = {},
    /** State of the light copy, polled while the viewer waits for it. */
    onVideoFixState: suspend (Long) -> String = { "none" },
    /**
     * Editing the date by hand (admin only): (photo, "YYYY-MM-DDTHH:MM" or null, reset).
     * null — success, otherwise an error text for the dialog.
     */
    onSetDate: suspend (Photo, String?, Boolean) -> String? = { _, _, _ -> null },
) {
    // if the list is empty for some reason — we still show the photo itself instead of closing
    val list = photos.ifEmpty { listOf(start) }

    val startIndex = list.indexOfFirst { it.id == start.id }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = startIndex) { list.size }
    var showInfo by remember { mutableStateOf(true) }

    // deletion: confirmation, request state and error text — right in the dialog
    val scope = rememberCoroutineScope()
    var confirmTarget by remember { mutableStateOf<Photo?>(null) }
    var deleteBusy by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }

    // notes: a card over the frame, the list is fetched on opening
    var noteTarget by remember { mutableStateOf<Photo?>(null) }
    var notes by remember { mutableStateOf(listOf<PhotoNote>()) }
    var noteText by remember { mutableStateOf("") }
    var noteBusy by remember { mutableStateOf(false) }
    var noteError by remember { mutableStateOf<String?>(null) }
    // the counter on the button: how many notes the current file has (null — we do not know yet)
    var noteCounts by remember { mutableStateOf(mapOf<Long, Int>()) }

    // date editing: a dialog with a "YYYY-MM-DD HH:MM" field (admin only)
    var dateTarget by remember { mutableStateOf<Photo?>(null) }
    var dateText by remember { mutableStateOf("") }
    var dateBusy by remember { mutableStateOf(false) }
    var dateError by remember { mutableStateOf<String?>(null) }

    BackHandler { onClose() }

    // loading the next page when we reach the end
    LaunchedEffect(pager.currentPage, list.size) {
        if (pager.currentPage >= list.size - 3) onEndReached()
    }

    val current = list.getOrNull(pager.currentPage) ?: start
    // The rights add up: a tick in the account gives them for everything, while the
    // person removes their own folder themselves — the server allows that to everyone.
    val canDeleteNow = canDelete || current.canDelete
    val canHideNow = canHide || current.canHide
    val pageScope = rememberCoroutineScope()
    val context = LocalContext.current

    // We fetch the note counter for every shown frame: it is small, but without it
    // the button is indistinguishable from "there is nothing here". A network error
    // is silently counted as zero.
    LaunchedEffect(current.id) {
        if (!noteCounts.containsKey(current.id)) {
            val list = onNotes(current)
            noteCounts = noteCounts + (current.id to list.size)
        }
    }

    // a video is playing → the screen is "clean": only the progress bar, no captions,
    // no header. Like on YouTube: a tap on the picture pauses — and everything returns.
    var videoPlaying by remember { mutableStateOf(false) }
    LaunchedEffect(pager.currentPage) { videoPlaying = false }

    // A plain Box: the frame height is not needed here — the file name sits on the
    // bottom strip by itself.
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            // we swallow taps on the black field so they do not go through to the grid under the viewer
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
            val item = list[page]
            if (item.isVideo) {
                VideoPage(
                    photo = item,
                    active = page == pager.currentPage,
                    onSwipe = { dir ->
                        val next = (pager.currentPage + dir).coerceIn(0, list.lastIndex)
                        if (next != pager.currentPage) {
                            pageScope.launch { pager.animateScrollToPage(next) }
                        }
                    },
                    onTap = { showInfo = !showInfo },
                    onPlayState = { videoPlaying = it },
                    onBroken = { onVideoFix(item.id) },
                    onFixState = onVideoFixState,
                    // the buttons at the bottom live while the video is paused — we raise the bar above them
                    bottomPad = if (videoPlaying) 8.dp else 66.dp,
                )
            } else {
                ZoomableImage(
                    photo = item,
                    onTap = { showInfo = !showInfo },
                )
            }
        }

        // ---------- metadata on top: the title, the album, the parameters, similarity
        if (showInfo && !videoPlaying) {
            // The metadata strip always takes taps for itself. Otherwise a click on the
            // caption, the date or the path fell through to the picture under it and hid
            // the whole header — and on a video also paused the clip.
            val swallowTaps = Modifier.pointerInput("meta") { detectTapGestures { } }
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .then(swallowTaps)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.85f),
                                    Color.Black.copy(alpha = 0.45f),
                                    Color.Transparent,
                                ),
                            ),
                        )
                        // We leave room on the right for the admin buttons: they now live
                        // separately in the corner and do not eat the line from the file name.
                        .padding(
                            start = 16.dp,
                            end = if (canDeleteNow || canHideNow) 88.dp else 16.dp,
                            top = 10.dp,
                            bottom = 22.dp,
                        ),
            ) {
                // The folder on its own line: the path is long, it does not fit into the
                // shared list. A tap on it = "show me this folder": we go to the main screen
                // with the filter.
                val folderPath =
                    remember(current.id) {
                        val raw = current.path ?: ""
                        if (raw.contains('/')) raw.substringBeforeLast('/') else ""
                    }
                // The shooting place above the folder: first "where", then "in which
                // folder". The city is clickable (a tap = search by it), bare coordinates
                // are not.
                current.placeText?.let { label ->
                    val canSearch = current.placeSearchable
                    Spacer(Modifier.height(1.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(enabled = canSearch) {
                                    if (canSearch) onOpenPlace(label)
                                }
                                .padding(vertical = 1.dp, horizontal = 2.dp),
                    ) {
                        Text(
                            "📍",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.6f),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            label,
                            color =
                                Color.White.copy(
                                    alpha = if (canSearch) 0.9f else 0.72f,
                                ),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (canSearch) {
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "›",
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 16.sp,
                            )
                        }
                    }
                }
                if (showFolder) {
                    current.album?.let { label ->
                        Spacer(Modifier.height(1.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier =
                                Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(enabled = folderPath.isNotEmpty()) {
                                        if (folderPath.isNotEmpty()) onOpenFolder(folderPath)
                                    }
                                    .padding(vertical = 1.dp, horizontal = 2.dp),
                        ) {
                            Text(
                                "📁",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.6f),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                label,
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (folderPath.isNotEmpty()) {
                                // the chevron is the only hint that the line is clickable
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    "›",
                                    color = Color.White.copy(alpha = 0.55f),
                                    fontSize = 16.sp,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(1.dp))
                // The file name between the folder and the metadata: one can see what the
                // file is, while "where it lies" is still above.
                Text(
                    current.displayTitle,
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .combinedClickable(
                                onClick = {},
                                onLongClick = {
                                    val cm =
                                        context.getSystemService(
                                            android.content.Context.CLIPBOARD_SERVICE,
                                        ) as android.content.ClipboardManager
                                    cm.setPrimaryClip(
                                        android.content.ClipData.newPlainText(
                                            "gallery-file",
                                            current.displayTitle,
                                        ),
                                    )
                                    Notice.say(t("Скопировано в буфер", "Copied to clipboard"))
                                },
                            )
                            .padding(vertical = 1.dp, horizontal = 2.dp),
                )
                // The date is the same kind of link as the folder line below: a tap moves
                // the feed to this year and month. We take the year/month from the file's
                // "2026-11-29T20:20:40+00:00" → (2026, 11).
                val dateYm =
                    remember(current.id) {
                        val parts = (current.date ?: "").substringBefore('T').split('-')
                        if (parts.size == 3) {
                            val y = parts[0].toIntOrNull()
                            val m = parts[1].toIntOrNull()
                            if (y != null && m != null && m in 1..12) y to m else null
                        } else {
                            null
                        }
                    }
                // We do not put the duration here: for a video it is already visible at
                // the bottom, on the progress bar ("0:07 / 0:32").
                val meta =
                    buildList {
                        current.pixels?.let { add(it) }
                        current.sizeText?.let { add(it) }
                    }
                if (current.dateLong != null || meta.isNotEmpty()) {
                    Spacer(Modifier.height(1.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        current.dateLong?.let { label ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier =
                                    Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(enabled = dateYm != null) {
                                            dateYm?.let { (y, m) -> onOpenDate(y, m) }
                                        }
                                        .padding(vertical = 1.dp, horizontal = 2.dp),
                            ) {
                                Text(
                                    label,
                                    color =
                                        Color.White.copy(
                                            alpha = if (dateYm != null) 0.85f else 0.72f,
                                        ),
                                    fontSize = 13.sp,
                                )
                                if (dateYm != null) {
                                    // the chevron — the same clickability hint as for the folder
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        "›",
                                        color = Color.White.copy(alpha = 0.55f),
                                        fontSize = 15.sp,
                                    )
                                }
                            }
                        }
                        // The pencil — admin only and as a separate tap: otherwise it would
                        // open the jump by date instead of the edit.
                        if (canEditDate && current.dateLong != null) {
                            Spacer(Modifier.width(10.dp))
                            Icon(
                                Icons.Filled.Edit,
                                contentDescription = t("Изменить дату", "Edit date"),
                                tint = Color.White.copy(alpha = 0.75f),
                                modifier =
                                    Modifier
                                        .size(18.dp)
                                        .pointerInput(current.id) {
                                            detectTapGestures(onTap = {
                                                dateText = dateInputOf(current.ts)
                                                dateError = null
                                                dateTarget = current
                                            })
                                        },
                            )
                        }
                        if (meta.isNotEmpty()) {
                            // One line without wrapping: otherwise "Mb" moved to the
                            // second line, the line got taller, and the whole metadata
                            // block twitched upwards (defect of 29.12).
                            Text(
                                (if (current.dateLong != null) " · " else "") +
                                    meta.joinToString(" · "),
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }
                }
                current.score?.takeIf { it > 0 }?.let {
                    Spacer(Modifier.height(1.dp))
                    Text(
                        t("Похожесть: ", "Similarity: ") + "${Math.round(it)}%",
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 13.sp,
                    )
                }
            }

            // The admin buttons as a separate layer in the top right corner: the header
            // lines keep their space for the city and the folder, which then sit close
            // together.
            if (canHideNow || canDeleteNow) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 10.dp, end = 16.dp)
                            .then(swallowTaps),
                ) {
                    // the eye: crossed out — the file is hidden from everyone but the admin.
                    // The right is personal: an ordinary person may not have it.
                    val hideBusy = remember(current.id) { mutableStateOf(false) }
                    if (canHideNow) {
                        HiddenEyeIcon(
                            hidden = current.hidden,
                            modifier =
                                Modifier
                                    .size(24.dp)
                                    .pointerInput(current.id, hideBusy.value) {
                                        detectTapGestures(onTap = {
                                            if (hideBusy.value) return@detectTapGestures
                                            hideBusy.value = true
                                            scope.launch {
                                                val err = onToggleHidden(current)
                                                hideBusy.value = false
                                                Notice.say(
                                                    err ?: if (!current.hidden) {
                                                        t(
                                                            "Файл скрыт — виден только вам",
                                                            "Hidden — only you can see it",
                                                        )
                                                    } else {
                                                        t(
                                                            "Файл снова виден всем",
                                                            "Visible to everyone again",
                                                        )
                                                    },
                                                )
                                            }
                                        })
                                    },
                        )
                    }
                    if (canHideNow && canDeleteNow) Spacer(Modifier.width(16.dp))
                    if (canDeleteNow) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = t("Удалить", "Delete"),
                            tint = WebColors.Danger,
                            modifier =
                                Modifier
                                    .size(24.dp)
                                    .pointerInput(current.id) {
                                        detectTapGestures(onTap = {
                                            deleteError = null
                                            confirmTarget = current
                                        })
                                    },
                        )
                    }
                }
            }
        }

        // ---------- editing the shot date (admin only)
        val datePhoto = dateTarget
        if (datePhoto != null) {
            AlertDialog(
                onDismissRequest = {
                    if (!dateBusy) {
                        dateTarget = null
                        dateError = null
                    }
                },
                containerColor = WebColors.Sheet,
                title = {
                    Text(
                        t("Дата съёмки", "Capture date"),
                        color = Color.White,
                        fontSize = 18.sp,
                    )
                },
                text = {
                    Column {
                        Text(
                            datePhoto.displayTitle,
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 14.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = dateText,
                            onValueChange = { dateText = it },
                            singleLine = true,
                            enabled = !dateBusy,
                            label = {
                                Text(t("Дата и время", "Date and time"), fontSize = 13.sp)
                            },
                            placeholder = {
                                Text("2024-12-24 19:03", fontSize = 14.sp)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            t(
                                "Файл не меняется — правится запись в базе, и скан её не перезапишет.",
                                "The file is untouched — only the database record changes, and rescanning keeps it.",
                            ),
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 12.sp,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            t("Вернуть дату из файла", "Restore the file's date"),
                            color = WebColors.Link,
                            fontSize = 13.sp,
                            modifier =
                                Modifier.clickable(enabled = !dateBusy) {
                                    dateBusy = true
                                    dateError = null
                                    scope.launch {
                                        val err = onSetDate(datePhoto, null, true)
                                        dateBusy = false
                                        if (err == null) {
                                            dateTarget = null
                                            Notice.say(
                                                t("Дата взята из файла", "Date restored from the file"),
                                            )
                                        } else {
                                            dateError = err
                                        }
                                    }
                                },
                        )
                        dateError?.let {
                            Spacer(Modifier.height(8.dp))
                            Text(it, color = WebColors.Danger, fontSize = 13.sp)
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = !dateBusy,
                        onClick = {
                            val clean = normalizeDateInput(dateText)
                            if (clean == null) {
                                dateError =
                                    t(
                                        "Нужны дата и время: ГГГГ-ММ-ДД ЧЧ:ММ",
                                        "Date and time required: YYYY-MM-DD HH:MM",
                                    )
                                return@TextButton
                            }
                            dateBusy = true
                            dateError = null
                            scope.launch {
                                val err = onSetDate(datePhoto, clean, false)
                                dateBusy = false
                                if (err == null) {
                                    dateTarget = null
                                    Notice.say(t("Дата сохранена", "Date saved"))
                                } else {
                                    dateError = err
                                }
                            }
                        },
                    ) {
                        Text(
                            if (dateBusy) {
                                t("Сохраняем…", "Saving…")
                            } else {
                                t("Сохранить", "Save")
                            },
                        )
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !dateBusy,
                        onClick = {
                            dateTarget = null
                            dateError = null
                        },
                    ) { Text(t("Отмена", "Cancel")) }
                },
            )
        }

        // ---------- delete confirmation (admin only)
        val target = confirmTarget
        if (target != null) {
            AlertDialog(
                onDismissRequest = {
                    if (!deleteBusy) {
                        confirmTarget = null
                        deleteError = null
                    }
                },
                containerColor = WebColors.Sheet,
                title = {
                    Text(
                        if (target.isVideo) {
                            t("Удалить видео?", "Delete video?")
                        } else {
                            t("Удалить фотографию?", "Delete photo?")
                        },
                        color = Color.White,
                        fontSize = 18.sp,
                    )
                },
                text = {
                    Column {
                        Text(
                            target.displayTitle,
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 15.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            t(
                                "Файл уедет в корзину на сервере — оттуда его ещё можно вернуть.",
                                "The file goes to the server trash — it can still be restored from there.",
                            ),
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 13.sp,
                        )
                        // the same hint as in the web: TerraSync will delete the file on the phone too
                        if (target.path?.contains("/sync/", ignoreCase = true) == true) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                t(
                                    "Файл лежит в папке синхронизации — с телефона он тоже исчезнет",
                                    "The file is in a sync folder — it will disappear from the phone too",
                                ),
                                color = WebColors.Warn,
                                fontSize = 13.sp,
                            )
                        }
                        deleteError?.let {
                            Spacer(Modifier.height(8.dp))
                            Text(it, color = WebColors.Danger, fontSize = 13.sp)
                        }
                        if (deleteBusy) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                t("Удаляю…", "Deleting…"),
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 13.sp,
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = !deleteBusy,
                        onClick = {
                            scope.launch {
                                deleteBusy = true
                                deleteError = null
                                val err = onDelete(target)
                                deleteBusy = false
                                if (err == null) {
                                    confirmTarget = null
                                    onDeleted(target)
                                } else {
                                    deleteError = err
                                }
                            }
                        },
                    ) {
                        Text(
                            t("Удалить", "Delete"),
                            color = if (deleteBusy) Color.White.copy(alpha = 0.4f) else WebColors.Danger,
                        )
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !deleteBusy,
                        onClick = {
                            confirmTarget = null
                            deleteError = null
                        },
                    ) {
                        Text(t("Отмена", "Cancel"), color = Color.White.copy(alpha = 0.8f))
                    }
                },
            )
        }

        // ---------- notes on the file: the list, the input field, deleting one's own
        val notePhoto = noteTarget
        if (notePhoto != null) {
            AlertDialog(
                onDismissRequest = {
                    if (!noteBusy) {
                        noteTarget = null
                        noteError = null
                    }
                },
                containerColor = WebColors.Sheet,
                title = {
                    Text(t("Заметки", "Notes"), color = Color.White, fontSize = 18.sp)
                },
                text = {
                    Column(
                        Modifier
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        if (notes.isEmpty()) {
                            Text(
                                t(
                                    "Пока пусто. Напишите первую заметку.",
                                    "Nothing yet. Write the first note.",
                                ),
                                color = Color.White.copy(alpha = 0.6f),
                                fontSize = 13.sp,
                            )
                        }
                        notes.forEach { n ->
                            Row(verticalAlignment = Alignment.Top) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        n.author + " · " + noteWhen(n.created),
                                        color = Color.White.copy(alpha = 0.55f),
                                        fontSize = 11.sp,
                                    )
                                    Text(n.text, color = Color.White, fontSize = 14.sp)
                                }
                                // delete: one's own — always, someone else's — admin only (the server decides)
                                if (n.canDelete && !noteBusy) {
                                    Text(
                                        "✕",
                                        color = Color.White.copy(alpha = 0.55f),
                                        fontSize = 14.sp,
                                        modifier =
                                            Modifier
                                                .padding(start = 10.dp, top = 2.dp, bottom = 6.dp)
                                                .pointerInput(n.id) {
                                                    detectTapGestures(onTap = {
                                                        noteBusy = true
                                                        scope.launch {
                                                            val got =
                                                                onSaveNote(
                                                                    notePhoto,
                                                                    null,
                                                                    n.id,
                                                                    true,
                                                                )
                                                            noteBusy = false
                                                            if (got == null) {
                                                                noteError =
                                                                    t(
                                                                        "Не удалилось",
                                                                        "Delete failed",
                                                                    )
                                                            } else {
                                                                notes = got
                                                                noteCounts = noteCounts +
                                                                    (notePhoto.id to got.size)
                                                            }
                                                        }
                                                    })
                                                },
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                        OutlinedTextField(
                            value = noteText,
                            onValueChange = { noteText = it.take(2000) },
                            placeholder = {
                                Text(
                                    t("Написать заметку…", "Write a note…"),
                                    fontSize = 13.sp,
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 5,
                        )
                        if (noteError != null) {
                            Spacer(Modifier.height(6.dp))
                            Text(noteError!!, color = WebColors.Danger, fontSize = 12.sp)
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = !noteBusy && noteText.isNotBlank(),
                        onClick = {
                            noteBusy = true
                            noteError = null
                            scope.launch {
                                val got = onSaveNote(notePhoto, noteText.trim(), null, false)
                                noteBusy = false
                                if (got == null) {
                                    noteError = t("Не сохранилось", "Save failed")
                                } else {
                                    notes = got
                                    noteText = ""
                                    noteCounts = noteCounts + (notePhoto.id to got.size)
                                }
                            }
                        },
                    ) { Text(t("Добавить", "Add"), color = WebColors.Link) }
                },
                dismissButton = {
                    TextButton(onClick = {
                        noteTarget = null
                        noteError = null
                    }) {
                        Text(t("Закрыть", "Close"), color = Color.White.copy(alpha = 0.8f))
                    }
                },
            )
        }

        // ---------- controls at the bottom: the thumb reaches them.
        // The order of the right group: bin, heart, share. We deliberately move the bin
        // away from the "heart + share" pair: it must not be hit by mistake, and
        // deletion is the only action that cannot be undone with one tap.
        if (!videoPlaying) {
            // like the header: on a video the bottom strip swallows taps so that a miss
            // past the heart or "share" does not start playback
            val swallowTaps =
                if (current.isVideo) {
                    Modifier.pointerInput("controls") { detectTapGestures { } }
                } else {
                    Modifier
                }
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .then(swallowTaps)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f)),
                            ),
                        )
                        .padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = t("Назад", "Back"),
                        tint = Color.White,
                        modifier =
                            Modifier
                                .size(26.dp)
                                .pointerInput(Unit) { detectTapGestures(onTap = { onClose() }) },
                    )
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = "${pager.currentPage + 1} / ${list.size}",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 14.sp,
                    )
                    Spacer(Modifier.weight(1f))

                    val favBusy = remember(current.id) { mutableStateOf(false) }
                    HeartIcon(
                        filled = current.fav,
                        modifier =
                            Modifier
                                .size(24.dp)
                                .pointerInput(current.id, favBusy.value) {
                                    detectTapGestures(onTap = {
                                        if (favBusy.value) return@detectTapGestures
                                        favBusy.value = true
                                        scope.launch {
                                            onToggleFav(current)
                                            favBusy.value = false
                                        }
                                    })
                                },
                    )
                    Spacer(Modifier.width(22.dp))
                    SimilarIcon(
                        modifier =
                            Modifier
                                .size(23.dp)
                                .pointerInput(current.id) {
                                    detectTapGestures(onTap = { onSimilar(current) })
                                },
                    )
                    Spacer(Modifier.width(22.dp))
                    NoteIcon(
                        count = noteCounts[current.id] ?: 0,
                        modifier =
                            Modifier
                                // slightly smaller than the heart and the arrow and without the
                                // "tailed" icon: a rounded, thin cloud, so as not to argue with them
                                .size(21.dp)
                                .pointerInput(current.id) {
                                    detectTapGestures(onTap = {
                                        noteError = null
                                        noteText = ""
                                        notes = emptyList()
                                        noteTarget = current
                                        scope.launch {
                                            val got = onNotes(current)
                                            if (noteTarget?.id == current.id) {
                                                notes = got
                                                noteCounts = noteCounts + (current.id to got.size)
                                            }
                                        }
                                    })
                                },
                    )
                    Spacer(Modifier.width(22.dp))
                    Icon(
                        Icons.Filled.Share,
                        contentDescription = t("Поделиться", "Share"),
                        tint = Color.White,
                        modifier =
                            Modifier
                                .size(24.dp)
                                .pointerInput(current.id) {
                                    detectTapGestures(onTap = { onShare(current) })
                                },
                    )
                }
            }
        }
    }
}
