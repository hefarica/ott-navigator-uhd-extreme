package com.hfrc.ottnavigator.uhdextreme.playback

import androidx.media3.exoplayer.ForwardingRenderer
import androidx.media3.exoplayer.Renderer

/** Created by ProbeRenderersFactory for Media3 text renderers only.
 * No callback to the UI, waiting or allocation on the playback thread. */
internal class CaptionRenderer924(renderer: Renderer) : ForwardingRenderer(renderer) {
    @Volatile var delayMs: Int = 0
        set(value) { field = CaptionTiming924.delayMs(value) }

    override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
        super.render(CaptionTiming924.textPositionUs(positionUs,delayMs), elapsedRealtimeUs)
    }

    override fun getDurationToProgressUs(positionUs: Long, elapsedRealtimeUs: Long): Long =
        super.getDurationToProgressUs(CaptionTiming924.textPositionUs(positionUs,delayMs), elapsedRealtimeUs)
}
