package com.hfrc.ottnavigator.uhdextreme.ingest

import com.hfrc.ottnavigator.uhdextreme.net.MetadataChannel
import com.hfrc.ottnavigator.uhdextreme.net.MetadataDocument
import com.hfrc.ottnavigator.uhdextreme.net.XtreamLiveStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class IngestMetadataStateTest {

    @Test
    fun `default ingestion state has no metadata and is the pre-t54 fallback`() {
        val state = IngestUiState()
        assertTrue(state.metadata.channels.isEmpty())
        assertEquals(MetadataDocument.EMPTY, state.metadata)
        assertTrue(state.streams.isEmpty())
    }

    @Test
    fun `attaching metadata never drops or rewrites the strict channels`() {
        val first = stream(1001, "One")
        val second = stream(1002, "Two")
        val base = IngestUiState(connected = true, streams = listOf(first, second))
        val metadata = MetadataDocument(
            generatedAt = "2026-12-10T06:30:00+00:00",
            channels = mapOf(
                1001 to MetadataChannel(null, "logo", "News", null, null, "dup"),
                9999 to MetadataChannel(null, null, null, null, null, null),
            ),
            stats = MetadataDocument.EMPTY.stats,
        )
        val withMetadata = base.copy(metadata = metadata)
        assertSame("the ingestion list must stay the same instance", base.streams, withMetadata.streams)
        assertEquals(listOf(1001, 1002), withMetadata.streams.map { it.streamId })
        assertEquals("News", withMetadata.metadata.channels.getValue(1001).category)
    }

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
