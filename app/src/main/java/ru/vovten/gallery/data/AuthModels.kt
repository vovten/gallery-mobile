package ru.vovten.gallery.data

import com.google.gson.annotations.SerializedName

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
