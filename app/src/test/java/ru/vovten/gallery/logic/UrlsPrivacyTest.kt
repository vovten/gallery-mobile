package ru.vovten.gallery.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Clear text is allowed only inside the home network.
 *
 * The app talks to a NAS over plain `http://` — that is fine while the traffic does
 * not leave the wire. As soon as the address points to the open internet, the same
 * plain http would send the password and the photos through other people's routers,
 * so the settings screen warns about it. The decision "is this host ours" lives here,
 * in one place, and is covered by tests: a mistake in it is a silent security hole.
 */
class UrlsPrivacyTest {
    @Test
    fun `the host is taken without scheme, port and brackets`() {
        assertEquals("192.168.1.51", hostOf("192.168.1.51:8091"))
        assertEquals("192.168.1.51", hostOf("http://192.168.1.51:8091/"))
        assertEquals("photo.vovten.ru", hostOf("HTTPS://Photo.Vovten.RU/gallery"))
        assertEquals("fd00::1", hostOf("http://[fd00::1]:8091/"))
        assertEquals("", hostOf(""))
        assertEquals("", hostOf("   "))
    }

    @Test
    fun `loopback and local names are ours`() {
        assertTrue(isPrivateHost("localhost"))
        assertTrue(isPrivateHost("127.0.0.1"))
        assertTrue(isPrivateHost("127.10.20.30"))
        assertTrue(isPrivateHost("::1"))
        assertTrue(isPrivateHost("[::1]"))
        assertTrue(isPrivateHost("0.0.0.0"))
        assertTrue(isPrivateHost("nas.local"))
        assertTrue(isPrivateHost("gallery.lan"))
        assertTrue(isPrivateHost("photos.home"))
        assertTrue(isPrivateHost("vault.internal"))
    }

    @Test
    fun `home subnets are ours`() {
        assertTrue(isPrivateHost("10.0.0.5"))
        assertTrue(isPrivateHost("10.255.255.254"))
        assertTrue(isPrivateHost("192.168.1.51"))
        assertTrue(isPrivateHost("172.16.0.1"))
        assertTrue(isPrivateHost("172.31.255.254"))
        assertTrue(isPrivateHost("169.254.1.1"))
    }

    @Test
    fun `public addresses are not ours`() {
        assertFalse(isPrivateHost("8.8.8.8"))
        assertFalse(isPrivateHost("172.15.0.1"))
        assertFalse(isPrivateHost("172.32.0.1"))
        assertFalse(isPrivateHost("192.169.0.1"))
        assertFalse(isPrivateHost("photo.vovten.ru"))
        assertFalse(isPrivateHost("example.com"))
        assertFalse(isPrivateHost(""))
    }

    @Test
    fun `single label names count as home ones`() {
        // "tnas-7291" is resolved by the home router; a public name always has a dot.
        assertTrue(isPrivateHost("tnas-7291"))
        assertTrue(isPrivateHost("nas"))
    }

    @Test
    fun `ipv6 local ranges are ours`() {
        assertTrue(isPrivateHost("fe80::1"))
        assertTrue(isPrivateHost("fd00::1"))
        assertTrue(isPrivateHost("fc00::1"))
        assertFalse(isPrivateHost("2001:4860:4860::8888"))
    }

    @Test
    fun `cleartext inside the home network is fine`() {
        assertFalse(isCleartextToInternet("192.168.1.51:8091"))
        assertFalse(isCleartextToInternet("http://192.168.1.51:8091/"))
        assertFalse(isCleartextToInternet("nas.local:8091"))
        assertFalse(isCleartextToInternet("tnas-7291:8091"))
        assertFalse(isCleartextToInternet("http://[fd00::1]:8091/"))
    }

    @Test
    fun `cleartext over the internet is flagged`() {
        assertTrue(isCleartextToInternet("http://photo.vovten.ru/"))
        assertTrue(isCleartextToInternet("8.8.8.8:8091"))
        assertTrue(isCleartextToInternet("gallery.example.com"))
    }

    @Test
    fun `https is never flagged`() {
        assertFalse(isCleartextToInternet("https://photo.vovten.ru/"))
        assertFalse(isCleartextToInternet("HTTPS://photo.vovten.ru/"))
    }

    @Test
    fun `an empty address is not flagged`() {
        assertFalse(isCleartextToInternet(""))
        assertFalse(isCleartextToInternet("   "))
    }
}

class CacheKeyTest {
    @Test
    fun `token is dropped so a clip is found again after relogin`() {
        val a = cacheKey("http://nas:8091/img/full/?p=/photos/user/a.mp4&token=AAA")
        val b = cacheKey("http://nas:8091/img/full/?p=/photos/user/a.mp4&token=BBB")
        assertEquals(a, b)
        assertEquals("http://nas:8091/img/full/?p=/photos/user/a.mp4", a)
    }

    @Test
    fun `other parameters stay`() {
        assertEquals(
            "http://nas/img/full/?p=/x.mp4&v=2",
            cacheKey("http://nas/img/full/?p=/x.mp4&v=2&token=T"),
        )
    }

    @Test
    fun `a url without a token is unchanged`() {
        val url = "http://nas:8091/img/full/?p=/photos/user/a.mp4"
        assertEquals(url, cacheKey(url))
        assertEquals("http://nas/x.mp4", cacheKey("http://nas/x.mp4"))
    }

    @Test
    fun `a bare token leaves no question mark`() {
        assertEquals("http://nas/x.mp4", cacheKey("http://nas/x.mp4?token=T"))
    }
}
