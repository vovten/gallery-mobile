package ru.vovten.gallery.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Pull-to-refresh: a small spinner in the middle of the screen.
 *
 * The stock PullRefreshIndicator draws a ring at the top edge — it blinks for
 * half a frame or overlaps the header, so Vova asked to drop it. The gesture
 * stays the same (rememberPullRefreshState), just without its own ring.
 */
object Refresh {
    /** The minimum time the spinner stays up, so it does not flash for one frame. */
    const val MIN_MS = 1500L
}

/**
 * Shows "refreshing" for at least [minMs] from the start: otherwise a fast
 * answer (the server is local and replies in 100 ms) made the ring blink and
 * look like a swipe that did nothing.
 */
@Composable
fun rememberHeldRefreshing(
    raw: Boolean,
    minMs: Long = Refresh.MIN_MS,
): Boolean {
    var shownAt by remember { mutableStateOf(0L) }
    var held by remember { mutableStateOf(false) }
    LaunchedEffect(raw) {
        if (raw) {
            if (!held) {
                shownAt = System.currentTimeMillis()
                held = true
            }
        } else if (held) {
            val left = minMs - (System.currentTimeMillis() - shownAt)
            if (left > 0L) delay(left)
            held = false
        }
    }
    return held || raw
}

/**
 * The spinner in the middle. It takes no taps: a Box without gesture handlers
 * lets touches through to the list below, so scrolling keeps working while the
 * refresh runs.
 */
@Composable
fun RefreshSpinner(
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!visible) return
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            color = WebColors.Accent,
            strokeWidth = 2.dp,
            modifier = Modifier.size(34.dp),
        )
    }
}
