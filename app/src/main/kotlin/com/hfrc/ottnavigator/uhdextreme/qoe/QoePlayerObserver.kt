package com.hfrc.ottnavigator.uhdextreme.qoe

import com.hfrc.ottnavigator.uhdextreme.qoe.api.ContentMeta
import com.hfrc.ottnavigator.uhdextreme.qoe.api.QoeEvent
import com.hfrc.ottnavigator.uhdextreme.qoe.api.QoeRedactor
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Translates the player signals of one playback session into exactly one [QoeEvent] per real
 * transition, and emits them through a [QoeEventEmitter] (the non-blocking dispatcher).
 *
 * Lifecycle:
 * - [onChannelSelected] starts a session; if a session is open it ends first with
 *   [onChannelSelected]'s `endReason` (zap) and its measured watched time;
 * - [onPlaybackStarted] is emitted once per session (the first rendered frame);
 * - [onPlaybackStopped] ends the session once; repeated calls are ignored;
 * - a fatal error emits the error, then ends the session with reason `error`; later events for
 *   that session are ignored.
 *
 * Dedupe (the "exactly one event per real transition" requirement):
 * - repeated first-frame/ready notifications after playback started are ignored;
 * - a repeated variant with the same bitrate is ignored;
 * - a repeated identical buffer-level sample is ignored;
 * - a rebuffer start while already rebuffering (and an end while not) is ignored;
 * - dropped-frame counters are converted to deltas; non-positive deltas are ignored;
 * - a repeated identical error signature inside a session is ignored;
 * - a repeated stop/force-stop is ignored.
 *
 * Privacy: every string goes through [QoeRedactor.safeAssetName] before it becomes an event
 * field, so a URL with `user:password@` can never reach a sink (the asset name of a URL becomes
 * its last path segment).
 *
 * Failure isolation: [emit] catches any `Throwable` from the emitter, counts it and logs at FINE.
 * Player callbacks therefore never throw and a broken QoE path cannot fail playback.
 *
 * All methods are safe to call from the player thread; they only enqueue.
 */
