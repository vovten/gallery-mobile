package ru.volk.gallerymobile.data

import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.Collections

/**
 * Настоящий HTTP-сервер для интеграционных тестов — на голых сокетах JDK.
 *
 * Зачем сервер, а не мок: проверяем не «вызвали ли метод», а что реально уехало
 * по проводу — путь, query-параметры, заголовок с токеном и тело JSON. Ошибка в
 * имени поля (`valbum` вместо `valbum_id`) ловится только так.
 *
 * Голые сокеты, а не MockWebServer: ноль новых зависимостей и никакой сети —
 * сервер поднимается на 127.0.0.1 со случайным портом.
 */
class FakeGallery : AutoCloseable {

    /** Один принятый запрос: всё, что нужно для проверки. */
    data class Rec(
        val method: String,
        val path: String,
        val query: Map<String, String>,
        val headers: Map<String, String>,
        val body: String
    ) {
        fun header(name: String): String? =
            headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
    }

    private data class Reply(val code: Int, val body: String)

    private val routes = HashMap<String, Reply>()
    private val hits = Collections.synchronizedList(mutableListOf<Rec>())

    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))

    init {
        Thread {
            while (!socket.isClosed) {
                val client = try {
                    socket.accept()
                } catch (e: IOException) {
                    return@Thread
                }
                try {
                    serve(client)
                } catch (e: Exception) {
                    // Тестовый сервер не должен падать от одного кривого запроса:
                    // падение теста будет в ассертах, а не в потоке.
                } finally {
                    try {
                        client.close()
                    } catch (ignored: IOException) {
                    }
                }
            }
        }.apply {
            isDaemon = true
            name = "fake-gallery"
            start()
        }
    }

    /** Все запросы по порядку — для проверки «что уехало». */
    val received: List<Rec> get() = synchronized(hits) { hits.toList() }

    val baseUrl: String get() = "http://127.0.0.1:${socket.localPort}/"

    /** Ответ на конкретный маршрут: `on("GET", "/api/photos", """{"items":[]}""")`. */
    @Synchronized
    fun on(method: String, path: String, body: String, code: Int = 200) {
        routes["${method.uppercase()} $path"] = Reply(code, body)
    }

    @Synchronized
    fun reset() {
        routes.clear()
        synchronized(hits) { hits.clear() }
    }

    override fun close() {
        try {
            socket.close()
        } catch (ignored: IOException) {
        }
    }

    // --- разбор запроса и ответ ---

    private fun serve(client: Socket) {
        val input = BufferedInputStream(client.getInputStream())
        val head = readHead(input) ?: return
        val lines = head.split("\r\n").filter { it.isNotEmpty() }
        if (lines.isEmpty()) return
        val requestLine = lines[0].split(' ')
        if (requestLine.size < 2) return

        val headers = mutableMapOf<String, String>()
        for (line in lines.drop(1)) {
            val i = line.indexOf(':')
            if (i <= 0) continue
            headers[line.substring(0, i).trim().lowercase()] = line.substring(i + 1).trim()
        }
        val length = headers["content-length"]?.toIntOrNull() ?: 0
        val body = if (length > 0) readN(input, length) else ""

        val target = requestLine[1]
        val rec = Rec(
            method = requestLine[0],
            path = target.substringBefore('?'),
            query = parseQuery(target.substringAfter('?', "")),
            headers = headers,
            body = body
        )
        synchronized(hits) { hits.add(rec) }

        val reply = synchronized(this) { routes["${rec.method.uppercase()} ${rec.path}"] }
            ?: Reply(404, """{"error":"no route for ${rec.method} ${rec.path}"}""")
        write(client, reply)
    }

    private fun write(client: Socket, reply: Reply) {
        val bytes = reply.body.toByteArray(Charsets.UTF_8)
        val head = buildString {
            append("HTTP/1.1 ").append(reply.code).append(" OK\r\n")
            append("Content-Type: application/json; charset=utf-8\r\n")
            append("Content-Length: ").append(bytes.size).append("\r\n")
            append("Connection: close\r\n\r\n")
        }
        val out = client.getOutputStream()
        out.write(head.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun readHead(input: InputStream): String? {
        val buf = StringBuilder()
        while (true) {
            val c = input.read()
            if (c < 0) return if (buf.isEmpty()) null else buf.toString()
            buf.append(c.toChar())
            if (buf.endsWith("\r\n\r\n")) return buf.dropLast(4).toString()
            if (buf.length > 64 * 1024) return null // защита от мусора
        }
    }

    private fun readN(input: InputStream, n: Int): String {
        val bytes = ByteArray(n)
        var read = 0
        while (read < n) {
            val got = input.read(bytes, read, n - read)
            if (got < 0) break
            read += got
        }
        return String(bytes, 0, read, Charsets.UTF_8)
    }

    private fun parseQuery(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        return raw.split('&').filter { it.isNotEmpty() }.associate { pair ->
            val k = pair.substringBefore('=')
            val v = pair.substringAfter('=', "")
            URLDecoder.decode(k, "UTF-8") to URLDecoder.decode(v, "UTF-8")
        }
    }
}
