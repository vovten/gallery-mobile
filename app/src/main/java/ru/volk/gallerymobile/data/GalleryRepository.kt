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

    /** Строка в журнал на сервере: диагностика действий в интерфейсе. */
    suspend fun note(text: String) {
        CrashLog.note(context, text)
    }

    /** Настроено ли подключение — нужно до любых сетевых вызовов. */
    fun isConfigured(): Boolean = Settings.isConfigured(context)

    /** Есть ли адрес — от этого зависит, показывать ли экран настройки. */
    fun hasAddress(): Boolean = Settings.hasAddress(context)

    /** Свёрнута ли полка «В этот день». Вкус устройства, на сервер не ходим. */
    fun memsOpen(): Boolean = Settings.memsOpen(context)

    /** Галочки полок в настройках: выключенная полка не грузится и не рисуется. */
    fun memsOn(): Boolean = Settings.memsOn(context)

    fun setMemsOn(value: Boolean) = Settings.setMemsOn(context, value)

    fun eventsOn(): Boolean = Settings.eventsOn(context)

    fun setEventsOn(value: Boolean) = Settings.setEventsOn(context, value)

    fun setMemsOpen(value: Boolean) = Settings.setMemsOpen(context, value)

    /** Логин, если токена ещё нет. Возвращает текст ошибки или null. */
    suspend fun ensureAuth(): String? {
        if (TokenStore.token != null) return null
        // Без адреса сервера Retrofit собрать нельзя — говорим по-человечески,
        // а не роняем приложение исключением в недрах фабрики.
        if (Settings.baseUrl(context).isBlank()) return msgNoAddress()

        // СНАЧАЛА адрес, и только потом креды.
        // Иначе при неверном адресе и пустом логине человек всегда видел
        // «неверный логин или пароль» и правил не то поле.
        probeAddress()?.let { return it }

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
            when (e) {
                is java.net.UnknownHostException,
                is java.net.ConnectException,
                is java.net.SocketTimeoutException -> msgBadAddress()
                else -> t("Нет связи с сервером: ", "No connection to server: ") +
                    (e.message ?: t("сеть недоступна", "network unavailable"))
            }
        } catch (e: Exception) {
            t("Ошибка: ", "Error: ") + (e.message ?: e.javaClass.simpleName)
        }
    }

    /**
     * Проверить сам адрес: отвечает ли по нему галерея.
     * Возвращает текст ошибки или null, если адрес в порядке.
     */
    private suspend fun probeAddress(): String? = try {
        api.health()
        null
    } catch (e: HttpException) {
        // Сервер ответил, но это не наша галерея (404 и прочее).
        msgBadAddress()
    } catch (e: com.google.gson.JsonSyntaxException) {
        // По адресу живёт что-то другое: роутер, веб-морда, кто угодно.
        msgBadAddress()
    } catch (e: IOException) {
        when (e) {
            is java.net.UnknownHostException,
            is java.net.ConnectException,
            is java.net.SocketTimeoutException -> msgBadAddress()
            else -> t("Нет связи с сервером: ", "No connection to server: ") +
                (e.message ?: t("сеть недоступна", "network unavailable"))
        }
    } catch (e: Exception) {
        // Пустой/кривой адрес Retrofit отбивает ещё в билдере.
        msgBadAddress()
    }

    // Тексты ошибок собраны в одном месте. Один и тот же случай звучит по-разному
    // в зависимости от того, откуда его читают: с главного экрана надо сказать,
    // где править, а на самом экране настроек человек уже там — лишние слова мешают.

    /** Адрес не введён вообще. */
    fun msgNoAddress(): String =
        t("Укажите адрес сервера в настройках", "Set the server address in settings")

    /**
     * Логин/пароль пустые или сервер их не принял.
     * @param inSettings true — текст для экрана настроек, false — для главного экрана.
     */
    fun msgCheckCreds(inSettings: Boolean = false): String = if (inSettings) {
        t("Неверно указан логин или пароль", "Wrong login or password")
    } else {
        t(
            "Неверно указан логин или пароль в настройках приложения",
            "Wrong login or password in the app settings"
        )
    }

    /**
     * Адрес сервера неверный или недоступный.
     * @param inSettings true — текст для экрана настроек, false — для главного экрана.
     */
    fun msgBadAddress(inSettings: Boolean = false): String = if (inSettings) {
        t(
            "Неверно указан адрес сервера или сервер недоступен",
            "Wrong server address or the server is unreachable"
        )
    } else {
        t(
            "Неверно указан адрес сервера в настройках приложения или сервер недоступен",
            "Wrong server address in the app settings or the server is unreachable"
        )
    }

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
        month: Int? = null,
        kind: String? = null,
        fav: Boolean? = null,
        hidden: Boolean? = null,
        notes: Boolean? = null,
        valbum: Long? = null,
        scope: String? = null,
        day: String? = null,
        tz: Int? = null,
        place: String? = null
    ): PhotoPage? {
        if (ensureAuth() != null) return null
        return try {
            api.photos(
                limit = limit, offset = offset, sort = sort,
                dir = dir, year = year, month = month, kind = kind, fav = fav,
                hidden = hidden, notes = notes, valbum = valbum,
                scope = scope, day = day, tz = tz, place = place
            )
        } catch (e: HttpException) {
            if (e.code() == 401) {
                dropAuth()
                try {
                    api.photos(
                        limit = limit, offset = offset, sort = sort,
                        dir = dir, year = year, month = month, kind = kind, fav = fav,
                        hidden = hidden, notes = notes, valbum = valbum,
                        scope = scope, day = day, tz = tz, place = place
                    )
                } catch (e2: Exception) {
                    null
                }
            } else null
        } catch (e: Exception) {
            null
        }
    }

    /** id всей выборки — для «＋ Альбом» из места или запроса. */
    suspend fun viewIds(
        q: String? = null, dir: String? = null, year: Int? = null,
        month: Int? = null, kind: String? = null, valbum: Long? = null,
        place: String? = null
    ): List<Long> {
        ensureAuth()
        return try {
            api.ids(q = q, dir = dir, year = year, month = month,
                    kind = kind, valbum = valbum, place = place).ids
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Похожие на фото. Тот же контракт, что у ленты: та же модель ответа. */
    suspend fun similar(id: Long, limit: Int = 60, offset: Int = 0): PhotoPage? {
        if (ensureAuth() != null) return null
        return try {
            api.similar(id = id, limit = limit, offset = offset)
        } catch (e: HttpException) {
            if (e.code() == 401) {
                dropAuth()
                try { api.similar(id = id, limit = limit, offset = offset) }
                catch (e2: Exception) { null }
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
        month: Int? = null,
        kind: String? = null,
        sort: String? = null,
        fav: Boolean? = null,
        hidden: Boolean? = null,
        notes: Boolean? = null,
        valbum: Long? = null,
        place: String? = null
    ): PhotoPage? {
        ensureAuth()
        return try {
            api.search(
                q = query, limit = limit, offset = offset,
                dir = dir, year = year, month = month, kind = kind, sort = sort,
                fav = fav, hidden = hidden, notes = notes, valbum = valbum,
                place = place
            )
        } catch (e: Exception) {
            null
        }
    }

    /** Полка «В этот день». Пояс обязателен: сервер живёт в UTC. */
    suspend fun memories(tz: Int): MemoriesResponse? {
        if (ensureAuth() != null) return null
        return try {
            api.memories(tz)
        } catch (e: Exception) {
            null
        }
    }

    /** Чипсы событий. Пустой список — либо нечего предлагать, либо сервер молчит. */
    suspend fun eventChips(limit: Int = 20): List<EventChip> {
        if (ensureAuth() != null) return emptyList()
        return try {
            val tz = (java.util.TimeZone.getDefault().getOffset(
                System.currentTimeMillis()) / 60000)
            api.eventSuggest(limit, tz).events
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun acceptEvent(key: String): EventAcceptResponse? {
        if (ensureAuth() != null) return null
        return try {
            api.eventAccept(EventKeyRequest(key))
        } catch (e: Exception) {
            null
        }
    }

    suspend fun skipEvent(key: String): Boolean {
        if (ensureAuth() != null) return false
        return try {
            api.eventSkip(EventKeyRequest(key))
            true
        } catch (e: Exception) {
            false
        }
    }

    suspend fun folders(parent: String? = null, q: String? = null): List<Folder> {
        ensureAuth()
        return try {
            api.folders(parent, q).folders
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun timeline(dir: String? = null, q: String? = null, kind: String? = null,
                         fav: Boolean? = null, hidden: Boolean? = null,
                         notes: Boolean? = null,
                         valbum: Long? = null, scope: String? = null,
                         place: String? = null): List<YearEntry> {
        ensureAuth()
        return try {
            // именованные аргументы: позиционные уже один раз поехали, когда
            // между hidden и valbum вставили новый флаг
            api.timeline(dir = dir, q = q, kind = kind, fav = fav,
                         hidden = hidden, notes = notes,
                         valbum = valbum, scope = scope, place = place).years
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Цифры воронки; пусто, если сервер не ответил — тогда цифр просто нет. */
    suspend fun kindCounts(dir: String? = null, year: Int? = null,
                           month: Int? = null, valbum: Long? = null): Map<String, Int> {
        ensureAuth()
        return try {
            api.kindCounts(dir, year, month, valbum).counts
        } catch (e: Exception) {
            emptyMap()
        }
    }

    /** Заметки этого фото: пустой список, если сервер не ответил. */
    suspend fun notes(id: Long): List<PhotoNote> {
        if (ensureAuth() != null) return emptyList()
        return try {
            api.notes(id).notes
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Создать заметку, поправить свою или удалить. Новая заметка — text без note. */
    suspend fun saveNote(id: Long, text: String?, note: Long? = null,
                         delete: Boolean = false): NotesResponse? {
        if (ensureAuth() != null) return null
        return try {
            api.saveNote(NoteRequest(id = id, text = text, note = note,
                delete = if (delete) true else null))
        } catch (e: Exception) {
            null
        }
    }

    /** Сердечко: добавить/убрать файл из личного избранного. */
    suspend fun setFavorite(id: Long, on: Boolean): FavoriteResponse? {
        if (ensureAuth() != null) return null
        return try {
            api.favorite(FavoriteRequest(id, on))
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Попросить сервер перекодировать ролик. Возвращает состояние
     * (done/running/fail), при сетевой ошибке — "fail": экран скажет
     * «попробуйте позже», и это будет правдой.
     */
    suspend fun ensureVideoFix(id: Long): String {
        ensureAuth()?.let { return "fail" }
        return try {
            (api.videoFixStart(id).state ?: "running")
        } catch (e: Exception) {
            "fail"
        }
    }

    /** Скрыть файл от всех или вернуть обратно (только админ). null — успех. */
    suspend fun setHidden(id: Long, on: Boolean): String? {
        ensureAuth()?.let { return it }
        return try {
            val r = api.hidePhoto(HideRequest(id, on))
            r.error
        } catch (e: HttpException) {
            when (e.code()) {
                401 -> {
                    dropAuth()
                    t("Сессия истекла — войдите заново", "The session expired — sign in again")
                }
                403 -> t("Скрывать файлы может только админ", "Only the admin can hide files")
                else -> serverErrorText(e) ?: msgServerError(e.code())
            }
        } catch (e: Exception) {
            t("Нет связи с сервером", "No connection to the server")
        }
    }

    /**
     * Правка даты съёмки (только админ). date — «ГГГГ-ММ-ДДTЧЧ:ММ» в часах телефона,
     * reset = true — вернуть дату из файла (EXIF). Файл при этом не меняется.
     */
    suspend fun setPhotoDate(id: Long, date: String?, reset: Boolean): DateEdit {
        ensureAuth()?.let { return DateEdit(error = it) }
        // смещение часового пояса в минутах (Омск = +360); сервер хранит
        // время так, чтобы при этом же смещении показать ровно введённое
        val tz = (java.util.TimeZone.getDefault()
            .getOffset(System.currentTimeMillis()) / 60000)
        return try {
            val r = api.photoDate(DateRequest(id, date, tz, if (reset) true else null))
            if (r.ok) DateEdit(r.ts, r.date, null)
            else DateEdit(error = r.error
                ?: t("Сервер не подтвердил правку", "The server did not confirm the change"))
        } catch (e: HttpException) {
            val body = serverErrorText(e)
            DateEdit(error = when (e.code()) {
                401 -> {
                    dropAuth()
                    t("Сессия истекла — войдите заново", "The session expired — sign in again")
                }
                403 -> body ?: t("Менять дату может только админ", "Only the admin can change the date")
                404 -> t("Фото не найдено", "Photo not found")
                else -> body ?: msgServerError(e.code())
            })
        } catch (e: Exception) {
            DateEdit(error = t("Нет связи с сервером", "No connection to the server"))
        }
    }

    /**
     * Пакетно скрыть или вернуть выделенные файлы. null — успех.
     * Если сервер ещё не знает пакетного метода (404/405), проходим по одному:
     * так приложение работает и со старой галереей.
     */
    suspend fun setHiddenMany(ids: List<Long>, on: Boolean): String? {
        if (ids.isEmpty()) return null
        ensureAuth()?.let { return it }
        return try {
            val r = api.hidePhotos(ManyRequest(ids, on))
            r.error
        } catch (e: HttpException) {
            when (e.code()) {
                404, 405 -> {
                    var first: String? = null
                    for (id in ids) {
                        val one = setHidden(id, on)
                        if (one != null && first == null) first = one
                    }
                    first
                }
                401 -> {
                    dropAuth()
                    t("Сессия истекла — войдите заново", "The session expired — sign in again")
                }
                403 -> t("Скрывать файлы может только админ", "Only the admin can hide files")
                else -> serverErrorText(e) ?: msgServerError(e.code())
            }
        } catch (e: Exception) {
            t("Нет связи с сервером", "No connection to the server")
        }
    }

    /**
     * Пакетно удалить выделенные файлы (только админ). null — успех.
     * Так же, как и со скрытием: нет пакетного метода на сервере — идём по одному.
     */
    suspend fun deletePhotos(ids: List<Long>): String? {
        if (ids.isEmpty()) return null
        ensureAuth()?.let { return it }
        return try {
            val r = api.deletePhotos(ManyRequest(ids))
            r.error
        } catch (e: HttpException) {
            when (e.code()) {
                404, 405 -> {
                    var first: String? = null
                    for (id in ids) {
                        val one = deletePhoto(id)
                        if (one != null && first == null) first = one
                    }
                    first
                }
                401 -> {
                    dropAuth()
                    t("Сессия истекла — войдите заново", "The session expired — sign in again")
                }
                403 -> serverErrorText(e)
                    ?: t("Удалять фотографии может только администратор", "Only an administrator can delete photos")
                else -> serverErrorText(e) ?: msgServerError(e.code())
            }
        } catch (e: IOException) {
            t("Нет связи с сервером", "No connection to the server")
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

    /**
     * Виртуальные альбомы. Ошибку не отдаём: пустой список читается как
     * «альбомов нет», а ругаться на недоступный сервер уже есть где.
     */
    suspend fun vAlbums(): List<VAlbum> = vAlbumsData().list

    /** Тот же список плюс спрятанные: им нужен настройкам, а не ленте. */
    suspend fun vAlbumsData(): VAlbumList {
        if (ensureAuth() != null) return VAlbumList()
        return try {
            api.vAlbums()
        } catch (e: Exception) {
            VAlbumList()
        }
    }

    /** Спрятать чужой альбом у себя или вернуть. null — успех. */
    suspend fun hideVAlbum(albumId: Long, on: Boolean): String? {
        ensureAuth()?.let { return it }
        return try {
            val r = api.hideVAlbum(AlbumShareRequest(albumId, on))
            if (r.ok) null else (r.error ?: t("Сервер не подтвердил", "The server did not confirm"))
        } catch (e: HttpException) {
            albumError(e)
        } catch (e: IOException) {
            t("Нет связи с сервером", "No connection to the server")
        } catch (e: Exception) {
            t("Не удалось изменить список: ", "Could not change the list: ") +
                (e.message ?: e.javaClass.simpleName)
        }
    }

    /** Создать альбом: (альбом, ошибка). Ровно одно из двух не null. */
    suspend fun createVAlbum(title: String, shared: Boolean): Pair<VAlbum?, String?> {
        ensureAuth()?.let { return null to it }
        return try {
            val r = api.createVAlbum(AlbumCreateRequest(title, shared))
            r.album to if (r.ok) null else (r.error ?: msgServerError(200))
        } catch (e: HttpException) {
            null to albumError(e)
        } catch (e: IOException) {
            null to t("Нет связи с сервером", "No connection to the server")
        } catch (e: Exception) {
            null to (t("Не удалось создать альбом: ", "Could not create the album: ") +
                (e.message ?: e.javaClass.simpleName))
        }
    }

    /** Положить выделенные файлы в альбом. null — успех. */
    suspend fun addToAlbum(albumId: Long, ids: List<Long>): String? {
        if (ids.isEmpty()) return null
        ensureAuth()?.let { return it }
        return try {
            val r = api.addToAlbum(AlbumIdsRequest(albumId, ids))
            if (r.ok) null else (r.error ?: t("Сервер не подтвердил добавление", "The server did not confirm"))
        } catch (e: HttpException) {
            albumError(e)
        } catch (e: IOException) {
            t("Нет связи с сервером", "No connection to the server")
        } catch (e: Exception) {
            t("Не удалось добавить: ", "Could not add: ") + (e.message ?: e.javaClass.simpleName)
        }
    }

    /** Убрать файлы из альбома (сами файлы остаются). null — успех. */
    suspend fun removeFromAlbum(albumId: Long, ids: List<Long>): String? {
        if (ids.isEmpty()) return null
        ensureAuth()?.let { return it }
        return try {
            val r = api.removeFromAlbum(AlbumIdsRequest(albumId, ids))
            if (r.ok) null else (r.error ?: t("Сервер не подтвердил удаление", "The server did not confirm"))
        } catch (e: HttpException) {
            albumError(e)
        } catch (e: IOException) {
            t("Нет связи с сервером", "No connection to the server")
        } catch (e: Exception) {
            t("Не удалось убрать: ", "Could not remove: ") + (e.message ?: e.javaClass.simpleName)
        }
    }

    /** Удалить альбом целиком. Файлы при этом никуда не денутся. */
    suspend fun deleteVAlbum(albumId: Long): String? {
        ensureAuth()?.let { return it }
        return try {
            val r = api.deleteVAlbum(AlbumIdRequest(albumId))
            if (r.ok) null else (r.error ?: t("Сервер не подтвердил удаление", "The server did not confirm"))
        } catch (e: HttpException) {
            albumError(e)
        } catch (e: IOException) {
            t("Нет связи с сервером", "No connection to the server")
        } catch (e: Exception) {
            t("Не удалось удалить альбом: ", "Could not delete the album: ") +
                (e.message ?: e.javaClass.simpleName)
        }
    }

    /** Открыть свой альбом всем или снова закрыть. null — успех, иначе текст. */
    /** Гостевые ссылки альбома: (список, ошибка). */
    suspend fun albumLinks(albumId: Long): Pair<List<AlbumLink>, String?> {
        ensureAuth()?.let { return emptyList<AlbumLink>() to it }
        return try {
            api.albumLinks(albumId).list to null
        } catch (e: HttpException) {
            emptyList<AlbumLink>() to albumError(e)
        } catch (e: IOException) {
            emptyList<AlbumLink>() to t("Нет связи с сервером", "No connection to the server")
        } catch (e: Exception) {
            emptyList<AlbumLink>() to (t("Не удалось получить ссылки: ", "Could not load links: ") +
                (e.message ?: e.javaClass.simpleName))
        }
    }

    /** Создать гостевую ссылку: (ссылка, ошибка). */
    suspend fun createAlbumLink(
        albumId: Long,
        days: Int,
        password: String?,
        upload: Boolean
    ): Pair<AlbumLink?, String?> {
        ensureAuth()?.let { return null to it }
        return try {
            val r = api.createAlbumLink(AlbumLinkRequest(albumId, days, password, upload))
            if (r.ok && r.url != null) {
                AlbumLink(
                    token = r.token ?: "",
                    albumId = albumId,
                    url = r.url,
                    expires = r.expires,
                    upload = upload,
                    password = !password.isNullOrBlank()
                ) to null
            } else {
                null to (r.error ?: t("Сервер не подтвердил", "The server did not confirm"))
            }
        } catch (e: HttpException) {
            null to albumError(e)
        } catch (e: IOException) {
            null to t("Нет связи с сервером", "No connection to the server")
        } catch (e: Exception) {
            null to (t("Не удалось создать ссылку: ", "Could not create the link: ") +
                (e.message ?: e.javaClass.simpleName))
        }
    }

    /** Отозвать ссылку: null — получилось. */
    suspend fun revokeAlbumLink(token: String): String? {
        ensureAuth()?.let { return it }
        return try {
            val r = api.revokeAlbumLink(TokenRequest(token))
            if (r.ok) null else (r.error ?: t("Сервер не подтвердил", "The server did not confirm"))
        } catch (e: HttpException) {
            albumError(e)
        } catch (e: IOException) {
            t("Нет связи с сервером", "No connection to the server")
        } catch (e: Exception) {
            t("Не удалось отозвать: ", "Could not revoke: ") +
                (e.message ?: e.javaClass.simpleName)
        }
    }

    suspend fun shareVAlbum(albumId: Long, on: Boolean): String? {
        ensureAuth()?.let { return it }
        return try {
            val r = api.shareVAlbum(AlbumShareRequest(albumId, on))
            if (r.ok) null else (r.error ?: t("Сервер не подтвердил", "The server did not confirm"))
        } catch (e: HttpException) {
            albumError(e)
        } catch (e: IOException) {
            t("Нет связи с сервером", "No connection to the server")
        } catch (e: Exception) {
            t("Не удалось изменить доступ: ", "Could not change access: ") +
                (e.message ?: e.javaClass.simpleName)
        }
    }

    /**
     * Переименовать альбом. Возвращает пару «ошибка, новое имя»: имя нужно,
     * чтобы мобилка показала его сразу, не дожидаясь перезагрузки списка.
     */
    suspend fun renameVAlbum(albumId: Long, title: String): Pair<String?, String?> {
        ensureAuth()?.let { return it to null }
        return try {
            val r = api.renameVAlbum(AlbumRenameRequest(albumId, title))
            if (r.ok) null to (r.album?.title ?: title)
            else (r.error ?: t("Сервер не подтвердил", "The server did not confirm")) to null
        } catch (e: HttpException) {
            albumError(e) to null
        } catch (e: IOException) {
            t("Нет связи с сервером", "No connection to the server") to null
        } catch (e: Exception) {
            (t("Не удалось переименовать: ", "Could not rename: ") +
                (e.message ?: e.javaClass.simpleName)) to null
        }
    }

    /** Выдать/отозвать доступ к альбому. null — успех, иначе текст ошибки. */
    suspend fun setAlbumAccess(albumId: Long, userId: Long, on: Boolean): String? {
        ensureAuth()?.let { return it }
        return try {
            val r = api.albumAccess(AlbumAccessRequest(albumId, userId, on))
            if (r.ok) null else (r.error ?: t("Сервер не подтвердил", "The server did not confirm"))
        } catch (e: HttpException) {
            albumError(e)
        } catch (e: IOException) {
            t("Нет связи с сервером", "No connection to the server")
        } catch (e: Exception) {
            t("Не удалось изменить доступ: ", "Could not change access: ") +
                (e.message ?: e.javaClass.simpleName)
        }
    }

    /** Учётные записи для админского раздела: (данные, ошибка). */
    suspend fun adminUsers(): Pair<AdminUsersResponse?, String?> {
        ensureAuth()?.let { return null to it }
        return try {
            api.adminUsers() to null
        } catch (e: HttpException) {
            null to adminError(e)
        } catch (e: IOException) {
            null to t("Нет связи с сервером", "No connection to the server")
        } catch (e: Exception) {
            null to (t("Не удалось получить список: ", "Could not load the list: ") +
                (e.message ?: e.javaClass.simpleName))
        }
    }

    /** Сколько занято у конкретного человека — для карточки в админке. */
    suspend fun adminUploadState(userId: Long): UploadState? {
        if (ensureAuth() != null) { return null }
        return try {
            api.adminUploadState(userId)
        } catch (e: Exception) {
            null
        }
    }

    /** Создать/изменить/удалить учётку. Возвращает обновлённый список. */
    suspend fun adminUser(req: AdminUserRequest): Pair<AdminUsersResponse?, String?> {
        ensureAuth()?.let { return null to it }
        return try {
            api.adminUser(req) to null
        } catch (e: HttpException) {
            null to adminError(e)
        } catch (e: IOException) {
            null to t("Нет связи с сервером", "No connection to the server")
        } catch (e: Exception) {
            null to (t("Не удалось сохранить: ", "Could not save: ") +
                (e.message ?: e.javaClass.simpleName))
        }
    }

    /** Подпапки для дерева доступов. Ошибку гасим: пустой список = «дальше пусто». */
    suspend fun adminTree(parent: String): List<String> {
        if (ensureAuth() != null) return emptyList()
        return try {
            api.adminTree(parent).folders
        } catch (e: Exception) {
            emptyList()
        }
    }

    // ---- глобальные настройки, мусор, люди (только админ) -------------------

    suspend fun adminSettings(): Pair<AdminSettings?, String?> {
        ensureAuth()?.let { return null to it }
        return try {
            api.adminSettings() to null
        } catch (e: Exception) {
            null to adminFailure(e, t("Не удалось получить настройки: ", "Could not load settings: "))
        }
    }

    suspend fun saveSettings(req: AdminSettingsRequest): Pair<AdminSettings?, String?> {
        ensureAuth()?.let { return null to it }
        return try {
            api.saveSettings(req) to null
        } catch (e: Exception) {
            null to adminFailure(e, t("Не удалось сохранить: ", "Could not save: "))
        }
    }

    suspend fun adminScanConfig(): AdminScanConfig? {
        if (ensureAuth() != null) return null
        return try {
            api.adminScanConfig()
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Сохранить расписания: скан целиком и, если передали, очистку корзины.
     * Блок trash уходит отдельным объектом — сервер не трогает его, когда
     * блока нет, поэтому правка скана не сбрасывает срок хранения.
     */
    suspend fun saveScanConfig(
        scan: AdminScanConfig,
        trash: AdminTrashConfig?
    ): Pair<AdminScanConfig?, String?> {
        ensureAuth()?.let { return null to it }
        val body = mutableMapOf<String, Any>(
            "mode" to scan.mode,
            "every" to scan.everySec,
            "at" to scan.at,
            "tz" to scan.tz
        )
        if (trash != null) {
            body["trash"] = mapOf(
                "mode" to trash.mode,
                "every" to trash.everySec,
                "at" to trash.at,
                "days" to trash.days
            )
        }
        return try {
            api.saveScanConfig(body) to null
        } catch (e: Exception) {
            null to adminFailure(e, t("Не удалось сохранить расписание: ", "Could not save the schedule: "))
        }
    }

    /**
     * Запустить полный скан вручную. 409 («уже идёт») считаем успехом: работа
     * делается, просто не нами.
     */
    suspend fun scanNow(): Pair<Boolean, String?> {
        ensureAuth()?.let { return false to it }
        return try {
            api.scanNow()
            true to null
        } catch (e: HttpException) {
            if (e.code() == 409) true to null
            else false to adminFailure(e, t("Не удалось запустить скан: ",
                                            "Could not start the scan: "))
        } catch (e: Exception) {
            false to adminFailure(e, t("Не удалось запустить скан: ",
                                       "Could not start the scan: "))
        }
    }

    /**
     * Процент полного скана. Ошибку глотаем в null: это опрос раз в секунду,
     * и падать из-за одного таймаута незачем — просто спросим ещё раз.
     */
    suspend fun scanProgress(): ScanProgress? {
        ensureAuth()?.let { return null }
        return try {
            api.scanState()
        } catch (e: Exception) {
            null
        }
    }

    suspend fun adminTrash(
        view: String,
        offset: Int,
        q: String,
        limit: Int = 60
    ): Pair<TrashResponse?, String?> {
        ensureAuth()?.let { return null to it }
        return try {
            api.adminTrash(limit = limit, offset = offset, view = view, q = q.ifBlank { null }) to null
        } catch (e: Exception) {
            null to adminFailure(e, t("Не удалось получить мусор: ", "Could not load trash: "))
        }
    }

    /**
     * Группы дубликатов. Первый вызов считает сервис поиска (~4 с), дальше
     * галерея отдаёт из своего кэша, поэтому листать страницы дёшево.
     */
    suspend fun duplicates(offset: Int = 0, limit: Int = 40, t: Double = 0.999,
                           auto: Int = 0):
        Pair<DupResponse?, String?> {
        ensureAuth()?.let { return null to it }
        return try {
            val r = api.duplicates(t = t, limit = limit, offset = offset, auto = auto)
            if (r.error != null && r.groups.isEmpty()) {
                null to r.error
            } else {
                r to null
            }
        } catch (e: Exception) {
            null to adminFailure(e, t("Не удалось найти дубликаты: ", "Could not find duplicates: "))
        }
    }

    /** label: 1 — мусор, 0 — оставить, null — снять метку. */
    suspend fun trashLabel(id: Long, label: Int?): Pair<TrashLabelResponse?, String?> {
        ensureAuth()?.let { return null to it }
        return try {
            api.trashLabel(TrashLabelRequest(id, label)) to null
        } catch (e: Exception) {
            null to adminFailure(e, t("Не удалось поставить метку: ", "Could not set the label: "))
        }
    }

    suspend fun trashTrain(): Pair<TrashTrainResponse?, String?> {
        ensureAuth()?.let { return null to it }
        return try {
            api.trashTrain() to null
        } catch (e: Exception) {
            null to adminFailure(e, t("Ошибка обучения: ", "Training failed: "))
        }
    }

    suspend fun adminFaces(
        minSize: Int,
        unnamedOnly: Boolean,
        offset: Int,
        limit: Int = 60,
        q: String? = null
    ): Pair<FacesResponse?, String?> {
        ensureAuth()?.let { return null to it }
        return try {
            api.adminFaces(
                limit = limit,
                offset = offset,
                minSize = minSize,
                named = if (unnamedOnly) "no" else null,
                q = q?.trim()?.takeIf { it.isNotEmpty() }
            ) to null
        } catch (e: Exception) {
            null to adminFailure(e, t("Не удалось получить людей: ", "Could not load people: "))
        }
    }

    /** Дата рождения человека. Пустая строка стирает дату. */
    suspend fun faceBirth(id: Long, birth: String): Pair<BirthReply?, String?> {
        ensureAuth()?.let { return null to it }
        return try {
            api.faceBirth(FaceBirthRequest(id, birth)) to null
        } catch (e: Exception) {
            null to adminFailure(e, t("Не удалось сохранить дату: ", "Could not save the date: "))
        }
    }

    suspend fun faceName(id: Long, name: String): Pair<FaceNameResponse?, String?> {
        ensureAuth()?.let { return null to it }
        return try {
            api.faceName(FaceNameRequest(id, name)) to null
        } catch (e: Exception) {
            null to adminFailure(e, t("Не удалось сохранить имя: ", "Could not save the name: "))
        }
    }

    /** Слить кластеры лиц в один: все лица и имена переходят в один человек. */
    suspend fun facesMerge(ids: List<Long>): Pair<FaceMergeResponse?, String?> {
        ensureAuth()?.let { return null to it }
        return try {
            api.facesMerge(FaceMergeRequest(ids)) to null
        } catch (e: Exception) {
            null to adminFailure(e, t("Не удалось объединить: ", "Could not merge: "))
        }
    }

    /** Общая часть ошибок админских запросов: 401/403/400 и текст сервера. */
    private fun adminFailure(e: Exception, prefix: String): String = when (e) {
        is HttpException -> adminError(e)
        is IOException -> t("Нет связи с сервером", "No connection to the server")
        else -> prefix + (e.message ?: e.javaClass.simpleName)
    }

    private fun adminError(e: HttpException): String = when (e.code()) {
        401 -> {
            dropAuth()
            t("Сессия истекла — войдите заново", "The session expired — sign in again")
        }
        403 -> t("Нужны права администратора", "Administrator rights required")
        400 -> serverErrorText(e) ?: t("Сервер не принял запрос", "The server rejected the request")
        else -> serverErrorText(e) ?: msgServerError(e.code())
    }

    /** Одинаковые ошибки всех альбомных запросов: 401/403/404 и текст сервера. */
    private fun albumError(e: HttpException): String = when (e.code()) {
        401 -> {
            dropAuth()
            t("Сессия истекла — войдите заново", "The session expired — sign in again")
        }
        403 -> serverErrorText(e) ?: t("Нет прав на этот альбом", "No rights to this album")
        400 -> serverErrorText(e) ?: t("Сервер не принял запрос", "The server rejected the request")
        404 -> t("Альбом не найден — возможно, его уже удалили", "Album not found — it may have been deleted")
        else -> serverErrorText(e) ?: msgServerError(e.code())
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

    /**
     * Админ ли текущий пользователь. Галерея отвечает этим полем в /api/me.
     * null — узнать не удалось (нет связи): тогда кнопку удаления не показываем,
     * чтобы обычный человек не упирался в 403.
     */
    suspend fun isAdmin(): Boolean? = meInfo()?.user?.isAdmin

    /**
     * Ответ /api/me целиком: из него берём и админа, и разрешённые пункты воронки.
     * null — сервер недоступен или сессия истекла (сбрасываем авторизацию).
     */
    suspend fun meInfo(): LoginResponse? {
        if (ensureAuth() != null) return null
        return try {
            api.me()
        } catch (e: HttpException) {
            if (e.code() == 401) dropAuth()
            null
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Сменить свой пароль (первый вход с временным или просто по желанию).
     * Возвращает текст ошибки или null.
     *
     * После успеха сервер сбрасывает все сессии, поэтому новый пароль и новый токен
     * надо сохранить сразу: иначе следующий запуск пытался бы войти старым паролем
     * и человек видел бы «неверный логин или пароль» на ровном месте.
     */
    suspend fun changePassword(new: String): String? {
        // Старый (временный) пароль берём из настроек: человек только что вошёл с ним.
        val old = Settings.password(context)
        return try {
            val r = api.changePassword(PasswordRequest(old, new))
            if (!r.ok) {
                r.error ?: t("Не удалось сменить пароль", "Could not change the password")
            } else {
                Settings.save(context, Settings.baseUrl(context),
                    Settings.username(context), new)
                val tok = r.token
                if (!tok.isNullOrBlank()) {
                    TokenStore.token = tok
                    Settings.saveToken(context, tok, r.expiresIn)
                }
                null
            }
        } catch (e: HttpException) {
            if (e.code() == 401) {
                Settings.clearToken(context)
                t("Сессия истекла — войдите заново", "Session expired — sign in again")
            } else {
                serverErrorText(e) ?: msgServerError(e.code())
            }
        } catch (e: IOException) {
            t("Нет связи с сервером: ", "No connection to server: ") +
                (e.message ?: t("сеть недоступна", "network unavailable"))
        } catch (e: Exception) {
            t("Ошибка: ", "Error: ") + (e.message ?: e.javaClass.simpleName)
        }
    }

    /**
     * Удалить фото с сервера (файл уезжает в корзину, запись из базы убирается).
     * Возвращает null при успехе либо текст ошибки для показа человеку.
     */
    suspend fun deletePhoto(id: Long): String? {
        ensureAuth()?.let { return it }
        return try {
            val r = api.deletePhoto(DeleteRequest(id))
            if (r.ok) null
            else r.error ?: t("Сервер не подтвердил удаление", "The server did not confirm deletion")
        } catch (e: HttpException) {
            val fromBody = serverErrorText(e)
            when (e.code()) {
                401 -> {
                    dropAuth()
                    t("Сессия истекла — войдите заново", "The session expired — sign in again")
                }
                403 -> fromBody
                    ?: t("Удалять фотографии может только администратор", "Only an administrator can delete photos")
                404 -> t("Фотография не найдена — возможно, её уже удалили", "Photo not found — it may have been deleted already")
                else -> fromBody ?: msgServerError(e.code())
            }
        } catch (e: IOException) {
            when (e) {
                is java.net.UnknownHostException,
                is java.net.ConnectException,
                is java.net.SocketTimeoutException ->
                    t("Нет связи с сервером — фото не удалено", "No connection to the server — the photo was not deleted")
                else -> t("Нет связи с сервером: ", "No connection to the server: ") +
                    (e.message ?: t("сеть недоступна", "network unavailable"))
            }
        } catch (e: Exception) {
            t("Не удалось удалить: ", "Could not delete: ") + (e.message ?: e.javaClass.simpleName)
        }
    }

    /** Текст ошибки из тела ответа: сервер кладёт туда {"error": "..."}. */
    private fun serverErrorText(e: HttpException): String? = try {
        val body = e.response()?.errorBody()?.string()
        if (body.isNullOrBlank()) null
        else com.google.gson.Gson().fromJson(body, ErrorResponse::class.java)?.error?.takeIf { it.isNotBlank() }
    } catch (ex: Exception) {
        null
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
     * Что вышло из проверки адреса: текст для экрана и рабочий адрес.
     *
     * Адрес возвращается не тот, что человек набрал, а тот, которым реально
     * пустили: «gallery.example.com» без схемы может оказаться и HTTPS, и HTTP —
     * выясняем это сами и запоминаем найденное.
     */
    data class CheckResult(val msg: String, val base: String = "") {
        val ok: Boolean get() = msg == "OK"
    }

    /**
     * Проверка соединения для экрана настроек.
     *
     * Схему руками вводить не заставляем: сначала стучимся в /api/health —
     * так видно, галерея ли вообще по этому адресу, — и только потом логинимся.
     * Поэтому «неверный пароль» больше не путается с «неверным адресом»,
     * а стёртое «https://» не превращается в загадку.
     */
    suspend fun testConnection(baseUrl: String, user: String, pass: String): CheckResult {
        val raw = baseUrl.trim()
        if (raw.isEmpty()) return CheckResult(msgBadAddress(inSettings = true))

        // Явно заданную схему проверяем первой, но не считаем приговором:
        // «http://» на сервере, который живёт только по https, — это не неверный
        // логин. Без схемы — пробуем оба варианта, начиная с более вероятного.
        val explicit = raw.startsWith("http://") || raw.startsWith("https://")
        val candidates = if (explicit) listOf(raw, flipScheme(raw)) else guessSchemes(raw)

        var firstErr: String? = null
        for (cand in candidates) {
            val base = if (cand.endsWith("/")) cand else "$cand/"
            val host = try {
                java.net.URI(base).host
            } catch (e: Exception) {
                null
            }
            if (host.isNullOrBlank()) continue

            val api = buildProbeApi(base)
            // 1. по этому адресу вообще галерея?
            // Заодно смотрим, куда нас привели переадресации: если сервер сам
            // увёл с http на https, логиниться надо уже по конечному адресу —
            // POST через редирект превращается в GET и получает «auth required».
            var resolved = base
            val healthErr = try {
                val resp = api.healthRaw()
                val finalUrl = resp.raw().request.url.toString()
                val cut = finalUrl.indexOf("/api/health")
                resolved = if (cut > 0) finalUrl.substring(0, cut + 1) else base
                null
            } catch (e: HttpException) {
                msgBadAddress(inSettings = true)
            } catch (e: com.google.gson.JsonSyntaxException) {
                msgBadAddress(inSettings = true)
            } catch (e: IOException) {
                ioMessage(e)
            } catch (e: Exception) {
                t("Сервер не отвечает: ", "Server is not responding: ") +
                    (e.message ?: e.javaClass.simpleName)
            }
            if (healthErr != null) {
                // Не тот адрес или не тот протокол — пробуем следующий вариант.
                if (firstErr == null) firstErr = healthErr
                continue
            }

            // 2. логин. Вердикт окончательный: по второй схеме не стучимся,
            // иначе сами себе устроим минутную блокировку.
            val loginApi = if (resolved == base) api else buildProbeApi(resolved)
            return loginCheck(loginApi, user, pass, resolved)
        }
        return CheckResult(firstErr ?: msgBadAddress(inSettings = true))
    }

    /** Сетевые сбои одного рода: адрес не тот, а не «сервер сломался». */
    private fun ioMessage(e: IOException): String = when (e) {
        is java.net.UnknownHostException,
        is java.net.ConnectException,
        is java.net.SocketTimeoutException -> msgBadAddress(inSettings = true)
        else -> t("Сервер не отвечает: ", "Server is not responding: ") +
            (e.message ?: t("нет сети", "no network"))
    }

    /**
     * Без схемы: для домашних адресов сначала HTTP, для имён — HTTPS.
     * Порядок только про скорость: если первый вариант не ответил галереей,
     * пробуем второй.
     */
    private fun guessSchemes(raw: String): List<String> {
        val hostPort = if (raw.startsWith("[")) {
            raw.substringBefore("]") + "]"
        } else {
            raw.substringBefore("/").substringBefore(":")
        }
        val host = hostPort.lowercase()
        val local = host.isEmpty() || host == "localhost" ||
            host.matches(Regex("""\d{1,3}(\.\d{1,3}){3}""")) ||
            host.endsWith(".local") || host.endsWith(".lan") ||
            host.endsWith(".home") || host.endsWith(".internal")
        return if (local) {
            listOf("http://$raw", "https://$raw")
        } else {
            listOf("https://$raw", "http://$raw")
        }
    }

    /** Та же схема наоборот: для «а вдруг сервер живёт только по другой». */
    private fun flipScheme(u: String): String =
        if (u.startsWith("http://")) {
            "https://" + u.removePrefix("http://")
        } else {
            "http://" + u.removePrefix("https://")
        }

    private fun buildProbeApi(base: String): GalleryApi {
        val client = okhttp3.OkHttpClient.Builder()
            .connectTimeout(6, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .build()
        return retrofit2.Retrofit.Builder()
            .baseUrl(base)
            .client(client)
            .addConverterFactory(retrofit2.converter.gson.GsonConverterFactory.create())
            .build()
            .create(GalleryApi::class.java)
    }

    /** Второй шаг проверки: логин по уже подтверждённому адресу. */
    private suspend fun loginCheck(
        api: GalleryApi,
        user: String,
        pass: String,
        base: String
    ): CheckResult = try {
        val resp = api.login(LoginRequest(user, pass, true))
        if (resp.token.isNullOrBlank()) CheckResult(msgNoToken()) else CheckResult("OK", base)
    } catch (e: HttpException) {
        CheckResult(
            when (e.code()) {
                401, 403 -> msgCheckCreds(inSettings = true)
                429 -> msgTooManyAttempts()
                else -> msgServerError(e.code())
            }
        )
    } catch (e: com.google.gson.JsonSyntaxException) {
        CheckResult(msgBadAddress(inSettings = true))
    } catch (e: IOException) {
        CheckResult(ioMessage(e))
    } catch (e: Exception) {
        CheckResult(t("Ошибка: ", "Error: ") + (e.message ?: e.javaClass.simpleName))
    }
}
