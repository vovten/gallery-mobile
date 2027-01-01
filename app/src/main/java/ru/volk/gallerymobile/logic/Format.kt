package ru.volk.gallerymobile.logic

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Форматирование чисел, размеров и дат — чистыми функциями.
 *
 * Раньше это лежало по разным экранам: `fmtNum` в AppRoot, `humanSize` в админке,
 * `fmtSizeRu` в папке дублей, а `sizeText` и `dateText` — геттерами моделей.
 * Четыре разных формата одного и того же размера — это четыре разных бага,
 * которые никто не проверяет. Здесь они собраны и покрыты тестами.
 *
 * Никаких android-импортов: файл компилируется и проверяется на обычной JVM.
 */

/** «12 345» — разряды через пробел. Знак минуса остаётся при числе. */
fun fmtNum(n: Int): String =
    n.toString().reversed().chunked(3).joinToString(" ").reversed()

/**
 * Размер для карточки файла: «31.1 МБ», «900 КБ», «512 Б».
 *
 * Единица переводится, поэтому `ru` приходит снаружи — формат не должен
 * зависеть от глобального состояния языка.
 */
fun sizeText(bytes: Long?, ru: Boolean): String? {
    if (bytes == null || bytes < 0) return null
    return when {
        bytes >= 1024L * 1024L ->
            String.format(Locale.US, "%.1f ", bytes / 1024.0 / 1024.0) + if (ru) "МБ" else "MB"
        bytes >= 1024L -> String.format(Locale.US, "%d ", bytes / 1024) + if (ru) "КБ" else "KB"
        else -> "$bytes " + if (ru) "Б" else "B"
    }
}

/**
 * Размер по-русски, с запятой: «31,1 МБ».
 *
 * Комментарий у прежней функции обещал запятую, а код печатал точку
 * (`Locale.US`) — расхождение убрано в пользу запятой: так читает человек.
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
    return if (i == 0) "${v.toLong()} ${units[i]}"
    else String.format(Locale.US, "%.1f", v).replace('.', ',') + " " + units[i]
}

/** Компактный размер для списков админки: «1.5 ГБ», «512 МБ», «900 КБ», «12 Б». */
fun humanSizeShort(bytes: Long): String {
    val gb = 1024.0 * 1024 * 1024
    return when {
        bytes >= gb -> String.format(Locale.US, "%.1f ГБ", bytes / gb)
        bytes >= 1024 * 1024 -> String.format(Locale.US, "%d МБ", bytes / (1024 * 1024))
        bytes >= 1024 -> String.format(Locale.US, "%d КБ", bytes / 1024)
        else -> "$bytes Б"
    }
}

/** «1:07» или «1:02:03» — то же, что в вебе. null, если длительности нет. */
fun durationText(seconds: Double?): String? {
    if (seconds == null) return null
    val sec = seconds.toInt()
    if (sec <= 0) return null
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%d:%02d", m, s)
}

/** «2026-11-29T20:20:40+00:00» → «29.11.2026». Не разобрали — отдаём кусок до «T». */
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

/** Дата создания учётки из секунд UNIX: «01.01.2027». Ноль — пустая строка. */
fun createdText(createdAtSec: Double): String {
    if (createdAtSec <= 0.0) return ""
    val d = Date((createdAtSec * 1000L).toLong())
    return SimpleDateFormat("dd.MM.yyyy", Locale.US).format(d)
}

/** «54.9837, 73.3770» — координаты одной строкой. Нет пары — нет строки. */
fun coordsText(lat: Double?, lon: Double?): String? {
    if (lat == null || lon == null) return null
    return String.format(Locale.US, "%.4f, %.4f", lat, lon)
}

/**
 * «1920×1080». Ширина с высотой бывают в двух полях: `width/height` и
 * `w/h` — старый и новый бэкенд. Ноль и отрицательные не показываем.
 */
fun pixelsText(width: Int?, height: Int?, w: Int?, h: Int?): String? {
    val ww = width ?: w
    val hh = height ?: h
    return if (ww != null && hh != null && ww > 0 && hh > 0) "$ww×$hh" else null
}

/**
 * Альбом (папка) файла из полного пути: `/photos/public/2013/IMG_1.jpg` →
 * «public/2013», `/photos/user/vovten/sync/a.jpg` → «user/vovten/sync».
 *
 * Первый сегмент (`photos`) отбрасывается, имя файла тоже; корень (`public`,
 * `user`) остаётся частью ключа — иначе альбомы разных корней слиплись бы.
 * Путь короче трёх сегментов альбомом не считается.
 */
fun albumFromPath(path: String?): String? {
    if (path == null) return null
    val parts = path.trim('/').split('/').filter { it.isNotEmpty() }
    if (parts.size < 3) return null
    // Три сегмента и больше гарантируют непустой остаток: если файл лежит прямо
    // в корне, альбома нет и мы сюда не дошли.
    return parts.drop(1).dropLast(1).joinToString("/")
}

/** Расширения, которые сервер считает видео (совпадает с VID_EXTS в app.py). */
val VIDEO_EXTS: Set<String> = setOf(
    "mp4", "m4v", "mov", "avi", "mkv", "webm", "3gp", "3g2", "mpg", "mpeg",
    "wmv", "flv", "ts", "mts", "m2ts", "ogv"
)

/**
 * Видео ли это. Поле `kind` приходит с сервера, но старые версии бэкенда его
 * не отдают — тогда остаётся расширение файла.
 */
fun isVideoKind(kind: String?, name: String?, path: String?): Boolean {
    if (kind == "video") return true
    if (kind != null) return false
    val ext = (name ?: path ?: "").substringAfterLast('.', "").lowercase(Locale.US)
    return ext in VIDEO_EXTS
}