class QoePlayerObserver(
    private val emitter: QoeEventEmitter,
    private val sessionIdFactory: () -> String = { UUID.randomUUID().toString() },
    private val clockMs: () -> Long = { System.nanoTime() / NANOS_PER_MILLI },
) : PlayerQoeSignals {

    private val lock = Any()
    private val failures = AtomicLong()
    private var session: SessionState? = null
    private var lastStandaloneErrorSignature: String? = null

    private class SessionState(
        val id: String,
        val startedAtMs: Long,
    ) {
        var playbackStarted: Boolean = false
        var variant: String = ""
        var bitrateKbps: Int = 0
        var lastBufferMs: Long? = null
        var rebuffering: Boolean = false
        var droppedFrames: Long = 0L
        var lastErrorSignature: String? = null
        var ended: Boolean = false
    }

    /** How many emitter calls failed and were swallowed. */
    val failureCount: Long
        get() = failures.get()

    /** Whether a session is currently open (started and not ended). */
    val isSessionActive: Boolean
        get() = synchronized(lock) { session?.ended == false }

    /** The current session id, or null when no session is open. */
    val currentSessionId: String?
        get() = synchronized(lock) { session?.takeIf { state -> !state.ended }?.id }

    override fun onChannelSelected(
        assetName: String,
        isLive: Boolean,
        streamType: String,
        drmType: String,
        endReason: String,
    ) {
        val content = ContentMeta(
            assetName = QoeRedactor.safeAssetName(assetName),
            isLive = isLive,
            durationMs = 0L,
            streamType = QoeRedactor.safeAssetName(streamType),
            drmType = QoeRedactor.safeAssetName(drmType),
        )
        val events = ArrayList<QoeEvent>(2)
        synchronized(lock) {
            session?.let { previous ->
                if (!previous.ended) {
                    previous.ended = true
                    events.add(
                        QoeEvent.SessionEnd(
                            reason = endReason.ifBlank { REASON_ZAP },
                            watchedMs = watchedMs(previous),
                        ),
                    )
                }
            }
            val state = SessionState(sessionIdFactory(), clockMs())
            session = state
            lastStandaloneErrorSignature = null
            events.add(QoeEvent.SessionStart(state.id, content))
        }
        emitAll(events)
    }

    override fun onPlaybackStarted(variant: String, bitrateKbps: Int) {
        val event = synchronized(lock) {
            val state = session ?: return@synchronized null
            if (state.ended || state.playbackStarted) return@synchronized null
            val safeVariant = QoeRedactor.safeAssetName(variant)
            state.playbackStarted = true
            state.variant = safeVariant
            state.bitrateKbps = bitrateKbps
            QoeEvent.PlaybackStart(safeVariant, bitrateKbps)
        }
        event?.let(::emit)
    }

    override fun onVariantChanged(variant: String, bitrateKbps: Int, reason: String) {
        val event = synchronized(lock) {
            val state = session ?: return@synchronized null
            if (state.ended || !state.playbackStarted) return@synchronized null
            val safeVariant = QoeRedactor.safeAssetName(variant)
            if (state.variant == safeVariant && state.bitrateKbps == bitrateKbps) {
                return@synchronized null
            }
            state.variant = safeVariant
            state.bitrateKbps = bitrateKbps
            QoeEvent.VariantChanged(safeVariant, bitrateKbps, QoeRedactor.safeAssetName(reason))
        }
        event?.let(::emit)
    }

    override fun onBufferLevel(ms: Long) {
        val event = synchronized(lock) {
            val state = session ?: return@synchronized null
            if (state.ended || !state.playbackStarted) return@synchronized null
            val level = ms.coerceAtLeast(0L)
            if (state.lastBufferMs == level) return@synchronized null
            state.lastBufferMs = level
            QoeEvent.BufferLevel(level)
        }
        event?.let(::emit)
    }

    override fun onRebufferingStarted() {
        val event = synchronized(lock) {
            val state = session ?: return@synchronized null
            if (state.ended || !state.playbackStarted || state.rebuffering) return@synchronized null
            state.rebuffering = true
            QoeEvent.RebufferStart
        }
        event?.let(::emit)
    }

    override fun onRebufferingEnded(ms: Long) {
        val event = synchronized(lock) {
            val state = session ?: return@synchronized null
            if (state.ended || !state.rebuffering) return@synchronized null
            state.rebuffering = false
            QoeEvent.RebufferEnd(ms.coerceAtLeast(0L))
        }
        event?.let(::emit)
    }

    override fun onDroppedFrames(cumulative: Long) {
        val event = synchronized(lock) {
            val state = session ?: return@synchronized null
            if (state.ended || !state.playbackStarted) return@synchronized null
            val delta = cumulative - state.droppedFrames
            if (delta <= 0L) return@synchronized null
            state.droppedFrames = cumulative
            QoeEvent.DroppedFrames(delta)
        }
        event?.let(::emit)
    }

    override fun onError(code: String, category: String, fatal: Boolean) {
        val safeCode = QoeRedactor.safeAssetName(code)
        val safeCategory = QoeRedactor.safeAssetName(category)
        val signature = safeCode + "|" + safeCategory + "|" + fatal
        val events = ArrayList<QoeEvent>(2)
        synchronized(lock) {
            val state = session
            if (state == null) {
                if (lastStandaloneErrorSignature != signature) {
                    lastStandaloneErrorSignature = signature
                    events.add(QoeEvent.Error(safeCode, safeCategory, fatal))
                }
                return@synchronized
            }
            if (state.ended) return@synchronized
            if (state.lastErrorSignature != signature) {
                state.lastErrorSignature = signature
                events.add(QoeEvent.Error(safeCode, safeCategory, fatal))
            }
            if (fatal) {
                state.ended = true
                events.add(QoeEvent.SessionEnd(REASON_ERROR, watchedMs(state)))
            }
        }
        emitAll(events)
    }

    override fun onSeek(fromMs: Long, toMs: Long) {
        val event = synchronized(lock) {
            val state = session ?: return@synchronized null
            if (state.ended || fromMs == toMs) return@synchronized null
            QoeEvent.Seek(fromMs, toMs)
        }
        event?.let(::emit)
    }

    override fun onPlaybackStopped(reason: String) {
        val event = synchronized(lock) {
            val state = session ?: return@synchronized null
            if (state.ended) return@synchronized null
            state.ended = true
            QoeEvent.SessionEnd(
                reason = reason.ifBlank { REASON_STOP },
                watchedMs = watchedMs(state),
            )
        }
        event?.let(::emit)
    }

    private fun watchedMs(state: SessionState): Long = (clockMs() - state.startedAtMs).coerceAtLeast(0L)

    private fun emitAll(events: List<QoeEvent>) {
        for (event in events) emit(event)
    }

    private fun emit(event: QoeEvent) {
        try {
            emitter.emit(event)
        } catch (t: Throwable) {
            failures.incrementAndGet()
            LOG.log(Level.FINE, "QoE emission failed; isolated from the player", t)
        }
    }

    private companion object {
        const val NANOS_PER_MILLI: Long = 1_000_000L
        const val REASON_ZAP: String = "zap"
        const val REASON_ERROR: String = "error"
        const val REASON_STOP: String = "stop"
        val LOG: Logger = Logger.getLogger("QoePlayerObserver")
    }
}
