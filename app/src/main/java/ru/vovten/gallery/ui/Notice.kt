package ru.vovten.gallery.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * A short message in the middle of the screen — the only transient notice of the
 * app.
 *
 * It lives outside the Compose tree, so it can be raised from anywhere: a
 * gesture in the viewer, the share sheet, the settings. Bottom snackbars are
 * gone: that area holds filters and counters, and a message there reads as part
 * of the UI rather than as an answer from the server.
 */
object Notice {
    /** The current text; an empty string means nothing is shown. */
    var text by mutableStateOf("")

    /** Message number: the same text said twice shows up again. */
    var seq by mutableStateOf(0)
        private set

    fun say(message: String) {
        if (message.isBlank()) return
        text = message
        seq++
    }

    fun clear() {
        text = ""
    }
}
