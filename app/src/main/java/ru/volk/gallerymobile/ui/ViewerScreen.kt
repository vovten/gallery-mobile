package ru.volk.gallerymobile.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.launch
import ru.volk.gallerymobile.data.ApiFactory
import ru.volk.gallerymobile.data.Photo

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
    /** Сам запрос на удаление: null — успех, иначе текст ошибки. */
    onDelete: suspend (Photo) -> String? = { null },
    /** Фото удалено — надо убрать его из ленты и решить, что показывать дальше. */
    onDeleted: (Photo) -> Unit = {}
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

    BackHandler { onClose() }

    // подгрузка следующей страницы, когда дошли до конца
    LaunchedEffect(pager.currentPage, list.size) {
        if (pager.currentPage >= list.size - 3) onEndReached()
    }

    val current = list.getOrNull(pager.currentPage) ?: start

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            // глушим тапы по чёрному полю, чтобы они не уходили в сетку под просмотрщиком
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
            ZoomableImage(
                photo = list[page],
                onTap = { showInfo = !showInfo }
            )
        }

        // ---------- верхняя панель
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent)
                    )
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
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
            Spacer(Modifier.width(12.dp))
            Text(
                text = "${pager.currentPage + 1} / ${list.size}",
                color = Color.White,
                fontSize = 15.sp,
                modifier = Modifier.weight(1f)
            )
            if (canDelete) {
                Icon(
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
                Spacer(Modifier.width(18.dp))
            }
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
                        t("Удалить фотографию?", "Delete photo?"),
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

        // ---------- нижняя панель с описанием
        if (showInfo) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.9f))
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 18.dp)
            ) {
                Text(
                    current.displayTitle,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                // альбом — отдельной строкой: путь длинный, в общий список его не втиснуть
                current.album?.let {
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "📁",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.6f)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            it,
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                val meta = buildList {
                    current.dateLong?.let { add(it) }
                    current.pixels?.let { add(it) }
                    current.sizeText?.let { add(it) }
                }
                if (meta.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        meta.joinToString(" · "),
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 13.sp
                    )
                }
                current.score?.takeIf { it > 0 }?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        t("Похожесть: ", "Similarity: ") + "${Math.round(it)}%",
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 13.sp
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
    var loading by remember(photo.id) { mutableStateOf(true) }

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
            AsyncImage(
                model = ImageRequest.Builder(context).data(src).crossfade(true).build(),
                contentDescription = photo.displayTitle,
                contentScale = ContentScale.Fit,
                onLoading = { loading = true },
                onSuccess = { loading = false },
                onError = { loading = false },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
            )
        }
        if (loading || src == null) {
            CircularProgressIndicator(color = Color.White.copy(alpha = 0.8f), strokeWidth = 2.dp)
        }
    }
}
