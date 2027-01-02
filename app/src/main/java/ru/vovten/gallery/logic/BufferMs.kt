package ru.vovten.gallery.logic

/**
 * How much media the player keeps in reserve, in milliseconds.
 *
 * The thresholds are a duration of media, and a clip can be shorter than them:
 * a seven-second clip can never hold twelve seconds of reserve, so after one
 * stall the player would wait for data that does not exist.
 */
data class BufferMs(
    val keep: Int,
    val start: Int,
    val resume: Int,
)

/**
 * Buffer thresholds for a clip of [durationMs].
 *
 * A known length caps every threshold so the reserve is always reachable. An
 * unknown length (zero) keeps the defaults picked for the server's light copies:
 * six seconds before the first frame, twelve after a stall.
 */
fun bufferThresholds(durationMs: Long): BufferMs {
    if (durationMs <= 0) {
        return BufferMs(keep = 20_000, start = 6_000, resume = 12_000)
    }
    return BufferMs(
        keep = durationMs.coerceIn(6_000, 20_000).toInt(),
        start = (durationMs / 3).coerceIn(500, 6_000).toInt(),
        resume = (durationMs / 2).coerceIn(500, 12_000).toInt(),
    )
}
