package com.hfrc.ottnavigator.uhdextreme.qoe.api

import java.util.ServiceLoader
import java.util.concurrent.atomic.AtomicLong
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Registry of the QoE sinks that are present in this process.
 *
 * Discovery uses [ServiceLoader]: every QoE backend module ships
 * `META-INF/services/com.hfrc.ottnavigator.uhdextreme.qoe.api.QoeSink` with its implementation
 * class, and no other module needs to import that backend. When no module is present the
 * registry falls back to [NoopSink], so the player always has a sink to call.
 *
 * Isolation: a sink that throws is contained. [sinks] returns each real sink wrapped in an
 * [IsolatedQoeSink] that catches every `Throwable` per callback and counts the failure; the
 * caller keeps iterating and the remaining sinks still receive the event. A broken or missing
 * provider during discovery is logged and does not stop the registry from returning the sinks
 * that did load.
 */
class QoeSinkRegistry private constructor(private val loaded: List<QoeSink>) {

    /**
     * Raw sinks for the dispatcher.
     *
     * The dispatcher enforces its own failure and deadline isolation per sink, so it iterates
     * the raw list; wrapping here as well would hide the failure from its counters. Never empty:
     * a registry with nothing discovered holds [NoopSink].
     */
    internal val rawSinks: List<QoeSink> = if (loaded.isEmpty()) listOf(NoopSink) else loaded

    /**
     * Public sink list for callers that fan out themselves: every entry is isolated, and an
     * empty registry contains exactly [NoopSink].
     */
    val sinks: List<QoeSink> = if (loaded.isEmpty()) {
        listOf(NoopSink)
    } else {
        loaded.map { IsolatedQoeSink(it) }
    }

    /** Whether discovery found no provider and [NoopSink] is standing in. */
    val isFallback: Boolean = loaded.isEmpty()

    /** How many provider sinks were discovered through [ServiceLoader]. */
    val discoveredCount: Int = loaded.size

    /** Binary names of the discovered providers, in discovery order. */
    val discoveredSinkClasses: List<String> = loaded.map { it.javaClass.name }

    companion object {
        /**
         * Discovers sinks through [ServiceLoader] using [classLoader].
         *
         * A provider whose class fails to load produces a `ServiceConfigurationError`; it is
         * logged and the registry keeps the providers that loaded before it. Anything that goes
         * wrong during discovery leaves a working registry (worst case: [NoopSink]).
         */
        fun discover(
            classLoader: ClassLoader = Thread.currentThread().contextClassLoader
                ?: QoeSink::class.java.classLoader,
        ): QoeSinkRegistry {
            val found = ArrayList<QoeSink>()
            try {
                ServiceLoader.load(QoeSink::class.java, classLoader).forEach { found.add(it) }
            } catch (t: Throwable) {
                LOG.log(
                    Level.WARNING,
                    "QoE sink discovery failed after " + found.size + " provider(s)",
                    t,
                )
            }
            return QoeSinkRegistry(found)
        }

        /** A registry over exactly [sinks]; empty means [NoopSink] fallback. */
        fun of(sinks: List<QoeSink>): QoeSinkRegistry = QoeSinkRegistry(sinks.toList())

        /** A registry over exactly [sinks]; empty means [NoopSink] fallback. */
        fun of(vararg sinks: QoeSink): QoeSinkRegistry = of(sinks.toList())

        /** The explicit [NoopSink] fallback registry. */
        fun empty(): QoeSinkRegistry = QoeSinkRegistry(emptyList())

        private val LOG: Logger = Logger.getLogger("QoeSinkRegistry")
    }
}

/**
 * Per-sink failure isolation wrapper.
 *
 * Every callback is executed inside a `try/catch (Throwable)`: the failure is counted and
 * logged, and the exception never reaches the caller. The wrapper exists for callers that fan
 * out over [QoeSinkRegistry.sinks] themselves; the [QoeDispatcher] isolates failures itself so
 * its counters stay accurate.
 */
internal class IsolatedQoeSink(private val delegate: QoeSink) : QoeSink {

    private val failureCounter = AtomicLong()

    /** How many callbacks this wrapper has swallowed, for diagnostics and tests. */
    internal val failures: Long
        get() = failureCounter.get()

    private fun isolate(block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            failureCounter.incrementAndGet()
            LOG.log(Level.FINE, "QoE sink " + delegate.javaClass.name + " failed; isolated", t)
        }
    }

    override fun onSessionStart(sessionId: String, contentMeta: ContentMeta) =
        isolate { delegate.onSessionStart(sessionId, contentMeta) }

    override fun onPlaybackStart(variant: String, bitrateKbps: Int) =
        isolate { delegate.onPlaybackStart(variant, bitrateKbps) }

    override fun onVariantChanged(variant: String, bitrateKbps: Int, reason: String) =
        isolate { delegate.onVariantChanged(variant, bitrateKbps, reason) }

    override fun onBufferLevel(ms: Long) = isolate { delegate.onBufferLevel(ms) }

    override fun onRebufferStart() = isolate { delegate.onRebufferStart() }

    override fun onRebufferEnd(ms: Long) = isolate { delegate.onRebufferEnd(ms) }

    override fun onDroppedFrames(n: Long) = isolate { delegate.onDroppedFrames(n) }

    override fun onError(code: String, category: String, fatal: Boolean) =
        isolate { delegate.onError(code, category, fatal) }

    override fun onSeek(fromMs: Long, toMs: Long) = isolate { delegate.onSeek(fromMs, toMs) }

    override fun onSessionEnd(reason: String, watchedMs: Long) =
        isolate { delegate.onSessionEnd(reason, watchedMs) }

    private companion object {
        val LOG: Logger = Logger.getLogger("IsolatedQoeSink")
    }
}
