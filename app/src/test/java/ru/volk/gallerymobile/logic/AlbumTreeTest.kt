package ru.volk.gallerymobile.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Группировка альбомов по папкам.
 *
 * Правило простое на словах («Новый год · 2009» и «Новый год · 2010» — одна
 * папка) и с десятком оговорок на деле: короткие названия не группируем, с
 * цифрами — тоже, одиночный альбом внутри папки встаёт первым. Всё это
 * проверяется здесь, без Android и без телефона.
 */
class AlbumTreeTest {

    // --- ключ папки ---

    @Test
    fun `empty and blank titles have no key`() {
        assertEquals("", albumFolderKey(""))
        assertEquals("", albumFolderKey("   "))
        assertEquals("", albumFolderKey("\n\t"))
    }

    @Test
    fun `title without a separator is not folded`() {
        // «Отпуск» — сам по себе; папка из одного альбома это лишний клик.
        assertEquals("", albumFolderKey("Отпуск"))
        assertEquals("", albumFolderKey("Сахалин"))
    }

    @Test
    fun `title before the middle dot becomes the key`() {
        assertEquals("Новый год", albumFolderKey("Новый год · 2009"))
        assertEquals("Новый год", albumFolderKey("Новый год·2010"))
        assertEquals("Новый год", albumFolderKey("  Новый год  ·  2009  "))
    }

    @Test
    fun `title before the comma becomes the key`() {
        assertEquals("Санкт-Петербург", albumFolderKey("Санкт-Петербург, 5–11 августа 2022"))
        assertEquals("Крым", albumFolderKey("Крым, море"))
    }

    @Test
    fun `the first separator wins`() {
        // Точка-разделитель раньше запятой: ключ — до неё.
        assertEquals("Новый год", albumFolderKey("Новый год · 2009, зима"))
        assertEquals("Крым", albumFolderKey("Крым, 2020 · лето"))
    }

    @Test
    fun `short keys are refused`() {
        // Два символа — уже не шапка, а случайное совпадение.
        assertEquals("", albumFolderKey("Юг · 2019"))
        assertEquals("", albumFolderKey("Я · 2019"))
        // Три символа — уже можно: «Дом» это шапка, «До» — нет.
        assertEquals("Дом", albumFolderKey("Дом · 2019"))
    }

    @Test
    fun `digits are allowed when the key has letters`() {
        // «9 мая» — название, а не случайное число: 9 мая 2017 и 9 мая 2022
        // должны стать одной папкой. Вова, 01.01.
        assertEquals("9 мая", albumFolderKey("9 мая 2017"))
        assertEquals("8 марта", albumFolderKey("8 марта · 2019"))
        assertEquals("Год 2020", albumFolderKey("Год 2020 · весна"))
    }

    @Test
    fun `keys without letters are refused`() {
        assertEquals("", albumFolderKey("🎄🎄🎄 · 2019"))
        assertEquals("", albumFolderKey("*** · 2019"))
        assertEquals("", albumFolderKey("123 · 2019"))
    }

    @Test
    fun `key keeps a hyphenated name intact`() {
        assertEquals("Санкт-Петербург", albumFolderKey("Санкт-Петербург · белые ночи"))
    }

    @Test
    fun `a trailing number makes the key`() {
        // Вова: «Аня» и «Аня 2» — одна подборка, разделителя в имени нет.
        assertEquals("Аня", albumFolderKey("Аня 2"))
        assertEquals("Аня", albumFolderKey("Аня-2"))
        assertEquals("Аня", albumFolderKey("Аня №2"))
        assertEquals("Аня", albumFolderKey("Аня  12"))
        assertEquals("Питер", albumFolderKey("Питер 2020"))
    }

    @Test
    fun `a trailing number is not stripped after a separator`() {
        // С разделителем номер остаётся в шапке: это «Год 2020», а не «Год».
        assertEquals("Год 2020", albumFolderKey("Год 2020 · весна"))
        assertEquals("8 марта", albumFolderKey("8 марта · 2019"))
    }

    @Test
    fun `a key of digits only is refused`() {
        // Год в хвосте отрезается, а шапка без букв папкой не становится.
        assertEquals("", albumFolderKey("2020"))
        assertEquals("", albumFolderKey(" 2020 "))
        assertEquals("", albumFolderKey("2020 2021"))
        // А «8 марта 2015» — законная шапка «8 марта».
        assertEquals("8 марта", albumFolderKey("8 марта 2015"))
    }

