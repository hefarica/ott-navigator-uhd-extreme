package com.hfrc.ottnavigator.uhdextreme.profile

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.hfrc.ottnavigator.uhdextreme.compat.EncryptedProfileStore
import com.hfrc.ottnavigator.uhdextreme.compat.StoredProfileBlob

/**
 * The Android implementation of the encrypted profile seam.
 *
 * On API 23+ the blob is written through `EncryptedSharedPreferences` (AES-256-GCM values,
 * AES-256-SIV keys, master key in the Android Keystore), which is why the contract's
 * "already encrypted by the platform implementation" wording holds: the store is the cipher.
 * On API 21-22 there is no EncryptedSharedPreferences, so the store falls back to a private
 * mode file and exposes [encryptionAvailable] = false: the UI then shows the visible
 * "encryption unavailable" flag and the debug snapshot records it.
 *
 * The probe version is stored as clear "associated data" beside the blob, so
 * `ProfileCache` can reject a stale profile without decoding it.
 */
class EncryptedProfileStoreImpl(context: Context) : EncryptedProfileStore {

    /** Whether the profile bytes are encrypted at rest by the platform store. */
    val encryptionAvailable: Boolean

    /** Why encryption is unavailable, or the encryption initialisation failure. */
    val encryptionError: String?

    /** The SharedPreferences file the blob lives in (shared_prefs/<name>.xml). */
    val storeName: String

    private val prefs: SharedPreferences

    init {
        var resolvedPrefs: SharedPreferences
        var available = false
        var error: String? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val masterKey = MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                resolvedPrefs = EncryptedSharedPreferences.create(
                    context,
                    ENCRYPTED_FILE,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
                )
                available = true
            } catch (t: Throwable) {
                resolvedPrefs = context.getSharedPreferences(FALLBACK_FILE, Context.MODE_PRIVATE)
                error = t.javaClass.simpleName + ": " + (t.message ?: "no detail")
            }
        } else {
            resolvedPrefs = context.getSharedPreferences(FALLBACK_FILE, Context.MODE_PRIVATE)
            error = "API " + Build.VERSION.SDK_INT + " has no EncryptedSharedPreferences (API 23+)"
        }
        prefs = resolvedPrefs
        encryptionAvailable = available
        encryptionError = error
        storeName = if (available) ENCRYPTED_FILE else FALLBACK_FILE
    }

    override fun read(): StoredProfileBlob? {
        val version = prefs.getInt(KEY_PROBE_VERSION, -1)
        if (version < 0) return null
        val encoded = prefs.getString(KEY_FACTS, null) ?: return null
        return StoredProfileBlob(version, encoded.toByteArray(Charsets.UTF_8))
    }

    override fun write(blob: StoredProfileBlob) {
        prefs.edit()
            .putInt(KEY_PROBE_VERSION, blob.probeVersion)
            .putString(KEY_FACTS, String(blob.ciphertext, Charsets.UTF_8))
            .commit()
    }

    override fun erase() {
        prefs.edit().clear().commit()
    }

    private companion object {
        const val ENCRYPTED_FILE: String = "uhd_profile_encrypted"
        const val FALLBACK_FILE: String = "uhd_profile_fallback"
        const val KEY_PROBE_VERSION: String = "probe_version"
        const val KEY_FACTS: String = "facts"
    }
}
