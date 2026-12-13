package com.hfrc.ottnavigator.uhdextreme.ui

import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class ChannelArtTest {
    @get:Rule val temp = TemporaryFolder()
    private val base = "https://example.invalid/"
    @Test fun blankSidecarAndMalformedAddressesFallBackToCatalogue() {
        assertEquals(listOf(base+"logo.png"),ChannelArt.urls(base," ","/logo.png"))
        assertEquals(listOf(base+"logo%201.png"),ChannelArt.urls(base,"null","logo 1.png"))
        assertEquals(listOf(base+"2.jpg"),ChannelArt.urls(base,"file:///etc/hosts",base+"2.jpg"))
        assertEquals(2,ChannelArt.urls(base,"//example.invalid/a","b").size)
        assertEquals(1,ChannelArt.urls(base,"//example.invalid/a",base+"a").size)
        assertTrue(ChannelArt.urls(base,"https://user:secret@example.invalid/a","0").isEmpty())
    }
    @Test fun reuseAcrossLaunchesAndSeparateSignedLocations() {
        val folder = temp.newFolder()
        val link = base+"private-logo.png?test=abc"
        val data = byteArrayOf(2,4,12)
        ChannelArt.store(folder,link,data)
        val file = folder.listFiles()!!.single()
        assertTrue(file.name.matches(Regex("[a-f0-9]{64}")))
        assertArrayEquals(data,ChannelArt.read(folder,link,file.lastModified()))
        assertNull(ChannelArt.read(folder,link+"1",file.lastModified()))
        assertNull(ChannelArt.read(folder,link,file.lastModified()+ChannelArt.MAX_AGE))
        assertNull(ChannelArt.read(folder,link,file.lastModified()-1))
    }
    @Test fun oversizedImagesAreNotStoredAndCacheIsBounded() {
        val folder = temp.newFolder()
        ChannelArt.store(folder,"large",ByteArray(ChannelArt.MAX_BYTES+1))
        assertEquals(0,folder.listFiles()!!.size)
        val data = ByteArray(ChannelArt.MAX_BYTES)
        repeat(13) { ChannelArt.store(folder,"image"+it,data) }
        assertEquals(12,folder.listFiles()!!.size)
    }
}
