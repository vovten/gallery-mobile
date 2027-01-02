package ru.vovten.gallery.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Grouping albums into folders.
 *
 * The rule is simple in words ("Новый год · 2009" and "Новый год · 2010" are one
 * folder) and comes with a dozen caveats in practice: we do not group short titles,
 * nor those with digits, and a single album inside a folder goes first. All of it is
 * checked here, without Android and without a phone.
 */
class AlbumTreeTest {
    // --- the folder key ---

    @Test
    fun `empty and blank titles have no key`() {
        assertEquals("", albumFolderKey(""))
        assertEquals("", albumFolderKey("   "))
        assertEquals("", albumFolderKey("\n\t"))
    }

    @Test
    fun `title without a separator is not folded`() {
        // "Отпуск" stands on its own; a folder of one album is an extra click.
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
        // The dot separator comes before the comma: the key is everything up to it.
        assertEquals("Новый год", albumFolderKey("Новый год · 2009, зима"))
        assertEquals("Крым", albumFolderKey("Крым, 2020 · лето"))
    }

    @Test
    fun `short keys are refused`() {
        // Two characters are no longer a header but a coincidence.
        assertEquals("", albumFolderKey("Юг · 2019"))
        assertEquals("", albumFolderKey("Я · 2019"))
        // Three characters are already fine: "Дом" is a header, "До" is not.
        assertEquals("Дом", albumFolderKey("Дом · 2019"))
    }

    @Test
    fun `digits are allowed when the key has letters`() {
        // "9 мая" is a title, not a random number: 9 мая 2017 and 9 мая 2022
        // must become one folder. Vova, 01.01.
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
        // Vova: "Аня" and "Аня 2" are one collection, there is no separator in the name.
        assertEquals("Аня", albumFolderKey("Аня 2"))
        assertEquals("Аня", albumFolderKey("Аня-2"))
        assertEquals("Аня", albumFolderKey("Аня №2"))
        assertEquals("Аня", albumFolderKey("Аня  12"))
        assertEquals("Питер", albumFolderKey("Питер 2020"))
    }

    @Test
    fun `a trailing number is not stripped after a separator`() {
        // With a separator the number stays in the header: this is "Год 2020", not "Год".
        assertEquals("Год 2020", albumFolderKey("Год 2020 · весна"))
        assertEquals("8 марта", albumFolderKey("8 марта · 2019"))
    }

    @Test
    fun `a key of digits only is refused`() {
        // A trailing year is cut off, while a header without letters does not become a folder.
        assertEquals("", albumFolderKey("2020"))
        assertEquals("", albumFolderKey(" 2020 "))
        assertEquals("", albumFolderKey("2020 2021"))
        // And "8 марта 2015" is a legitimate "8 марта" header.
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

    // --- laying out into folders ---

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
        // The main album goes first, the continuation after it.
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
        val out =
            albumFolders(
                listOf("Отпуск", "Новый год · 2009", "Работа", "Новый год · 2010"),
            )
        assertEquals(3, out.size)
        assertEquals(AlbumFolder("", listOf(0)), out[0])
        assertEquals(AlbumFolder("Новый год", listOf(1, 3)), out[1])
        assertEquals(AlbumFolder("", listOf(2)), out[2])
    }

    @Test
    fun `different cases make different folders`() {
        // "Новый год" and "новый год" are different headers: merging them is guessing.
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
        val titles =
            listOf(
                "Рыбалка",
                "Новый год · 2009",
                "Отпуск",
                "Новый год · 2010",
                "Рыбалка · 2",
                "Крым, 2020",
                "🎄 · 2019",
            )
        val out = albumFolders(titles)
        val seen = out.flatMap { it.indexes }.sorted()
        assertEquals(titles.indices.toList(), seen)
        assertTrue(out.all { it.indexes.isNotEmpty() })
    }

    @Test
    fun `folder keys never repeat in the output`() {
        val out =
            albumFolders(
                listOf("Новый год · 2009", "Новый год · 2010", "Новый год · 2011"),
            )
        val keys = out.map { it.key }.filter { it.isNotEmpty() }
        assertEquals(keys.distinct(), keys)
    }
}
