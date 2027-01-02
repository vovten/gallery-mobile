package ru.vovten.gallery.logic

import org.junit.Assert.assertEquals
import org.junit.Test

class BufferMsTest {
    @Test
    fun unknownLengthKeepsTheDefaults() {
        val b = bufferThresholds(0)
        assertEquals(20_000, b.keep)
        assertEquals(6_000, b.start)
        assertEquals(12_000, b.resume)
    }

    @Test
    fun reserveNeverExceedsTheClip() {
        // семь секунд — тот самый клип, на котором крутилка висела вечно
        val b = bufferThresholds(7_424)
        assertEquals(7_424, b.keep)
        assertEquals(2_474, b.start)
        assertEquals(3_712, b.resume)
    }

    @Test
    fun veryShortClipStillGetsReachableThresholds() {
        val b = bufferThresholds(2_000)
        assertEquals(6_000, b.keep)
        assertEquals(666, b.start)
        assertEquals(1_000, b.resume)
        // плеер требует keep >= start и keep >= resume
        assert(b.keep >= b.start)
        assert(b.keep >= b.resume)
    }

    @Test
    fun longClipIsCappedByTheDefaults() {
        val b = bufferThresholds(600_000)
        assertEquals(20_000, b.keep)
        assertEquals(6_000, b.start)
        assertEquals(12_000, b.resume)
    }

    @Test
    fun thresholdsAreReachableForEveryLength() {
        for (ms in listOf(500L, 1_000L, 3_000L, 7_424L, 30_000L, 59_000L, 120_000L, 900_000L)) {
            val b = bufferThresholds(ms)
            assert(b.keep >= b.start) { "keep < start при $ms" }
            assert(b.keep >= b.resume) { "keep < resume при $ms" }
            assert(b.start <= ms) { "старт требует больше, чем в ролике: $ms" }
            assert(b.resume <= ms) { "возобновление требует больше, чем в ролике: $ms" }
        }
    }
}
