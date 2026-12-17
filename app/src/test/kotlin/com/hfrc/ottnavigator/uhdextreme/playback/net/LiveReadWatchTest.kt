package com.hfrc.ottnavigator.uhdextreme.playback.net

import com.hfrc.ottnavigator.uhdextreme.net.TomaNet
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Test

class LiveReadWatchTest {
    @Test fun profileTimerOnlyCoversAnOutstandingRead() {
        val closed = AtomicInteger()
        val watch = LiveReadWatch(100) { closed.incrementAndGet() }
        val stream = watch.observe(ByteArrayInputStream(byteArrayOf(1,2,3)))
        try {
            assertEquals(1,stream.read())
            Thread.sleep(280)
            assertEquals(2,stream.read())
            assertEquals(0,closed.get())
        } finally { watch.close() }
        watch.run()
        assertEquals(0,closed.get())
    }

    @Test fun blockedTsDisconnectsBeforeOpeningSecondBodyWithOnePermit() {
        val url="https://example.invalid/live/fixture.ts"
        val limiter = SingleConnectionLimiter(1)
        val opens=AtomicInteger()
        val cancel = CountDownLatch(1)
        val original=TomaNet.enabled
        val opener=UrlConnectionHttpOpener {
            val attempt=opens.incrementAndGet()
            object:HttpURLConnection(URL(url)) {
                override fun connect() {}
                override fun usingProxy()=false
                override fun disconnect(){ if(attempt==1) cancel.countDown() }
                override fun getResponseCode()=200
                override fun getHeaderFields()=emptyMap<String,List<String>>()
                override fun getInputStream(): InputStream {
                    assertEquals(120,readTimeout)
                    assertEquals(1500,connectTimeout)
                    return if(attempt>1) ByteArrayInputStream(byteArrayOf(71))
                    else object:InputStream() {
                        override fun read():Int {
                            check(cancel.await(2500,TimeUnit.MILLISECONDS))
                            return -1
                        }
                    }
                }
            }
        }
        try {
            TomaNet.enabled=true
            val before=TomaNet.counts()[2]
            val engine=ResilientHttpEngine(opener, HttpRetryPolicy(maxRetries=0),
                limiter=limiter,connectTimeoutMs=3500, readTimeoutMs=120, openFromZero=true)
            engine.open(url,0,-1).use {
                try { it.read(ByteArray(1),0,1); fail("expected timeout") }
                catch (_:SocketTimeoutException) { assertEquals(1,limiter.active) }
            }
            assertEquals(0,limiter.active)
            engine.open(url,0,-1).use {
                val dst=ByteArray(1)
                assertEquals(1,it.read(dst,0,1))
                assertEquals(71,dst[0].toInt())
            }
            assertEquals(before+2,TomaNet.counts()[2])
            assertEquals(2,opens.get())
            assertEquals(0,limiter.active)
        } finally { TomaNet.enabled=original }
    }

    @Test fun segmentReadsRetainTheH3Timeout() {
        val url="https://example.invalid/seg.m4s"
        val opener=UrlConnectionHttpOpener {
            object:HttpURLConnection(URL(url)) {
                override fun connect(){assertEquals(20_000,readTimeout)}
                override fun usingProxy()=false
                override fun disconnect(){}
                override fun getResponseCode()=200
                override fun getHeaderFields()=emptyMap<String,List<String>>()
                override fun getInputStream()=ByteArrayInputStream(byteArrayOf(1))
            }
        }
        opener.open(url,emptyMap(),3500,20_000).use { assertEquals(1,it.inputStream.read()) }
    }

    @Test fun slowLinksRegainTheirConfiguredBudgetAfterFastAttempts() {
        val l=SingleConnectionLimiter(1)
        assertEquals(3500,l.liveConnectBudget(3500,false))
        assertEquals(listOf(1500,2250,3500,3500),List(4){l.liveConnectBudget(3500,true)})
        l.liveConnected()
        assertEquals(1500,l.liveConnectBudget(3500,true))
        assertEquals(900,l.liveConnectBudget(900,true))
    }
}
