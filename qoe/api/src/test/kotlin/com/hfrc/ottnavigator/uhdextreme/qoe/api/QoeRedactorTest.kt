package com.hfrc.ottnavigator.uhdextreme.qoe.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Privacy contract: credentials are redacted, and the event/ContentMeta types have no URL, MAC,
 * IP or device-id field at all.
 */
class QoeRedactorTest {

    @Test
    fun `redactUrl removes the user and the password from the userinfo`() {
        assertEquals(
            "http://10.0.0.5:8080/live/bbc.ts",
            QoeRedactor.redactUrl("http://alice:s3cret@10.0.0.5:8080/live/bbc.ts"),
        )
        assertEquals(
            "https://host.example/path",
            QoeRedactor.redactUrl("https://bob@host.example/path"),
        )
        assertEquals(
            "rtsp://host.example:554/stream",
            QoeRedactor.redactUrl("rtsp://cam:pass@host.example:554/stream"),
        )
    }

    @Test
    fun `redactUrl removes credential query parameters`() {
        val redacted = QoeRedactor.redactUrl("http://host.example/live.ts?username=alice&password=s3cret&x=1")

        assertFalse("username leaked: " + redacted, redacted.contains("alice"))
        assertFalse("password leaked: " + redacted, redacted.contains("s3cret"))
        assertTrue("unrelated query parameter must survive: " + redacted, redacted.contains("x=1"))
    }

    @Test
    fun `containsCredentials detects userinfo and query credentials`() {
        assertTrue(QoeRedactor.containsCredentials("http://alice:s3cret@host.example/x"))
        assertTrue(QoeRedactor.containsCredentials("http://host.example/x?password=s3cret"))
        assertFalse(QoeRedactor.containsCredentials("http://host.example/live/bbc.ts"))
        assertFalse(QoeRedactor.containsCredentials("BBC One HD"))
    }

    @Test
    fun `safeAssetName never returns a URL or its credentials`() {
        assertEquals(
            "bbc.ts",
            QoeRedactor.safeAssetName("http://alice:s3cret@10.0.0.5:8080/live/bbc.ts?token=t0k3n"),
        )
        assertEquals("bbc.ts", QoeRedactor.safeAssetName("http://host.example/live/bbc.ts"))
        assertEquals("host.example", QoeRedactor.safeAssetName("https://user:pass@host.example"))
        assertEquals("BBC One HD", QoeRedactor.safeAssetName("BBC One HD"))
    }

    @Test
    fun `no credential ever appears in an emitted event`() {
        val url = "http://alice:s3cret@10.0.0.5:8080/live/bbc.ts"
        val meta = ContentMeta(
            assetName = QoeRedactor.safeAssetName(url),
            isLive = true,
            durationMs = 0L,
            streamType = "hls",
            drmType = "none",
        )
        val events = listOf(
            QoeEvent.SessionStart("session-1", meta),
            QoeEvent.PlaybackStart("1080p50", 9_000),
            QoeEvent.VariantChanged("720p25", 3_500, "abr"),
            QoeEvent.BufferLevel(12_000L),
            QoeEvent.RebufferStart,
            QoeEvent.RebufferEnd(800L),
            QoeEvent.DroppedFrames(2L),
            QoeEvent.Seek(0L, 60_000L),
            QoeEvent.Error("ERROR_CODE_IO_NETWORK_CONNECTION_FAILED", "network", false),
            QoeEvent.SessionEnd("zap", 30_000L),
        )

        val sink = FakeSink()
        QoeDispatcher(QoeSinkRegistry.of(sink)).use { dispatcher ->
            events.forEach(dispatcher::dispatch)
            assertTrue("not all events were delivered", sink.awaitEvents(events))
        }

        for (event in sink.events) {
            val text = event.toString()
            assertFalse("credentials leaked into " + text, text.contains("alice"))
            assertFalse("password leaked into " + text, text.contains("s3cret"))
            assertFalse("userinfo leaked into " + text, text.contains("user:pass@"))
            assertFalse("URL leaked into " + text, text.contains("http://"))
            assertFalse("URL leaked into " + text, text.contains("https://"))
        }
    }

    @Test
    fun `no event type has a URL, MAC, IP or device-id field`() {
        val forbiddenTokens = listOf(
            "url",
            "uri",
            "mac",
            "ipaddress",
            "ipaddr",
            "device",
            "android",
            "imei",
            "serial",
            "advertising",
            "ssid",
        )
        val types = listOf(
            ContentMeta::class.java,
            QoeEvent.SessionStart::class.java,
            QoeEvent.PlaybackStart::class.java,
            QoeEvent.VariantChanged::class.java,
            QoeEvent.BufferLevel::class.java,
            QoeEvent.RebufferStart::class.java,
            QoeEvent.RebufferEnd::class.java,
            QoeEvent.DroppedFrames::class.java,
            QoeEvent.Error::class.java,
            QoeEvent.Seek::class.java,
            QoeEvent.SessionEnd::class.java,
        )

        for (type in types) {
            for (field in type.declaredFields.filterNot { it.isSynthetic }) {
                val name = field.name.lowercase()
                for (token in forbiddenTokens) {
                    assertFalse(
                        type.simpleName + "." + field.name + " carries a forbidden '" + token + "' field",
                        name.contains(token),
                    )
                }
            }
        }
    }
}
