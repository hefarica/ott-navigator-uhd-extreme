package com.hfrc.ottnavigator.uhdextreme.playback

import androidx.media3.exoplayer.hls.playlist.DefaultHlsPlaylistParserFactory
import androidx.media3.exoplayer.hls.playlist.HlsMediaPlaylist
import androidx.media3.exoplayer.hls.playlist.HlsMultivariantPlaylist
import androidx.media3.exoplayer.hls.playlist.HlsPlaylist
import androidx.media3.exoplayer.hls.playlist.HlsPlaylistParserFactory
import androidx.media3.exoplayer.upstream.ParsingLoadable
import java.io.IOException

/** Never compare sequence numbers across renditions. Program time, when published,
 * also works after rotation of a signed URL. No address leaves memory.
 */
internal class PlaylistPoint(
    private val rendition: String?, private val sequence: Long, private val wallUs: Long?
) {
    fun newer(path: String?, lastSequence: Long, lastStartUs: Long?): Boolean {
        if (wallUs != null && lastStartUs != null) return lastStartUs > wallUs
        return path == null || path != rendition || lastSequence > sequence
    }
}

/** Only used on a newly opened live HLS source. Filter a repeated window before
 * handing its segments to Media3. Subsequent normal playlist polls may be identical.
 */
internal class FreshPlaylistFactory(private val previous: PlaylistPoint?) : HlsPlaylistParserFactory {
    private val stock = DefaultHlsPlaylistParserFactory()
    private val checked = java.util.concurrent.atomic.AtomicBoolean(false)
    override fun createPlaylistParser() = guard(stock.createPlaylistParser())
    override fun createPlaylistParser(master: HlsMultivariantPlaylist, prior: HlsMediaPlaylist?) =
        guard(stock.createPlaylistParser(master,prior))

    private fun guard(parser: ParsingLoadable.Parser<HlsPlaylist>) =
        ParsingLoadable.Parser<HlsPlaylist> { uri, input ->
            val list = parser.parse(uri,input)
            if (previous != null && list is HlsMediaPlaylist && !list.hasEndTag && !checked.get()) {
                val last = list.segments.lastOrNull() ?: throw IOException("empty live playlist")
                val stamp = if (list.hasProgramDateTime) list.startTimeUs + last.relativeStartTimeUs else null
                if (!previous.newer(list.baseUri?.substringBefore('?'),
                        list.mediaSequence + list.segments.lastIndex,stamp)) throw LiveBodyCut("old_playlist")
                checked.set(true)
            }
            list
        }
}
