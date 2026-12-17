package com.hfrc.ottnavigator.uhdextreme.uhd.export

import com.hfrc.ottnavigator.uhdextreme.uhd.capability.Fact
import com.hfrc.ottnavigator.uhdextreme.uhd.capability.UHD_HEIGHT
import com.hfrc.ottnavigator.uhdextreme.uhd.capability.UHD_WIDTH
import com.hfrc.ottnavigator.uhdextreme.uhd.capability.UhdCapabilityReport
import com.hfrc.ottnavigator.uhdextreme.uhd.capability.isMeasured
import com.hfrc.ottnavigator.uhdextreme.uhd.capability.valueOrNull

/**
 * t169 - the 4K *export* path: Media3 Transformer + effects, allowed **only** when the t161 probe
 * confirms a real 4K encoder.
 *
 * The rule this file encodes is one sentence: **never promise a file the encoder cannot produce**.
 * Concretely:
 * - a 4K transcode exists only when [UhdCapabilityReport.encode4k] is `Measured` (the probe only
 *   produces `Measured` for encoders that reach 3840x2160);
 * - with no usable encoder there is no export at all - not a 4K one, not a downscaled one - and the
 *   plan instead documents the encoder resolution it *did* find and the render-time ladder that
 *   replaces the export;
 * - with an encoder below 4K, the export is capped at that encoder's own declared bounds and the
 *   note says so; a 4K file is never claimed;
 * - AC-3/E-AC-3 becomes AAC only when the caller declares the transcode;
 * - the window is short: [UhdExportLimits.DEFAULT_WINDOW_SECONDS] by default and hard-capped.
 *
 * No UI, no settings, no playback path.
 */
object UhdExportLimits {
    /** Short window by default: this is an export, not a recording. */
    const val DEFAULT_WINDOW_SECONDS: Long = 30

    /** The longest window an export may ask for. */
    const val MAX_WINDOW_SECONDS: Long = 60

    /** The 4K target, taken from the probe's constants so there are not two definitions of 4K. */
    const val TARGET_WIDTH: Int = UHD_WIDTH
    const val TARGET_HEIGHT: Int = UHD_HEIGHT
}

/** The video encoder bounds the caller found on the device, independent of whether they reach 4K. */
sealed interface EncoderBounds {
    /** An encoder exists with these declared bounds. */
    data class Declared(val maxWidth: Int, val maxHeight: Int, val maxFps: Int = 0) : EncoderBounds {
        init {
            require(maxWidth > 0 && maxHeight > 0) { "declared encoder bounds must be positive" }
        }

        val reachesUhd: Boolean
            get() = maxWidth >= UhdExportLimits.TARGET_WIDTH && maxHeight >= UhdExportLimits.TARGET_HEIGHT
    }

    /** No video encoder is declared, or it could not be read. */
    data class NotDeclared(val reason: String) : EncoderBounds {
        init {
            require(reason.isNotBlank()) { "a missing encoder needs a reason" }
        }
    }
}

/** Whether the caller allowed the AC-3/E-AC-3 -> AAC transcode. Nothing else is ever transcoded. */
data class DeclaredAudioTranscode(val ac3ToAac: Boolean = false)

/** The audio decision for one export. */
sealed interface ExportAudio {
    /** Copy the bitstream. */
    data class Copy(val mime: String) : ExportAudio

    /** Transcode to AAC; only produced when the caller declared it. */
    data class ToAac(val sourceMime: String) : ExportAudio

    /** No audio track. */
    data object None : ExportAudio
}

/** Why an export was refused. */
enum class ExportRefusal {
    NO_ENCODER,
    WINDOW_TOO_LONG,
    WINDOW_INVALID,
    SOURCE_NOT_UHD_BUT_4K_REQUESTED,
    AUDIO_TRANSCODE_NOT_DECLARED,
    AUDIO_MIME_NOT_SUPPORTED,
}

/**
 * The render-time ladder: what the *player* does instead of exporting.
 *
 * It is a description, not a capability claim - each rung is applied only if its own probe already
 * passed.
 */
object RenderTimeLadder {
    const val DECODE_SOURCE: String = "decode-source"
    const val SCALE_TO_PANEL: String = "scale-to-panel"
    const val CAS: String = "cas"
    const val RCAS: String = "rcas"

    /** The default chain, in order. */
    val ALL: List<String> = listOf(DECODE_SOURCE, SCALE_TO_PANEL, CAS, RCAS)
}

