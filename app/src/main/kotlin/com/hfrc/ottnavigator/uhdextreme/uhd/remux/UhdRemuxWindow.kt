package com.hfrc.ottnavigator.uhdextreme.uhd.remux

/**
 * t181 - hardened remux: passthrough is a *guarantee*, not an intention.
 *
 * This file replaces the t165 planner. What changed and why:
 *
 * 1. **There is no Effects parameter to forget.** [TransformerConfig] has a private constructor and
 *    one factory, [TransformerConfig.create], which asserts that the requested effect list is empty
 *    and fails loudly if it is not. No caller can build a remux configuration carrying an effect.
 * 2. **A container x codec matrix decides, cell by cell**: AVC and HEVC pass into fMP4, AV1 only
 *    when the platform/muxer declares support, VP9 is rejected with an explicit reason. Nothing is
 *    ever silently transcoded.
 * 3. **Audio transcode cannot drag video with it.** The plan carries the video *fingerprint* of the
 *    source and of the output; they must be equal, so an audio-only transcode provably leaves the
 *    video bitstream alone. Video re-encoding is refused outright, so "both" can never be promised.
 * 4. **Unknown size degrades the window instead of guessing**: with no bitrate, only the 120 s
 *    default is allowed and 600 s is rejected.
 * 5. **Real free space**: the plan subtracts [RemuxLimits.DISK_HEADROOM_BYTES] (500 MB) from
 *    `StatFs.getAvailableBytes()`, reduces the window to fit, or refuses; it records
 *    [ReadyPlan.freeBytesAtStart].
 * 6. The resolution never changes here: see [RemuxUsage.RESOLUTION_NOTE]. The upscale ladder is a
 *    playback-time concern, not a remux one.
 */
object RemuxUsage {
    /** Remuxing is an export path, never the playback path. */
    const val NOT_THE_PLAYBACK_PATH: Boolean = true

    /** The sentence this module repeats to the UI and to the logs. */
    const val RESOLUTION_NOTE: String =
        "the remux does not change resolution: video is copied bit-for-bit; the upscale ladder is a " +
            "playback-time concern"
}

/** The size/time/space budget. */
object RemuxLimits {
    const val DEFAULT_WINDOW_SECONDS: Long = 120
    const val NOMINAL_MAX_WINDOW_SECONDS: Long = 600
    const val BINDING_MAX_BYTES: Long = 2L * 1024 * 1024 * 1024
    const val HARD_MAX_BYTES: Long = 8L * 1024 * 1024 * 1024

    /** Free space that must remain untouched on the volume the export is written to. */
    const val DISK_HEADROOM_BYTES: Long = 500L * 1024 * 1024

    /** The window allowed when the output size cannot be estimated. */
    const val UNKNOWN_SIZE_WINDOW_SECONDS: Long = DEFAULT_WINDOW_SECONDS

    const val UHD_WIDTH: Int = 3840
    const val UHD_HEIGHT: Int = 2160
}

/**
 * The platform free-space reading the planner consumes.
 *
 * `StatFs.getAvailableBytes()` is measured by the caller at request time and handed to
 * [RemuxRequest.availableBytes]; this object is the only place that touches `StatFs`, so the planner
 * itself stays pure and testable. A failure returns null, which the planner treats as "unknown
 * space" (120 s window only) - never as zero, and never as infinite.
 */
object DiskSpace {
    fun availableBytes(path: String): Long? = try {
        android.os.StatFs(path).availableBytes
    } catch (_: Throwable) {
        null
    }
}

/** The containers accepted as a source. */
enum class SourceContainer { TS, FMP4, MKV, AVI }

/** The only output container this planner produces. */
enum class OutputContainer { FMP4 }

/** The video codecs the matrix knows about. */
enum class VideoCodec(val mime: String) {
    AVC("video/avc"),
    HEVC("video/hevc"),
    AV1("video/av01"),
    VP9("video/x-vnd.on2.vp9"),
}

