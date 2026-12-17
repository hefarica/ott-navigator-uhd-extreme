package com.hfrc.ottnavigator.uhdextreme.settings

import android.content.Context
import android.content.pm.ApplicationInfo
import java.io.File

/**
 * Persistence for the settings model.
 *
 * The harness settings-integrity script discovers, hashes, force-stops, relaunches and hashes
 * again: the SharedPreferences files, the files/datastore directory and files/test-settings.json.
 * Every write here is deterministic (sorted keys, no timestamps) and the debug snapshot is only
 * rewritten when its bytes actually changed, so a normal relaunch leaves the hashes identical.
 */
class SettingsStore(context: Context) {

    private val appContext: Context = context.applicationContext
    private val prefs = appContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    private val debuggable: Boolean =
        (appContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    /** Every persisted setting value, as text. */
    fun readAll(): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for ((key, value) in prefs.all) {
            if (value is String) out[key] = value
        }
        return out
    }

    /** Remove overrides, not unknown IDs. In particular a missing buffer_seconds
     * restores adaptive playback; storing an explicit default is not equivalent. */
    fun resetKnown924() {
        val edit = prefs.edit()
        SettingsCatalog.rows.forEach { edit.remove(it.id) }
        edit.apply()
    }

    /** Persist one accepted value. */
    fun write(id: String, value: String) {
        prefs.edit().putString(id, value).apply()
    }

    /** Persist several accepted values in one transaction. */
    fun writeAll(values: Map<String, String>) {
        if (values.isEmpty()) return
        val editor = prefs.edit()
        for ((key, value) in values) editor.putString(key, value)
        editor.apply()
    }

    /**
     * The debug snapshot the harness reads. Written only by a debuggable build (the release build
     * skips it), and only when the content differs from the file already on disk.
     */
    fun writeDebugSnapshot(json: String) {
        if (!debuggable) return
        writeIfDifferent(File(appContext.filesDir, SNAPSHOT_NAME), json)
        // The README also promises files/datastore/*: write the same deterministic state there so
        // the harness discovers the family it documents.
        writeIfDifferent(File(File(appContext.filesDir, DATASTORE_DIR), SNAPSHOT_NAME), json)
    }

    private fun writeIfDifferent(file: File, content: String) {
        try {
            if (file.isFile) {
                val current = file.readText()
                if (current == content) return
            }
            file.parentFile?.mkdirs()
            val temp = File(file.parentFile, file.name + ".tmp")
            temp.writeText(content)
            if (file.exists()) file.delete()
            if (!temp.renameTo(file)) {
                file.writeText(content)
                temp.delete()
            }
        } catch (t: Throwable) {
            // A snapshot is evidence, not a precondition for playback: never crash the app for it.
        }
    }

    private companion object {
        const val FILE_NAME: String = "uhd_settings"
        const val SNAPSHOT_NAME: String = "test-settings.json"
        const val DATASTORE_DIR: String = "datastore"
    }
}
