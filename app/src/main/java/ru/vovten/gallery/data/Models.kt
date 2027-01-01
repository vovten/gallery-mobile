package ru.vovten.gallery.data

import com.google.gson.annotations.SerializedName
import ru.vovten.gallery.logic.albumFromPath
import ru.vovten.gallery.logic.coordsText
import ru.vovten.gallery.logic.createdText
import ru.vovten.gallery.logic.dateDots
import ru.vovten.gallery.logic.durationText
import ru.vovten.gallery.logic.isVideoKind
import ru.vovten.gallery.logic.pixelsText
import ru.vovten.gallery.logic.sizeText
import ru.vovten.gallery.ui.Lang

/**
 * The gallery API contract (verified live on 2026-12-20).
 *
 * Base: http://<host>:8091/
 * Auth: POST api/login {username, password, remember} -> token.
 * Then either the "Authorization: Bearer <token>" header or ?token=<token>.
 * All responses are JSON, errors are {"error": "..."} with a 4xx code.
 */
data class Photo(
    @SerializedName("id") val id: Long = 0,
    @SerializedName("name") val name: String? = null,
    @SerializedName("title") val title: String? = null,
    @SerializedName("path") val path: String? = null,
    @SerializedName("thumb") val thumb: String? = null,
    @SerializedName("full") val full: String? = null,
    @SerializedName("width") val width: Int? = null,
    @SerializedName("height") val height: Int? = null,
    @SerializedName("w") val w: Int? = null,
    @SerializedName("h") val h: Int? = null,
    @SerializedName("size") val size: Long? = null,
    @SerializedName("date") val date: String? = null,
    @SerializedName("ts") val ts: Double? = null,
    @SerializedName("faces") val faces: Int? = null,
    @SerializedName("score") val score: Double? = null,
    @SerializedName("cos") val cos: Double? = null,
    /** "photo" or "video" — the server distinguishes them since video support. */
    @SerializedName("kind") val kind: String? = null,
    /** Video duration in seconds (null for photos). */
    @SerializedName("duration") val duration: Double? = null,
    /** Whether the file is in the current user's favourites (the server counts per user). */
    @SerializedName("fav") val fav: Boolean = false,
    /** Hidden from everyone (only the admin sees it); non-admins simply do not receive such files. */
    @SerializedName("hidden") val hidden: Boolean = false,
    /**
     * Where it was shot: the nearest city from the server's reference list (may be
     * empty — then only the coordinates remain, and if those are missing too, the
     * field is null).
     */
    @SerializedName("place") val place: String? = null,
    @SerializedName("lat") val lat: Double? = null,
    @SerializedName("lon") val lon: Double? = null,
    /**
     * Whether this particular file can be hidden or deleted. In one's own personal
     * folder the server allows both for anyone — the folder is created with the
     * account.
     */
    @SerializedName("can_hide") val canHide: Boolean = false,
    @SerializedName("can_delete") val canDelete: Boolean = false,
) {
    val displayTitle: String get() = title ?: name ?: "Без названия"

    /** Whether it is a video: kind from the server or the file extension (logic.isVideoKind). */
    val isVideo: Boolean get() = isVideoKind(kind, name, path)

    /** "1:07" or "1:02:03" — the same formatting as the web. */
    val durationText: String? get() = durationText(duration)

    /**
     * The album (folder) the file lives in. The server sends the full path, e.g.
     * `/photos/public/2013/IMG_1.jpg` → "2013",
     * `/photos/user/vovten/sync/a.jpg` → "vovten/sync".
     */
    val album: String? get() = albumFromPath(path)

    /**
     * A place line for the viewer: "Омск" or "54.9837, 73.3770".
     * No city — the coordinates are still useful; none of those either — no line.
     */
    val placeText: String?
        get() = place?.takeIf { it.isNotBlank() } ?: coordsText(lat, lon)

    /** Whether there is something to search by: a city is clickable, bare coordinates are not. */
    val placeSearchable: Boolean get() = !place.isNullOrBlank()

    val pixels: String? get() = pixelsText(width, height, w, h)

    val sizeText: String? get() = sizeText(size, Lang.isRu)

    val dateText: String? get() = dateDots(date)

    /** A human date: "2026-12-21T…" -> "21 декабря 2026". */
    val dateLong: String?
        get() {
            val d = date ?: return null
            val parts = d.substringBefore('T').split('-')
            if (parts.size != 3) return d.substringBefore('T')
            val y = parts[0].toIntOrNull() ?: return d.substringBefore('T')
            val m = parts[1].toIntOrNull() ?: return d.substringBefore('T')
            val day = parts[2].toIntOrNull() ?: return d.substringBefore('T')
            if (m !in 1..12) return d.substringBefore('T')
            return Lang.dateLong(day, m, y)
        }
}

