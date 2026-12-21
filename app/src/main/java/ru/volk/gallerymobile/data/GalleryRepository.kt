package ru.volk.gallerymobile.data

import ru.volk.gallerymobile.ui.t

import android.content.Context
import retrofit2.HttpException
import java.io.IOException

/**
 * Слой данных: логин, лента фото, поиск, папки, таймлайн.
 * Все сетевые ошибки гасим здесь, наружу отдаём результат или null.
 */
class GalleryRepository(private val context: Context) {

    private val api get() = ApiFactory.api(context)

    /** Настроено ли подключение — нужно до любых сетевых вызовов. */
    fun isConfigured(): Boolean = Settings.isConfigured(context)

    /** Есть ли адрес — от этого зависит, показывать ли экран настройки. */
    fun hasAddress(): Boolean = Settings.hasAddress(context)

    /** Логин, если токена ещё нет. Возвращает текст ошибки или null. */
    suspend fun ensureAuth(): String? {
        if (TokenStore.token != null) return null
        // Без адреса сервера Retrofit собрать нельзя — говорим по-человечески,
        // а не роняем приложение исключением в недрах фабрики.
        if (Settings.baseUrl(context).isBlank()) return msgNoAddress()
        // Логин без пароля бывает (гостевой вход), а вот логин пустым — нет.
        if (Settings.username(context).isBlank()) return msgCheckCreds()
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
            val tok = resp.token
            if (tok.isNullOrBlank()) msgNoToken() else {
                TokenStore.token = tok
                Settings.saveToken(context, tok, resp.expiresIn)
                null
            }
        } catch (e: HttpException) {
            when (e.code()) {
                401, 403 -> {
                    Settings.clearToken(context)
                    msgCheckCreds()
                }
                429 -> msgTooManyAttempts()
                else -> msgServerError(e.code())
            }
        } catch (e: IOException) {
            t("Нет связи с сервером: ", "No connection to server: ") + (e.message ?: t("сеть недоступна", "network unavailable"))
        } catch (e: Exception) {
            t("Ошибка: ", "Error: ") + (e.message ?: e.javaClass.simpleName)
        }
    }

    // Тексты ошибок собраны в одном месте: одни и те же формулировки нужны
    // и на главном экране, и в настройках.

    /** Адрес не введён вообще. */
    fun msgNoAddress(): String =
        t("Укажите адрес сервера в настройках", "Set the server address in settings")

    /** Логин/пароль пустые или сервер их не принял. */
    fun msgCheckCreds(): String = t(
        "Проверьте в настройках логин и пароль для подключения к серверу",
        "Check the login and password for the server in settings"
    )

    /** Сервер заблокировал вход после серии неудач. */
    fun msgTooManyAttempts(): String = t(
        "Логин и пароль вводились несколько раз неправильно. Подождите минуту и попробуйте снова",
        "The login or password was entered wrong several times. Wait a minute and try again"
    )

    /** Прочие коды сервера — без голого числа. */
    fun msgServerError(code: Int): String = t(
        "Сервер не смог обработать запрос (код $code)",
        "The server could not handle the request (code $code)"
    )

    /** Сервер ответил, но токена не дал. */
    fun msgNoToken(): String =
        t("Сервер не выдал токен входа — проверьте логин и пароль", "The server returned no login token — check the login and password")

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
        if (raw.isEmpty()) return t("Пустой адрес", "Empty address")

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
        if (host.isNullOrBlank()) return t("Некорректный адрес", "Invalid address")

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
            return t(
                "По этому адресу галерея не отвечает (код ${e.code()}) — проверьте адрес сервера",
                "No gallery answers at this address (code ${e.code()}) — check the server address"
            )
        } catch (e: com.google.gson.JsonSyntaxException) {
            return t(
                "По этому адресу отвечает не галерея — проверьте адрес сервера",
                "No gallery answers at this address — check the server address"
            )
        } catch (e: IOException) {
            return t("Сервер не отвечает: ", "Server is not responding: ") + (e.message ?: t("нет сети", "no network"))
        } catch (e: Exception) {
            return t("Сервер не отвечает: ", "Server is not responding: ") + (e.message ?: e.javaClass.simpleName)
        }

        // 2. логин
        return try {
            val resp = api.login(LoginRequest(user, pass, true))
            if (resp.token.isNullOrBlank()) msgNoToken() else "OK"
        } catch (e: HttpException) {
            when (e.code()) {
                401, 403 -> msgCheckCreds()
                429 -> msgTooManyAttempts()
                else -> msgServerError(e.code())
            }
        } catch (e: com.google.gson.JsonSyntaxException) {
            t(
                "По этому адресу отвечает не галерея — проверьте адрес сервера",
                "No gallery answers at this address — check the server address"
            )
        } catch (e: IOException) {
            t("Сервер не отвечает: ", "Server is not responding: ") + (e.message ?: t("нет сети", "no network"))
        } catch (e: Exception) {
            t("Ошибка: ", "Error: ") + (e.message ?: e.javaClass.simpleName)
        }
    }
}
