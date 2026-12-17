package com.hfrc.ottnavigator.uhdextreme.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Base64CodecTest {

    @Test
    fun `decodes the fixture title`() {
        val decoded = String(Base64Codec.decode("U3ludGhldGljIE1vcm5pbmcgTmV3cw=="), Charsets.UTF_8)
        assertEquals("Synthetic Morning News", decoded)
    }

    @Test
    fun `handles padding lengths`() {
        assertEquals("f", String(Base64Codec.decode("Zg=="), Charsets.UTF_8))
        assertEquals("fo", String(Base64Codec.decode("Zm8="), Charsets.UTF_8))
        assertEquals("foo", String(Base64Codec.decode("Zm9v"), Charsets.UTF_8))
        assertEquals(0, Base64Codec.decode("").size)
    }

    @Test
    fun `rejects invalid characters`() {
        expect("!!!!", IngestException.BASE64_INVALID)
        expect("A", IngestException.BASE64_INVALID)
        expect("A===", IngestException.BASE64_INVALID)
        expect("AB==", IngestException.BASE64_INVALID)
    }

    private fun expect(input: String, code: String) {
        try {
            Base64Codec.decode(input)
            throw AssertionError("expected " + code + " for '" + input + "'")
        } catch (e: IngestException) {
            assertEquals(code, e.code)
        }
    }
}

class XmltvParserTest {

    @Test
    fun `parses channels programmes and explicit-offset epochs`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <tv>
              <channel id="npo1.nl"><display-name>NPO 1</display-name><icon src="http://x/y.png"/></channel>
              <programme start="20261210060000 +0000" stop="20261210070000 +0000" channel="npo1.nl">
                <title lang="en">Morning</title><desc>News</desc>
              </programme>
            </tv>
        """.trimIndent()
        val document = XmltvParser.parse(xml)
        assertEquals(1, document.channels.size)
        assertEquals("npo1.nl", document.channels[0].id)
        assertEquals("NPO 1", document.channels[0].displayName)
        assertEquals(1, document.programmes.size)
        assertEquals("Morning", document.programmes[0].title)
        assertEquals(1796882400L, document.programmes[0].startEpochSeconds)
        assertEquals("20261210060000 +0000", document.programmes[0].startRaw)
    }

    @Test
    fun `rejects an empty tv document`() {
        expect("<tv></tv>", IngestException.EMPTY_RESPONSE)
    }

    @Test
    fun `rejects malformed xml and the wrong root`() {
        expect("<tv><channel></tv>", IngestException.XML_INVALID)
        expect("<rss><channel id=\"a\"/></rss>", IngestException.XML_INVALID)
    }

    /** A document without an explicit offset keeps its epoch unknown instead of inventing one. */
    @Test
    fun `no offset means no parsed epoch`() {
        val xml = """
            <tv>
              <channel id="a"><display-name>A</display-name></channel>
              <programme start="20261210060000" stop="20261210070000" channel="a"><title>T</title></programme>
            </tv>
        """.trimIndent()
        val document = XmltvParser.parse(xml)
        assertEquals(null, document.programmes[0].startEpochSeconds)
        assertEquals("20261210060000", document.programmes[0].startRaw)
    }

    private fun expect(xml: String, code: String) {
        try {
            XmltvParser.parse(xml)
            throw AssertionError("expected " + code)
        } catch (e: IngestException) {
            assertEquals(code, e.code)
        } catch (t: Throwable) {
            throw AssertionError("expected IngestException " + code + ", got " + t, t)
        }
    }
}

class M3uParserTest {

    @Test
    fun `parses entries attributes and unescapes entities`() {
        val playlist = M3uParser.parse(
            """
            #EXTM3U url-tvg="http://panel/xmltv.php?username=demo&password=demo"
            #EXTINF:-1 tvg-id="npo1.nl" tvg-name="NPO 1" tvg-logo="http://x/npo1.png" group-title="NL┃ NEDERLAND 4K ULTRA",NL┃ NPO 1 4K ULTRA
            http://panel/live/demo/demo/1001.ts
            #EXTVLCOPT:network-caching=1000
            #EXTINF:-1 tvg-id="",Tom &amp; Jerry
            http://panel/live/demo/demo/1002.m3u8
            """.trimIndent(),
        )
        assertEquals(2, playlist.entries.size)
        assertEquals("NL┃ NPO 1 4K ULTRA", playlist.entries[0].name)
        assertEquals("npo1.nl", playlist.entries[0].attributes["tvg-id"])
        assertEquals("NL┃ NEDERLAND 4K ULTRA", playlist.entries[0].attributes["group-title"])
        assertEquals("http://panel/live/demo/demo/1001.ts", playlist.entries[0].url)
        assertEquals("Tom & Jerry", playlist.entries[1].name)
    }

    @Test
    fun `rejects a missing header and dangling extinf`() {
        expect("", IngestException.PLAYLIST_INVALID)
        expect("http://x/live.ts\n", IngestException.PLAYLIST_INVALID)
        expect("#EXTM3U\n#EXTINF:-1,Name\n", IngestException.PLAYLIST_INVALID)
        expect("#EXTM3U\nhttp://x/live.ts\n", IngestException.PLAYLIST_INVALID)
    }

    private fun expect(text: String, code: String) {
        try {
            M3uParser.parse(text)
            throw AssertionError("expected " + code)
        } catch (e: IngestException) {
            assertEquals(code, e.code)
        }
    }
}
