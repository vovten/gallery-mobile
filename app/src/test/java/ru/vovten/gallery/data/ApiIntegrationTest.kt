package ru.vovten.gallery.data

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException

/**
 * Integration tests: a real Retrofit, a real OkHttp, a real HTTP server on
 * localhost.
 *
 * We check what is not visible in the model unit tests: which path goes out, which
 * query parameters, which authorisation header, how the response is parsed and what a
 * server error looks like. Exactly this stack goes into the APK.
 */
class ApiIntegrationTest {
    private lateinit var server: FakeGallery
    private lateinit var api: GalleryApi

    @Before
    fun setUp() {
        server = FakeGallery()
        api = ApiFactory.buildApi(server.baseUrl, version = "9.9.9")
        TokenStore.clear()
    }

    @After
    fun tearDown() {
        TokenStore.clear()
        server.close()
    }

    // --- sign-in ---

    @Test
    fun `login posts credentials and parses the token`() =
        runBlocking {
            server.on(
                "POST",
                "/api/login",
                """{"token":"tok-1","expires_in":2592000,"roots":["/photos/user/vovten"],
               "can_hide":true,"can_delete":true,"funnel_kinds":["all","photo"],
               "user":{"id":93,"username":"vovten","is_admin":true}}""",
            )

            val resp = api.login(LoginRequest("vovten", "secret", remember = true))

            val sent = server.received.single()
            assertEquals("POST", sent.method)
            assertEquals("/api/login", sent.path)
            assertTrue(sent.body.contains("\"username\":\"vovten\""))
            assertTrue(sent.body.contains("\"password\":\"secret\""))
            assertTrue(sent.body.contains("\"remember\":true"))

            assertEquals("tok-1", resp.token)
            assertEquals(2592000L, resp.expiresIn)
            assertEquals(listOf("/photos/user/vovten"), resp.roots)
            assertEquals(true, resp.canHide)
            assertEquals(true, resp.canDelete)
            assertEquals(listOf("all", "photo"), resp.funnelKinds)
            assertEquals(93L, resp.user?.id)
            assertEquals("vovten", resp.user?.username)
        }

    @Test
    fun `wrong password comes back as an http error with code 401`() =
        runBlocking {
            server.on("POST", "/api/login", """{"error":"bad credentials"}""", code = 401)

            try {
                api.login(LoginRequest("vovten", "wrong", remember = true))
                fail("ожидали HttpException")
            } catch (e: HttpException) {
                assertEquals(401, e.code())
            }
        }

    // --- headers ---

    @Test
    fun `token from the store is sent as bearer`() =
        runBlocking {
            TokenStore.token = "abc123"
            server.on("GET", "/api/me", """{"user":{"id":1,"username":"admin"}}""")

            val me = api.me()

            assertEquals("Bearer abc123", server.received.single().header("Authorization"))
            assertEquals("admin", me.user?.username)
        }

    @Test
    fun `no token means no authorization header`() =
        runBlocking {
            server.on("GET", "/api/me", "{}")

            api.me()

            assertNull(server.received.single().header("Authorization"))
        }

    @Test
    fun `every request carries the client version`() =
        runBlocking {
            server.on("GET", "/api/health", """{"ok":true}""")

            api.health()

            assertEquals("gallerymobile/9.9.9", server.received.single().header("X-Client"))
        }

    // --- the photo feed ---

    @Test
    fun `photos sends filters as query parameters`() =
        runBlocking {
            server.on("GET", "/api/photos", """{"items":[],"total":0}""")

            api.photos(limit = 30, offset = 60, year = 2026, month = 5, kind = "video", fav = true)

            val q = server.received.single().query
            assertEquals("30", q["limit"])
            assertEquals("60", q["offset"])
            assertEquals("2026", q["year"])
            assertEquals("5", q["month"])
            assertEquals("video", q["kind"])
            assertEquals("true", q["fav"])
            assertEquals("taken_desc", q["sort"])
            // null parameters must not go out at all: the server understands them as a filter.
            assertNull(q["valbum"])
            assertNull(q["place"])
        }

    @Test
    fun `photos parses items and photo fields`() =
        runBlocking {
            server.on(
                "GET",
                "/api/photos",
                """{"items":[
                 {"id":1,"name":"IMG_1.jpg","path":"/photos/public/2013/IMG_1.jpg",
                  "size":2048,"kind":"photo","width":1920,"height":1080},
                 {"id":2,"name":"clip.mp4","path":"/photos/user/vovten/clip.mp4",
                  "kind":"video","duration":67.4}
               ],"total":2,"limit":30,"offset":0}""",
            )

            val page = api.photos(limit = 30)

            assertEquals(2, page.total)
            assertEquals(2, page.items.size)
            val photo = page.items[0]
            assertEquals("IMG_1.jpg", photo.name)
            assertEquals("public/2013", photo.album)
            assertEquals("1920×1080", photo.pixels)
            assertTrue(!photo.isVideo)
            val video = page.items[1]
            assertTrue(video.isVideo)
            assertEquals("1:07", video.durationText)
        }

