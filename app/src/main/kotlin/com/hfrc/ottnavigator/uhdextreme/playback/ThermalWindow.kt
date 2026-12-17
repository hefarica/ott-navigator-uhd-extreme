package com.hfrc.ottnavigator.uhdextreme.playback

/**
 * Telemetry only. The caller supplies elapsedRealtime() in milliseconds
 * and the current Android thermal status. Retain this instance across tunes.
 * Reports sustained heat only. This class has no rendering or playback controls.
 * Each reading starts or extends a run. Missing time never extends a run.
 */
internal class ThermalWindow {
    private var lastMs = -1L
    private var hotSince = -1L
    private var coolSince = -1L
    private var heatReported = false

    val sustained: Boolean get() = heatReported
    val hotMs: Long get() = if (hotSince < 0L) 0L else lastMs - hotSince
    val coolMs: Long get() = if (coolSince < 0L) 0L else lastMs - coolSince

    fun sample(now: Long, status: Int): Boolean {
        if (now < 0L || status !in 0..6) {
            lastMs = -1L
            hotSince = -1L
            coolSince = -1L
            return sustained
        }
        val continuous = lastMs >= 0L && now >= lastMs && now - lastMs <= MAX_GAP_MS
        lastMs = now
        if (status >= SEVERE) {
            coolSince = -1L
            if (!continuous || hotSince < 0L) hotSince = now
            if (hotMs >= SUSTAINED_MS) heatReported = true
        } else {
            hotSince = -1L
            if (!continuous || coolSince < 0L) coolSince = now
            if (coolMs >= RECOVER_MS) heatReported = false
        }
        return sustained
    }

    private companion object {
        const val SEVERE = 3
        const val SUSTAINED_MS = 30_000L
        const val RECOVER_MS = 60_000L
        const val MAX_GAP_MS = 5_000L
    }
}
