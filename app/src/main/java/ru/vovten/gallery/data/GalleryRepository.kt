package ru.vovten.gallery.data

import android.content.Context
import retrofit2.HttpException
import ru.vovten.gallery.ui.t
import java.io.IOException

/**
 * The data layer: sign-in, the photo feed, search, folders, the timeline.
 * All network errors are swallowed here; the caller gets a result or null.
 */
class GalleryRepository(private val context: Context) {
    private val api get() = ApiFactory.api(context)

    /** A line into the server journal: diagnostics of UI actions. */
    suspend fun note(text: String) {
        CrashLog.note(context, text)
    }

    /** Whether the connection is configured — needed before any network call. */
    fun isConfigured(): Boolean = Settings.isConfigured(context)

    /** Whether there is an address — this decides if the setup screen is shown. */
    fun hasAddress(): Boolean = Settings.hasAddress(context)

    /** Is the "On this day" shelf collapsed? A matter of device taste, we do not ask the server. */
    fun memsOpen(): Boolean = Settings.memsOpen(context)

    /** The shelf ticks in the settings: a disabled shelf is neither loaded nor drawn. */
    fun memsOn(): Boolean = Settings.memsOn(context)

    fun setMemsOn(value: Boolean) = Settings.setMemsOn(context, value)

    fun eventsOn(): Boolean = Settings.eventsOn(context)

    fun setEventsOn(value: Boolean) = Settings.setEventsOn(context, value)

    fun setMemsOpen(value: Boolean) = Settings.setMemsOpen(context, value)

    /** Sign in when there is no token yet. Returns an error text or null. */
    suspend fun ensureAuth(): String? {
        if (TokenStore.token != null) return null
        // Retrofit cannot be built without a server address — we say it in plain
        // words instead of crashing inside the factory.
        if (Settings.baseUrl(context).isBlank()) return msgNoAddress()

        // The ADDRESS first, and only then the credentials.
        // Otherwise, with a wrong address and an empty login, people always saw
        // "wrong login or password" and fixed the wrong field.
        probeAddress()?.let { return it }

        // A login without a password happens (guest sign-in), but an empty login does not.
        if (Settings.username(context).isBlank()) return msgCheckCreds()

        // On the phone the token survives a restart: 30 days, no point bothering the server.
        Settings.loadToken(context)?.let {
            TokenStore.token = it
            return null
        }
        return try {
            val resp =
                api.login(
                    LoginRequest(
                        username = Settings.username(context),
                        password = Settings.password(context),
                        remember = true,
                    ),
                )
            val tok = resp.token
            if (tok.isNullOrBlank()) {
                msgNoToken()
            } else {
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
                is java.net.SocketTimeoutException,
                -> msgBadAddress()
                else ->
                    t("Нет связи с сервером: ", "No connection to server: ") +
                        (e.message ?: t("сеть недоступна", "network unavailable"))
            }
        } catch (e: Exception) {
            t("Ошибка: ", "Error: ") + (e.message ?: e.javaClass.simpleName)
        }
    }

    /**
     * Check the address itself: does a gallery answer at it.
     * Returns an error text, or null when the address is fine.
     */
    private suspend fun probeAddress(): String? =
        try {
            api.health()
            null
        } catch (e: HttpException) {
            // The server answered, but this is not our gallery (404 and the like).
            msgBadAddress()
        } catch (e: com.google.gson.JsonSyntaxException) {
            // Something else lives at this address: a router, a web page, anything.
            msgBadAddress()
        } catch (e: IOException) {
            when (e) {
                is java.net.UnknownHostException,
                is java.net.ConnectException,
                is java.net.SocketTimeoutException,
                -> msgBadAddress()
                else ->
                    t("Нет связи с сервером: ", "No connection to server: ") +
                        (e.message ?: t("сеть недоступна", "network unavailable"))
            }
        } catch (e: Exception) {
            // An empty or broken address is rejected by Retrofit itself in the builder.
            msgBadAddress()
        }

    // Error texts are gathered in one place. The same case sounds different
    // depending on where it is read: from the main screen one has to say where
    // to fix it, while on the settings screen the person is already there.

    /** No address was entered at all. */
    fun msgNoAddress(): String = t("Укажите адрес сервера в настройках", "Set the server address in settings")

    /**
     * The login or password is empty or the server rejected them.
     * @param inSettings true — the text for the settings screen, false — for the main one.
     */
    fun msgCheckCreds(inSettings: Boolean = false): String =
        if (inSettings) {
            t("Неверно указан логин или пароль", "Wrong login or password")
        } else {
            t(
                "Неверно указан логин или пароль в настройках приложения",
                "Wrong login or password in the app settings",
            )
        }

