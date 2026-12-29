package ru.volk.gallerymobile.ui

import android.widget.Toast

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import coil.request.ImageRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import ru.volk.gallerymobile.data.ApiFactory
import ru.volk.gallerymobile.data.Photo
import ru.volk.gallerymobile.data.PhotoNote

/**
 * Полноэкранный просмотр: свайп пальцем влево/вправо переключает фото (HorizontalPager),
 * щипок — зум 1..5x. В шапке — счётчик, «Удалить» (только админ) и «Поделиться»,
 * снизу — описание кадра.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ViewerScreen(
    photos: List<Photo>,
    start: Photo,
    onClose: () -> Unit,
    onEndReached: () -> Unit = {},
    onShare: (Photo) -> Unit = {},
    /** Показывать ли корзину. Сервер сам проверит права, но обычному глазу нечего видеть. */
    canDelete: Boolean = false,
    /** Глазик «скрыть от всех»: право выдаётся галочкой в учётке. */
    canHide: Boolean = false,
    /** Карандаш правки даты — только админ: это не про медиа, а про метаданные. */
    canEditDate: Boolean = false,
    /** Сам запрос на удаление: null — успех, иначе текст ошибки. */
    onDelete: suspend (Photo) -> String? = { null },
    /** Фото удалено — надо убрать его из ленты и решить, что показывать дальше. */
    onDeleted: (Photo) -> Unit = {},
    /** Сердечко: переключить избранное. Возвращает новое состояние или null. */
    onToggleFav: suspend (Photo) -> Boolean? = { null },
    /** «Похожие»: подборка соседей этого кадра, считается по смыслу. */
    onSimilar: (Photo) -> Unit = {},
    /** Заметки к файлу: сервер отдаёт полный список (общий на семью). */
    onNotes: suspend (Photo) -> List<PhotoNote> = { emptyList() },
    /**
     * Записать заметку: text — новая или правка своей, note — чья правим,
     * delete — удалить. Возвращает новый список или null, если не вышло.
     */
    onSaveNote: suspend (Photo, String?, Long?, Boolean) -> List<PhotoNote>? =
        { _, _, _, _ -> null },
    /** Глазик: скрыть файл от всех или вернуть. null — успех, иначе текст ошибки. */
    onToggleHidden: suspend (Photo) -> String? = { null },
    /** Тап по строке каталога: показать этот каталог в ленте (главный экран). */
    onOpenFolder: (String) -> Unit = {},
    /** Показывать строку «📁 каталог». У «только альбомы» папок нет — строку убираем. */
    showFolder: Boolean = true,
    /** Тап по дате: перенести ленту на этот год и месяц файла. */
    onOpenDate: (Int, Int) -> Unit = { _, _ -> },
    /** Тап по месту съёмки: искать в ленте всё, что снято в этом городе. */
    onOpenPlace: (String) -> Unit = {},
    /** Телефон не смог проиграть ролик — просим сервер перекодировать его. */
    onVideoFix: (Long) -> Unit = {},
    /**
     * Правка даты вручную (только админ): (фото, «ГГГГ-ММ-ДДTЧЧ:ММ» или null, reset).
     * null — успех, иначе текст ошибки для диалога.
     */
    onSetDate: suspend (Photo, String?, Boolean) -> String? = { _, _, _ -> null }
) {
    // если список почему-то пуст — всё равно показываем само фото, а не закрываемся
    val list = photos.ifEmpty { listOf(start) }

    val startIndex = list.indexOfFirst { it.id == start.id }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = startIndex) { list.size }
    var showInfo by remember { mutableStateOf(true) }

    // удаление: подтверждение, состояние запроса и текст ошибки — прямо в диалоге
    val scope = rememberCoroutineScope()
    var confirmTarget by remember { mutableStateOf<Photo?>(null) }
    var deleteBusy by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }

    // заметки: карточка поверх кадра, список тянем при открытии
    var noteTarget by remember { mutableStateOf<Photo?>(null) }
    var notes by remember { mutableStateOf(listOf<PhotoNote>()) }
    var noteText by remember { mutableStateOf("") }
    var noteBusy by remember { mutableStateOf(false) }
    var noteError by remember { mutableStateOf<String?>(null) }
    // счётчик на кнопке: сколько заметок у текущего файла (null — ещё не знаем)
    var noteCounts by remember { mutableStateOf(mapOf<Long, Int>()) }

    // правка даты: диалог с полем «ГГГГ-ММ-ДД ЧЧ:ММ» (только админ)
    var dateTarget by remember { mutableStateOf<Photo?>(null) }
    var dateText by remember { mutableStateOf("") }
    var dateBusy by remember { mutableStateOf(false) }
    var dateError by remember { mutableStateOf<String?>(null) }

    BackHandler { onClose() }

    // подгрузка следующей страницы, когда дошли до конца
    LaunchedEffect(pager.currentPage, list.size) {
        if (pager.currentPage >= list.size - 3) onEndReached()
    }

    val current = list.getOrNull(pager.currentPage) ?: start
    // Права складываются: галочка в учётке даёт их на всё, а свой личный
    // каталог человек убирает сам — сервер это разрешает каждому.
    val canDeleteNow = canDelete || current.canDelete
    val canHideNow = canHide || current.canHide
    val pageScope = rememberCoroutineScope()
    val context = LocalContext.current

    // Счётчик заметок подтягиваем на каждый показанный кадр: он мелкий, но без
    // него кнопка не отличима от «здесь ничего нет». Ошибку сети молча считаем нулём.
    LaunchedEffect(current.id) {
        if (!noteCounts.containsKey(current.id)) {
            val list = onNotes(current)
            noteCounts = noteCounts + (current.id to list.size)
        }
    }

    // идёт видео → экран «чистый»: только полоска прокрутки, ни подписей, ни шапки.
    // Как в ютубе: тап по картинке ставит паузу — и всё возвращается.
    var videoPlaying by remember { mutableStateOf(false) }
    LaunchedEffect(pager.currentPage) { videoPlaying = false }

    // BoxWithConstraints нужен ради одного: узнать высоту кадра на экране.
    // Фото вписано в экран целиком, снизу почти всегда остаётся чёрная полоса,
    // и имя файла должно стоять ровно на её верхней границе, а не у края экрана.
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            // глушим тапы по чёрному полю, чтобы они не уходили в сетку под просмотрщиком
            .pointerInput(Unit) { detectTapGestures { } }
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
                    // кнопки внизу живут, пока ролик на паузе — полоску поднимаем над ними
                    bottomPad = if (videoPlaying) 8.dp else 66.dp
                )
            } else {
                ZoomableImage(
                    photo = item,
                    onTap = { showInfo = !showInfo }
                )
            }
        }

        // ---------- метаинформация сверху: название, альбом, параметры, похожесть
        if (showInfo && !videoPlaying) {
            // Полоса метаданных всегда забирает тапы себе. Иначе клик по подписи,
            // дате или пути проваливался в картинку под ней и прятал всю шапку —
            // а на видео ещё и ставил ролик на паузу.
            val swallowTaps = Modifier.pointerInput("meta") { detectTapGestures { } }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .then(swallowTaps)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.85f),
                                Color.Black.copy(alpha = 0.45f),
                                Color.Transparent
                            )
                        )
                    )
                    // Справа оставляем место под кнопки админа: они теперь живут
                    // отдельно в углу и не съедают строку у имени файла.
                    .padding(
                        start = 16.dp,
                        end = if (canDeleteNow || canHideNow) 88.dp else 16.dp,
                        top = 10.dp,
                        bottom = 22.dp
                    )
            ) {
                // Каталог — отдельной строкой: путь длинный, в общий список его не втиснуть.
                // Тап по нему = «покажи мне эту папку»: уходим на главный экран с фильтром.
                val folderPath = remember(current.id) {
                    val raw = current.path ?: ""
                    if (raw.contains('/')) raw.substringBeforeLast('/') else ""
                }
                // Место съёмки — над каталогом: сначала «где», потом «в какой папке».
                // Город кликабелен (тап = поиск по нему), голые координаты — нет.
                current.placeText?.let { label ->
                    val canSearch = current.placeSearchable
                    Spacer(Modifier.height(1.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(enabled = canSearch) {
                                if (canSearch) onOpenPlace(label)
                            }
                            .padding(vertical = 1.dp, horizontal = 2.dp)
                    ) {
                        Text(
                            "📍",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.6f)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            label,
                            color = Color.White.copy(
                                alpha = if (canSearch) 0.9f else 0.72f
                            ),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (canSearch) {
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "›",
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 16.sp
                            )
                        }
                    }
                }
                if (showFolder) current.album?.let { label ->
                    Spacer(Modifier.height(1.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(enabled = folderPath.isNotEmpty()) {
                                if (folderPath.isNotEmpty()) onOpenFolder(folderPath)
                            }
                            .padding(vertical = 1.dp, horizontal = 2.dp)
                    ) {
                        Text(
                            "📁",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.6f)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            label,
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (folderPath.isNotEmpty()) {
                            // шеврон — единственная подсказка, что строка кликабельна
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "›",
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 16.sp
                            )
                        }
                    }
                }

                Spacer(Modifier.height(1.dp))
                // Имя файла — между каталогом и метаданными: видно, что за файл,
                // но «где он лежит» всё ещё выше.
                Text(
                    current.displayTitle,
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .combinedClickable(
                            onClick = {},
                            onLongClick = {
                                val cm = context.getSystemService(
                                    android.content.Context.CLIPBOARD_SERVICE
                                ) as android.content.ClipboardManager
                                cm.setPrimaryClip(
                                    android.content.ClipData.newPlainText(
                                        "gallery-file", current.displayTitle
                                    )
                                )
                                Toast.makeText(
                                    context,
                                    t("Скопировано в буфер", "Copied to clipboard"),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                        .padding(vertical = 1.dp, horizontal = 2.dp)
                )
                // Дата — такая же ссылка, как строка каталога ниже: тап переносит
                // ленту на этот год и месяц. Год/месяц берём из ISO-даты файла:
                // "2026-11-29T20:20:40+00:00" → (2026, 11).
                val dateYm = remember(current.id) {
                    val parts = (current.date ?: "").substringBefore('T').split('-')
                    if (parts.size == 3) {
                        val y = parts[0].toIntOrNull()
                        val m = parts[1].toIntOrNull()
                        if (y != null && m != null && m in 1..12) y to m else null
                    } else {
                        null
                    }
                }
                // Длительность сюда не кладём: у ролика она и так видна
                // внизу, на полосе прокрутки («0:07 / 0:32»).
                val meta = buildList {
                    current.pixels?.let { add(it) }
                    current.sizeText?.let { add(it) }
                }
                if (current.dateLong != null || meta.isNotEmpty()) {
                    Spacer(Modifier.height(1.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        current.dateLong?.let { label ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(enabled = dateYm != null) {
                                        dateYm?.let { (y, m) -> onOpenDate(y, m) }
                                    }
                                    .padding(vertical = 1.dp, horizontal = 2.dp)
                            ) {
                                Text(
                                    label,
                                    color = Color.White.copy(
                                        alpha = if (dateYm != null) 0.85f else 0.72f
                                    ),
                                    fontSize = 13.sp
                                )
                                if (dateYm != null) {
                                    // шеврон — та же подсказка кликабельности, что у каталога
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        "›",
                                        color = Color.White.copy(alpha = 0.55f),
                                        fontSize = 15.sp
                                    )
                                }
                            }
                        }
                        // Карандаш — только админу и отдельным тапом: иначе он
                        // открывал бы переход по дате вместо правки.
                        if (canEditDate && current.dateLong != null) {
                            Spacer(Modifier.width(10.dp))
                            Icon(
                                Icons.Filled.Edit,
                                contentDescription = t("Изменить дату", "Edit date"),
                                tint = Color.White.copy(alpha = 0.75f),
                                modifier = Modifier
                                    .size(18.dp)
                                    .pointerInput(current.id) {
                                        detectTapGestures(onTap = {
                                            dateText = dateInputOf(current.ts)
                                            dateError = null
                                            dateTarget = current
                                        })
                                    }
                            )
                        }
                        if (meta.isNotEmpty()) {
                            // Одна строка без переноса: иначе «Мб» уезжал на
                            // вторую строку, строка становилась выше, и весь
                            // блок метаданных дёргался вверх (дефект 29.12).
                            Text(
                                (if (current.dateLong != null) " · " else "") +
                                    meta.joinToString(" · "),
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                    }
                }
                current.score?.takeIf { it > 0 }?.let {
                    Spacer(Modifier.height(1.dp))
                    Text(
                        t("Похожесть: ", "Similarity: ") + "${Math.round(it)}%",
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 13.sp
                    )
                }
            }

            // Кнопки админа — отдельным слоем в правом верхнем углу: строки шапки
            // больше не тратят на них целую линию, и город с каталогом стоят плотно.
            if (canHideNow || canDeleteNow) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 10.dp, end = 16.dp)
                        .then(swallowTaps)
                ) {
                    // глазик: зачёркнут — файл скрыт от всех, кроме админа.
                    // Право личное: у обычного человека его может и не быть.
                val hideBusy = remember(current.id) { mutableStateOf(false) }
                if (canHideNow) HiddenEyeIcon(
                    hidden = current.hidden,
                    modifier = Modifier
                        .size(24.dp)
                        .pointerInput(current.id, hideBusy.value) {
                            detectTapGestures(onTap = {
                                if (hideBusy.value) return@detectTapGestures
                                hideBusy.value = true
                                scope.launch {
                                    val err = onToggleHidden(current)
                                    hideBusy.value = false
                                    Toast.makeText(
                                        context,
                                        err ?: if (!current.hidden) {
                                            t(
                                                "Файл скрыт — виден только вам",
                                                "Hidden — only you can see it"
                                            )
                                        } else {
                                            t(
                                                "Файл снова виден всем",
                                                "Visible to everyone again"
                                            )
                                        },
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            })
                        }
                )
                if (canHideNow && canDeleteNow) Spacer(Modifier.width(16.dp))
                if (canDeleteNow) Icon(
                    Icons.Filled.Delete,
                    contentDescription = t("Удалить", "Delete"),
                    tint = Color(0xFFFF6B6B),
                    modifier = Modifier
                        .size(24.dp)
                        .pointerInput(current.id) {
                            detectTapGestures(onTap = {
                                deleteError = null
                                confirmTarget = current
                            })
                        }
                )
                }
            }
        }

        // ---------- правка даты съёмки (только админ)
        val datePhoto = dateTarget
        if (datePhoto != null) {
            AlertDialog(
                onDismissRequest = { if (!dateBusy) { dateTarget = null; dateError = null } },
                containerColor = Color(0xFF1C1C1E),
                title = {
                    Text(
                        t("Дата съёмки", "Capture date"),
                        color = Color.White, fontSize = 18.sp
                    )
                },
                text = {
                    Column {
                        Text(
                            datePhoto.displayTitle,
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 14.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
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
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            t(
                                "Файл не меняется — правится запись в базе, и скан её не перезапишет.",
                                "The file is untouched — only the database record changes, and rescanning keeps it."
                            ),
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 12.sp
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            t("Вернуть дату из файла", "Restore the file's date"),
                            color = Color(0xFF6FA8FF),
                            fontSize = 13.sp,
                            modifier = Modifier.clickable(enabled = !dateBusy) {
                                dateBusy = true
                                dateError = null
                                scope.launch {
                                    val err = onSetDate(datePhoto, null, true)
                                    dateBusy = false
                                    if (err == null) {
                                        dateTarget = null
                                        Toast.makeText(
                                            context,
                                            t("Дата взята из файла", "Date restored from the file"),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    } else {
                                        dateError = err
                                    }
                                }
                            }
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
                                dateError = t(
                                    "Нужны дата и время: ГГГГ-ММ-ДД ЧЧ:ММ",
                                    "Date and time required: YYYY-MM-DD HH:MM"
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
                                    Toast.makeText(
                                        context,
                                        t("Дата сохранена", "Date saved"),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    dateError = err
                                }
                            }
                        }
                    ) {
                        Text(if (dateBusy) t("Сохраняем…", "Saving…")
                        else t("Сохранить", "Save"))
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !dateBusy,
                        onClick = { dateTarget = null; dateError = null }
                    ) { Text(t("Отмена", "Cancel")) }
                }
            )
        }

        // ---------- подтверждение удаления (только админ)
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
                        if (target.isVideo) t("Удалить видео?", "Delete video?")
                        else t("Удалить фотографию?", "Delete photo?"),
                        color = Color.White,
                        fontSize = 18.sp
                    )
                },
                text = {
                    Column {
                        Text(
                            target.displayTitle,
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 15.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            t(
                                "Файл уедет в корзину на сервере — оттуда его ещё можно вернуть.",
                                "The file goes to the server trash — it can still be restored from there."
                            ),
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 13.sp
                        )
                        // та же подсказка, что в вебе: TerraSync удалит файл и на телефоне
                        if (target.path?.contains("/sync/", ignoreCase = true) == true) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                t(
                                    "Файл лежит в папке синхронизации — с телефона он тоже исчезнет",
                                    "The file is in a sync folder — it will disappear from the phone too"
                                ),
                                color = Color(0xFFFFB74D),
                                fontSize = 13.sp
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
                                fontSize = 13.sp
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
                        }
                    ) {
                        Text(
                            t("Удалить", "Delete"),
                            color = if (deleteBusy) Color.White.copy(alpha = 0.4f) else Color(0xFFFF6B6B)
                        )
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !deleteBusy,
                        onClick = {
                            confirmTarget = null
                            deleteError = null
                        }
                    ) {
                        Text(t("Отмена", "Cancel"), color = Color.White.copy(alpha = 0.8f))
                    }
                }
            )
        }

        // ---------- заметки к файлу: список, поле ввода, удаление своей
        val notePhoto = noteTarget
        if (notePhoto != null) {
            AlertDialog(
                onDismissRequest = { if (!noteBusy) { noteTarget = null; noteError = null } },
                containerColor = Color(0xFF1C1C1E),
                title = {
                    Text(t("Заметки", "Notes"), color = Color.White, fontSize = 18.sp)
                },
                text = {
                    Column(
                        Modifier
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        if (notes.isEmpty()) {
                            Text(
                                t(
                                    "Пока пусто. Напишите первую заметку.",
                                    "Nothing yet. Write the first note."
                                ),
                                color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp
                            )
                        }
                        notes.forEach { n ->
                            Row(verticalAlignment = Alignment.Top) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        n.author + " · " + noteWhen(n.created),
                                        color = Color.White.copy(alpha = 0.55f),
                                        fontSize = 11.sp
                                    )
                                    Text(n.text, color = Color.White, fontSize = 14.sp)
                                }
                                // удалить: свою — всегда, чужую — только админ (решает сервер)
                                if (n.canDelete && !noteBusy) {
                                    Text(
                                        "✕",
                                        color = Color.White.copy(alpha = 0.55f),
                                        fontSize = 14.sp,
                                        modifier = Modifier
                                            .padding(start = 10.dp, top = 2.dp, bottom = 6.dp)
                                            .pointerInput(n.id) {
                                                detectTapGestures(onTap = {
                                                    noteBusy = true
                                                    scope.launch {
                                                        val got = onSaveNote(
                                                            notePhoto, null, n.id, true
                                                        )
                                                        noteBusy = false
                                                        if (got == null) {
                                                            noteError = t(
                                                                "Не удалилось",
                                                                "Delete failed"
                                                            )
                                                        } else {
                                                            notes = got
                                                            noteCounts = noteCounts +
                                                                (notePhoto.id to got.size)
                                                        }
                                                    }
                                                })
                                            }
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
                                    fontSize = 13.sp
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 5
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
                        }
                    ) { Text(t("Добавить", "Add"), color = Color(0xFF8FB6FF)) }
                },
                dismissButton = {
                    TextButton(onClick = { noteTarget = null; noteError = null }) {
                        Text(t("Закрыть", "Close"), color = Color.White.copy(alpha = 0.8f))
                    }
                }
            )
        }

        // ---------- кнопки управления снизу: до них достаёт большой палец.
        // Порядок правой группы: корзина, сердечко, поделиться. Корзину специально
        // отодвигаем от пары «сердечко + поделиться»: промахнуться по ней нельзя,
        // а удаление — единственное действие, которое не отменить одним тапом.
        if (!videoPlaying) {
            // как и шапка: на видео нижняя полоса глушит тапы, чтобы промах
            // мимо сердечка или «поделиться» не запускал воспроизведение
            val swallowTaps = if (current.isVideo) {
                Modifier.pointerInput("controls") { detectTapGestures { } }
            } else {
                Modifier
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .then(swallowTaps)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                        )
                    )
                    .padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 12.dp)
            ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = t("Назад", "Back"),
                    tint = Color.White,
                    modifier = Modifier
                        .size(26.dp)
                        .pointerInput(Unit) { detectTapGestures(onTap = { onClose() }) }
                )
                Spacer(Modifier.width(14.dp))
                Text(
                    text = "${pager.currentPage + 1} / ${list.size}",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 14.sp
                )
                Spacer(Modifier.weight(1f))

                val favBusy = remember(current.id) { mutableStateOf(false) }
                HeartIcon(
                    filled = current.fav,
                    modifier = Modifier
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
                        }
                )
                Spacer(Modifier.width(22.dp))
                SimilarIcon(
                    modifier = Modifier
                        .size(23.dp)
                        .pointerInput(current.id) {
                            detectTapGestures(onTap = { onSimilar(current) })
                        }
                )
                Spacer(Modifier.width(22.dp))
                NoteIcon(
                    count = noteCounts[current.id] ?: 0,
                    modifier = Modifier
                        // чуть меньше сердца и стрелки и без «хвостатой» иконки:
                        // облачко скруглённое, тонкое, чтобы не спорить с ними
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
                        }
                )
                Spacer(Modifier.width(22.dp))
                Icon(
                    Icons.Filled.Share,
                    contentDescription = t("Поделиться", "Share"),
                    tint = Color.White,
                    modifier = Modifier
                        .size(24.dp)
                        .pointerInput(current.id) {
                            detectTapGestures(onTap = { onShare(current) })
                        }
                )
            }
            }
        }
    }
}

