package ru.volk.gallerymobile.data

import android.content.Context
import retrofit2.HttpException
import java.io.IOException

/**
 * Слой данных: логин, лента фото, поиск, папки, таймлайн.
 * Все сетевые ошибки гасим здесь, наружу отдаём результат или null.
 */
class GalleryRepository(private val context: Context) {

    private val api get() = ApiFactory.api(context)

    /** Логин, если токена ещё нет. Возвращает текст ошибки или null. */
    suspend fun ensureAuth(): String? {
        if (TokenStore.token != null) return null
        // На телефоне токен переживает перезапуск: 30 дней, нечего дёргать сервер зря.
        Settings.loadToken(context)?.let {
            TokenStore.token = it
            return null
        }
        return try {
            val resp = api.login(
                LoginRequest(
                    username = Settings.username(context),
                    password = Settings.password(context),
                    remember = true
                )
            )
            val t = resp.token
            if (t.isNullOrBlank()) "Сервер не выдал токен" else {
                TokenStore.token = t
                Settings.saveToken(context, t, resp.expiresIn)
                null
            }
        } catch (e: HttpException) {
            if (e.code() == 401 || e.code() == 403) {
                Settings.clearToken(context)
                "Неверный логин или пароль"
            } else "Сервер ответил ${e.code()}"
        } catch (e: IOException) {
            "Нет связи с сервером: ${e.message ?: "сеть недоступна"}"
        } catch (e: Exception) {
            "Ошибка: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    /** Сбросить протухший токен и попробовать ещё раз (для 401 на любом запросе). */
    private fun dropAuth() {
        TokenStore.clear()
        Settings.clearToken(context)
    }

    suspend fun loadPhotos(
        offset: Int,
        limit: Int,
        sort: String = "taken_desc",
        dir: String? = null,
        year: Int? = null,
        month: Int? = null
    ): PhotoPage? {
        if (ensureAuth() != null) return null
        return try {
            api.photos(limit = limit, offset = offset, sort = sort, dir = dir, year = year, month = month)
        } catch (e: HttpException) {
            if (e.code() == 401) {
                dropAuth()
                try {
                    api.photos(limit = limit, offset = offset, sort = sort, dir = dir, year = year, month = month)
                } catch (e2: Exception) {
                    null
                }
            } else null
        } catch (e: Exception) {
            null
        }
    }

    suspend fun search(
        query: String,
        limit: Int = 60,
        offset: Int = 0,
        dir: String? = null,
        year: Int? = null,
        month: Int? = null
    ): PhotoPage? {
        ensureAuth()
        return try {
            api.search(q = query, limit = limit, offset = offset, dir = dir, year = year, month = month)
        } catch (e: Exception) {
            null
        }
    }

    suspend fun folders(parent: String? = null): List<Folder> {
        ensureAuth()
        return try {
            api.folders(parent).folders
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun timeline(dir: String? = null, q: String? = null): List<YearEntry> {
        ensureAuth()
        return try {
            api.timeline(dir, q).years
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun albums(): List<Album> {
        ensureAuth()
        return try {
            api.albums().list
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun albumPhotos(id: String, offset: Int = 0, limit: Int = 60): PhotoPage? {
        ensureAuth()
        return try {
            api.albumPhotos(id, limit, offset)
        } catch (e: Exception) {
            null
        }
    }

    /** Публичная ссылка на фото для «Поделиться». */
    suspend fun share(path: String): ShareResponse? {
        if (ensureAuth() != null) return null
        return try {
            api.share(ShareRequest(path))
        } catch (e: Exception) {
            null
        }
    }

    suspend fun stats(): Stats? {
        ensureAuth()
        return try {
            api.stats()
        } catch (e: Exception) {
            null
        }
    }

    suspend fun health(): Boolean {
        ensureAuth()
        return try {
            api.health()["ok"] == true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Проверка соединения для экрана настроек.
     * Сначала стучимся в /api/health — так видно, галерея ли вообще по этому адресу,
     * и «неверный пароль» больше не путается с «неверным адресом».
     */
    suspend fun testConnection(baseUrl: String, user: String, pass: String): String {
        val raw = baseUrl.trim()
        if (raw.isEmpty()) return "Пустой адрес"

        // адрес без схемы ловим до сети: Retrofit упадёт с невнятной ошибкой
        val normalized = when {
            raw.startsWith("http://") || raw.startsWith("https://") -> raw
            else -> "http://$raw"
        }
        val host = try {
            java.net.URI(normalized).host
        } catch (e: Exception) {
            null
        }
        if (host.isNullOrBlank()) return "Некорректный адрес"

        var token: String? = null
        val client = okhttp3.OkHttpClient.Builder()
            .connectTimeout(6, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val t = token
                val req = chain.request()
                val out = if (t != null && req.header("Authorization") == null) {
                    req.newBuilder().header("Authorization", "Bearer $t").build()
                } else req
                chain.proceed(out)
            }
            .build()
        val api = retrofit2.Retrofit.Builder()
            .baseUrl(if (normalized.endsWith("/")) normalized else "$normalized/")
            .client(client)
            .addConverterFactory(retrofit2.converter.gson.GsonConverterFactory.create())
            .build()
            .create(GalleryApi::class.java)

        // 1. по этому адресу вообще галерея?
        try {
            api.health()
        } catch (e: HttpException) {
            return "По этому адресу не галерея (код ${e.code()})"
        } catch (e: com.google.gson.JsonSyntaxException) {
            return "По этому адресу отвечает не галерея"
        } catch (e: IOException) {
            return "Сервер не отвечает: ${e.message ?: "нет сети"}"
        } catch (e: Exception) {
            return "Сервер не отвечает: ${e.message ?: e.javaClass.simpleName}"
        }

        // 2. логин
        return try {
            val resp = api.login(LoginRequest(user, pass, true))
            if (resp.token.isNullOrBlank()) "Сервер не выдал токен" else "OK"
        } catch (e: HttpException) {
            when (e.code()) {
                401, 403 -> "Неверный логин или пароль"
                429 -> "Слишком много попыток, подожди минуту"
                else -> "Сервер ответил ${e.code()}"
            }
        } catch (e: com.google.gson.JsonSyntaxException) {
            "По этому адресу отвечает не галерея"
        } catch (e: IOException) {
            "Сервер не отвечает: ${e.message ?: "нет сети"}"
        } catch (e: Exception) {
            "Ошибка: ${e.message ?: e.javaClass.simpleName}"
        }
    }
}
