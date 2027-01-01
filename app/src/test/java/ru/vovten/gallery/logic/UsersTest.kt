package ru.vovten.gallery.logic

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * How a person is named in lists and which letter stands in the avatar.
 *
 * The order of the sources matters: the first name plus the last name is how the
 * person is actually called; the full name is a hint from the web; the login is
 * the last resort when nothing else is there.
 */
class UsersTest {

    @Test
    fun `first and last name win`() {
        assertEquals("Иван Петров", userDisplayName("Иван", "Петров", "Владимир", "vovten"))
    }

    @Test
    fun `a single name is enough`() {
        assertEquals("Иван", userDisplayName("Иван", "", "", ""))
        assertEquals("Петров", userDisplayName("", "Петров", "", ""))
    }

    @Test
    fun `full name is used when parts are missing`() {
        assertEquals("Владимир Алешков", userDisplayName("", "", "Владимир Алешков", "vovten"))
    }

    @Test
    fun `username is the last resort`() {
        assertEquals("vovten", userDisplayName("", "", "", "vovten"))
    }

    @Test
    fun `nothing at all gives an empty name`() {
        assertEquals("", userDisplayName("", "", "", ""))
        assertEquals("", userDisplayName(null, null, null, null))
    }

    @Test
    fun `spaces do not become a name`() {
        assertEquals("", userDisplayName("   ", "  ", "\t", "\n"))
    }

    @Test
    fun `name parts are trimmed`() {
        assertEquals("Иван Петров", userDisplayName("  Иван ", " Петров  ", "", ""))
    }

    @Test
    fun `initial is the first letter of the name`() {
        assertEquals("И", userInitial("иван", "vovten"))
        assertEquals("В", userInitial("Владимир", ""))
    }

    @Test
    fun `initial falls back to the username`() {
        assertEquals("V", userInitial("", "vovten"))
        assertEquals("V", userInitial(null, "vovten"))
    }

    @Test
    fun `initial is a question mark when there is nothing`() {
        assertEquals("?", userInitial("", ""))
        assertEquals("?", userInitial(null, null))
        assertEquals("?", userInitial("   ", "   "))
    }

    @Test
    fun `initial keeps non-latin letters`() {
        assertEquals("É", userInitial("émile", ""))
        assertEquals("Ö", userInitial("ölaf", ""))
    }
}
