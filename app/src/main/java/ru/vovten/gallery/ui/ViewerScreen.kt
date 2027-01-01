package ru.vovten.gallery.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import coil.request.ImageRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.vovten.gallery.data.ApiFactory
import ru.vovten.gallery.data.Photo
import ru.vovten.gallery.data.PhotoNote
import kotlin.math.abs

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

    // BoxWithConstraints is needed for one thing: to know the height of the frame on
    // screen. The photo is fitted into the screen entirely, almost always leaving a
    // black strip at the bottom, and the file name must sit exactly on its top
    // border, not at the edge of the screen.
    BoxWithConstraints(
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
            // lines no longer spend a whole line on them, and the city with the folder
            // sit close together.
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
                            tint = Color(0xFFFF6B6B),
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
                containerColor = Color(0xFF1C1C1E),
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
                            color = Color(0xFF6FA8FF),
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
                            Text(it, color = Color(0xFFFF7B72), fontSize = 13.sp)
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
                containerColor = Color(0xFF1C1C1E),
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
                                color = Color(0xFFFFB74D),
                                fontSize = 13.sp,
                            )
                        }
                        deleteError?.let {
                            Spacer(Modifier.height(8.dp))
                            Text(it, color = Color(0xFFFF6B6B), fontSize = 13.sp)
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
                            color = if (deleteBusy) Color.White.copy(alpha = 0.4f) else Color(0xFFFF6B6B),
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
                containerColor = Color(0xFF1C1C1E),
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
                            Text(noteError!!, color = Color(0xFFFF6B6B), fontSize = 12.sp)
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
                    ) { Text(t("Добавить", "Add"), color = Color(0xFF8FB6FF)) }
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

