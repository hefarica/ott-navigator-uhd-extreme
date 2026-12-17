package com.hfrc.ottnavigator.uhdextreme.net

/**
 * Presentation-only helpers for the optional metadata sidecar.
 *
 * These functions never remove channels from the ingestion model: they only decide which rows the
 * Live/EPG screen paints. Playback continues to look streams up by `streamId` in the untouched
 * `streams` list.
 */
object MetadataPresentation {

    /**
     * @param streams the strict Xtream list, in panel order.
     * @param channels the sidecar map keyed by stream id.
     * @param hideDuplicates when true, only the first stream of each non-null `duplicate_group` is
     *   shown; streams without a group are always shown.
     */
    fun visibleStreams(
        streams: List<XtreamLiveStream>,
        channels: Map<Int, MetadataChannel>,
        hideDuplicates: Boolean,
    ): List<XtreamLiveStream> {
        if (!hideDuplicates) return streams
        val seenGroups = HashSet<String>()
        return streams.filter { stream ->
            val group = channels[stream.streamId]?.duplicateGroup
            if (group.isNullOrBlank()) {
                true
            } else {
                seenGroups.add(group)
            }
        }
    }

    /** Number of rows hidden by [visibleStreams] for the current toggle state. */
    fun hiddenCount(
        streams: List<XtreamLiveStream>,
        channels: Map<Int, MetadataChannel>,
        hideDuplicates: Boolean,
    ): Int = streams.size - visibleStreams(streams, channels, hideDuplicates).size
}