/** How many files each funnel item gives under the current filters. */
data class KindCounts(
    @SerializedName("counts") val counts: Map<String, Int> = emptyMap(),
)

/**
 * "On this day": one year and up to six shots of that day.
 * Computed on the server in the viewer's time zone, so day comes ready-made.
 */
data class MemoryYear(
    @SerializedName("year") val year: Int = 0,
    /** How many years ago: 1 → "год назад", 2–4 → "года", 5+ → "лет". */
    @SerializedName("ago") val ago: Int = 0,
    @SerializedName("count") val count: Int = 0,
    @SerializedName("photos") val photos: List<Photo> = emptyList(),
)

data class MemoriesResponse(
    /** MM-DD — the same day the search used. */
    @SerializedName("day") val day: String = "",
    @SerializedName("years") val years: List<MemoryYear> = emptyList(),
    @SerializedName("total") val total: Int = 0,
)

/**
 * An event for the "Make an album?" shelf: one day and one place.
 *
 * The event key is stable (start plus city), so "Not needed" survives a recount:
 * the server keeps the refusals and never offers this event again.
 */
data class EventChip(
    @SerializedName("key") val key: String = "",
    @SerializedName("title") val title: String = "",
    @SerializedName("place") val place: String = "",
    @SerializedName("photos") val photos: Int = 0,
    @SerializedName("videos") val videos: Int = 0,
    @SerializedName("count") val count: Int = 0,
    @SerializedName("cover") val cover: String? = null,
)

data class EventChipsResponse(
    @SerializedName("events") val events: List<EventChip> = emptyList(),
    @SerializedName("total") val total: Int = 0,
)

/** The request body of "make an album from an event" and "do not offer it again". */
data class EventKeyRequest(
    @SerializedName("key") val key: String,
)

data class EventAcceptResponse(
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("album_id") val albumId: Long = 0,
    @SerializedName("title") val title: String = "",
    @SerializedName("added") val added: Int = 0,
    @SerializedName("error") val error: String? = null,
)

/** The source frame of the "similar" collection: needed for the caption, even when it came by link. */
data class PhotoSource(
    @SerializedName("id") val id: Long = 0,
    @SerializedName("name") val name: String = "",
)

/** "Ask the archive": how the server parsed a free-form phrase. */
data class AskInfo(
    @SerializedName("person") val person: String = "",
    @SerializedName("years") val years: List<Int> = emptyList(),
    @SerializedName("months") val months: List<Int> = emptyList(),
    @SerializedName("place") val place: String = "",
    @SerializedName("rest") val rest: String = "",
)

