package ru.vovten.gallery.data

import com.google.gson.annotations.SerializedName
import ru.vovten.gallery.logic.albumFromPath
import ru.vovten.gallery.logic.coordsText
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

data class SimpleReply(
    @SerializedName("ok") val ok: Boolean = false,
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
