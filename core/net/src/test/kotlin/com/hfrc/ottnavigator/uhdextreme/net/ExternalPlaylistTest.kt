package com.hfrc.ottnavigator.uhdextreme.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalPlaylistTest {

    @Test
    fun `config validates playlist and token endpoints without leaking secrets in toString`() {
        val config = ExternalPlaylistConfig(
            playlistUrl = "https://panel.example/playlist.m3u8",
            headers = mapOf("Authorization" to "Bearer super-secret", "X-Api-Key" to "key-value", "Referer" to "https://ref.example/"),
            tokenEndpoint = "https://panel.example/token/generate?user_id={user_id}",
            tokenUserId = "user-1",
        )
        assertNull(config.validationError())
        assertEquals("<redacted>", config.redactedHeaders()["Authorization"])
        assertEquals("<redacted>", config.redactedHeaders()["X-Api-Key"])
        assertEquals("https://ref.example/", config.redactedHeaders()["Referer"])
        val rendered = config.toString()
        assertFalse(rendered.contains("super-secret"))
        assertFalse(rendered.contains("key-value"))
        assertTrue(rendered.contains("<redacted>"))
    }

    @Test
    fun `invalid urls are rejected`() {
        assertNotNull(ExternalPlaylistConfig("").validationError())
        assertNotNull(ExternalPlaylistConfig("ftp://panel/list.m3u8").validationError())
        assertNotNull(
            ExternalPlaylistConfig(
                "https://panel/list.m3u8",
                tokenEndpoint = "not-a-url",
            ).validationError(),
        )
        assertNull(ExternalPlaylistConfig("http://panel/list.m3u8").validationError())
    }

    @Test
    fun `token provider appends user_id and parses token with expiry`() {
        val transport = FakeTransport(
            HttpResponse(
                200,
                """{"token":"jwt-1","expiry":1999999999}""",
                "application/json",
            ),
        )
        val provider = TokenProvider(
            endpoint = "https://panel.example/token/generate",
            userId = "user 1",
            transport = transport,
            clock = { 1_000L },
        )
        assertEquals("jwt-1", provider.token())
        assertTrue(transport.lastUrl!!.contains("user_id=user%201"))
        assertEquals(1, transport.calls)

        // Cached token: no second network call before expiry margin.
        assertEquals("jwt-1", provider.token())
        assertEquals(1, transport.calls)

        assertTrue(provider.refresh())
        assertEquals(2, transport.calls)
    }

    @Test
    fun `token endpoint placeholder is replaced and errors fall back to null`() {
        val transport = FakeTransport(HttpResponse(200, """{"access_token":"jwt-2"}""", "application/json"))
        val provider = TokenProvider(
            endpoint = "https://panel.example/token/generate?user_id={user_id}",
            userId = "abc",
            transport = transport,
        )
        assertEquals("jwt-2", provider.token())
        assertEquals("https://panel.example/token/generate?user_id=abc", transport.lastUrl)

        val failing = TokenProvider(
            endpoint = "https://panel.example/token/generate",
            transport = FakeTransport(null, failure = RuntimeException("no network")),
        )
        assertNull(failing.token())
    }

    @Test
    fun `session merges static headers with the bearer token and refreshes through the hook`() {
        val transport = FakeTransport(HttpResponse(200, """{"token":"jwt-3"}""", "application/json"))
        val config = ExternalPlaylistConfig(
            playlistUrl = "https://panel.example/playlist.m3u8",
            headers = mapOf("X-Static" to "value"),
            tokenEndpoint = "https://panel.example/token/generate",
            tokenUserId = "u",
        )
        val session = ExternalPlaylistSession(config, transport)
        val headers = session.headers()
        assertEquals("value", headers["X-Static"])
        assertEquals("Bearer jwt-3", headers["Authorization"])
        assertTrue(session.hasTokenProvider())
        assertTrue(session.refreshToken())
        assertEquals(2, transport.calls)
    }

    @Test
    fun `session without token endpoint keeps static headers and does not refresh`() {
        val config = ExternalPlaylistConfig(
            playlistUrl = "https://panel.example/playlist.m3u8",
            headers = mapOf("Authorization" to "Bearer static"),
        )
        val session = ExternalPlaylistSession(config)
        assertFalse(session.hasTokenProvider())
        assertEquals("Bearer static", session.headers()["Authorization"])
        assertFalse(session.refreshToken())
    }

    @Test
    fun `header parser accepts a semicolon-separated UI field`() {
        val headers = ExternalPlaylistConfig.parseHeaders(
            "Authorization: Bearer abc:def; Referer: https://ref.example/;broken",
        )
        assertEquals("Bearer abc:def", headers["Authorization"])
        assertEquals("https://ref.example/", headers["Referer"])
        assertEquals(2, headers.size)
    }

    private class FakeTransport(
        private val response: HttpResponse? = null,
        private val failure: Throwable? = null,
    ) : HttpTransport {
        var calls: Int = 0
            private set
        var lastUrl: String? = null
            private set

        override fun get(
            url: String,
            headers: Map<String, String>,
            connectTimeoutMs: Int,
            readTimeoutMs: Int,
            maxBodyBytes: Int,
        ): HttpResponse {
            calls++
            lastUrl = url
            failure?.let { throw it }
            return response ?: error("FakeTransport has neither response nor failure")
        }
    }
}