data class PhotoPage(
    @SerializedName("items") val items: List<Photo> = emptyList(),
    @SerializedName("photos") val photos: List<Photo> = emptyList(),
    @SerializedName("total") val total: Int = 0,
    @SerializedName("limit") val limit: Int = 0,
    @SerializedName("offset") val offset: Int = 0,
    @SerializedName("mode") val mode: String? = null,
    @SerializedName("truncated") val truncated: Boolean = false,
    /** For /api/similar: what the similar photos were looked up by. */
    @SerializedName("source") val source: PhotoSource? = null,
    /** How the server understood the query: a person's name, the rest of the description, etc. */
    @SerializedName("person") val person: String? = null,
    @SerializedName("person_kind") val personKind: String? = null,
    @SerializedName("rest") val rest: String? = null,
    @SerializedName("narrow_missed") val narrowMissed: String? = null,
    /** "Mom's birthday": the days (MM-DD) the search used. */
    @SerializedName("birthdays") val birthdays: List<String> = emptyList(),
    /** The dates are there but no shots of the person on that day — the whole day is shown. */
    @SerializedName("birth_loose") val birthLoose: String? = null,
    /** No shots of that day — the holidays themselves were searched semantically, the query text. */
    @SerializedName("birth_sem") val birthSem: String? = null,
    /** How many were found exactly on the calendar day (in the merged list). */
    @SerializedName("birth_exact") val birthExact: Int = 0,
    /** The birthday months (MM): the semantic search runs in those only. */
    @SerializedName("birth_months") val birthMonths: List<String> = emptyList(),
    /** The month was empty — all months were looked at. */
    @SerializedName("birth_wide") val birthWide: Int = 0,
    /** Days after the date that also count as the holiday (usually 7). */
    @SerializedName("birth_window") val birthWindow: Int = 0,
    /** Where it searched: window / month / day / wide. */
    @SerializedName("birth_scope") val birthScope: String? = null,
    /** 1 — only the holiday-like ones were kept. */
    @SerializedName("birth_filtered") val birthFiltered: Int = 0,
    /** How many shots look like "a birthday" semantically. */
    @SerializedName("birth_similar") val birthSimilar: Int = 0,
    /** A kinship term nobody is assigned to ("папа"). */
    @SerializedName("kin_term") val kinTerm: String? = null,
    /** A name or term that is not in "People" ("Пети"). */
    @SerializedName("not_found") val notFound: String? = null,
    @SerializedName("birth_missed") val birthMissed: Boolean = false,
    @SerializedName("clusters") val clusters: List<Long> = emptyList(),
    /** The year, season and city pulled out of the phrase (1.50.0). */
    @SerializedName("ask") val ask: AskInfo? = null,
) {
    val list: List<Photo> get() = if (items.isNotEmpty()) items else photos
}

data class Folder(
    @SerializedName("name") val name: String = "",
    @SerializedName("path") val path: String = "",
    @SerializedName("count") val count: Int = 0,
    // the path from the root without the technical prefix: only on search
    // results, so the list shows where a folder comes from ("test/phone/2024")
    @SerializedName("rel") val rel: String? = null,
)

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

data class FolderResponse(
    @SerializedName("parent") val parent: String? = null,
    @SerializedName("folders") val folders: List<Folder> = emptyList(),
)

data class MonthEntry(
    @SerializedName("month") val month: Int = 0,
    @SerializedName("count") val count: Int = 0,
)

data class YearEntry(
    @SerializedName("year") val year: Int = 0,
    @SerializedName("count") val count: Int = 0,
    @SerializedName("months") val months: List<MonthEntry> = emptyList(),
)

data class Timeline(
    @SerializedName("years") val years: List<YearEntry> = emptyList(),
    @SerializedName("total") val total: Int = 0,
)

data class UserInfo(
    @SerializedName("id") val id: Long = 0,
    @SerializedName("username") val username: String? = null,
    @SerializedName("is_admin") val isAdmin: Boolean = false,
    /** The password is temporary: issued by the admin on creation, must be changed on sign-in. */
    @SerializedName("must_change") val mustChange: Boolean = false,
    /**
     * "Albums only": the person has no access to folders on disk — the feed is
     * built solely from the albums opened to them.
     */
    @SerializedName("albums_only") val albumsOnly: Boolean = false,
    /**
     * Upload from the phone is enabled: the person has their own folder on disk,
     * so folders are shown even in "albums only" mode.
     */
    @SerializedName("phone_upload") val phoneUpload: Boolean = false,
)

/** Changing one's own password: the old (temporary) one and the new one. */
data class PasswordRequest(
    @SerializedName("old") val old: String,
    @SerializedName("new") val new: String,
)

/** The answer to a password change: the server drops sessions, so it returns a new token. */
data class PasswordReply(
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("token") val token: String? = null,
    @SerializedName("expires_in") val expiresIn: Long = 0,
    @SerializedName("error") val error: String? = null,
)

data class LoginResponse(
    @SerializedName("user") val user: UserInfo? = null,
    @SerializedName("token") val token: String? = null,
    @SerializedName("expires_in") val expiresIn: Long = 0,
    @SerializedName("roots") val roots: List<String> = emptyList(),
    @SerializedName("can_scan") val canScan: Boolean = false,
    // Media rights: the admin always has them, an ordinary person gets them by a
    // tick in their card. The trash and the eye in the viewer depend on them.
    @SerializedName("can_hide") val canHide: Boolean = false,
    @SerializedName("can_delete") val canDelete: Boolean = false,
    // Which funnel items ordinary users are allowed ("all", "photo", "video",
    // "fav"). null — the server is old and knows nothing about the setting.
    @SerializedName("funnel_kinds") val funnelKinds: List<String>? = null,
)