@Composable
private fun ZoomableImage(
    photo: Photo,
    onTap: () -> Unit,
) {
    val context = LocalContext.current
    val scaleState = remember(photo.id) { mutableFloatStateOf(1f) }
    val offsetState = remember(photo.id) { mutableStateOf(Offset.Zero) }
    val src = ApiFactory.absolute(context, photo.full ?: photo.thumb)

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(photo.id) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var handled = false // жест забрали себе (зум/пан)
                    var moved = 0f
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        if (pressed == 0) break

                        val multi = pressed > 1
                        // with two fingers or on an already zoomed frame — our gesture
                        if (multi || scaleState.floatValue > 1f) {
                            if (multi) {
                                val z = event.calculateZoom()
                                scaleState.floatValue = (scaleState.floatValue * z).coerceIn(1f, 5f)
                            }
                            if (scaleState.floatValue > 1f) {
                                offsetState.value += event.calculatePan()
                            } else {
                                offsetState.value = Offset.Zero
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                            handled = true
                        } else {
                            // a single finger without zoom — we leave it, the swipe goes to the pager
                            moved += event.calculatePan().getDistance()
                        }
                    }
                    // a short tap without movement: reset the zoom or toggle the captions
                    if (!handled && moved < slop) {
                        if (scaleState.floatValue > 1f) {
                            scaleState.floatValue = 1f
                            offsetState.value = Offset.Zero
                        } else {
                            onTap()
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val scale = scaleState.floatValue
        val offset = offsetState.value
        if (src != null) {
            // SubcomposeAsyncImage rather than AsyncImage with onSuccess: the loading
            // and its "succeeded" used to live in different places, and the picture might
            // not be drawn — a black screen, the spinner gone, and the frame never
            // appeared. Here the loader draws the state itself, there is nothing to miss.
            SubcomposeAsyncImage(
                // we remember the request: building it on every recomposition makes Coil
                // consider the model new and start loading again — while the old frame is
                // already erased by then
                model =
                    remember(photo.id, src) {
                        ImageRequest.Builder(context)
                            .data(src)
                            .crossfade(true)
                            .build()
                    },
                contentDescription = photo.displayTitle,
                contentScale = ContentScale.Fit,
                // SubcomposeAsyncImage centres the loading slots itself
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y,
                        ),
                loading = {
                    // A small ring exactly in the centre of the frame. We wrap it in a
                    // fillMaxSize box: the Coil slot lays out its content from the top left
                    // corner, and without this the ring "drifted" upwards.
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            color = Color.White.copy(alpha = 0.8f),
                            strokeWidth = 2.dp,
                            // requiredSize, not size: the Coil loading slot measures its
                            // content with the minimum size of the whole frame, and size()
                            // honestly stretched to the whole screen
                            modifier = Modifier.requiredSize(28.dp),
                        )
                    }
                },
                error = {
                    // A broken file or the server did not serve it — we say it directly
                    // instead of leaving a black rectangle without explanations.
                    Text(
                        t("Не удалось открыть фото", "Could not open the photo"),
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 14.sp,
                    )
                },
                success = { SubcomposeAsyncImageContent() },
            )
        } else {
            CircularProgressIndicator(
                color = Color.White.copy(alpha = 0.8f),
                strokeWidth = 2.dp,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

/**
 * Video in the viewer. The player is ExoPlayer + PlayerView without built-in
 * controls: on a weak server (NAS) ExoPlayer's controls pull position every
 * second, while our own are enough — a tap "play/pause", a thin progress bar and
 * a horizontal swipe to the neighbouring file (otherwise the video takes the
 * gesture for itself and one can only swipe from the black fields).
 *
 * PlayerView and its setters are still marked [androidx.media3.common.util.UnstableApi]:
 * media3 promises to keep them working, only the signature may change.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun VideoPage(
    photo: Photo,
    active: Boolean,
    onSwipe: (Int) -> Unit,
    onTap: () -> Unit,
    /** true — the clip is really playing; the viewer hides all captions by this flag. */
    onPlayState: (Boolean) -> Unit = {},
    /** how much to step back from the bottom for the progress bar so it does not land on the buttons */
    bottomPad: Dp = 8.dp,
    /**
     * The player could not open the file (a foreign codec or an unbearable bitrate).
     * We report it upwards once: on this request the server will make a compatible copy.
     */
    onBroken: () -> Unit = {},
) {
    val context = LocalContext.current
    val src = ApiFactory.absolute(context, photo.full ?: photo.thumb)
    val poster = ApiFactory.absolute(context, photo.thumb ?: photo.full)

    var started by remember(photo.id) { mutableStateOf(false) }
    var playing by remember(photo.id) { mutableStateOf(false) }
    var failed by remember(photo.id) { mutableStateOf(false) }
    var positionMs by remember(photo.id) { mutableStateOf(0L) }
    var lengthMs by remember(photo.id) {
        mutableStateOf(((photo.duration ?: 0.0) * 1000).toLong())
    }
    // seeking: while the finger is on the slider, the bar and the timer follow the
    // finger, not the player
    var scrubbing by remember(photo.id) { mutableStateOf(false) }
    // the "try again" counter: the server may have had time to make a compatible copy
    var retry by remember(photo.id) { mutableStateOf(0) }
    var scrubFrac by remember(photo.id) { mutableStateOf(0f) }
    // a double tap on the edge — seeking, like on YouTube. We show only the chevrons
    // at the edge (no numbers and no plate): it is a hint "where", not "how much".
    var seekSide by remember(photo.id) { mutableStateOf(0) } // -1 назад, +1 вперёд
    var seekFlash by remember(photo.id) { mutableStateOf(0) }
    // frequent presses in a row speed up the step: 10, 15, 20… — like on YouTube
    var seekChain by remember(photo.id) { mutableStateOf(0) }
    var seekChainAt by remember(photo.id) { mutableStateOf(0L) }

    // we create the player only for the active page: neighbouring frames must not
    // pull whole clips from the NAS while the user is just swiping
    val exoPlayer =
        remember(photo.id, active, retry) {
            if (!active) {
                null
            } else {
                src?.let { url ->
                    ExoPlayer.Builder(context).build().apply {
                        setMediaItem(MediaItem.fromUri(url))
                        playWhenReady = false
                        prepare()
                    }
                }
            }
        }

    DisposableEffect(exoPlayer) {
        val listener =
            object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    playing = isPlaying
                    // the first frame could have been drawn before we managed to subscribe
                    // — as soon as playback starts, we remove the cover
                    if (isPlaying) started = true
                    onPlayState(isPlaying)
                }

                override fun onRenderedFirstFrame() {
                    started = true
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY) {
                        val d = exoPlayer?.duration ?: 0L
                        if (d > 0) lengthMs = d
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    failed = true
                    started = true
                    // we ask the server to transcode: otherwise "Retry" will change nothing
                    onBroken()
                }
            }
        exoPlayer?.addListener(listener)
        onDispose {
            exoPlayer?.removeListener(listener)
            exoPlayer?.release()
            // we left the clip — the header and the captions must return, even if the
            // screen was closed during playback
            onPlayState(false)
        }
    }

    // we moved to the neighbouring file — the sound must not keep playing off-screen
    LaunchedEffect(active) {
        if (!active) exoPlayer?.pause()
    }

    // A heavy clip (4K or ~50 Mbps) will almost certainly not play on the phone.
    // We queue the transcoding at once on opening, without waiting for an error:
    // while the person reads the message and presses "Retry", the copy is already
    // being made. A repeated call does not bother the server — it sees
    // "running"/"done" and stays quiet.
    val heavyVideo =
        remember(photo.id) {
            val px = (photo.w ?: 0).toLong() * (photo.h ?: 0).toLong()
            val dur = photo.duration ?: 0.0
            val mbps = if (dur > 0.5) (photo.size ?: 0L) * 8.0 / dur / 1_000_000.0 else 0.0
            px >= 5_100_000L || mbps >= 30.0
        }
    LaunchedEffect(photo.id, active, heavyVideo) {
        if (active && heavyVideo) {
            // Half a second is too little: swiping through the feed flips clips fast,
            // and each would queue a job for ffmpeg. We wait until the person really stays.
            delay(2500)
            onBroken()
        }
    }

    // the progress bar: our own timer is enough, a listener on every millisecond is not needed
    LaunchedEffect(playing) {
        while (playing) {
            positionMs = exoPlayer?.currentPosition ?: 0L
            delay(400)
        }
        positionMs = exoPlayer?.currentPosition ?: positionMs
    }

    // we dim the chevrons ourselves: keeping them until the next gesture is visual noise
    LaunchedEffect(seekFlash) {
        if (seekFlash > 0) {
            delay(700)
            seekSide = 0
        }
    }

    val threshold = with(LocalDensity.current) { 56.dp.toPx() }
    var dragAcc by remember(photo.id) { mutableStateOf(0f) }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (exoPlayer != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                        this.player = exoPlayer
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // until the first frame is drawn the cover hangs (Coil has already downloaded it)
        if (!started && !playing && poster != null) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(poster).build(),
                contentDescription = photo.displayTitle,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // The player is recreated when the page becomes active, while the gesture holds
        // a reference from the moment of composition: without the exoPlayer key a tap
        // after a swipe went to an already released (or not yet created) player, and
        // the video did not play.
        val latestPlayer = rememberUpdatedState(exoPlayer)

        // the gesture overlay: a tap — play/pause, a swipe — the neighbouring file, a long tap — captions
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(photo.id, exoPlayer) {
                    detectTapGestures(
                        onTap = {
                            val p = latestPlayer.value ?: return@detectTapGestures
                            if (p.isPlaying) {
                                p.pause()
                            } else {
                                // The clip has played to the end: ExoPlayer no longer reacts
                                // to play() — it stays on the last frame. First we rewind to
                                // the start, then play.
                                if (p.playbackState == Player.STATE_ENDED ||
                                    (
                                        p.duration > 0 &&
                                            p.currentPosition >= p.duration - 300
                                    )
                                ) {
                                    p.seekTo(0L)
                                    positionMs = 0L
                                    started = true
                                }
                                p.play()
                            }
                        },
                        // A double tap on half of the screen: left — back, right — forward,
                        // 10 s each. Like on YouTube; a normal tap is still play/pause, but
                        // it fires with the double-tap delay.
                        onDoubleTap = { off ->
                            val p = latestPlayer.value ?: return@detectTapGestures
                            val back = off.x < size.width / 2f
                            // Every next press within 1.5 s adds 5 s to the step: 10, 15, 20…
                            // Let go — back to ten.
                            val now = System.currentTimeMillis()
                            seekChain = if (now - seekChainAt < 1500L) seekChain + 1 else 0
                            seekChainAt = now
                            val step = (10L + 5L * seekChain) * 1000L
                            val target =
                                (p.currentPosition + if (back) -step else step)
                                    .coerceAtLeast(0L)
                            val dur = p.duration
                            val t = if (dur > 0) target.coerceAtMost(dur) else target
                            p.seekTo(t)
                            // we set the position ourselves: seekTo is asynchronous, while the
                            // bar must jump at once, together with the hint
                            positionMs = t
                            started = true
                            seekSide = if (back) -1 else 1
                            seekFlash++
                        },
                        onLongPress = { onTap() },
                    )
                }
                .pointerInput(photo.id, exoPlayer) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (abs(dragAcc) > threshold) onSwipe(if (dragAcc < 0) 1 else -1)
                            dragAcc = 0f
                        },
                        onDragCancel = { dragAcc = 0f },
                        onHorizontalDrag = { change, delta ->
                            dragAcc += delta
                            change.consume()
                        },
                    )
                },
        )

        // the seek hint: only two chevrons at the edge, the size of the "play"
        // button, without a plate — it covered the frame
        if (seekSide != 0) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp),
                contentAlignment =
                    if (seekSide < 0) {
                        Alignment.CenterStart
                    } else {
                        Alignment.CenterEnd
                    },
            ) {
                val chevron = Color.White.copy(alpha = 0.85f)
                Canvas(Modifier.size(64.dp)) {
                    val w = size.width
                    val h = size.height
                    // the stroke is twice as thin: two chevrons must read as a hint at
                    // the edge, not as a fat blot
                    val sw = w * 0.05f
                    // two chevrons: the same outline shifted to the right
                    for (i in 0..1) {
                        val dx = w * 0.16f * i
                        val x0 =
                            if (seekSide < 0) {
                                w * 0.62f + dx - w * 0.22f
                            } else {
                                w * 0.14f + dx
                            }
                        val tipX = if (seekSide < 0) x0 - w * 0.20f else x0 + w * 0.20f
                        drawLine(
                            chevron,
                            Offset(x0, h * 0.24f),
                            Offset(tipX, h * 0.50f),
                            strokeWidth = sw,
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            chevron,
                            Offset(tipX, h * 0.50f),
                            Offset(x0, h * 0.76f),
                            strokeWidth = sw,
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
        }

        // the big "play" button while it is not playing
        if (src != null && !playing && !failed) {
            Box(
                Modifier
                    .size(72.dp)
                    .background(Color.Black.copy(alpha = 0.45f), androidx.compose.foundation.shape.CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = t("Смотреть", "Play"),
                    tint = Color.White,
                    modifier = Modifier.size(40.dp),
                )
            }
        }

        if (failed) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 32.dp),
            ) {
                Text(
                    t(
                        "Телефон не воспроизводит этот файл. Сервер перекодирует его — попробуйте позже.",
                        "The phone cannot play this file. The server is transcoding it — try again later.",
                    ),
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White.copy(alpha = 0.14f))
                        .clickable {
                            failed = false
                            started = false
                            retry++
                        }
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                ) {
                    Text(
                        t("Повторить", "Retry"),
                        color = Color.White,
                        fontSize = 14.sp,
                    )
                }
            }
        } else if (!started && !playing && src != null) {
            // a small ring in the centre, as when loading a photo
            CircularProgressIndicator(
                color = Color.White.copy(alpha = 0.8f),
                strokeWidth = 2.dp,
                modifier = Modifier.size(34.dp),
            )
        }

        // the progress bar with a slider: a tap — seek to the point, a drag — scrubbing
        if ((started || playing) && !failed && lengthMs > 0) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    // the seek bar is not a place for play/pause either: a tap in its
                    // field must either seek or do nothing
                    .pointerInput(photo.id) { detectTapGestures { } }
                    .padding(start = 14.dp, end = 14.dp, bottom = bottomPad),
            ) {
                val total = lengthMs.coerceAtLeast(1L)
                val frac =
                    if (scrubbing) {
                        scrubFrac
                    } else {
                        (positionMs.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    }
                val shownMs = if (scrubbing) (scrubFrac * total).toLong() else positionMs

                Canvas(
                    Modifier
                        .fillMaxWidth()
                        .height(32.dp)
                        .pointerInput(photo.id, exoPlayer, total) {
                            detectTapGestures { off ->
                                val f = (off.x / size.width.toFloat()).coerceIn(0f, 1f)
                                positionMs = (f * total).toLong()
                                latestPlayer.value?.seekTo(positionMs)
                            }
                        }
                        .pointerInput(photo.id, exoPlayer, total) {
                            detectHorizontalDragGestures(
                                onDragStart = { off ->
                                    scrubbing = true
                                    scrubFrac = (off.x / size.width.toFloat()).coerceIn(0f, 1f)
                                },
                                onHorizontalDrag = { change, _ ->
                                    scrubFrac =
                                        (change.position.x / size.width.toFloat())
                                            .coerceIn(0f, 1f)
                                    change.consume()
                                },
                                onDragEnd = {
                                    positionMs = (scrubFrac * total).toLong()
                                    latestPlayer.value?.seekTo(positionMs)
                                    scrubbing = false
                                },
                                onDragCancel = { scrubbing = false },
                            )
                        },
                ) {
                    val y = size.height / 2f
                    val stroke = 3.dp.toPx()
                    drawLine(
                        Color.White.copy(alpha = 0.28f),
                        Offset(0f, y),
                        Offset(size.width, y),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        Color.White,
                        Offset(0f, y),
                        Offset(size.width * frac, y),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                    drawCircle(
                        color = Color.White,
                        radius = if (scrubbing) 9.dp.toPx() else 7.dp.toPx(),
                        center = Offset(size.width * frac, y),
                    )
                }
                Text(
                    "${clock(shownMs)} / ${clock(lengthMs)}",
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 12.sp,
                )
            }
        }
    }
}

