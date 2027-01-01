package ru.volk.gallerymobile.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ru.volk.gallerymobile.ui.Lang
import java.util.TimeZone

/**
 * Геттеры моделей — тонкий слой над logic: телефон показывает то же, что
 * проверено в юнит-тестах форматирования, но ещё и с учётом языка.
 *
 * Здесь ловим ровно одну вещь: что модель ничего не считает по-своему. Любая
 * «своя» формула в модели — это второй формат того же размера на экране.
 */
class ModelsTest {

    private lateinit var tz: TimeZone

    @Before
    fun setUp() {
        Lang.set("ru")
        // Даты в тестах считаем в UTC: иначе результат зависит от пояса машины.
        tz = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    @After
    fun tearDown() {
        Lang.set("ru")
        TimeZone.setDefault(tz)
    }

    private fun photo(
        name: String? = null,
        path: String? = null,
        kind: String? = null,
        duration: Double? = null,
        size: Long? = null,
        width: Int? = null,
        height: Int? = null,
        w: Int? = null,
        h: Int? = null,
        date: String? = null,
        place: String? = null,
        lat: Double? = null,
        lon: Double? = null
    ) = Photo(
        name = name, path = path, kind = kind, duration = duration, size = size,
        width = width, height = height, w = w, h = h, date = date,
        place = place, lat = lat, lon = lon
    )

    @Test
    fun `title falls back to the file name and then to a stub`() {
        assertEquals("Поездка", Photo(title = "Поездка", name = "a.jpg").displayTitle)
        assertEquals("a.jpg", Photo(name = "a.jpg").displayTitle)
        assertEquals("Без названия", Photo().displayTitle)
    }

    @Test
    fun `video is recognised by kind or by extension`() {
        assertTrue(photo(kind = "video").isVideo)
        assertTrue(photo(name = "clip.MP4").isVideo)
        assertTrue(!photo(kind = "photo", name = "clip.mp4").isVideo)
        assertTrue(!photo(name = "a.jpg").isVideo)
        assertTrue(!photo().isVideo)
    }

    @Test
    fun `duration text is empty for photos`() {
        assertNull(photo().durationText)
        assertNull(photo(duration = 0.0).durationText)
        assertEquals("1:07", photo(duration = 67.4).durationText)
    }

    @Test
    fun `album comes from the path`() {
        assertEquals("public/2013", photo(path = "/photos/public/2013/IMG_1.jpg").album)
        assertNull(photo(path = "/photos/a.jpg").album)
        assertNull(photo().album)
    }

    @Test
    fun `pixels prefer width and height`() {
        assertEquals("1920×1080", photo(width = 1920, height = 1080).pixels)
        assertEquals("800×600", photo(w = 800, h = 600).pixels)
        assertNull(photo(width = 0, height = 0).pixels)
    }

    @Test
    fun `size text follows the language`() {
        assertEquals("2.0 МБ", photo(size = 2L * 1024 * 1024).sizeText)
        Lang.set("en")
        assertEquals("2.0 MB", photo(size = 2L * 1024 * 1024).sizeText)
        assertNull(photo().sizeText)
    }

    @Test
    fun `date text is dots and dateLong is words`() {
        assertEquals("29.11.2026", photo(date = "2026-11-29T20:20:40+00:00").dateText)
        assertNull(photo().dateText)
        assertEquals("29 ноября 2026", photo(date = "2026-11-29T20:20:40+00:00").dateLong)
        Lang.set("en")
        assertEquals("November 29, 2026", photo(date = "2026-11-29T20:20:40+00:00").dateLong)
    }

    @Test
    fun `dateLong survives junk`() {
        assertNull(photo().dateLong)
        assertEquals("мусор", photo(date = "мусор").dateLong)
        assertEquals("2026-13-01", photo(date = "2026-13-01").dateLong)
    }

    @Test
    fun `place text prefers the city and falls back to coordinates`() {
        assertEquals("Омск", photo(place = "Омск", lat = 54.9, lon = 73.3).placeText)
        assertEquals("54.9837, 73.3770", photo(lat = 54.9837, lon = 73.377).placeText)
        assertNull(photo().placeText)
        assertNull(photo(place = "   ").placeText)
    }

    @Test
    fun `only a real city is searchable`() {
        assertTrue(photo(place = "Омск").placeSearchable)
        assertTrue(!photo(lat = 54.9, lon = 73.3).placeSearchable)
        assertTrue(!photo().placeSearchable)
    }

    @Test
    fun `album list prefers albums over items`() {
        val both = VAlbumList(
            albums = listOf(VAlbum(id = 1, title = "A")),
            items = listOf(VAlbum(id = 2, title = "B"))
        )
        assertEquals(1L, both.list.single().id)

        val onlyItems = VAlbumList(items = listOf(VAlbum(id = 3, title = "C")))
        assertEquals(3L, onlyItems.list.single().id)

        assertTrue(VAlbumList().list.isEmpty())
    }

    @Test
    fun `album display name falls back to a stub`() {
        assertEquals("Рыбалка", VAlbum(title = "Рыбалка").displayName)
        // Пустое название — не «пустая строка в списке», а понятная подпись.
        assertEquals("Без названия", VAlbum().displayName)
        assertEquals("Без названия", VAlbum(title = "   ").displayName)
    }

    @Test
    fun `admin created text is a date and empty for zero`() {
        assertEquals("", AdminUser(createdAt = 0.0).createdText)
        assertEquals("01.01.2026", AdminUser(createdAt = 1767225600.0).createdText)
    }
}
