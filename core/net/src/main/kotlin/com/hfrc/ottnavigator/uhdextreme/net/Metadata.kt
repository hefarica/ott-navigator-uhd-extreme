package com.hfrc.ottnavigator.uhdextreme.net

/**
 * Tolerant model for the optional `metadata.php` sidecar (t53).
 *
 * This is deliberately **not** a strict Xtream model: the sidecar is opt-in and may be absent,
 * disabled, unauthorized or ephemeral. Every field is optional, unknown fields are ignored, and a
 * wrong-typed or null field becomes null/zero instead of failing the whole document. The strict
 * Xtream contract remains in `Models.kt` and is untouched.
 */
data class MetadataDocument(
    val generatedAt: String?,
    val channels: Map<Int, MetadataChannel>,
    val stats: MetadataStats,
) {
    fun channel(streamId: Int): MetadataChannel? = channels[streamId]

    val hasChannels: Boolean
        get() = channels.isNotEmpty()

    companion object {
        val EMPTY: MetadataDocument = MetadataDocument(
            generatedAt = null,
            channels = emptyMap(),
            stats = MetadataStats(),
        )
    }
}

data class MetadataChannel(
    val epgId: String?,
    val logo: String?,
    val category: String?,
    val current: MetadataProgram?,
    val next: MetadataProgram?,
    val duplicateGroup: String?,
)

data class MetadataProgram(
    val title: String?,
    val start: String?,
    val end: String?,
    val description: String?,
    // Optional editorial fields. Their absence must not invalidate an existing programme.
    val artwork: String? = null,
    val homeTeam: String? = null,
    val awayTeam: String? = null,
    val homeBadge: String? = null,
    val awayBadge: String? = null,
)

data class MetadataStats(
    val streams: Int = 0,
    val mappedEpg: Int = 0,
    val withCurrent: Int = 0,
    val withNext: Int = 0,
    val duplicateGroups: Int = 0,
    val duplicateStreams: Int = 0,
    val xmltvChannels: Int = 0,
    val xmltvProgrammes: Int = 0,
)

/**
 * Parser for the sidecar JSON. Returns null when the body is not a usable metadata document
 * (malformed JSON, non-object root, or an `{"error": ...}` response), so callers can silently fall
 * back. It never throws and never logs the body.
 */
object MetadataParser {

    fun parse(text: String): MetadataDocument? {
        val root = try {
            Json.parse(text)
        } catch (t: Throwable) {
            return null
        }
        val objectRoot = root as? JsonValue.Obj ?: return null
        if (objectRoot.fields.containsKey("error")) return null
        val channelsValue = objectRoot.fields["channels"]
        val channels = parseChannels(channelsValue)
        val stats = parseStats(objectRoot.fields["stats"])
        return MetadataDocument(
            generatedAt = stringOrNull(objectRoot.fields["generated_at"]),
            channels = channels,
            stats = stats,
        )
    }

    private fun parseChannels(value: JsonValue?): Map<Int, MetadataChannel> {
        val obj = value as? JsonValue.Obj ?: return emptyMap()
        val result = LinkedHashMap<Int, MetadataChannel>()
        for ((key, channelValue) in obj.fields) {
            val streamId = key.toIntOrNull() ?: continue
            val channel = channelValue as? JsonValue.Obj ?: continue
            result[streamId] = MetadataChannel(
                epgId = stringOrNull(channel.fields["epg_id"]),
                logo = stringOrNull(channel.fields["logo"]),
                category = stringOrNull(channel.fields["category"]),
                current = parseProgram(channel.fields["current"]),
                next = parseProgram(channel.fields["next"]),
                duplicateGroup = stringOrNull(channel.fields["duplicate_group"]),
            )
        }
        return result
    }

    private fun parseProgram(value: JsonValue?): MetadataProgram? {
        val obj = value as? JsonValue.Obj ?: return null
        return MetadataProgram(
            title = stringOrNull(obj.fields["title"]),
            start = stringOrNull(obj.fields["start"]),
            end = stringOrNull(obj.fields["end"]),
            description = stringOrNull(obj.fields["description"]),
            artwork = stringOrNull(obj.fields["artwork"]) ?: stringOrNull(obj.fields["poster"]),
            homeTeam = stringOrNull(obj.fields["home_team"]),
            awayTeam = stringOrNull(obj.fields["away_team"]),
            homeBadge = stringOrNull(obj.fields["home_badge"]),
            awayBadge = stringOrNull(obj.fields["away_badge"]),
        )
    }

    private fun parseStats(value: JsonValue?): MetadataStats {
        val obj = value as? JsonValue.Obj ?: return MetadataStats()
        return MetadataStats(
            streams = intOrZero(obj.fields["streams"]),
            mappedEpg = intOrZero(obj.fields["mapped_epg"]),
            withCurrent = intOrZero(obj.fields["with_current"]),
            withNext = intOrZero(obj.fields["with_next"]),
            duplicateGroups = intOrZero(obj.fields["duplicate_groups"]),
            duplicateStreams = intOrZero(obj.fields["duplicate_streams"]),
            xmltvChannels = intOrZero(obj.fields["xmltv_channels"]),
            xmltvProgrammes = intOrZero(obj.fields["xmltv_programmes"]),
        )
    }

    private fun stringOrNull(value: JsonValue?): String? =
        (value as? JsonValue.Str)?.value

    private fun intOrZero(value: JsonValue?): Int {
        val raw = (value as? JsonValue.Num)?.raw ?: return 0
        return raw.toIntOrNull() ?: 0
    }
}
