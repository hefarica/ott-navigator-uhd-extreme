package com.hfrc.ottnavigator.uhdextreme.playback.net

import com.hfrc.ottnavigator.uhdextreme.net.XtreamClient
import java.io.Closeable
import com.hfrc.ottnavigator.uhdextreme.net.ReglasHttp
import cristal.flujo.MarcaVps
import cristal.entrega.KrystalDeliverySelector
import android.os.SystemClock

import com.hfrc.ottnavigator.uhdextreme.net.TomaNet
import com.hfrc.ottnavigator.uhdextreme.net.Resource
import java.io.IOException
import java.io.InputStream
import java.net.URI

/**
 * The resilient HTTP engine used by the playback data source.
 *
 * One call to [open] performs the complete request attempt sequence:
 *
 * - 2xx -> returns a [ResilientHttpConnection]; Range requests are honoured and a server that
 *   ignores Range is byte-skipped to the requested position;
 * - **403** -> [UrlResilienceHooks.onForbidden] may rotate the URL/token; if it returns null the
 *   failure is raised. This hook is the only place a credential refresh can enter; the engine
 *   itself knows no credentials;
 * - **404** -> [UrlResilienceHooks.onNotFound] may return a re-resolved URL; otherwise it fails;
 * - **other 4xx** -> fails immediately (no retry);
 * - **5xx/timeout/network** -> retried with [HttpRetryPolicy] (exponential backoff + jitter from
 *   `Mechanics.Buffering.*`, ceiling included);
 * - one live connection when a [SingleConnectionLimiter] is shared (`max_connections = 1`): the
 *   permit is held from open until close.
 *
 * Cancellation is cooperative: [cancel] (called by the data source on close) stops a backoff
 * sleep, closes the in-flight socket and makes further attempts fail immediately. No URL, header
 * or credential is ever logged by this class.
 */
