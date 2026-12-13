package com.hfrc.ottnavigator.uhdextreme.ingest

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.hfrc.ottnavigator.uhdextreme.net.ExternalPlaylistConfig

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

    private val catalogFile = android.util.AtomicFile(java.io.File(context.cacheDir, "live-catalog-v1.bin"))
    private val pageFile = android.util.AtomicFile(java.io.File(context.cacheDir, "live-first-v1.bin"))
    private val cacheKey = "catalog-key-v1"

    @Synchronized fun save(saved: SavedIngest) {
        if (load() == saved) return
        prefs.edit().remove(cacheKey).remove("guide-v2").remove("guide-key-v1").remove("guide-tag-v1").commit()
        catalogFile.delete()
        pageFile.delete()
        prefs.edit()
            .putString(KEY_BASE_URL, saved.baseUrl)
            .putString(KEY_USERNAME, saved.username)
            .putString(KEY_PASSWORD, saved.password)
            .commit()
    }

    @Synchronized fun clear() {
        catalogFile.delete()
        pageFile.delete()
        prefs.edit().clear().commit()
    }

    @Synchronized internal fun guideKey(account: SavedIngest): ByteArray? {
        if (!encryptionAvailable || load() != account) return null
        val old = prefs.getString("guide-key-v1",null)
        if (old != null) return android.util.Base64.decode(old,2)
        val key = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
        if (!prefs.edit().putString("guide-key-v1",android.util.Base64.encodeToString(key,2)).commit()) return null
        return key
    }
    @Synchronized internal fun validator(account: SavedIngest): String? =
        if (load() == account && encryptionAvailable) prefs.getString("guide-tag-v1",null) else null
    @Synchronized internal fun validateGuide(account: SavedIngest, tag: String?) {
        if (load() == account && encryptionAvailable) prefs.edit().putString("guide-tag-v1",tag).commit()
    }

    @Synchronized internal fun guide(account: SavedIngest): GuideBatch? {
        if (!encryptionAvailable || load() != account) return null
        val b64 = prefs.getString("guide-v2",null) ?: return null
        return runCatching { GuideBatch.decode(android.util.Base64.decode(b64,2),System.currentTimeMillis()/1000L) }.getOrNull()
    }
    internal fun writeGuide(account: SavedIngest, batch: GuideBatch) {
        if (!encryptionAvailable) return
        runCatching {
            val data = batch.encode()
            if (data.size <= 524288) synchronized(this) {
                if (account == load()) prefs.edit().putString("guide-v2",android.util.Base64.encodeToString(data,2)).commit()
            }
        }
    }

    // Run compression and encryption on the ingestion worker, never on the UI thread.
    internal fun cached(account: SavedIngest, page: (CatalogSnapshot) -> Unit): CatalogSnapshot? {
        if (!encryptionAvailable) return null
        return try {
            val key = synchronized(this) {
                if (load() != account || catalogFile.baseFile.length() !in 1L..12_582_912L) return null
                prefs.getString(cacheKey,null) ?: return null
            }
            val bytes = android.util.Base64.decode(key, android.util.Base64.NO_WRAP)
            val now = System.currentTimeMillis()
            val first = if (pageFile.baseFile.length() in 1L..1_048_576L) {
                runCatching { CatalogSnapshot.decode(pageFile.readFully(),bytes,now) }.getOrNull()
            } else null
            if (first != null) page(first)
            val full = CatalogSnapshot.decode(catalogFile.readFully(),bytes,now)
            if (first == null && full != null) {
                runCatching { writePage(account,full,bytes) }
            }
            full
        } catch (_: Exception) { null }
    }

    private fun writePage(account: SavedIngest, data: CatalogSnapshot, key: ByteArray) {
        val encoded = data.firstPage().encode(key)
        synchronized(this) {
            if (load() != account) return
            val stream = pageFile.startWrite()
            try {
                stream.write(encoded)
                pageFile.finishWrite(stream)
            } catch (_: Exception) { pageFile.failWrite(stream) }
        }
    }

    internal fun cache(account: SavedIngest, data: CatalogSnapshot) {
        if (!encryptionAvailable || data.streams.isEmpty()) return
        try {
            val key = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
            val encoded = data.encode(key)
            writePage(account,data,key)
            synchronized(this) {
                if (load() != account) return
                val stream = catalogFile.startWrite()
                try {
                    stream.write(encoded)
                    catalogFile.finishWrite(stream)
                    prefs.edit().putString(cacheKey,android.util.Base64.encodeToString(key,2)).commit()
                } catch (_: Exception) { catalogFile.failWrite(stream) }
            }
        } catch (_: Exception) { /* A cache miss must never interrupt live TV. */ }
    }

    /** Optional external JWT/HLS playlist. Headers stay in the encrypted store. */
    fun loadExternal(): ExternalPlaylistConfig? {
        val url = prefs.getString(KEY_EXTERNAL_URL, null)?.takeIf { it.isNotBlank() } ?: return null
        return ExternalPlaylistConfig(
            playlistUrl = url,
            headers = decodeHeaders(prefs.getString(KEY_EXTERNAL_HEADERS, null)),
            tokenEndpoint = prefs.getString(KEY_EXTERNAL_TOKEN_ENDPOINT, null)?.takeIf { it.isNotBlank() },
            tokenUserId = prefs.getString(KEY_EXTERNAL_TOKEN_USER, null)?.takeIf { it.isNotBlank() },
        )
    }

    fun saveExternal(config: ExternalPlaylistConfig) {
        prefs.edit()
            .putString(KEY_EXTERNAL_URL, config.playlistUrl)
            .putString(KEY_EXTERNAL_HEADERS, encodeHeaders(config.headers))
            .putString(KEY_EXTERNAL_TOKEN_ENDPOINT, config.tokenEndpoint.orEmpty())
            .putString(KEY_EXTERNAL_TOKEN_USER, config.tokenUserId.orEmpty())
            .commit()
    }

    private fun encodeHeaders(headers: Map<String, String>): String =
        headers.entries.joinToString("\n") { (name, value) -> name + ": " + value }

    private fun decodeHeaders(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (line in raw.lineSequence()) {
            val separator = line.indexOf(':')
            if (separator <= 0) continue
            val name = line.substring(0, separator).trim()
            val value = line.substring(separator + 1).trim()
            if (name.isNotEmpty()) result[name] = value
        }
        return result
    }

    private companion object {
        const val ENCRYPTED_FILE: String = "uhd_ingest_encrypted"
        const val FALLBACK_FILE: String = "uhd_ingest_fallback"
        const val KEY_BASE_URL: String = "base_url"
        const val KEY_USERNAME: String = "username"
        const val KEY_PASSWORD: String = "password"
        const val KEY_EXTERNAL_URL: String = "external_url"
        const val KEY_EXTERNAL_HEADERS: String = "external_headers"
        const val KEY_EXTERNAL_TOKEN_ENDPOINT: String = "external_token_endpoint"
        const val KEY_EXTERNAL_TOKEN_USER: String = "external_token_user"
    }
}