data class LoginRequest(
    @SerializedName("username") val username: String,
    @SerializedName("password") val password: String,
    @SerializedName("remember") val remember: Boolean = true,
)

/** Full scan progress: clients poll it instead of a "Saving…" pill. */
data class ScanProgress(
    @SerializedName("running") val running: Boolean = false,
    @SerializedName("pct") val pct: Int = 0,
    @SerializedName("seen") val seen: Int = 0,
    @SerializedName("expect") val expect: Int = 0,
)

data class Stats(
    @SerializedName("photos") val photos: Int = 0,
    @SerializedName("bytes") val bytes: Long = 0,
    @SerializedName("human_bytes") val humanBytes: String? = null,
)

data class ErrorResponse(
    @SerializedName("error") val error: String? = null,
)

data class ShareRequest(
    @SerializedName("p") val path: String,
)

/** Deleting a photo (admin only). The server expects {"id": N}. */
data class DeleteRequest(
    @SerializedName("id") val id: Long,
)

/**
 * A note on a photo or video.
 *
 * mine — mine, I can edit it; can_delete — it can be deleted (mine or I am the
 * admin). author — the author's name as the server sends it: a login means
 * nothing in the interface.
 */
data class PhotoNote(
    @SerializedName("id") val id: Long = 0,
    @SerializedName("text") val text: String = "",
    @SerializedName("created") val created: Double = 0.0,
    @SerializedName("updated") val updated: Double? = null,
    @SerializedName("user_id") val userId: Long = 0,
    @SerializedName("author") val author: String = "",
    @SerializedName("mine") val mine: Boolean = false,
    @SerializedName("can_delete") val canDelete: Boolean = false,
)

/** The notes answer: the full list for this photo. */
data class NotesResponse(
    @SerializedName("id") val id: Long = 0,
    @SerializedName("notes") val notes: List<PhotoNote> = emptyList(),
    @SerializedName("max") val max: Int = 2000,
    @SerializedName("error") val error: String? = null,
)

/** A new note, or an edit or deletion of an existing one. */
data class NoteRequest(
    @SerializedName("id") val id: Long,
    @SerializedName("text") val text: String? = null,
    @SerializedName("note") val note: Long? = null,
    @SerializedName("delete") val delete: Boolean? = null,
)

/** Favourites: {"id": N, "on": true|false}. */
data class FavoriteRequest(
    @SerializedName("id") val id: Long,
    @SerializedName("on") val on: Boolean,
)

/** Hiding a file from everyone (admin only): {"id": N, "on": true|false}. */
data class HideRequest(
    @SerializedName("id") val id: Long,
    @SerializedName("on") val on: Boolean,
)

/** Editing the shot date: date is "YYYY-MM-DDTHH:MM" in the client's hours; reset — back to the file's own. */
data class DateRequest(
    @SerializedName("id") val id: Long,
    @SerializedName("date") val date: String? = null,
    @SerializedName("tz") val tz: Int? = null,
    @SerializedName("reset") val reset: Boolean? = null,
)

data class DateResponse(
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("id") val id: Long = 0,
    @SerializedName("ts") val ts: Double? = null,
    @SerializedName("date") val date: String? = null,
    @SerializedName("fixed") val fixed: Boolean = false,
    @SerializedName("error") val error: String? = null,
)

/** The result of a date edit: the new values or an error text. */
data class DateEdit(
    val ts: Double? = null,
    val date: String? = null,
    val error: String? = null,
)

/** In bulk: {"ids": [...], "on": true|false} — the selection in the grid. */
data class ManyRequest(
    @SerializedName("ids") val ids: List<Long>,
    @SerializedName("on") val on: Boolean? = null,
)

/** The answer of a bulk operation: what the server really did. */
data class ManyResponse(
    @SerializedName("ids") val ids: List<Long> = emptyList(),
    @SerializedName("count") val count: Int = 0,
    @SerializedName("deleted") val deleted: Int = 0,
    @SerializedName("hidden") val hidden: Boolean = false,
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("error") val error: String? = null,
)

data class HideResponse(
    @SerializedName("id") val id: Long = 0,
    @SerializedName("hidden") val hidden: Boolean = false,
    @SerializedName("error") val error: String? = null,
)

