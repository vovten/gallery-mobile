package ru.vovten.gallery.data

import android.content.Context
import android.content.SharedPreferences
import ru.vovten.gallery.logic.normalizeBaseUrl

/**
 * App settings: the server address and the credentials.
 * Kept in SharedPreferences — they change without a rebuild.
 */
object Settings {
    private const val PREFS = "gallery_mobile_prefs"

    /**
     * The password and the session token live in a separate file, so that the
     * Android backup can skip it: Google's cloud has no business knowing the
     * password to someone's home gallery. Everything else is backed up as before.
     */
    private const val SECRETS = "gallery_mobile_secrets"
    private const val KEY_SECRETS_MOVED = "secrets_moved"

    private const val KEY_BASE_URL = "base_url"
    private const val KEY_USER = "username"
    private const val KEY_PASS = "password"
    private const val KEY_TOKEN = "token"
    private const val KEY_TOKEN_EXP = "token_exp"
    private const val KEY_SEARCH_DELAY = "search_delay_ms"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_LANG = "lang"
    private const val KEY_PHONE_PROMPT = "phone_prompt_done"
    private const val KEY_PHONE_SYNC = "phone_sync_on"
    private const val KEY_PHONE_BAD = "phone_bad_files"
    private const val KEY_PHONE_BAD_VER = "phone_bad_ver"
    private const val KEY_PHONE_DIRS = "phone_dirs"
    private const val KEY_PHONE_OWNER = "phone_owner"
    private const val KEY_MEMS_OPEN = "mems_open"
    private const val KEY_MEMS_ON = "mems_on"
    private const val KEY_EVENTS_ON = "events_on"

    // There are deliberately no defaults: someone else's server inside someone
    // else's app is either a dead address or someone else's data. Until it is
    // configured, we say so.
    private const val DEFAULT_BASE = ""
    private const val DEFAULT_USER = ""
    private const val DEFAULT_PASS = ""

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * The secret file: password and session token.
     *
     * The old build kept them next to the settings, so the first read moves them
     * over and wipes the old keys — otherwise a phone that upgraded would still
     * have the password in the backed-up file.
     */
    private fun secrets(context: Context): SharedPreferences {
        val app = context.applicationContext
        val sec = app.getSharedPreferences(SECRETS, Context.MODE_PRIVATE)
        if (sec.getBoolean(KEY_SECRETS_MOVED, false)) return sec
        val old = prefs(context)
        val edit = sec.edit().putBoolean(KEY_SECRETS_MOVED, true)
        if (!sec.contains(KEY_PASS) && old.contains(KEY_PASS)) {
            edit.putString(KEY_PASS, old.getString(KEY_PASS, "") ?: "")
        }
        if (!sec.contains(KEY_TOKEN) && old.contains(KEY_TOKEN)) {
            edit.putString(KEY_TOKEN, old.getString(KEY_TOKEN, ""))
            edit.putLong(KEY_TOKEN_EXP, old.getLong(KEY_TOKEN_EXP, 0L))
        }
        edit.apply()
        old.edit().remove(KEY_PASS).remove(KEY_TOKEN).remove(KEY_TOKEN_EXP).apply()
        return sec
    }

    fun baseUrl(context: Context): String {
        val p = prefs(context)
        // The key exists but the value is empty — the address was erased on purpose.
        if (p.contains(KEY_BASE_URL)) {
            val raw = p.getString(KEY_BASE_URL, "") ?: ""
            return if (raw.isBlank()) "" else normalize(raw)
        }
        return DEFAULT_BASE
    }

    // An empty value is a deliberate choice, not "not configured". We tell them
    // apart by the presence of the key: otherwise an erased login would silently
    // fall back to the default and the field would look like it never saves.
    fun username(context: Context): String {
        val p = prefs(context)
        return if (p.contains(KEY_USER)) p.getString(KEY_USER, "") ?: "" else DEFAULT_USER
    }

    fun password(context: Context): String {
        val p = secrets(context)
        return if (p.contains(KEY_PASS)) p.getString(KEY_PASS, "") ?: "" else DEFAULT_PASS
    }

    /** Whether the connection is configured: the gallery needs an address and a login. */
    fun isConfigured(context: Context): Boolean = baseUrl(context).isNotBlank() && username(context).isNotBlank()

    /** Whether there is an address at all — this decides if the setup screen is shown. */
    fun hasAddress(context: Context): Boolean = baseUrl(context).isNotBlank()