class ResilientHttpEngine(
    private val opener: HttpConnectionOpener = UrlConnectionHttpOpener(),
    private val policy: HttpRetryPolicy = HttpRetryPolicy(),
    private val hooks: UrlResilienceHooks = UrlResilienceHooks.NONE,
    private val limiter: SingleConnectionLimiter? = null,
    private val connectTimeoutMs: Int = XtreamClient.DEFAULT_CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = XtreamClient.DEFAULT_READ_TIMEOUT_MS,
    private val userAgent: String = DEFAULT_USER_AGENT,
    private val openFromZero: Boolean = false,
    private val reportRange: ((Int,Boolean,Boolean) -> Unit)? = null,
    /**
     * Configured headers for external playlists (Authorization, Referer, Cookie...). Read on
     * every attempt so a token refresh applies to the retry and to every subsequent segment.
     */
    private val headersProvider: () -> Map<String, String> = { emptyMap() },
) {
    @Volatile
    private var cancelled: Boolean = false

    /** Stop retries and interrupt a backoff sleep; called on data-source close. */
    fun cancel() {
        cancelled = true
    }

    fun open(url: String, position: Long, requestedLength: Long): ResilientHttpConnection {
        val dna = TomaNet.enabled
        val kind = TomaNet.classify(url,openFromZero)
        val permitRange = dna && TomaNet.range(url,kind,openFromZero)
        var ask = HttpRange.request(position,requestedLength,openFromZero || permitRange)
        if (dna && !permitRange) ask = null
        val limit = if (!dna) policy.maxRetries else if (openFromZero) minOf(1,kind.retries,policy.maxRetries) else kind.retries
        fun delay(retry: Int) {
            if(dna) TomaNet.retry(kind)
            sleepBackoff(retry,if(dna && kind==Resource.MEDIA && TomaNet.healthy) 500L else 4000L, dna)
        }
        val linear = openFromZero && kind == Resource.MEDIA
        val recovering = linear && policy.maxRetries == 0
        if (dna && recovering) TomaNet.retry(Resource.MEDIA)
        val connectMs = if (linear) limiter?.liveConnectBudget(connectTimeoutMs, recovering)
            ?: connectTimeoutMs else connectTimeoutMs
        val readMs = if (dna) kind.timeout else readTimeoutMs
        var currentUrl = url
        var retries = 0
        var redirects = 0
        while (true) {
            throwIfCancelled()
            val acquired = limiter?.acquire(connectTimeoutMs.toLong()) ?: true
            if (!acquired) {
                throw ResilientHttpException(
                    HttpFailure(HttpFailureKind.TIMEOUT, detail = "connection slot timeout"),
                )
            }
            var slotHeld = true
            var connection: HttpConnection? = null
            fun releaseSlot() {
                if (slotHeld) {
                    slotHeld = false
                    limiter?.release()
                }
            }
            try {
                val headers = if(dna) ReglasHttp.headers(kind,TomaNet.headers(kind,requestHeaders(null),ask)) else requestHeaders(ask)
                val requestAt = SystemClock.elapsedRealtime()
                // H3 is the ceiling. Linear TS also has a tighter freshness
                // deadline, exclusively while waiting for input.
                connection = if (linear && opener is UrlConnectionHttpOpener) {
                    opener.open(currentUrl, headers, connectMs, readMs, readTimeoutMs)
                } else opener.open(currentUrl, headers, connectMs, readMs)
                val status = connection.statusCode
                if(dna) TomaNet.status(status)
                val trace = connection.responseHeaders.entries.firstOrNull {
                    it.key.equals("X-Cristal-Trace",true)
                }?.value?.singleOrNull()
                MarcaVps.capture(trace,requestAt,SystemClock.elapsedRealtime(),status)
                if (status in 300..399) {
                    // Real Xtream panels route with a 302 to a tokenized CDN URL. Java's automatic
                    // follow can drop the custom request headers on a cross-host hop; follow the
                    // chain here instead, with the same headers and the shared connection permit.
                    val location = connection.responseHeaders.entries
                        .firstOrNull { it.key.equals("Location", ignoreCase = true) }
                        ?.value
                        ?.firstOrNull()
                    val from = currentUrl
                    try {
                        connection.close()
                    } catch (ignored: IOException) {
                        // Best effort.
                    }
                    connection = null
                    releaseSlot()
                    if (location.isNullOrBlank() || redirects >= MAX_REDIRECTS) {
                        throw ResilientHttpException(
                            HttpFailureClassifier.fromStatus(status),
                        )
                    }
                    currentUrl = URI(from).resolve(location).toString()
                    redirects++
                    continue
                }
                val validPartial = status == 206 && ask != null && HttpRange.matches(
                    connection.responseHeaders,position,requestedLength,connection.contentLength)
                reportRange?.invoke(status,ask != null,validPartial)
                // Optional Range on a fresh TS. The only fallback starts at byte zero.
                // Close the old body before acquiring the sole permit a second time.
                if ((openFromZero || permitRange) && ask != null && position == 0L && requestedLength < 0 &&
                    (status == 416 || status == 400 || status == 406 || status == 501 ||
                        status == 206 && !validPartial)) {
                    try { connection.close() } catch (_: IOException) { }
                    connection = null
                    releaseSlot()
                    ask = null
                    currentUrl = url
                    continue
                }
                if (status == 206 && !validPartial) throw IOException("Invalid partial media response")
                if (status in 200..299) {
                    val skip = if (status == 200) position.coerceAtLeast(0L) else 0L
                    val length = wireLength(connection, requestedLength, skip)
                    if (linear) limiter?.liveConnected()
                    return ResilientHttpConnection(
                        connection = connection,
                        url = currentUrl,
                        length = length,
                        skipBytes = skip,
                        limiter = limiter,
                    ).also { it.originalAddress = url }
                }
                val failure = HttpFailureClassifier.fromStatus(status)
                try {
                    connection.close()
                } catch (ignored: IOException) {
                    // Closing a failed response is best effort.
                }
                connection = null
                releaseSlot()
                if (dna && status in listOf(403,407,429)) throw ResilientHttpException(failure)
                when (failure.kind) {
                    HttpFailureKind.UNAUTHORIZED,
                    HttpFailureKind.FORBIDDEN,
                    -> {
                        val next = hooks.onForbidden?.resolve(currentUrl, retries)
                        if (next != null && retries < limit) {
                            currentUrl = next
                            retries++
                            continue
                        }
                        throw ResilientHttpException(failure)
                    }
                    HttpFailureKind.NOT_FOUND -> {
                        val next = hooks.onNotFound?.resolve(currentUrl, retries)
                        if (next != null && retries < limit) {
                            currentUrl = next
                            retries++
                            continue
                        }
                        throw ResilientHttpException(failure)
                    }
                    HttpFailureKind.SERVER_ERROR -> {
                        if (retries < limit) {
                            delay(retries)
                            retries++
                            continue
                        }
                        throw ResilientHttpException(failure)
                    }
                    else -> throw ResilientHttpException(failure)
                }
            } catch (e: ResilientHttpException) {
                try {
                    connection?.close()
                } catch (ignored: IOException) {
                    // Best effort.
                }
                releaseSlot()
                throw e
            } catch (e: IOException) {
                try {
                    connection?.close()
                } catch (ignored: IOException) {
                    // Best effort.
                }
                releaseSlot()
                val failure = HttpFailureClassifier.fromException(e)
                if (policy.shouldRetry(failure) && retries < limit) {
                    delay(retries)
                    retries++
                    continue
                }
                throw ResilientHttpException(failure, e)
            } catch (e: Exception) {
                try { connection?.close() } catch (_: Exception) { }
                releaseSlot()
                throw IOException("Media transport failed",e)
            }
        }
    }

    private fun requestHeaders(range: String?): Map<String, String> {
        val configured = try {
            headersProvider()
        } catch (t: Throwable) {
            emptyMap()
        }
        val headers = LinkedHashMap<String, String>()
        headers["User-Agent"] = configured["User-Agent"] ?: userAgent
        headers["Accept"] = configured["Accept"] ?: "*/*"
        // The real panel/CDN in G3 closed every response; an explicit close keeps exactly one
        // TCP connection and makes slot release deterministic.
        headers["Connection"] = "close"
        for ((name, value) in configured) {
            if (CONTROLLED.any { it.equals(name,true) }) continue
            if (name.equals("User-Agent",true) || name.equals("Accept",true)) continue
            headers[name] = value
        }
        if (range != null) {
            headers["Range"] = range
            headers["Accept-Encoding"] = "identity"
        } else if (openFromZero) headers["Accept-Encoding"] = "identity"
        else configured.entries.firstOrNull { it.key.equals("Accept-Encoding",true) }?.let {
            headers["Accept-Encoding"] = it.value
        }
        return headers
    }

    private fun wireLength(connection: HttpConnection, requestedLength: Long, skip: Long): Long {
        val available = when {
            connection.contentRangeStart != null && connection.contentLength >= 0 -> connection.contentLength
            connection.contentLength >= 0 -> (connection.contentLength - skip).coerceAtLeast(0L)
            else -> -1L
        }
        return when {
            requestedLength >= 0 -> if (available < 0) requestedLength else minOf(requestedLength, available)
            else -> available
        }
    }

    private fun sleepBackoff(retryIndex: Int, cap: Long, dna:Boolean) {
        val delayMs = if(dna) minOf(cap,250L shl retryIndex.coerceAtMost(4)) else policy.delayMs(retryIndex)
        val deadline = System.nanoTime() + delayMs * 1_000_000L
        while (!cancelled && System.nanoTime() < deadline) {
            val remainingMs = (deadline - System.nanoTime()) / 1_000_000L
            if (remainingMs <= 0) break
            try {
                Thread.sleep(minOf(remainingMs, CANCEL_POLL_MS))
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                cancelled = true
                break
            }
        }
        throwIfCancelled()
    }

    private fun throwIfCancelled() {
        if (cancelled) {
            throw ResilientHttpException(HttpFailure(HttpFailureKind.UNEXPECTED, detail = "cancelled"))
        }
    }

    companion object {
        /** The CDN observed in G3 answered HTTP 461 to a bare curl UA and worked with an IPTV UA. */
        const val DEFAULT_USER_AGENT: String = "okhttp/4.12.0"

        /** Legacy Media3 length sentinel: -1 means "unknown", never an unbounded buffer. */
        const val LENGTH_UNSET: Long = -1L

        /** Bounded 302 chain for Xtream → CDN redirects; a loop is a hard failure. */
        private const val MAX_REDIRECTS: Int = 5

        private val CONTROLLED = listOf("Range","Content-Range","Accept-Ranges","If-Range",
            "Connection","Content-Length","Transfer-Encoding","Accept-Encoding","Host","Keep-Alive")
        private const val CANCEL_POLL_MS: Long = 50L
    }
}

