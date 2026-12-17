package com.hfrc.ottnavigator.uhdextreme.playback

/**
 * Mobile limits derived from the design map in APE grain-x v1.0.1.
 * The unit conversion is specific to this five-sample SDR shader.
 * No claim about server FFmpeg execution, channel class or delivered bitrate.
 */
internal data class GrainX(val id: String, val floor: Double, val spatial: Float, val sharp: Float) {
    init {
        require(id in setOf("G0_clean","G1_light","G2_heavy","G3_upscale"))
        require(floor in 0.001..1.0 && spatial in 0f..3f && sharp in 0f..0.5f)
    }
    fun amount(limit: Float) = minOf(limit,spatial*0.16f)
    fun detail(limit: Float) = minOf(limit,sharp)
    fun bpp(averageBitrate: Int, width: Int, height: Int, ptsFps: Double): Double? {
        if (averageBitrate <= 0 || width <= 0 || height <= 0 || !ptsFps.isFinite() || ptsFps <= 0) return null
        return averageBitrate / (width.toDouble()*height*ptsFps)
    }
    fun verdict(bpp: Double?) = when {
        bpp == null || !bpp.isFinite() || bpp <= 0.0 -> "NO_DATA"
        bpp < floor -> "GRAIN_RISK"
        else -> "OK"
    }
}
