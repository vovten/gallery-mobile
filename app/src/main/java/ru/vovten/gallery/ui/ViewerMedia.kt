package ru.vovten.gallery.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import coil.request.ImageRequest
import kotlinx.coroutines.delay
import ru.vovten.gallery.data.ApiFactory
import ru.vovten.gallery.data.Photo
import ru.vovten.gallery.data.VideoCache
import ru.vovten.gallery.logic.bufferThresholds
import kotlin.math.abs

@Composable
internal fun ZoomableImage(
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
            // SubcomposeAsyncImage rather than AsyncImage with onSuccess: there the
            // loading state and its "succeeded" live in different places, and the frame
            // may never be drawn — a black screen, the spinner gone. Here the loader
            // draws the state itself, there is nothing to miss.
            SubcomposeAsyncImage(
                // we remember the request: building it on every recomposition makes Coil
                // consider the model new and start loading again, while the frame already
                // on screen is erased by then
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
internal fun VideoPage(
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
    /** Transcoding state from the server: done / running / fail / none. */
    onFixState: suspend (Long) -> String = { "none" },
) {
    val context = LocalContext.current
    val src = ApiFactory.absolute(context, photo.full ?: photo.thumb)
    val poster = ApiFactory.absolute(context, photo.thumb ?: photo.full)

    var started by remember(photo.id) { mutableStateOf(false) }
    var playing by remember(photo.id) { mutableStateOf(false) }
    var failed by remember(photo.id) { mutableStateOf(false) }
    // how much of the clip has already landed in the buffer: the grey run on the bar
    var bufferedMs by remember(photo.id) { mutableStateOf(0L) }
    // the player is waiting for data — a spinner takes the place of the play button
    var buffering by remember(photo.id) { mutableStateOf(false) }
    // the bar and the play/pause button show up on a tap and hide while the clip plays
    var controls by remember(photo.id) { mutableStateOf(true) }
    // what the user asked for, as opposed to what the player is doing right now: a tap on
    // "play" flips the button to "pause" at once, while the player still fills its buffer
    var wantsPlay by remember(photo.id) { mutableStateOf(false) }
    var touchedAt by remember(photo.id) { mutableStateOf(0L) }
    var positionMs by remember(photo.id) { mutableStateOf(0L) }
    var lengthMs by remember(photo.id) {
        mutableStateOf(((photo.duration ?: 0.0) * 1000).toLong())
    }
    // seeking: while the finger is on the slider, the bar and the timer follow the
    // finger, not the player
    var scrubbing by remember(photo.id) { mutableStateOf(false) }
    // the "try again" counter: the server may have had time to make a compatible copy
    var retry by remember(photo.id) { mutableStateOf(0) }
    // the server is making a light copy right now: the spinner has to say so, otherwise
    // it looks like a dead download
    var preparing by remember(photo.id) { mutableStateOf(false) }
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
                    // The reserve is measured in seconds of media, but the wait
                    // before the first frame is measured in megabytes downloaded: a
                    // second of a 20 Mbit/s clip is 2.5 MB, so a ten-second reserve
                    // costs twenty seconds of downloading over a slow link. The
                    // server sends lighter copies of such clips, and these thresholds
                    // are picked for them: six seconds is about two megabytes.
                    //
                    // The thresholds are capped by the clip length: a seven-second
                    // clip can never hold twelve seconds of reserve, so after one
                    // stall the player waited for data that does not exist and the
                    // spinner hung forever.
                    val buf = bufferThresholds(((photo.duration ?: 0.0) * 1000).toLong())
                    val load =
                        DefaultLoadControl.Builder()
                            .setBufferDurationsMs(
                                buf.keep, // how much to keep in front of the playhead
                                120_000, // upper bound: two minutes of media is plenty
                                buf.start, // start playback once this much is buffered
                                buf.resume, // after a stall, refill this much
                            )
                            .setPrioritizeTimeOverSizeThresholds(true)
                            .build()
                    ExoPlayer.Builder(context)
                        .setLoadControl(load)
                        // Downloads land in the on-phone cache, so a repeated viewing
                        // of the same clip does not download it again.
                        .setMediaSourceFactory(
                            DefaultMediaSourceFactory(context)
                                .setDataSourceFactory(VideoCache.dataSource(context)),
                        )
                        .build()
                        .apply {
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
                    // BUFFERING is also raised in the middle of a clip when the network
                    // falls behind: the spinner and the grey run on the bar cover both
                    buffering = playbackState == Player.STATE_BUFFERING
                    // the clip is over: the button goes back to "play", otherwise it would
                    // keep the last answer to a tap and never show the replay arrow
                    if (playbackState == Player.STATE_ENDED) wantsPlay = false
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

    // A clip heavier than the phone link does not play: the download eats the
    // whole channel, the reserve never fills and the spinner hangs. The threshold
    // matches the server's own (six megabits), so both sides agree on what is heavy.
    val heavyVideo =
        remember(photo.id) {
            val px = (photo.w ?: 0).toLong() * (photo.h ?: 0).toLong()
            val dur = photo.duration ?: 0.0
            val mbps = if (dur > 0.5) (photo.size ?: 0L) * 8.0 / dur / 1_000_000.0 else 0.0
            px >= 5_100_000L || mbps >= 6.0
        }
    // Not keyed on "retry": the reload below raises it, and the effect would start over
    // and reload the clip again in a loop.
    LaunchedEffect(photo.id, active, heavyVideo) {
        if (active && heavyVideo) {
            // Half a second is too little: swiping through the feed flips clips fast,
            // and each would queue a job for ffmpeg. We wait until the person really stays.
            delay(2500)
            // A repeated call does not bother the server — it sees "running"/"done"
            // and stays quiet.
            onBroken()
            preparing = true
            // The copy takes about a second of work per second of the clip: we ask
            // the server every two seconds and start the clip ourselves once it is
            // ready. Waiting for a tap on "Retry" is not needed and looks like a hang.
            var left = 30
            while (left-- > 0) {
                val state = onFixState(photo.id)
                if (state == "done") {
                    failed = false
                    started = false
                    retry++
                    break
                }
                if (state == "fail") break
                delay(2000)
            }
            preparing = false
        }
    }

    // The progress bar: our own timer is enough, a listener on every millisecond is not
    // needed. The buffer position is read here too, and the loop keeps running while the
    // clip is paused: the player goes on filling the reserve, and the grey run has to
    // show that, otherwise a pause looks like the download has stopped.
    LaunchedEffect(photo.id, retry) {
        while (true) {
            positionMs = exoPlayer?.currentPosition ?: positionMs
            bufferedMs = exoPlayer?.bufferedPosition ?: bufferedMs
            delay(250)
        }
    }

    // The bar and the play/pause button hide by themselves once the user asked for
    // playback, not when the first frame is finally drawn: the button has to answer the
    // tap at once, otherwise a slow start looks like a dead button. While paused they stay.
    LaunchedEffect(wantsPlay, playing, touchedAt) {
        if (wantsPlay || playing) {
            controls = true
            delay(2600)
            controls = false
        } else {
            controls = true
        }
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
                            touchedAt = System.currentTimeMillis()
                            val p = latestPlayer.value ?: return@detectTapGestures
                            // While the clip plays the controls are hidden and a tap only
                            // brings them back; the pause comes from the second tap.
                            if ((playing || wantsPlay) && !controls) return@detectTapGestures
                            if (p.isPlaying || wantsPlay) {
                                // a second tap cancels the request too: while the player is
                                // still filling the buffer it must stop waiting, not start
                                // playing later out of the blue
                                wantsPlay = false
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
                                wantsPlay = true
                            }
                        },
                        // A double tap on half of the screen: left — back, right — forward,
                        // 10 s each. Like on YouTube; a normal tap is still play/pause, but
                        // it fires with the double-tap delay.
                        onDoubleTap = { off ->
                            touchedAt = System.currentTimeMillis()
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

        // The play/pause button: one circle, the icon follows the state — "play" while
        // paused, "pause" while playing (as on YouTube). It is a hint rather than a
        // separate target: the tap is caught by the full-screen overlay below, so a press
        // on the circle toggles exactly once. A tap on "play" turns the icon into "pause"
        // at once, even while the player is still filling its buffer: the answer to the
        // tap must not wait for the first frame.
        // The spinner answers "the clip is on its way", not "the button was pressed":
        // it is shown while the player is not playing yet — after a tap, until sound and
        // picture really move, and in the middle of a clip when the network falls behind.
        // The first drawn frame is not enough: the picture can sit on that frame while
        // the decoder waits for more data, so the condition is playback itself.
        val waiting = buffering || (wantsPlay && !playing)
        when {
            failed || src == null -> Unit
            waiting ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(
                        color = Color.White.copy(alpha = 0.9f),
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(52.dp),
                    )
                    if (preparing) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            t(
                                "Сервер готовит лёгкую копию — начнём сами.",
                                "The server is making a light copy — it will start on its own.",
                            ),
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 32.dp),
                        )
                    }
                }
            controls && (playing || wantsPlay) ->
                Box(
                    Modifier
                        .size(72.dp)
                        .background(Color.Black.copy(alpha = 0.42f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    PauseGlyph(Modifier.size(34.dp))
                }
            controls ->
                Box(
                    Modifier
                        .size(72.dp)
                        .background(Color.Black.copy(alpha = 0.42f), CircleShape),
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
        }

        // the progress bar with a slider: a tap — seek to the point, a drag — scrubbing
        if ((started || playing) && !failed && lengthMs > 0 && (!playing || controls)) {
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
                // the downloaded part runs ahead of the thumb and is drawn as a separate,
                // lighter segment: that is what makes the wait visible
                val bufferedFrac =
                    (bufferedMs.toFloat() / total.toFloat()).coerceIn(0f, 1f)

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
                    // the whole length — a barely visible track
                    drawLine(
                        Color.White.copy(alpha = 0.22f),
                        Offset(0f, y),
                        Offset(size.width, y),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                    // what has already been downloaded — a light grey run that keeps
                    // growing ahead of the thumb, as on YouTube
                    if (bufferedFrac > frac) {
                        drawLine(
                            Color.White.copy(alpha = 0.45f),
                            Offset(size.width * frac, y),
                            Offset(size.width * bufferedFrac, y),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round,
                        )
                    }
                    // played — the brightest part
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

/**
 * The pause sign: two rounded bars. material-icons-core has no Pause glyph, and the
 * extended package is tens of megabytes for one icon, so it is drawn here.
 */
@Composable
internal fun PauseGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val barW = w * 0.24f
        val corner = CornerRadius(barW * 0.2f)
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(w * 0.2f, h * 0.14f),
            size = Size(barW, h * 0.72f),
            cornerRadius = corner,
        )
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(w * 0.56f, h * 0.14f),
            size = Size(barW, h * 0.72f),
            cornerRadius = corner,
        )
    }
}

/** Milliseconds → "1:07" / "1:02:03". */
internal fun clock(ms: Long): String {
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
internal fun HeartIcon(
    filled: Boolean,
    modifier: Modifier = Modifier,
) {
    val color = if (filled) WebColors.Heart else Color.White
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
internal fun SimilarIcon(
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
internal fun NoteIcon(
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
                            WebColors.Link,
                            shape = RoundedCornerShape(percent = 50),
                        )
                        .padding(horizontal = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (count > 99) "99+" else count.toString(),
                    color = WebColors.Bg,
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
internal fun noteWhen(ts: Double): String {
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
internal fun dateInputOf(ts: Double?): String {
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
internal fun normalizeDateInput(text: String): String? {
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
