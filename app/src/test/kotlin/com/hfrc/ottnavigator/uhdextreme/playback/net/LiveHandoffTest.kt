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

    @Test fun candidateParseDoesNotConsumeOrDuplicateBytesForTheRenderer() {
        val bytes = ByteArray(211111) { (it * 7 + it/17).toByte() }
        val checked = ByteArray(135001)
        val body = LiveHandoff.prepare(engine(bytes),"https://example.invalid/live",153320) { input ->
            var n = 0
            while (n < checked.size) n += input.read(checked,n,minOf(997,checked.size-n))
            true
        }
        assertEquals(1,limiter.active)
        assertArrayEquals(bytes.copyOf(checked.size),checked)
        val rendered = ByteArray(bytes.size)
        var at = 0
        while (at < bytes.size) {
            val n = body.read(rendered,at,minOf(bytes.size-at,4097))
            assertTrue(n > 0)
            at += n
        }
        assertArrayEquals(bytes,rendered)
        body.close()
        assertEquals(0,limiter.active)
        assertEquals(1,opens)
    }
    @Test fun invalidOrOverBudgetCandidateLeavesSlotFree() {
        repeat(2) { i ->
            try {
                LiveHandoff.prepare(engine(ByteArray(3000)),"https://example.invalid/live",200) { input ->
                    val scratch = ByteArray(200)
                    input.read(scratch,0,scratch.size)
                    if (i == 1) input.read(scratch,0,1)
                    false
                }
                fail("invalid candidate")
            } catch (_: IOException) { }
            assertEquals(0,limiter.active)
        }
        assertEquals(2,closes)
    }

    @Test fun longOverlapKeepsOneConnectionAndOnlyOneWindow() {
        val overlap = 46_198_050
        val max = 12*1024*1024
        val bytes = ByteArray(overlap+300_000) { ((it shr 4) + it%37).toByte() }
        val scratch = ByteArray(8191)
        val body = LiveHandoff.prepare(engine(bytes),"https://example.invalid/live",max,mayRoll={true}) { input ->
            var checked = 0
            while (checked < overlap) {
                val n = input.read(scratch,0,scratch.size)
                assertTrue(n > 0)
                assertTrue(scratch[0] == bytes[checked] && scratch[n-1] == bytes[checked+n-1])
                checked += n
            }
            true
        }
        assertTrue(body.size <= max)
        assertTrue(body.rolled > 0L && body.rolled % 188 == 0L)
        assertTrue(body.rolled+body.size >= overlap)
        assertEquals(1,limiter.active)
        val start = body.rolled.toInt()
        val output = ByteArray(bytes.size-start)
        var at = 0
        while (at < output.size) {
            val n = body.read(output,at,minOf(output.size-at,11003))
            assertTrue(n > 0)
            at += n
        }
        assertArrayEquals(bytes.copyOfRange(start,bytes.size),output)
        body.close()
        assertEquals(0,limiter.active)
        assertEquals(1,opens)
        assertEquals(1,closes)
    }
}
