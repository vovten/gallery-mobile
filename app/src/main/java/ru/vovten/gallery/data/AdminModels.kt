package ru.vovten.gallery.data

import com.google.gson.annotations.SerializedName
import ru.vovten.gallery.logic.createdText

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
 * A kinship term: the user's word ("тёща", "мама") and the person it points at.
 * The same word means different people for different accounts, so the term is
 * stored per user.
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

/**
 * A folder whose dates look wrong: the date written in the folder name disagrees
 * with the database ("name"), or the whole folder sits on 1 January ("stub"),
 * which is how a lost EXIF date looks.
 */
data class DateGroup(
    val key: String = "",
    val root: String = "",
    val rel: String = "",
    val title: String = "",
    val count: Int = 0,
    /** "name" or "stub" — the reason the folder got into the list. */
    val kind: String = "",
    /** The date the folder has now: "ГГГГ-ММ-ДД". */
    val have: String = "",
    /** The date taken from the folder name; empty when there is none. */
    val suggest: String = "",
    /** Over how many days the photos should be spread. */
    val days: Int = 1,
    /** How many photos fall outside the main date. */
    val mismatch: Int = 0,
)

data class DatesSuspectResponse(
    val groups: List<DateGroup> = emptyList(),
    val total: Int = 0,
)

/** Body of a bulk date change: the whole folder gets one date. */
data class DatesApplyRequest(
    val root: String,
    val rel: String,
    /** "ГГГГ-ММ-ДД". */
    val date: String,
    /** Over how many days to spread the photos, 1..31. */
    val days: Int = 1,
    /** Time zone offset in minutes, the same one the list was computed with. */
    val tz: Int = 0,
)

data class DatesApplyResponse(
    val ok: Boolean = false,
    val count: Int = 0,
    val date: String = "",
    val days: Int = 1,
)
