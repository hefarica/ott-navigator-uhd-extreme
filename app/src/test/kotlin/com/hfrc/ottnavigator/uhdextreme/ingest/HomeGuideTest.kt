package com.hfrc.ottnavigator.uhdextreme.ingest

import com.hfrc.ottnavigator.uhdextreme.net.*
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.GZIPOutputStream
import org.junit.Assert.*
import org.junit.Test

class HomeGuideTest {
    private val now = 1704067200L
    private val channel = XtreamLiveStream(1,"Deportes","live",42,"","Sports.HD","","5","",0,"",0)
    private val input = IngestUiState(connected = true,streams = listOf(channel))
    private val ids = mapOf("Sports.HD" to listOf(42,43))
    private val xml = """
        <tv>
          <channel id="Sports.HD"><icon src="https://example.invalid/logo.png"/></channel>
          <programme channel="sports.hd" start="20231231190000 -0500" stop="20231231211000 -0500"><title>Wrong</title></programme>
          <programme channel="Sports.HD" start="20231231190000 -0500" stop="20231231211000 -0500">
            <title>Alpha &amp; Beta</title><category>Sport</category><category>Soccer</category>
            <icon src="https://example.invalid/art.png"/><desc>Final</desc><home_team>Alpha</home_team><away-team>Beta</away-team>
          </programme>
          <programme channel="Sports.HD" start="20231231190000" stop="20231231211000"><title>Floating</title></programme>
          <programme channel="Sports.HD" start="20231231180000 -0500" stop="20231231190000 -0500"><title>Over</title></programme>
        </tv>
    """.trimIndent()

    @Test fun sidecarAndCurrentListingsUseAccountAndStreamBoundaries() {
        val data = MetadataParser.parse("""
            {"channels":{"42":{"category":"Sport","current":{
            "title":"Final","start":"2024-01-01T00:00:00Z","end":"2024-01-01T03:00:00+01:00",
            "home_team":"Alpha","away_team":"Beta","home_badge":"one","away_badge":"two","poster":"art"},
            "next":{"title":"Next","start":"1704074400000","end":"1704078000"}},
            "99":{"current":{"title":"Absent","start":"1704067200","end":"1704074400"}}}}
        """)!!
        val entry = EpgListing("1","x","Duplicate","en","","","","Sports.HD","1704067200","1704074400")
        val state = input.copy(metadata=data,selectedStream=channel,epgListings=listOf(entry))
        val home = HomeGuide.cached(state,now)
        assertEquals(listOf("Final","Next"),home.map { it.title })
        assertEquals("art",home.first().artwork)
        assertEquals("Alpha",home.first().homeTeam)
        assertEquals("two",home.first().awayBadge)
        assertEquals(now+7200,home.first().end)
        assertTrue(HomeGuide.cached(state.copy(connected=false),now).isEmpty())
        assertTrue(HomeGuide.cached(state.copy(streams=listOf(channel.copy(isAdult=1))),now).isEmpty())
        assertEquals("Duplicate",HomeGuide.cached(state.copy(metadata=MetadataDocument.EMPTY),now).single().title)
    }

    @Test fun xmlMatchesExactIdAndReusesProgrammeForVariantsWithCorrectTimezone() {
        val rows = HomeGuideXml.read(xml.byteInputStream(),ids,now) {}
        assertEquals(listOf(42,43),rows.map { it.streamId })
        assertEquals("Alpha & Beta",rows.first().title)
        assertEquals(now,rows.first().start)
        assertEquals("Sport Soccer",rows.first().category)
        assertEquals("https://example.invalid/art.png",rows.first().artwork)
        assertEquals("Final",rows.first().description)
        assertEquals("Alpha",rows.first().homeTeam)
        assertEquals("Beta",rows.first().awayTeam)
    }

    @Test fun acceptsGzipAndBoundsBothPayloads() {
        val bytes = ByteArrayOutputStream().also { out ->
            GZIPOutputStream(out).use { it.write(xml.toByteArray()) }
        }.toByteArray()
        fun read(wire: Int,expanded: Int) {
            HomeGuide.readBounded(bytes.inputStream(),wire,expanded,{}) {
                assertEquals(2,HomeGuideXml.read(it,ids,now) {}.size)
            }
        }
        read(bytes.size,xml.toByteArray().size)
        assertTrue(runCatching { read(bytes.size-1,2048) }.isFailure)
        assertTrue(runCatching { read(bytes.size,32) }.isFailure)
    }

    @Test fun ignoresExtraFieldsAndSkipsExpiredAndMalformedPrograms() {
        val row = HomeGuide.short("""{"epg_listings":[
          {"title":"expired","start_timestamp":1704067190,"stop_timestamp":"1704067200"},
          {"title":"RmluYWw=","extra":true,"start_timestamp":"1704067200","stop_timestamp":1704070200},
          {"title":"bad entry"}]}""",42,now).single()
        assertEquals("Final",row.title)
        assertEquals(42,row.streamId)
    }

    @Test fun cancellationAppliesBeforeOpeningAndDuringXml() {
        var checks = 0
        assertTrue(HomeGuide.refresh(input,now,{ checks++; false },Regex("News")).isEmpty())
        assertEquals(1,checks)
        assertTrue(runCatching {
            HomeGuideXml.read(xml.byteInputStream(),ids,now) { throw IOException("cancel") }
        }.isFailure)
    }

    @Test fun rejectsTruncatedOrEntityBearingDocuments() {
        val dtd = """<!DOCTYPE tv [<!ENTITY injected "test">]>"""
        for (invalid in listOf(xml.dropLast(5),dtd+xml,"<html/>")) {
            assertTrue(runCatching { HomeGuideXml.read(invalid.byteInputStream(),ids,now) {} }.isFailure)
        }
    }
}
