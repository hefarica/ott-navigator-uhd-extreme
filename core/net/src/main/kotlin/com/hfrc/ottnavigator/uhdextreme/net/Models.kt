package com.hfrc.ottnavigator.uhdextreme.net

/**
 * The strict wire models of the Xtream contract.
 *
 * Field lists mirror `app/port/server/src/Contract.php` and the t24 contract tests. Types are the
 * Xtream wire types, not convenient ones: `exp_date`, `max_connections`, `active_cons`,
 * `created_at`, `added`, `port`, `https_port`, `rtmp_port` and the EPG timestamps are strings;
 * `parent_id`, `auth`, `num`, `stream_id`, `tv_archive`, `tv_archive_duration` and `timestamp_now`
 * are integers; `process` is a boolean. `requireExactKeys` rejects a missing or unexpected key.
 */
data class XtreamCredentials(
    val baseUrl: String,
    val username: String,
    val password: String,
) {
    init {
        if (baseUrl.isBlank()) throw IngestException.invalidBaseUrl("the panel base URL is empty")
        if (!baseUrl.startsWith("http://") && !baseUrl.startsWith("https://")) {
            throw IngestException.invalidBaseUrl("the panel base URL must start with http:// or https://")
        }
        if (username.isBlank()) throw IngestException.auth()
    }
}

data class XtreamUserInfo(
    val username: String,
    val password: String,
    val message: String,
    val auth: Int,
    val status: String,
    val expDate: String,
    val isTrial: String,
    val activeCons: String,
    val createdAt: String,
    val maxConnections: String,
    val allowedOutputFormats: List<String>,
) {
    companion object {
        val FIELDS: Set<String> = setOf(
            "username", "password", "message", "auth", "status", "exp_date", "is_trial",
            "active_cons", "created_at", "max_connections", "allowed_output_formats",
        )

        fun parse(value: JsonValue, path: String = "user_info"): XtreamUserInfo {
            val obj = value as? JsonValue.Obj ?: throw IngestException.wrongType(path, "an object")
            obj.requireExactKeys(path, FIELDS)
            val formats = obj.array(path, "allowed_output_formats").items.mapIndexed { index, item ->
                (item as? JsonValue.Str)?.value
                    ?: throw IngestException.wrongType(path + ".allowed_output_formats[" + index + "]", "a string")
            }
            return XtreamUserInfo(
                username = obj.string(path, "username"),
                password = obj.string(path, "password"),
                message = obj.string(path, "message"),
                auth = obj.int(path, "auth"),
                status = obj.string(path, "status"),
                expDate = obj.string(path, "exp_date"),
                isTrial = obj.string(path, "is_trial"),
                activeCons = obj.string(path, "active_cons"),
                createdAt = obj.string(path, "created_at"),
                maxConnections = obj.string(path, "max_connections"),
                allowedOutputFormats = formats,
            )
        }
    }
}

data class XtreamServerInfo(
    val url: String,
    val port: String,
    val httpsPort: String,
    val rtmpPort: String,
    val serverProtocol: String,
    val timezone: String,
    val timestampNow: Long,
    val timeNow: String,
    val process: Boolean,
) {
    companion object {
        val FIELDS: Set<String> = setOf(
            "url", "port", "https_port", "rtmp_port", "server_protocol", "timezone",
            "timestamp_now", "time_now", "process",
        )

        fun parse(value: JsonValue, path: String = "server_info"): XtreamServerInfo {
            val obj = value as? JsonValue.Obj ?: throw IngestException.wrongType(path, "an object")
            obj.requireExactKeys(path, FIELDS)
            return XtreamServerInfo(
                url = obj.string(path, "url"),
                port = obj.string(path, "port"),
                httpsPort = obj.string(path, "https_port"),
                rtmpPort = obj.string(path, "rtmp_port"),
                serverProtocol = obj.string(path, "server_protocol"),
                timezone = obj.string(path, "timezone"),
                timestampNow = obj.long(path, "timestamp_now"),
                timeNow = obj.string(path, "time_now"),
                process = obj.bool(path, "process"),
            )
        }
    }
}

data class XtreamAccount(
    val userInfo: XtreamUserInfo,
    val serverInfo: XtreamServerInfo,
)

