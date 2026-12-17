package com.hfrc.ottnavigator.uhdextreme.playback

import java.io.IOException
import java.net.ProtocolException
import java.net.SocketTimeoutException
import org.junit.Assert.*
import org.junit.Test

class LiveReconnectTest {
    @Test fun tntCutKeepsPlayingOldQueueAfterEmptyWarmup() {
        assertTrue(LiveReconnect.shouldPrime(true,true,18554))
        assertTrue(LiveReconnect.shouldPrime(true,true,17403))
        assertFalse(LiveReconnect.shouldPrime(true,true,305))
        assertFalse(LiveReconnect.shouldPrime(true,false,18000))
        assertFalse(LiveReconnect.shouldPrime(false,true,18000))
    }

    @Test fun transientOutageContinuesAfterThreeAndTenAndRecovers() {
        val r = LiveReturn()
        val delays = (1..180).map { r.retryDelay(it*1000L,3,true) }
        assertEquals(listOf(0L,250L,750L,1500L,2500L,4000L), delays.take(6))
        assertTrue(delays.drop(10).all { it == 8000L })
        assertEquals(180000L,r.firstFrame(181000))
        r.progress(182000,true)
        r.progress(197000,true)
        assertEquals(0L,r.retryDelay(197100,3,true))
        r.reset()
        assertFalse(r.recovering)
    }

    @Test fun noTrafficWhileOfflineAndWakeOnLink() {
        assertEquals(1250L,LiveReconnect.waitForReturn(true,0,99))
        assertEquals(0L,LiveReconnect.waitForReturn(false,0,99))
        assertEquals(100L,LiveReconnect.waitForReturn(false,199,99))
    }

    @Test fun explicitDenialIsNotNetworkLoss() {
        for (http in listOf(400,401,403,407,410,429))
            assertEquals(LiveFault.DENIED, LiveReconnect.classify(IOException(),http,2000))
        assertEquals(LiveFault.OTHER,LiveReconnect.classify(IOException(),404,2004))
        assertEquals(LiveFault.OTHER,LiveReconnect.classify(IOException(),null,2006))
        assertEquals(LiveFault.NETWORK,LiveReconnect.classify(IOException(),503,2004))
        assertEquals(LiveFault.NETWORK,LiveReconnect.classify(IOException(SocketTimeoutException()),null,2000))
        assertEquals(LiveFault.STALE,LiveReconnect.classify(IOException(StaleLiveTransport()),null,2000))
        assertEquals(LiveFault.DENIED,LiveReconnect.classify(javax.net.ssl.SSLException("fixture"),null,2001))
    }

    @Test fun protocol407WithNoProxyIsSeparateFromRealProxyChallenge() {
        val bad = ProtocolException("Received HTTP_PROXY_AUTH (407) code while not using proxy")
        assertEquals(LiveFault.SERVICE,LiveReconnect.classify(IOException(bad),null,2000))
        assertEquals(30000L,LiveReconnect.delayMs(4,30000))
        assertEquals(LiveFault.DENIED,LiveReconnect.classify(ProtocolException("407"),407,2000))
    }
}
