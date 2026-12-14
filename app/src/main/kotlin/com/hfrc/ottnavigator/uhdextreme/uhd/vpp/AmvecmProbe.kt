package com.hfrc.ottnavigator.uhdextreme.uhd.vpp

import java.io.File
import java.io.IOException

/** Observation only. Driver versions disagree on units and even signed ranges. */
internal object AmvecmProbe {
    private val nodes = listOf("brightness1", "contrast1", "brightness2", "contrast2")

    fun read(): Map<String, String> = inspect { name ->
        File("/sys/class/amvecm", name).inputStream().use { input ->
            val bytes = ByteArray(64)
            val size = input.read(bytes)
            if (size in 1 until bytes.size) String(bytes, 0, size, Charsets.US_ASCII) else ""
        }
    }

    internal fun inspect(reader: (String) -> String): Map<String, String> = nodes.associateWith { name ->
        try {
            reader(name).trim().toIntOrNull()?.toString() ?: "INVALID"
        } catch (_: SecurityException) {
            "DENIED"
        } catch (_: IOException) {
            // ENOENT and EACCES can both surface as FileNotFoundException in an APK.
            "UNREADABLE"
        }
    }
}
