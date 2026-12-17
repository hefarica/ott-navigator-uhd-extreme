package com.hfrc.ottnavigator.uhdextreme.playback.net

import java.io.IOException

/** Only a single byte interval is requested. RFC 9110 sections 14.2, 14.4 and 15.3.7. */
internal object HttpRange {
    private val syntax = Regex("""bytes\s+(\d+)-(\d+)/(\d+|\*)""",RegexOption.IGNORE_CASE)
    fun request(position: Long, length: Long, open: Boolean): String? {
        if (position < 0 || length < -1 || length == 0L ||
            length > 0 && length - 1 > Long.MAX_VALUE - position) throw IOException("Invalid media range")
        if (!open && position == 0L && length < 0) return null
        val end = if (length > 0) (position + (length - 1)).toString() else ""
        return "bytes=$position-$end"
    }

    fun matches(headers: Map<String,List<String>>, position: Long, requested: Long, length: Long): Boolean {
        fun field(k: String) = headers.entries.filter { it.key.equals(k,true) }.flatMap { it.value }
        if (field("Content-Encoding").any { !it.trim().equals("identity",true) } ||
            field("Content-Type").any { it.contains("multipart/byteranges",true) }) return false
        val match = syntax.matchEntire(field("Content-Range").singleOrNull()?.trim() ?: return false) ?: return false
        val start = match.groupValues[1].toLongOrNull() ?: return false
        val end = match.groupValues[2].toLongOrNull() ?: return false
        val total = match.groupValues[3]
        if (start != position || end < start || end - start == Long.MAX_VALUE) return false
        if (total != "*" && (total.toLongOrNull() ?: return false) <= end) return false
        val size = end - start + 1L
        return (requested < 0L || size <= requested) && (length < 0L || size == length)
    }
}
