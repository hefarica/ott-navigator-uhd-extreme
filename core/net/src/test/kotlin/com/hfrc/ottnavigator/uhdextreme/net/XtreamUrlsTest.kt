package com.hfrc.ottnavigator.uhdextreme.net

import org.junit.Assert.assertEquals
import org.junit.Test

class XtreamUrlsTest {

    @Test
    fun `timeshift URL matches the PHP contract`() {
        val url = XtreamUrls.timeshiftUrl(
            "http://127.0.0.1:8080/", "demo", "demo", 1001, "2026-12-10:06-00", 60,
        )
        assertEquals(
            "http://127.0.0.1:8080/streaming/timeshift.php" +
                "?username=demo&password=demo&stream=1001&start=2026-12-10%3A06-00&duration=60",
            url,
        )
    }

    @Test
    fun `live movie series xmltv and playlist URLs match the contract shape`() {
        assertEquals(
            "http://p/live/demo/demo/1001.m3u8",
            XtreamUrls.liveUrl("http://p", "demo", "demo", 1001, "m3u8"),
        )
        assertEquals(
            "http://p/live/demo/demo/1001.ts",
            XtreamUrls.liveUrl("http://p", "demo", "demo", 1001, "flv"),
        )
        assertEquals(
            "http://p/movie/demo/demo/2001.mkv",
            XtreamUrls.movieUrl("http://p/", "demo", "demo", 2001, "mkv"),
        )
        assertEquals(
            "http://p/series/demo/demo/3001.mp4",
            XtreamUrls.seriesUrl("http://p", "demo", "demo", 3001, "mp4"),
        )
        assertEquals(
            "http://p/xmltv.php?username=demo&password=demo",
            XtreamUrls.xmltvUrl("http://p", "demo", "demo"),
        )
        assertEquals(
            "http://p/get.php?username=demo&password=demo&type=m3u_plus&output=ts",
            XtreamUrls.playlistUrl("http://p", "demo", "demo"),
        )
    }

    @Test
    fun `timeshift start conversion uses the panel form`() {
        assertEquals("2026-12-10:06-00", XtreamUrls.timeshiftStart("2026-12-10 06:00:00"))
        assertEquals("2026-12-10:18-00", XtreamUrls.timeshiftStart("2026-12-10 18:00:00"))
        assertEquals("2026-12-10:06-00", XtreamUrls.timeshiftStart("2026-12-10:06-00"))
        assertEquals("not-a-date", XtreamUrls.timeshiftStart("not-a-date"))
        assertEquals("", XtreamUrls.timeshiftStart("  "))
    }

    @Test
    fun `encoder matches PHP rawurlencode`() {
        assertEquals("a%20b", XtreamUrls.encode("a b"))
        assertEquals("a%2Bb%26c", XtreamUrls.encode("a+b&c"))
        assertEquals("NL%E2%94%83", XtreamUrls.encode("NL\u2503"))
        assertEquals("a-z_A.Z~09", XtreamUrls.encode("a-z_A.Z~09"))
    }

    @Test
    fun `base url is trimmed and validated`() {
        assertEquals("http://p:8080", XtreamUrls.normaliseBase(" http://p:8080/ "))
        expect(IngestException.INVALID_BASE_URL) { XtreamUrls.normaliseBase("") }
        expect(IngestException.INVALID_BASE_URL) { XtreamUrls.normaliseBase("ftp://p") }
        expect(IngestException.INVALID_BASE_URL) { XtreamUrls.normaliseBase("http://p with space") }
    }

    @Test
    fun `extension normalisation strips unsafe characters`() {
        assertEquals("mkv", XtreamUrls.normaliseExtension("MKV"))
        assertEquals("bad", XtreamUrls.normaliseExtension("../bad"))
        assertEquals("mp4", XtreamUrls.normaliseExtension(""))
    }

    private fun expect(code: String, block: () -> Unit) {
        try {
            block()
            throw AssertionError("expected " + code)
        } catch (e: IngestException) {
            assertEquals(code, e.code)
        }
    }
}
