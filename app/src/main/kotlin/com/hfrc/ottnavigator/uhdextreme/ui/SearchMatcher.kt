package com.hfrc.ottnavigator.uhdextreme.ui

import com.hfrc.ottnavigator.uhdextreme.net.EpgListing
import com.hfrc.ottnavigator.uhdextreme.net.XtreamLiveStream

/** One Search result; both variants resolve to a real stream id for playback. */
internal sealed class SearchResult {
    abstract val stream: XtreamLiveStream
    abstract val key: String
    abstract val label: String
    abstract val program: Boolean

    data class ChannelResult(
        override val stream: XtreamLiveStream,
        override val label: String,
    ) : SearchResult() {
        override val key: String = "c:" + stream.streamId
        override val program: Boolean = false
    }

    data class ProgramResult(
        override val stream: XtreamLiveStream,
        val listing: EpgListing,
        override val label: String,
    ) : SearchResult() {
        override val key: String = "p:" + listing.id + ":" + stream.streamId
        override val program: Boolean = true
    }
}

/**
 * Pure channel/program search over the already-loaded state. No network, no EPG fetch and no
 * inferred metadata: the number is [XtreamLiveStream.num], the program title is [EpgListing.title].
 */
internal object SearchMatcher {

    fun search(
        query: String,
        streams: List<XtreamLiveStream>,
        epgListings: List<EpgListing>,
        selectedStream: XtreamLiveStream?,
        showNumbers: Boolean,
    ): List<SearchResult> {
        val needle = query.trim()
        if (needle.isEmpty()) return emptyList()
        val channelResults = streams
            .distinctBy { it.streamId }
            .filter { it.name.contains(needle, ignoreCase = true) }
            .map { stream ->
                SearchResult.ChannelResult(
                    stream = stream,
                    label = ChannelRowFormatter.format(stream.name, stream.num, showNumbers),
                )
            }
        val programResults = epgListings
            .distinctBy { it.id.ifBlank { it.channelId + "|" + it.title + "|" + it.start } }
            .filter { it.title.contains(needle, ignoreCase = true) }
            .mapNotNull { listing ->
                val stream = streamForListing(listing, streams, selectedStream) ?: return@mapNotNull null
                SearchResult.ProgramResult(
                    stream = stream,
                    listing = listing,
                    label = ChannelRowFormatter.format(stream.name, stream.num, showNumbers) +
                        " · " + listing.title,
                )
            }
        return channelResults + programResults
    }

    /**
     * The EPG listing is joined to a stream only by its real channel/epg id. When the app loaded the
     * listings for the current selected stream, that selected stream is the exact owner; no other
     * channel is guessed.
     */
    private fun streamForListing(
        listing: EpgListing,
        streams: List<XtreamLiveStream>,
        selectedStream: XtreamLiveStream?,
    ): XtreamLiveStream? {
        val exact = streams.firstOrNull { stream ->
            stream.epgChannelId.isNotBlank() &&
                (stream.epgChannelId == listing.channelId || stream.epgChannelId == listing.epgId)
        }
        return exact ?: selectedStream
    }
}
