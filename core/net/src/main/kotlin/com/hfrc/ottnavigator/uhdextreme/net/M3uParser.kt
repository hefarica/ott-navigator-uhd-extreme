package com.hfrc.ottnavigator.uhdextreme.net

/**
 * A strict parser for the M3U/M3U8 playlists `get.php` returns.
 *
 * The header must be `#EXTM3U`; every URL line needs a preceding `#EXTINF`; an `#EXTINF` without
 * a URL is an error. `#EXTGRP`, `#EXTVLCOPT` and other comment lines are ignored (they carry no
 * data this slice renders). Attribute values and display names are HTML-unescaped because the PHP
 * `PlaylistBuilder` escapes them.
 */
object M3uParser {

    private val ATTRIBUTE_PATTERN = Regex("([A-Za-z0-9_-]+)=\"([^\"]*)\"")

    /**
     * Parse an M3U/M3U8 channel list.
     *
     * Unknown `#...` directives (`#EXTVLCOPT`, `#EXT-X-APE-*`, HLS/DASH tags) are ignored: they
     * belong to VLC/APE or to a stream manifest, not to this channel-list model. Relative URLs are
     * resolved against [baseUrl] when supplied. [maxChars] bounds the 16.7 MB playlists the app
     * accepts without allowing an unbounded body to reach the parser.
     */
    fun parse(
        text: String,
        baseUrl: String? = null,
        maxChars: Int = MAX_PLAYLIST_CHARS,
    ): M3uPlaylist {
        if (text.length > maxChars) {
            throw IngestException.playlist("playlist exceeds " + maxChars + " characters")
        }
        val cleaned = text.removePrefix("\uFEFF")
        val lines = cleaned.split('\n').map { it.trimEnd('\r').trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty() || !lines[0].startsWith("#EXTM3U")) {
            throw IngestException.playlist("missing #EXTM3U header")
        }
        val entries = ArrayList<M3uEntry>()
        var pendingName: String? = null
        var pendingAttributes: Map<String, String> = emptyMap()
        var lineNumber = 1
        for (line in lines.drop(1)) {
            lineNumber++
            when {
                line.startsWith("#EXTINF:") -> {
                    if (pendingName != null) {
                        throw IngestException.playlist("#EXTINF without a URL before line " + lineNumber)
                    }
                    val parsed = parseExtInf(line, lineNumber)
                    pendingName = parsed.first
                    pendingAttributes = parsed.second
                }
                line.startsWith("#") -> Unit
                else -> {
                    val name = pendingName
                        ?: throw IngestException.playlist("URL without #EXTINF at line " + lineNumber)
                    entries += M3uEntry(
                        name = name,
                        url = resolveUrl(line, baseUrl),
                        attributes = pendingAttributes,
                    )
                    pendingName = null
                    pendingAttributes = emptyMap()
                }
            }
        }
        if (pendingName != null) throw IngestException.playlist("#EXTINF without a URL at end of playlist")
        return M3uPlaylist(entries)
    }

    private fun resolveUrl(url: String, baseUrl: String?): String {
        if (baseUrl.isNullOrBlank() || url.contains("://")) return url
        return try {
            java.net.URI(baseUrl).resolve(url).toString()
        } catch (t: Throwable) {
            url
        }
    }

    private fun parseExtInf(line: String, lineNumber: Int): Pair<String, Map<String, String>> {
        val payload = line.removePrefix("#EXTINF:")
        val separator = findSeparator(payload)
        if (separator < 0) throw IngestException.playlist("#EXTINF without ',' at line " + lineNumber)
        val attributePart = payload.substring(0, separator)
        val displayName = unescape(payload.substring(separator + 1).trim())
        if (displayName.isEmpty()) throw IngestException.playlist("empty channel name at line " + lineNumber)
        val attributes = LinkedHashMap<String, String>()
        for (match in ATTRIBUTE_PATTERN.findAll(attributePart)) {
            attributes[match.groupValues[1]] = unescape(match.groupValues[2])
        }
        return displayName to attributes
    }

    /** First comma outside double quotes separates the attributes from the display name. */
    private fun findSeparator(payload: String): Int {
        var inQuotes = false
        var escaped = false
        for (index in payload.indices) {
            val c = payload[index]
            if (escaped) {
                escaped = false
                continue
            }
            when {
                c == '\\' -> escaped = true
                c == '"' -> inQuotes = !inQuotes
                c == ',' && !inQuotes -> return index
            }
        }
        return -1
    }

    private fun unescape(value: String): String {
        if (!value.contains('&')) return value
        val out = StringBuilder(value.length)
        var index = 0
        while (index < value.length) {
            val c = value[index]
            if (c != '&') {
                out.append(c)
                index++
                continue
            }
            val end = value.indexOf(';', index + 1)
            if (end < 0) {
                out.append(c)
                index++
                continue
            }
            when (val entity = value.substring(index + 1, end)) {
                "amp" -> out.append('&')
                "lt" -> out.append('<')
                "gt" -> out.append('>')
                "quot" -> out.append('"')
                "apos", "#39" -> out.append('\'')
                else -> {
                    if (entity.startsWith("#x") || entity.startsWith("#X")) {
                        val code = entity.substring(2).toIntOrNull(16)
                        if (code != null) out.appendCodePoint(code) else out.append('&').append(entity).append(';')
                    } else if (entity.startsWith("#")) {
                        val code = entity.substring(1).toIntOrNull()
                        if (code != null) out.appendCodePoint(code) else out.append('&').append(entity).append(';')
                    } else {
                        out.append('&').append(entity).append(';')
                    }
                }
            }
            index = end + 1
        }
        return out.toString()
    }

    /** The 16.7 MB playlist fits comfortably; anything larger is rejected explicitly. */
    const val MAX_PLAYLIST_CHARS: Int = 32 * 1024 * 1024
}