/** Milliseconds → "1:07" / "1:02:03". */
private fun clock(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/**
 * The favourite heart — drawn by ourselves.
 *
 * Icons.Filled.Favorite pulls material-icons-core, while FavoriteBorder lives in
 * the extended package (tens of megabytes for one icon). An outline of four
 * curves takes a dozen lines and looks the same on all Android versions.
 */
@Composable
private fun HeartIcon(
    filled: Boolean,
    modifier: Modifier = Modifier,
) {
    val color = if (filled) Color(0xFFFF4D6D) else Color.White
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val heart =
            Path().apply {
                moveTo(w * 0.50f, h * 0.92f)
                cubicTo(w * 0.12f, h * 0.64f, w * 0.02f, h * 0.34f, w * 0.22f, h * 0.19f)
                cubicTo(w * 0.38f, h * 0.07f, w * 0.47f, h * 0.22f, w * 0.50f, h * 0.31f)
                cubicTo(w * 0.53f, h * 0.22f, w * 0.62f, h * 0.07f, w * 0.78f, h * 0.19f)
                cubicTo(w * 0.98f, h * 0.34f, w * 0.88f, h * 0.64f, w * 0.50f, h * 0.92f)
                close()
            }
        if (filled) {
            drawPath(heart, color)
        } else {
            drawPath(heart, color, style = Stroke(width = w * 0.08f))
        }
    }
}

