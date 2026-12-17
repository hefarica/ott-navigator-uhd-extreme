package com.hfrc.ottnavigator.uhdextreme.playback

import com.hfrc.ottnavigator.uhdextreme.playback.net.ResilientHttpException
import java.io.EOFException
import java.net.ProtocolException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

internal class StaleLiveTransport : java.io.IOException("stale live transport")

/** Only for a selected live channel. Authentication errors never enter the fast loop. */
internal enum class LiveFault { NETWORK, STALE, SERVICE, DENIED, OTHER }

internal object LiveReconnect {
    fun classify(error: Throwable, http: Int?, ioCode: Int): LiveFault {
        val causes = generateSequence(error) { it.cause }.take(12).toList()
        if (causes.any { it is SSLException }) return LiveFault.DENIED
        // Android may throw before returning the HTTP status. Do not change the proxy,
        // credentials, headers, endpoint or connection count. Cool down on this response.
        if (causes.any { it is ProtocolException && it.message.orEmpty().contains("HTTP_PROXY_AUTH") &&
                it.message.orEmpty().contains("407") && it.message.orEmpty().contains("not using proxy") }) {
            return LiveFault.SERVICE
        }
        if (http != null) return when (http) {
            408, in 500..599 -> LiveFault.NETWORK
            404 -> LiveFault.OTHER
            in 400..499 -> LiveFault.DENIED
            else -> LiveFault.OTHER
        }
        if (causes.any { it is StaleLiveTransport }) return LiveFault.STALE
        if (causes.any { it is UnknownHostException || it is SocketException || it is SocketTimeoutException ||
                it is EOFException || it is ResilientHttpException && it.failure.kind.name in setOf("NETWORK","TIMEOUT") })
            return LiveFault.NETWORK
        return if (ioCode == 2001 || ioCode == 2002) LiveFault.NETWORK else LiveFault.OTHER
    }

    fun delayMs(attempt: Int, minimum: Long = 0L): Long = maxOf(minimum, when (attempt) {
        1 -> 0L
        2 -> 250L
        3 -> 750L
        4 -> 1500L
        5 -> 2500L
        in 6..10 -> 4000L
        else -> 8000L
    })

    fun serviceWait(consecutive: Int) = when (consecutive) {
        1 -> 8_000L
        2 -> 15_000L
        else -> 30_000L
    }
    // Bound idle time after completion, never overlap an outstanding media request.
    fun idle(backoff: Long, attempt: Int, reserve: Long, b: BufferPolicy?): Long {
        val floor = b?.minMs ?: 15000
        val fast = b?.fastRetries ?: 3
        return minOf(backoff,when {
            attempt <= fast && reserve < floor -> 500L
            else -> 1000L
        })
    }

    // Only the Android "407 while not using proxy" transport anomaly. A real
    // HTTP challenge is DENIED. Allow one quick retry, then cool down normally.
    fun cooldown(consecutive: Int, reserve: Long, b: BufferPolicy?): Long {
        if (consecutive > 1 || b == null) return 1000L
        val slack = reserve - b.resumeMs - b.stallMs
        return minOf(1000L,maxOf(350L,slack/3))
    }

    // The prewarm trigger is early. A socket timeout shorter than one profile
    // segment can turn a bursty, healthy provider into a reconnect loop.
    fun readWindow(b: BufferPolicy?): Int = if (b == null) 4500
        else (b.segmentMs + b.stallMs).coerceIn(4500,6500)

    fun shouldPrime(ts: Boolean, playing: Boolean, reserveMs: Long) = ts && playing && reserveMs > 800
    fun waitForReturn(offline: Boolean, deadline: Long, now: Long): Long = when {
        offline -> 1250L
        deadline > now -> minOf(1250L, deadline - now)
        else -> 0
    }
}

/** BUFFERING after first frame can stop with a partial queue and no new packets. */
internal class LiveBufferWatch {
    private var since = -1L
    private var position = 0L
    private var level = 0L
    fun reset() { since = -1L }
    fun expired(now: Long, stalled: Boolean, pos: Long, reserve: Long): Boolean {
        if (!stalled) { reset(); return false }
        if (since < 0 || pos > position || reserve >= level + 100L) {
            since = now
            position = pos
            level = reserve
        }
        return now - since >= 5_000L
    }
}
