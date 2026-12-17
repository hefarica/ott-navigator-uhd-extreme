package com.hfrc.ottnavigator.uhdextreme.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Client-level tests with a fake transport: URL dispatch, strict login, auth failure, retry policy
 * and the credential-free error messages. No PHP and no network are involved here; the PHP
 * contract integration test is [PhpServerIntegrationTest].
 */
class XtreamClientTest {

    private val credentials = XtreamCredentials("http://panel.test:8080/", "demo", "s3cret")

    @Test
    fun `login parses the exact account shape`() {
        val client = client(FakeTransport { url, _ -> ok(bodyFor(url)) })
        val account = client.login()
        assertEquals(1, account.userInfo.auth)
        assertEquals("1828323309", account.userInfo.expDate)
        assertEquals("1", account.userInfo.maxConnections)
        assertEquals("8080", account.serverInfo.port)
        assertTrue(account.serverInfo.process)
    }

    @Test
    fun `auth failure is detected from the exact auth 0 body`() {
        val transport = FakeTransport { _, _ -> ok("""{"user_info":{"auth":0}}""") }
        expect(IngestException.AUTH_FAILED) { client(transport).login() }
    }

    @Test
    fun `an extra root field fails loudly`() {
        val body = ModelsStrictTest.LOGIN_JSON.replace("\"server_info\":", "\"extra\":1,\"server_info\":")
        expect(IngestException.EXTRA_FIELD) { client(FakeTransport { _, _ -> ok(body) }).login() }
    }

    @Test
    fun `categories streams and EPG are parsed from the fixture shapes`() {
        val client = client(FakeTransport { url, _ -> ok(bodyFor(url)) })
        assertEquals(3, client.liveCategories().size)
        assertEquals("NL┃ NEDERLAND 4K ULTRA", client.liveCategories()[0].categoryName)
        val streams = client.liveStreams()
        assertEquals(2, streams.size)
        assertEquals(1001, streams[0].streamId)
        val epg = client.shortEpg(1001)
        assertEquals("Synthetic Morning News", epg.listings[0].title)
        assertEquals(1, client.simpleDataTable(1001).listings.size)
        assertTrue(client.panelApi() is JsonValue.Arr)
    }

    @Test
    fun `playlist and xmltv endpoints are parsed`() {
        val client = client(FakeTransport { url, _ -> ok(bodyFor(url)) })
        assertEquals(2, client.playlist().entries.size)
        assertEquals("NL┃ NPO 1 4K ULTRA", client.playlist().entries[0].name)
        val xml = client.xmltv()
        assertEquals(1, xml.channels.size)
        assertEquals("Morning", xml.programmes[0].title)
    }

    @Test
    fun `transport failures are retried up to the configured count`() {
        var calls = 0
        val transport = FakeTransport { url, attempt ->
            calls = attempt
            if (attempt <= 2) throw IngestException.transport("temporary")
            ok(bodyFor(url))
        }
        val client = XtreamClient(credentials, transport, retries = 2, retryBackoffMs = 0)
        assertEquals(1, client.login().userInfo.auth)
        assertEquals(3, calls)
    }

    @Test
    fun `a retried HTTP 500 succeeds, a 404 does not leak credentials`() {
        var attempt = 0
        val retrying = FakeTransport { url, _ ->
            attempt++
            if (attempt == 1) HttpResponse(500, "boom", null) else ok(bodyFor(url))
        }
        assertEquals(1, client(retrying).login().userInfo.auth)
        assertEquals(2, attempt)

        val notFound = FakeTransport { _, _ -> HttpResponse(404, "nope", null) }
        try {
            client(notFound).login()
            fail("expected an HTTP failure")
        } catch (e: IngestException) {
            assertEquals(IngestException.HTTP_STATUS, e.code)
            assertFalse("error text must not contain the password", e.message.orEmpty().contains("s3cret"))
            assertFalse("error text must not contain the username", e.message.orEmpty().contains("username=demo"))
        }
    }

    @Test
    fun `malformed JSON and short-EPG type errors fail loudly`() {
        expect(IngestException.JSON_INVALID) {
            client(FakeTransport { _, _ -> ok("{broken") }).login()
        }
        val brokenEpg = EPG_JSON.replace("\"id\":\"1\"", "\"id\":1")
        expect(IngestException.WRONG_TYPE) {
            client(FakeTransport { url, _ -> ok(if (url.contains("action=")) brokenEpg else bodyFor(url)) }).shortEpg(1001)
        }
    }

