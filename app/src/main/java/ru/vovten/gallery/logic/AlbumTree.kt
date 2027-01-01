package ru.vovten.gallery.logic

/*
 * Album folders in a list: "Новый год · 2009" and "Новый год · 2010" collapse into
 * one expandable folder "Новый год", while "Отпуск" and "Работа" stay as rows.
 *
 * The functions are pure and work on titles rather than models: the album list
 * comes from the server, but the grouping rule is about text, so it must be
 * testable without Android. Indexes come back instead of objects, leaving it to
 * the caller to decide what to render.
 */

/** A folder: the header key and the album indexes in the source list (server order). */
data class AlbumFolder(val key: String, val indexes: List<Int>)

/**
 * The header of a title: "Новый год · 2009" → "Новый год",
 * "Санкт-Петербург, 5–11 августа 2022" → "Санкт-Петербург".
 *
 * Empty means "do not fold": short headers (under 3 characters) and titles with
 * no letters at all (digits or emoji only) stay as separate rows. Digits in a
 * header are fine: "9 мая 2017" and "9 мая 2022" are one folder "9 мая", not
 * junk. A title that is already short and has no separator ("Отпуск") is empty
 * too: a folder of one album costs an extra click.
 */
fun albumFolderKey(title: String): String {
    val text = title.trim()
    if (text.isEmpty()) return ""
    val cut0 = text.substringBefore('·').substringBefore(',').trim()
    // "Аня 2" → "Аня": a trailing number is the sequel of a series, not part of
    // the name. Only when there is no separator: "Год 2020 · весна" is not
    // "Год", and "8 марта 2015" is not "8 марта".
    val cut = if (cut0 == text) cut0.replace(TAIL_NUMBER, "").trim() else cut0
    if (cut.length < 3 || cut == text) return ""
    // Digits in a header are allowed: "9 мая" is a name, not a random number.
    // Only headers with no letters at all ("2020", "123") are rejected.
    if (cut.none { it.isLetter() }) return ""
    return cut
}

/** A trailing number with any separator: "Аня 2", "Аня-2", "Аня №2". */
private val TAIL_NUMBER = Regex("[\\s\\-–—№#]*\\d+$")

/**
 * Spread albums into folders, keeping the server order.
 *
 * An album whose title equals the header ("Рыбалка" next to "Рыбалка · 2") goes
 * into that same folder and stands first there: it is the base one, the others
 * are its sequels.
 */
fun albumFolders(titles: List<String>): List<AlbumFolder> {
    val byKey = linkedMapOf<String, MutableList<Int>>()
    titles.forEachIndexed { i, title ->
        val key = albumFolderKey(title)
        if (key.isNotEmpty()) byKey.getOrPut(key) { mutableListOf() }.add(i)
    }

    // A lone album whose title matches another folder's header — move it inside.
    titles.forEachIndexed { i, title ->
        if (albumFolderKey(title).isNotEmpty()) return@forEachIndexed
        byKey[title]?.let { it.add(0, i) }
    }

    val out = mutableListOf<AlbumFolder>()
    val done = mutableSetOf<String>()
    titles.forEachIndexed { i, title ->
        val key = albumFolderKey(title)
        val folderKey =
            when {
                title in byKey -> title
                key.isNotEmpty() && key in byKey -> key
                else -> ""
            }
        if (folderKey.isEmpty()) {
            out += AlbumFolder("", listOf(i))
        } else if (done.add(folderKey)) {
            out += AlbumFolder(folderKey, byKey.getValue(folderKey))
        }
    }
    return out
}
