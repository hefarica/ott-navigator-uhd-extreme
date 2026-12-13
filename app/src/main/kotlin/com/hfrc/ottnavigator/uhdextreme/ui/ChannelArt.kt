package com.hfrc.ottnavigator.uhdextreme.ui

import java.io.File
import java.net.URL
import java.security.MessageDigest

/** Provider artwork only. A missing or malformed sidecar URL cannot hide the
 * catalogue image. Disk keys never contain provider addresses or account data. */
internal object ChannelArt {
    const val MAX_BYTES = 1024 * 1024
    const val MAX_AGE = 12L*60*60*1000
    private const val BUDGET = 12L*1024*1024

    fun urls(base: String, sidecar: String?, catalog: String?): List<String> {
        fun normalise(value: String?): String? {
            val raw = value?.trim().orEmpty()
            if (raw.isEmpty() || raw.equals("null",true) || raw == "0" || raw.length > 4096 ||
                raw.any { it.isISOControl() }) return null
            return try {
                val path = raw.replace(" ","%20")
                val url = when {
                    path.startsWith("//") -> URL("https:$path")
                    path.startsWith("/") || !path.contains(':') -> URL(URL(base.trimEnd('/')+"/"),path)
                    else -> URL(path)
                }
                url.takeIf { it.protocol in setOf("https","http") && it.host.isNotBlank() && it.userInfo == null }
                    ?.toExternalForm()
            } catch (_: Exception) { null }
        }
        return listOfNotNull(normalise(sidecar),normalise(catalog)).distinct()
    }
    fun key(url: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8))
        val hex = "0123456789abcdef"
        return buildString {
            for (byte in bytes) {
                append(hex[(byte.toInt() ushr 4) and 15])
                append(hex[byte.toInt() and 15])
            }
        }
    }
    fun read(folder: File, url: String, now: Long): ByteArray? {
        val f = File(folder,key(url))
        if (!f.isFile || f.length() !in 1L..MAX_BYTES.toLong()) return null
        if (now-f.lastModified() !in 0 until MAX_AGE) return null
        return try { f.readBytes() } catch (_: Exception) { null }
    }
    @Synchronized fun store(folder: File, url: String, data: ByteArray) {
        if (data.isEmpty() || data.size > MAX_BYTES) return
        try {
            if (!folder.isDirectory && !folder.mkdirs()) return
            val file = File(folder,key(url))
            val tmp = File.createTempFile("art-",null,folder)
            try {
                tmp.writeBytes(data)
                if (!tmp.renameTo(file)) return
            } finally { tmp.delete() }
            val saved = folder.listFiles()?.filter { it.isFile } ?: return
            var total = saved.sumOf { it.length() }
            if (total > BUDGET || saved.size > 512) {
                var count = saved.size
                for (item in saved.sortedBy { it.lastModified() }) {
                    if (total <= BUDGET && count <= 512) break
                    val bytes = item.length()
                    if (item.delete()) { total -= bytes; count-- }
                }
            }
        } catch (_: Exception) { /* Cache failures cannot interrupt live video. */ }
    }
}