/** The heart's answer: the new state and how many favourites there are in total. */
data class FavoriteResponse(
    @SerializedName("id") val id: Long = 0,
    @SerializedName("fav") val fav: Boolean = false,
    @SerializedName("count") val count: Int = 0,
    @SerializedName("error") val error: String? = null,
)

/**
 * The deletion answer: the file is not erased but goes to the server's trash.
 * trashed — where exactly it was moved (null if the file was already gone),
 * missing — there was no file on disk, only the database row was removed.
 */
data class DeleteResponse(
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("id") val id: Long = 0,
    @SerializedName("name") val name: String? = null,
    @SerializedName("trashed") val trashed: String? = null,
    @SerializedName("missing") val missing: Boolean = false,
    @SerializedName("error") val error: String? = null,
)

data class ShareResponse(
    @SerializedName("token") val token: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("expires") val expires: Double = 0.0,
    @SerializedName("url") val url: String? = null,
) {
    /** How many days the link still lives. */
    val daysLeft: Int
        get() {
            if (expires <= 0.0) return 0
            val millis = (expires * 1000L) - System.currentTimeMillis()
            return (millis / 86_400_000L).toInt().coerceAtLeast(0)
        }
}

/** An account from the admin list (fields exactly as in auth.py). */
data class AdminUser(
    @SerializedName("id") val id: Long = 0,
    @SerializedName("username") val username: String = "",
    @SerializedName("is_admin") val isAdmin: Boolean = false,
    @SerializedName("disabled") val disabled: Boolean = false,
    /** UNIX seconds. */
    @SerializedName("created_at") val createdAt: Double = 0.0,
    @SerializedName("search_mode") val searchMode: String = "auto",
    @SerializedName("albums_only") val albumsOnly: Boolean = false,
    @SerializedName("roots") val roots: List<String> = emptyList(),
    /** The human name next to the login: "vovten" → "Владимир". */
    @SerializedName("full_name") val fullName: String = "",
    /** First name and last name separately: a login is for signing in, this is how one is called. */
    @SerializedName("first_name") val firstName: String = "",
    @SerializedName("last_name") val lastName: String = "",
    /** Birth date: "1981-11-28" or "--11-28" when the year is unknown. */
    @SerializedName("birth") val birth: String = "",
    /** Crossed-out subfolders inside the granted roots. */
    @SerializedName("deny") val deny: List<String> = emptyList(),
    /** Kinship terms: "тёща" → Баба Ната. Personal for each user. */
    @SerializedName("kin") val kin: List<KinRole> = emptyList(),
    /** The temporary password has not been changed yet — the list draws a mark. */
    @SerializedName("must_change") val mustChange: Boolean = false,
    /** Whether uploading photos and videos from the phone is allowed. */
    @SerializedName("phone_upload") val phoneUpload: Boolean = false,
    /** Personal media rights: hide and delete photos without admin powers. */
    @SerializedName("can_hide") val canHide: Boolean = false,
    @SerializedName("can_delete") val canDelete: Boolean = false,
    /** Quota in bytes; 0 — "like everyone else" (20 GB on the server). */
    @SerializedName("phone_quota") val phoneQuota: Long = 0,
    /** The owner's mini photo: a face cover from "People" with the same name. */
    @SerializedName("avatar") val avatar: String? = null,
    /** The user's session is active right now — a green dot in the list. */
    @SerializedName("online") val online: Boolean = false,
) {
    /** The creation date as a string — like the web, only without the browser locale. */
    val createdText: String get() = createdText(createdAt)
}

data class AdminUsersResponse(
    @SerializedName("users") val users: List<AdminUser> = emptyList(),
    /** Every root on disk — the available folders are chosen from them. */
    @SerializedName("all_roots") val allRoots: List<String> = emptyList(),
    /** The password generated on creation: comes once, in this answer. */
    @SerializedName("created_password") val createdPassword: String? = null,
    @SerializedName("created_username") val createdUsername: String? = null,
)

/** The /api/admin/tree answer: subfolders of the given folder (or of the roots when empty). */
data class AdminTreeResponse(
    @SerializedName("parent") val parent: String = "",
    @SerializedName("folders") val folders: List<String> = emptyList(),
)