@Composable
private fun ZoomableImage(
    photo: Photo,
    onTap: () -> Unit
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
                    var handled = false   // жест забрали себе (зум/пан)
                    var moved = 0f
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        if (pressed == 0) break

                        val multi = pressed > 1
                        // при двух пальцах или уже увеличенном кадре — наш жест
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
                            // одиночный палец без зума — не трогаем, свайп уйдёт пагинатору
                            moved += event.calculatePan().getDistance()
                        }
                    }
                    // короткий тап без движения: сброс зума либо переключение подписей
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
        contentAlignment = Alignment.Center
    ) {
        val scale = scaleState.floatValue
        val offset = offsetState.value
        if (src != null) {
            // SubcomposeAsyncImage, а не AsyncImage с onSuccess: раньше загрузка
            // и её «получилось» жили в разных местах, и картинка могла не
            // отрисоваться — чёрный экран, крутилка пропала, а кадр так и не
            // появился. Здесь состояние рисует сам загрузчик, промахнуться нечем.
            SubcomposeAsyncImage(
                // запрос запоминаем: если строить его на каждой рекомпозиции,
                // Coil считает модель новой и начинает загрузку заново —
                // а старый кадр к этому моменту уже стёрт
                model = remember(photo.id, src) {
                    ImageRequest.Builder(context)
                        .data(src)
                        .crossfade(true)
                        .build()
                },
                contentDescription = photo.displayTitle,
                contentScale = ContentScale.Fit,
                // слоты загрузки SubcomposeAsyncImage центрирует сам
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    ),
                loading = {
                    // Маленькое кольцо ровно по центру кадра. Оборачиваем в
                    // fillMaxSize-бокс: слот Coil кладёт содержимое от левого
                    // верхнего угла, и кольцо без этого «уезжало» вверх.
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            color = Color.White.copy(alpha = 0.8f),
                            strokeWidth = 2.dp,
                            // requiredSize, а не size: слот загрузки Coil меряет
                            // содержимое с минимальным размером всего кадра, и
                            // size() честно растягивался на весь экран
                            modifier = Modifier.requiredSize(28.dp)
                        )
                    }
                },
                error = {
                    // Битый файл или сервер не отдал его — говорим прямо,
                    // а не оставляем чёрный прямоугольник без объяснений.
                    Text(
                        t("Не удалось открыть фото", "Could not open the photo"),
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 14.sp
                    )
                },
                success = { SubcomposeAsyncImageContent() }
            )
        } else {
            CircularProgressIndicator(
                color = Color.White.copy(alpha = 0.8f),
                strokeWidth = 2.dp,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

/**
 * Видео в просмотрщике. Плеер — ExoPlayer + PlayerView без встроенных органов
 * управления: на слабом сервере (NAS) контролы ExoPlayer каждую секунду дёргают
 * position, а нам хватает своих — тап «пуск/пауза», тонкая полоса прогресса и
 * горизонтальный свайп на соседний файл (иначе видео забирает жест себе и
 * листать приходится только с чёрных полей).
 */
@Composable
private fun VideoPage(
    photo: Photo,
    active: Boolean,
    onSwipe: (Int) -> Unit,
    onTap: () -> Unit,
    /** true — ролик реально идёт; просмотр по этому флагу прячет все подписи. */
    onPlayState: (Boolean) -> Unit = {},
    /** сколько отступить снизу полоске прокрутки, чтобы не лечь на кнопки */
    bottomPad: Dp = 8.dp,
    /**
     * Плеер не смог открыть файл (кодек чужой или битрейт неподъёмный).
     * Сообщаем наверх один раз: сервер по этой просьбе сделает совместимую копию.
     */
    onBroken: () -> Unit = {}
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
    // перемотка: пока палец на ползунке, полоса и таймер идут за пальцем,
    // а не за плеером
    var scrubbing by remember(photo.id) { mutableStateOf(false) }
    // счётчик «попробовать снова»: сервер мог успеть сделать совместимую копию
    var retry by remember(photo.id) { mutableStateOf(0) }
    var scrubFrac by remember(photo.id) { mutableStateOf(0f) }
    // двойной тап по краю — перемотка, как в YouTube. Показываем только
    // шевроны у края (без цифр и без плашки): это подсказка «куда», а не «сколько».
    var seekSide by remember(photo.id) { mutableStateOf(0) } // -1 назад, +1 вперёд
    var seekFlash by remember(photo.id) { mutableStateOf(0) }
    // частые нажатия подряд ускоряют шаг: 10, 15, 20… — как в YouTube
    var seekChain by remember(photo.id) { mutableStateOf(0) }
    var seekChainAt by remember(photo.id) { mutableStateOf(0L) }

    // плеер создаём только для активной страницы: соседние кадры не должны
    // тянуть с NAS целые ролики, пока пользователь просто листает
    val exoPlayer = remember(photo.id, active, retry) {
        if (!active) null else src?.let { url ->
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(url))
                playWhenReady = false
                prepare()
            }
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
                // первый кадр мог отрисоваться до того, как мы успели
                // подписаться, — как только пошло воспроизведение, обложку убираем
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
                // просим сервер перекодировать: иначе «Повторить» ничего не изменит
                onBroken()
            }
        }
        exoPlayer?.addListener(listener)
        onDispose {
            exoPlayer?.removeListener(listener)
            exoPlayer?.release()
            // ушли с ролика — шапка и подписи должны вернуться, даже если
            // экран закрыт на самом воспроизведении
            onPlayState(false)
        }
    }

    // ушли на соседний файл — звук не должен продолжать играть из-за кадра
    LaunchedEffect(active) {
        if (!active) exoPlayer?.pause()
    }

    // Тяжёлый ролик (4K или ~50 Мбит/с) телефон почти наверняка не потянет.
    // Задачу на перекодировку ставим сразу при открытии, не дожидаясь ошибки:
    // пока человек смотрит сообщение и жмёт «Повторить», копия уже делается.
    // Повторный вызов серверу не мешает — он видит «running»/«done» и молчит.
    val heavyVideo = remember(photo.id) {
        val px = (photo.w ?: 0).toLong() * (photo.h ?: 0).toLong()
        val dur = photo.duration ?: 0.0
        val mbps = if (dur > 0.5) (photo.size ?: 0L) * 8.0 / dur / 1_000_000.0 else 0.0
        px >= 5_100_000L || mbps >= 30.0
    }
    LaunchedEffect(photo.id, active, heavyVideo) {
        if (active && heavyVideo) {
            // Полсекунды мало: свайп по ленте пролистывает ролики быстро, и каждый
            // ставил бы задачу в очередь ffmpeg. Ждём, пока человек правда задержался.
            delay(2500)
            onBroken()
        }
    }

    // полоса прогресса: своего таймера хватает, слушатель на каждую миллисекунду не нужен
    LaunchedEffect(playing) {
        while (playing) {
            positionMs = exoPlayer?.currentPosition ?: 0L
            delay(400)
        }
        positionMs = exoPlayer?.currentPosition ?: positionMs
    }

    // шевроны гасим сами: держать их до следующего жеста — визуальный шум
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
                modifier = Modifier.fillMaxSize()
            )
        }

        // пока не отрисован первый кадр — висит обложка (её уже скачал Coil)
        if (!started && !playing && poster != null) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(poster).build(),
                contentDescription = photo.displayTitle,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Плеер пересоздаётся, когда страница становится активной, а жест держит
        // ссылку из момента сборки: без ключа exoPlayer тап после свайпа уходил
        // в уже освобождённый (или ещё не созданный) плеер, и видео не играло.
        val latestPlayer = rememberUpdatedState(exoPlayer)

        // оверлей жестов: тап — пуск/пауза, свайп — соседний файл, долгий тап — подписи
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
                                // Ролик доигран до конца: ExoPlayer на play() уже не
                                // реагирует — он стоит на последнем кадре. Сначала
                                // отматываем в начало, потом пускаем.
                                if (p.playbackState == Player.STATE_ENDED ||
                                    (p.duration > 0 &&
                                        p.currentPosition >= p.duration - 300)
                                ) {
                                    p.seekTo(0L)
                                    positionMs = 0L
                                    started = true
                                }
                                p.play()
                            }
                        },
                        // Двойной тап по половине экрана: левая — назад, правая —
                        // вперёд, по 10 с. Как в YouTube; обычный тап по-прежнему
                        // пуск/пауза, но срабатывает с задержкой двойного тапа.
                        onDoubleTap = { off ->
                            val p = latestPlayer.value ?: return@detectTapGestures
                            val back = off.x < size.width / 2f
                            // Каждое следующее нажатие в течение 1,5 с прибавляет
                            // 5 с к шагу: 10, 15, 20… Отпустил — снова с десяти.
                            val now = System.currentTimeMillis()
                            seekChain = if (now - seekChainAt < 1500L) seekChain + 1 else 0
                            seekChainAt = now
                            val step = (10L + 5L * seekChain) * 1000L
                            val target = (p.currentPosition + if (back) -step else step)
                                .coerceAtLeast(0L)
                            val dur = p.duration
                            val t = if (dur > 0) target.coerceAtMost(dur) else target
                            p.seekTo(t)
                            // позу ставим сами: seekTo асинхронный, а полоса
                            // должна прыгнуть сразу, вместе с подсказкой
                            positionMs = t
                            started = true
                            seekSide = if (back) -1 else 1
                            seekFlash++
                        },
                        onLongPress = { onTap() }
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
                        }
                    )
                }
        )

        // подсказка перемотки: только два шеврона у края, размером с кнопку
        // «пуск», без плашки — она перекрывала кадр
        if (seekSide != 0) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp),
                contentAlignment = if (seekSide < 0) Alignment.CenterStart
                else Alignment.CenterEnd
            ) {
                val chevron = Color.White.copy(alpha = 0.85f)
                Canvas(Modifier.size(64.dp)) {
                    val w = size.width
                    val h = size.height
                    // штрих вдвое тоньше: два шеврона должны читаться как
                    // подсказка у края, а не как жирная клякса
                    val sw = w * 0.05f
                    // два шеврона: тот же контур, сдвинутый вправо
                    for (i in 0..1) {
                        val dx = w * 0.16f * i
                        val x0 = if (seekSide < 0) w * 0.62f + dx - w * 0.22f
                        else w * 0.14f + dx
                        val tipX = if (seekSide < 0) x0 - w * 0.20f else x0 + w * 0.20f
                        drawLine(
                            chevron,
                            Offset(x0, h * 0.24f),
                            Offset(tipX, h * 0.50f),
                            strokeWidth = sw,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            chevron,
                            Offset(tipX, h * 0.50f),
                            Offset(x0, h * 0.76f),
                            strokeWidth = sw,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
        }

        // большая кнопка «пуск», пока не играет
        if (src != null && !playing && !failed) {
            Box(
                Modifier
                    .size(72.dp)
                    .background(Color.Black.copy(alpha = 0.45f), androidx.compose.foundation.shape.CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = t("Смотреть", "Play"),
                    tint = Color.White,
                    modifier = Modifier.size(40.dp)
                )
            }
        }

        if (failed) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 32.dp)
            ) {
                Text(
                    t(
                        "Телефон не воспроизводит этот файл. Сервер перекодирует его — попробуйте позже.",
                        "The phone cannot play this file. The server is transcoding it — try again later."
                    ),
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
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
                        .padding(horizontal = 18.dp, vertical = 8.dp)
                ) {
                    Text(
                        t("Повторить", "Retry"),
                        color = Color.White,
                        fontSize = 14.sp
                    )
                }
            }
        } else if (!started && !playing && src != null) {
            // маленькое кольцо по центру, как и при загрузке фото
            CircularProgressIndicator(
                color = Color.White.copy(alpha = 0.8f),
                strokeWidth = 2.dp,
                modifier = Modifier.size(34.dp)
            )
        }

        // полоса прогресса с ползунком: тап — перемотка в точку, протяжка — скраббинг
        if ((started || playing) && !failed && lengthMs > 0) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    // полоса перемотки тоже не место для пуск/паузы: тап
                    // в её поле должен либо перематывать, либо не делать ничего
                    .pointerInput(photo.id) { detectTapGestures { } }
                    .padding(start = 14.dp, end = 14.dp, bottom = bottomPad)
            ) {
                val total = lengthMs.coerceAtLeast(1L)
                val frac = if (scrubbing) scrubFrac
                else (positionMs.toFloat() / total.toFloat()).coerceIn(0f, 1f)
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
                                    scrubFrac = (change.position.x / size.width.toFloat())
                                        .coerceIn(0f, 1f)
                                    change.consume()
                                },
                                onDragEnd = {
                                    positionMs = (scrubFrac * total).toLong()
                                    latestPlayer.value?.seekTo(positionMs)
                                    scrubbing = false
                                },
                                onDragCancel = { scrubbing = false }
                            )
                        }
                ) {
                    val y = size.height / 2f
                    val stroke = 3.dp.toPx()
                    drawLine(
                        Color.White.copy(alpha = 0.28f),
                        Offset(0f, y), Offset(size.width, y),
                        strokeWidth = stroke, cap = StrokeCap.Round
                    )
                    drawLine(
                        Color.White,
                        Offset(0f, y), Offset(size.width * frac, y),
                        strokeWidth = stroke, cap = StrokeCap.Round
                    )
                    drawCircle(
                        color = Color.White,
                        radius = if (scrubbing) 9.dp.toPx() else 7.dp.toPx(),
                        center = Offset(size.width * frac, y)
                    )
                }
                Text(
                    "${clock(shownMs)} / ${clock(lengthMs)}",
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 12.sp
                )
            }
        }
    }
}

