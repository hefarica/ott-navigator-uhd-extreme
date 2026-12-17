package com.hfrc.ottnavigator.uhdextreme.net

import org.junit.Test
import org.junit.Assert.*
import java.io.ByteArrayOutputStream
import java.util.zip.*

class TomaNetTest {
    @Test fun resources() {
        val inject=mapOf("Authorization" to "forbidden","Cookie" to "forbidden","Host" to "bad","User-Agent" to "actual","range" to "bad","Content-Type" to "bad","Connection" to "close")
        listOf("player_api.php","get.php","panel_api.php","xmltv.php").forEach { assertEquals(Resource.API,TomaNet.classify(it+"?name=x.ts")) }
        listOf("x.m3u8","x.MPD","init.m4s","init.mp4","text.vtt").forEach { assertEquals(Resource.MANIFEST,TomaNet.classify(it)) }
        listOf("live.ts","file.m4s","segment.aac").forEach { assertEquals(Resource.MEDIA,TomaNet.classify(it+"?file=.mpd")) }
        Resource.values().forEach { r->
            val h=TomaNet.headers(r,inject,"bytes=0-")
            assertEquals("actual",h["User-Agent"])
            assertTrue(h.values.none { it=="bad"||it=="forbidden"||it=="close" })
            assertEquals(if(r==Resource.MEDIA)"identity" else "gzip, deflate",h["Accept-Encoding"])
            assertEquals(r==Resource.MEDIA,h.containsKey("Range"))
        }
        assertFalse(TomaNet.range("init.mp4",Resource.MANIFEST,false))
        assertFalse(TomaNet.range("x.ts",Resource.MEDIA,true))
        assertTrue(TomaNet.range("chunk.m4s",Resource.MEDIA,false))
    }
    @Test fun encoded() {
        for(mode in 0..2) {
            val buf=ByteArrayOutputStream()
            val s=if(mode==0)GZIPOutputStream(buf) else DeflaterOutputStream(buf,Deflater(5,mode==2))
            s.use{it.write("manifest".toByteArray())}
            assertEquals("manifest",TomaNet.decode(buf.toByteArray().inputStream(),if(mode==0)"gzip" else "deflate").bufferedReader().use{it.readText()})
        }
    }
    @Test fun holdAndWindow() {
        val p=PressureSession(PressurePlan(List(6){Step(minOf(it+1,4),1+it*.5,.7)},20000,12000,60,12,60,4,1.15,3,1))
        fun sample(time:Long,buffer:Long=6100,drop:Int=0,deny:Boolean=false) = p.sample(time,buffer,10000,drop,deny)
        sample(0,6000); sample(20000);assertEquals(0,p.level)
        (1..5).forEach { sample(20000L+20000L*it);assertEquals(it,p.level) }
        assertEquals(6,p.prefetch(6,40,4000))
        sample(121000,drop=1);sample(122000,drop=1);assertEquals(5,p.level)
        sample(123000,drop=1);assertEquals(4,p.level)
        sample(124000,2000);assertEquals(4,p.level)
        sample(134000);sample(135000);sample(154000);assertEquals(4,p.level)
        sample(155000);assertEquals(5,p.level)
        sample(156000,deny=true);assertEquals(1,p.level)
    }
}
