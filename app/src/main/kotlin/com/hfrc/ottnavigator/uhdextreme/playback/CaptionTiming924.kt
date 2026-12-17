package com.hfrc.ottnavigator.uhdextreme.playback

/** Positive text delay reads the caption timeline at an earlier position.
 * The relative video control uses the same signed PCM setting as the existing A/V panel.
 */
internal object CaptionTiming924 {
    fun delayMs(value: Int) = value.coerceIn(-5000,5000)
    fun textPositionUs(positionUs: Long, delayMs: Int): Long =
        if (positionUs < 0L || delayMs == 0) positionUs
        else (positionUs - CaptionTiming924.delayMs(delayMs) * 1000L).coerceAtLeast(0L)
    fun manualAudioMs(oldAudioMs: Int, stepMs: Int, videoReference: Boolean, reset: Boolean): Int =
        if (reset) 0 else (oldAudioMs + if (videoReference) -stepMs else stepMs).coerceIn(-12000,12000)
}
