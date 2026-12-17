package com.hfrc.ottnavigator.uhdextreme.qoe.otel

import com.hfrc.ottnavigator.uhdextreme.qoe.api.ContentMeta
import com.hfrc.ottnavigator.uhdextreme.qoe.api.QoeRedactor
import com.hfrc.ottnavigator.uhdextreme.qoe.api.QoeSink
import io.opentelemetry.api.trace.Span
import io.opentelemetry.api.trace.SpanKind
import io.opentelemetry.api.trace.StatusCode
import io.opentelemetry.api.trace.Tracer
import io.opentelemetry.context.Context

/**
 * [QoeSink] implementation that maps every QoE callback to an OpenTelemetry span.
 *
 * Span model (all attributes are project-local `media.*` names, not a stable semconv claim):
 * - one long `media.session` span per playback session, started by [onSessionStart] and ended by
 *   [onSessionEnd]; it carries the session identity/content metadata on start and the watched
 *   time, end reason, rebuffer flag, dropped-frame total and last error on end;
 * - one short `media.segment` span per playback/variant/buffer/rebuffer/frames/error/seek event,
 *   parented to the active `media.session` span, discriminated by the project-local
 *   `media.event` attribute.
 *
 * Privacy: the sink re-applies [QoeRedactor] on the session id and the asset name before they
 * become attributes, so a URL with `user:password@` can never reach the collector. `:qoe:api`
 * already keeps URLs out of the event model; this is the second layer the contract asks for.
 *
 * Threading: the [QoeSink] callbacks are expected from the QoE dispatcher; the sink synchronizes
 * its own session state so a caller that fans out directly is still safe.
 */
class OtelQoeSink(private val tracer: Tracer) : QoeSink {

    private val lock = Any()
    private var activeSession: ActiveSession? = null

    private class ActiveSession(
        val span: Span,
    ) {
        var rebufferSeen: Boolean = false
        var rebufferedMs: Long = 0L
        var droppedFrames: Long = 0L
        var errorSeen: Boolean = false
        var lastErrorCode: String = ""
        var lastErrorCategory: String = ""
        var lastErrorFatal: Boolean = false
    }

    override fun onSessionStart(sessionId: String, contentMeta: ContentMeta) {
        val safeSessionId = QoeRedactor.safeAssetName(sessionId)
        val safeAssetName = QoeRedactor.safeAssetName(contentMeta.assetName)
        synchronized(lock) {
            activeSession?.let { previous ->
                // A new session before the old one ended: close the old one explicitly instead
                // of leaking an open span.
                endSessionLocked(previous, "interrupted", 0L)
            }
            val span = tracer.spanBuilder(SPAN_SESSION)
                .setSpanKind(SpanKind.INTERNAL)
                .setAttribute(MediaQoeAttributes.SESSION_ID, safeSessionId)
                .setAttribute(MediaQoeAttributes.ASSET_NAME, safeAssetName)
                .setAttribute(MediaQoeAttributes.STREAM_TYPE, contentMeta.streamType)
                .setAttribute(MediaQoeAttributes.ASSET_LIVE, contentMeta.isLive)
                .setAttribute(MediaQoeAttributes.ASSET_DURATION_MS, contentMeta.durationMs)
                .setAttribute(MediaQoeAttributes.DRM_TYPE, contentMeta.drmType)
                .startSpan()
            activeSession = ActiveSession(span)
        }
    }

    override fun onPlaybackStart(variant: String, bitrateKbps: Int) {
        val builder = segmentBuilder("playback.start")
            .setAttribute(MediaQoeAttributes.VARIANT, QoeRedactor.safeAssetName(variant))
            .setAttribute(MediaQoeAttributes.BITRATE_KBPS, bitrateKbps.toLong())
        startAndEnd(builder)
    }

    override fun onVariantChanged(variant: String, bitrateKbps: Int, reason: String) {
        val builder = segmentBuilder("variant.changed")
            .setAttribute(MediaQoeAttributes.VARIANT, QoeRedactor.safeAssetName(variant))
            .setAttribute(MediaQoeAttributes.BITRATE_KBPS, bitrateKbps.toLong())
            .setAttribute(MediaQoeAttributes.VARIANT_REASON, QoeRedactor.safeAssetName(reason))
        startAndEnd(builder)
    }

    override fun onBufferLevel(ms: Long) {
        val builder = segmentBuilder("buffer.level")
            .setAttribute(MediaQoeAttributes.BUFFER_MS, ms)
        startAndEnd(builder)
    }

