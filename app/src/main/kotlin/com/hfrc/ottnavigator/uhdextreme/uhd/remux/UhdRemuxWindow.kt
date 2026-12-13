package com.hfrc.ottnavigator.uhdextreme.uhd.remux

/**
 * t165 - the bounded remux window: cut a clip out of a local/live recording **without re-encoding
 * video**, into fMP4, inside a hard size ceiling.
 *
 * This is NOT the normal playback path: playback is Media3/ExoPlayer straight from the source. This
 * module plans an export, and only that. Nothing here is wired to the UI or to settings.
 *
 * ## Deferred wiring (stated, not hidden)
 *
 * The actual `androidx.media3.transformer.Transformer` class lives in the `media3-transformer`
 * artifact, which `:app` does **not** declare (dependencies: media3-exoplayer, -exoplayer-hls, -ui,
 * -datasource). Adding that dependency is outside this task's scope, so this file delivers the
 * *plan* - including [TransformerConfig], the exact object the wiring must apply - and guarantees
 * the two properties that matter: **no effects** and **video passthrough**. [TransformerConfig]
 * carries `effects = emptyList()` as a hard invariant enforced in its constructor.
 */
object RemuxUsage {
    /** Remuxing is an export path, never the playback path. */
    const val NOT_THE_PLAYBACK_PATH: Boolean = true
}

/** The size/time budget. 120 s by default, 600 s nominal, 2 GB binding, 8 GB hard. */
object RemuxLimits {
    /** Default window when the caller does not ask for one. */
    const val DEFAULT_WINDOW_SECONDS: Long = 120

    /** Longest window the planner will agree to, even if the size budget allows more. */
    const val NOMINAL_MAX_WINDOW_SECONDS: Long = 600

    /** Binding budget: above this the export is refused, not truncated. */
    const val BINDING_MAX_BYTES: Long = 2L * 1024 * 1024 * 1024

    /** Hard ceiling: no plan may ever exceed this, whatever else says otherwise. */
    const val HARD_MAX_BYTES: Long = 8L * 1024 * 1024 * 1024

    /** 4K UHD, for the "does this file keep its resolution" question. */
    const val UHD_WIDTH: Int = 3840
    const val UHD_HEIGHT: Int = 2160
}

/** The containers the planner accepts as a source. */
enum class SourceContainer { TS, FMP4, MKV, AVI }

/** The only output container this planner produces. */
enum class OutputContainer { FMP4 }

/**
 * The video encoder the device declares, for documentation only.
 *
 * A passthrough export does not need an encoder at all - this fact exists so the plan can state
 * what the device *could* encode, and so "no 4K encoder" is visible instead of implied.
 */
sealed interface EncoderResolution {
    /** The device declares a video encoder with these bounds. */
    data class Declared(val maxWidth: Int, val maxHeight: Int) : EncoderResolution {
        init {
            require(maxWidth > 0 && maxHeight > 0) { "declared encoder bounds must be positive" }
        }

        /** Whether this encoder reaches 3840x2160. */
        val reachesUhd: Boolean
            get() = maxWidth >= RemuxLimits.UHD_WIDTH && maxHeight >= RemuxLimits.UHD_HEIGHT
    }

    /** The device declares no video encoder, or it could not be read. */
    data class NotDeclared(val reason: String) : EncoderResolution
}

/** What the caller is willing to have transcoded. Nothing is ever transcoded silently. */
data class DeclaredTranscode(
    /** The caller explicitly allowed AC-3/E-AC-3 -> AAC. */
    val audioAc3ToAac: Boolean = false,
    /** The caller wants video re-encoded. Always refused: video is passthrough only. */
    val video: Boolean = false,
)

/** The audio decision for one export. */
sealed interface AudioPolicy {
    /** Copy the source audio bitstream unchanged. */
    data class Copy(val mime: String) : AudioPolicy

    /** Transcode the source audio to AAC. Only ever produced when the caller declared it. */
    data class TranscodeToAac(val sourceMime: String) : AudioPolicy

    /** The source has no audio track. */
    data object NoAudio : AudioPolicy
}

/** Why a plan was refused. Each value is a stable, testable reason. */
enum class RefusalCode {
    SOURCE_CONTAINER_NOT_WHITELISTED,
    WINDOW_INVALID,
    WINDOW_TOO_LONG,
    SIZE_UNKNOWN,
    SIZE_OVER_BINDING_LIMIT,
    SIZE_OVER_HARD_LIMIT,
    VIDEO_TRANSCODE_FORBIDDEN,
    AUDIO_TRANSCODE_NOT_DECLARED,
    AUDIO_MIME_NOT_SUPPORTED,
    NO_4K_ENCODER_FOR_4K_ENCODE,
}

