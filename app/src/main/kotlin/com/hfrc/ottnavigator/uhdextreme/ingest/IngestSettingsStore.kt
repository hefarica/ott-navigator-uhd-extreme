package com.hfrc.ottnavigator.uhdextreme.ingest

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/** One saved panel configuration. The password never appears in a log or a snapshot. */
data class SavedIngest(
    val baseUrl: String,
    val username: String,
    val password: String,
)

/**
 * Secure storage for the ingestion entry screen.
 *
 * API 23+ uses `EncryptedSharedPreferences` (AES-256-GCM values, AES-256-SIV keys, Android
 * Keystore master key); API 21-22 falls back to a private-mode file and the UI shows the visible
 * "encryption unavailable" flag. Credentials are only written after a successful login.
 */
class IngestSettingsStore(context: Context) {

    val encryptionAvailable: Boolean
    val encryptionError: String?

    private val prefs: SharedPreferences

    init {
        var resolved: SharedPreferences
        var available = false
        var error: String? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val masterKey = MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                resolved = EncryptedSharedPreferences.create(
                    context,
                    ENCRYPTED_FILE,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
                )
                available = true
            } catch (t: Throwable) {
                resolved = context.getSharedPreferences(FALLBACK_FILE, Context.MODE_PRIVATE)
                error = t.javaClass.simpleName + ": " + (t.message ?: "no detail")
            }
        } else {
            resolved = context.getSharedPreferences(FALLBACK_FILE, Context.MODE_PRIVATE)
            error = "API " + Build.VERSION.SDK_INT + " has no EncryptedSharedPreferences (API 23+)"
        }
        prefs = resolved
        encryptionAvailable = available
        encryptionError = error
        com.hfrc.ottnavigator.uhdextreme.StartupTrace.mark("ingest_store_created")
    }

    fun load(): SavedIngest? {
        val baseUrl = prefs.getString(KEY_BASE_URL, null) ?: return null
        val username = prefs.getString(KEY_USERNAME, null) ?: return null
        val password = prefs.getString(KEY_PASSWORD, null) ?: return null
        if (baseUrl.isBlank() || username.isBlank()) return null
        return SavedIngest(baseUrl, username, password)
    }

    fun save(saved: SavedIngest) {
        prefs.edit()
            .putString(KEY_BASE_URL, saved.baseUrl)
            .putString(KEY_USERNAME, saved.username)
            .putString(KEY_PASSWORD, saved.password)
            .commit()
    }

    fun clear() {
        prefs.edit().clear().commit()
    }

    private companion object {
        const val ENCRYPTED_FILE: String = "uhd_ingest_encrypted"
        const val FALLBACK_FILE: String = "uhd_ingest_fallback"
        const val KEY_BASE_URL: String = "base_url"
        const val KEY_USERNAME: String = "username"
        const val KEY_PASSWORD: String = "password"
    }
}
