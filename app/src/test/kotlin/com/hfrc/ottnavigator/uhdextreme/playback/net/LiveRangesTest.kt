package com.hfrc.ottnavigator.uhdextreme.playback.net

import java.io.ByteArrayInputStream
import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class LiveRangesTest {
    private val initial = "https://example.invalid/live"
    private val limiter = SingleConnectionLimiter(1)
    private val calls = mutableListOf<Pair<String,Map<String,String>>>()
    private val reports = mutableListOf<Triple<Int,Boolean,Boolean>>()
    private var closes = 0

    private data class Reply(val status: Int, val body: String = "", val range: String? = null,
        val location: String? = null)

    private fun engine(vararg replies: Reply) = ResilientHttpEngine(
        opener = object : HttpConnectionOpener {
            override fun open(url: String, headers: Map<String,String>, connectTimeoutMs: Int,
                readTimeoutMs: Int): HttpConnection {
                assertEquals("previous body still open",calls.size,closes)
                assertEquals(1,limiter.active)
                assertTrue("unexpected retry",calls.size < replies.size)
                val reply = replies[calls.size]
                calls.add(url to headers)
                return object : HttpConnection {
                    override val requestUrl = url
                    override val statusCode = reply.status
                    override val contentLength = reply.body.length.toLong()
                    override val contentRangeStart = reply.range?.substringAfter(' ')?.substringBefore('-')?.toLongOrNull()
                    override val responseHeaders = mutableMapOf<String,List<String>>().apply {
                        reply.location?.let { put("location",listOf(it)) }
                        reply.range?.let { put("cOnTeNt-RaNgE",listOf(it)) }
                    }
                    override val inputStream = ByteArrayInputStream(reply.body.toByteArray())
                    override fun close() { closes++ }
                }
            }
        },
        policy = HttpRetryPolicy(maxRetries = 0), limiter = limiter, connectTimeoutMs = 300,
        readTimeoutMs = 300, openFromZero = true,
        reportRange = { status, asked, valid -> reports.add(Triple(status,asked,valid)) },
        headersProvider = { mapOf("rAnGe" to "bytes=99-", "ACCEPT-encoding" to "gzip",
            "If-Range" to "bad", "Content-Range" to "bytes 99-101/102",
            "Connection" to "keep-alive","x-fixture" to "pass") },
    )

    private fun verify(vararg ranges: String?) {
        assertEquals(ranges.size,calls.size)
        assertEquals(calls.size,closes)
        assertEquals(0,limiter.active)
        calls.forEachIndexed { i, call ->
            val h = call.second
            fun values(key: String) = h.filterKeys { it.equals(key,true) }.values.toList()
            assertEquals(listOfNotNull(ranges[i]),values("Range"))
            assertEquals(listOf("identity"),values("Accept-Encoding"))
            assertEquals(listOf("close"),values("Connection"))
            assertTrue(values("Content-Range").isEmpty())
            assertTrue(values("If-Range").isEmpty())
            assertEquals("pass",h["x-fixture"])
        }
    }

    private fun readOnce(connection: ResilientHttpConnection, expected: String) {
        assertEquals(1,limiter.active)
        val buffer = ByteArray(expected.length)
        assertEquals(expected.length.toLong(),connection.length)
        assertEquals(buffer.size,connection.read(buffer,0,buffer.size))
        assertArrayEquals(expected.toByteArray(),buffer)
        assertEquals(-1,connection.read(buffer,0,1))
        connection.close()
        connection.close()
    }

    @Test fun redirectedPartialHasExactRangeAndNoDuplicateBytes() {
        val e = engine(Reply(302,location = "/edge"),Reply(206,"abc","bytes 3-5/6"))
        readOnce(e.open(initial,3,3),"abc")
        assertEquals("https://example.invalid/edge",calls.last().first)
        assertEquals(listOf(Triple(206,true,true)),reports)
        verify("bytes=3-5","bytes=3-5")
    }

    @Test fun zeroBasedPartialMayHaveUnknownTotal() {
        readOnce(engine(Reply(206,"abc","bytes 0-2/*")).open(initial,0,-1),"abc")
        assertEquals(listOf(Triple(206,true,true)),reports)
        verify("bytes=0-")
    }

    @Test fun serverIgnoringRangeSkipsPositionOnlyOnce() {
        readOnce(engine(Reply(200,"xxxabc")).open(initial,3,-1),"abc")
        assertEquals(listOf(Triple(200,true,false)),reports)
        verify("bytes=3-")
    }

    @Test fun rejectedZeroRangeRetriesOriginalUrlSeriallyWithoutRange() {
        val e = engine(Reply(302,location = "/edge"),Reply(416),Reply(200,"fresh"))
        readOnce(e.open(initial,0,-1),"fresh")
        assertEquals(initial,calls.last().first)
        assertEquals(listOf(Triple(416,true,false),Triple(200,false,false)),reports)
        verify("bytes=0-","bytes=0-",null)
    }

    @Test fun malformedPartialAtZeroDiscardsWrongBodyBeforeFallback() {
        val e = engine(Reply(206,"old","bytes 9-11/*"),Reply(200,"new"))
        readOnce(e.open(initial,0,-1),"new")
        verify("bytes=0-",null)
    }

    @Test fun invalidPartialAtNonZeroNeverFallsBackToFreshBody() {
        for (reply in listOf(Reply(206,"abc","bytes 0-2/9"),Reply(206,"abc","bytes 3-6/9"),
                Reply(206,"abc"),Reply(416))) {
            try {
                engine(reply).open(initial,3,-1).close()
                fail("must not accept malformed partial or rewind")
            } catch (_: IOException) { }
            verify("bytes=3-")
            calls.clear()
            closes = 0
        }
    }

    @Test fun rangeBoundariesRejectOverflowEncodedMultipartAndRepeatedFields() {
        assertNull(HttpRange.request(0,-1,false))
        assertEquals("bytes=8-8",HttpRange.request(8,1,false))
        for ((position,length) in listOf(-1L to 1L,0L to 0L,1L to -2L,Long.MAX_VALUE to 2L)) {
            try { HttpRange.request(position,length,true); fail("invalid interval") }
            catch (_: IOException) { }
        }
        val base = mapOf("Content-Range" to listOf("bytes 2-4/5"))
        assertTrue(HttpRange.matches(base,2,3,3))
        assertFalse(HttpRange.matches(base,2,2,3))
        assertFalse(HttpRange.matches(base,2,3,2))
        assertFalse(HttpRange.matches(base + ("content-range" to listOf("bytes 2-4/5")),2,3,3))
        assertFalse(HttpRange.matches(base + ("Content-Encoding" to listOf("gzip")),2,3,3))
        assertFalse(HttpRange.matches(base + ("Content-Type" to listOf("multipart/byteranges")),2,3,3))
    }
}