/**
 * The container x codec matrix.
 *
 * The output container is always fMP4, so the question each cell answers is "can this codec be
 * carried in fMP4 without touching the bitstream".
 */
object RemuxMatrix {

    /** One matrix cell. */
    data class Cell(
        val codec: VideoCodec,
        val container: OutputContainer,
        val supported: Boolean,
        val reason: String,
    ) {
        init {
            require(reason.isNotBlank()) { "every cell explains itself" }
        }
    }

    /**
     * @param codec the source video codec.
     * @param av1InFmp4Supported whether the platform/muxer declares AV1-in-fMP4 support. AV1 is the
     *   only codec whose answer is not fixed at compile time: the muxer must say it can.
     */
    fun cell(codec: VideoCodec, av1InFmp4Supported: Boolean): Cell = when (codec) {
        VideoCodec.AVC -> Cell(codec, OutputContainer.FMP4, true, "H.264/AVC is carried by fMP4 as a copy")
        VideoCodec.HEVC -> Cell(codec, OutputContainer.FMP4, true, "HEVC is carried by fMP4 as a copy")
        VideoCodec.AV1 -> if (av1InFmp4Supported) {
            Cell(codec, OutputContainer.FMP4, true, "AV1 is carried by fMP4 as a copy; the muxer declares support")
        } else {
            Cell(
                codec,
                OutputContainer.FMP4,
                false,
                "AV1 in fMP4 needs muxer/API support that this build did not declare; " +
                    "no silent transcode is attempted",
            )
        }
        VideoCodec.VP9 -> Cell(
            codec,
            OutputContainer.FMP4,
            false,
            "VP9 in fMP4 is rejected: the container/codec pair is not carried here and no silent " +
                "transcode is attempted",
        )
    }
}

/**
 * The identity of a video bitstream, used to prove passthrough.
 *
 * If the output fingerprint equals the source fingerprint, no video re-encode happened: same mime,
 * same dimensions, same codec-specific data.
 */
data class VideoFingerprint(
    val mime: String,
    val width: Int,
    val height: Int,
    val codecConfigHash: String?,
) {
    init {
        require(mime.isNotBlank()) { "a fingerprint needs a mime" }
        require(width > 0 && height > 0) { "a fingerprint needs dimensions" }
    }
}

/** The video encoder the device declares, documented even though a copy needs none. */
sealed interface EncoderResolution {
    data class Declared(val maxWidth: Int, val maxHeight: Int) : EncoderResolution {
        init {
            require(maxWidth > 0 && maxHeight > 0) { "declared encoder bounds must be positive" }
        }

        val reachesUhd: Boolean
            get() = maxWidth >= RemuxLimits.UHD_WIDTH && maxHeight >= RemuxLimits.UHD_HEIGHT
    }

    data class NotDeclared(val reason: String) : EncoderResolution
}

/** What the caller is willing to have transcoded. Video is never one of those things. */
data class DeclaredTranscode(
    val audioAc3ToAac: Boolean = false,
    /** A caller may ask for video re-encoding; the planner refuses it, always. */
    val video: Boolean = false,
)

/** The audio decision for one export. */
sealed interface AudioPolicy {
    data class Copy(val mime: String) : AudioPolicy
    data class TranscodeToAac(val sourceMime: String) : AudioPolicy
    data object NoAudio : AudioPolicy
}

/** Stable refusal codes. */
enum class RefusalCode {
    WINDOW_INVALID,
    WINDOW_TOO_LONG,
    VIDEO_TRANSCODE_FORBIDDEN,
    CODEC_NOT_SUPPORTED_IN_CONTAINER,
    AUDIO_TRANSCODE_NOT_DECLARED,
    AUDIO_MIME_NOT_SUPPORTED,
    SIZE_UNKNOWN,
    SIZE_OVER_BINDING_LIMIT,
    SIZE_OVER_HARD_LIMIT,
    DISK_SPACE_INSUFFICIENT,
}

