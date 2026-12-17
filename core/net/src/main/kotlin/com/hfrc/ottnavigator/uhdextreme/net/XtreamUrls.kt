package com.hfrc.ottnavigator.uhdextreme.net

/**
 * The playback/EPG URL builders, mirroring `app/port/server/src/Contract.php` byte for byte.
 *
 * PHP uses `rawurlencode` (RFC 3986: only `A-Z a-z 0-9 - _ . ~` stay literal, space becomes `%20`),
 * while `java.net.URLEncoder` writes `+` for space. [encode] therefore implements rawurlencode
 * itself so the client and the contract tests agree exactly.
 */
object XtreamUrls {

    /** Trim the base URL and reject an obviously unusable value before it reaches the network. */
    fun normaliseBase(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) throw IngestException.invalidBaseUrl("the panel base URL is empty")
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            throw IngestException.invalidBaseUrl("the panel base URL must start with http:// or https://")
        }
        if (trimmed.contains(' ')) throw IngestException.invalidBaseUrl("the panel base URL contains a space")
        return trimmed.trimEnd('/')
    }

    fun liveUrl(base: String, user: String, pass: String, id: Number, output: String = "ts"): String {
        val extension = if (output.equals("m3u8", ignoreCase = true)) "m3u8" else "ts"
        return normaliseBase(base) + "/live/" + encode(user) + "/" + encode(pass) + "/" +
            encode(id.toString()) + "." + extension
    }

    fun movieUrl(base: String, user: String, pass: String, id: Number, extension: String = "mkv"): String =
        normaliseBase(base) + "/movie/" + encode(user) + "/" + encode(pass) + "/" +
            encode(id.toString()) + "." + normaliseExtension(extension)

    fun seriesUrl(base: String, user: String, pass: String, id: Number, extension: String = "mp4"): String =
        normaliseBase(base) + "/series/" + encode(user) + "/" + encode(pass) + "/" +
            encode(id.toString()) + "." + normaliseExtension(extension)

    fun timeshiftUrl(
        base: String,
        user: String,
        pass: String,
        streamId: Number,
        start: String,
        durationMinutes: Int,
    ): String = normaliseBase(base) + "/streaming/timeshift.php?username=" + encode(user) +
        "&password=" + encode(pass) +
        "&stream=" + encode(streamId.toString()) +
        "&start=" + encode(start) +
        "&duration=" + maxOf(0, durationMinutes)

    fun xmltvUrl(base: String, user: String, pass: String): String =
        normaliseBase(base) + "/xmltv.php?username=" + encode(user) + "&password=" + encode(pass)

    fun playlistUrl(
        base: String,
        user: String,
        pass: String,
        type: String = "m3u_plus",
        output: String = "ts",
    ): String = normaliseBase(base) + "/get.php?username=" + encode(user) +
        "&password=" + encode(pass) + "&type=" + encode(type) + "&output=" + encode(output)

    fun playerApiUrl(base: String): String = normaliseBase(base) + "/player_api.php"

    fun panelApiUrl(base: String): String = normaliseBase(base) + "/panel_api.php"

    /** Optional t53 metadata/EPG sidecar; same query authentication as player_api. */
    fun metadataUrl(base: String, user: String, pass: String): String =
        normaliseBase(base) + "/metadata.php?username=" + encode(user) + "&password=" + encode(pass)

    /**
     * Convert the EPG listing start string the panel returns (`2026-12-10 06:00:00`) to the
     * timeshift `start` form the contract tests use (`2026-12-10:06-00`). An already-formatted
     * value is returned unchanged; an unparseable value is returned unchanged so the caller can
     * still build the documented URL without inventing a date.
     */
    fun timeshiftStart(epgStart: String): String {
        val trimmed = epgStart.trim()
        if (trimmed.isEmpty()) return trimmed
        if (trimmed.matches(Regex("^\\d{4}-\\d{2}-\\d{2}:\\d{2}-\\d{2}$"))) return trimmed
        val parts = trimmed.split(' ')
        if (parts.size == 2) {
            val date = parts[0]
            val time = parts[1].split(':')
            if (time.size >= 2 && date.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) {
                return date + ":" + time[0] + "-" + time[1]
            }
        }
        return trimmed
    }

    fun normaliseExtension(extension: String): String {
        val clean = extension.lowercase().filter { it.isLetterOrDigit() }
        return if (clean.isEmpty()) "mp4" else clean
    }

    /** PHP `rawurlencode` over the UTF-8 bytes of [value]. */
    fun encode(value: String): String {
        val out = StringBuilder()
        for (byte in value.toByteArray(Charsets.UTF_8)) {
            val unsigned = byte.toInt() and 0xFF
            val c = unsigned.toChar()
            if (c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '-' || c == '_' || c == '.' || c == '~') {
                out.append(c)
            } else {
                out.append('%')
                out.append(HEX[unsigned ushr 4])
                out.append(HEX[unsigned and 0x0F])
            }
        }
        return out.toString()
    }

    private val HEX: CharArray = "0123456789ABCDEF".toCharArray()
}
