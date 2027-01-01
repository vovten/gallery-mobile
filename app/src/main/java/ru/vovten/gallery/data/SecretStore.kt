package ru.vovten.gallery.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * The file with the password and the session token.
 *
 * Two things are kept apart from the rest of the settings:
 *
 * 1. It is encrypted (AES-256 through the Android keystore), so a rooted phone or
 *    a leaked `adb backup` does not hand out the password in clear text.
 * 2. It is excluded from the cloud backup in `res/xml/backup_rules.xml`.
 *
 * Encryption needs API 23; on Android 5/6 the file stays plain — there is no
 * keystore-backed storage there, and refusing to sign in at all would be worse
 * than keeping the password in the app's private directory.
 *
 * Anything that goes wrong with the keystore (it does get broken by firmware
 * updates and by "clear credentials") falls back to the plain file: the person
 * must be able to sign in, and a lost password is one login away, while a crash
 * on the settings screen is a dead app.
 */
object SecretStore {
    private const val PLAIN = "gallery_mobile_secrets"
    private const val ENCRYPTED = "gallery_mobile_secrets_enc"
    private const val KEY_MOVED = "secrets_moved"

    @Volatile
    private var cached: SharedPreferences? = null

    /** The secret file, encrypted where the platform allows it. Never null. */
    fun open(context: Context): SharedPreferences {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val app = context.applicationContext
            val plain = app.getSharedPreferences(PLAIN, Context.MODE_PRIVATE)
            val file = encrypted(app) ?: plain
            if (file !== plain) migrate(plain, file)
            cached = file
            return file
        }
    }

    private fun encrypted(app: Context): SharedPreferences? =
        try {
            val key =
                MasterKey.Builder(app)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
            EncryptedSharedPreferences.create(
                app,
                ENCRYPTED,
                key,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        } catch (e: Exception) {
            // Broken keystore or an old Android: the plain file is the honest fallback.
            null
        }

    /**
     * The old build kept the secrets in the plain file (and before that — next to
     * the settings). Move them into the encrypted one once and wipe the plain keys:
     * a phone that upgraded must not keep a readable copy behind.
     */
    private fun migrate(
        plain: SharedPreferences,
        file: SharedPreferences,
    ) {
        if (file.getBoolean(KEY_MOVED, false)) return
        val edit = file.edit().putBoolean(KEY_MOVED, true)
        for (key in SECRET_KEYS) {
            if (file.contains(key) || !plain.contains(key)) continue
            val value = plain.all[key]
            when (value) {
                is String -> edit.putString(key, value)
                is Long -> edit.putLong(key, value)
                is Boolean -> edit.putBoolean(key, value)
                is Int -> edit.putInt(key, value)
                is Float -> edit.putFloat(key, value)
            }
        }
        edit.apply()
        val wipe = plain.edit()
        for (key in SECRET_KEYS) wipe.remove(key)
        wipe.apply()
    }

    /** The keys that must never lie in a readable file. */
    private val SECRET_KEYS = listOf("password", "token", "token_exp")
}