/** The /api/video/fix answer: what the server is doing with this video. */
data class VideoFixState(
    val state: String? = null,
)

/**
 * Global gallery settings (/api/admin/settings): search delay and document hiding.
 * They affect every user, so only the admin can change them.
 */
data class AdminSettings(
    @SerializedName("search_delay_ms") val searchDelayMs: Int = 0,
    @SerializedName("min") val min: Int = 0,
    @SerializedName("max") val max: Int = 0,
    @SerializedName("hide_documents") val hideDocuments: Boolean = false,
    // A separate flag: "similar junk" is not documents, it has its own tick.
    @SerializedName("hide_junk") val hideJunk: Boolean = true,
    @SerializedName("docs_threshold") val docsThreshold: Double = 0.0,
    @SerializedName("trash_threshold") val trashThreshold: Double = 0.0,
    @SerializedName("docs_flagged") val docsFlagged: DocsFlagged? = null,
)

/**
 * The full scan schedule. mode: off | interval (every `every` seconds) |
 * daily (once a day at `at` by the admin's clock, tz offset in minutes).
 */
data class AdminScanConfig(
    val mode: String = "interval",
    @SerializedName("every") val everySec: Int = 0,
    val at: String = "04:00",
    val tz: Int = 0,
    @SerializedName("every_min") val everyMin: Int = 1800,
    /**
     * The trash cleanup comes in the same answer as a separate block: its own
     * schedule and retention period. An empty block means an old server — do not
     * show it.
     */
    val trash: AdminTrashConfig? = null,
)

/** The trash cleanup schedule: mode/every/at plus the retention in days. */
data class AdminTrashConfig(
    val mode: String = "off",
    @SerializedName("every") val everySec: Int = 604800,
    val at: String = "05:00",
    val tz: Int = 0,
    val days: Int = 30,
    @SerializedName("every_min") val everyMin: Int = 3600,
    @SerializedName("days_max") val daysMax: Int = 3650,
    @SerializedName("last_files") val lastFiles: Int = 0,
    @SerializedName("last_bytes") val lastBytes: Long = 0,
    val last: Double = 0.0,
)

/** How many photos are already recognised as documents — a hint next to the tick. */
data class DocsFlagged(
    @SerializedName("hidden") val hidden: Int = 0,
    // Documents only: junk lives in its own tab, its number in the documents
    // row was superfluous and confusing.
    @SerializedName("docs") val docs: Int = 0,
)

/** A PATCH-like request: null fields are not sent, the server changes only what it got. */
data class AdminSettingsRequest(
    @SerializedName("search_delay_ms") val searchDelayMs: Int? = null,
    @SerializedName("hide_documents") val hideDocuments: Boolean? = null,
    @SerializedName("hide_junk") val hideJunk: Boolean? = null,
    @SerializedName("doc_threshold") val docThreshold: Double? = null,
    @SerializedName("docs_threshold") val docsThreshold: Double? = null,
    @SerializedName("funnel_kinds") val funnelKinds: List<String>? = null,
)

/**
 * A photo in the junk labelling grid. label: 1 — junk, 0 — keep, null — no mark.
 * score — the automatic score from the search service, hidden — whether it is
 * hidden right now.
 */
data class TrashPhoto(
    val id: Long = 0,
    val name: String? = null,
    val path: String = "",
    val label: Int? = null,
    val score: Double? = null,
    val hidden: Boolean = false,
)

/** The junk grid counters: how many are marked, how many will be hidden automatically. */
data class TrashCounts(
    val trash: Int = 0,
    val keep: Int = 0,
    val auto: Int = 0,
)

data class TrashResponse(
    val total: Int = 0,
    val photos: List<TrashPhoto> = emptyList(),
    val counts: TrashCounts? = null,
    @SerializedName("hide_on") val hideOn: Boolean = true,
    // The "hide documents" tick — separate from junk.
    @SerializedName("docs_on") val docsOn: Boolean = false,
    val threshold: Double? = null,
)

/** One photo inside a duplicate group: thumbnail, size, date. */
data class DupItem(
    val id: Long = 0,
    val name: String? = null,
    val size: Long = 0,
    val w: Int? = null,
    val h: Int? = null,
    val kind: String? = null,
    // the photo was already hidden before: the file is in place, it is gone from the gallery
    val hidden: Boolean = false,
    val ts: Double? = null,
    val thumb: String = "",
)