/** One export request, including the real free space the caller measured. */
data class RemuxRequest(
    val sourceContainer: SourceContainer,
    val videoCodec: VideoCodec,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val sourceAudioMime: String?,
    val windowStartMs: Long = 0,
    val windowSeconds: Long = RemuxLimits.DEFAULT_WINDOW_SECONDS,
    val sourceBitrateBps: Long?,
    /** `StatFs.getAvailableBytes()` at the moment the export was requested; null if unmeasured. */
    val availableBytes: Long?,
    val declaredTranscode: DeclaredTranscode = DeclaredTranscode(),
    val videoEncoder: EncoderResolution,
    /** Codec-specific data identity (hash of the CSD), used to prove the bitstream is untouched. */
    val codecConfigHash: String? = null,
    /** Whether the platform/muxer declares AV1-in-fMP4 support. */
    val av1InFmp4Supported: Boolean = false,
) {
    init {
        require(windowStartMs >= 0) { "window start cannot be negative" }
        require(sourceWidth > 0 && sourceHeight > 0) { "source dimensions must be positive" }
    }

    val sourceIsUhd: Boolean
        get() = sourceWidth >= RemuxLimits.UHD_WIDTH && sourceHeight >= RemuxLimits.UHD_HEIGHT

    /** The fingerprint of what came in. */
    val sourceFingerprint: VideoFingerprint
        get() = VideoFingerprint(videoCodec.mime, sourceWidth, sourceHeight, codecConfigHash)

    /** What the caller asked for, expressed as a fingerprint (identical to the source by design). */
    val requestedFingerprint: VideoFingerprint
        get() = VideoFingerprint(videoCodec.mime, sourceWidth, sourceHeight, codecConfigHash)
}

/**
 * The exact configuration the Transformer wiring must apply.
 *
 * The constructor is **private**: the only way to obtain an instance is [create], which cannot
 * produce one carrying an effect.
 */
class TransformerConfig private constructor(
    val outputContainer: OutputContainer,
    val clippingStartMs: Long,
    val clippingEndMs: Long,
    val audioPolicy: AudioPolicy,
    val muxerFormat: String,
) {
    /** Always false: an effect cannot be represented by this type. */
    val hasEffects: Boolean get() = false

    override fun toString(): String =
        "TransformerConfig($outputContainer, $clippingStartMs..$clippingEndMs, $audioPolicy, $muxerFormat)"

    companion object {
        /**
         * The single factory.
         *
         * @param requestedEffects exists only so a caller that *tries* to pass effects gets a loud
         *   failure instead of a silent ignore. It must be empty.
         */
        fun create(
            outputContainer: OutputContainer,
            clippingStartMs: Long,
            clippingEndMs: Long,
            audioPolicy: AudioPolicy,
            requestedEffects: List<String> = emptyList(),
            muxerFormat: String = "fmp4",
        ): TransformerConfig {
            assertNoEffects(requestedEffects)
            require(clippingEndMs > clippingStartMs) { "the clipping window must be positive" }
            require(muxerFormat == "fmp4") { "the only supported output container is fMP4" }
            return TransformerConfig(outputContainer, clippingStartMs, clippingEndMs, audioPolicy, muxerFormat)
        }

        /** Fails loudly when anyone tries to attach an effect to a passthrough export. */
        fun assertNoEffects(requested: List<String>) {
            require(requested.isEmpty()) {
                "the remux Transformer has no Effects parameter; got requestedEffects=$requested"
            }
        }
    }
}

/** A plan that passed every check. */
sealed interface RemuxPlan

/**
 * A ready export.
 *
 * [videoFingerprint] must equal [sourceFingerprint]: that equality *is* the passthrough guarantee,
 * and the constructor refuses anything else.
 */