    /** The pause after typing ends before a request; the web used 1200 ms. */
    fun searchDelayMs(context: Context): Long = prefs(context).getLong(KEY_SEARCH_DELAY, 1500L).coerceIn(300L, 4000L)

    fun setSearchDelayMs(
        context: Context,
        value: Long,
    ) {
        prefs(context).edit().putLong(KEY_SEARCH_DELAY, value.coerceIn(300L, 4000L)).apply()
    }

    /** "dark" | "light" | "system" */
    fun themeMode(context: Context): String = prefs(context).getString(KEY_THEME, "dark") ?: "dark"

    fun setThemeMode(
        context: Context,
        value: String,
    ) {
        prefs(context).edit().putString(KEY_THEME, value).apply()
    }

    /** The "On this day" shelf is enabled in the settings. */
    fun memsOn(context: Context): Boolean = prefs(context).getBoolean(KEY_MEMS_ON, true)

    fun setMemsOn(
        context: Context,
        value: Boolean,
    ) {
        prefs(context).edit().putBoolean(KEY_MEMS_ON, value).apply()
    }

    /** The "Make an album?" shelf is enabled in the settings. */
    fun eventsOn(context: Context): Boolean = prefs(context).getBoolean(KEY_EVENTS_ON, true)

    fun setEventsOn(
        context: Context,
        value: Boolean,
    ) {
        prefs(context).edit().putBoolean(KEY_EVENTS_ON, value).apply()
    }

    /** Is the "On this day" shelf expanded? Yes by default: it is a gift, not a nag. */
    fun memsOpen(context: Context): Boolean = prefs(context).getBoolean(KEY_MEMS_OPEN, true)

    fun setMemsOpen(
        context: Context,
        value: Boolean,
    ) {
        prefs(context).edit().putBoolean(KEY_MEMS_OPEN, value).apply()
    }

    /** "ru" | "en" */
    fun lang(context: Context): String = prefs(context).getString(KEY_LANG, "ru")?.takeIf { it == "en" } ?: "ru"

    fun setLang(
        context: Context,
        value: String,
    ) {
        prefs(context).edit().putString(KEY_LANG, if (value == "en") "en" else "ru").apply()
    }

    /**
     * Save the credentials. Empty values are a legitimate choice: the person may
     * have erased the field. So we store them as is instead of putting the
     * defaults back.
     */
    fun save(
        context: Context,
        baseUrl: String,
        user: String,
        pass: String,
    ) {
        val base = baseUrl.trim()
        prefs(context).edit()
            .putString(KEY_BASE_URL, if (base.isEmpty()) "" else normalize(base))
            .putString(KEY_USER, user.trim())
            .apply()
        secrets(context).edit()
            .putString(KEY_PASS, pass)
            .remove(KEY_TOKEN)
            .remove(KEY_TOKEN_EXP)
            .apply()
        TokenStore.clear()
        // The login changed — this is another person now: the previous upload is
        // switched off, or the files would land in the new user's folder.
        PhoneUpload.onAccountChanged(context)
    }

    /** The token lives for 30 days — there is no point in signing in on every launch. */
    fun saveToken(
        context: Context,
        token: String,
        expiresInSeconds: Long?,
    ) {
        val exp =
            System.currentTimeMillis() +
                ((expiresInSeconds ?: 2_592_000L) * 1000L) - 60_000L
        prefs(context).edit().remove(KEY_TOKEN).remove(KEY_TOKEN_EXP).apply()
        secrets(context).edit()
            .putString(KEY_TOKEN, token)
            .putLong(KEY_TOKEN_EXP, exp)
            .apply()
    }

    fun loadToken(context: Context): String? {
        val p = secrets(context)
        val token = p.getString(KEY_TOKEN, null) ?: return null
        val exp = p.getLong(KEY_TOKEN_EXP, 0L)
        if (exp in 1 until System.currentTimeMillis()) {
            p.edit().remove(KEY_TOKEN).remove(KEY_TOKEN_EXP).apply()
            return null
        }
        return token
    }

    fun clearToken(context: Context) {
        secrets(context).edit().remove(KEY_TOKEN).remove(KEY_TOKEN_EXP).apply()
    }

    /**
     * Sign out: forget the password and the session, keep the address and the
     * login. There is no reason to type them again, while the password is the
     * "sign in" itself: no request goes anywhere without it. The settings screen
     * stays open — the app has no other place to sign in.
     */
    fun logout(context: Context) {
        secrets(context).edit()
            .remove(KEY_PASS)
            .remove(KEY_TOKEN)
            .remove(KEY_TOKEN_EXP)
            .apply()
        TokenStore.clear()
    }

