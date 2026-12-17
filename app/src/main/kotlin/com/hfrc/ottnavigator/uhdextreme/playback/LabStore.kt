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
    @Volatile var notice = "Preparando LAB"
    @Volatile var prefs: SharedPreferences? = null
        private set
    private lateinit var context: Context
    private lateinit var master: MasterKey
    @Volatile private var source = Lectura4.NAME
    @Volatile private var initialized = false
    @Volatile var native4 = "esperando verificación"
        private set
    fun refresh4() {
        if (!initialized) return
        worker.execute {
            if (!hasToma || source != Lectura4.NAME || Lectura4.active()) return@execute
            if (com.hfrc.ottnavigator.lab.Arranque.current()?.labActive != true) {
                native4 = "TOMA 3.0 de respaldo"
                return@execute
            }
            try {
                policy = Lectura4.read(context)
                TomaDna.changed(forcedProfile)
                notice = TomaDna.last
                native4 = "TOMA 3.1 verificada"
            } catch (_: Exception) {
                native4 = "El lector nativo rechazó LAB 4 · se conserva TOMA 3.0"
            }
        }
    }
    var hasToma=false
        private set
    private fun bundled(name: String):LabPolicy {
        require(name in setOf("lab-0.json","lab-1.json","lab-2.json",TomaDna.NAME))
        if(name==TomaDna.NAME)return TomaDna.bundled(context)
        return context.assets.open(name).use { TomaDna.classic(it.readBytes()) }
    }
    fun start(ctx: Context) {
        context = ctx.applicationContext
        ContourLab.load(context)
        ApeLocal.load(context)
        hasToma=context.assets.list("")?.contains("toma-backup.gz")==true
        // Public, unassembled Gradle shells lack the private product catalogs.
        if(!hasToma)source="lab-0.json"
        policy = bundled(if (source==Lectura4.NAME) TomaDna.NAME else source)
        notice = TomaDna.last
        worker.execute {
            if (Build.VERSION.SDK_INT >= 23) try {
                master = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
                val secure = EncryptedSharedPreferences.create(context,"lab-private",master,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
                prefs = secure
                val selected = secure.getString("source",source) ?: source
                forcedProfile = secure.getString("profile","AUTO") ?: "AUTO"
                policy = when {
                    selected == Lectura4.NAME -> policy
                    selected.startsWith("lab-") -> bundled(selected)
                    else -> encrypted(selected).openFileInput().use { TomaDna.apply(TomaDna.imported(it.readBytes())) }
                }
                source = selected
                PlaybackCoach.restore(secure)
            } catch (_: Exception) {
                policy=if(hasToma)TomaDna.fallback() else bundled("lab-0.json")
                source=if(hasToma)TomaDna.NAME else "lab-0.json"
                notice=TomaDna.last
            }
            initialized = true
            native4 = if (source==Lectura4.NAME) "esperando verificación" else "selección manual"
            refresh4()
            TomaDna.changed(forcedProfile)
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
        val checked = try { TomaDna.imported(bytes) } catch(t:Exception) {
            policy=if(hasToma)TomaDna.fallback() else bundled("lab-0.json")
            source=if(hasToma)TomaDna.NAME else "lab-0.json"
            secure.edit().putString("source",source).commit()
            TomaDna.changed(forcedProfile)
            notice="DNA_FALLBACK · "+(if(t is IllegalArgumentException)t.message?.take(42) else t.javaClass.simpleName)
            Log.w("UHDDNA",notice)
            return
        }
        val next = checked.first
        val slot = if (source == "a") "b" else "a"
        if (file(slot).exists()) check(file(slot).delete())
        encrypted(slot).openFileOutput().use { it.write(bytes) }
        check(encrypted(slot).openFileInput().use { it.readBytes().contentEquals(bytes) })
        check(secure.edit().putString("source",slot).commit())
        policy = TomaDna.apply(checked)
        source = slot
        native4 = "catálogo manual"
        TomaDna.changed(forcedProfile)
        notice = next.version + " · " + next.values + " valores leídos"
        Log.i("UHDLAB","importedBytes=" + bytes.size + " profiles=" + next.rules.size +
            " fields=" + next.values + " encryptedVerified=true")
    }
    fun choose(index: Int, profile: String) {
        require(index in -1..4 && (profile=="AUTO" || profile in LabPolicy.ids))
        if (index >= 0) {
            val name = if (index==4) Lectura4.NAME else "lab-$index.json"
            policy = if(index==4) Lectura4.read(context) else bundled(name)
            source = name
            native4 = if (index==4) "TOMA 3.1 verificada" else "selección manual"
        }
        prefs?.edit()?.putString("source",source)?.putString("profile",profile)?.commit()
        forcedProfile = profile
        TomaDna.changed(profile)
        notice = policy?.version.orEmpty() + " · " + forcedProfile
    }
}
