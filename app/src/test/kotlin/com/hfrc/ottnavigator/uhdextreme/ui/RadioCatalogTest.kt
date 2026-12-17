package com.hfrc.ottnavigator.uhdextreme.ui

import com.hfrc.ottnavigator.uhdextreme.net.XtreamCategory
import com.hfrc.ottnavigator.uhdextreme.net.XtreamLiveStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioCatalogTest {

    private fun category(id: String, name: String) = XtreamCategory(id, name, 0)

    private fun stream(
        num: Int,
        name: String,
        streamId: Int,
        categoryId: String = "",
        categoryIds: List<String> = emptyList(),
    ) = XtreamLiveStream(
        num = num,
        name = name,
        streamType = "live",
        streamId = streamId,
        streamIcon = "",
        epgChannelId = "",
        added = "",
        categoryId = categoryId,
        customSid = "",
        tvArchive = 0,
        directSource = "",
        tvArchiveDuration = 0,
        categoryIds = categoryIds,
    )

    @Test
    fun `empty state is preserved when no Radio category exists`() {
        val stations = RadioCatalog.stations(
            listOf(category("1", "Deportes")),
            listOf(stream(1, "Canal", 101, "1")),
        )
        assertTrue(stations.isEmpty())
        assertTrue(RadioCatalog.stations(emptyList(), emptyList()).isEmpty())
    }

    @Test
    fun `only Radio categories and their streams are listed`() {
        val categories = listOf(
            category("1", "Deportes"),
            category("2", "Radio"),
            category("3", "Radio FM"),
        )
        val streams = listOf(
            stream(1, "Canal Deportes", 101, "1"),
            stream(2, "Radio Uno", 102, "2"),
            stream(3, "Radio Dos", 103, categoryIds = listOf("3")),
        )
        val stations = RadioCatalog.stations(categories, streams)
        assertEquals(listOf(102, 103), stations.map { it.streamId })
        assertEquals(listOf("Radio", "Radio FM"), RadioCatalog.radioCategories(categories).map { it.categoryName })
    }

    @Test
    fun `duplicate categories and streams are returned once`() {
        val categories = listOf(
            category("2", "Radio"),
            category("2", "Radio"),
            category("3", "radio"),
        )
        val streams = listOf(
            stream(1, "Radio Uno", 102, "2"),
            stream(1, "Radio Uno", 102, "2"),
            stream(2, "Radio Dos", 103, "3"),
        )
        val stations = RadioCatalog.stations(categories, streams)
        assertEquals(2, stations.size)
        assertEquals(listOf(102, 103), stations.map { it.streamId })
        assertEquals(2, RadioCatalog.radioCategories(categories).size)
    }

    @Test
    fun `station label preserves show_numbers`() {
        val station = stream(7, "Radio Siete", 107, "2")
        assertEquals("7  Radio Siete", RadioCatalog.label(station, showNumbers = true))
        assertEquals("Radio Siete", RadioCatalog.label(station, showNumbers = false))
        assertEquals(107, station.streamId)
        assertTrue(!RadioCatalog.label(station, true).contains("FHD"))
    }
}