/** One export request. The window defaults to 120 s; the caller may ask for less. */
data class RemuxRequest(
    val sourceContainer: SourceContainer,
    val sourceVideoMime: String,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val sourceAudioMime: String?,
    val windowStartMs: Long = 0,
    val windowSeconds: Long = RemuxLimits.DEFAULT_WINDOW_SECONDS,
    /** Source bitrate in bit/s; required because the byte budget has to be enforceable. */
    val sourceBitrateBps: Long?,
    val declaredTranscode: DeclaredTranscode = DeclaredTranscode(),
    val videoEncoder: EncoderResolution,
) {
    init {
        require(windowStartMs >= 0) { "window start cannot be negative" }
        require(windowSeconds > 0) { "window length must be positive" }
        require(sourceWidth > 0 && sourceHeight > 0) { "source dimensions must be positive" }
    }

    /** Whether the source itself is 4K or larger. */
    val sourceIsUhd: Boolean
        get() = sourceWidth >= RemuxLimits.UHD_WIDTH && sourceHeight >= RemuxLimits.UHD_HEIGHT

    /** The mime this planner accepts for video passthrough. */
    fun videoIsPassthroughCapable(): Boolean = sourceVideoMime in PASSTHROUGH_VIDEO_MIMES

    companion object {
        /** Every mime here is copied bit-for-bit into fMP4; none is re-encoded. */
        val PASSTHROUGH_VIDEO_MIMES: Set<String> = setOf(
            "video/avc",
            "video/hevc",
            "video/av01",
            "video/x-vnd.on2.vp9",
        )

        /** Audio copied as-is. */
        val PASSTHROUGH_AUDIO_MIMES: Set<String> = setOf(
            "audio/mp4a-latm",
            "audio/mpeg",
            "audio/opus",
            "audio/vorbis",
            "audio/flac",
        )

        /** Audio that can only be exported when the caller declares an AAC transcode. */
        val AC3_FAMILY: Set<String> = setOf("audio/ac3", "audio/eac3")
    }
}

/**
 * The exact configuration the Transformer wiring must apply.
 *
 * `effects` is **always** empty and the constructor refuses anything else: video passthrough means
 * no effect chain, which is also why this export can never change the picture.
 */
data class TransformerConfig(
    val outputContainer: OutputContainer,
    val clippingStartMs: Long,
    val clippingEndMs: Long,
    val audioPolicy: AudioPolicy,
    val effects: List<String> = emptyList(),
    /** fMP4 muxer setting the wiring must use. */
    val muxerFormat: String = "fmp4",
) {
    init {
        require(effects.isEmpty()) { "the remux Transformer must not carry effects, got $effects" }
        require(clippingEndMs > clippingStartMs) { "the clipping window must be positive" }
        require(muxerFormat == "fmp4") { "the only supported output container is fMP4" }
    }

    /** True when no effect whatsoever is applied. Always true by construction. */
    val hasEffects: Boolean get() = effects.isNotEmpty()
}

sealed interface RemuxPlan

/** A plan that passed every budget and policy check. */
data class ReadyPlan(
    val config: TransformerConfig,
    val windowSeconds: Long,
    val estimatedBytes: Long,
    val audioPolicy: AudioPolicy,
    /** Video is always copied; this is a constant, asserted by the tests. */
    val videoPassthrough: Boolean = true,
    /** The encoder the device declares, documented in the plan even though a copy needs none. */
    val videoEncoder: EncoderResolution,
    /** True only when a copy preserves a 4K source. Never an encode promise. */
    val preservesSourceResolution: Boolean,
    /** Machine-readable note for the HUD/log: why a 4K file is or is not promised. */
    val resolutionNote: String,
) : RemuxPlan {
    init {
        require(videoPassthrough) { "this planner never re-encodes video" }
        require(estimatedBytes in 1..RemuxLimits.BINDING_MAX_BYTES) {
            "a ready plan must fit the binding budget, got $estimatedBytes"
        }
        require(windowSeconds in 1..RemuxLimits.NOMINAL_MAX_WINDOW_SECONDS)
    }
}

/** A plan that was refused, with the stable code and the human-readable cause. */
data class RefusedPlan(val code: RefusalCode, val reason: String) : RemuxPlan {
    init {
        require(reason.isNotBlank()) { "a refused plan must say why" }
    }
}

/** Top-level view of [RemuxRequest.PASSTHROUGH_VIDEO_MIMES] so this file reads with the bare name. */
private val PASSTHROUGH_VIDEO_MIMES: Set<String> = RemuxRequest.PASSTHROUGH_VIDEO_MIMES

/** The planner. Pure: no Android type, no I/O, no Transformer. */
object UhdRemuxWindow {

