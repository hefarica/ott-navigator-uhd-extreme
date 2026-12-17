package com.hfrc.ottnavigator.uhdextreme.playback

/** Uses decoded frame and playback counters, never a constant buffer or a READY flag alone. */
internal class LiveProgress(private val stallMs: Long = 8_000L) {
    enum class Action { OK, REOPEN, STOP }
    private var anchor = -1L
    private var position = -1L
    private var frames = -1
    private var lastProgress = -1L
    private var restarts = 0
    private var healthySince = -1L

    fun reset() {
        anchor = -1L
        healthySince = -1L
        restarts = 0
    }

    fun sample(now: Long, eligible: Boolean, pos: Long, rendered: Int): Action {
        if (!eligible || anchor < 0 || pos < position || rendered < frames) {
            position = pos
            frames = rendered
            anchor = if (eligible) now else -1L
            healthySince = anchor
            lastProgress = now
            return Action.OK
        }
        if (pos > position && rendered > frames) {
            lastProgress = now
            position = pos
            frames = rendered
            if (now - healthySince >= 60_000L) restarts = 0
        }
        // The guard never opens media. The existing bounded, single-owner
        // recovery path independently requires stalled playback counters.
        val timeout = if (ApeLocal.frozen(now)) minOf(4000L,stallMs) else stallMs
        if (now - lastProgress < timeout) return Action.OK
        anchor = -1L
        return if (++restarts <= 2) Action.REOPEN else Action.STOP
    }
}
