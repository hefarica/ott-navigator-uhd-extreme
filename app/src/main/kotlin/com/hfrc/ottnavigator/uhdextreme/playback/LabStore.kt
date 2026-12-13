package com.hfrc.ottnavigator.uhdextreme.playback

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import androidx.security.crypto.EncryptedFile
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.io.File
import java.io.InputStream
import java.util.concurrent.Executors

/** App-private, fail closed. No parsing or key-store operations on the player thread. */
internal object LabStore {
    val worker = Executors.newSingleThreadExecutor { Thread(it,"uhd-lab") }
    @Volatile var policy: LabPolicy? = null
        private set
    @Volatile var forcedProfile = "AUTO"
        private set
    @Volatile var current = "P4"
    @Volatile var guide = "EPG · actualización en segundo plano cada 2 h"
    @Volatile var network = "Red · en espera de señal en directo"
    @Volatile var notice = "Preparando LAB"
    @Volatile var prefs: SharedPreferences? = null
        private set
    private lateinit var context: Context
    private lateinit var master: MasterKey
    private var source = "lab-1.json"
    private fun bundled(name: String) = context.assets.open(name).use { LabPolicy.parse(it.readBytes()) }
    fun start(ctx: Context) {
        context = ctx.applicationContext
        worker.execute {
            policy = runCatching { bundled("lab-1.json") }.getOrNull()
            if (Build.VERSION.SDK_INT >= 23) try {
                master = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
                val secure = EncryptedSharedPreferences.create(context,"lab-private",master,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
                prefs = secure
                val selected = secure.getString("source",source) ?: source
                forcedProfile = secure.getString("profile","AUTO") ?: "AUTO"
                policy = if (selected.startsWith("lab-")) bundled(selected)
                    else encrypted(selected).openFileInput().use { LabPolicy.parse(it.readBytes()) }
                source = selected
                PlaybackCoach.restore(secure)
            } catch (_: Exception) {
                notice = "LAB local de respaldo"
            }
            val active = policy
            notice = if (active == null) "LAB no disponible" else active.version + " · 12 perfiles"
            Log.i("UHDLAB","loaded=" + (active != null) + " profiles=" + active?.rules?.size + " fields=" + active?.values)
        }
    }
    private fun file(slot: String) = File(context.noBackupFilesDir, "profile-" + slot + ".bin")
    private fun encrypted(slot: String) = EncryptedFile.Builder(context,file(slot),master,
        EncryptedFile.FileEncryptionScheme.AES256_GCM_HKDF_4KB).build()
    fun importProfile(input: InputStream) {
        val secure = checkNotNull(prefs)
        val bytes = input.use {
            val data = java.io.ByteArrayOutputStream()
            val block = ByteArray(16384)
            while (true) {
                val n = it.read(block)
                if (n < 0) break
                require(data.size()+n <= 4_194_304)
                data.write(block,0,n)
            }
            data.toByteArray()
        }
        val next = LabPolicy.parse(bytes)
        val slot = if (source == "a") "b" else "a"
        if (file(slot).exists()) check(file(slot).delete())
        encrypted(slot).openFileOutput().use { it.write(bytes) }
        check(encrypted(slot).openFileInput().use { it.readBytes().contentEquals(bytes) })
        check(secure.edit().putString("source",slot).commit())
        policy = next
        source = slot
        notice = next.version + " · " + next.values + " valores leídos"
        Log.i("UHDLAB","importedBytes=" + bytes.size + " profiles=" + next.rules.size +
            " fields=" + next.values + " encryptedVerified=true")
    }
    fun choose(index: Int, profile: String) {
        require(index in -1..2 && (profile=="AUTO" || profile in LabPolicy.ids))
        if (index >= 0) {
            val name = "lab-$index.json"
            policy = bundled(name)
            source = name
        }
        prefs?.edit()?.putString("source",source)?.putString("profile",profile)?.commit()
        forcedProfile = profile
        notice = policy?.version.orEmpty() + " · " + forcedProfile
    }
}