/**
 * A group of near-identical frames. extra_bytes — how much frees up if one file
 * is kept in the group (the sum minus the biggest one).
 */
data class DupGroup(
    val n: Int = 0,
    @SerializedName("extra_bytes") val extraBytes: Long = 0,
    val items: List<DupItem> = emptyList(),
)

/** The /api/duplicates answer: a page of groups plus the totals for the whole archive. */
data class DupResponse(
    val ok: Boolean = false,
    val threshold: Double = 0.999,
    @SerializedName("total_groups") val totalGroups: Int = 0,
    @SerializedName("total_photos") val totalPhotos: Int = 0,
    val extra: Int = 0,
    @SerializedName("extra_bytes") val extraBytes: Long = 0,
    val groups: List<DupGroup> = emptyList(),
    val limit: Int = 0,
    val offset: Int = 0,
    // auto=1: the set of "extras" across ALL groups (ids/sizes are parallel lists)
    val auto: DupAuto? = null,
    val error: String? = null,
)

/** The cleanup set for the whole cache: the groups on screen are paged by 40. */
data class DupAuto(
    val ids: List<Long> = emptyList(),
    val sizes: List<Long> = emptyList(),
    val count: Int = 0,
    val bytes: Long = 0,
)

/** Set or clear a mark: label = 1 junk, 0 keep, null — clear. */
data class TrashLabelRequest(
    val id: Long,
    val label: Int? = null,
)

data class TrashLabelResponse(
    val ok: Boolean = false,
    val label: Int? = null,
    val score: Double? = null,
    val hidden: Boolean = false,
    val counts: TrashCounts? = null,
)

/** The filter training result: how many were scored, how many will hide, the hit rate on the marks. */
data class TrashTrainStats(
    val total: Int = 0,
    @SerializedName("hidden_now") val hiddenNow: Int = 0,
    @SerializedName("would_hit") val wouldHit: Int = 0,
    val pos: Int = 0,
    val ms: Long? = null,
    val threshold: Double? = null,
)

data class TrashTrainResponse(
    val ok: Boolean = false,
    val stats: TrashTrainStats? = null,
)

/** A face cluster: the cover comes by id, size is how many photos are in the cluster. */
data class FaceCluster(
    val id: Long = 0,
    @SerializedName("size") val count: Int = 0,
    @SerializedName("photo_id") val photoId: Long = 0,
    val name: String? = null,
    /** The person's birth date: "1985-05-14" or "--05-14" (the year is unknown). */
    val birth: String? = null,
    val aliases: List<String> = emptyList(),
)

data class FacesResponse(
    val total: Int = 0,
    val unnamed: Int = 0,
    val clusters: List<FaceCluster> = emptyList(),
)

data class FaceNameRequest(val id: Long, val name: String)

/** An empty string erases the date; the year may be omitted ("14.05"). */
data class FaceBirthRequest(val id: Long, val birth: String)

data class FaceNameResponse(
    val name: String? = null,
    val aliases: List<String> = emptyList(),
)

/** Merging clusters: ids — what we merge, target — who survives (may be omitted). */
data class FaceMergeRequest(val ids: List<Long>, val target: Long? = null)

data class FaceMergeResponse(
    val id: Long = 0,
    val size: Int = 0,
    val name: String? = null,
    val merged: Int = 0,
)

/**
 * One request for every account action: create / update / delete / logout_all.
 * Empty (null) fields are not sent by Gson — the server changes only what it got.
 */
data class AdminUserRequest(
    @SerializedName("action") val action: String,
    @SerializedName("id") val id: Long? = null,
    @SerializedName("username") val username: String? = null,
    @SerializedName("password") val password: String? = null,
    @SerializedName("is_admin") val isAdmin: Boolean? = null,
    @SerializedName("disabled") val disabled: Boolean? = null,
    @SerializedName("albums_only") val albumsOnly: Boolean? = null,
    @SerializedName("roots") val roots: List<String>? = null,
    @SerializedName("full_name") val fullName: String? = null,
    @SerializedName("first_name") val firstName: String? = null,
    @SerializedName("last_name") val lastName: String? = null,
    /** "YYYY-MM-DD" or "--MM-DD"; an empty string erases the date. */
    @SerializedName("birth") val birth: String? = null,
    /** An empty list clears all exceptions; null — leave them alone. */
    @SerializedName("deny") val deny: List<String>? = null,
    /** Kinship terms: [{term, cluster_id}]. An empty list clears all of them. */
    @SerializedName("kin") val kin: List<KinRole>? = null,
    /** Allow uploading from the phone; null — leave it alone. */
    @SerializedName("phone_upload") val phoneUpload: Boolean? = null,
    /** Quota in bytes; 0 — like everyone else. */
    @SerializedName("phone_quota") val phoneQuota: Long? = null,
    /** The right to hide photos; null — leave it alone. */
    @SerializedName("can_hide") val canHide: Boolean? = null,
    /** The right to delete photos; null — leave it alone. */
    @SerializedName("can_delete") val canDelete: Boolean? = null,
)

