package ru.vovten.gallery.data

import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * The real gallery endpoints (verified 2026-12-20).
 *
 * Auth: the Authorization: Bearer <token> header (set by AuthInterceptor).
 * Images are loaded directly from /img/... — there the token goes in ?token=.
 */
interface GalleryApi {
    @POST("api/login")
    suspend fun login(
        @Body body: LoginRequest,
    ): LoginResponse

    @GET("api/me")
    suspend fun me(): LoginResponse

    /** Change your own password. Sessions are dropped, the answer carries a new token. */
    @POST("api/password")
    suspend fun changePassword(
        @Body body: PasswordRequest,
    ): PasswordReply

    // ---- uploading photos and videos from the phone (server 1.9.0) ----

    /** Dump the last crash to the server so it can be read. */
    @POST("api/client-log")
    suspend fun clientLog(
        @Body body: ClientLogRequest,
    ): SimpleReply

    @GET("api/upload/state")
    suspend fun uploadState(): UploadState

    /** The same for the admin: how much a particular person occupies. */
    @GET("api/admin/upload/state")
    suspend fun adminUploadState(
        @Query("user_id") userId: Long,
    ): UploadState

    @POST("api/upload/check")
    suspend fun uploadCheck(
        @Body body: UploadCheckRequest,
    ): UploadCheckReply

    @POST("api/upload/begin")
    suspend fun uploadBegin(
        @Body body: UploadBeginRequest,
    ): UploadBeginReply

    /**
     * A chunk of the file as a raw body; the offset goes in the X-Offset header.
     *
     * `Connection: close` on purpose: on home Wi-Fi long bodies sometimes broke
     * mid-way, and a reused connection after such a break spoils the next chunk.
     * A fresh connection per chunk is cheaper.
     */
    @Headers("Connection: close")
    @POST("api/upload/part")
    suspend fun uploadPart(
        @Header("X-Upload-Id") id: String,
        @Header("X-Offset") offset: Long,
        @Body body: RequestBody,
    ): UploadPartReply

    @POST("api/upload/done")
    suspend fun uploadDone(
        @Body body: UploadDoneRequest,
    ): UploadDoneReply

    @POST("api/upload/abort")
    suspend fun uploadAbort(
        @Body body: UploadDoneRequest,
    ): Map<String, Any>

    @GET("api/health")
    suspend fun health(): Map<String, Any>

    /**
     * The same, but with the whole response: `raw().request.url` shows where the
     * redirects eventually took us (http → https).
     */
    @GET("api/health")
    suspend fun healthRaw(): retrofit2.Response<Map<String, Any>>

    @GET("api/stats")
    suspend fun stats(): Stats

    /** The photo feed. sort: taken_desc | taken_asc | name_asc | size_desc */
    @GET("api/photos")
    suspend fun photos(
        @Query("limit") limit: Int = 60,
        @Query("offset") offset: Int = 0,
        @Query("sort") sort: String = "taken_desc",
        @Query("dir") dir: String? = null,
        @Query("year") year: Int? = null,
        @Query("month") month: Int? = null,
        @Query("kind") kind: String? = null,
        /** true — favourites only (otherwise the parameter is not sent at all) */
        @Query("fav") fav: Boolean? = null,
        /** true — hidden only (the admin "hidden" list) */
        @Query("hidden") hidden: Boolean? = null,
        /** true — files with notes only (the "With notes" funnel item) */
        @Query("notes") notes: Boolean? = null,
        /** N — files of this virtual album only */
        @Query("valbum") valbum: Long? = null,
        /** "all" — the "Everything" item: hidden files included (only the admin gets them) */
        @Query("scope") scope: String? = null,
        /** "On this day": MM-DD, one day across different years. */
        @Query("day") day: String? = null,
        /** The viewer's offset in minutes: the day is counted in UTC on the server. */
        @Query("tz") tz: Int? = null,
        /** An exact match by place: place_fold = fold(place), no semantic search. */
        @Query("place") place: String? = null,
    ): PhotoPage