    @Test
    fun `playback and catch-up URLs are built from the client credentials`() {
        val client = client(FakeTransport { url, _ -> ok(bodyFor(url)) })
        val stream = XtreamLiveStream(
            num = 1, name = "S", streamType = "live", streamId = 1001, streamIcon = "",
            epgChannelId = "npo1.nl", added = "0", categoryId = "101", customSid = "",
            tvArchive = 1, directSource = "", tvArchiveDuration = 7,
        )
        val listing = EpgListing(
            id = "1", epgId = "1", title = "T", lang = "en", start = "2026-12-10 06:00:00",
            end = "2026-12-10 07:00:00", description = "D", channelId = "npo1.nl",
            startTimestamp = "1796882400", stopTimestamp = "1796886000",
        )
        assertEquals(
            "http://panel.test:8080/live/demo/s3cret/1001.ts",
            client.livePlaybackUrl(stream),
        )
        assertEquals(
            "http://panel.test:8080/streaming/timeshift.php" +
                "?username=demo&password=s3cret&stream=1001&start=2026-12-10%3A06-00&duration=7",
            client.catchUpUrl(stream, listing),
        )
        assertEquals(
            "http://panel.test:8080/xmltv.php?username=demo&password=s3cret",
            client.xmltvUrl(),
        )
    }

    private fun client(transport: HttpTransport): XtreamClient =
        XtreamClient(credentials, transport, retries = 2, retryBackoffMs = 0)

    private fun ok(body: String): HttpResponse = HttpResponse(200, body, "application/json")

    private fun bodyFor(url: String): String = when {
        url.contains("panel_api.php") -> "[]"
        url.contains("action=get_live_categories") -> ModelsStrictTest.CATEGORIES_JSON
        url.contains("action=get_live_streams") -> ModelsStrictTest.STREAMS_JSON
        url.contains("action=get_short_epg") || url.contains("action=get_simple_data_table") -> ModelsStrictTest.EPG_JSON
        url.contains("get.php") -> PLAYLIST_TEXT
        url.contains("xmltv.php") -> XMLTV_TEXT
        url.contains("player_api.php") -> ModelsStrictTest.LOGIN_JSON
        else -> throw AssertionError("unexpected URL in fake transport")
    }

    private fun expect(code: String, block: () -> Unit) {
        try {
            block()
            fail("expected IngestException " + code)
        } catch (e: IngestException) {
            assertEquals(code, e.code)
        }
    }

    private class FakeTransport(
        private val handler: (String, Int) -> HttpResponse,
    ) : HttpTransport {
        private var calls = 0

        override fun get(
            url: String,
            headers: Map<String, String>,
            connectTimeoutMs: Int,
            readTimeoutMs: Int,
            maxBodyBytes: Int,
        ): HttpResponse {
            calls++
            return handler(url, calls)
        }
    }

    companion object {
        val PLAYLIST_TEXT: String = """
            #EXTM3U url-tvg="http://panel.test:8080/xmltv.php?username=demo&password=s3cret"
            #EXTINF:-1 tvg-id="npo1.nl" tvg-name="NL┃ NPO 1 4K ULTRA" tvg-logo="http://x/npo1.png" group-title="NL┃ NEDERLAND 4K ULTRA",NL┃ NPO 1 4K ULTRA
            http://panel.test:8080/live/demo/s3cret/1001.ts
            #EXTINF:-1 tvg-id="npo2.nl" tvg-name="NL┃ NPO 2 4K ULTRA" tvg-logo="http://x/npo2.png" group-title="NL┃ NEDERLAND 4K ULTRA",NL┃ NPO 2 4K ULTRA
            http://panel.test:8080/live/demo/s3cret/1002.ts
        """.trimIndent()

        val XMLTV_TEXT: String = """
            <?xml version="1.0" encoding="UTF-8"?>
            <tv>
              <channel id="npo1.nl"><display-name>NPO 1</display-name></channel>
              <programme start="20261210060000 +0000" stop="20261210070000 +0000" channel="npo1.nl">
                <title>Morning</title><desc>News</desc>
              </programme>
            </tv>
        """.trimIndent()

        val EPG_JSON: String = ModelsStrictTest.EPG_JSON
    }
}
