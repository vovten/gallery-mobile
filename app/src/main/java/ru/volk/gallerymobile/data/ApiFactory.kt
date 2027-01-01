package ru.volk.gallerymobile.data

import android.content.Context
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.net.InetAddress
import java.util.concurrent.TimeUnit

/**
 * Retrofit под текущий адрес сервера + подстановка токена.
 *
 * Схема: POST api/login -> token -> Authorization: Bearer <token>.
 * Картинки (/img/...) авторизуются через ?token=, его добавляем в [absolute].
 */
object ApiFactory {

    /**
     * Резолвер, который не сдаётся с первого раза.
     *
     * У Вовы по Wi-Fi связь нормальная, но `photo.vovten.ru` периодически
     * «не находится по имени»: домашний DNS отвечает не всегда, а OkHttp
     * после одной неудачи валит весь запрос. Здесь три попытки с паузой
     * и запоминание последнего удачного адреса — имя резолвится один раз,
     * а дальше работает даже при молчащем DNS.
     */
    private object StickyDns : Dns {
        private val known = HashMap<String, List<InetAddress>>()

        override fun lookup(hostname: String): List<InetAddress> {
            var last: java.net.UnknownHostException? = null
            for (attempt in 0 until 3) {
                try {
                    val list = Dns.SYSTEM.lookup(hostname)
                    if (list.isNotEmpty()) {
                        synchronized(known) { known[hostname] = list }
                        return list
                    }
                } catch (e: java.net.UnknownHostException) {
                    last = e
                }
                if (attempt < 2) {
                    try { Thread.sleep(300L * (attempt + 1)) } catch (ignored: InterruptedException) {}
                }
            }
            synchronized(known) { known[hostname] }?.let { return it }
            throw last ?: java.net.UnknownHostException(hostname)
        }
    }

    /**
     * Любой запрос, который пишет на сервер, поднимает общую плашку
     * «Сохранение…» (см. [ru.volk.gallerymobile.ui.Saving]).
     *
     * Так индикатор работает везде и одинаково: избранное, скрытие, правка
     * даты, альбомы, учётки, настройки, лица. Исключения — служебное:
     * вход/выход, смена пароля, отправка логов и выгрузка файлов с телефона
     * (там своя полоса прогресса и десятки запросов на файл).
     */
    private object SavingInterceptor : okhttp3.Interceptor {
        override fun intercept(chain: okhttp3.Interceptor.Chain): okhttp3.Response {
            val req = chain.request()
            val path = req.url.encodedPath
            val writes = when (req.method) {
                "POST", "PUT", "PATCH", "DELETE" -> true
                else -> false
            }
            // Скан и обучение по мусору — не «сохранение»: у них своя жизнь,
            // процент у кнопки. Плашка «Сохранение…» на них врала про смысл.
            val quiet = path.startsWith("/api/upload/") ||
                path == "/api/login" || path == "/api/logout" ||
                path == "/api/password" || path == "/api/client-log" ||
                path == "/api/scan" || path == "/api/admin/trash/train"
            if (!writes || quiet) return chain.proceed(req)
            val delete = path.contains("delete") || path.contains("trash")
            ru.volk.gallerymobile.ui.Saving.begin(
                if (delete) "Удаление…" else "Сохранение…"
            )
            try {
                return chain.proceed(req)
            } finally {
                ru.volk.gallerymobile.ui.Saving.end()
            }
        }
    }

    /** Версия приложения из манифеста: уходит в каждом запросе как X-Client. */
    @Volatile private var verCached: String? = null

    private fun verName(ctx: Context): String {
        verCached?.let { return it }
        val v = try {
            @Suppress("DEPRECATION")
            val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            pi.versionName ?: "?"
        } catch (e: Exception) {
            "?"
        }
        verCached = v
        return v
    }

    @Volatile private var cachedBase: String? = null
    @Volatile private var cachedApi: GalleryApi? = null

    /**
     * Клиент со всеми нашими правилами, кроме плашки «Сохранение…»:
     * упрямый DNS, таймауты под заливку, X-Client, токен, лог.
     *
     * Отдельной функцией — чтобы интеграционные тесты проверяли ровно тот
     * стек, что уезжает в APK, а не его пересказ в тесте.
     */
    internal fun baseClient(version: String): OkHttpClient.Builder = OkHttpClient.Builder()
        .dns(StickyDns)
        .retryOnConnectionFailure(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        // Запись куска — это мегабайты по Wi-Fi телефона. Дефолтные
        // 10 секунд рвали заливку на полуслове: сервер получал 1–2 МБ,
        // а файл считался сломанным.
        .writeTimeout(180, TimeUnit.SECONDS)
        // Версия — в каждом запросе: по журналу сервера сразу видно,
        // какая сборка стоит на телефоне (жалобы «не работает» без этого
        // не отличить от старого APK).
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("X-Client", "gallerymobile/" + version)
                    .build()
            )
        }
        .addInterceptor { chain ->
            val req = chain.request()
            val token = TokenStore.token
            val out = if (token != null && req.header("Authorization") == null) {
                req.newBuilder().header("Authorization", "Bearer $token").build()
            } else req
            chain.proceed(out)
        }
        .addInterceptor(
            HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            }
        )

    /**
     * Собрать [GalleryApi] под произвольный адрес — тем же путём, что и в
     * приложении. Нужно для интеграционных тестов: настоящий Retrofit,
     * настоящий OkHttp, настоящий HTTP-сервер в тесте.
     */
    internal fun buildApi(
        baseUrl: String,
        version: String = "test",
        decorate: ((OkHttpClient.Builder) -> Unit)? = null
    ): GalleryApi {
        val builder = baseClient(version)
        decorate?.invoke(builder)
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(builder.build())
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(GalleryApi::class.java)
    }

    fun api(context: Context): GalleryApi {
        val base = Settings.baseUrl(context)
        // С пустым адресом Retrofit бросает IllegalArgumentException из недр
        // билдера. Говорим внятно: все вызовы репозитория и так в try/catch,
        // а верхний уровень проверяет настройки заранее.
        if (base.isBlank()) throw IllegalStateException("server address is not configured")
        val existing = cachedApi
        if (existing != null && cachedBase == base) return existing
        synchronized(this) {
            val again = cachedApi
            if (again != null && cachedBase == base) return again
            val api = buildApi(base, verName(context.applicationContext)) {
                // Плашка «Сохранение…» нужна только живому приложению: в тестах
                // интерфейса нет, а состояние Compose там ни к чему.
                it.addInterceptor(SavingInterceptor)
            }
            cachedBase = base
            cachedApi = api
            return api
        }
    }

    /** Сбросить клиента (после смены адреса). */
    fun invalidate() {
        synchronized(this) {
            cachedApi = null
            cachedBase = null
            TokenStore.clear()
        }
    }

    /** Полный URL картинки с токеном. */
    fun absolute(context: Context, path: String?): String? {
        if (path.isNullOrBlank()) return null
        val base = Settings.baseUrl(context)
        // Пока адрес не настроен, картинок нет — пустая ссылка лучше битой.
        if (base.isBlank() && !path.startsWith("http")) return null
        val full = if (path.startsWith("http://") || path.startsWith("https://")) {
            path
        } else {
            base.trimEnd('/') + "/" + path.trimStart('/')
        }
        val token = TokenStore.token ?: return full
        if (full.contains("token=")) return full
        val parsed = full.toHttpUrlOrNull() ?: return full
        return parsed.newBuilder().addQueryParameter("token", token).build().toString()
    }
}