/**
 * The hide eye: plain — the file is visible to everyone, crossed out — hidden.
 * As in the settings, we draw it with Canvas: there is no point in pulling
 * extended icons into the build.
 */
@Composable
internal fun HiddenEyeIcon(
    hidden: Boolean,
    modifier: Modifier = Modifier,
    /**
     * A dark outline under the white stroke. Needed on a tile: light sky or snow
     * may be under the icon there, and white on white disappears.
     */
    outline: Boolean = false,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val eye =
            Path().apply {
                moveTo(w * 0.08f, h * 0.50f)
                cubicTo(w * 0.30f, h * 0.20f, w * 0.70f, h * 0.20f, w * 0.92f, h * 0.50f)
                cubicTo(w * 0.70f, h * 0.80f, w * 0.30f, h * 0.80f, w * 0.08f, h * 0.50f)
                close()
            }
        val start = Offset(w * 0.10f, h * 0.10f)
        val end = Offset(w * 0.90f, h * 0.90f)
        if (outline) {
            val halo = Color.Black.copy(alpha = 0.55f)
            drawPath(eye, halo, style = Stroke(width = w * 0.30f, cap = StrokeCap.Round))
            if (hidden) {
                drawLine(halo, start, end, strokeWidth = w * 0.30f, cap = StrokeCap.Round)
            } else {
                drawCircle(halo, radius = w * 0.24f, center = Offset(w * 0.5f, h * 0.5f))
            }
        }
        drawPath(eye, Color.White, style = Stroke(width = w * 0.09f, cap = StrokeCap.Round))
        if (hidden) {
            // the crossed-out eye — "the file is hidden"
            drawLine(
                color = Color.White,
                start = start,
                end = end,
                strokeWidth = w * 0.10f,
                cap = StrokeCap.Round,
            )
        } else {
            drawCircle(Color.White, radius = w * 0.12f, center = Offset(w * 0.5f, h * 0.5f))
        }
    }
}