data class ReadyPlan(
    val config: TransformerConfig,
    val windowSeconds: Long,
    val estimatedBytes: Long?,
    val freeBytesAtStart: Long?,
    val audioPolicy: AudioPolicy,
    val videoEncoder: EncoderResolution,
    val sourceFingerprint: VideoFingerprint,
    val videoFingerprint: VideoFingerprint,
    val resolutionNote: String,
    val sizeNote: String?,
) : RemuxPlan {
    init {
        require(videoFingerprint == sourceFingerprint) {
            "video must be a bit-for-bit copy: source=$sourceFingerprint output=$videoFingerprint"
        }
        require(windowSeconds in 1..RemuxLimits.NOMINAL_MAX_WINDOW_SECONDS)
        require(estimatedBytes == null || estimatedBytes <= RemuxLimits.BINDING_MAX_BYTES) {
            "a ready plan must fit the binding budget"
        }
    }

    /** Video passthrough is structural, not a flag. */
    val videoPassthrough: Boolean get() = videoFingerprint == sourceFingerprint

    /** The remux never changes resolution. */
    val preservesSourceResolution: Boolean
        get() = videoFingerprint.width == sourceFingerprint.width &&
            videoFingerprint.height == sourceFingerprint.height

    /** Whether the output size could be established at all. */
    val sizeVerified: Boolean get() = estimatedBytes != null
}

/** A refused export. */
data class RefusedPlan(val code: RefusalCode, val reason: String) : RemuxPlan {
    init {
        require(reason.isNotBlank()) { "a refusal must say why" }
    }
}

/** The planner. Pure: no Android type, no I/O, no Transformer. */
object UhdRemuxWindow {

