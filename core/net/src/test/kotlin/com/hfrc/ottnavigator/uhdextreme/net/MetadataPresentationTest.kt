package com.hfrc.ottnavigator.uhdextreme.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class MetadataPresentationTest {

    @Test
    fun `without metadata or with the toggle off the original list is returned unchanged`() {
        val streams = listOf(stream(1, "One"), stream(2, "Two"), stream(3, "Three"))
        assertSame(streams, MetadataPresentation.visibleStreams(streams, emptyMap(), false))
        val channels = mapOf(
            1 to channel("g1"),
            2 to channel("g1"),
            3 to channel("g2"),
        )
        assertSame(streams, MetadataPresentation.visibleStreams(streams, channels, false))
        assertEquals(0, MetadataPresentation.hiddenCount(streams, channels, false))
    }

    @Test
    fun `hiding duplicates keeps the first stream of each group and all unique streams`() {
        val streams = listOf(stream(1, "A"), stream(2, "B"), stream(3, "C"), stream(4, "D"))
        val channels = mapOf(
            1 to channel("group-a"),
            2 to channel("group-a"),
            3 to channel("group-b"),
            4 to channel("group-b"),
        )
        val visible = MetadataPresentation.visibleStreams(streams, channels, true)
        assertEquals(listOf(1, 3), visible.map { it.streamId })
        assertEquals(2, MetadataPresentation.hiddenCount(streams, channels, true))
    }

    @Test
    fun `unique streams and null groups survive duplicate hiding`() {
        val streams = listOf(stream(1, "A"), stream(2, "B"), stream(3, "C"))
        val channels = mapOf(
            1 to channel(null),
            2 to channel(""),
            3 to channel("dup"),
        )
        val visible = MetadataPresentation.visibleStreams(streams, channels, true)
        assertEquals(listOf(1, 2, 3), visible.map { it.streamId })
    }

    @Test
    fun `presentation filtering never mutates the strict stream objects`() {
        val streams = listOf(stream(1, "A"), stream(2, "B"))
        val channels = mapOf(1 to channel("g"), 2 to channel("g"))
        val visible = MetadataPresentation.visibleStreams(streams, channels, true)
        assertEquals(1, visible.size)
        assertEquals(1, visible[0].streamId)
        assertEquals("A", visible[0].name)
        assertEquals(2, streams.size) // the ingestion list is untouched
    }

    private fun channel(group: String?): MetadataChannel = MetadataChannel(
        epgId = null,
        logo = null,
        category = null,
        current = null,
        next = null,
        duplicateGroup = group,
    )

    private fun stream(id: Int, name: String): XtreamLiveStream = XtreamLiveStream(
        num = id,
        name = name,
        streamType = "live",
        streamId = id,
        streamIcon = "",
        epgChannelId = "",
        added = "",
        categoryId = "101",
        customSid = "",
        tvArchive = 0,
        directSource = "",
        tvArchiveDuration = 0,
    )
}
