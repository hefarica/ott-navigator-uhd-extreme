package com.hfrc.ottnavigator.uhdextreme.net

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** One HTTP response as the client consumes it. */
data class HttpResponse(
    val status: Int,
    val body: String,
    val contentType: String?,
)

/**
 * The HTTP seam: a single attempt, no retry logic.
 *
 * Retry policy belongs to [XtreamClient] so tests can prove the retry count with a fake
 * transport. URLs can contain credentials (the Xtream GET style does), so nothing here logs a URL:
 * errors carry a status code and a short reason only.
 */
interface HttpTransport {
    fun get(
        url: String,
        headers: Map<String, String>,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        maxBodyBytes: Int,
    ): HttpResponse
}

/** `HttpURLConnection` implementation, available on Android API 21 and on the JVM test runner. */
class UrlConnectionHttpTransport : HttpTransport {

    override fun get(
        url: String,
        headers: Map<String, String>,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        maxBodyBytes: Int,
    ): HttpResponse {
        var connection: HttpURLConnection? = null
        try {
            val parsed = URL(url)
            if (parsed.protocol != "http" && parsed.protocol != "https") {
                throw IngestException.invalidBaseUrl("unsupported protocol " + parsed.protocol)
            }
            connection = parsed.openConnection() as? HttpURLConnection
                ?: throw IngestException.transport("the URL did not open an HTTP connection")
            connection.requestMethod = "GET"
            connection.connectTimeout = connectTimeoutMs
            val dna = TomaNet.enabled
            connection.readTimeout = if (dna) Resource.API.timeout else readTimeoutMs
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("Accept", "application/json, application/xml, text/xml, audio/x-mpegurl, */*")
            connection.setRequestProperty("User-Agent", USER_AGENT)
            val outgoing = if(dna) ReglasHttp.headers(Resource.API,TomaNet.headers(Resource.API,headers)) else headers
            for ((name, value) in outgoing) connection.setRequestProperty(name, value)

            val status = connection.responseCode
            if (dna) TomaNet.status(status)
            val stream: InputStream = if (status in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }
            val body = readBounded(if (dna && stream != null) TomaNet.decode(stream,connection.contentEncoding) else stream, maxBodyBytes)
            val contentType = connection.contentType
            return HttpResponse(status, body, contentType)
        } catch (e: IngestException) {
            throw e
        } catch (e: IOException) {
            throw IngestException.transport("network failure: " + (e.message ?: e.javaClass.simpleName), e)
        } finally {
            connection?.disconnect()
        }
    }

    private fun readBounded(stream: InputStream?, maxBodyBytes: Int): String {
        if (stream == null) return ""
        stream.use { input ->
            val buffer = ByteArrayOutputStream()
            val chunk = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = input.read(chunk)
                if (read < 0) break
                total += read
                if (total > maxBodyBytes) {
                    throw IngestException.transport("response body exceeds " + maxBodyBytes + " bytes")
                }
                buffer.write(chunk, 0, read)
            }
            return buffer.toString(Charsets.UTF_8.name())
        }
    }

    private companion object {
        const val USER_AGENT: String = "OTTNavigatorUHD/0.1 (Android)"
    }
}
