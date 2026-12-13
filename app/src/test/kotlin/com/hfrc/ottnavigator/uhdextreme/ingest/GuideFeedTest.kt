package com.hfrc.ottnavigator.uhdextreme.ingest

import com.hfrc.ottnavigator.uhdextreme.net.*
import org.junit.Assert.*
import org.junit.Test

class GuideFeedTest {
    private val calls = mutableListOf<String>()
    private val reports = mutableListOf<String>()
    private val valid = """{"id":28,"title":"Tm90aWNpYXM=","start_timestamp":1700000000,"stop_timestamp":"1700001800000","description":null,"has_archive":1}"""
    private val empty = """{"epg_listings":[]}"""
    private val now = 1700000000L
    private fun feed(first: String, second: String=empty, status: Int=200): GuideFeed {
        val source = object : HttpTransport {
            override fun get(url: String,headers: Map<String,String>,connectTimeoutMs: Int,readTimeoutMs: Int,
                             maxBodyBytes: Int): HttpResponse {
                calls += url.substringAfter("action=").substringBefore("&")
                assertTrue(url.contains("stream_id=311"))
                assertTrue(url.contains("player_api.php"))
                return HttpResponse(status,if (calls.size == 1) first else second,"application/json")
            }
        }
        return GuideFeed(XtreamCredentials("https://example.invalid","private-user","private-password"),
            "America/Bogota",source) { reports += it }
    }

    @Test fun extraFieldsNumericIdsMillisAndNullDescription() {
        val page = feed("""{"epg_listings":[$valid],"channel_id":32}""").fetch(311,now,true)
        assertEquals(listOf("get_short_epg"),calls)
        assertEquals("Noticias",page.current(now)?.title)
        assertEquals("28",page.current(now)?.id)
        assertEquals("",page.rows.single().description)
        assertNull(page.current(now+1800))
        assertTrue(reports.single().contains("strict=extra_field"))
        assertFalse(reports.any { "private" in it || "example.invalid" in it || "Noticias" in it })
    }
    @Test fun panelDateUsesItsTimezoneAndTextStaysReadable() {
        val row = """{"start":"2023-11-14 17:13:20","end":"2023-11-14 17:43:20","title":"Fútbol en vivo"}"""
        val page = feed("""[$row]""").fetch(311,now,true)
        assertEquals("Fútbol en vivo",page.current(now)?.title)
        assertEquals("2023-11-14 17:13:20",page.current(now)?.start)
        assertEquals("1700000000",page.current(now)?.startTimestamp)
    }
    @Test fun fallbackOnlyForSelectionDropsBadRowsAndDuplicates() {
        val page = feed(empty,"""{"epg_listings":[false,$valid,{"title":"x"},$valid]}""").fetch(311,now,true)
        assertEquals(listOf("get_short_epg","get_simple_data_table"),calls)
        assertEquals(1,page.rows.size)
        assertTrue(page.fresh(now+299,true))
        assertTrue(page.fresh(now+300,true))
        assertFalse(page.fresh(now+7200,true))
        assertFalse(page.fresh(now-1,true))
    }
    @Test fun backgroundNegativeEntryDoesNotBlockLaterFocus() {
        val page = feed(empty).fetch(311,now,false)
        assertEquals(GuideStatus.EMPTY,page.status)
        assertEquals(1,calls.size)
        assertTrue(page.fresh(now+30,false))
        assertFalse(page.fresh(now+1,true))
    }
    @Test fun staleFocusDoesNotRequestExtendedSchedule() {
        feed(empty).fetch(311,now,true) { false }
        assertEquals(1,calls.size)
    }
    @Test fun refuseRateLimitedRequestsAndNeverLogCredentials() {
        val page = feed(empty,status=429).fetch(311,now,true)
        assertEquals(GuideStatus.DENIED,page.status)
        assertEquals(1,calls.size)
        assertFalse(reports.any { "private" in it })
    }
    @Test fun malformedResponseIsDifferentFromEmpty() {
        assertEquals(GuideStatus.INVALID,feed("not json").fetch(311,now,true).status)
        assertEquals(2,calls.size)
    }

    @Test fun isolated503RetriesOnceThenYieldsToTheNextRow() {
        val p = GuidePacing()
        assertEquals(1250L,p.next(GuideStatus.OFFLINE,true,false))
        assertEquals(800L,p.next(GuideStatus.OFFLINE,true,true))
        assertEquals(360L,p.next(GuideStatus.READY,false,false))
        assertEquals(800L,p.next(GuideStatus.OFFLINE,false,false))
        assertEquals(800L,p.next(GuideStatus.OFFLINE,false,false))
        assertNull(p.next(GuideStatus.OFFLINE,false,false))
        assertNull(GuidePacing().next(GuideStatus.DENIED,true,false))
    }
    @Test fun failedRefreshKeepsCurrentProgrammeWithoutKeepingExpiredOne() {
        val old = feed("""[$valid]""").fetch(311,now,true)
        val down = GuidePage(emptyList(),GuideStatus.OFFLINE,now+1,true)
        val kept = down.retainDuringFailure(old,now+1)
        assertEquals("Noticias",kept.current(now+1)?.title)
        assertFalse(kept.fresh(now+32,true))
        assertTrue(down.retainDuringFailure(old,now+1800).rows.isEmpty())
    }
}