/**
 * A kinship term: the user's word and the person it refers to.
 * For Vova "тёща" is Баба Ната, for Ksyusha "мама" is her too, while Vova's
 * "мама" is Galya.
 */
data class KinRole(
    @SerializedName("term") val term: String = "",
    @SerializedName("cluster_id") val clusterId: Long = 0,
    /** Comes from the server only — for the caption in the list. */
    @SerializedName("name") val name: String? = null,
    /** The person's birth date: "1985-05-14" or "--05-14" when the year is unknown. */
    @SerializedName("birth") val birth: String? = null,
)

/** The answer to saving a birth date: an empty string means the date was erased. */
data class BirthReply(
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("id") val id: Long = 0,
    @SerializedName("birth") val birth: String = "",
)

// ---------- uploading from the phone (server 1.9.0) ----------

/** What the server thinks about uploading for the current person. */
data class UploadState(
    @SerializedName("enabled") val enabled: Boolean = false,
    @SerializedName("used") val used: Long = 0,
    @SerializedName("quota") val quota: Long = 0,
    @SerializedName("files") val files: Int = 0,
    @SerializedName("folder") val folder: String = "",
)

data class UploadCheckRequest(
    @SerializedName("hashes") val hashes: List<String>,
)

/** An error text from the phone: we have no device of our own, crashes arrive this way. */
data class ClientLogRequest(
    @SerializedName("text") val text: String = "",
)

data class SimpleReply(
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("error") val error: String? = null,
)

/** The answer to the hash check: known — already on the server, we do not upload them. */
data class UploadCheckReply(
    @SerializedName("known") val known: List<String> = emptyList(),
    @SerializedName("enabled") val enabled: Boolean = true,
)

data class UploadBeginRequest(
    @SerializedName("name") val name: String,
    @SerializedName("size") val size: Long,
    @SerializedName("hash") val hash: String,
    /** Epoch seconds: the shot date, so the server sorts it into years and months. */
    @SerializedName("taken") val taken: Double? = null,
)

/** id — start from zero; exists=true — the file is already there, nothing to upload. */
data class UploadBeginReply(
    @SerializedName("id") val id: String? = null,
    @SerializedName("offset") val offset: Long = 0,
    @SerializedName("name") val name: String? = null,
    @SerializedName("size") val size: Long = 0,
    @SerializedName("exists") val exists: Boolean = false,
    @SerializedName("hash") val hash: String? = null,
    @SerializedName("photo_id") val photoId: Long = 0,
)

data class UploadPartReply(
    @SerializedName("received") val received: Long = 0,
)

data class UploadDoneRequest(
    @SerializedName("id") val id: String,
)

data class UploadDoneReply(
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("exists") val exists: Boolean = false,
    @SerializedName("hash") val hash: String? = null,
    @SerializedName("path") val path: String? = null,
    @SerializedName("photo_id") val photoId: Long = 0,
    @SerializedName("used") val used: Long = 0,
)

/* ------------------------------- guest album link ----------------------------
   The link only lives as a row in the database: delete the row and the link is
   dead. The token is the key, a guest has no gallery password. */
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

data class TokenRequest(
    @SerializedName("token") val token: String,
)

/**
 * The `/api/ids` answer: the id of the whole selection and the truncation flag.
 *
 * The list is capped by the server (5000): "an album of the whole library" is not
 * an album but a second copy of the gallery, and there is no point loading it
 * into the phone's memory.
 */
data class IdsReply(
    val ids: List<Long> = emptyList(),
    val total: Int = 0,
    val truncated: Boolean = false,
)
