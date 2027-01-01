package ru.vovten.gallery.logic

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * Number, size and date formatting as pure functions.
 *
 * It used to live across screens: `fmtNum` in AppRoot, `humanSize` in the admin
 * panel, `fmtSizeRu` in the duplicates pane, and `sizeText`/`dateText` as model
 * getters. Four different formats for the same size are four different bugs that
 * nobody checks. Here they are gathered and covered by tests.
 *
 * No android imports: the file compiles and runs on a plain JVM.
 */

/** "12 345" — thousands separated by a space. A minus sign stays with the number. */
fun fmtNum(n: Int): String = n.toString().reversed().chunked(3).joinToString(" ").reversed()

/**
 * A size for a file card: "31.1 MB", "900 KB", "512 B".
 *
 * The unit is translated, so `ru` comes from outside: the format must not depend
 * on global language state.
 */
fun sizeText(
    bytes: Long?,
    ru: Boolean,
): String? {
    if (bytes == null || bytes < 0) return null
    return when {
        bytes >= 1024L * 1024L ->
            String.format(Locale.US, "%.1f ", bytes / 1024.0 / 1024.0) + if (ru) "МБ" else "MB"
        bytes >= 1024L -> String.format(Locale.US, "%d ", bytes / 1024) + if (ru) "КБ" else "KB"
        else -> "$bytes " + if (ru) "Б" else "B"
    }
}

/**
 * A size in Russian, with a decimal comma: "31,1 МБ".
 *
 * The old comment promised a comma while the code printed a dot (`Locale.US`) —
 * the mismatch is settled in favour of the comma: that is how people read it.
 */
fun humanSizeRu(bytes: Long): String {
    if (bytes <= 0) return "0 Б"
    var v = bytes.toDouble()
    val units = listOf("Б", "КБ", "МБ", "ГБ", "ТБ")
    var i = 0
    while (v >= 1024 && i < units.size - 1) {
        v /= 1024
        i++
    }
    return if (i == 0) {
        "${v.toLong()} ${units[i]}"
    } else {
        String.format(Locale.US, "%.1f", v).replace('.', ',') + " " + units[i]
    }
}

/** A compact size for admin lists: "1.5 GB", "512 MB", "900 KB", "12 B". */
fun humanSizeShort(bytes: Long): String {
    val gb = 1024.0 * 1024 * 1024
    return when {
        bytes >= gb -> String.format(Locale.US, "%.1f ГБ", bytes / gb)
        bytes >= 1024 * 1024 -> String.format(Locale.US, "%d МБ", bytes / (1024 * 1024))
        bytes >= 1024 -> String.format(Locale.US, "%d КБ", bytes / 1024)
        else -> "$bytes Б"
    }
}

/** "1:07" or "1:02:03" — same as the web. null when there is no duration. */
fun durationText(seconds: Double?): String? {
    if (seconds == null) return null
    val sec = seconds.toInt()
    if (sec <= 0) return null
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%d:%02d", m, s)
    }
}

/** "2026-11-29T20:20:40+00:00" → "29.11.2026". Unparsed — return the part before "T". */
fun dateDots(iso: String?): String? {
    if (iso == null) return null
    val datePart = iso.substringBefore('T')
    val parts = datePart.split('-')
    return if (parts.size == 3 && parts.all { it.isNotEmpty() }) {
        "${parts[2]}.${parts[1]}.${parts[0]}"
    } else {
        datePart
    }
}

/** Account creation date from UNIX seconds: "01.01.2027". Zero — an empty string. */
fun createdText(createdAtSec: Double): String {
    if (createdAtSec <= 0.0) return ""
    val d = Date((createdAtSec * 1000L).toLong())
    return SimpleDateFormat("dd.MM.yyyy", Locale.US).format(d)
}

/** "54.9837, 73.3770" — coordinates in one line. No pair — no line. */
fun coordsText(
    lat: Double?,
    lon: Double?,
): String? {
    if (lat == null || lon == null) return null
    return String.format(Locale.US, "%.4f, %.4f", lat, lon)
}

/**
 * "1920×1080". Width and height come in two fields: `width/height` and `w/h` —
 * the old and the new backend. Zero and negative values are hidden.
 */
fun pixelsText(
    width: Int?,
    height: Int?,
    w: Int?,
    h: Int?,
): String? {
    val ww = width ?: w
    val hh = height ?: h
    return if (ww != null && hh != null && ww > 0 && hh > 0) "$ww×$hh" else null
}

/**
 * The album (folder) of a file from its full path:
 * `/photos/public/2013/IMG_1.jpg` → "public/2013",
 * `/photos/user/vovten/sync/a.jpg` → "user/vovten/sync".
 *
 * The first segment (`photos`) is dropped, the file name as well; the root
 * (`public`, `user`) stays part of the key — otherwise albums of different roots
 * would merge. A path shorter than three segments is not an album.
 */
fun albumFromPath(path: String?): String? {
    if (path == null) return null
    val parts = path.trim('/').split('/').filter { it.isNotEmpty() }
    if (parts.size < 3) return null
    // Three segments or more guarantee a non-empty remainder: a file sitting
    // directly in a root has no album, and we never get here.
    return parts.drop(1).dropLast(1).joinToString("/")
}

/** Extensions the server treats as video (matches VID_EXTS in app.py). */
val VIDEO_EXTS: Set<String> =
    setOf(
        "mp4",
        "m4v",
        "mov",
        "avi",
        "mkv",
        "webm",
        "3gp",
        "3g2",
        "mpg",
        "mpeg",
        "wmv",
        "flv",
        "ts",
        "mts",
        "m2ts",
        "ogv",
    )

/**
 * Whether this is a video. The `kind` field comes from the server, but older
 * backend versions do not send it — then the file extension decides.
 */
fun isVideoKind(
    kind: String?,
    name: String?,
    path: String?,
): Boolean {
    if (kind == "video") return true
    if (kind != null) return false
    val ext = (name ?: path ?: "").substringAfterLast('.', "").lowercase(Locale.US)
    return ext in VIDEO_EXTS
}
