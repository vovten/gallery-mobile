package ru.vovten.gallery.data

import com.google.gson.annotations.SerializedName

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
