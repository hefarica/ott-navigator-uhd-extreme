package com.hfrc.ottnavigator.uhdextreme.qoe

import com.hfrc.ottnavigator.uhdextreme.qoe.api.QoeDispatcher
import com.hfrc.ottnavigator.uhdextreme.qoe.api.QoeDispatchStats
import com.hfrc.ottnavigator.uhdextreme.qoe.api.QoeSinkRegistry

/**
 * The app-side QoE runtime: one non-blocking [QoeDispatcher] over the sinks discovered through
 * [QoeSinkRegistry], plus the observer factory the playback controller uses.
 *
 * Wiring rules:
 * - discovery goes through `:qoe:api` (`ServiceLoader`); with no sink module installed the
 *   registry falls back to `NoopSink`, so the app always has a working, no-op pipeline and never
 *   needs a QoE feature flag or a null check;
 * - the observer only enqueues ([QoeDispatcherEmitter]); a slow or broken sink cannot add latency
 *   to the player (the dispatcher enforces its 256-event bound and 250 ms per-sink deadline);
 * - the app never imports a QoE backend type: backends register themselves through the
 *   `:qoe:api` service file.
 *
 * [close] stops the dispatcher; it is called from the foreground service teardown.
 */
class QoeRuntime(private val dispatcher: QoeDispatcher) : AutoCloseable {

    /** Current dispatcher counters (emitted/dropped/timeouts/failures). */
    val stats: QoeDispatchStats
        get() = dispatcher.stats

    /** Creates the observer the controller attaches to the player. */
    fun newObserver(
        sessionIdFactory: () -> String = { java.util.UUID.randomUUID().toString() },
        clockMs: () -> Long = { System.nanoTime() / 1_000_000L },
    ): QoePlayerObserver = QoePlayerObserver(
        emitter = QoeDispatcherEmitter(dispatcher),
        sessionIdFactory = sessionIdFactory,
        clockMs = clockMs,
    )

    override fun close() {
        dispatcher.close()
    }

    companion object {
        /**
         * Production wiring: discovers sinks with `:qoe:api` (NoopSink when no module is present)
         * and starts one dispatcher.
         */
        fun create(
            classLoader: ClassLoader = Thread.currentThread().contextClassLoader
                ?: QoeRuntime::class.java.classLoader,
        ): QoeRuntime = QoeRuntime(QoeDispatcher(QoeSinkRegistry.discover(classLoader)))
    }
}
