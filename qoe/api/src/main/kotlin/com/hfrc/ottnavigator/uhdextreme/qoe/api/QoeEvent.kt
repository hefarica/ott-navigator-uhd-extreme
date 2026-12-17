package com.hfrc.ottnavigator.uhdextreme.qoe.api

/**
 * Typed model of every QoE callback.
 *
 * It mirrors [QoeSink] one-to-one and exists so the dispatcher (and the tests' fake sink) can
 * carry an event as a value and assert an exact ordered sequence without depending on call
 * counting. Production callers dispatch events; the dispatcher maps each event to exactly one
 * sink callback through [accept].
 *
 * Privacy: the model has no URL, MAC address, IP address or device identifier field. Strings
 * such as [SessionStart.sessionId], [VariantChanged.reason] or [Error.code] are opaque labels
 * produced by the app, never addresses of the device.
 */
sealed interface QoeEvent {
    data class SessionStart(
        val sessionId: String,
        val contentMeta: ContentMeta,
    ) : QoeEvent

    data class PlaybackStart(
        val variant: String,
        val bitrateKbps: Int,
    ) : QoeEvent

    data class VariantChanged(
        val variant: String,
        val bitrateKbps: Int,
        val reason: String,
    ) : QoeEvent

    data class BufferLevel(
        val ms: Long,
    ) : QoeEvent

    data object RebufferStart : QoeEvent

    data class RebufferEnd(
        val ms: Long,
    ) : QoeEvent

    data class DroppedFrames(
        val n: Long,
    ) : QoeEvent

    data class Error(
        val code: String,
        val category: String,
        val fatal: Boolean,
    ) : QoeEvent

    data class Seek(
        val fromMs: Long,
        val toMs: Long,
    ) : QoeEvent

    data class SessionEnd(
        val reason: String,
        val watchedMs: Long,
    ) : QoeEvent
}

/**
 * Maps one [QoeEvent] to exactly one [QoeSink] callback.
 *
 * The `when` is exhaustive on purpose: adding an event without a matching callback is a compile
 * error.
 */
internal fun QoeSink.accept(event: QoeEvent) {
    when (event) {
        is QoeEvent.SessionStart -> onSessionStart(event.sessionId, event.contentMeta)
        is QoeEvent.PlaybackStart -> onPlaybackStart(event.variant, event.bitrateKbps)
        is QoeEvent.VariantChanged -> onVariantChanged(event.variant, event.bitrateKbps, event.reason)
        is QoeEvent.BufferLevel -> onBufferLevel(event.ms)
        is QoeEvent.RebufferStart -> onRebufferStart()
        is QoeEvent.RebufferEnd -> onRebufferEnd(event.ms)
        is QoeEvent.DroppedFrames -> onDroppedFrames(event.n)
        is QoeEvent.Error -> onError(event.code, event.category, event.fatal)
        is QoeEvent.Seek -> onSeek(event.fromMs, event.toMs)
        is QoeEvent.SessionEnd -> onSessionEnd(event.reason, event.watchedMs)
    }
}
