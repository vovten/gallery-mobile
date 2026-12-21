package ru.volk.gallerymobile.data

import android.content.Context

/**
 * Настройки приложения: адрес сервера и учётные данные.
 * Хранятся в SharedPreferences — меняются без пересборки.
 */
object Settings {

    private const val PREFS = "gallery_mobile_prefs"
    private const val KEY_BASE_URL = "base_url"
    private const val KEY_USER = "username"
    private const val KEY_PASS = "password"
    private const val KEY_TOKEN = "token"
    private const val KEY_TOKEN_EXP = "token_exp"
    private const val KEY_SEARCH_DELAY = "search_delay_ms"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_LANG = "lang"

    private const val DEFAULT_BASE = "http://192.168.1.10:8091/"
    private const val DEFAULT_USER = "guest"
    private const val DEFAULT_PASS = ""

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun baseUrl(context: Context): String =
        normalize(prefs(context).getString(KEY_BASE_URL, null) ?: DEFAULT_BASE)

    fun username(context: Context): String =
        prefs(context).getString(KEY_USER, null)?.takeIf { it.isNotBlank() } ?: DEFAULT_USER

    fun password(context: Context): String =
        prefs(context).getString(KEY_PASS, null)?.takeIf { it.isNotBlank() } ?: DEFAULT_PASS

    /** Пауза после конца ввода перед запросом; в вебе было 1200 мс. */
    fun searchDelayMs(context: Context): Long =
        prefs(context).getLong(KEY_SEARCH_DELAY, 1500L).coerceIn(300L, 4000L)

    fun setSearchDelayMs(context: Context, value: Long) {
        prefs(context).edit().putLong(KEY_SEARCH_DELAY, value.coerceIn(300L, 4000L)).apply()
    }

    /** "dark" | "light" | "system" */
    fun themeMode(context: Context): String =
        prefs(context).getString(KEY_THEME, "dark") ?: "dark"

    fun setThemeMode(context: Context, value: String) {
        prefs(context).edit().putString(KEY_THEME, value).apply()
    }

    /** "ru" | "en" */
    fun lang(context: Context): String =
        prefs(context).getString(KEY_LANG, "ru")?.takeIf { it == "en" } ?: "ru"

    fun setLang(context: Context, value: String) {
        prefs(context).edit().putString(KEY_LANG, if (value == "en") "en" else "ru").apply()
    }

    fun save(context: Context, baseUrl: String, user: String, pass: String) {
        prefs(context).edit()
            .putString(KEY_BASE_URL, normalize(baseUrl))
            .putString(KEY_USER, user.trim())
            .putString(KEY_PASS, pass)
            .remove(KEY_TOKEN)
            .remove(KEY_TOKEN_EXP)
            .apply()
        TokenStore.clear()
    }

    /** Токен живёт 30 дней — на телефоне нет смысла логиниться при каждом запуске. */
    fun saveToken(context: Context, token: String, expiresInSeconds: Long?) {
        val exp = System.currentTimeMillis() +
            ((expiresInSeconds ?: 2_592_000L) * 1000L) - 60_000L
        prefs(context).edit()
            .putString(KEY_TOKEN, token)
            .putLong(KEY_TOKEN_EXP, exp)
            .apply()
    }

    fun loadToken(context: Context): String? {
        val p = prefs(context)
        val token = p.getString(KEY_TOKEN, null) ?: return null
        val exp = p.getLong(KEY_TOKEN_EXP, 0L)
        if (exp in 1 until System.currentTimeMillis()) {
            p.edit().remove(KEY_TOKEN).remove(KEY_TOKEN_EXP).apply()
            return null
        }
        return token
    }

    fun clearToken(context: Context) {
        prefs(context).edit().remove(KEY_TOKEN).remove(KEY_TOKEN_EXP).apply()
    }

    private fun normalize(raw: String): String {
        var v = raw.trim()
        if (v.isEmpty()) v = DEFAULT_BASE
        if (!v.startsWith("http://") && !v.startsWith("https://")) v = "http://$v"
        if (!v.endsWith("/")) v += "/"
        return v
    }
}

/** Токен сессии. Живёт в памяти, при рестарте логинимся заново. */
object TokenStore {
    @Volatile
    var token: String? = null

    fun clear() {
        token = null
    }
}
