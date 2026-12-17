package com.hfrc.ottnavigator.uhdextreme.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MetadataParserTest {

    @Test
    fun `parses the full sidecar schema including null duplicate group`() {
        val document = MetadataParser.parse(FULL_DOCUMENT)!!
        assertEquals("2026-12-10T06:30:00+00:00", document.generatedAt)
        val channel = document.channels[1001]!!
        assertEquals("npo1.nl", channel.epgId)
        assertEquals("https://icons.example.invalid/live/npo1.png", channel.logo)
        assertEquals("NL┃ NEDERLAND 4K ULTRA", channel.category)
        assertEquals("Synthetic Morning News", channel.current?.title)
        assertEquals("2026-12-10T06:00:00+00:00", channel.current?.start)
        assertEquals("Synthetic Sports Block", channel.next?.title)
        assertNull(channel.duplicateGroup)
        assertEquals(4, document.stats.streams)
        assertEquals(4, document.stats.mappedEpg)
        assertEquals(1, document.stats.withCurrent)
        assertEquals(3, document.stats.duplicateStreams)
    }

    @Test
    fun `tolerates extra keys and missing optional fields`() {
        val text = """
            {"generated_at":"2026-12-10T06:30:00+00:00",
             "channels":{"1001":{"epg_id":"npo1.nl","logo":null,"unknown":"ignored"}},
             "stats":{"streams":1,"extra":true},"unknown_root":42}
        """.trimIndent()
        val document = MetadataParser.parse(text)!!
        val channel = document.channels.getValue(1001)
        assertEquals("npo1.nl", channel.epgId)
        assertNull(channel.logo)
        assertNull(channel.category)
        assertNull(channel.current)
        assertNull(channel.next)
        assertNull(channel.duplicateGroup)
        assertEquals(1, document.stats.streams)
        assertEquals(0, document.stats.withCurrent)
    }

    @Test
    fun `null or wrongly typed fields do not fail the document`() {
        val text = """
            {"generated_at":null,
             "channels":{"1001":{"epg_id":123,"logo":false,"category":null,
               "current":{"title":null,"start":1,"end":[],"description":null},
               "next":"not-an-object","duplicate_group":7}},
             "stats":{"streams":"four","mapped_epg":null,"with_current":1.5}}
        """.trimIndent()
        val document = MetadataParser.parse(text)!!
        val channel = document.channels.getValue(1001)
        assertNull(channel.epgId)
        assertNull(channel.logo)
        assertNull(channel.category)
        assertNull(channel.current?.title)
        assertNull(channel.current?.start)
        assertNull(channel.current?.end)
        assertNull(channel.next)
        assertNull(channel.duplicateGroup)
        assertEquals(0, document.stats.streams)
        assertEquals(0, document.stats.mappedEpg)
        assertEquals(0, document.stats.withCurrent) // 1.5 is not an integer: tolerant zero
    }

    @Test
    fun `invalid stream ids and non-object channels are skipped`() {
        val text = """
            {"channels":{"abc":{"epg_id":"x"},"1002":"text","1003":{"epg_id":"kept"}},"stats":{}}
        """.trimIndent()
        val document = MetadataParser.parse(text)!!
        assertEquals(setOf(1003), document.channels.keys)
        assertEquals("kept", document.channels.getValue(1003).epgId)
    }

    @Test
    fun `error response is not a metadata document`() {
        assertNull(MetadataParser.parse("""{"error":"metadata_disabled"}"""))
        assertNull(MetadataParser.parse("""{"error":"unauthorized"}"""))
        assertNull(MetadataParser.parse("""{"error":"epg_unavailable","epg_error":"bad xml"}"""))
    }

    @Test
    fun `malformed json and non-object roots fall back`() {
        assertNull(MetadataParser.parse("<html>not json</html>"))
        assertNull(MetadataParser.parse("[]"))
        assertNull(MetadataParser.parse("null"))
        assertNull(MetadataParser.parse(""))
    }

    @Test
    fun `empty channels and missing stats produce an empty document`() {
        val document = MetadataParser.parse("""{"channels":{},"stats":{}}""")!!
        assertTrue(document.channels.isEmpty())
        assertEquals(MetadataStats(), document.stats)
    }

    companion object {
        val FULL_DOCUMENT: String = """
            {"generated_at":"2026-12-10T06:30:00+00:00",
             "channels":{
               "1001":{"epg_id":"npo1.nl","logo":"https://icons.example.invalid/live/npo1.png",
                 "category":"NL┃ NEDERLAND 4K ULTRA",
                 "current":{"title":"Synthetic Morning News","start":"2026-12-10T06:00:00+00:00",
                            "end":"2026-12-10T07:00:00+00:00","description":"breakfast"},
                 "next":{"title":"Synthetic Sports Block","start":"2026-12-10T07:00:00+00:00",
                         "end":"2026-12-10T08:00:00+00:00","description":null},
                 "duplicate_group":null}},
             "stats":{"streams":4,"mapped_epg":4,"with_current":1,"with_next":3,
               "duplicate_groups":1,"duplicate_streams":3,"xmltv_channels":3,"xmltv_programmes":4}}
        """.trimIndent()
    }
}
