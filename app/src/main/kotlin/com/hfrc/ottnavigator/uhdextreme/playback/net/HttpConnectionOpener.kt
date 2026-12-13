package com.hfrc.ottnavigator.uhdextreme.playback.net

import java.io.ByteArrayInputStream
import java.io.Closeable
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
    ): HttpConnection {
        val connection = prepared?.invoke(url) ?: (URL(url).openConnection() as? HttpURLConnection)
            ?: throw IOException("the URL did not open an HTTP connection")
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = readTimeoutMs
            // Redirects are followed by ResilientHttpEngine itself so the same User-Agent/Accept/
            // custom headers and the single-connection permit are preserved across the 302 chain.
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            for ((name, value) in headers) connection.setRequestProperty(name, value)
            connection.connect()
            val status = connection.responseCode
            val stream = if (status in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream ?: ByteArrayInputStream(ByteArray(0))
            }
            val contentLength = connection.getHeaderField("Content-Length")?.toLongOrNull() ?: -1L
            val contentRangeStart = parseContentRangeStart(connection.getHeaderField("Content-Range"))
            val responseHeaders: Map<String, List<String>> = connection.headerFields
                .filterKeys { it != null }
                .mapValues { it.value ?: emptyList() }
            return object : HttpConnection {
                override val requestUrl: String = url
                override val statusCode: Int = status
                override val contentLength: Long = contentLength
                override val contentRangeStart: Long? = contentRangeStart
                override val responseHeaders: Map<String, List<String>> = responseHeaders
                override val inputStream: InputStream = stream

                override fun close() {
                    try {
                        stream.close()
                    } finally {
                        connection.disconnect()
                    }
                }
            }
        } catch (e: Exception) {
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