    /** The canonical form of the address lives in logic: one implementation, covered by tests. */
    private fun normalize(raw: String): String = normalizeBaseUrl(raw)

    /** The canonical address — for the "did it change" check without rewriting the text field. */
    fun normalizedBaseUrl(raw: String): String = normalize(raw)

    /**
     * Have we already asked about uploading photos from the phone?
     *
     * We ask once: after that people go to the settings themselves if they change
     * their mind. A nagging dialog on every launch is the worst thing to do with
     * personal photos.
     */
    fun phonePrompted(context: Context): Boolean = prefs(context).getBoolean(KEY_PHONE_PROMPT, false)

    fun setPhonePrompted(
        context: Context,
        value: Boolean,
    ) {
        prefs(context).edit().putBoolean(KEY_PHONE_PROMPT, value).apply()
    }

    /**
     * Upload from the phone is switched on by the person. Off by default: other
     * people's photos must not travel to the server without explicit consent.
     */
    fun phoneSyncOn(context: Context): Boolean = prefs(context).getBoolean(KEY_PHONE_SYNC, false)

    fun setPhoneSyncOn(
        context: Context,
        value: Boolean,
    ) {
        prefs(context).edit().putBoolean(KEY_PHONE_SYNC, value).apply()
    }

    /**
     * The folders the person picked for uploading. Empty means upload nothing:
     * the app does not decide on its own where the files come from.
     *
     * The set belongs to each login. There is one phone but several accounts on
     * the server: the folder choice used to live in a shared place, so the next
     * person to sign in saw someone else's folders and could carry their photos
     * into a foreign folder. The old shared set moves once to its owner
     * (`phoneOwner`), so nothing of Vova's was lost.
     */
    fun phoneDirs(context: Context): Set<String> {
        val p = prefs(context)
        val login = dirsLogin(context)
        val key = "$KEY_PHONE_DIRS:$login"
        if (p.contains(key)) {
            return (p.getStringSet(key, emptySet()) ?: emptySet()).toSet()
        }
        // moving the old shared set — only for whoever enabled the upload
        val legacy = p.getStringSet(KEY_PHONE_DIRS, emptySet()) ?: emptySet()
        if (legacy.isNotEmpty() && login.isNotBlank() && phoneOwner(context) == login) {
            p.edit().putStringSet(key, legacy).remove(KEY_PHONE_DIRS).apply()
            return legacy.toSet()
        }
        return emptySet()
    }

    /** The login the folder set belongs to. Empty — nobody has signed in yet. */
    private fun dirsLogin(context: Context): String = username(context).trim().lowercase()

    /**
     * Who enabled the upload. There is one phone but several users on the server:
     * without this mark, switching the account carried the files into a foreign
     * folder.
     */
    fun phoneOwner(context: Context): String = prefs(context).getString(KEY_PHONE_OWNER, "") ?: ""

    fun setPhoneOwner(
        context: Context,
        value: String,
    ) {
        prefs(context).edit().putString(KEY_PHONE_OWNER, value.trim()).apply()
    }

    fun setPhoneDirs(
        context: Context,
        dirs: Set<String>,
    ) {
        val key = "$KEY_PHONE_DIRS:${dirsLogin(context)}"
        prefs(context).edit().putStringSet(key, dirs).apply()
    }

    /**
     * Files the phone cannot hand over (deleted, in the cloud, broken).
     *
     * The key is uri plus size: if the file changes, the key changes and we try
     * again. Without this list one unreadable photo restarted on every run and
     * kept the counter at zero.
     */
    fun phoneBad(context: Context): MutableSet<String> =
        (prefs(context).getStringSet(KEY_PHONE_BAD, emptySet()) ?: emptySet())
            .toMutableSet()

    fun setPhoneBad(
        context: Context,
        bad: Set<String>,
    ) {
        prefs(context).edit().putStringSet(KEY_PHONE_BAD, bad.take(500).toSet()).apply()
    }

    /** The version that built the "bad" file list. */
    fun phoneBadVer(context: Context): String = prefs(context).getString(KEY_PHONE_BAD_VER, "") ?: ""

    fun setPhoneBadVer(
        context: Context,
        ver: String,
    ) {
        prefs(context).edit().putString(KEY_PHONE_BAD_VER, ver).apply()
    }
}

/** The session token. Kept in memory; a restart signs in again. */
object TokenStore {
    @Volatile
    var token: String? = null

    fun clear() {
        token = null
    }
}
