package com.hfrc.ottnavigator.uhdextreme.qoe.conviva

import java.util.concurrent.CopyOnWriteArrayList

/** One recorded sensor call: method name plus the exact arguments. */
internal data class SensorCall(val method: String, val args: List<Any?>)

/**
 * Recording [ConvivaSensor] for the wrapper tests. It exists without any Conviva class, which is
 * the point of the [ConvivaSensor] abstraction: the whole mapping is testable with no AAR.
 *
 * @param failOn method names that throw instead of recording, to prove failure isolation.
 */
internal class FakeConvivaSensor(
    private val failOn: Set<String> = emptySet(),
) : ConvivaSensor {

    private val recorded = CopyOnWriteArrayList<SensorCall>()

    val calls: List<SensorCall>
        get() = recorded.toList()

    private fun record(method: String, vararg args: Any?) {
        if (failOn.contains(method)) {
            throw IllegalStateException("fake sensor failure in " + method)
        }
        recorded.add(SensorCall(method, args.toList()))
    }

    override fun createSession(sessionId: String, content: ConvivaContent, customerKey: String) =
        record("createSession", sessionId, content, customerKey)

    override fun reportPlaybackStarted(variant: String, bitrateKbps: Int) =
        record("reportPlaybackStarted", variant, bitrateKbps)

    override fun reportVariantChanged(variant: String, bitrateKbps: Int, reason: String) =
        record("reportVariantChanged", variant, bitrateKbps, reason)

    override fun reportBufferLevel(bufferMs: Long) = record("reportBufferLevel", bufferMs)

    override fun reportRebufferStarted() = record("reportRebufferStarted")

    override fun reportRebufferEnded(rebufferMs: Long) = record("reportRebufferEnded", rebufferMs)

    override fun reportDroppedFrames(droppedFrames: Long) =
        record("reportDroppedFrames", droppedFrames)

    override fun reportError(code: String, category: String, fatal: Boolean) =
        record("reportError", code, category, fatal)

    override fun reportPlaybackFailed(message: String, error: ConvivaError) =
        record("reportPlaybackFailed", message, error)

    override fun reportSeek(fromMs: Long, toMs: Long) = record("reportSeek", fromMs, toMs)

    override fun reportPlaybackEnded(reason: String, watchedMs: Long) =
        record("reportPlaybackEnded", reason, watchedMs)

    override fun release() = record("release")
}
