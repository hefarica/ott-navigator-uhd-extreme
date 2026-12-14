package com.hfrc.ottnavigator.uhdextreme.player

/** The container / transport of the media an engine is asked to play. */
enum class StreamFormat {
    /** An HLS playlist: the LAN HLS fixture and the provider lists. */
    HLS,

    /** A single MPEG-TS stream: the LAN TS fixture. */
    MPEG_TS,

    /** CMAF / fragmented MP4 segments: the low-latency profiles. */
    CMAF_FMP4,

    /** Progressive MP4: VOD items. */
    PROGRESSIVE_MP4,

    /** Not known before the engine sniffs it; never an excuse to guess a format. */
    UNKNOWN,
}

/**
 * Descriptive metadata about one [MediaSpec].
 *
 * Everything here is optional and the engine must never require it to start: it is what the UI
 * and the QoE session read. Times are measurements from the source, never policy values.
 *
 * @property title what the guide calls this item, or null.
 * @property live whether the source is a live stream rather than a VOD item.
 * @property startPositionMs where playback should resume, or null to start at the beginning.
 * @property audioLanguage the preferred audio language tag, or null for the source default.
 * @property subtitleLanguage the preferred subtitle language tag, or null for subtitles off.
 */
data class ContentMeta(
    val title: String? = null,
    val live: Boolean = false,
    val startPositionMs: Long? = null,
    val audioLanguage: String? = null,
    val subtitleLanguage: String? = null,
    /** Provider metadata for diagnostics only. */
    val advertisedFps: Double? = null,
)

/**
 * One item to play.
 *
 * @property url the absolute source URL. A blank URL is refused here so a bad playlist entry
 *   fails at the API boundary instead of deep inside an engine.
 * @property format the container / transport, see [StreamFormat].
 * @property meta descriptive metadata; the engine never depends on it.
 */
data class MediaSpec(
    val url: String,
    val format: StreamFormat,
    val meta: ContentMeta = ContentMeta(),
) {
    init {
        require(url.isNotBlank()) { "a media url cannot be blank" }
    }
}
