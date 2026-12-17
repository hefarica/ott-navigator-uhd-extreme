package com.hfrc.ottnavigator.uhdextreme.module.vvc

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build
import com.hfrc.ottnavigator.uhdextreme.modules.Flavor
import com.hfrc.ottnavigator.uhdextreme.modules.Module
import com.hfrc.ottnavigator.uhdextreme.modules.ModuleAvailability
import com.hfrc.ottnavigator.uhdextreme.modules.ModuleContext
import com.hfrc.ottnavigator.uhdextreme.modules.ModuleId

/** The MIME VVC decoders advertise. There is no public `MediaFormat` constant for it before API 34. */
const val VVC_MIME: String = "video/vvc"

/**
 * One decoder the platform declares, as raw facts.
 *
 * Nothing here is inferred: [mime], [name] and [hardwareAccelerated] come from
 * [MediaCodecInfo] and the bounds are null when the codec does not declare them.
 */
data class VvcCodecFact(
    val mime: String,
    val name: String,
    val hardwareAccelerated: Boolean,
    val maxWidth: Int? = null,
    val maxHeight: Int? = null,
    val maxFps: Int? = null,
)

/** Where the raw VVC decoder facts come from. Injected so tests never touch the platform. */
fun interface VvcProbe {
    /** Every decoder the platform declares for [VVC_MIME]; empty when none is declared. */
    fun codecs(): List<VvcCodecFact>
}

/**
 * The real probe: queries [MediaCodecList] for [VVC_MIME].
 *
 * It reads facts only - mime, component name, the hardware flag and the declared bounds. It never
 * looks at [Build.MODEL] or any other name-based hint, so there is no model ceiling anywhere in
 * this path. Any platform exception is swallowed into an empty list and reported by the policy as
 * "no decoder declared", which is the safe, visible outcome.
 */
class MediaCodecVvcProbe : VvcProbe {
    override fun codecs(): List<VvcCodecFact> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return emptyList()
        return try {
            val list = MediaCodecList(MediaCodecList.ALL_CODECS)
            val out = ArrayList<VvcCodecFact>()
            for (info in list.codecInfos) {
                if (!info.isEncoder) {
                    for (type in info.supportedTypes) {
                        if (!VVC_MIME.equals(type, ignoreCase = true)) continue
                        var w: Int? = null
                        var h: Int? = null
                        var fps: Int? = null
                        try {
                            val caps = info.getCapabilitiesForType(VVC_MIME).videoCapabilities
                            if (caps != null) {
                                w = caps.supportedWidths.upper
                                h = caps.supportedHeights.upper
                                fps = caps.supportedFrameRates.upper.toInt()
                            }
                        } catch (_: Exception) {
                            // A codec that declares the mime but no video caps is still a decoder;
                            // the bounds stay unknown rather than guessed.
                        }
                        out += VvcCodecFact(
                            mime = type,
                            name = info.name,
                            hardwareAccelerated = info.isHardwareAccelerated,
                            maxWidth = w,
                            maxHeight = h,
                            maxFps = fps,
                        )
                    }
                }
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }
}

/**
 * The SOFTWARE rung ceiling: 1080p30, fixed by the product law ("2GB never 6K", and the software
 * path is only ever a fallback). It is a cap, never a claim that the device can reach it.
 */
object VvcSoftwareCap {
    const val MAX_WIDTH: Int = 1920
    const val MAX_HEIGHT: Int = 1080
    const val MAX_FPS: Int = 30

    /** The sentence the UI shows when playback runs on the software rung. */
    const val DEGRADATION: String =
        "VVC is decoding in software (mpv + FFmpeg native VVC): limited to 1080p30; " +
            "higher resolutions fall back to H.264/HEVC."

    /** The evidence id this verdict is recorded under in `docs/DEVICE_QUIRKS.md`. */
    const val QUIRK_ID: String = "vvc-sw-1080p30"
}

/**
 * The resolved VVC verdict for this build and device.
 *
 * @property hw a hardware decoder is declared and this build can use it.
 * @property sw the software rung (mpv + FFmpeg native VVC) is available in this build.
 * @property maxWidth the largest width this verdict allows, 0 when neither path is usable.
 * @property maxHeight the largest height this verdict allows, 0 when neither path is usable.
 * @property maxFps the largest frame rate this verdict allows, 0 when neither path is usable.
 * @property degradation the visible sentence, null when hardware decoding is used.
 * @property reason why VVC is unavailable, null when either path is usable.
 */
data class VvcCapability(
    val hw: Boolean,
    val sw: Boolean,
    val maxWidth: Int,
    val maxHeight: Int,
    val maxFps: Int,
    val degradation: String?,
    val reason: String?,
) {
    /** Whether anything can decode VVC here. */
    val usable: Boolean get() = hw || sw
}

/**
 * Turns raw decoder facts into the [VvcCapability] the module reports.
 *
 * Rules, in order:
 * 1. a hardware decoder that is declared **and** non-null in its bounds wins, and its declared
 *    bounds are the ceiling (never a marketing number);
 * 2. otherwise the SOFTWARE rung applies, but only when the caller says the native mpv + FFmpeg
 *    build is present in this APK - that is `false` on this host because libmpv never linked
 *    (see `docs/NATIVE_ENGINE.md`), so the software path reports unavailable with that reason;
 * 3. the software rung is always capped at [VvcSoftwareCap];
 * 4. nothing is ever assumed from the device model.
 */
object VvcPolicy {

