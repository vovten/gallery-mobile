package ru.volk.gallerymobile.logic

/**
 * Папки альбомов в списке: «Новый год · 2009» и «Новый год · 2010» показываются
 * одной раскрывающейся папкой «Новый год», а «Отпуск», «Работа» остаются строками.
 *
 * Функции чистые и работают со списком названий, а не с моделями: список
 * альбомов приходит от сервера, но правило группировки — это про текст, и
 * проверять его надо без Android. Индексы возвращаются вместо самих объектов,
 * чтобы вызывающий код сам решил, что показывать.
 */

/** Папка: ключ-шапка и индексы альбомов в исходном списке (порядок сервера). */
data class AlbumFolder(val key: String, val indexes: List<Int>)

/**
 * Шапка названия: «Новый год · 2009» → «Новый год»,
 * «Санкт-Петербург, 5–11 августа 2022» → «Санкт-Петербург».
 *
 * Пусто — в папку не собирать: короткие шапки (< 3 символов) и названия без
 * букв (одни цифры или эмодзи) остаются отдельными строками. Цифры в шапке
 * разрешены: «9 мая 2017» и «9 мая 2022» — это одна папка «9 мая», а не мусор.
 * Уже короткое название без разделителя («Отпуск») тоже пусто: папка из одного
 * альбома — лишний клик.
 */
fun albumFolderKey(title: String): String {
    val text = title.trim()
    if (text.isEmpty()) return ""
    val cut0 = text.substringBefore('·').substringBefore(',').trim()
    // «Аня 2» → «Аня»: число в хвосте — номер продолжения подборки, а не часть
    // имени. Только когда разделителя нет: «Год 2020 · весна» — это не «Год»,
    // а «8 марта 2015» — не «8 марта».
    val cut = if (cut0 == text) cut0.replace(TAIL_NUMBER, "").trim() else cut0
    if (cut.length < 3 || cut == text) return ""
    // Цифры в шапке разрешены: «9 мая» — это название, а не случайное число.
    // Отсекаем только шапки без букв вообще («2020», «123»).
    if (cut.none { it.isLetter() }) return ""
    return cut
}

/** Хвостовой номер с любым разделителем: «Аня 2», «Аня-2», «Аня №2». */
private val TAIL_NUMBER = Regex("[\\s\\-–—№#]*\\d+$")

/**
 * Раскладываем альбомы по папкам, сохраняя порядок сервера.
 *
 * Альбом, чьё имя совпало с шапкой («Рыбалка» и «Рыбалка · 2»), уезжает в ту же
 * папку и встаёт в ней первым — он «главный», остальные его продолжения.
 */
fun albumFolders(titles: List<String>): List<AlbumFolder> {
    val byKey = linkedMapOf<String, MutableList<Int>>()
    titles.forEachIndexed { i, title ->
        val key = albumFolderKey(title)
        if (key.isNotEmpty()) byKey.getOrPut(key) { mutableListOf() }.add(i)
    }

    // Одиночка, чьё имя целиком совпало с шапкой другой папки, — внутрь неё.
    titles.forEachIndexed { i, title ->
        if (albumFolderKey(title).isNotEmpty()) return@forEachIndexed
        byKey[title]?.let { it.add(0, i) }
    }

    val out = mutableListOf<AlbumFolder>()
    val done = mutableSetOf<String>()
    titles.forEachIndexed { i, title ->
        val key = albumFolderKey(title)
        val folderKey = when {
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