    /**
     * The server address is wrong or unreachable.
     * @param inSettings true — the text for the settings screen, false — for the main one.
     */
    fun msgBadAddress(inSettings: Boolean = false): String =
        if (inSettings) {
            t(
                "Неверно указан адрес сервера или сервер недоступен",
                "Wrong server address or the server is unreachable",
            )
        } else {
            t(
                "Неверно указан адрес сервера в настройках приложения или сервер недоступен",
                "Wrong server address in the app settings or the server is unreachable",
            )
        }

    /** The server blocked sign-in after a series of failures. */
    fun msgTooManyAttempts(): String =
        t(
            "Логин и пароль вводились несколько раз неправильно. Подождите минуту и попробуйте снова",
            "The login or password was entered wrong several times. Wait a minute and try again",
        )

    /** Other server codes — without a bare number. */
    fun msgServerError(code: Int): String =
        t(
            "Сервер не смог обработать запрос (код $code)",
            "The server could not handle the request (code $code)",
        )

    /** The server answered but gave no token. */
    fun msgNoToken(): String =
        t("Сервер не выдал токен входа — проверьте логин и пароль", "The server returned no login token — check the login and password")

    /** Drop the expired token and try again (for a 401 on any request). */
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
        place: String? = null,
    ): PhotoPage? {
        if (ensureAuth() != null) return null
        return try {
            api.photos(
                limit = limit,
                offset = offset,
                sort = sort,
                dir = dir,
                year = year,
                month = month,
                kind = kind,
                fav = fav,
                hidden = hidden,
                notes = notes,
                valbum = valbum,
                scope = scope,
                day = day,
                tz = tz,
                place = place,
            )
        } catch (e: HttpException) {
            if (e.code() == 401) {
                dropAuth()
                try {
                    api.photos(
                        limit = limit,
                        offset = offset,
                        sort = sort,
                        dir = dir,
                        year = year,
                        month = month,
                        kind = kind,
                        fav = fav,
                        hidden = hidden,
                        notes = notes,
                        valbum = valbum,
                        scope = scope,
                        day = day,
                        tz = tz,
                        place = place,
                    )
                } catch (e2: Exception) {
                    null
                }
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }
    }

    /** The id of the whole selection — for "＋ Album" from a place or a query. */
    suspend fun viewIds(
        q: String? = null,
        dir: String? = null,
        year: Int? = null,
        month: Int? = null,
        kind: String? = null,
        valbum: Long? = null,
        place: String? = null,
    ): List<Long> {
        ensureAuth()
        return try {
            api.ids(
                q = q,
                dir = dir,
                year = year,
                month = month,
                kind = kind,
                valbum = valbum,
                place = place,
            ).ids
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Similar to a photo. The same contract as the feed: the same response model. */
    suspend fun similar(
        id: Long,
        limit: Int = 60,
        offset: Int = 0,
    ): PhotoPage? {
        if (ensureAuth() != null) return null
        return try {
            api.similar(id = id, limit = limit, offset = offset)
        } catch (e: HttpException) {
            if (e.code() == 401) {
                dropAuth()
                try {
                    api.similar(id = id, limit = limit, offset = offset)
                } catch (e2: Exception) {
                    null
                }
            } else {
                null
            }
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
        place: String? = null,
    ): PhotoPage? {
        ensureAuth()
        return try {
            api.search(
                q = query,
                limit = limit,
                offset = offset,
                dir = dir,
                year = year,
                month = month,
                kind = kind,
                sort = sort,
                fav = fav,
                hidden = hidden,
                notes = notes,
                valbum = valbum,
                place = place,
            )
        } catch (e: Exception) {
            null
        }
    }

    /** The "On this day" shelf. The time zone is required: the server lives in UTC. */
    suspend fun memories(tz: Int): MemoriesResponse? {
        if (ensureAuth() != null) return null
        return try {
            api.memories(tz)
        } catch (e: Exception) {
            null
        }
    }

    /** Event chips. An empty list means either nothing to offer or a silent server. */
    suspend fun eventChips(limit: Int = 20): List<EventChip> {
        if (ensureAuth() != null) return emptyList()
        return try {
            val tz = (
                java.util.TimeZone.getDefault().getOffset(
                    System.currentTimeMillis(),
                ) / 60000
            )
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

    suspend fun folders(
        parent: String? = null,
        q: String? = null,
    ): List<Folder> {
        ensureAuth()
        return try {
            api.folders(parent, q).folders
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun timeline(
        dir: String? = null,
        q: String? = null,
        kind: String? = null,
        fav: Boolean? = null,
        hidden: Boolean? = null,
        notes: Boolean? = null,
        valbum: Long? = null,
        scope: String? = null,
        place: String? = null,
    ): List<YearEntry> {
        ensureAuth()
        return try {
            // named arguments: the positional ones already went wrong once when a
            // new flag was inserted between hidden and valbum
            api.timeline(
                dir = dir,
                q = q,
                kind = kind,
                fav = fav,
                hidden = hidden,
                notes = notes,
                valbum = valbum,
                scope = scope,
                place = place,
            ).years
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** The funnel counters; empty when the server did not answer — then there are simply no numbers. */
    suspend fun kindCounts(
        dir: String? = null,
        year: Int? = null,
        month: Int? = null,
        valbum: Long? = null,
    ): Map<String, Int> {
        ensureAuth()
        return try {
            api.kindCounts(dir, year, month, valbum).counts
        } catch (e: Exception) {
            emptyMap()
        }
    }

    /** Notes of this photo: an empty list when the server did not answer. */
    suspend fun notes(id: Long): List<PhotoNote> {
        if (ensureAuth() != null) return emptyList()
        return try {
            api.notes(id).notes
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Create a note, fix one's own or delete it. A new note is text without a note id. */
    suspend fun saveNote(
        id: Long,
        text: String?,
        note: Long? = null,
        delete: Boolean = false,
    ): NotesResponse? {
        if (ensureAuth() != null) return null
        return try {
            api.saveNote(
                NoteRequest(
                    id = id,
                    text = text,
                    note = note,
                    delete = if (delete) true else null,
                ),
            )
        } catch (e: Exception) {
            null
        }
    }

    /** The heart: add the file to personal favourites or remove it. */
    suspend fun setFavorite(
        id: Long,
        on: Boolean,
    ): FavoriteResponse? {
        if (ensureAuth() != null) return null
        return try {
            api.favorite(FavoriteRequest(id, on))
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Ask the server to transcode the video. Returns the state
     * (done/running/fail); on a network error — "fail": the screen will say "try
     * later", and that will be true.
     */
    suspend fun ensureVideoFix(id: Long): String {
        ensureAuth()?.let { return "fail" }
        return try {
            (api.videoFixStart(id).state ?: "running")
        } catch (e: Exception) {
            "fail"
        }
    }

    /**
     * Transcoding state for the clip: done / running / fail / none. The viewer
     * polls it while the server prepares a light copy, so playback starts on its
     * own instead of asking the person to press "Retry".
     */
    suspend fun videoFixState(id: Long): String {
        ensureAuth()?.let { return "fail" }
        return try {
            api.videoFixState(id).state ?: "none"
        } catch (e: Exception) {
            "none"
        }
    }

    /** Hide the file from everyone or bring it back (admin only). null — success. */
    suspend fun setHidden(
        id: Long,
        on: Boolean,
    ): String? {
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
     * Editing the shot date (admin only). date is "YYYY-MM-DDTHH:MM" in the phone's
     * hours, reset = true — take the date from the file (EXIF). The file itself
     * does not change.
     */
    suspend fun setPhotoDate(
        id: Long,
        date: String?,
        reset: Boolean,
    ): DateEdit {
        ensureAuth()?.let { return DateEdit(error = it) }
        // the time zone offset in minutes (Omsk = +360); the server stores the
        // time so that at the same offset it shows exactly what was entered
        val tz = (
            java.util.TimeZone.getDefault()
                .getOffset(System.currentTimeMillis()) / 60000
        )
        return try {
            val r = api.photoDate(DateRequest(id, date, tz, if (reset) true else null))
            if (r.ok) {
                DateEdit(r.ts, r.date, null)
            } else {
                DateEdit(
                    error =
                        r.error
                            ?: t("Сервер не подтвердил правку", "The server did not confirm the change"),
                )
            }
        } catch (e: HttpException) {
            val body = serverErrorText(e)
            DateEdit(
                error =
                    when (e.code()) {
                        401 -> {
                            dropAuth()
                            t("Сессия истекла — войдите заново", "The session expired — sign in again")
                        }
                        403 -> body ?: t("Менять дату может только админ", "Only the admin can change the date")
                        404 -> t("Фото не найдено", "Photo not found")
                        else -> body ?: msgServerError(e.code())
                    },
            )
        } catch (e: Exception) {
            DateEdit(error = t("Нет связи с сервером", "No connection to the server"))
        }
    }

    /**
     * Hide or restore the selected files in bulk. null — success.
     * If the server does not know the bulk method yet (404/405), we go one by one:
     * that way the app also works with an old gallery.
     */
    suspend fun setHiddenMany(
        ids: List<Long>,
        on: Boolean,
    ): String? {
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
     * Delete the selected files in bulk (admin only). null — success.
     * Same as with hiding: no bulk method on the server — go one by one.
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
                403 ->
                    serverErrorText(e)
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

    suspend fun albumPhotos(
        id: String,
        offset: Int = 0,
        limit: Int = 60,
    ): PhotoPage? {
        ensureAuth()
        return try {
            api.albumPhotos(id, limit, offset)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Virtual albums. We do not return an error: an empty list reads as "no
     * albums", and there are already places to complain about an unreachable one.
     */
    suspend fun vAlbums(): List<VAlbum> = vAlbumsData().list

    /** The same list plus hidden ones: the settings need them, the feed does not. */
    suspend fun vAlbumsData(): VAlbumList {
        if (ensureAuth() != null) return VAlbumList()
        return try {
            api.vAlbums()
        } catch (e: Exception) {
            VAlbumList()
        }
    }

    /** Hide someone else's album locally or restore it. null — success. */
    suspend fun hideVAlbum(
        albumId: Long,
        on: Boolean,
    ): String? {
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

    /** Create an album: (album, error). Exactly one of the two is non-null. */
    suspend fun createVAlbum(
        title: String,
        shared: Boolean,
    ): Pair<VAlbum?, String?> {
        ensureAuth()?.let { return null to it }
        return try {
            val r = api.createVAlbum(AlbumCreateRequest(title, shared))
            r.album to if (r.ok) null else (r.error ?: msgServerError(200))
        } catch (e: HttpException) {
            null to albumError(e)
        } catch (e: IOException) {
            null to t("Нет связи с сервером", "No connection to the server")
        } catch (e: Exception) {
            null to (
                t("Не удалось создать альбом: ", "Could not create the album: ") +
                    (e.message ?: e.javaClass.simpleName)
            )
        }
    }

    /** Put the selected files into an album. null — success. */
    suspend fun addToAlbum(
        albumId: Long,
        ids: List<Long>,
    ): String? {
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

    /** Remove files from an album (the files stay). null — success. */
    suspend fun removeFromAlbum(
        albumId: Long,
        ids: List<Long>,
    ): String? {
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

    /** Delete a whole album. The files stay where they are. */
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

    /** Guest links of an album: (list, error). */
    suspend fun albumLinks(albumId: Long): Pair<List<AlbumLink>, String?> {
        ensureAuth()?.let { return emptyList<AlbumLink>() to it }
        return try {
            api.albumLinks(albumId).list to null
        } catch (e: HttpException) {
            emptyList<AlbumLink>() to albumError(e)
        } catch (e: IOException) {
            emptyList<AlbumLink>() to t("Нет связи с сервером", "No connection to the server")
        } catch (e: Exception) {
            emptyList<AlbumLink>() to (
                t("Не удалось получить ссылки: ", "Could not load links: ") +
                    (e.message ?: e.javaClass.simpleName)
            )
        }
    }

    /** Create a guest link: (link, error). */
    suspend fun createAlbumLink(
        albumId: Long,
        days: Int,
        password: String?,
        upload: Boolean,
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
                    password = !password.isNullOrBlank(),
                ) to null
            } else {
                null to (r.error ?: t("Сервер не подтвердил", "The server did not confirm"))
            }
        } catch (e: HttpException) {
            null to albumError(e)
        } catch (e: IOException) {
            null to t("Нет связи с сервером", "No connection to the server")
        } catch (e: Exception) {
            null to (
                t("Не удалось создать ссылку: ", "Could not create the link: ") +
                    (e.message ?: e.javaClass.simpleName)
            )
        }
    }

    /** Revoke a link: null — it worked. */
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

    /**
     * Open your album to everyone or close it again. null — success, otherwise a text.
     */
    suspend fun shareVAlbum(
        albumId: Long,
        on: Boolean,
    ): String? {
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
     * Rename an album. Returns a pair "error, new name": the name is needed so the
     * app shows it at once without waiting for the list to reload.
     */
    suspend fun renameVAlbum(
        albumId: Long,
        title: String,
    ): Pair<String?, String?> {
        ensureAuth()?.let { return it to null }
        return try {
            val r = api.renameVAlbum(AlbumRenameRequest(albumId, title))
            if (r.ok) {
                null to (r.album?.title ?: title)
            } else {
                (r.error ?: t("Сервер не подтвердил", "The server did not confirm")) to null
            }
        } catch (e: HttpException) {
            albumError(e) to null
        } catch (e: IOException) {
            t("Нет связи с сервером", "No connection to the server") to null
        } catch (e: Exception) {
            (
                t("Не удалось переименовать: ", "Could not rename: ") +
                    (e.message ?: e.javaClass.simpleName)
            ) to null
        }
    }

    /** Grant or revoke access to an album. null — success, otherwise an error text. */
    suspend fun setAlbumAccess(
        albumId: Long,
        userId: Long,
        on: Boolean,
    ): String? {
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

    /** Accounts for the admin section: (data, error). */
    suspend fun adminUsers(): Pair<AdminUsersResponse?, String?> {
        ensureAuth()?.let { return null to it }
        return try {
            api.adminUsers() to null
        } catch (e: HttpException) {
            null to adminError(e)
        } catch (e: IOException) {
            null to t("Нет связи с сервером", "No connection to the server")
        } catch (e: Exception) {
            null to (
                t("Не удалось получить список: ", "Could not load the list: ") +
                    (e.message ?: e.javaClass.simpleName)
            )
        }
    }

    /** How much a particular person occupies — for the card in the admin panel. */
    suspend fun adminUploadState(userId: Long): UploadState? {
        if (ensureAuth() != null) {
            return null
        }
        return try {
            api.adminUploadState(userId)
        } catch (e: Exception) {
            null
        }
    }

    /** Create, change or delete an account. Returns the updated list. */
    suspend fun adminUser(req: AdminUserRequest): Pair<AdminUsersResponse?, String?> {
        ensureAuth()?.let { return null to it }
        return try {
            api.adminUser(req) to null
        } catch (e: HttpException) {
            null to adminError(e)
        } catch (e: IOException) {
            null to t("Нет связи с сервером", "No connection to the server")
        } catch (e: Exception) {
            null to (
                t("Не удалось сохранить: ", "Could not save: ") +
                    (e.message ?: e.javaClass.simpleName)
            )
        }
    }

    /** Subfolders for the access tree. Errors are swallowed: an empty list = "nothing further". */
    suspend fun adminTree(parent: String): List<String> {
        if (ensureAuth() != null) return emptyList()
        return try {
            api.adminTree(parent).folders
        } catch (e: Exception) {
            emptyList()
        }
    }

    // ---- global settings, junk, people (admin only) -------------------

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
     * Save the schedules: the full scan and, if passed, the trash cleanup.
     * The trash block travels as a separate object — the server does not touch it
     * when the block is absent, so editing the scan does not reset the retention.
     */
    suspend fun saveScanConfig(
        scan: AdminScanConfig,
        trash: AdminTrashConfig?,
    ): Pair<AdminScanConfig?, String?> {
        ensureAuth()?.let { return null to it }
        val body =
            mutableMapOf<String, Any>(
                "mode" to scan.mode,
                "every" to scan.everySec,
                "at" to scan.at,
                "tz" to scan.tz,
            )
        if (trash != null) {
            body["trash"] =
                mapOf(
                    "mode" to trash.mode,
                    "every" to trash.everySec,
                    "at" to trash.at,
                    "days" to trash.days,
                )
        }
        return try {
            api.saveScanConfig(body) to null
        } catch (e: Exception) {
            null to adminFailure(e, t("Не удалось сохранить расписание: ", "Could not save the schedule: "))
        }
    }

    /**
     * Start a full scan by hand. 409 ("already running") counts as success: the
     * work is being done, just not by us.
     */
    suspend fun scanNow(): Pair<Boolean, String?> {
        ensureAuth()?.let { return false to it }
        return try {
            api.scanNow()
            true to null
        } catch (e: HttpException) {
            if (e.code() == 409) {
                true to null
            } else {
                false to
                    adminFailure(
                        e,
                        t(
                            "Не удалось запустить скан: ",
                            "Could not start the scan: ",
                        ),
                    )
            }
        } catch (e: Exception) {
            false to
                adminFailure(
                    e,
                    t(
                        "Не удалось запустить скан: ",
                        "Could not start the scan: ",
                    ),
                )
        }
    }

    /**
     * The full scan percentage. Errors are swallowed into null: this is a poll
     * once a second, and there is no reason to die over one timeout — just ask
     * again.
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
        limit: Int = 60,
    ): Pair<TrashResponse?, String?> {
        ensureAuth()?.let { return null to it }
        return try {
            api.adminTrash(limit = limit, offset = offset, view = view, q = q.ifBlank { null }) to null
        } catch (e: Exception) {
            null to adminFailure(e, t("Не удалось получить мусор: ", "Could not load trash: "))
        }
    }

    /**
     * Folders whose dates look wrong: the folder name says one date, the database
     * another, or the whole folder sits on 1 January because the EXIF date was lost.
     * The phone's offset goes to the server so both sides agree on the calendar day.
     */
    suspend fun datesSuspect(tz: Int): Pair<DatesSuspectResponse?, String?> {
        ensureAuth()?.let { return null to it }
        return try {
            api.datesSuspect(tz) to null
        } catch (e: Exception) {
            null to adminFailure(e, t("Не удалось получить даты: ", "Could not load dates: "))
        }
    }

    /** Give the whole folder one date; only the calendar changes, the time of day stays. */
    suspend fun datesApply(
        root: String,
        rel: String,
        date: String,
        days: Int,
        tz: Int,
    ): Pair<DatesApplyResponse?, String?> {
        ensureAuth()?.let { return null to it }
        return try {
            api.datesApply(DatesApplyRequest(root = root, rel = rel, date = date, days = days, tz = tz)) to null
        } catch (e: Exception) {
            null to adminFailure(e, t("Не удалось поставить дату: ", "Could not set the date: "))
        }
    }

    /**
     * Duplicate groups. The first call is computed by the search service (~4 s),
     * after that the gallery serves them from its cache, so paging is cheap.
     */
    suspend fun duplicates(
        offset: Int = 0,
        limit: Int = 40,
        t: Double = 0.999,
        auto: Int = 0,
    ): Pair<DupResponse?, String?> {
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

    /** label: 1 — junk, 0 — keep, null — clear the mark. */
    suspend fun trashLabel(
        id: Long,
        label: Int?,
    ): Pair<TrashLabelResponse?, String?> {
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
        q: String? = null,
    ): Pair<FacesResponse?, String?> {
        ensureAuth()?.let { return null to it }
        return try {
            api.adminFaces(
                limit = limit,
                offset = offset,
                minSize = minSize,
                named = if (unnamedOnly) "no" else null,
                q = q?.trim()?.takeIf { it.isNotEmpty() },
            ) to null
        } catch (e: Exception) {
            null to adminFailure(e, t("Не удалось получить людей: ", "Could not load people: "))
        }
    }

    /** A person's birth date. An empty string erases the date. */
    suspend fun faceBirth(
        id: Long,
        birth: String,
    ): Pair<BirthReply?, String?> {
        ensureAuth()?.let { return null to it }
        return try {
            api.faceBirth(FaceBirthRequest(id, birth)) to null
        } catch (e: Exception) {
            null to adminFailure(e, t("Не удалось сохранить дату: ", "Could not save the date: "))
        }
    }

    suspend fun faceName(
        id: Long,
        name: String,
    ): Pair<FaceNameResponse?, String?> {
        ensureAuth()?.let { return null to it }
        return try {
            api.faceName(FaceNameRequest(id, name)) to null
        } catch (e: Exception) {
            null to adminFailure(e, t("Не удалось сохранить имя: ", "Could not save the name: "))
        }
    }

    /** Merge face clusters into one: all faces and names move to one person. */
    suspend fun facesMerge(ids: List<Long>): Pair<FaceMergeResponse?, String?> {
        ensureAuth()?.let { return null to it }
        return try {
            api.facesMerge(FaceMergeRequest(ids)) to null
        } catch (e: Exception) {
            null to adminFailure(e, t("Не удалось объединить: ", "Could not merge: "))
        }
    }

    /** The shared part of admin request errors: 401/403/400 and the server text. */
    private fun adminFailure(
        e: Exception,
        prefix: String,
    ): String =
        when (e) {
            is HttpException -> adminError(e)
            is IOException -> t("Нет связи с сервером", "No connection to the server")
            else -> prefix + (e.message ?: e.javaClass.simpleName)
        }

    private fun adminError(e: HttpException): String =
        when (e.code()) {
            401 -> {
                dropAuth()
                t("Сессия истекла — войдите заново", "The session expired — sign in again")
            }
            403 -> t("Нужны права администратора", "Administrator rights required")
            400 -> serverErrorText(e) ?: t("Сервер не принял запрос", "The server rejected the request")
            else -> serverErrorText(e) ?: msgServerError(e.code())
        }

    /** The same errors for all album requests: 401/403/404 and the server text. */
    private fun albumError(e: HttpException): String =
        when (e.code()) {
            401 -> {
                dropAuth()
                t("Сессия истекла — войдите заново", "The session expired — sign in again")
            }
            403 -> serverErrorText(e) ?: t("Нет прав на этот альбом", "No rights to this album")
            400 -> serverErrorText(e) ?: t("Сервер не принял запрос", "The server rejected the request")
            404 -> t("Альбом не найден — возможно, его уже удалили", "Album not found — it may have been deleted")
            else -> serverErrorText(e) ?: msgServerError(e.code())
        }

    /** A public link to a photo for "Share". */
    suspend fun share(path: String): ShareResponse? {
        if (ensureAuth() != null) return null
        return try {
            api.share(ShareRequest(path))
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Whether the current user is the admin. The gallery answers this in /api/me.
     * null — we could not find out (no connection): then the delete button is not
     * shown, so an ordinary person does not run into a 403.
     */
    suspend fun isAdmin(): Boolean? = meInfo()?.user?.isAdmin

    /**
     * The whole /api/me answer: we take both the admin flag and the allowed funnel
     * items from it. null — the server is unreachable or the session expired (we
     * drop the authorisation).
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
     * Change one's own password (on the first sign-in with a temporary one, or later
     * on request). Returns an error text or null.
     *
     * The server drops all sessions on success, so the new password and the new token
     * must be saved at once: otherwise the next launch would try the previous password
     * and the person would see "wrong login or password" out of nowhere.
     */
    suspend fun changePassword(new: String): String? {
        // The current password comes from the settings: the person has just signed in with it.
        val old = Settings.password(context)
        return try {
            val r = api.changePassword(PasswordRequest(old, new))
            if (!r.ok) {
                r.error ?: t("Не удалось сменить пароль", "Could not change the password")
            } else {
                Settings.save(
                    context,
                    Settings.baseUrl(context),
                    Settings.username(context),
                    new,
                )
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
     * Delete a photo from the server (the file goes to the trash, the database row
     * is removed). Returns null on success or an error text to show the person.
     */
    suspend fun deletePhoto(id: Long): String? {
        ensureAuth()?.let { return it }
        return try {
            val r = api.deletePhoto(DeleteRequest(id))
            if (r.ok) {
                null
            } else {
                r.error ?: t("Сервер не подтвердил удаление", "The server did not confirm deletion")
            }
        } catch (e: HttpException) {
            val fromBody = serverErrorText(e)
            when (e.code()) {
                401 -> {
                    dropAuth()
                    t("Сессия истекла — войдите заново", "The session expired — sign in again")
                }
                403 ->
                    fromBody
                        ?: t("Удалять фотографии может только администратор", "Only an administrator can delete photos")
                404 -> t("Фотография не найдена — возможно, её уже удалили", "Photo not found — it may have been deleted already")
                else -> fromBody ?: msgServerError(e.code())
            }
        } catch (e: IOException) {
            when (e) {
                is java.net.UnknownHostException,
                is java.net.ConnectException,
                is java.net.SocketTimeoutException,
                ->
                    t("Нет связи с сервером — фото не удалено", "No connection to the server — the photo was not deleted")
                else ->
                    t("Нет связи с сервером: ", "No connection to the server: ") +
                        (e.message ?: t("сеть недоступна", "network unavailable"))
            }
        } catch (e: Exception) {
            t("Не удалось удалить: ", "Could not delete: ") + (e.message ?: e.javaClass.simpleName)
        }
    }

    /** The error text from the response body: the server puts {"error": "..."} there. */
    private fun serverErrorText(e: HttpException): String? =
        try {
            val body = e.response()?.errorBody()?.string()
            if (body.isNullOrBlank()) {
                null
            } else {
                com.google.gson.Gson().fromJson(body, ErrorResponse::class.java)?.error?.takeIf { it.isNotBlank() }
            }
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
     * What came out of the address check: a text for the screen and a working
     * address.
     *
     * The returned address is not the one the person typed but the one that
     * actually let us in: "gallery.example.com" without a scheme may turn out to
     * be HTTPS or HTTP — we find out ourselves and remember what we found.
     */
    data class CheckResult(val msg: String, val base: String = "") {
        val ok: Boolean get() = msg == "OK"
    }

    /**
     * The connection check for the settings screen.
     *
     * The scheme may be omitted: the check first asks /api/health — whether there is a
     * gallery at this address at all — and only then signs in. So "wrong password" is
     * not confused with "wrong address", and a missing "https://" is filled in.
     */
    suspend fun testConnection(
        baseUrl: String,
        user: String,
        pass: String,
    ): CheckResult {
        val raw = baseUrl.trim()
        if (raw.isEmpty()) return CheckResult(msgBadAddress(inSettings = true))

        // An explicitly given scheme is tried first, but it is not a verdict:
        // "http://" against a server that only lives on https is not a wrong login.
        // Without a scheme — try both, starting with the more likely one.
        val explicit = raw.startsWith("http://") || raw.startsWith("https://")
        val candidates = if (explicit) listOf(raw, flipScheme(raw)) else guessSchemes(raw)

        var firstErr: String? = null
        for (cand in candidates) {
            val base = if (cand.endsWith("/")) cand else "$cand/"
            val host =
                try {
                    java.net.URI(base).host
                } catch (e: Exception) {
                    null
                }
            if (host.isNullOrBlank()) continue

            val api = buildProbeApi(base)
            // 1. is there a gallery at this address at all?
            // Also look where the redirects took us: if the server moved from http
            // to https itself, we must sign in at the final address — a POST through
            // a redirect becomes a GET and gets "auth required".
            var resolved = base
            val healthErr =
                try {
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
                // The wrong address or the wrong protocol — try the next variant.
                if (firstErr == null) firstErr = healthErr
                continue
            }

            // 2. sign-in. The verdict is final: we do not knock with the second
            // scheme, or we would trigger a minute-long block on ourselves.
            val loginApi = if (resolved == base) api else buildProbeApi(resolved)
            return loginCheck(loginApi, user, pass, resolved)
        }
        return CheckResult(firstErr ?: msgBadAddress(inSettings = true))
    }

    /** Network failures of one kind: the address is wrong, not "the server broke". */
    private fun ioMessage(e: IOException): String =
        when (e) {
            is java.net.UnknownHostException,
            is java.net.ConnectException,
            is java.net.SocketTimeoutException,
            -> msgBadAddress(inSettings = true)
            else ->
                t("Сервер не отвечает: ", "Server is not responding: ") +
                    (e.message ?: t("нет сети", "no network"))
        }

    /**
     * Without a scheme: HTTP first for home addresses, HTTPS for names.
     * The order is only about speed: if the first variant did not answer as a
     * gallery, we try the second.
     */
    private fun guessSchemes(raw: String): List<String> {
        val hostPort =
            if (raw.startsWith("[")) {
                raw.substringBefore("]") + "]"
            } else {
                raw.substringBefore("/").substringBefore(":")
            }
        val host = hostPort.lowercase()
        val local =
            host.isEmpty() || host == "localhost" ||
                host.matches(Regex("""\d{1,3}(\.\d{1,3}){3}""")) ||
                host.endsWith(".local") || host.endsWith(".lan") ||
                host.endsWith(".home") || host.endsWith(".internal")
        return if (local) {
            listOf("http://$raw", "https://$raw")
        } else {
            listOf("https://$raw", "http://$raw")
        }
    }

    /** The same scheme the other way round: for "what if the server only lives on the other one". */
    private fun flipScheme(u: String): String =
        if (u.startsWith("http://")) {
            "https://" + u.removePrefix("http://")
        } else {
            "http://" + u.removePrefix("https://")
        }

    private fun buildProbeApi(base: String): GalleryApi {
        val client =
            okhttp3.OkHttpClient.Builder()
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

    /** The second step of the check: sign-in at an already confirmed address. */
    private suspend fun loginCheck(
        api: GalleryApi,
        user: String,
        pass: String,
        base: String,
    ): CheckResult =
        try {
            val resp = api.login(LoginRequest(user, pass, true))
            if (resp.token.isNullOrBlank()) CheckResult(msgNoToken()) else CheckResult("OK", base)
        } catch (e: HttpException) {
            CheckResult(
                when (e.code()) {
                    401, 403 -> msgCheckCreds(inSettings = true)
                    429 -> msgTooManyAttempts()
                    else -> msgServerError(e.code())
                },
            )
        } catch (e: com.google.gson.JsonSyntaxException) {
            CheckResult(msgBadAddress(inSettings = true))
        } catch (e: IOException) {
            CheckResult(ioMessage(e))
        } catch (e: Exception) {
            CheckResult(t("Ошибка: ", "Error: ") + (e.message ?: e.javaClass.simpleName))
        }
}
