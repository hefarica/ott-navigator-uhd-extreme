package com.hfrc.ottnavigator.uhdextreme.uhd.vpp

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.exoplayer.ForwardingRenderer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.RendererConfiguration
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.SampleStream

/**
 * Media3 1.8.1 decides whether to create a video graph in onEnabled. Submitting a
 * list later cannot create a missing sink. Map one video track to one renderer
 * in the same player, with the graph primed before asking for reselection.
 * The original automatic path stays separate. The clean slot never sees effects.
 */
internal enum class VideoSlot { AUTO, DIRECT, EDGE }

internal class VppVideoRoute(private val invalidate: () -> Unit) {
    @Volatile var requested = VideoSlot.AUTO
        private set
    @Volatile var enabled: VideoSlot? = null
        private set
    val edgeRequested get() = requested == VideoSlot.EDGE

    // Only the playback thread calls these methods.
    fun switch(next: VideoSlot) {
        if (requested == next) return
        requested = next
        invalidate()
    }

    fun enabled(slot: VideoSlot) { enabled = slot }
    fun disabled(slot: VideoSlot) { if (enabled == slot) enabled = null }
}

internal class VppVideoRenderer(
    renderer: Renderer,
    private val slot: VideoSlot,
    private val route: VppVideoRoute,
) : ForwardingRenderer(renderer) {
    private val original = renderer.capabilities
    private val mapped = object : RendererCapabilities by original {
        override fun supportsFormat(format: Format): Int {
            if (route.requested != slot) return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_TYPE)
            return original.supportsFormat(format)
        }
    }

    override fun getCapabilities(): RendererCapabilities = mapped

    private var output: Any? = null
    private var resolution: Any? = null
    private var attached = false
    private var automaticEffects = false

    override fun enable(
        configuration: RendererConfiguration, formats: Array<out Format>, stream: SampleStream,
        positionUs: Long, joining: Boolean, mayRenderStartOfStream: Boolean, startPositionUs: Long,
        offsetUs: Long, mediaPeriodId: MediaSource.MediaPeriodId,
    ) {
        attached = true
        super.handleMessage(Renderer.MSG_SET_VIDEO_OUTPUT, output)
        if (output != null && resolution != null) {
            super.handleMessage(Renderer.MSG_SET_VIDEO_OUTPUT_RESOLUTION, resolution)
        }
        super.enable(configuration, formats, stream, positionUs, joining, mayRenderStartOfStream,
            startPositionUs, offsetUs, mediaPeriodId)
        route.enabled(slot)
    }

    override fun disable() {
        super.disable()
        route.disabled(slot)
        attached = false
        super.handleMessage(Renderer.MSG_SET_VIDEO_OUTPUT, null)
    }

    // Media3 broadcasts messages to every video slot, including disabled ones.
    // A retained graph requires a non-null output before a resolution update.
    override fun handleMessage(messageType: Int, message: Any?) {
        when (messageType) {
            Renderer.MSG_SET_VIDEO_OUTPUT -> {
                output = message
                if (message == null) resolution = null
                if (!attached) return
            }
            Renderer.MSG_SET_VIDEO_OUTPUT_RESOLUTION -> {
                resolution = message
                if (!attached || output == null) return
            }
            Renderer.MSG_SET_VIDEO_EFFECTS -> {
                val effects = message as? List<*> ?: return
                val crystal = effects.firstOrNull() is EdgeAwareDenoise
                if (slot == VideoSlot.EDGE) {
                    if (crystal) {
                        super.handleMessage(messageType, effects)
                        route.switch(VideoSlot.EDGE)
                    } else if (route.edgeRequested) {
                        route.switch(VideoSlot.DIRECT)
                    }
                } else if (slot == VideoSlot.AUTO && !crystal) {
                    if (automaticEffects || effects.isNotEmpty()) super.handleMessage(messageType, effects)
                    automaticEffects = effects.isNotEmpty()
                }
                return
            }
        }
        super.handleMessage(messageType, message)
    }
}
