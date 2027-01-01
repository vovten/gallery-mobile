package ru.vovten.gallery.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * The shared "Saving…" pill for the whole app.
 *
 * It is counted by the network layer
 * ([ru.vovten.gallery.data.SavingInterceptor]), not by a screen: any request that
 * writes something to the server bumps the counter. So the pill also shows up
 * where someone would have forgotten it: favourites, hiding, photo dates,
 * albums, accounts, settings, faces.
 *
 * It stays visible for at least [MIN_MS]: otherwise a fast answer makes it blink
 * and nobody can tell whether anything was saved. Vova asked for 1.5–2 seconds —
 * we take 1.8.
 */
object Saving {
    const val MIN_MS = 1800L

    /** How many writes are in flight right now. */
    var pending by mutableStateOf(0)
        private set

    /** What the pill says: "Saving…" or "Deleting…". */
    var label by mutableStateOf("Сохранение…")
        private set

    /** Visibility is computed by [SavingOverlay] — the coroutine and time live there. */
    var visible by mutableStateOf(false)
        internal set

    fun begin(text: String) {
        if (pending == 0) label = text
        pending++
    }

    fun end() {
        if (pending > 0) pending--
    }
}

/** The pill with a spinner — shown both by the overlay and by dialogs. */
@Composable
fun SavingPill(modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(WebColors.Panel2)
            .border(1.dp, WebColors.Line, RoundedCornerShape(10.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(
            color = WebColors.Accent,
            strokeWidth = 2.dp,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(Saving.label, color = WebColors.Text, fontSize = 13.sp)
    }
}

/**
 * A layer above the whole app. Placed as the last child of the root Box: the
 * pill is always in the centre of the active screen and takes no taps (a Box
 * without gesture handlers has no pointer input).
 */
@Composable
fun SavingOverlay(modifier: Modifier = Modifier) {
    // Until when the pill must stay up: counted from the start of the write, not
    // from its end, or a series of quick edits would blink on every one.
    var until by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Saving.pending) {
        if (Saving.pending > 0) {
            val now = SystemClock.uptimeMillis()
            if (now + Saving.MIN_MS > until) until = now + Saving.MIN_MS
            Saving.visible = true
        } else if (Saving.visible) {
            val left = until - SystemClock.uptimeMillis()
            if (left > 0) delay(left)
            if (Saving.pending == 0) Saving.visible = false
        }
    }

    if (Saving.visible) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { SavingPill() }
    }
}
