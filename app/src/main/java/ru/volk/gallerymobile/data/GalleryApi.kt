package ru.volk.gallerymobile.data

import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Реальные эндпоинты галереи (проверены 2026-12-20).
 *
 * Авторизация: заголовок Authorization: Bearer <token> (его ставит AuthInterceptor).
 * Картинки грузятся напрямую по /img/... — там токен передаётся в ?token=.
 */
interface GalleryApi {

    @POST("api/login")
    suspend fun login(@Body body: LoginRequest): LoginResponse

    @GET("api/me")
    suspend fun me(): LoginResponse

    /** Сменить свой пароль. Сессии сбрасываются, в ответе — новый токен. */
    @POST("api/password")
    suspend fun changePassword(@Body body: PasswordRequest): PasswordReply

    /* ---- загрузка фото и видео с телефона (сервер 1.9.0) ---- */

    /** Слить последний краш на сервер — чтобы его можно было прочитать. */
    @POST("api/client-log")
    suspend fun clientLog(@Body body: ClientLogRequest): SimpleReply

    @GET("api/upload/state")
    suspend fun uploadState(): UploadState

    /** То же для админа: сколько занято у конкретного человека. */
    @GET("api/admin/upload/state")
    suspend fun adminUploadState(@Query("user_id") userId: Long): UploadState

    @POST("api/upload/check")
    suspend fun uploadCheck(@Body body: UploadCheckRequest): UploadCheckReply

    @POST("api/upload/begin")
    suspend fun uploadBegin(@Body body: UploadBeginRequest): UploadBeginReply

    /**
     * Кусок файла сырым телом; смещение — в заголовке X-Offset.
     *
     * `Connection: close` намеренно: на домашнем Wi-Fi длинные тела иногда
     * обрывались на середине, а переиспользованное соединение после такого
     * обрыва портит следующий кусок. Новое соединение на кусок — дешевле.
     */
    @Headers("Connection: close")
    @POST("api/upload/part")
    suspend fun uploadPart(
        @Header("X-Upload-Id") id: String,
        @Header("X-Offset") offset: Long,
        @Body body: RequestBody
    ): UploadPartReply

    @POST("api/upload/done")
    suspend fun uploadDone(@Body body: UploadDoneRequest): UploadDoneReply

    @POST("api/upload/abort")
    suspend fun uploadAbort(@Body body: UploadDoneRequest): Map<String, Any>

    @GET("api/health")
    suspend fun health(): Map<String, Any>

    /**
     * То же, но вместе с ответом целиком: по `raw().request.url` видно,
     * куда нас в итоге привели переадресации (http → https).
     */
    @GET("api/health")
    suspend fun healthRaw(): retrofit2.Response<Map<String, Any>>

    @GET("api/stats")
    suspend fun stats(): Stats

    /** Лента фото. sort: taken_desc | taken_asc | name_asc | size_desc */
    @GET("api/photos")
    suspend fun photos(
        @Query("limit") limit: Int = 60,
        @Query("offset") offset: Int = 0,
        @Query("sort") sort: String = "taken_desc",
        @Query("dir") dir: String? = null,
        @Query("year") year: Int? = null,
        @Query("month") month: Int? = null,
        @Query("kind") kind: String? = null,
        /** true — только избранное (иначе параметр не уходит вовсе) */
        @Query("fav") fav: Boolean? = null,
        /** true — только скрытые (админский список «спрятанного») */
        @Query("hidden") hidden: Boolean? = null,
        /** true — только файлы с заметками (пункт воронки «С заметками») */
        @Query("notes") notes: Boolean? = null,
        /** N — только файлы этого виртуального альбома */
        @Query("valbum") valbum: Long? = null,
        /** "all" — пункт «Всё»: с показом спрятанного (сервер даёт только админу) */
        @Query("scope") scope: String? = null,
        /** «В этот день»: MM-DD, одно число в разных годах. */
        @Query("day") day: String? = null,
        /** Пояс смотрящего в минутах: день на сервере считается в UTC. */
        @Query("tz") tz: Int? = null,
        /** Точная выборка по месту: `place_fold = fold(place)`, без смыслового поиска. */
        @Query("place") place: String? = null
    ): PhotoPage