/**
 * "Similar": two frames one after another. We do not draw the full second frame —
 * at 23 dp two closed frames read as a "copy" icon.
 */
@Composable
private fun SimilarIcon(
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
) {
    Canvas(modifier) {
        val w = size.width
        val stroke =
            Stroke(
                width = w * 0.085f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            )
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.34f, w * 0.34f),
            size = Size(w * 0.56f, w * 0.56f),
            cornerRadius = CornerRadius(w * 0.14f),
            style = stroke,
        )
        val back = Path()
        back.moveTo(w * 0.52f, w * 0.10f)
        back.lineTo(w * 0.24f, w * 0.10f)
        back.quadraticBezierTo(w * 0.10f, w * 0.10f, w * 0.10f, w * 0.24f)
        back.lineTo(w * 0.10f, w * 0.52f)
        drawPath(back, tint, style = stroke)
    }
}

/**
 * The notes icon: a cloud with a tail, like a message badge.
 * We do not pull material-icons-extended into the build for one icon, so we draw
 * it. The counter — only if there are notes already: an empty badge says nothing.
 */
@Composable
private fun NoteIcon(
    count: Int,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // a thin line and a strong rounding: the cloud reads even at 21 dp and
            // does not look heavier than the neighbouring icons
            val sw = w * 0.075f
            val r = w * 0.28f
            // The whole cloud with the tail is ONE outline: then the border is shared,
            // the joint of the tail with the bottom edge disappears, and the tip of the
            // wedge is rounded by the same `StrokeJoin.Round`. A separately filled wedge
            // read as a stuck dot.
            val left = sw / 2
            val right = w - sw / 2
            val top = sw / 2
            val bottom = h * 0.70f
            val contour =
                Path().apply {
                    moveTo(left + r, top)
                    lineTo(right - r, top)
                    quadraticBezierTo(right, top, right, top + r)
                    lineTo(right, bottom - r)
                    quadraticBezierTo(right, bottom, right - r, bottom)
                    // the bottom right to left: up to the tail, down into the tip, back
                    lineTo(w * 0.52f, bottom)
                    lineTo(w * 0.20f, h - sw * 0.6f)
                    lineTo(w * 0.28f, bottom)
                    lineTo(left + r, bottom)
                    quadraticBezierTo(left, bottom, left, bottom - r)
                    lineTo(left, top + r)
                    quadraticBezierTo(left, top, left + r, top)
                    close()
                }
            drawPath(
                contour,
                color = Color.White,
                style = Stroke(width = sw, join = StrokeJoin.Round, cap = StrokeCap.Round),
            )
        }
        if (count > 0) {
            // The circle is drawn by the background, not by clipping: `clip(CircleShape)`
            // cut the digits at the edges, and "99+" looked bitten off. The height is
            // fixed, the width stretches to the number — for two or three digits it
            // comes out as a pill.
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 7.dp, y = (-7).dp)
                        .height(14.dp)
                        .widthIn(min = 14.dp)
                        .background(
                            Color(0xFF8FB6FF),
                            shape = RoundedCornerShape(percent = 50),
                        )
                        .padding(horizontal = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (count > 99) "99+" else count.toString(),
                    color = Color(0xFF0B0D12),
                    fontSize = 8.sp,
                    lineHeight = 8.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
    }
}