/** The kind of export the planner will actually run. */
sealed interface ExportPlan {
    /**
     * A real 4K transcode: the probe confirmed a 4K encoder. This is the only type that may carry
     * `claims4k = true`.
     */
    data class Transcode4k(
        val targetWidth: Int,
        val targetHeight: Int,
        val effects: List<String>,
        val audio: ExportAudio,
        val windowSeconds: Long,
        val encoderName: String?,
        val note: String,
    ) : ExportPlan {
        init {
            require(targetWidth >= UhdExportLimits.TARGET_WIDTH && targetHeight >= UhdExportLimits.TARGET_HEIGHT) {
                "a 4K export must target at least 3840x2160"
            }
            require(effects.isNotEmpty()) { "the 4K transcode carries its effect chain explicitly" }
        }

        /** Only a 4K transcode claims 4K. */
        val claims4k: Boolean get() = true
    }

    /**
     * An export capped at the encoder's own bounds because it cannot reach 4K. The file is real, it
     * is just not 4K - and the plan says so.
     */
    data class TranscodeAtEncoderLimit(
        val targetWidth: Int,
        val targetHeight: Int,
        val effects: List<String>,
        val audio: ExportAudio,
        val windowSeconds: Long,
        val note: String,
    ) : ExportPlan {
        init {
            require(targetWidth > 0 && targetHeight > 0)
            require(targetWidth < UhdExportLimits.TARGET_WIDTH || targetHeight < UhdExportLimits.TARGET_HEIGHT) {
                "this type is only for exports below 4K"
            }
        }

        val claims4k: Boolean get() = false
    }

    /**
     * No export. Carries what the probe did find plus the render-time ladder that replaces the
     * export, so the UI can explain the situation instead of showing a dead button.
     */
    data class Refused(
        val code: ExportRefusal,
        val reason: String,
        val encoderNote: String,
        val renderTimeLadder: List<String>,
    ) : ExportPlan {
        init {
            require(reason.isNotBlank()) { "a refusal must say why" }
            require(encoderNote.isNotBlank()) { "a refusal must document the encoder situation" }
        }

        val claims4k: Boolean get() = false
    }
}

/** One export request. */
data class ExportRequest(
    val sourceWidth: Int,
    val sourceHeight: Int,
    val sourceAudioMime: String?,
    val windowSeconds: Long = UhdExportLimits.DEFAULT_WINDOW_SECONDS,
    val declared: DeclaredAudioTranscode = DeclaredAudioTranscode(),
) {
    init {
        require(sourceWidth > 0 && sourceHeight > 0) { "source dimensions must be positive" }
    }

    val sourceIsUhd: Boolean
        get() = sourceWidth >= UhdExportLimits.TARGET_WIDTH && sourceHeight >= UhdExportLimits.TARGET_HEIGHT
}

/**
 * The planner. Pure: it reads the t161 report, never a device model and never a guess.
 */
object UhdExportTranscode {

    /** The effect chain applied when a 4K transcode actually runs. */
    val UHD_EFFECTS: List<String> = listOf("scale-to-3840x2160", "cas")

    /** The effect chain when the export is capped at the encoder limit. */
    val BELOW_UHD_EFFECTS: List<String> = listOf("scale-to-encoder-limit", "cas")