    @Test
    fun `9 may albums share one folder`() {
        val out = albumFolders(listOf("9 мая 2017", "9 мая 2022"))
        assertEquals(1, out.size)
        assertEquals("9 мая", out[0].key)
        assertEquals(listOf(0, 1), out[0].indexes)
    }

    @Test
    fun `several trailing numbers share one folder`() {
        val out = albumFolders(listOf("Аня", "Аня 2", "Аня 3"))
        assertEquals(1, out.size)
        assertEquals("Аня", out[0].key)
        assertEquals(listOf(0, 1, 2), out[0].indexes)
    }

    @Test
    fun `a numbered sequel joins even when the base album comes later`() {
        val out = albumFolders(listOf("Аня 2", "Отпуск", "Аня"))
        assertEquals(2, out.size)
        assertEquals(AlbumFolder("Аня", listOf(2, 0)), out[0])
        assertEquals(AlbumFolder("", listOf(1)), out[1])
    }

    // --- раскладка по папкам ---

    @Test
    fun `no albums means no folders`() {
        assertEquals(emptyList<AlbumFolder>(), albumFolders(emptyList()))
    }

    @Test
    fun `single ungrouped album stays a row`() {
        assertEquals(listOf(AlbumFolder("", listOf(0))), albumFolders(listOf("Отпуск")))
    }

    @Test
    fun `albums with the same key share a folder`() {
        val out = albumFolders(listOf("Новый год · 2009", "Новый год · 2010"))
        assertEquals(1, out.size)
        assertEquals("Новый год", out[0].key)
        assertEquals(listOf(0, 1), out[0].indexes)
    }

    @Test
    fun `an album named exactly like the key joins its folder first`() {
        val out = albumFolders(listOf("Рыбалка · 2", "Рыбалка"))
        assertEquals(1, out.size)
        assertEquals("Рыбалка", out[0].key)
        // Главный альбом встаёт первым, продолжение — за ним.
        assertEquals(listOf(1, 0), out[0].indexes)
    }

    @Test
    fun `an album named like the key does not create a second folder`() {
        val out = albumFolders(listOf("Рыбалка", "Рыбалка · 2", "Рыбалка · 3"))
        assertEquals(1, out.size)
        assertEquals(listOf(0, 1, 2), out[0].indexes)
    }

    @Test
    fun `server order is preserved`() {
        val out = albumFolders(
            listOf("Отпуск", "Новый год · 2009", "Работа", "Новый год · 2010")
        )
        assertEquals(3, out.size)
        assertEquals(AlbumFolder("", listOf(0)), out[0])
        assertEquals(AlbumFolder("Новый год", listOf(1, 3)), out[1])
        assertEquals(AlbumFolder("", listOf(2)), out[2])
    }

    @Test
    fun `different cases make different folders`() {
        // «Новый год» и «новый год» — разные шапки: сливать их значит угадывать.
        val out = albumFolders(listOf("Новый год · 2009", "новый год · 2010"))
        assertEquals(2, out.size)
        assertEquals("Новый год", out[0].key)
        assertEquals("новый год", out[1].key)
    }

    @Test
    fun `a lone album keeps its own row when it has no folder`() {
        val out = albumFolders(listOf("Крым, 2020", "Отпуск", "Крым, 2021"))
        assertEquals(2, out.size)
        assertEquals(AlbumFolder("Крым", listOf(0, 2)), out[0])
        assertEquals(AlbumFolder("", listOf(1)), out[1])
    }

    @Test
    fun `repeated identical titles stay separate rows`() {
        val out = albumFolders(listOf("Отпуск", "Отпуск"))
        assertEquals(2, out.size)
        assertEquals(listOf(0), out[0].indexes)
        assertEquals(listOf(1), out[1].indexes)
    }

    @Test
    fun `every album appears exactly once`() {
        val titles = listOf(
            "Рыбалка", "Новый год · 2009", "Отпуск", "Новый год · 2010",
            "Рыбалка · 2", "Крым, 2020", "🎄 · 2019"
        )
        val out = albumFolders(titles)
        val seen = out.flatMap { it.indexes }.sorted()
        assertEquals(titles.indices.toList(), seen)
        assertTrue(out.all { it.indexes.isNotEmpty() })
    }

    @Test
    fun `folder keys never repeat in the output`() {
        val out = albumFolders(
            listOf("Новый год · 2009", "Новый год · 2010", "Новый год · 2011")
        )
        val keys = out.map { it.key }.filter { it.isNotEmpty() }
        assertEquals(keys.distinct(), keys)
    }
}