    override fun onRebufferStart() {
        synchronized(lock) {
            activeSession?.rebufferSeen = true
        }
        val builder = segmentBuilder("rebuffer.start")
            .setAttribute(MediaQoeAttributes.REBUFFERED, true)
        startAndEnd(builder)
    }

    override fun onRebufferEnd(ms: Long) {
        synchronized(lock) {
            activeSession?.rebufferedMs = (activeSession?.rebufferedMs ?: 0L) + ms
        }
        val builder = segmentBuilder("rebuffer.end")
            .setAttribute(MediaQoeAttributes.REBUFFER_MS, ms)
        startAndEnd(builder)
    }

    override fun onDroppedFrames(n: Long) {
        synchronized(lock) {
            activeSession?.droppedFrames = (activeSession?.droppedFrames ?: 0L) + n
        }
        val builder = segmentBuilder("dropped.frames")
            .setAttribute(MediaQoeAttributes.DROPPED_FRAMES, n)
        startAndEnd(builder)
    }

    override fun onError(code: String, category: String, fatal: Boolean) {
        val safeCode = QoeRedactor.safeAssetName(code)
        val safeCategory = QoeRedactor.safeAssetName(category)
        synchronized(lock) {
            activeSession?.let { session ->
                session.errorSeen = true
                session.lastErrorCode = safeCode
                session.lastErrorCategory = safeCategory
                session.lastErrorFatal = fatal
                session.span.setStatus(StatusCode.ERROR, safeCode)
            }
        }
        val builder = segmentBuilder("error")
            .setAttribute(MediaQoeAttributes.ERROR_CODE, safeCode)
            .setAttribute(MediaQoeAttributes.ERROR_CATEGORY, safeCategory)
            .setAttribute(MediaQoeAttributes.ERROR_FATAL, fatal)
        startAndEnd(builder)
    }

    override fun onSeek(fromMs: Long, toMs: Long) {
        val builder = segmentBuilder("seek")
            .setAttribute(MediaQoeAttributes.SEEK_FROM, fromMs)
            .setAttribute(MediaQoeAttributes.SEEK_TO, toMs)
        startAndEnd(builder)
    }

    override fun onSessionEnd(reason: String, watchedMs: Long) {
        synchronized(lock) {
            val session = activeSession ?: return
            activeSession = null
            endSessionLocked(session, reason, watchedMs)
        }
    }

    private fun endSessionLocked(session: ActiveSession, reason: String, watchedMs: Long) {
        val span = session.span
        span.setAttribute(MediaQoeAttributes.WATCHED_MS, watchedMs)
        span.setAttribute(MediaQoeAttributes.END_REASON, QoeRedactor.safeAssetName(reason))
        span.setAttribute(MediaQoeAttributes.REBUFFERED, session.rebufferSeen)
        span.setAttribute(MediaQoeAttributes.REBUFFER_MS, session.rebufferedMs)
        span.setAttribute(MediaQoeAttributes.DROPPED_FRAMES, session.droppedFrames)
        if (session.errorSeen) {
            span.setAttribute(MediaQoeAttributes.ERROR_CODE, session.lastErrorCode)
            span.setAttribute(MediaQoeAttributes.ERROR_CATEGORY, session.lastErrorCategory)
            span.setAttribute(MediaQoeAttributes.ERROR_FATAL, session.lastErrorFatal)
            span.setStatus(StatusCode.ERROR, session.lastErrorCode)
        }
        span.end()
    }

    /**
     * A `media.segment` builder parented to the active session span (or root when the event
     * arrives outside a session).
     */
    private fun segmentBuilder(event: String): io.opentelemetry.api.trace.SpanBuilder {
        val parent = synchronized(lock) {
            activeSession?.let { Context.current().with(it.span) } ?: Context.current()
        }
        return tracer.spanBuilder(SPAN_SEGMENT)
            .setParent(parent)
            .setSpanKind(SpanKind.INTERNAL)
            .setAttribute(MediaQoeAttributes.EVENT, event)
    }

    private fun startAndEnd(builder: io.opentelemetry.api.trace.SpanBuilder) {
        builder.startSpan().end()
    }

    companion object {
        /** Span name of the per-session span. */
        const val SPAN_SESSION: String = "media.session"

        /** Span name of the short per-event spans. */
        const val SPAN_SEGMENT: String = "media.segment"
    }
}
