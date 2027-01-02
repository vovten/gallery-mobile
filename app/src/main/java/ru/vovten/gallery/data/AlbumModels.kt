package ru.vovten.gallery.data

import com.google.gson.annotations.SerializedName

/** An album is a folder. id is the folder path. */
data class Album(
    @SerializedName("id") val id: String = "",
    @SerializedName("title") val title: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("count") val count: Int = 0,
    @SerializedName("count_photos") val countPhotos: Int = 0,
    @SerializedName("path") val path: String? = null,
    @SerializedName("cover") val cover: String? = null,
    @SerializedName("cover_id") val coverId: Long? = null,
) {
    val displayName: String get() = title ?: name ?: id.substringAfterLast('/')
    val photoCount: Int get() = if (countPhotos > 0) countPhotos else count
}

data class AlbumResponse(
    @SerializedName("albums") val albums: List<Album> = emptyList(),
    @SerializedName("items") val items: List<Album> = emptyList(),
) {
    val list: List<Album> get() = if (albums.isNotEmpty()) albums else items
}

/**
 * A virtual album — a collection of files, not a folder on disk.
 * Not the same as [Album] above: that one comes from /api/albums and means a
 * top-level directory.
 */
data class VAlbum(
    @SerializedName("id") val id: Long = 0,
    @SerializedName("title") val title: String? = null,
    @SerializedName("count") val count: Int = 0,
    /** null — a shared album; otherwise the personal album of this user. */
    @SerializedName("owner_id") val ownerId: Long? = null,
    @SerializedName("shared") val shared: Boolean = false,
    /** Whether the current person may put files into it (admin or owner). */
    @SerializedName("can_edit") val canEdit: Boolean = false,
    @SerializedName("cover_id") val coverId: Long? = null,
    @SerializedName("cover") val cover: String? = null,
    /** Who was granted access — the server sends this field to the admin only. */
    @SerializedName("user_ids") val userIds: List<Long> = emptyList(),
    /** The owner opened the album to everyone — it shows up in anyone's shelf. */
    @SerializedName("visible_all") val visibleAll: Boolean = false,
    /** Whether the current person may open or close the album (owner or admin). */
    @SerializedName("can_share") val canShare: Boolean = false,
    /** Someone else's album: it can be hidden locally and restored from the settings. */
    @SerializedName("can_hide") val canHide: Boolean = false,
    /** This person's own album (there is nothing to hide). */
    @SerializedName("mine") val mine: Boolean = false,
) {
    val displayName: String get() = title?.takeIf { it.isNotBlank() } ?: "Без названия"
}

data class VAlbumList(
    @SerializedName("albums") val albums: List<VAlbum> = emptyList(),
    @SerializedName("items") val items: List<VAlbum> = emptyList(),
    /** Other people's albums this person hid: visible in settings → "View". */
    @SerializedName("hidden") val hidden: List<VAlbum> = emptyList(),
) {
    val list: List<VAlbum> get() = if (albums.isNotEmpty()) albums else items
}

/** Create an album: shared=true (common) is accepted from the admin only. */
data class AlbumCreateRequest(
    @SerializedName("title") val title: String,
    @SerializedName("shared") val shared: Boolean = false,
)

data class AlbumCreateResponse(
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("album") val album: VAlbum? = null,
    @SerializedName("error") val error: String? = null,
)

/** Add or remove files: {"id": album, "ids": [...]}. */
data class AlbumIdsRequest(
    @SerializedName("id") val id: Long,
    @SerializedName("ids") val ids: List<Long>,
)

data class AlbumAddResponse(
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("added") val added: Int = 0,
    @SerializedName("skipped") val skipped: Int = 0,
    @SerializedName("removed") val removed: Int = 0,
    @SerializedName("error") val error: String? = null,
    // create/rename return the album itself — so the name updates at once
    @SerializedName("album") val album: VAlbum? = null,
)

/** Delete a whole album (the files stay in place). */
data class AlbumIdRequest(
    @SerializedName("id") val id: Long,
)

/** Open your album to everyone or close it again. */
data class AlbumShareRequest(
    @SerializedName("id") val id: Long,
    @SerializedName("on") val on: Boolean,
)

/** Renaming an album: the server checks name uniqueness itself. */
data class AlbumRenameRequest(
    @SerializedName("id") val id: Long,
    @SerializedName("title") val title: String,
)

/** Grant or revoke a user's access to an album (admin only). */
data class AlbumAccessRequest(
    @SerializedName("id") val id: Long,
    @SerializedName("user_id") val userId: Long,
    @SerializedName("on") val on: Boolean,
)

data class AlbumLink(
    @SerializedName("token") val token: String = "",
    @SerializedName("album_id") val albumId: Long = 0,
    @SerializedName("album") val album: String? = null,
    @SerializedName("url") val url: String = "",
    @SerializedName("created") val created: Double = 0.0,
    /** null — no expiry. */
    @SerializedName("expires") val expires: Double? = null,
    @SerializedName("upload") val upload: Boolean = false,
    /** Whether the link has a password (the server never sends the password itself). */
    @SerializedName("password") val password: Boolean = false,
    @SerializedName("views") val views: Int = 0,
    @SerializedName("uploads") val uploads: Int = 0,
)

data class AlbumLinkList(
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("items") val items: List<AlbumLink> = emptyList(),
    @SerializedName("links") val links: List<AlbumLink> = emptyList(),
) {
    val list: List<AlbumLink> get() = if (items.isNotEmpty()) items else links
}

/** Create a link. days = 0 — no expiry. */
data class AlbumLinkRequest(
    @SerializedName("album_id") val albumId: Long,
    @SerializedName("days") val days: Int = 7,
    @SerializedName("password") val password: String? = null,
    @SerializedName("upload") val upload: Boolean = true,
)

data class AlbumLinkCreateResponse(
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("token") val token: String? = null,
    @SerializedName("url") val url: String? = null,
    @SerializedName("expires") val expires: Double? = null,
    @SerializedName("error") val error: String? = null,
)
