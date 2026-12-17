package com.hfrc.ottnavigator.uhdextreme.uhd.policy

/**
 * SPEC-INAPP-4K §2bis — one presentation route per source (I-13).
 *
 * The tunnel and the GL chain are mutually exclusive over the video: the tunnel delivers through
 * a sideband stream and the frames never reach an external texture, while the GL chain needs that
 * texture. This policy picks exactly one route and the canvas the renderer must use, from facts
 * only: the presented resolution, the source band, the colour class, whether the tunnel is
 * supported, and the limitation pressure. It is pure Kotlin/JVM — no Android, no UI, no globals,
 * no clock — so the same input always yields the same decision.
 */

/** Render canvas ceiling for 4K UHD (SPEC-INAPP-4K §2bis). */
const val UHD_CANVAS_WIDTH: Int = 3840

/** Render canvas ceiling for 4K UHD (SPEC-INAPP-4K §2bis). */
const val UHD_CANVAS_HEIGHT: Int = 2160

/** The three presentation routes. Exactly one is emitted per decision. */
enum class UhdPresentationPath {
    /** Sideband tunnel at the codec resolution; no GL texture. */
    TUNNEL,

    /** GL chain, canvas computed by this policy. */
    GL_CHAIN,

    /** GL chain used because the tunnel was requested but is unavailable. */
    FALLBACK_GL,
}

/**
 * Source band from the mandatory ladder in SPEC-INAPP-4K §3.
 *
 * Ranges are informational: callers hand the band in (usually from [com.hfrc.ottnavigator.
 * uhdextreme.uhd.geometry.UhdGeometryResolver]); the policy only branches on the band class.
 *  - [B480]: height <= 480 (includes <480p)
 *  - [B576]: height in 481..576
 *  - [B720]: height in 577..720
 *  - [B1080]: height in 721..1080
 *  - [B1440]: height in 1081..2159 (the 1440p ladder row)
 *  - [GE2160]: height >= 2160
 */
enum class SourceBand {
    B480,
    B576,
    B720,
    B1080,
    B1440,
    GE2160,
    ;

    /** True for the bands the spec routes to GL_CHAIN when the source is SDR. */
    val isAtMost720: Boolean
        get() = this == B480 || this == B576 || this == B720
}

/**
 * Colour class as far as the route is concerned.
 *
 * SPEC-INAPP-4K §2bis routes HDR10, HDR10+ and DV through the tunnel, so the policy only needs the
 * SDR/HDR split; the finer colour detail belongs to the HDR chain (t167), not to the route choice.
 */
enum class ColorClass {
    SDR,
    HDR,
    ;

    val isHdr: Boolean
        get() = this == HDR
}

/** Limitation pressure (t168). Lowers the GL factor from 2.0 to 1.5, never below 1.0. */
enum class UhdPressure {
    NONE,
    DROPS,
    THERMAL,
}

/** Resolution actually delivered to the compositor. */
data class UhdPresented(val width: Int, val height: Int) {
    init {
        require(width > 0) { "presented width must be positive" }
        require(height > 0) { "presented height must be positive" }
    }
}

/** Everything the policy is allowed to look at. No Android, no clock, no ambient state. */
data class UhdPolicyInput(
    val presented: UhdPresented,
    val band: SourceBand,
    val color: ColorClass,
    val tunnelSupported: Boolean,
    val pressure: UhdPressure = UhdPressure.NONE,
    /** Measured `GL_MAX_TEXTURE_SIZE`; null means not measured, never "unlimited". */
    val maxTextureSize: Int? = null,
    /** False only when a real 3840x2160 FBO failed to complete on every candidate format. */
    val fbo4kSupported: Boolean? = null,
)

/**
 * The single decision. [canvasWidth]/[canvasHeight] are the render canvas the consumer must use.
 * [canvasLimitedCause] is non-null exactly when [canvasLimited] is true; [routeCause] records why
 * the GL path was chosen when the tunnel was requested and unavailable.
 */
data class UhdPolicyDecision(
    val path: UhdPresentationPath,
    val canvasWidth: Int,
    val canvasHeight: Int,
    val canvasLimited: Boolean,
    val canvasLimitedCause: String?,
    val routeCause: String?,
) {
    val canvas: UhdPresented
        get() = UhdPresented(canvasWidth, canvasHeight)
}

/**
 * The only implementation of the route decision (I-13: no other component reimplements it).
 */
object UhdPresentationPolicy {

    /** Cause recorded when the tunnel was requested but is not supported. */
    const val CAUSE_TUNNEL_UNAVAILABLE: String = "TUNNEL_UNAVAILABLE"

    /** Cause recorded when a GL canvas does not reach the 4K ceiling. */
    const val CAUSE_CANVAS_BELOW_4K: String = "CANVAS_BELOW_4K"

    /** Cause recorded when the measured texture limit cannot hold the 4K canvas. */
    const val CAUSE_MAX_TEXTURE_BELOW_4K: String = "MAX_TEXTURE_SIZE_BELOW_4K"