/**
 * One live HTTP body. The single-connection permit is released exactly once, on [close]; the
 * caller (Media3) always closes a data source.
 */
class ResilientHttpConnection internal constructor(
    private val connection: HttpConnection,
    val url: String,
    val length: Long,
    private val skipBytes: Long,
    private val limiter: SingleConnectionLimiter?,
) : Closeable {

    val responseHeaders: Map<String, List<String>>
        get() = connection.responseHeaders

    @Volatile
    private var closed: Boolean = false
    private var released: Boolean = false
    private var skipRemaining: Long = skipBytes
    internal var originalAddress: String = url
    private var observed: InputStream? = null
    private fun mediaInput(): InputStream {
        observed?.let { return it }
        val raw = connection.inputStream
        // Inspect only reads from the beginning. Never request an extra byte.
        val mime = responseHeaders.entries.firstOrNull { it.key.equals("Content-Type",true) }?.value?.firstOrNull()
        val input = if (skipBytes != 0L || (connection.contentRangeStart ?: 0L) != 0L) raw
            else KrystalDeliverySelector.wrap(originalAddress,mime,raw)
        observed = input
        return input
    }

    fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (closed) throw IOException("data source is closed")
        skipToPosition()
        return mediaInput().read(buffer, offset, length).also { if (TomaNet.enabled) TomaNet.received(it) }
    }

    // The signed Cristal reader calls this exact Kotlin internal JVM name.
    // Keep it independent of the chosen Gradle flavor and build type.
    @JvmName("availableBytes\$app_baseDebug")
    internal fun availableBytes(): Int = try {
        if (closed || skipRemaining > 0L) 0 else connection.inputStream.available().coerceAtLeast(0)
    } catch (_: IOException) { 0 }

    private fun skipToPosition() {
        if (skipRemaining <= 0L) return
        val scratch = ByteArray(SKIP_BUFFER_BYTES)
        while (skipRemaining > 0L) {
            val requested = minOf(skipRemaining, scratch.size.toLong()).toInt()
            val read = connection.inputStream.read(scratch, 0, requested)
            if (read < 0) throw IOException("server ignored Range and sent fewer bytes than the position")
            skipRemaining -= read
        }
    }

    override fun close() {
        if (!closed) {
            closed = true
            try {
                (observed ?: connection.inputStream).close()
            } catch (ignored: IOException) {
                // Best effort.
            } finally {
                try {
                    connection.close()
                } catch (ignored: IOException) {
                    // Best effort.
                }
            }
        }
        if (!released) {
            released = true
            limiter?.release()
        }
    }

    private companion object {
        const val SKIP_BUFFER_BYTES: Int = 8 * 1024
    }
}
