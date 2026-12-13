package com.hfrc.ottnavigator.uhdextreme.playback.net

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException

class LiveHandoffTest {
    private val limiter = SingleConnectionLimiter(1)
    private var opens = 0
    private var closes = 0

    private fun engine(bytes: ByteArray) = ResilientHttpEngine(
        opener = object : HttpConnectionOpener {
            override fun open(url: String, headers: Map<String,String>, connectTimeoutMs: Int,
                readTimeoutMs: Int): HttpConnection {
                assertFalse(headers.keys.any { it.equals("Range",true) })
                assertEquals(1,limiter.active)
                opens++
                return object : HttpConnection {
                    override val requestUrl = url
                    override val statusCode = 200
                    override val contentLength = -1L
                    override val contentRangeStart: Long? = null
                    override val responseHeaders = emptyMap<String,List<String>>()
                    override val inputStream = ByteArrayInputStream(bytes)
                    override fun close() { closes++ }
                }
            }
        }, limiter = limiter, connectTimeoutMs = 300, readTimeoutMs = 300)

    @Test fun prefixAndRemainingBodyAreDeliveredOnceInOrder() {
        val bytes = ByteArray(188*7) { it.toByte() }
        val slot = LiveSlot(LiveHandoff.prepare(engine(bytes),"https://example.invalid/live",188*3))
        assertEquals(1,limiter.active)
        val body = checkNotNull(slot.take())
        assertNull(slot.take())
        val read = ByteArray(bytes.size)
        var pos = 0
        while (pos < bytes.size) {
            val n = body.read(read,pos,minOf(271,bytes.size-pos))
            assertTrue(n>0)
            pos += n
        }
        assertEquals(-1,body.read(read,0,1))
        assertArrayEquals(bytes,read)
        body.close()
        assertEquals(1,opens)
        assertEquals(1,closes)
        assertEquals(0,limiter.active)
    }

    @Test fun cancellationAndEmptyResponsesAlwaysReleaseTheSingleConnection() {
        repeat(10) {
            val slot = LiveSlot(LiveHandoff.prepare(engine(ByteArray(188)),"https://example.invalid/live",188))
            checkNotNull(slot.take()).close()
            assertNull(slot.take())
            assertEquals(0,limiter.active)
        }
        try {
            LiveHandoff.prepare(engine(byteArrayOf()),"https://example.invalid/live",188)
            fail("no data")
        } catch (_: IOException) { }
        assertEquals(11,closes)
        assertEquals(0,limiter.active)
    }
}
