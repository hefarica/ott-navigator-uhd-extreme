package com.hfrc.ottnavigator.uhdextreme.ingest

import com.hfrc.ottnavigator.uhdextreme.net.EpgListing
import java.net.URL
import org.junit.Assert.*
import org.junit.Test

class GuideBatchTest {
    private val now = 1700000000L
    private val event = GuideEvent("demo",now,now+3600,"Primera parte","A")
    private val listing = EpgListing("12","a","Partido","es","2023-11-14 17:13:20","2023-11-14 18:13:20",
        "Hora de Colombia","demo",now.toString(),(now+3600).toString())

    @Test fun reloadAndDiscardExpiredCorruptOrFutureCache() {
        val page = GuidePage(listOf(listing),GuideStatus.READY,now,true)
        val data = GuideBatch("America/Bogota",now,mapOf(1 to page)).encode()
        assertEquals(page,GuideBatch.decode(data,now+1)?.pages?.get(1))
        assertTrue(GuideBatch.decode(data,now+3600)!!.pages.isEmpty())
        assertTrue(GuideBatch.decode(data,now-1)!!.pages.isEmpty())
        assertNull(GuideBatch.decode(data.copyOf(5),now))
    }
    @Test fun twoHourBoundaryAndPriorityAreBounded() {
        val batch = GuideBatch("UTC",now)
        assertFalse(batch.due(now+7199))
        assertTrue(batch.due(now+7200))
        assertTrue(batch.due(now-1))
        val ids = GuideBatch.priority(listOf(302,4,302),listOf(5,0),listOf(6,7),(1..26000).toList())
        assertEquals(24,ids.distinct().size)
        assertEquals(listOf(302,4,5,6,7),ids.take(5))
    }
    @Test fun eventComparisonCoversChangedTitlesAndTimes() {
        assertEquals(event,GuideEvent.decode(event.bytes()))
        assertArrayEquals(event.bytes(),event.copy().bytes())
        assertFalse(event.bytes().contentEquals(event.copy(title="Otra").bytes()))
        assertFalse(event.bytes().contentEquals(event.copy(until=now+5).bytes()))
        assertFalse(event.useful(now+3600))
        assertFalse(event.copy(channel="").useful(now))
    }
    @Test fun xmltvClockRequiresExplicitOffset() {
        assertEquals(now,GuideEvent.epoch("20231114171320 -0500"))
        assertEquals(now,GuideEvent.epoch("20231114221320 +0000"))
        assertNull(GuideEvent.epoch("20231114221320"))
        assertNull(GuideEvent.epoch("20231314221320 +0000"))
    }
    @Test fun remoteDeltasRequireExplicitSameOriginTlsAdvertisement() {
        val origin = URL("https://example.invalid/xmltv.php")
        fun resolve(link: String) = GuideEvents.endpoint(origin,"<"+link+">; rel=updates; type=text/event-stream")
        assertEquals("https://example.invalid/schedule",resolve("/schedule")?.toString())
        assertNull(resolve("http://example.invalid/schedule"))
        assertNull(resolve("https://outside.invalid/"))
        assertNull(resolve("https://example.invalid:8443/schedule"))
        assertNull(GuideEvents.endpoint(origin,null))
        assertNull(GuideEvents.endpoint(origin,"</subscribe>; rel=updates"))
    }
}