    /** The id of the whole current selection: the "＋ Album" button from a place or a query. */
    @GET("api/ids")
    suspend fun ids(
        @Query("q") q: String? = null,
        @Query("dir") dir: String? = null,
        @Query("year") year: Int? = null,
        @Query("month") month: Int? = null,
        @Query("kind") kind: String? = null,
        @Query("valbum") valbum: Long? = null,
        @Query("place") place: String? = null,
    ): IdsReply

    /** The "Make an album?" shelf: big events that are not in albums yet. */
    @GET("api/events/suggest")
    suspend fun eventSuggest(
        @Query("limit") limit: Int = 20,
        /** The viewer's offset: a holiday and a birthday are dates on a wall, not UTC. */
        @Query("tz") tz: Int? = null,
    ): EventChipsResponse

    @POST("api/events/accept")
    suspend fun eventAccept(
        @Body body: EventKeyRequest,
    ): EventAcceptResponse

    /** "Not needed": the server remembers the refusal and will not offer this event again. */
    @POST("api/events/skip")
    suspend fun eventSkip(
        @Body body: EventKeyRequest,
    ): SimpleReply

    /** The "On this day" shelf: what was shot on the same day in past years. */
    @GET("api/memories")
    suspend fun memories(
        @Query("tz") tz: Int,
    ): MemoriesResponse

    /**
     * The counters of the funnel items: "Photos and videos" = "Photos" + "Videos"
     * without hidden ones. The same filter set as the feed, minus type, hidden
     * and favourites.
     */
    @GET("api/kind_counts")
    suspend fun kindCounts(
        @Query("dir") dir: String? = null,
        @Query("year") year: Int? = null,
        @Query("month") month: Int? = null,
        @Query("valbum") valbum: Long? = null,
    ): KindCounts

    /** Photos similar to this one: the server computes the cosine to this frame's vector. */
    @GET("api/similar")
    suspend fun similar(
        @Query("id") id: Long,
        @Query("limit") limit: Int = 60,
        @Query("offset") offset: Int = 0,
    ): PhotoPage

    @GET("api/photos/{id}")
    suspend fun photo(
        @Path("id") id: Long,
    ): Photo

    /** Search: both by file name and by description (the server decides). */
    @GET("api/search")
    suspend fun search(
        @Query("q") q: String,
        @Query("limit") limit: Int = 60,
        @Query("offset") offset: Int = 0,
        @Query("dir") dir: String? = null,
        @Query("year") year: Int? = null,
        @Query("month") month: Int? = null,
        @Query("kind") kind: String? = null,
        /** Sorting: the server applies it to "person / file name", otherwise relevance */
        @Query("sort") sort: String? = null,
        @Query("fav") fav: Boolean? = null,
        @Query("hidden") hidden: Boolean? = null,
        @Query("notes") notes: Boolean? = null,
        @Query("valbum") valbum: Long? = null,
        @Query("place") place: String? = null,
    ): PhotoPage

    @GET("api/folders")
    suspend fun folders(
        @Query("parent") parent: String? = null,
        // q — a recursive search over folder names at any depth
        @Query("q") q: String? = null,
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
        /** "all" — "Everything": the year tree must count hidden files too */
        @Query("scope") scope: String? = null,
        /** A place: years are counted inside it, like in the feed. */
        @Query("place") place: String? = null,
    ): Timeline

    /** Albums = top-level folders. */
    @GET("api/albums")
    suspend fun albums(): AlbumResponse

    /** Virtual albums (collections) visible to the current person. */
    @GET("api/valbums")
    suspend fun vAlbums(): VAlbumList

    @POST("api/valbums/create")
    suspend fun createVAlbum(
        @Body body: AlbumCreateRequest,
    ): AlbumCreateResponse

    @POST("api/valbums/add")
    suspend fun addToAlbum(
        @Body body: AlbumIdsRequest,
    ): AlbumAddResponse

    @POST("api/valbums/remove")
    suspend fun removeFromAlbum(
        @Body body: AlbumIdsRequest,
    ): AlbumAddResponse

    @POST("api/valbums/delete")
    suspend fun deleteVAlbum(
        @Body body: AlbumIdRequest,
    ): AlbumAddResponse

