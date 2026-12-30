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
    private const val KEY_PHONE_PROMPT = "phone_prompt_done"
    private const val KEY_PHONE_SYNC = "phone_sync_on"
    private const val KEY_PHONE_BAD = "phone_bad_files"
    private const val KEY_PHONE_BAD_VER = "phone_bad_ver"
    private const val KEY_PHONE_DIRS = "phone_dirs"
    private const val KEY_PHONE_OWNER = "phone_owner"
    private const val KEY_MEMS_OPEN = "mems_open"
    private const val KEY_MEMS_ON = "mems_on"
    private const val KEY_EVENTS_ON = "events_on"

    // Умолчаний нет намеренно: чужой сервер в чужом приложении — это либо
    // мёртвый адрес, либо чужие данные. Пока не настроено — говорим об этом.
    private const val DEFAULT_BASE = ""
    private const val DEFAULT_USER = ""
    private const val DEFAULT_PASS = ""

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun baseUrl(context: Context): String {
        val p = prefs(context)
        // Ключ есть, а значение пустое — человек стёр адрес специально.
        if (p.contains(KEY_BASE_URL)) {
            val raw = p.getString(KEY_BASE_URL, "") ?: ""
            return if (raw.isBlank()) "" else normalize(raw)
        }
        return DEFAULT_BASE
    }

    // Пустое значение — это осознанный выбор, а не «не настроено».
    // Различаем по наличию ключа: иначе стёртый логин молча возвращался бы
    // к умолчанию, и поле выглядело бы так, будто его не сохраняют.
    fun username(context: Context): String {
        val p = prefs(context)
        return if (p.contains(KEY_USER)) p.getString(KEY_USER, "") ?: "" else DEFAULT_USER
    }

    fun password(context: Context): String {
        val p = prefs(context)
        return if (p.contains(KEY_PASS)) p.getString(KEY_PASS, "") ?: "" else DEFAULT_PASS
    }

    /** Настроено ли подключение: без адреса и логина галерея не работает. */
    fun isConfigured(context: Context): Boolean =
        baseUrl(context).isNotBlank() && username(context).isNotBlank()

    /** Есть ли вообще адрес — от этого зависит, показывать ли экран настройки. */
    fun hasAddress(context: Context): Boolean = baseUrl(context).isNotBlank()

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

    /** Полка «В этот день» развёрнута? По умолчанию да: это подарок, не докука. */
    /** Полка «В этот день» включена в настройках. */
    fun memsOn(context: Context): Boolean = prefs(context).getBoolean(KEY_MEMS_ON, true)

    fun setMemsOn(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_MEMS_ON, value).apply()
    }

    /** Полка «Собрать альбом?» включена в настройках. */
    fun eventsOn(context: Context): Boolean = prefs(context).getBoolean(KEY_EVENTS_ON, true)

    fun setEventsOn(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_EVENTS_ON, value).apply()
    }

    fun memsOpen(context: Context): Boolean =
        prefs(context).getBoolean(KEY_MEMS_OPEN, true)

    fun setMemsOpen(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_MEMS_OPEN, value).apply()
    }

    /** "ru" | "en" */
    fun lang(context: Context): String =
        prefs(context).getString(KEY_LANG, "ru")?.takeIf { it == "en" } ?: "ru"

    fun setLang(context: Context, value: String) {
        prefs(context).edit().putString(KEY_LANG, if (value == "en") "en" else "ru").apply()
    }

    /**
     * Сохранить учётные данные. Пустые значения — законный выбор: человек мог
     * стереть поле. Поэтому пишем как есть, а не подставляем умолчания обратно.
     */
    fun save(context: Context, baseUrl: String, user: String, pass: String) {
        val base = baseUrl.trim()
        prefs(context).edit()
            .putString(KEY_BASE_URL, if (base.isEmpty()) "" else normalize(base))
            .putString(KEY_USER, user.trim())
            .putString(KEY_PASS, pass)
            .remove(KEY_TOKEN)
            .remove(KEY_TOKEN_EXP)
            .apply()
        TokenStore.clear()
        // Сменили логин — это уже другой человек: выгрузка прежнего гасится,
        // иначе файлы полетели бы в каталог нового пользователя.
        PhoneUpload.onAccountChanged(context)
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

    /**
     * Выйти из учётной записи: забываем пароль и сессию, адрес и логин оставляем.
     * Их вводить заново незачем, а пароль — это и есть «вход»: без него ни один
     * запрос не уйдёт. Экран настроек при этом остаётся открытым — другого
     * места для входа в приложении нет.
     */
    fun logout(context: Context) {
        prefs(context).edit()
            .remove(KEY_PASS)
            .remove(KEY_TOKEN)
            .remove(KEY_TOKEN_EXP)
            .apply()
        TokenStore.clear()
    }

    private fun normalize(raw: String): String {
        var v = raw.trim()
        if (v.isEmpty()) return ""
        if (!v.startsWith("http://") && !v.startsWith("https://")) v = "http://$v"
        if (!v.endsWith("/")) v += "/"
        return v
    }

    /** Приведённый к канону адрес — для сравнения «изменилось ли» без правки текста в поле. */
    fun normalizedBaseUrl(raw: String): String = normalize(raw)

    /**
     * Спрашивали ли уже про заливку фото с телефона.
     *
     * Спрашиваем один раз: дальше человек сам заходит в настройки, если передумал.
     * Навязчивое окно при каждом запуске — худшее, что можно сделать с личными фото.
     */
    fun phonePrompted(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PHONE_PROMPT, false)

    fun setPhonePrompted(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_PHONE_PROMPT, value).apply()
    }

    /**
     * Выгрузка с телефона включена самим человеком. По умолчанию — выключено:
     * чужие снимки не должны уезжать на сервер без явного согласия.
     */
    fun phoneSyncOn(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PHONE_SYNC, false)

    fun setPhoneSyncOn(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_PHONE_SYNC, value).apply()
    }

    /**
     * Каталоги, которые человек выбрал для выгрузки. Пусто — не выгружаем
     * ничего: приложение не решает за него, откуда брать файлы.
     *
     * Набор — свой у каждого логина. Телефон один, а учёток на сервере
     * несколько: раньше выбор папок лежал в общем месте, и человек,
     * вошедший следом, видел чужие каталоги и мог увезти свои снимки
     * в чужую папку. Старый общий набор один раз переезжает к своему
     * хозяину (`phoneOwner`), чтобы у Вовы ничего не пропало.
     */
    fun phoneDirs(context: Context): Set<String> {
        val p = prefs(context)
        val login = dirsLogin(context)
        val key = "$KEY_PHONE_DIRS:$login"
        if (p.contains(key)) {
            return (p.getStringSet(key, emptySet()) ?: emptySet()).toSet()
        }
        // перенос старого общего набора — только тому, кто включил выгрузку
        val legacy = p.getStringSet(KEY_PHONE_DIRS, emptySet()) ?: emptySet()
        if (legacy.isNotEmpty() && login.isNotBlank() && phoneOwner(context) == login) {
            p.edit().putStringSet(key, legacy).remove(KEY_PHONE_DIRS).apply()
            return legacy.toSet()
        }
        return emptySet()
    }

    /** Логин, к которому относится набор каталогов. Пустой — ещё не входили. */
    private fun dirsLogin(context: Context): String = username(context).trim().lowercase()

    /**
     * Кто включил выгрузку. Телефон один, а пользователей на сервере несколько:
     * без этой пометки смена аккаунта увозила файлы в чужой каталог.
     */
    fun phoneOwner(context: Context): String =
        prefs(context).getString(KEY_PHONE_OWNER, "") ?: ""

    fun setPhoneOwner(context: Context, value: String) {
        prefs(context).edit().putString(KEY_PHONE_OWNER, value.trim()).apply()
    }

    fun setPhoneDirs(context: Context, dirs: Set<String>) {
        val key = "$KEY_PHONE_DIRS:${dirsLogin(context)}"
        prefs(context).edit().putStringSet(key, dirs).apply()
    }

    /**
     * Файлы, которые телефон отдать не может (удалены, в облаке, битые).
     *
     * Ключ — uri + размер: если файл изменится, ключ станет другим и мы
     * попробуем снова. Без этого списка один нечитаемый снимок каждый заход
     * начинал заново и держал счётчик на нуле.
     */
    fun phoneBad(context: Context): MutableSet<String> =
        (prefs(context).getStringSet(KEY_PHONE_BAD, emptySet()) ?: emptySet())
            .toMutableSet()

    fun setPhoneBad(context: Context, bad: Set<String>) {
        prefs(context).edit().putStringSet(KEY_PHONE_BAD, bad.take(500).toSet()).apply()
    }

    /** Версия, при которой собирался список «плохих» файлов. */
    fun phoneBadVer(context: Context): String =
        prefs(context).getString(KEY_PHONE_BAD_VER, "") ?: ""

    fun setPhoneBadVer(context: Context, ver: String) {
        prefs(context).edit().putString(KEY_PHONE_BAD_VER, ver).apply()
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
