package com.hfrc.ottnavigator.uhdextreme.module.ll

/**
 * One HLS media segment, exactly what the playlist declared.
 *
 * @property durationSeconds the `#EXTINF` duration.
 * @property uri the segment URI as written in the playlist.
 */
data class HlsSegment(
    val durationSeconds: Double,
    val uri: String,
)

/**
 * The live-relevant subset of an HLS media playlist.
 *
 * @property version the `#EXT-X-VERSION`, or null.
 * @property targetDurationSeconds the `#EXT-X-TARGETDURATION`, or null.
 * @property mediaSequence the `#EXT-X-MEDIA-SEQUENCE`, or null when the playlist omits it.
 * @property playlistType the `#EXT-X-PLAYLIST-TYPE` (EVENT / VOD), or null.
 * @property mapUri the `#EXT-X-MAP` URI (the CMAF/fMP4 init segment), or null for TS playlists.
 * @property segments the declared segments, in playlist order.
 * @property endList whether the playlist declared `#EXT-X-ENDLIST` (a finished, non-live list).
 * @property partCount how many `#EXT-X-PART` lines the playlist carried (zero for the
 *   short-segment approximation fixtures; a non-zero count is LL-HLS partial data this module
 *   does not model yet).
 */
data class HlsPlaylist(
    val version: Int?,
    val targetDurationSeconds: Int?,
    val mediaSequence: Long?,
    val playlistType: String?,
    val mapUri: String?,
    val segments: List<HlsSegment>,
    val endList: Boolean,
    val partCount: Int,
) {
    /** The declared window length in seconds. */
    val windowSeconds: Double
        get() = segments.sumOf { it.durationSeconds }

    /** Whether the playlist is a finished VOD/EVENT list (and therefore not live). */
    val isFinished: Boolean
        get() = endList

    /** Whether the playlist carries LL-HLS partial segments. */
    val usesPartialSegments: Boolean
        get() = partCount > 0
}

/**
 * A minimal, dependency-free HLS media-playlist parser.
 *
 * It reads exactly what the live policy needs (target duration, media sequence, segment
 * durations, the fMP4 map and the end list) and ignores everything else; unknown tags are kept
 * out of the way rather than guessed. It never throws on malformed input: missing fields simply
 * stay null, and [LatencyCalculator] turns that into an explicit unknown.
 */
object HlsPlaylistParser {
    private val MAP_URI = Regex("URI=\"([^\"]+)\"")

    /** Parse [text]; never throws. */
    fun parse(text: String): HlsPlaylist {
        var version: Int? = null
        var targetDuration: Int? = null
        var mediaSequence: Long? = null
        var playlistType: String? = null
        var mapUri: String? = null
        var endList = false
        var parts = 0
        val segments = mutableListOf<HlsSegment>()
        var pendingDuration: Double? = null

        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXT-X-VERSION:") -> version = line.substringAfter(':').trim().toIntOrNull()
                line.startsWith("#EXT-X-TARGETDURATION:") ->
                    targetDuration = line.substringAfter(':').trim().toIntOrNull()
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:") ->
                    mediaSequence = line.substringAfter(':').trim().toLongOrNull()
                line.startsWith("#EXT-X-PLAYLIST-TYPE:") ->
                    playlistType = line.substringAfter(':').trim().ifEmpty { null }
                line.startsWith("#EXT-X-MAP:") ->
                    mapUri = MAP_URI.find(line)?.groupValues?.getOrNull(1)
                line == "#EXT-X-ENDLIST" -> endList = true
                line.startsWith("#EXT-X-PART:") -> parts++
                line.startsWith("#EXTINF:") ->
                    pendingDuration = line.substringAfter(':').substringBefore(',').trim().toDoubleOrNull()
                line.startsWith("#") -> Unit
                else -> {
                    val duration = pendingDuration
                    if (duration != null) {
                        segments += HlsSegment(duration, line)
                        pendingDuration = null
                    }
                }
            }
        }
        return HlsPlaylist(
            version = version,
            targetDurationSeconds = targetDuration,
            mediaSequence = mediaSequence,
            playlistType = playlistType,
            mapUri = mapUri,
            segments = segments,
            endList = endList,
            partCount = parts,
        )
    }
}
