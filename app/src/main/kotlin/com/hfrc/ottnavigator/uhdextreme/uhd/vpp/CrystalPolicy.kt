package com.hfrc.ottnavigator.uhdextreme.uhd.vpp

import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresentationPath

/** Only the user can opt in. Never override tunnel selection or process an unknown transfer. */
internal object CrystalPolicy {
    fun bypass(
        signal: Signal, width: Int, height: Int, protectedContent: Boolean,
        route: UhdPresentationPath?, thermal: Int?, surfaceUhd: Boolean,
    ): String? = when {
        protectedContent -> "PROTECTED_CONTENT"
        signal != Signal.SDR -> "PROTECTED_" + signal
        width <= 0 || height <= 0 -> "FORMAT_N_D"
        width >= 3840 || height >= 2160 -> "UHD_SOURCE"
        route == null || route == UhdPresentationPath.TUNNEL -> "POLICY_BYPASS"
        !surfaceUhd -> "UHD_SURFACE_REQUIRED"
        thermal !in 0..1 -> "THERMAL_GUARD"
        else -> null
    }
}

/** Ten contiguous seconds of decoder throughput, never substituted for panel timing. */
internal class ChannelReference {
    companion object {
        // docs/vpp/referencia-4k.json. Surface timing is separate from decoder throughput.
        const val MODEL_ID = "UHD-20261214T031148Z"
        const val MODEL_HZ = 50
        const val MODEL_DROPS = 0L
    }

    data class Window(val fps: Double, val rate: Double, val drops: Long, val frameDeficit: Double) {
        val onPace get() = drops == MODEL_DROPS && kotlin.math.abs(frameDeficit) <= 2.0
    }
    var reference: Window? = null
        private set
    var latest: Window? = null
        private set
    private var ms = 0L
    private var frames = 0L
    private var drops = 0L
    private var source: String? = null
    private var nominal = 0f
    private var nativeUhd = true

    fun reset(clearReference: Boolean = false) {
        ms = 0
        frames = 0
        drops = 0
        latest = null
        source = null
        nativeUhd = true
        if (clearReference) reference = null
    }

    fun add(size: String?, fps: Float?, sample: CadenceSample, canSetReference: Boolean) {
        val rendered = sample.videoRendered
        val lost = sample.videoDropped
        if (size == null || fps == null || !fps.isFinite() || fps <= 0f || rendered == null ||
            lost == null || rendered < 0 || lost < 0 || sample.durationMs !in 750L..1500L
        ) {
            reset()
            return
        }
        if (size != source || nominal != fps) reset()
        source = size
        nominal = fps
        nativeUhd = nativeUhd && canSetReference
        ms += sample.durationMs
        frames += rendered
        drops += lost
        if (ms < 10_000L) return
        val observed = frames * 1000.0 / ms
        val window = Window(observed, observed / fps, drops, fps.toDouble() * ms / 1000 - frames)
        latest = window
        if (nativeUhd && reference == null && size == "3840x2160" &&
            fps == MODEL_HZ.toFloat() && window.onPace
        ) reference = window
        nativeUhd = true
        ms = 0
        frames = 0
        drops = 0
    }
}