    @Test
    fun `a broken json body is a runtime error, not a silent empty list`() =
        runBlocking {
            server.on("GET", "/api/photos", """{"items":[{"id":}""")

            try {
                api.photos()
                fail("ожидали ошибку разбора")
            } catch (e: Exception) {
                assertTrue("неожиданное исключение: $e", e !is HttpException)
            }
        }

    // --- albums ---

    @Test
    fun `valbums are parsed from the albums field`() =
        runBlocking {
            server.on(
                "GET",
                "/api/valbums",
                """{"albums":[{"id":7,"title":"Новый год · 2009","count":12}],
               "items":[{"id":8,"title":"Игнорируется","count":1}],
               "hidden":[{"id":9,"title":"Чужой","count":3}]}""",
            )

            val list = api.vAlbums()

            assertEquals(1, list.albums.size)
            assertEquals("Новый год · 2009", list.albums[0].title)
            assertEquals(12, list.albums[0].count)
            assertEquals(1, list.hidden.size)
            // list prefers albums: the server gives either one or the other.
            assertEquals(7L, list.list[0].id)
        }

    @Test
    fun `valbums fall back to items for an older server`() =
        runBlocking {
            server.on("GET", "/api/valbums", """{"items":[{"id":5,"title":"Отпуск","count":0}]}""")

            val list = api.vAlbums()

            assertEquals(5L, list.list[0].id)
            assertEquals("Отпуск", list.list[0].title)
        }

    @Test
    fun `album access is posted to the right path with ids`() =
        runBlocking {
            server.on("POST", "/api/valbums/add", OK_JSON)

            api.addToAlbum(AlbumIdsRequest(id = 7, ids = listOf(1, 2, 3)))

            val sent = server.received.single()
            assertEquals("POST", sent.method)
            assertEquals("/api/valbums/add", sent.path)
            assertTrue(sent.body.contains("\"id\":7"))
            assertTrue(sent.body.contains("\"ids\":[1,2,3]"))
        }

    @Test
    fun `creating an album sends title and shared flag`() =
        runBlocking {
            server.on(
                "POST",
                "/api/valbums/create",
                """{"ok":true,"album":{"id":11,"title":"Рыбалка","count":0}}""",
            )

            val resp = api.createVAlbum(AlbumCreateRequest("Рыбалка", shared = true))

            val sent = server.received.single()
            assertTrue(sent.body.contains("\"title\":\"Рыбалка\""))
            assertTrue(sent.body.contains("\"shared\":true"))
            assertEquals(11L, resp.album?.id)
        }

    @Test
    fun `deleting an album posts the id`() =
        runBlocking {
            server.on("POST", "/api/valbums/delete", OK_JSON)

            api.deleteVAlbum(AlbumIdRequest(7))

            assertTrue(server.received.single().body.contains("\"id\":7"))
        }

    // --- search and service calls ---

    @Test
    fun `search encodes a russian query and parses semantic mode`() =
        runBlocking {
            server.on(
                "GET",
                "/api/search",
                """{"items":[{"id":1,"name":"a.jpg"}],"mode":"semantic","total":1}""",
            )

            val page = api.search(q = "море зимой", limit = 20, year = 2026)

            val q = server.received.single().query
            assertEquals("море зимой", q["q"])
            assertEquals("20", q["limit"])
            assertEquals("2026", q["year"])
            assertEquals("semantic", page.mode)
            assertEquals(1, page.items.size)
        }

    @Test
    fun `server error carries the code`() =
        runBlocking {
            server.on("GET", "/api/stats", """{"error":"boom"}""", code = 500)

            try {
                api.stats()
                fail("ожидали HttpException")
            } catch (e: HttpException) {
                assertEquals(500, e.code())
            }
        }

    @Test
    fun `unknown route is a 404 and not a crash`() =
        runBlocking {
            try {
                api.timeline()
                fail("ожидали HttpException")
            } catch (e: HttpException) {
                assertEquals(404, e.code())
            }
        }

    @Test
    fun `health returns whatever the server says`() =
        runBlocking {
            server.on("GET", "/api/health", """{"ok":true,"version":"1.50.5"}""")

            val health = api.health()

            assertEquals(true, health["ok"])
            assertNotNull(health["version"])
        }

    private companion object {
        const val OK_JSON = """{"ok":true}"""
    }
}
