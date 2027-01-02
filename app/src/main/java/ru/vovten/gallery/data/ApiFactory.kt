package ru.vovten.gallery.data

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
 * Retrofit for the current server address + token substitution.
 *
 * Scheme: POST api/login -> token -> Authorization: Bearer <token>.
 * Images (/img/...) are authorised via ?token=, we add it in [absolute].
 */
object ApiFactory {
    /**
     * A DNS resolver that keeps the last good answer.
     *
     * Makes up to three attempts with a growing pause before giving up, so a single
     * empty reply from the resolver does not fail the request. A successful answer is
     * remembered per host name and served back when every attempt fails.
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
                    try {
                        Thread.sleep(300L * (attempt + 1))
                    } catch (ignored: InterruptedException) {
                    }
                }
            }
            synchronized(known) { known[hostname] }?.let { return it }
            throw last ?: java.net.UnknownHostException(hostname)
        }
    }

    /**
     * Any request that writes to the server raises the common "Saving…" plate
     * (see [ru.vovten.gallery.ui.Saving]).
     *
     * So the indicator works everywhere and the same way: favourites, hiding, date
     * editing, albums, accounts, settings, faces. The exceptions are service ones:
     * sign-in/sign-out, password change, sending logs and uploading files from the
     * phone (there is its own progress bar and dozens of requests per file).
     */
    private object SavingInterceptor : okhttp3.Interceptor {
        override fun intercept(chain: okhttp3.Interceptor.Chain): okhttp3.Response {
            val req = chain.request()
            val path = req.url.encodedPath
            val writes =
                when (req.method) {
                    "POST", "PUT", "PATCH", "DELETE" -> true
                    else -> false
                }
            // Scanning and training on the rubbish is not "saving": they have their
            // own life, a percentage by the button. The "Saving…" plate lied there.
            // Asking for a light copy of a video is not saving either: the plate
            // landed on top of the viewer on every clip and read as a stuck app.
            val quiet =
                path.startsWith("/api/upload/") ||
                    path == "/api/login" || path == "/api/logout" ||
                    path == "/api/password" || path == "/api/client-log" ||
                    path == "/api/scan" || path == "/api/video/fix" ||
                    path == "/api/admin/trash/train"
            if (!writes || quiet) return chain.proceed(req)
            val delete = path.contains("delete") || path.contains("trash")
            ru.vovten.gallery.ui.Saving.begin(
                if (delete) "Удаление…" else "Сохранение…",
            )
            try {
                return chain.proceed(req)
            } finally {
                ru.vovten.gallery.ui.Saving.end()
            }
        }
    }

    /** The app version from the manifest: it goes in every request as X-Client. */
    @Volatile private var verCached: String? = null

    private fun verName(ctx: Context): String {
        verCached?.let { return it }
        val v =
            try {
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
     * A client with all our rules except the "Saving…" plate: stubborn DNS, upload
     * timeouts, X-Client, token, log.
     *
     * A separate function — so that the integration tests check exactly the stack
     * that goes into the APK, and not its retelling in the test.
     */
    internal fun baseClient(version: String): OkHttpClient.Builder =
        OkHttpClient.Builder()
            .dns(StickyDns)
            .retryOnConnectionFailure(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            // Writing one chunk is megabytes over the phone's Wi-Fi. The default 10
            // seconds tore the upload in mid-word: the server received 1–2 MB while the
            // file was considered broken.
            .writeTimeout(180, TimeUnit.SECONDS)
            // The version — in every request: from the server journal one sees at once
            // which build is on the phone (complaints of "it does not work" cannot be told
            // from an old APK without it).
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header("X-Client", "gallerymobile/" + version)
                        .build(),
                )
            }
            .addInterceptor { chain ->
                val req = chain.request()
                val token = TokenStore.token
                val out =
                    if (token != null && req.header("Authorization") == null) {
                        req.newBuilder().header("Authorization", "Bearer $token").build()
                    } else {
                        req
                    }
                chain.proceed(out)
            }
            .addInterceptor(
                HttpLoggingInterceptor().apply {
                    level = HttpLoggingInterceptor.Level.BASIC
                },
            )

    /**
     * Build [GalleryApi] for an arbitrary address — the same way as in the app.
     * Needed for the integration tests: a real Retrofit, a real OkHttp, a real HTTP
     * server in the test.
     */
    internal fun buildApi(
        baseUrl: String,
        version: String = "test",
        decorate: ((OkHttpClient.Builder) -> Unit)? = null,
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
        // With an empty address Retrofit throws IllegalArgumentException from the
        // depths of the builder. We say it clearly: all repository calls are in
        // try/catch anyway, while the top level checks the settings in advance.
        if (base.isBlank()) check(false) { "server address is not configured" }
        val existing = cachedApi
        if (existing != null && cachedBase == base) return existing
        synchronized(this) {
            val again = cachedApi
            if (again != null && cachedBase == base) return again
            val api =
                buildApi(base, verName(context.applicationContext)) {
                    // The "Saving…" plate is needed only by a live app: there is no
                    // interface in tests, and Compose state is of no use there.
                    it.addInterceptor(SavingInterceptor)
                }
            cachedBase = base
            cachedApi = api
            return api
        }
    }

    /** Reset the client (after changing the address). */
    fun invalidate() {
        synchronized(this) {
            cachedApi = null
            cachedBase = null
            TokenStore.clear()
        }
    }

    /** The full URL of an image with the token. */
    fun absolute(
        context: Context,
        path: String?,
    ): String? {
        if (path.isNullOrBlank()) return null
        val base = Settings.baseUrl(context)
        // While the address is not configured there are no images — an empty link is better than a broken one.
        if (base.isBlank() && !path.startsWith("http")) return null
        val full =
            if (path.startsWith("http://") || path.startsWith("https://")) {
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