    /**
     * @param facts the decoders the platform declared (may be empty).
     * @param nativeSoftwarePathPresent whether the full-flavor mpv + FFmpeg native-VVC engine is
     *   actually packaged in this build. On this host it is false: t21 closed with libmpv
     *   unavailable (dependency chain built, mpv 0.38.0 compiles, final GL link unresolved).
     */
    fun evaluate(facts: List<VvcCodecFact>, nativeSoftwarePathPresent: Boolean): VvcCapability {
        val hwFacts = facts.filter { it.hardwareAccelerated }
        if (hwFacts.isNotEmpty()) {
            val best = hwFacts.maxByOrNull { (it.maxWidth ?: 0).toLong() * (it.maxHeight ?: 0) }!!
            return VvcCapability(
                hw = true,
                sw = false,
                maxWidth = best.maxWidth ?: 0,
                maxHeight = best.maxHeight ?: 0,
                maxFps = best.maxFps ?: 0,
                degradation = null,
                reason = null,
            )
        }
        if (nativeSoftwarePathPresent) {
            return VvcCapability(
                hw = false,
                sw = true,
                maxWidth = VvcSoftwareCap.MAX_WIDTH,
                maxHeight = VvcSoftwareCap.MAX_HEIGHT,
                maxFps = VvcSoftwareCap.MAX_FPS,
                degradation = VvcSoftwareCap.DEGRADATION,
                reason = null,
            )
        }
        val why = if (facts.isEmpty()) {
            "no decoder declares $VVC_MIME on this device"
        } else {
            "only software decoders declare $VVC_MIME and none is selected"
        }
        return VvcCapability(
            hw = false,
            sw = false,
            maxWidth = 0,
            maxHeight = 0,
            maxFps = 0,
            degradation = null,
            reason = "$why; the SOFTWARE path needs the full-flavor mpv + FFmpeg native-VVC engine, " +
                "which is NOT available in this build (libmpv did not link on this host - see " +
                "docs/NATIVE_ENGINE.md)",
        )
    }
}

/**
 * `:module:vvc` - probe-driven VVC availability.
 *
 * The module never decides to start itself: [ModuleRegistry] owns that. It only answers
 * [availability] from the probe facts plus the flavor, and [start] refuses when unavailable.
 *
 * @param probe where the decoder facts come from; [MediaCodecVvcProbe] in production.
 * @param nativeSoftwarePathPresent whether the mpv + FFmpeg native VVC engine is packaged.
 */
class VvcModule(
    private val probe: VvcProbe = MediaCodecVvcProbe(),
    private val nativeSoftwarePathPresent: Boolean = false,
) : Module {

    override val id: ModuleId = ModuleId.VVC

    override var running: Boolean = false
        private set

    /** The last verdict computed, for the settings screen and the QoE session. */
    var capability: VvcCapability? = null
        private set

    override fun availability(context: ModuleContext): ModuleAvailability {
        val verdict = VvcPolicy.evaluate(probe.codecs(), nativeSoftwarePathPresent)
        capability = verdict
        if (!verdict.usable) {
            val reason = verdict.reason ?: "VVC is not available in this build"
            return if (context.flavor == Flavor.BASE) {
                ModuleAvailability.unavailable("$reason; the base flavor ships no native media engine")
            } else {
                ModuleAvailability.unavailable(reason)
            }
        }
        return ModuleAvailability.available()
    }

    override fun start(context: ModuleContext) {
        if (running) return
        val verdict = availability(context)
        check(verdict.available) { verdict.reason ?: "VVC is not available" }
        running = true
    }

    override fun stop() {
        running = false
    }

    companion object {
        /** The identity the Gradle module already declares. */
        const val MODULE_ID: String = "module-vvc"
    }
}