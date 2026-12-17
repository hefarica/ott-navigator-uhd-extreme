package com.hfrc.ottnavigator.uhdextreme.ui

import com.hfrc.ottnavigator.uhdextreme.net.XtreamCategory
import com.hfrc.ottnavigator.uhdextreme.net.XtreamLiveStream
import org.junit.Assert.*
import org.junit.Test

class ChannelNavigatorTest {
    private fun stream(i: Int, name: String, category: String = "a") =
        XtreamLiveStream(i,name,"live",i*3,"","","",category,"",0,"",0)

    @Test fun fullCatalogFilterPreservesIdsAndProviderOrder() {
        val rows = (1..28000).map { stream(it, if (it % 1000 == 0) "FÚTBOL $it" else "Canal $it") }
        val search = ChannelNavigator.searchIndex(rows)
        val picked = ChannelNavigator.filter(rows,search," futbol ")
        assertEquals((1..28).map { it*3000 },picked.map { it.streamId })
        assertSame(rows,ChannelNavigator.filter(rows,search," "))
        assertEquals(84000,ChannelNavigator.filter(rows,search,"28000").single().streamId)
        assertTrue(ChannelNavigator.filter(rows,search,"sin coincidencia").isEmpty())
    }

    @Test fun selectedChannelSurvivesSortingDeletionAndListShrinking() {
        val rows = (1..750).map { stream(it,"Canal $it") }
        assertEquals(657, ChannelNavigator.position(rows,rows[657].streamId,0))
        assertEquals(92, ChannelNavigator.position(rows.reversed(),rows[657].streamId,657))
        assertEquals(19, ChannelNavigator.position(rows.take(20),rows[657].streamId,657))
        assertEquals(0, ChannelNavigator.position(emptyList(),5,100))
    }

    @Test fun pageBoundaryAndZapping() {
        assertEquals(200,ChannelNavigator.loaded(28000,200,199))
        assertEquals(400,ChannelNavigator.loaded(28000,200,200))
        assertEquals(28000,ChannelNavigator.loaded(28000,200,27999))
        assertEquals(274,ChannelNavigator.loaded(274,400,201))
        assertEquals(0,ChannelNavigator.loaded(0,200,0))
        assertEquals(0,ChannelNavigator.next(27999,1,28000))
        assertEquals(27999,ChannelNavigator.next(0,-1,28000))
        assertEquals(-1,ChannelNavigator.next(0,1,0))
    }

    @Test fun providerIsolationWithoutStoringIdentifiers() {
        val one = ChannelNavigator.provider("host/","sampleuser")
        assertEquals(one,ChannelNavigator.provider("host","sampleuser"))
        assertNotEquals(one,ChannelNavigator.provider("host","anotheruser"))
        assertNotEquals(one,ChannelNavigator.provider("alternate","sampleuser"))
        assertTrue(one.matches(Regex("[0-9a-f]{32}")))
    }

    @Test fun duplicateCategoryLabelsAndFavoritesKeepIndependentOrdering() {
        val rows = listOf(stream(3,"C","z"),stream(1,"A","a"),stream(2,"B","z"))
        val catalog = CrystalCatalog(listOf(XtreamCategory("z","TV",0),XtreamCategory("a","TV",0)),rows)
        val groups = catalog.shelves(Source.ALL,linkedSetOf(6,9),listOf(3,6),emptySet())
        assertEquals(listOf("category:z","category:a"),groups.takeLast(2).map { it.id })
        assertEquals(listOf(6,9),groups[1].streams.map { it.streamId })
        assertEquals(listOf(3,6),groups[2].streams.map { it.streamId })
        assertEquals(listOf(9,6),groups[3].streams.map { it.streamId })
        assertEquals(rows,groups.first().streams)
    }
}
