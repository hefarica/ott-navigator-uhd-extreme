package com.hfrc.ottnavigator.uhdextreme.playback.net

import java.io.ByteArrayInputStream
import java.io.Closeable

import com.hfrc.ottnavigator.uhdextreme.net.TomaNet
import com.hfrc.ottnavigator.uhdextreme.net.Resource
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** One open HTTP response, reduced to what the resilient engine and Media3 need. */
interface HttpConnection : Closeable {
    val requestUrl: String
    val statusCode: Int

    /** `Content-Length` when present, else -1 when the server did not declare it. */
    val contentLength: Long

    /** Start offset from a `Content-Range: bytes start-end/total` header, or null. */
    val contentRangeStart: Long?

    val responseHeaders: Map<String, List<String>>
    val inputStream: InputStream
}

/** The seam tests and production use to perform one HTTP GET. */
interface HttpConnectionOpener {
    fun open(
        url: String,
        headers: Map<String, String>,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
    ): HttpConnection
}

/** Production implementation on top of [HttpURLConnection] (works on Android and on the JVM). */
class UrlConnectionHttpOpener(
    private val prepared: ((String) -> HttpURLConnection?)? = null
) : HttpConnectionOpener {

    override fun open(
        url: String,
        headers: Map<String, String>,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
    ): HttpConnection = open(url, headers, connectTimeoutMs, readTimeoutMs, 0)

    fun open(
        url: String, headers: Map<String,String>, connectTimeoutMs: Int,
        readTimeoutMs: Int, quietMs: Int,
    ): HttpConnection {
        val connection = prepared?.invoke(url) ?: (URL(url).openConnection() as? HttpURLConnection)
            ?: throw IOException("the URL did not open an HTTP connection")
        val watch = if (quietMs in 1 until readTimeoutMs) {
            LiveReadWatch(quietMs) { connection.disconnect() }
        } else null
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = connectTimeoutMs
            // Some HTTP stacks serialize disconnect() behind a blocking read.
            // In the serial live TS path enforce the same freshness deadline
            // on the socket itself, within the H3 transport ceiling.
            connection.readTimeout = if (watch != null) quietMs else readTimeoutMs
            // Redirects are followed by ResilientHttpEngine itself so the same User-Agent/Accept/
            // custom headers and the single-connection permit are preserved across the 302 chain.
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            for ((name, value) in headers) connection.setRequestProperty(name, value)
            connection.connect()
            watch?.begin()
            // Never turn an explicit denial or a TLS error into a transient retry.
            val status = connection.responseCode
            if (status in 400..499) watch?.close() else watch?.finish()
            val stream = if (status in 200..299) {
                if (TomaNet.enabled && headers["Accept-Encoding"] != "identity")
                    TomaNet.decode(connection.inputStream,connection.contentEncoding) else connection.inputStream
            } else {
                connection.errorStream ?: ByteArrayInputStream(ByteArray(0))
            }
            val contentLength = if (TomaNet.enabled && connection.contentEncoding!=null && connection.contentEncoding!="identity") -1L else connection.getHeaderField("Content-Length")?.toLongOrNull() ?: -1L
            val contentRangeStart = parseContentRangeStart(connection.getHeaderField("Content-Range"))
            val responseHeaders: Map<String, List<String>> = connection.headerFields
                .filterKeys { it != null }
                .mapValues { it.value ?: emptyList() }
            val measured = TomaNet.enabled
            if (measured) TomaNet.opened()
            return object : HttpConnection {
                private val closing = java.util.concurrent.atomic.AtomicBoolean()
                override val requestUrl: String = url
                override val statusCode: Int = status
                override val contentLength: Long = contentLength
                override val contentRangeStart: Long? = contentRangeStart
                override val responseHeaders: Map<String, List<String>> = responseHeaders
                override val inputStream: InputStream = watch?.observe(stream) ?: stream

                override fun close() {
                    if (!closing.compareAndSet(false,true)) return
                    watch?.close()
                    if (measured) TomaNet.closed()
                    try {
                        stream.close()
                    } finally {
                        connection.disconnect()
                    }
                }
            }
        } catch (e: Exception) {
            watch?.close()
            try { connection.disconnect() } catch (_: Exception) { }
            throw e
        }
    }

    private fun parseContentRangeStart(header: String?): Long? {
        if (header == null) return null
        // bytes 1234-5678/99999
        val match = Regex("^bytes\\s+(\\d+)-(\\d+)/(\\d+|\\*)$").matchEntire(header.trim()) ?: return null
        return match.groupValues[1].toLongOrNull()
    }
}
