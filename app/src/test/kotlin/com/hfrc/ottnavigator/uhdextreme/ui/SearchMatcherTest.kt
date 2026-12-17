package com.hfrc.ottnavigator.uhdextreme.ui

import com.hfrc.ottnavigator.uhdextreme.net.EpgListing
import com.hfrc.ottnavigator.uhdextreme.net.XtreamLiveStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchMatcherTest {

    private fun stream(num: Int, name: String, streamId: Int, epg: String) = XtreamLiveStream(
        num = num,
        name = name,
        streamType = "live",
        streamId = streamId,
        streamIcon = "",
        epgChannelId = epg,
        added = "",
        categoryId = "1",
        customSid = "",
        tvArchive = 0,
        directSource = "",
        tvArchiveDuration = 0,
    )

    private fun listing(id: String, epg: String, channel: String, title: String) = EpgListing(
        id = id,
        epgId = epg,
        title = title,
        lang = "es",
        start = "2026-12-12 20:00",
        end = "2026-12-12 21:00",
        description = "",
        channelId = channel,
        startTimestamp = "0",
        stopTimestamp = "0",
    )

    private val siete = stream(7, "Canal Siete", 107, "epg7")
    private val otro = stream(9, "Otro Canal", 109, "epg9")
    private val streams = listOf(siete, otro)
    private val partido = listing("p1", "epg7", "epg7", "Partido de Liga")
    private val noticias = listing("p2", "epg9", "epg9", "Noticias")

    @Test
    fun `empty query returns no results`() {
        assertTrue(SearchMatcher.search("", streams, listOf(partido), siete, true).isEmpty())
        assertTrue(SearchMatcher.search("   ", streams, listOf(partido), siete, true).isEmpty())
    }

    @Test
    fun `channel query returns the channel with its real number`() {
        val results = SearchMatcher.search("siete", streams, emptyList(), null, true)
        assertEquals(1, results.size)
        assertEquals(SearchResult.ChannelResult::class.java, results[0].javaClass)
        assertEquals(107, results[0].stream.streamId)
        assertEquals("7  Canal Siete", results[0].label)
        assertTrue(!results[0].program)
    }

    @Test
    fun `program query returns its owner channel and the channel id`() {
        val results = SearchMatcher.search("partido", streams, listOf(partido), null, true)
        assertEquals(1, results.size)
        assertTrue(results[0].program)
        assertEquals(107, results[0].stream.streamId)
        assertEquals("7  Canal Siete · Partido de Liga", results[0].label)
    }

    @Test
    fun `program falls back to the selected stream that owns the loaded EPG`() {
        val unmapped = listing("p3", "unknown-epg", "unknown-epg", "Documental")
        val results = SearchMatcher.search("documental", streams, listOf(unmapped), otro, false)
        assertEquals(1, results.size)
        assertEquals(109, results[0].stream.streamId)
        assertEquals("Otro Canal · Documental", results[0].label)
    }

    @Test
    fun `duplicate listings are returned once`() {
        val results = SearchMatcher.search(
            "noticias",
            streams,
            listOf(noticias, noticias, noticias.copy(id = "p2")),
            null,
            true,
        )
        assertEquals(1, results.size)
        assertEquals("p:p2:109", results[0].key)
        assertTrue(results[0].program)
    }

    @Test
    fun `channel names and program titles can both match`() {
        val results = SearchMatcher.search("canal", streams, listOf(partido, noticias), null, false)
        val channels = results.filter { !it.program }
        val programs = results.filter { it.program }
        // Only the two channel names match "canal"; neither program title does.
        assertEquals(2, channels.size)
        assertEquals(0, programs.size)
        assertTrue(results.map { it.label }.none { it.contains("HD") || it.contains("4K") })
    }
}