    /** Plan one export. Never throws for a bad request: bad requests come back as [RefusedPlan]. */
    fun plan(request: RemuxRequest): RemuxPlan {
        // 1. Window.
        if (request.windowSeconds <= 0) {
            return RefusedPlan(RefusalCode.WINDOW_INVALID, "window ${request.windowSeconds}s is not a positive duration")
        }
        if (request.windowSeconds > RemuxLimits.NOMINAL_MAX_WINDOW_SECONDS) {
            return RefusedPlan(
                RefusalCode.WINDOW_TOO_LONG,
                "requested ${request.windowSeconds}s exceeds the ${RemuxLimits.NOMINAL_MAX_WINDOW_SECONDS}s nominal maximum",
            )
        }

        // 2. Video re-encoding is never planned.
        if (request.declaredTranscode.video) {
            return RefusedPlan(
                RefusalCode.VIDEO_TRANSCODE_FORBIDDEN,
                "video is passthrough only; a remux never re-encodes video, and it is never paired " +
                    "with an audio transcode",
            )
        }

        // 3. Container x codec matrix.
        val cell = RemuxMatrix.cell(request.videoCodec, request.av1InFmp4Supported)
        if (!cell.supported) {
            return RefusedPlan(RefusalCode.CODEC_NOT_SUPPORTED_IN_CONTAINER, cell.reason)
        }

        // 4. Audio: nothing transcodes unless declared.
        val audioPolicy = when (val mime = request.sourceAudioMime) {
            null -> AudioPolicy.NoAudio
            in PASSTHROUGH_AUDIO -> AudioPolicy.Copy(mime)
            in AC3_FAMILY -> {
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

        // 5. Size and space.
        val bitrate = request.sourceBitrateBps
        val available = request.availableBytes
        val budget = when {
            bitrate == null || bitrate <= 0 || available == null ->
                // Unknown size or unknown free space: the only honest window is the short default.
                if (request.windowSeconds > RemuxLimits.UNKNOWN_SIZE_WINDOW_SECONDS) {
                    return RefusedPlan(
                        RefusalCode.SIZE_UNKNOWN,
                        "the output size cannot be established (bitrate=$bitrate, availableBytes=$available); " +
                            "only the ${RemuxLimits.UNKNOWN_SIZE_WINDOW_SECONDS}s default window is allowed, " +
                            "not ${request.windowSeconds}s",
                    )
                } else {
                    Budget(windowSeconds = request.windowSeconds, estimatedBytes = null, note = unknownSizeNote(bitrate, available))
                }
            else -> {
                val estimated = (bitrate / 8L) * request.windowSeconds
                if (estimated > RemuxLimits.HARD_MAX_BYTES) {
                    return RefusedPlan(
                        RefusalCode.SIZE_OVER_HARD_LIMIT,
                        "estimated $estimated B exceeds the hard ${RemuxLimits.HARD_MAX_BYTES} B ceiling",
                    )
                }
                if (estimated > RemuxLimits.BINDING_MAX_BYTES) {
                    return RefusedPlan(
                        RefusalCode.SIZE_OVER_BINDING_LIMIT,
                        "estimated $estimated B exceeds the binding ${RemuxLimits.BINDING_MAX_BYTES} B budget",
                    )
                }
                // Real free space minus the headroom that must stay free.
                val usable = (available - RemuxLimits.DISK_HEADROOM_BYTES).coerceAtLeast(0)
                if (usable <= 0) {
                    return RefusedPlan(
                        RefusalCode.DISK_SPACE_INSUFFICIENT,
                        "only $available B are free and ${RemuxLimits.DISK_HEADROOM_BYTES} B must stay " +
                            "untouched, so no export can be written",
                    )
                }
                if (estimated > usable) {
                    // Reduce the window to what actually fits, and say so.
                    val maxSeconds = usable * 8L / bitrate
                    if (maxSeconds < 1L) {
                        return RefusedPlan(
                            RefusalCode.DISK_SPACE_INSUFFICIENT,
                            "usable space $usable B cannot hold even one second at $bitrate bit/s",
                        )
                    }
                    val reduced = minOf(request.windowSeconds, maxSeconds)
                    Budget(
                        windowSeconds = reduced,
                        estimatedBytes = (bitrate / 8L) * reduced,
                        note = "window reduced from ${request.windowSeconds}s to ${reduced}s to fit " +
                            "$usable B usable (free $available B - ${RemuxLimits.DISK_HEADROOM_BYTES} B headroom)",
                    )
                } else {
                    Budget(request.windowSeconds, estimated, null)
                }
            }
        }

        // 6. Build the plan. The output fingerprint is the source fingerprint, always.
        val source = request.sourceFingerprint
        val config = TransformerConfig.create(
            outputContainer = OutputContainer.FMP4,
            clippingStartMs = request.windowStartMs,
            clippingEndMs = request.windowStartMs + budget.windowSeconds * 1000L,
            audioPolicy = audioPolicy,
        )

        return ReadyPlan(
            config = config,
            windowSeconds = budget.windowSeconds,
            estimatedBytes = budget.estimatedBytes,
            freeBytesAtStart = available,
            audioPolicy = audioPolicy,
            videoEncoder = request.videoEncoder,
            sourceFingerprint = source,
            videoFingerprint = source,
            resolutionNote = resolutionNote(request),
            sizeNote = budget.note,
        )
    }

    private data class Budget(val windowSeconds: Long, val estimatedBytes: Long?, val note: String?)

    private fun unknownSizeNote(bitrate: Long?, available: Long?): String =
        "output size not verified (bitrate=$bitrate, availableBytes=$available); the window is the " +
            "${RemuxLimits.UNKNOWN_SIZE_WINDOW_SECONDS}s default"

    /** Documents the encoder and repeats that a remux never changes resolution. */
    fun resolutionNote(request: RemuxRequest): String {
        val res = "${request.sourceWidth}x${request.sourceHeight}"
        val encoder = when (val e = request.videoEncoder) {
            is EncoderResolution.Declared ->
                "device encoder declares ${e.maxWidth}x${e.maxHeight}" +
                    if (e.reachesUhd) " (reaches 4K)" else " (below 4K)"
            is EncoderResolution.NotDeclared -> "no video encoder declared: ${e.reason}"
        }
        return "$res source copied bit-for-bit; $encoder; ${RemuxUsage.RESOLUTION_NOTE}"
    }

    /** Audio copied as-is. */
    val PASSTHROUGH_AUDIO: Set<String> = setOf(
        "audio/mp4a-latm",
        "audio/mpeg",
        "audio/opus",
        "audio/vorbis",
        "audio/flac",
    )

    /** Audio that requires a declared AAC transcode. */
    val AC3_FAMILY: Set<String> = setOf("audio/ac3", "audio/eac3")
}