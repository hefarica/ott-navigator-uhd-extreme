package com.hfrc.ottnavigator.uhdextreme.module.shaders

/**
 * Static visual tuning for the two render paths.
 *
 * These are implementation taste values (sharpen strength, deband sigma, tone-map gain), not
 * policy: every ceiling/threshold that decides whether a chain may run lives in the mechanics
 * contract ([com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics.Shader]). They are marked
 * here once so no call site invents its own number, and they stay static until a device can
 * measure the real frame times (device execution is BLOCKED).
 */
object ShaderTuning {
    /** CAS-style sharpen strength on the Media3 path. */
    const val CAS_STRENGTH: Float = 0.35f

    /** RCAS-style sharpen strength on the Media3 path. */
    const val RCAS_STRENGTH: Float = 0.5f

    /** Detail-synthesis strength on the Media3 path. */
    const val DETAIL_STRENGTH: Float = 0.25f

    /** Deband sigma on the Media3 path. */
    const val DEBAND_SIGMA: Float = 0.6f

    /** Linear gain for the PQ -> HLG matrix approximation. */
    const val TONE_MAP_HLG_GAIN: Float = 0.1f

    /** Linear gain for the PQ -> HDR10 matrix approximation. */
    const val TONE_MAP_HDR10_GAIN: Float = 0.4f

    /** CAS strength handed to the FFmpeg `cas` filter on the mpv path. */
    const val MPV_CAS_STRENGTH: String = "0.5"
}