    /** Open your album to everyone or close it again (owner or admin). */
    @POST("api/valbums/share")
    suspend fun shareVAlbum(
        @Body body: AlbumShareRequest,
    ): AlbumAddResponse

    /** Rename an album: the name is unique among everything the person can see. */
    @POST("api/valbums/rename")
    suspend fun renameVAlbum(
        @Body body: AlbumRenameRequest,
    ): AlbumAddResponse

    /** Hide someone else's album locally or bring it back: hiding is personal and reversible. */
    @POST("api/valbums/hide")
    suspend fun hideVAlbum(
        @Body body: AlbumShareRequest,
    ): AlbumAddResponse

    /** Grant or revoke a user's access to an album (admin). */
    @POST("api/valbums/access")
    suspend fun albumAccess(
        @Body body: AlbumAccessRequest,
    ): AlbumAddResponse

    /** Guest album links: list, create, revoke. */
    @GET("api/admin/album/link")
    suspend fun albumLinks(
        @Query("album_id") albumId: Long,
    ): AlbumLinkList

    @POST("api/admin/album/link")
    suspend fun createAlbumLink(
        @Body body: AlbumLinkRequest,
    ): AlbumLinkCreateResponse

    @POST("api/admin/album/link/revoke")
    suspend fun revokeAlbumLink(
        @Body body: TokenRequest,
    ): AlbumLinkCreateResponse

    /** Every account plus the roots for granting access (admin only). */
    @GET("api/admin/users")
    suspend fun adminUsers(): AdminUsersResponse

    /** create / update / delete / logout_all — one action per request. */
    @POST("api/admin/users")
    suspend fun adminUser(
        @Body body: AdminUserRequest,
    ): AdminUsersResponse

    /** Subfolders for the access tree; parent="" gives the roots themselves. */
    @GET("api/admin/tree")
    suspend fun adminTree(
        @Query("parent") parent: String = "",
    ): AdminTreeResponse

    /** Global settings: search delay, document hiding, junk threshold. */
    @GET("api/admin/settings")
    suspend fun adminSettings(): AdminSettings

    @POST("api/admin/settings")
    suspend fun saveSettings(
        @Body body: AdminSettingsRequest,
    ): AdminSettings

    /** The full scan schedule (admin only). */
    @GET("api/admin/scan_config")
    suspend fun adminScanConfig(): AdminScanConfig

    /**
     * Save the schedules: the scan and (optionally) the trash cleanup. The trash
     * block is sent only when it was passed, otherwise the server leaves it alone.
     */
    @POST("api/admin/scan_config")
    suspend fun saveScanConfig(
        @Body body: Map<String, @JvmSuppressWildcards Any>,
    ): AdminScanConfig

    /**
     * Start a full scan of the photo roots (admin only). 409 means "already
     * running" — that is not an error but an honest answer from the server.
     */
    @POST("api/scan")
    suspend fun scanNow(): Map<String, Any>

    /** The full scan state: whether it runs and how many percent are done. */
    @GET("api/scan")
    suspend fun scanState(): ScanProgress

    /** The junk labelling grid. view: all | marked | unmarked | hidden | visible. */
    @GET("api/admin/trash")
    suspend fun adminTrash(
        @Query("limit") limit: Int = 120,
        @Query("offset") offset: Int = 0,
        @Query("view") view: String = "all",
        @Query("q") q: String? = null,
    ): TrashResponse

    /** Set or clear the "junk"/"keep" mark. */
    @POST("api/admin/trash")
    suspend fun trashLabel(
        @Body body: TrashLabelRequest,
    ): TrashLabelResponse

    /** Recompute the automatic scores from the manual marks. */
    @POST("api/admin/trash/train")
    suspend fun trashTrain(
        @Body body: Map<String, String> = emptyMap(),
    ): TrashTrainResponse

    /** Face clusters: named = "yes" | "no" | null (all). */
    @GET("api/admin/faces")
    suspend fun adminFaces(
        @Query("limit") limit: Int = 120,
        @Query("offset") offset: Int = 0,
        @Query("min_size") minSize: Int = 3,
        @Query("named") named: String? = null,
        @Query("q") q: String? = null,
    ): FacesResponse