data class XtreamCategory(
    val categoryId: String,
    val categoryName: String,
    val parentId: Int,
) {
    companion object {
        val FIELDS: Set<String> = setOf("category_id", "category_name", "parent_id")

        fun parse(value: JsonValue, path: String): XtreamCategory {
            val obj = value as? JsonValue.Obj ?: throw IngestException.wrongType(path, "an object")
            obj.requireExactKeys(path, FIELDS)
            return XtreamCategory(
                categoryId = obj.string(path, "category_id"),
                categoryName = obj.string(path, "category_name"),
                parentId = obj.int(path, "parent_id"),
            )
        }
    }
}

data class XtreamLiveStream(
    val num: Int,
    val name: String,
    val streamType: String,
    val streamId: Int,
    val streamIcon: String,
    val epgChannelId: String,
    val added: String,
    val categoryId: String,
    val customSid: String,
    val tvArchive: Int,
    val directSource: String,
    val tvArchiveDuration: Int,
    /**
     * Real panels observed in G3 return the full list of category ids for a channel. The synthetic
     * t24 fixture does not carry the field; an absent value means "same as [categoryId]".
     */
    val categoryIds: List<String> = emptyList(),
    /** Real panels observed in G3 add an integer `is_adult`; the fixture does not. */
    val isAdult: Int = 0,
    /** Optional catalog hint; not a decoder rate or a display-mode command. */
    val advertisedFps: Double? = null,
) {
    val hasCatchUp: Boolean get() = tvArchive == 1 && tvArchiveDuration > 0

    companion object {
        /** The 12 fields both the synthetic fixture and the real panel carry. */
        val FIELDS: Set<String> = setOf(
            "num", "name", "stream_type", "stream_id", "stream_icon", "epg_channel_id",
            "added", "category_id", "custom_sid", "tv_archive", "direct_source",
            "tv_archive_duration",
        )

        private val fpsKeys = listOf("fps", "frame_rate", "framerate", "frameRate", "avg_frame_rate", "r_frame_rate")
        private val containers = listOf("video", "video_info", "stream_info", "info", "metadata")
        val OPTIONAL_FIELDS: Set<String> = setOf("category_ids", "is_adult") + fpsKeys + containers
        private val ratePattern = Regex("[0-9]{1,7}([.,][0-9]{1,8})?(/[0-9]{1,7})?")

        internal fun fpsHint(obj: JsonValue.Obj): Double? {
            val known = mutableListOf<Double>()
            fun collect(row: JsonValue.Obj, depth: Int) {
                fpsKeys.mapNotNullTo(known) { parseFrameRateHint(row.fields[it]) }
                if (depth < 2) containers.forEach { key ->
                    (row.fields[key] as? JsonValue.Obj)?.let { collect(it, depth + 1) }
                }
            }
            collect(obj, 0)
            val rate = known.firstOrNull() ?: return null
            return rate.takeIf { known.all { v -> kotlin.math.abs(v - rate) < 0.005 } }
        }

        internal fun parseFrameRateHint(value: JsonValue?): Double? {
            val token = when (value) {
                is JsonValue.Num -> value.raw
                is JsonValue.Str -> value.value.trim()
                else -> return null
            }
            if (token.length > 32 || !ratePattern.matches(token)) return null
            val terms = token.replace(',', '.').split('/')
            val fps = when (terms.size) {
                1 -> terms[0].toDoubleOrNull()
                2 -> (terms[0].toDoubleOrNull() ?: return null) / (terms[1].toDoubleOrNull() ?: return null)
                else -> null
            }
            return fps?.takeIf { it.isFinite() && it in 10.0..240.0 }
        }

        fun parse(value: JsonValue, path: String): XtreamLiveStream {
            val obj = value as? JsonValue.Obj ?: throw IngestException.wrongType(path, "an object")
            obj.requireKeys(path, FIELDS, OPTIONAL_FIELDS)
            val categoryIdsValue = obj.fields["category_ids"]
            val categoryIds = when (categoryIdsValue) {
                null, is JsonValue.Null -> emptyList()
                is JsonValue.Arr -> categoryIdsValue.items.mapIndexed { index, item ->
                    // Real panels may send integers or numeric strings here; both are valid
                    // category identifiers. Anything else is still rejected.
                    when (item) {
                        is JsonValue.Str -> item.value
                        is JsonValue.Num -> item.raw
                        else -> throw IngestException.wrongType(
                            path + ".category_ids[" + index + "]",
                            "a string or integer",
                        )
                    }
                }
                else -> throw IngestException.wrongType(path + ".category_ids", "an array, null or absent")
            }
            val isAdult = if (obj.fields.containsKey("is_adult")) obj.int(path, "is_adult") else 0
            return XtreamLiveStream(
                num = obj.int(path, "num"),
                name = obj.string(path, "name"),
                streamType = obj.string(path, "stream_type"),
                streamId = obj.int(path, "stream_id"),
                streamIcon = obj.string(path, "stream_icon"),
                epgChannelId = obj.stringOrNull(path, "epg_channel_id") ?: "",
                added = obj.string(path, "added"),
                categoryId = obj.stringOrNull(path, "category_id") ?: "",
                customSid = obj.stringOrNull(path, "custom_sid") ?: "",
                tvArchive = obj.int(path, "tv_archive"),
                directSource = obj.string(path, "direct_source"),
                tvArchiveDuration = obj.intOrNumericString(path, "tv_archive_duration"),
                categoryIds = categoryIds,
                isAdult = isAdult,
                advertisedFps = fpsHint(obj),
            )
        }
    }
}

