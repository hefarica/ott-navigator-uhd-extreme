package com.hfrc.ottnavigator.uhdextreme.net

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MetadataClientTest {

    private val credentials = XtreamCredentials("http://panel.example", "demo", "demo")

    @Test
    fun `returns the tolerant document on a 200 response`() {
        val client = MetadataClient(
            credentials,
            transport = FakeTransport(response = HttpResponse(200, MetadataParserTest.FULL_DOCUMENT, "application/json")),
        )
        val document = client.fetch()
        assertNotNull(document)
        assertEquals("npo1.nl", document!!.channels.getValue(1001).epgId)
    }

    @Test
    fun `404 and 500 fall back silently`() {
        assertNull(clientFor(404, "not found").fetch())
        assertNull(clientFor(500, "server error").fetch())
    }

    @Test
    fun `disabled and unauthorized JSON errors fall back silently`() {
        assertNull(clientFor(200, """{"error":"metadata_disabled"}""").fetch())
        assertNull(clientFor(200, """{"error":"unauthorized"}""").fetch())
        assertNull(clientFor(200, """{"error":"epg_unavailable","epg_error":"bad"}""").fetch())
    }

    @Test
    fun `malformed JSON falls back silently`() {
        assertNull(clientFor(200, "<html>not-json</html>").fetch())
        assertNull(clientFor(200, "").fetch())
    }

    @Test
    fun `timeout and transport exceptions fall back silently`() {
        val timeout = MetadataClient(
            credentials,
            transport = FakeTransport(failure = IngestException.transport("SocketTimeoutException")),
        )
        assertNull(timeout.fetch())
        val network = MetadataClient(
            credentials,
            transport = FakeTransport(failure = IOException("connection reset")),
        )
        assertNull(network.fetch())
    }

    private fun clientFor(status: Int, body: String): MetadataClient =
        MetadataClient(credentials, transport = FakeTransport(response = HttpResponse(status, body, "application/json")))

    private class FakeTransport(
        private val response: HttpResponse? = null,
        private val failure: Throwable? = null,
    ) : HttpTransport {
        override fun get(
            url: String,
            headers: Map<String, String>,
            connectTimeoutMs: Int,
            readTimeoutMs: Int,
            maxBodyBytes: Int,
        ): HttpResponse {
            failure?.let { throw it }
            return response ?: error("FakeTransport has neither response nor failure")
        }
    }
}