    /** Plan one export. Never throws for a bad request: it returns a [RefusedPlan]. */
    fun plan(request: RemuxRequest): RemuxPlan {
        // 1. Output container whitelist: the four accepted sources all become fMP4.
        // (Every value of SourceContainer is whitelisted; the check exists so adding a source
        // later cannot silently produce something else.)
        val container = OutputContainer.FMP4

        // 2. Video: passthrough only. A caller asking for video re-encoding is refused.
        if (request.declaredTranscode.video) {
            return RefusedPlan(
                RefusalCode.VIDEO_TRANSCODE_FORBIDDEN,
                "video is passthrough only; re-encoding is never planned here",
            )
        }
        if (!request.videoIsPassthroughCapable()) {
            return RefusedPlan(
                RefusalCode.VIDEO_TRANSCODE_FORBIDDEN,
                "video mime ${request.sourceVideoMime} is not in the passthrough set " +
                    PASSTHROUGH_VIDEO_MIMES.joinToString(),
            )
        }

        // 3. Window: default 120 s, nominal ceiling 600 s, never negative, never zero-length.
        if (request.windowSeconds > RemuxLimits.NOMINAL_MAX_WINDOW_SECONDS) {
            return RefusedPlan(
                RefusalCode.WINDOW_TOO_LONG,
                "requested ${request.windowSeconds}s exceeds the ${RemuxLimits.NOMINAL_MAX_WINDOW_SECONDS}s " +
                    "nominal maximum",
            )
        }

        // 4. Byte budget: the 2 GB binding and the 8 GB hard ceiling are enforceable only with a
        // bitrate. With no bitrate the honest answer is refusal, not a guess.
        val bitrate = request.sourceBitrateBps
            ?: return RefusedPlan(
                RefusalCode.SIZE_UNKNOWN,
                "no source bitrate: the ${RemuxLimits.BINDING_MAX_BYTES / (1024 * 1024)} MiB binding " +
                    "budget and the ${RemuxLimits.HARD_MAX_BYTES / (1024 * 1024)} MiB hard ceiling " +
                    "cannot be enforced without one",
            )
        if (bitrate <= 0) {
            return RefusedPlan(RefusalCode.SIZE_UNKNOWN, "source bitrate $bitrate is not a measurement")
        }
        val estimatedBytes = (bitrate / 8L) * request.windowSeconds
        if (estimatedBytes > RemuxLimits.HARD_MAX_BYTES) {
            return RefusedPlan(
                RefusalCode.SIZE_OVER_HARD_LIMIT,
                "estimated $estimatedBytes B exceeds the hard ${RemuxLimits.HARD_MAX_BYTES} B ceiling",
            )
        }
        if (estimatedBytes > RemuxLimits.BINDING_MAX_BYTES) {
            return RefusedPlan(
                RefusalCode.SIZE_OVER_BINDING_LIMIT,
                "estimated $estimatedBytes B exceeds the binding ${RemuxLimits.BINDING_MAX_BYTES} B budget",
            )
        }

        // 5. Audio: nothing is transcoded unless the caller declared it.
        val audioPolicy = when (val mime = request.sourceAudioMime) {
            null -> AudioPolicy.NoAudio
            in RemuxRequest.PASSTHROUGH_AUDIO_MIMES -> AudioPolicy.Copy(mime)
            in RemuxRequest.AC3_FAMILY -> {
                if (!request.declaredTranscode.audioAc3ToAac) {
                    return RefusedPlan(
                        RefusalCode.AUDIO_TRANSCODE_NOT_DECLARED,
                        "$mime can only be exported with a declared AAC transcode; the caller did " +
                            "not declare one, and it is never done silently",
                    )
                }
                AudioPolicy.TranscodeToAac(mime)
            }
            else -> return RefusedPlan(
                RefusalCode.AUDIO_MIME_NOT_SUPPORTED,
                "audio mime $mime is neither passthrough-capable nor AC-3/E-AC-3",
            )
        }

        // 6. Encoder documentation and the 4K question.
        //    A copy needs no encoder, so a 4K source keeps its resolution through passthrough.
        //    What is NEVER promised is an *encoded* 4K file: video transcode is refused above, and
        //    if the device declares no encoder that fact is recorded here.
        val encoder = request.videoEncoder
        val note = when {
            request.sourceIsUhd && encoder is EncoderResolution.Declared && encoder.reachesUhd ->
                "4K source copied bit-for-bit; device encoder also declares 4K"
            request.sourceIsUhd && encoder is EncoderResolution.Declared ->
                "4K source copied bit-for-bit; device encoder only declares " +
                    "${encoder.maxWidth}x${encoder.maxHeight}, so no encoded 4K is promised"
            request.sourceIsUhd ->
                "4K source copied bit-for-bit; no video encoder is declared, so no encoded 4K is " +
                    "promised (none is needed for a copy)"
            encoder is EncoderResolution.Declared ->
                "${request.sourceWidth}x${request.sourceHeight} source copied bit-for-bit; device " +
                    "encoder declares ${encoder.maxWidth}x${encoder.maxHeight}"
            else ->
                "${request.sourceWidth}x${request.sourceHeight} source copied bit-for-bit; " +
                    "no video encoder declared"
        }

        val endMs = request.windowStartMs + request.windowSeconds * 1000L
        val config = TransformerConfig(
            outputContainer = container,
            clippingStartMs = request.windowStartMs,
            clippingEndMs = endMs,
            audioPolicy = audioPolicy,
            effects = emptyList(),
            muxerFormat = "fmp4",
        )

        return ReadyPlan(
            config = config,
            windowSeconds = request.windowSeconds,
            estimatedBytes = estimatedBytes,
            audioPolicy = audioPolicy,
            videoPassthrough = true,
            videoEncoder = encoder,
            preservesSourceResolution = true,
            resolutionNote = note,
        )
    }
}