    /** id всей текущей выборки: кнопка «＋ Альбом» из места или запроса. */
    @GET("api/ids")
    suspend fun ids(
        @Query("q") q: String? = null,
        @Query("dir") dir: String? = null,
        @Query("year") year: Int? = null,
        @Query("month") month: Int? = null,
        @Query("kind") kind: String? = null,
        @Query("valbum") valbum: Long? = null,
        @Query("place") place: String? = null
    ): IdsReply

    /** Полка «Собрать альбом?»: крупные события, которых нет в альбомах. */
    @GET("api/events/suggest")
    suspend fun eventSuggest(
        @Query("limit") limit: Int = 20,
        /** Пояс смотрящего: праздник и день рождения — дата на стене, не UTC. */
        @Query("tz") tz: Int? = null
    ): EventChipsResponse

    @POST("api/events/accept")
    suspend fun eventAccept(@Body body: EventKeyRequest): EventAcceptResponse

    /** «Не надо»: сервер запомнит отказ и не предложит это событие снова. */
    @POST("api/events/skip")
    suspend fun eventSkip(@Body body: EventKeyRequest): SimpleReply

    /** Полка «В этот день»: что снимали в это же число в прошлые годы. */
    @GET("api/memories")
    suspend fun memories(@Query("tz") tz: Int): MemoriesResponse

    /**
     * Цифры у пунктов воронки: «Фото и видео» = «Фото» + «Видео» без скрытых.
     * Тот же набор фильтров, что у ленты, но без типа/скрытых/избранного.
     */
    @GET("api/kind_counts")
    suspend fun kindCounts(
        @Query("dir") dir: String? = null,
        @Query("year") year: Int? = null,
        @Query("month") month: Int? = null,
        @Query("valbum") valbum: Long? = null
    ): KindCounts

    /** Похожие на фото: сервер считает косинус к вектору этого кадра. */
    @GET("api/similar")
    suspend fun similar(
        @Query("id") id: Long,
        @Query("limit") limit: Int = 60,
        @Query("offset") offset: Int = 0
    ): PhotoPage

    @GET("api/photos/{id}")
    suspend fun photo(@Path("id") id: Long): Photo

    /** Поиск: и по имени файла, и по описанию (сервер сам решает). */
    @GET("api/search")
    suspend fun search(
        @Query("q") q: String,
        @Query("limit") limit: Int = 60,
        @Query("offset") offset: Int = 0,
        @Query("dir") dir: String? = null,
        @Query("year") year: Int? = null,
        @Query("month") month: Int? = null,
        @Query("kind") kind: String? = null,
        /** Сортировка: сервер применяет её к «человек / имя файла», иначе релевантность */
        @Query("sort") sort: String? = null,
        @Query("fav") fav: Boolean? = null,
        @Query("hidden") hidden: Boolean? = null,
        @Query("notes") notes: Boolean? = null,
        @Query("valbum") valbum: Long? = null,
        @Query("place") place: String? = null
    ): PhotoPage

    @GET("api/folders")
    suspend fun folders(
        @Query("parent") parent: String? = null,
        // q — рекурсивный поиск по именам папок на любой глубине
        @Query("q") q: String? = null
    ): FolderResponse

    @GET("api/timeline")
    suspend fun timeline(
        @Query("dir") dir: String? = null,
        @Query("q") q: String? = null,
        @Query("kind") kind: String? = null,
        @Query("fav") fav: Boolean? = null,
        @Query("hidden") hidden: Boolean? = null,
        @Query("notes") notes: Boolean? = null,
        @Query("valbum") valbum: Long? = null,
        /** "all" — «Всё»: дерево лет тоже должно считать спрятанное */
        @Query("scope") scope: String? = null,
        /** Место: годы считаются внутри него, как и лента. */
        @Query("place") place: String? = null
    ): Timeline

    /** Альбомы = папки верхнего уровня. */
    @GET("api/albums")
    suspend fun albums(): AlbumResponse

    /** Виртуальные альбомы (подборки), которые видит текущий человек. */
    @GET("api/valbums")
    suspend fun vAlbums(): VAlbumList

