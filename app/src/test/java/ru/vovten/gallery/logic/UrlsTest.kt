package ru.vovten.gallery.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The server address: people type "192.168.1.51:8091" while Retrofit wants a
 * scheme and a trailing slash. Normalisation is the only place that fixes this,
 * and whether a request goes anywhere at all depends on it.
 */
class UrlsTest {

    @Test
    fun `blank address stays blank`() {
        assertEquals("", normalizeBaseUrl(""))
        assertEquals("", normalizeBaseUrl("   "))
        assertEquals("", normalizeBaseUrl("\n"))
    }

    @Test
    fun `address without a scheme gets http`() {
        assertEquals("http://192.168.1.51:8091/", normalizeBaseUrl("192.168.1.51:8091"))
        assertEquals("http://photo.vovten.ru/", normalizeBaseUrl("photo.vovten.ru"))
    }

    @Test
    fun `an existing scheme is kept`() {
        assertEquals("http://192.168.1.51:8091/", normalizeBaseUrl("http://192.168.1.51:8091"))
        assertEquals("https://photo.vovten.ru/", normalizeBaseUrl("https://photo.vovten.ru"))
    }

    @Test
    fun `a scheme in capitals is recognised`() {
        // "HTTPS://host" used to become "http://HTTPS://host" and the request went
        // nowhere. The scheme is now recognised case-insensitively.
        assertEquals("HTTPS://photo.vovten.ru/", normalizeBaseUrl("HTTPS://photo.vovten.ru"))
        assertTrue(normalizeBaseUrl("Http://host").endsWith("/host/"))
        assertFalse(normalizeBaseUrl("Http://host").startsWith("http://Http"))
    }

    @Test
    fun `a trailing slash is added exactly once`() {
        assertEquals("http://host/", normalizeBaseUrl("http://host/"))
        assertEquals("http://host/", normalizeBaseUrl("http://host//"))
    }

    @Test
    fun `spaces around the address are trimmed`() {
        assertEquals("http://host/", normalizeBaseUrl("  http://host  "))
    }

    @Test
    fun `normalization is idempotent`() {
        val once = normalizeBaseUrl("192.168.1.51:8091")
        assertEquals(once, normalizeBaseUrl(once))
    }

    @Test
    fun `looksLikeAddress needs a host`() {
        assertTrue(looksLikeAddress("192.168.1.51:8091"))
        assertTrue(looksLikeAddress("https://photo.vovten.ru"))
        assertTrue(looksLikeAddress("host"))
    }

    @Test
    fun `looksLikeAddress rejects empty and dead forms`() {
        assertFalse(looksLikeAddress(""))
        assertFalse(looksLikeAddress("   "))
        assertFalse(looksLikeAddress("http://"))
        assertFalse(looksLikeAddress(":8091"))
        assertFalse(looksLikeAddress("http://:8091"))
        assertFalse(looksLikeAddress(".local"))
        assertFalse(looksLikeAddress("http://.local/"))
    }
}