/** The note time: short, by the phone's clock — "29.12 14:05". */
private fun noteWhen(ts: Double): String {
    if (ts <= 0.0) return ""
    val f = java.text.SimpleDateFormat("dd.MM.yy HH:mm", java.util.Locale.getDefault())
    f.timeZone = java.util.TimeZone.getDefault()
    return f.format(java.util.Date((ts * 1000).toLong()))
}

/**
 * Unix time -> a string for the date edit field: "2024-12-24 19:03" by the phone's
 * clock. We show the same as the person sees in the caption under the photo —
 * otherwise they would edit blindly.
 */
private fun dateInputOf(ts: Double?): String {
    if (ts == null) return ""
    val f = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
    f.timeZone = java.util.TimeZone.getDefault()
    return f.format(java.util.Date((ts * 1000).toLong()))
}

/**
 * Parsing the entered date. We accept the usual variants: "2024-12-24 19:03",
 * "2024-12-24T19:03", "24.12.2024 19:03"; seconds are optional.
 * Returns "YYYY-MM-DDTHH:MM" or null when it could not be parsed.
 */
private fun normalizeDateInput(text: String): String? {
    val v = text.trim()
    if (v.isEmpty()) return null
    val patterns =
        listOf(
            "yyyy-MM-dd HH:mm",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm",
            "yyyy-MM-dd'T'HH:mm:ss",
            "dd.MM.yyyy HH:mm",
            "dd.MM.yyyy HH:mm:ss",
        )
    for (p in patterns) {
        try {
            val f = java.text.SimpleDateFormat(p, java.util.Locale.US)
            f.isLenient = false
            val d = f.parse(v) ?: continue
            if (d == null) continue
            val out = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm", java.util.Locale.US)
            return out.format(d)
        } catch (e: java.text.ParseException) {
            // try the next pattern
        }
    }
    return null
}
