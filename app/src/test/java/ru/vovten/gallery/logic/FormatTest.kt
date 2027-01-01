package ru.vovten.gallery.logic

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.TimeZone

/**
 * Formatting is the most visible part of the interface and the cheapest to check: a
 * string in, a string out. There used to be four versions of these functions across
 * the screens, and each counted the size its own way.
 */
class FormatTest {

    private lateinit var tz: TimeZone

    @Before
    fun setUp() {
        // We count dates in UTC: otherwise the test depends on the machine's time zone.
        tz = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(tz)
    }

    // --- fmtNum: digit groups with a space ---

    @Test
    fun `fmtNum leaves short numbers alone`() {
        assertEquals("0", fmtNum(0))
        assertEquals("7", fmtNum(7))
        assertEquals("999", fmtNum(999))
    }

    @Test
    fun `fmtNum groups thousands`() {
        assertEquals("1 000", fmtNum(1000))
        assertEquals("1 234", fmtNum(1234))
        assertEquals("12 345", fmtNum(12345))
        assertEquals("1 234 567", fmtNum(1234567))
    }

    @Test
    fun `fmtNum keeps minus in front of the number`() {
        assertEquals("-1 234", fmtNum(-1234))
        assertEquals("-1 000", fmtNum(-1000))
        assertEquals("-7", fmtNum(-7))
    }

    @Test
    fun `fmtNum handles int bounds`() {
        assertEquals("2 147 483 647", fmtNum(Int.MAX_VALUE))
        assertEquals("-2 147 483 648", fmtNum(Int.MIN_VALUE))
    }

    // --- sizeText: the size in a file card ---

    @Test
    fun `sizeText is null when there is no size`() {
        assertNull(sizeText(null, true))
        assertNull(sizeText(-1L, true))
    }

    @Test
    fun `sizeText uses bytes below one kilobyte`() {
        assertEquals("0 Б", sizeText(0, true))
        assertEquals("1023 Б", sizeText(1023, true))
        assertEquals("1023 B", sizeText(1023, false))
    }

    @Test
    fun `sizeText switches to kilobytes and megabytes`() {
        assertEquals("1 КБ", sizeText(1024, true))
        assertEquals("2 КБ", sizeText(2048, true))
        assertEquals("1.0 МБ", sizeText(1024L * 1024, true))
        assertEquals("2.0 МБ", sizeText(2L * 1024 * 1024, true))
        assertEquals("2.0 MB", sizeText(2L * 1024 * 1024, false))
        assertEquals("2 KB", sizeText(2048, false))
        assertEquals("18 B", sizeText(18, false))
    }

    @Test
    fun `sizeText does not switch to gigabytes`() {
        // The card shows "1024.0 МБ", not "1.0 ГБ": that is how it was and how people are used to it.
        assertEquals("1024.0 МБ", sizeText(1024L * 1024 * 1024, true))
    }

    // --- humanSizeRu: the size in Russian, with a comma ---

    @Test
    fun `humanSizeRu keeps zero and negatives as zero`() {
        assertEquals("0 Б", humanSizeRu(0))
        assertEquals("0 Б", humanSizeRu(-5))
    }

    @Test
    fun `humanSizeRu prints whole bytes without fraction`() {
        assertEquals("512 Б", humanSizeRu(512))
    }

    @Test
    fun `humanSizeRu uses a comma as the decimal separator`() {
        assertEquals("1,0 КБ", humanSizeRu(1024))
        assertEquals("1,5 КБ", humanSizeRu(1536))
        assertEquals("1,0 МБ", humanSizeRu(1024L * 1024))
    }

    @Test
    fun `humanSizeRu walks up to terabytes and stops there`() {
        assertEquals("1,0 ГБ", humanSizeRu(1024L * 1024 * 1024))
        assertEquals("1,0 ТБ", humanSizeRu(1024L * 1024 * 1024 * 1024))
        // Above a terabyte there are no units — the number just grows.
        assertEquals("2048,0 ТБ", humanSizeRu(2048L * 1024 * 1024 * 1024 * 1024))
    }

    // --- humanSizeShort: compact, for the admin lists ---

    @Test
    fun `humanSizeShort picks a unit and a format`() {
        assertEquals("12 Б", humanSizeShort(12))
        assertEquals("900 КБ", humanSizeShort(900L * 1024))
        assertEquals("512 МБ", humanSizeShort(512L * 1024 * 1024))
        assertEquals("1.5 ГБ", humanSizeShort(3L * 1024 * 1024 * 1024 / 2))
    }

    @Test
    fun `humanSizeShort rounds megabytes down to whole numbers`() {
        // 1.9 МБ is shown as "1 МБ": in a list the order matters more than precision.
        assertEquals("1 МБ", humanSizeShort(2L * 1024 * 1024 - 1))
    }

    // --- durationText: the duration of a clip ---

    @Test
    fun `durationText is null for missing or zero duration`() {
        assertNull(durationText(null))
        assertNull(durationText(0.0))
        assertNull(durationText(-3.0))
    }