/**
 * One EPG listing. `title` and `description` are the base64-decoded strings Xtream returns;
 * [start]/[end] stay the raw panel strings and [startTimestamp]/[stopTimestamp] the raw epoch
 * strings, so no timezone is invented.
 */
data class EpgListing(
    val id: String,
    val epgId: String,
    val title: String,
    val lang: String,
    val start: String,
    val end: String,
    val description: String,
    val channelId: String,
    val startTimestamp: String,
    val stopTimestamp: String,
) {
    companion object {
        val FIELDS: Set<String> = setOf(
            "id", "epg_id", "title", "lang", "start", "end", "description", "channel_id",
            "start_timestamp", "stop_timestamp",
        )

        fun parse(value: JsonValue, path: String): EpgListing {
            val obj = value as? JsonValue.Obj ?: throw IngestException.wrongType(path, "an object")
            obj.requireExactKeys(path, FIELDS)
            val rawTitle = obj.string(path, "title")
            val rawDescription = obj.string(path, "description")
            return EpgListing(
                id = obj.string(path, "id"),
                epgId = obj.string(path, "epg_id"),
                title = decodeBase64(rawTitle, path + ".title"),
                lang = obj.string(path, "lang"),
                start = obj.string(path, "start"),
                end = obj.string(path, "end"),
                description = decodeBase64(rawDescription, path + ".description"),
                channelId = obj.string(path, "channel_id"),
                startTimestamp = obj.string(path, "start_timestamp"),
                stopTimestamp = obj.string(path, "stop_timestamp"),
            )
        }

        private fun decodeBase64(raw: String, path: String): String {
            val bytes = try {
                Base64Codec.decode(raw)
            } catch (e: IngestException) {
                throw IngestException.base64(path)
            }
            return String(bytes, Charsets.UTF_8)
        }
    }
}

data class EpgList(val listings: List<EpgListing>) {
    companion object {
        val FIELDS: Set<String> = setOf("epg_listings")

        fun parse(value: JsonValue, path: String = "epg"): EpgList {
            val obj = value as? JsonValue.Obj ?: throw IngestException.wrongType(path, "an object")
            obj.requireExactKeys(path, FIELDS)
            val listings = obj.array(path, "epg_listings").objects(path + ".epg_listings")
                .mapIndexed { index, item -> EpgListing.parse(item, path + ".epg_listings[" + index + "]") }
            return EpgList(listings)
        }
    }
}

/** One M3U entry; [attributes] keeps the `#EXTINF` attributes verbatim. */
data class M3uEntry(
    val name: String,
    val url: String,
    val attributes: Map<String, String>,
)

data class M3uPlaylist(val entries: List<M3uEntry>)

/** One XMLTV channel. */
data class XmltvChannel(
    val id: String,
    val displayName: String,
    val iconUrl: String?,
)

/** One XMLTV programme; the raw start/stop strings and parsed epoch seconds are kept apart. */
data class XmltvProgramme(
    val channelId: String,
    val startRaw: String,
    val stopRaw: String,
    val startEpochSeconds: Long?,
    val stopEpochSeconds: Long?,
    val title: String,
    val description: String,
)

data class XmltvDocument(
    val channels: List<XmltvChannel>,
    val programmes: List<XmltvProgramme>,
)
