package ru.vovten.gallery.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Folder rights: what goes to the server when the admin ticks the boxes.
 *
 * A mistake here is not cosmetics but either someone else's photos in the feed or
 * an empty gallery. So we check every rule: parent paths, the nearest ancestor, the
 * exclusions inside a root.
 */
class FolderRightsTest {
    @Test
    fun `rootTitle shows the last segment`() {
        assertEquals("public", rootTitle("/photos/public/"))
        assertEquals("public", rootTitle("/photos/public"))
        assertEquals("2026", rootTitle("/photos/public/2026"))
        assertEquals("public", rootTitle("public"))
    }

    @Test
    fun `rootTitle keeps an empty or root path as is`() {
        assertEquals("", rootTitle(""))
        assertEquals("/", rootTitle("/"))
    }

    @Test
    fun `topRoots keeps only parents`() {
        assertEquals(
            listOf("/photos/public"),
            topRoots(setOf("/photos/public", "/photos/public/2026")),
        )
        assertEquals(
            listOf("/photos/public"),
            topRoots(
                setOf("/photos/public", "/photos/public/2026", "/photos/public/2026/05"),
            ),
        )
    }

    @Test
    fun `topRoots sorts and keeps siblings`() {
        assertEquals(
            listOf("/photos/media", "/photos/public", "/photos/user"),
            topRoots(setOf("/photos/user", "/photos/public", "/photos/media")),
        )
    }

    @Test
    fun `topRoots of nothing is empty`() {
        assertEquals(emptyList<String>(), topRoots(emptySet()))
    }

    @Test
    fun `topRoots does not treat a name prefix as a parent`() {
        // "/photos/pub" is not the parent of "/photos/public": the letters coincide, not the paths.
        assertEquals(
            listOf("/photos/pub", "/photos/public"),
            topRoots(setOf("/photos/pub", "/photos/public")),
        )
    }

    @Test
    fun `coveredBy finds the nearest granted parent`() {
        assertEquals("/photos/public", coveredBy("/photos/public/2026/05", setOf("/photos/public")))
        assertEquals("/photos/public/2026", coveredBy("/photos/public/2026/05", setOf("/photos/public/2026", "/photos/public")))
    }

    @Test
    fun `coveredBy ignores the path itself`() {
        // One's own path is not "covered by an ancestor": a tick on it does not count
        // as a grant through the parent, otherwise the tree would draw the wrong state.
        assertNull(coveredBy("/photos/public", setOf("/photos/public")))
    }

    @Test
    fun `coveredBy is null when nothing is granted above`() {
        assertNull(coveredBy("/photos/public/2026", emptySet()))
        assertNull(coveredBy("/photos/public/2026", setOf("/photos/user")))
        assertNull(coveredBy("/photos", setOf("/photos/public")))
    }

    @Test
    fun `deniedBy matches the path itself`() {
        assertEquals("/photos/public/2026", deniedBy("/photos/public/2026", setOf("/photos/public/2026")))
    }

    @Test
    fun `deniedBy matches a parent`() {
        assertEquals("/photos/public", deniedBy("/photos/public/2026/05", setOf("/photos/public")))
    }

    @Test
    fun `deniedBy is null when nothing is denied`() {
        assertNull(deniedBy("/photos/public/2026", emptySet()))
        assertNull(deniedBy("/photos/public/2026", setOf("/photos/user")))
        assertNull(deniedBy("/photos", setOf("/photos/public")))
    }

    @Test
    fun `topDeny keeps only the highest denied folder inside a root`() {
        assertEquals(
            listOf("/photos/public/2026"),
            topDeny(
                setOf("/photos/public"),
                setOf("/photos/public/2026", "/photos/public/2026/05"),
            ),
        )
    }

    @Test
    fun `topDeny drops folders outside the granted roots`() {
        assertEquals(
            listOf("/photos/public/2026"),
            topDeny(
                setOf("/photos/public"),
                setOf("/photos/public/2026", "/photos/user/secret", "/other"),
            ),
        )
    }

    @Test
    fun `topDeny drops a denial equal to the root`() {
        // Excluding the whole root is not an exclusion but "nothing is granted";
        // the server does not expect that.
        assertEquals(
            emptyList<String>(),
            topDeny(setOf("/photos/public"), setOf("/photos/public")),
        )
    }

    @Test
    fun `topDeny sorts and works with several roots`() {
        assertEquals(
            listOf("/photos/public/2026", "/photos/user/private"),
            topDeny(
                setOf("/photos/public", "/photos/user"),
                setOf("/photos/user/private", "/photos/public/2026"),
            ),
        )
    }

    @Test
    fun `topDeny considers parents even when the parent is also denied deeper`() {
        // The parent is excluded, the child too — we keep only the parent.
        assertEquals(
            listOf("/photos/public/2026"),
            topDeny(
                setOf("/photos/public"),
                setOf("/photos/public/2026/05/01", "/photos/public/2026"),
            ),
        )
    }
}