/** Миллисекунды → "1:07" / "1:02:03". */
private fun clock(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/**
 * Сердечко избранного — рисуем сами.
 *
 * Icons.Filled.Favorite тянет material-icons-core, а FavoriteBorder лежит
 * в extended-пакете (десятки мегабайт ради одной иконки). Контур из четырёх
 * кривых занимает десяток строк и одинаково выглядит на всех версиях Android.
 */
@Composable
private fun HeartIcon(filled: Boolean, modifier: Modifier = Modifier) {
    val color = if (filled) Color(0xFFFF4D6D) else Color.White
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val heart = Path().apply {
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
 * Глазик скрытия: обычный — файл виден всем, зачёркнутый — скрыт.
 * Как в настройках, рисуем Canvas'ом: extended-иконки тянуть в сборку незачем.
 */
@Composable
internal fun HiddenEyeIcon(
    hidden: Boolean,
    modifier: Modifier = Modifier,
    /**
     * Тёмная обводка под белым штрихом. Нужна на плитке: там под иконкой
     * может быть светлое небо или снег, и белое на белом пропадает.
     */
    outline: Boolean = false
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val eye = Path().apply {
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
            // зачёркнутый глаз — «файл скрыт»
            drawLine(
                color = Color.White,
                start = start,
                end = end,
                strokeWidth = w * 0.10f,
                cap = StrokeCap.Round
            )
        } else {
            drawCircle(Color.White, radius = w * 0.12f, center = Offset(w * 0.5f, h * 0.5f))
        }
    }
}

/**
 * Иконка заметок: облачко с хвостиком, как значок сообщения.
 * material-icons-extended ради одной иконки в сборку не тянем, поэтому рисуем сами.
 * Счётчик — только если заметки уже есть: пустой значок ничего не сообщает.
 */
/**
 * «Похожие»: две рамки одна за другой. Полную вторую рамку не рисуем —
 * на 23 dp две замкнутые рамки читаются как значок «копировать».
 */
@Composable
private fun SimilarIcon(modifier: Modifier = Modifier, tint: Color = Color.White) {
    Canvas(modifier) {
        val w = size.width
        val stroke = Stroke(
            width = w * 0.085f,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.34f, w * 0.34f),
            size = Size(w * 0.56f, w * 0.56f),
            cornerRadius = CornerRadius(w * 0.14f),
            style = stroke
        )
        val back = Path()
        back.moveTo(w * 0.52f, w * 0.10f)
        back.lineTo(w * 0.24f, w * 0.10f)
        back.quadraticBezierTo(w * 0.10f, w * 0.10f, w * 0.10f, w * 0.24f)
        back.lineTo(w * 0.10f, w * 0.52f)
        drawPath(back, tint, style = stroke)
    }
}

@Composable
private fun NoteIcon(count: Int, modifier: Modifier = Modifier) {
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // тонкая линия и сильное скругление: облачко читается и в 21 dp,
            // и не выглядит тяжелее соседних значков
            val sw = w * 0.075f
            val r = w * 0.28f
            // Всё облачко с хвостиком — ОДИН контур: тогда обводка общая, стык
            // хвостика с нижней гранью исчезает, а вершина клина скругляется
            // тем же `StrokeJoin.Round`. Отдельно залитый клин читался
            // приклеенной точкой.
            val left = sw / 2
            val right = w - sw / 2
            val top = sw / 2
            val bottom = h * 0.70f
            val contour = Path().apply {
                moveTo(left + r, top)
                lineTo(right - r, top)
                quadraticBezierTo(right, top, right, top + r)
                lineTo(right, bottom - r)
                quadraticBezierTo(right, bottom, right - r, bottom)
                // низ справа налево: до хвостика, вниз в вершину, обратно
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
                style = Stroke(width = sw, join = StrokeJoin.Round, cap = StrokeCap.Round)
            )
        }
        if (count > 0) {
            // Кружок рисует фон, а не обрезка: `clip(CircleShape)` резал цифры
            // по краям, и «99+» выглядел обкусанным. Высота фиксированная,
            // ширина тянется под число — для двух-трёх знаков выходит пилюля.
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 7.dp, y = (-7).dp)
                    .height(14.dp)
                    .widthIn(min = 14.dp)
                    .background(
                        Color(0xFF8FB6FF),
                        shape = RoundedCornerShape(percent = 50)
                    )
                    .padding(horizontal = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (count > 99) "99+" else count.toString(),
                    color = Color(0xFF0B0D12),
                    fontSize = 8.sp,
                    lineHeight = 8.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

/** Время заметки: коротко, по часам телефона — «29.12 14:05». */
private fun noteWhen(ts: Double): String {
    if (ts <= 0.0) return ""
    val f = java.text.SimpleDateFormat("dd.MM.yy HH:mm", java.util.Locale.getDefault())
    f.timeZone = java.util.TimeZone.getDefault()
    return f.format(java.util.Date((ts * 1000).toLong()))
}

/**
 * Unix-время -> строка для поля правки даты: «2024-12-24 19:03» по часам телефона.
 * Показываем то же, что человек видит в подписи под фото, — иначе он правил бы вслепую.
 */
private fun dateInputOf(ts: Double?): String {
    if (ts == null) return ""
    val f = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
    f.timeZone = java.util.TimeZone.getDefault()
    return f.format(java.util.Date((ts * 1000).toLong()))
}

/**
 * Разбор введённой даты. Принимаем привычные варианты: «2024-12-24 19:03»,
 * «2024-12-24T19:03», «24.12.2024 19:03»; секунды необязательны.
 * Возвращает «ГГГГ-ММ-ДДTЧЧ:ММ» либо null, если разобрать не удалось.
 */
private fun normalizeDateInput(text: String): String? {
    val v = text.trim()
    if (v.isEmpty()) return null
    val patterns = listOf(
        "yyyy-MM-dd HH:mm", "yyyy-MM-dd HH:mm:ss",
        "yyyy-MM-dd'T'HH:mm", "yyyy-MM-dd'T'HH:mm:ss",
        "dd.MM.yyyy HH:mm", "dd.MM.yyyy HH:mm:ss"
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
            // пробуем следующий шаблон
        }
    }
    return null
}