    @POST("api/valbums/create")
    suspend fun createVAlbum(@Body body: AlbumCreateRequest): AlbumCreateResponse

    @POST("api/valbums/add")
    suspend fun addToAlbum(@Body body: AlbumIdsRequest): AlbumAddResponse

    @POST("api/valbums/remove")
    suspend fun removeFromAlbum(@Body body: AlbumIdsRequest): AlbumAddResponse

    @POST("api/valbums/delete")
    suspend fun deleteVAlbum(@Body body: AlbumIdRequest): AlbumAddResponse

    /** Открыть свой альбом всем или снова закрыть (владелец или админ). */
    @POST("api/valbums/share")
    suspend fun shareVAlbum(@Body body: AlbumShareRequest): AlbumAddResponse

    /** Переименовать альбом: имя уникально среди всего, что человеку видно. */
    @POST("api/valbums/rename")
    suspend fun renameVAlbum(@Body body: AlbumRenameRequest): AlbumAddResponse

    /** Спрятать чужой альбом у себя или вернуть его: скрытие личное и обратимое. */
    @POST("api/valbums/hide")
    suspend fun hideVAlbum(@Body body: AlbumShareRequest): AlbumAddResponse

    /** Выдать/отозвать доступ к альбому пользователю (админ). */
    @POST("api/valbums/access")
    suspend fun albumAccess(@Body body: AlbumAccessRequest): AlbumAddResponse

    /** Гостевые ссылки на альбом: список, создать, отозвать. */
    @GET("api/admin/album/link")
    suspend fun albumLinks(@Query("album_id") albumId: Long): AlbumLinkList

    @POST("api/admin/album/link")
    suspend fun createAlbumLink(@Body body: AlbumLinkRequest): AlbumLinkCreateResponse

    @POST("api/admin/album/link/revoke")
    suspend fun revokeAlbumLink(@Body body: TokenRequest): AlbumLinkCreateResponse

    /** Все учётки + корни для выдачи доступов (только админ). */
    @GET("api/admin/users")
    suspend fun adminUsers(): AdminUsersResponse

    /** create / update / delete / logout_all — одно действие за запрос. */
    @POST("api/admin/users")
    suspend fun adminUser(@Body body: AdminUserRequest): AdminUsersResponse

    /** Подпапки для дерева доступов; parent="" — сами корни. */
    @GET("api/admin/tree")
    suspend fun adminTree(@Query("parent") parent: String = ""): AdminTreeResponse

    /** Глобальные настройки: задержка поиска, скрытие документов, порог мусора. */
    @GET("api/admin/settings")
    suspend fun adminSettings(): AdminSettings

    @POST("api/admin/settings")
    suspend fun saveSettings(@Body body: AdminSettingsRequest): AdminSettings

    /** Расписание полного скана (только админ). */
    @GET("api/admin/scan_config")
    suspend fun adminScanConfig(): AdminScanConfig

    /**
     * Сохранить расписания: скан и (необязательно) очистку корзины. Блок trash
     * уходит только когда его прислали, иначе сервер его не трогает.
     */
    @POST("api/admin/scan_config")
    suspend fun saveScanConfig(@Body body: Map<String, @JvmSuppressWildcards Any>): AdminScanConfig

    /**
     * Запустить полный скан фото-корней (только админ). 409 значит «уже идёт» —
     * это не ошибка, а честный ответ сервера.
     */
    @POST("api/scan")
    suspend fun scanNow(): Map<String, Any>

    /** Состояние полного скана: идёт ли и сколько процентов пройдено. */
    @GET("api/scan")
    suspend fun scanState(): ScanProgress

    /** Сетка разметки мусора. view: all | marked | unmarked | hidden | visible. */
    @GET("api/admin/trash")
    suspend fun adminTrash(
        @Query("limit") limit: Int = 120,
        @Query("offset") offset: Int = 0,
        @Query("view") view: String = "all",
        @Query("q") q: String? = null
    ): TrashResponse

    /** Поставить/снять метку «мусор»/«оставить». */
    @POST("api/admin/trash")
    suspend fun trashLabel(@Body body: TrashLabelRequest): TrashLabelResponse