    /**
     * @param report the t161 capability report; only its `encode4k` fact decides the 4K question.
     * @param encoder the encoder bounds the caller found, used for the "document the available
     *   resolution" requirement and for capping a below-4K export.
     */
    fun plan(request: ExportRequest, report: UhdCapabilityReport, encoder: EncoderBounds): ExportPlan {
        // 1. Window: short by default, hard-capped, never zero or negative.
        if (request.windowSeconds <= 0) {
            return ExportPlan.Refused(
                ExportRefusal.WINDOW_INVALID,
                "window ${request.windowSeconds}s is not a positive duration",
                encoderNote(encoder),
                RenderTimeLadder.ALL,
            )
        }
        if (request.windowSeconds > UhdExportLimits.MAX_WINDOW_SECONDS) {
            return ExportPlan.Refused(
                ExportRefusal.WINDOW_TOO_LONG,
                "requested ${request.windowSeconds}s exceeds the ${UhdExportLimits.MAX_WINDOW_SECONDS}s " +
                    "export window",
                encoderNote(encoder),
                RenderTimeLadder.ALL,
            )
        }

        // 2. Audio: AC-3/E-AC-3 only with a declared transcode; never silently.
        val audio = when (val mime = request.sourceAudioMime) {
            null -> ExportAudio.None
            in PASSTHROUGH_AUDIO -> ExportAudio.Copy(mime)
            in AC3_FAMILY -> {
                if (!request.declared.ac3ToAac) {
                    return ExportPlan.Refused(
                        ExportRefusal.AUDIO_TRANSCODE_NOT_DECLARED,
                        "$mime needs a declared AAC transcode; the caller did not declare one",
                        encoderNote(encoder),
                        RenderTimeLadder.ALL,
                    )
                }
                ExportAudio.ToAac(mime)
            }
            else -> return ExportPlan.Refused(
                ExportRefusal.AUDIO_MIME_NOT_SUPPORTED,
                "audio mime $mime is neither passthrough-capable nor AC-3/E-AC-3",
                encoderNote(encoder),
                RenderTimeLadder.ALL,
            )
        }

        // 3. The 4K gate: the probe's own fact, nothing else.
        val probeSays4k = report.encode4k.isMeasured()
        val probeEncoder = report.encode4k.valueOrNull()

        if (probeSays4k && probeEncoder != null) {
            // A 4K encoder is confirmed by the probe -> the only path that may claim 4K.
            if (!request.sourceIsUhd) {
                return ExportPlan.Refused(
                    ExportRefusal.SOURCE_NOT_UHD_BUT_4K_REQUESTED,
                    "the probe confirms a 4K encoder, but the source is " +
                        "${request.sourceWidth}x${request.sourceHeight}; there is nothing to upscale " +
                        "into a 4K file",
                    encoderNote(encoder),
                    RenderTimeLadder.ALL,
                )
            }
            return ExportPlan.Transcode4k(
                targetWidth = UhdExportLimits.TARGET_WIDTH,
                targetHeight = UhdExportLimits.TARGET_HEIGHT,
                effects = UHD_EFFECTS,
                audio = audio,
                windowSeconds = request.windowSeconds,
                encoderName = probeEncoder.componentName,
                note = "4K export confirmed by the capability probe: encoder " +
                    "${probeEncoder.componentName} declares ${probeEncoder.maxWidth}x" +
                    "${probeEncoder.maxHeight}",
            )
        }

        // No 4K encoder. Two honest outcomes: cap at what the encoder can do, or refuse.
        return when (encoder) {
            is EncoderBounds.Declared -> {
                val w = minOf(encoder.maxWidth, UhdExportLimits.TARGET_WIDTH)
                val h = minOf(encoder.maxHeight, UhdExportLimits.TARGET_HEIGHT)
                if (w >= UhdExportLimits.TARGET_WIDTH && h >= UhdExportLimits.TARGET_HEIGHT) {
                    // Bounds say 4K but the probe did not confirm it: trust the probe, never the bounds.
                    ExportPlan.Refused(
                        ExportRefusal.NO_ENCODER,
                        "the encoder bounds say ${encoder.maxWidth}x${encoder.maxHeight}, but the " +
                            "capability probe did not confirm a usable 4K encoder; a 4K file is not promised",
                        encoderNote(encoder),
                        RenderTimeLadder.ALL,
                    )
                } else {
                    ExportPlan.TranscodeAtEncoderLimit(
                        targetWidth = w,
                        targetHeight = h,
                        effects = BELOW_UHD_EFFECTS,
                        audio = audio,
                        windowSeconds = request.windowSeconds,
                        note = "no 4K encoder: exporting at the encoder limit ${w}x$h " +
                            "(declared ${encoder.maxWidth}x${encoder.maxHeight})",
                    )
                }
            }
            is EncoderBounds.NotDeclared -> ExportPlan.Refused(
                ExportRefusal.NO_ENCODER,
                "no video encoder is declared: an export cannot be produced, and a 4K file is " +
                    "not promised (${encoder.reason})",
                encoderNote(encoder),
                RenderTimeLadder.ALL,
            )
        }
    }

    /** The sentence that documents the encoder situation, used by refusals and by the UI. */
    fun encoderNote(encoder: EncoderBounds): String = when (encoder) {
        is EncoderBounds.Declared ->
            "encoder available: ${encoder.maxWidth}x${encoder.maxHeight}" +
                if (encoder.reachesUhd) " (reaches 4K)" else " (below 4K)"
        is EncoderBounds.NotDeclared -> "no video encoder declared: ${encoder.reason}"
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