    /** Cause recorded when the real 4K FBO is incomplete on every candidate format. */
    const val CAUSE_FBO_4K_INCOMPLETE: String = "FBO_4K_INCOMPLETE"

    /** Safe canvas when a real 4K FBO cannot be completed. */
    const val FBO_LIMIT_WIDTH: Int = 1920
    const val FBO_LIMIT_HEIGHT: Int = 1080

    /** Default GL factor (SPEC-INAPP-4K §2bis). */
    const val DEFAULT_FACTOR: Double = 2.0

    /** Factor under drop/thermal pressure (t168). */
    const val PRESSURE_FACTOR: Double = 1.5

    /** Floor: the factor is never lower than this. */
    const val MIN_FACTOR: Double = 1.0

    /** The GL factor for the given pressure, with the 1.0 floor applied. */
    fun factorFor(pressure: UhdPressure): Double {
        val factor = when (pressure) {
            UhdPressure.NONE -> DEFAULT_FACTOR
            UhdPressure.DROPS, UhdPressure.THERMAL -> PRESSURE_FACTOR
        }
        return factor.coerceAtLeast(MIN_FACTOR)
    }

    /**
     * Decide the route and canvas.
     *
     * Route rules (SPEC-INAPP-4K §2bis):
     *  - HDR -> TUNNEL when the tunnel is supported, otherwise FALLBACK_GL (TUNNEL_UNAVAILABLE).
     *  - SDR and band <= 720 -> GL_CHAIN even when the tunnel is supported.
     *  - SDR and band >= 1080 -> TUNNEL when supported, otherwise FALLBACK_GL (TUNNEL_UNAVAILABLE).
     *
     * Canvas rules:
     *  - TUNNEL: canvas = presented, canvasLimited = false.
     *  - GL_CHAIN/FALLBACK_GL: canvas = min(presented x factor, 3840x2160), rounded to an even
     *    size and never below presented (for sources up to 4K; above 4K the 4K ceiling wins and
     *    I-15 selects acceptance by presented size).
     *  - canvas < 4K -> canvasLimited = true with [CAUSE_CANVAS_BELOW_4K].
     */
    fun decide(input: UhdPolicyInput): UhdPolicyDecision {
        val path = when {
            input.color.isHdr && input.tunnelSupported -> UhdPresentationPath.TUNNEL
            input.color.isHdr -> UhdPresentationPath.FALLBACK_GL
            input.band.isAtMost720 -> UhdPresentationPath.GL_CHAIN
            input.tunnelSupported -> UhdPresentationPath.TUNNEL
            else -> UhdPresentationPath.FALLBACK_GL
        }

        if (path == UhdPresentationPath.TUNNEL) {
            return UhdPolicyDecision(
                path = path,
                canvasWidth = input.presented.width,
                canvasHeight = input.presented.height,
                canvasLimited = false,
                canvasLimitedCause = null,
                routeCause = null,
            )
        }

        val factor = factorFor(input.pressure)
        val maxTexture = input.maxTextureSize?.takeIf { it > 0 } ?: UHD_CANVAS_WIDTH
        val fboAllows4k = input.fbo4kSupported != false
        val capWidth = minOf(
            UHD_CANVAS_WIDTH,
            maxTexture,
            if (fboAllows4k) UHD_CANVAS_WIDTH else FBO_LIMIT_WIDTH,
        )
        val capHeight = minOf(
            UHD_CANVAS_HEIGHT,
            maxTexture,
            if (fboAllows4k) UHD_CANVAS_HEIGHT else FBO_LIMIT_HEIGHT,
        )
        val width = canvasAxis(input.presented.width, factor, capWidth)
        val height = canvasAxis(input.presented.height, factor, capHeight)
        val limited = width < UHD_CANVAS_WIDTH || height < UHD_CANVAS_HEIGHT
        val limitedCause = when {
            !limited -> null
            !fboAllows4k -> CAUSE_FBO_4K_INCOMPLETE
            maxTexture < UHD_CANVAS_WIDTH -> CAUSE_MAX_TEXTURE_BELOW_4K
            else -> CAUSE_CANVAS_BELOW_4K
        }
        return UhdPolicyDecision(
            path = path,
            canvasWidth = width,
            canvasHeight = height,
            canvasLimited = limited,
            canvasLimitedCause = limitedCause,
            routeCause = if (path == UhdPresentationPath.FALLBACK_GL) {
                CAUSE_TUNNEL_UNAVAILABLE
            } else {
                null
            },
        )
    }

    /**
     * One canvas axis: presented x factor, rounded up to an even number, capped at [cap], and for
     * presentations that already fit under the cap, never below the presented size.
     */
    private fun canvasAxis(presentedPx: Int, factor: Double, cap: Int): Int {
        val scaled = evenCeil(presentedPx * factor)
        val capped = minOf(scaled, cap)
        return if (presentedPx <= cap) maxOf(capped, presentedPx) else cap
    }

    /** Nearest even integer at or above the value (rounding must never shrink the canvas). */
    private fun evenCeil(value: Double): Int {
        val rounded = kotlin.math.ceil(value - 1e-9).toInt()
        return if (rounded % 2 == 0) rounded else rounded + 1
    }
}