    /** Пересчитать автооценки по ручным меткам. */
    @POST("api/admin/trash/train")
    suspend fun trashTrain(@Body body: Map<String, String> = emptyMap()): TrashTrainResponse

    /** Кластеры лиц: named = "yes" | "no" | null (все). */
    @GET("api/admin/faces")
    suspend fun adminFaces(
        @Query("limit") limit: Int = 120,
        @Query("offset") offset: Int = 0,
        @Query("min_size") minSize: Int = 3,
        @Query("named") named: String? = null,
        @Query("q") q: String? = null
    ): FacesResponse

    /** Имя кластера; несколько имён — через запятую (это псевдонимы). */
    @POST("api/admin/faces/name")
    suspend fun faceName(@Body body: FaceNameRequest): FaceNameResponse

    /** Дата рождения человека — по ней ищется «день рождения мамы». */
    @POST("api/admin/faces/birth")
    suspend fun faceBirth(@Body body: FaceBirthRequest): BirthReply

    /** Слить несколько кластеров лиц в один (как несколько фото в галерее). */
    @POST("api/admin/faces/merge")
    suspend fun facesMerge(@Body body: FaceMergeRequest): FaceMergeResponse

    /** Публичная ссылка на фото (живёт ~30 дней, работает без входа). */
    @POST("api/share")
    suspend fun share(@Body body: ShareRequest): ShareResponse

    /**
     * Удаление фото — только для админа. Файл не стирается: сервер уносит его
     * в свою корзину и убирает запись из базы.
     */
    @POST("api/admin/photo/delete")
    suspend fun deletePhoto(@Body body: DeleteRequest): DeleteResponse

    /** Избранное — личное, доступно любому вошедшему. */
    @POST("api/favorite")
    suspend fun favorite(@Body body: FavoriteRequest): FavoriteResponse

    /** Заметки к фото или видео: чтение по id и сохранение (создать/правка/удалить). */
    @GET("api/notes")
    suspend fun notes(@Query("id") id: Long): NotesResponse

    @POST("api/notes")
    suspend fun saveNote(@Body body: NoteRequest): NotesResponse

    /**
     * Попросить сервер перекодировать ролик в совместимый вид. Нужно для файлов,
     * которые телефон не тянет (4K на 50 Мбит/с и подобное): сам он такой
     * формат не воспроизведёт никогда, а перекодированную копию сервер отдаст
     * по тому же адресу.
     */
    @POST("api/video/fix")
    suspend fun videoFixStart(@Query("id") id: Long): VideoFixState

    /** Состояние перекодировки: done / running / fail / none. */
    @GET("api/video/fix")
    suspend fun videoFixState(@Query("id") id: Long): VideoFixState

    /** Пакетное удаление выделенных файлов (админ). */
    /** Группы почти одинаковых фото: считает сервис поиска, отдаёт галерея. */
    @GET("api/duplicates")
    suspend fun duplicates(
        @Query("t") t: Double,
        @Query("limit") limit: Int,
        @Query("offset") offset: Int,
        // 1 — вместе со страницей отдать набор «лишних» по всем группам
        @Query("auto") auto: Int = 0
    ): DupResponse

    @POST("api/admin/photos/delete")
    suspend fun deletePhotos(@Body body: ManyRequest): ManyResponse

    /** Пакетное скрытие/возврат выделенных файлов (админ). */
    @POST("api/admin/photos/hide")
    suspend fun hidePhotos(@Body body: ManyRequest): ManyResponse

    /** Скрыть/вернуть файл — только админ. */
    @POST("api/admin/photo/hide")
    suspend fun hidePhoto(@Body body: HideRequest): HideResponse

    /**
     * Правка даты съёмки — только админ. Файл не меняется: правится запись
     * в базе, и следующий скан её уже не перезапишет.
     */
    @POST("api/admin/photo/date")
    suspend fun photoDate(@Body body: DateRequest): DateResponse

    /** Фото альбома. id — путь папки, Retrofit закодирует сам. */
    @GET("api/albums/{id}/photos")
    suspend fun albumPhotos(
        @Path("id") id: String,
        @Query("limit") limit: Int = 60,
        @Query("offset") offset: Int = 0
    ): PhotoPage
}