    @Test
    fun `durationText prints minutes and seconds`() {
        assertEquals("0:59", durationText(59.9))
        assertEquals("1:00", durationText(60.0))
        assertEquals("1:07", durationText(67.4))
        assertEquals("59:59", durationText(3599.0))
    }

    @Test
    fun `durationText adds hours when needed`() {
        assertEquals("1:00:00", durationText(3600.0))
        assertEquals("1:02:03", durationText(3723.0))
        assertEquals("12:34:56", durationText(45296.0))
    }

    // --- dateDots / createdText ---

    @Test
    fun `dateDots turns iso date into dots`() {
        assertEquals("29.11.2026", dateDots("2026-11-29T20:20:40+00:00"))
        assertEquals("29.11.2026", dateDots("2026-11-29"))
    }

    @Test
    fun `dateDots returns junk as is`() {
        assertNull(dateDots(null))
        assertEquals("", dateDots(""))
        assertEquals("мусор", dateDots("мусор"))
        assertEquals("2026-11", dateDots("2026-11"))
        // An empty part is also "not parsed": we give it as is, not as "29..2026".
        assertEquals("2026--29", dateDots("2026--29"))
        assertEquals("2026-11-", dateDots("2026-11-"))
    }

    @Test
    fun `createdText formats unix seconds`() {
        assertEquals("", createdText(0.0))
        assertEquals("", createdText(-1.0))
        // 2026-01-01 and 2027-01-01 in UTC — we check that we count the date itself.
        assertEquals("01.01.2026", createdText(1767225600.0))
        assertEquals("01.01.2027", createdText(1798761600.0))
    }

    // --- coordsText / pixelsText ---

    @Test
    fun `coordsText prints four decimals after the point`() {
        assertEquals("54.9837, 73.3770", coordsText(54.9837, 73.377))
        assertEquals("1.2346, 2.3457", coordsText(1.23456, 2.34567))
    }

    @Test
    fun `coordsText needs both numbers`() {
        assertNull(coordsText(null, 73.377))
        assertNull(coordsText(54.9837, null))
        assertNull(coordsText(null, null))
    }

    @Test
    fun `pixelsText prefers the new field names`() {
        assertEquals("1920×1080", pixelsText(1920, 1080, 100, 100))
        assertEquals("1920×1080", pixelsText(null, null, 1920, 1080))
        assertEquals("1920×1080", pixelsText(1920, null, null, 1080))
    }

    @Test
    fun `pixelsText refuses zero and negative sides`() {
        assertNull(pixelsText(0, 1080, null, null))
        assertNull(pixelsText(-5, 1080, null, null))
        assertNull(pixelsText(1920, 0, null, null))
        assertNull(pixelsText(null, null, null, null))
    }

    // --- albumFromPath ---

    @Test
    fun `albumFromPath keeps root and folders, drops the file name`() {
        assertEquals("public/2013", albumFromPath("/photos/public/2013/IMG_1.jpg"))
        assertEquals("user/vovten/sync", albumFromPath("/photos/user/vovten/sync/a.jpg"))
    }

    @Test
    fun `albumFromPath needs at least three segments`() {
        assertNull(albumFromPath(null))
        assertNull(albumFromPath(""))
        assertNull(albumFromPath("a.jpg"))
        assertNull(albumFromPath("/photos/a.jpg"))
        assertNull(albumFromPath("photos//"))
    }

    @Test
    fun `albumFromPath survives double slashes`() {
        assertEquals("public/2013", albumFromPath("//photos//public//2013//IMG_1.jpg"))
        // A trailing slash is a path without a file name: the last segment stays.
        assertEquals("public", albumFromPath("/photos/public/2013/"))
        // And two segments are no longer an album: "photos/public" is the root itself.
        assertNull(albumFromPath("/photos/public/"))
    }

    // --- isVideoKind ---

    @Test
    fun `isVideoKind trusts the server when kind is present`() {
        assertTrue(isVideoKind("video", "a.jpg", "/x/a.jpg"))
        assertTrue(!isVideoKind("photo", "a.mp4", "/x/a.mp4"))
    }

    @Test
    fun `isVideoKind falls back to the extension for old backends`() {
        assertTrue(isVideoKind(null, "clip.MP4", null))
        assertTrue(isVideoKind(null, null, "/x/clip.mov"))
        assertTrue(isVideoKind(null, "a.mkv", null))
        assertTrue(isVideoKind(null, "a.m2ts", null))
    }

    @Test
    fun `isVideoKind says no for photos and unknown files`() {
        assertTrue(!isVideoKind(null, "a.jpg", null))
        assertTrue(!isVideoKind(null, "noext", null))
        assertTrue(!isVideoKind(null, null, null))
    }

    @Test
    fun `VIDEO_EXTS matches the server list`() {
        // The list must match VID_EXTS in app.py: otherwise the phone shows "a photo"
        // where the server has already given video.
        assertEquals(16, VIDEO_EXTS.size)
        assertTrue(VIDEO_EXTS.containsAll(setOf("mp4", "mov", "avi", "mkv", "webm", "3gp")))
        assertTrue(!VIDEO_EXTS.contains("jpg"))
    }
}
