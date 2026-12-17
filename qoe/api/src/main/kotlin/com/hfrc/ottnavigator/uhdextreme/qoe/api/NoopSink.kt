package com.hfrc.ottnavigator.uhdextreme.qoe.api

/**
 * The sink used when no QoE module is present.
 *
 * It keeps the dispatcher and the player code branch-free: there is always at least one sink,
 * and its callbacks are empty. Never remove it; losing it would force null checks into the
 * player path.
 */
object NoopSink : QoeSink {
    override fun onSessionStart(sessionId: String, contentMeta: ContentMeta) = Unit

    override fun onPlaybackStart(variant: String, bitrateKbps: Int) = Unit

    override fun onVariantChanged(variant: String, bitrateKbps: Int, reason: String) = Unit

    override fun onBufferLevel(ms: Long) = Unit

    override fun onRebufferStart() = Unit

    override fun onRebufferEnd(ms: Long) = Unit

    override fun onDroppedFrames(n: Long) = Unit

    override fun onError(code: String, category: String, fatal: Boolean) = Unit

    override fun onSeek(fromMs: Long, toMs: Long) = Unit

    override fun onSessionEnd(reason: String, watchedMs: Long) = Unit
}