    /** Cluster name; several names are comma-separated (they are aliases). */
    @POST("api/admin/faces/name")
    suspend fun faceName(
        @Body body: FaceNameRequest,
    ): FaceNameResponse

    /** The person's birth date — "mom's birthday" is looked up by it. */
    @POST("api/admin/faces/birth")
    suspend fun faceBirth(
        @Body body: FaceBirthRequest,
    ): BirthReply

    /** Merge several face clusters into one (like several photos in the gallery). */
    @POST("api/admin/faces/merge")
    suspend fun facesMerge(
        @Body body: FaceMergeRequest,
    ): FaceMergeResponse

    /** A public link to a photo (lives ~30 days, works without signing in). */
    @POST("api/share")
    suspend fun share(
        @Body body: ShareRequest,
    ): ShareResponse

    /**
     * Deleting a photo — admin only. The file is not erased: the server moves it
     * to its trash and drops the database row.
     */
    @POST("api/admin/photo/delete")
    suspend fun deletePhoto(
        @Body body: DeleteRequest,
    ): DeleteResponse

    /** Favourites are personal and available to any signed-in person. */
    @POST("api/favorite")
    suspend fun favorite(
        @Body body: FavoriteRequest,
    ): FavoriteResponse

    /** Notes on a photo or video: read by id and save (create, edit, delete). */
    @GET("api/notes")
    suspend fun notes(
        @Query("id") id: Long,
    ): NotesResponse

    @POST("api/notes")
    suspend fun saveNote(
        @Body body: NoteRequest,
    ): NotesResponse

    /**
     * Ask the server to transcode a video into a compatible form. Needed for
     * files the phone cannot handle (4K at 50 Mbit/s and the like): the phone
     * will never play that format, while the server serves the transcoded copy
     * from the same address.
     */
    @POST("api/video/fix")
    suspend fun videoFixStart(
        @Query("id") id: Long,
    ): VideoFixState

    /** Transcoding state: done / running / fail / none. */
    @GET("api/video/fix")
    suspend fun videoFixState(
        @Query("id") id: Long,
    ): VideoFixState

    /** Groups of nearly identical photos: computed by the search service, served by the gallery. */
    @GET("api/duplicates")
    suspend fun duplicates(
        @Query("t") t: Double,
        @Query("limit") limit: Int,
        @Query("offset") offset: Int,
        // 1 — return the set of "extras" for all groups along with the page
        @Query("auto") auto: Int = 0,
    ): DupResponse

    /** Batch deletion of the selected files (admin). */
    @POST("api/admin/photos/delete")
    suspend fun deletePhotos(
        @Body body: ManyRequest,
    ): ManyResponse

    /** Batch hide or restore of the selected files (admin). */
    @POST("api/admin/photos/hide")
    suspend fun hidePhotos(
        @Body body: ManyRequest,
    ): ManyResponse

    /** Hide or restore a file — admin only. */
    @POST("api/admin/photo/hide")
    suspend fun hidePhoto(
        @Body body: HideRequest,
    ): HideResponse

    /**
     * Editing the shot date — admin only. The file does not change: the database
     * row is edited, and the next scan will not overwrite it.
     */
    @POST("api/admin/photo/date")
    suspend fun photoDate(
        @Body body: DateRequest,
    ): DateResponse

    /** Photos of an album. id is the folder path, Retrofit encodes it itself. */
    @GET("api/albums/{id}/photos")
    suspend fun albumPhotos(
        @Path("id") id: String,
        @Query("limit") limit: Int = 60,
        @Query("offset") offset: Int = 0,
    ): PhotoPage

    /**
     * Folders with suspicious dates. tz is the phone's offset in minutes: the server
     * decides which calendar day a shot belongs to by it.
     */
    @GET("api/admin/dates/suspect")
    suspend fun datesSuspect(
        @Query("tz") tz: Int,
    ): DatesSuspectResponse

    /** Give one whole folder a single date; the time of day of each shot is kept. */
    @POST("api/admin/dates/apply")
    suspend fun datesApply(
        @Body body: DatesApplyRequest,
    ): DatesApplyResponse
}
