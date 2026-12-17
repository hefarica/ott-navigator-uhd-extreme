package com.hfrc.ottnavigator.uhdextreme.playback

import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.ByteArrayInputStream
import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class LiveReadAheadTest {
    @Test fun serialBurstDrainsWithoutLossOrDoubleCountingAfterThrottle() {
        val payload = ByteArray(508_231) { (it % 251).toByte() }
        val source = ByteArrayInputStream(payload)
        val meter = LiveTraffic().apply { reads = 99 }
        val reader = LiveReadAhead(meter, source::available, { 71L }, source::read)
        val out = ByteArray(payload.size)
        assertEquals(12, meter.reads)
        assertEquals(0, reader.read(out, 0, 0))
        assertEquals(-1L, meter.lastByte)
        assertEquals(188, reader.read(out, 0, 188))
        assertEquals(12 * 32768L, meter.total)
        assertEquals(11L, meter.extraReads)
        meter.reads = 0
        assertEquals(1, meter.reads)
        var at = 188
        while (at < out.size) {
            val n = reader.read(out, at, minOf(509, out.size - at))
            assertTrue(n > 0)
            at += n
        }
        assertArrayEquals(payload, out)
        assertEquals(-1, reader.read(out, 0, out.size))
        assertEquals(payload.size.toLong(), meter.total)
        assertEquals(71L, meter.lastByte)
        assertEquals(11L, meter.extraReads)
    }

    @Test fun noExtraReadWhileNoBytesAreReady() {
        val meter = LiveTraffic().apply { reads = 12 }
        var calls = 0
        val reader = LiveReadAhead(meter, { 0 }, { 20L }) { _, _, _ ->
            calls++
            188
        }
        assertEquals(188, reader.read(ByteArray(256), 0, 256))
        assertEquals(1, calls)
        assertEquals(0L, meter.extraReads)
    }

    @Test fun timeBudgetBoundsExtraWorkAndHonoursAvailableBytes() {
        val meter = LiveTraffic().apply { reads = 12 }
        var now = 100L
        var calls = 0
        val reader = LiveReadAhead(meter, { 7 }, { now }) { _, _, requested ->
            if (calls++ > 0) assertEquals(7, requested)
            now += 2
            7
        }
        assertEquals(14, reader.read(ByteArray(256), 0, 256))
        assertEquals(2, calls)
        assertEquals(1L, meter.extraReads)
        assertEquals(104L, meter.lastByte)
    }

    @Test fun extraFailureAndEofAreDeliveredOnlyAfterPrefixAndCloseOnce() {
        for (kind in listOf("read", "eof")) {
            val log = mutableListOf<String>()
            val source = object : DataSource {
                override fun addTransferListener(transferListener: TransferListener) = Unit
                override fun open(dataSpec: DataSpec) = error("unused")
                override fun close() { log.add("closed") }
                override fun getUri(): android.net.Uri? = null
                override fun read(buffer: ByteArray, offset: Int, length: Int): Int = error("unused")
            }
            val meter = LiveTraffic().apply { reads = 3 }
            var calls = 0
            val reader = LiveReadAhead(meter, { 16 }, { 17L }) { _, _, _ ->
                if (++calls == 1) 16 else if (kind == "read") throw IOException("fixture") else -1
            }
            val body = LiveBody(source, ahead = reader) { log.add(it) }
            repeat(4) { assertEquals(4, body.read(ByteArray(4), 0, 4)) }
            assertTrue(log.isEmpty())
            repeat(2) { assertEquals(-1, body.read(ByteArray(4), 0, 4)) }
            assertEquals(listOf("closed", kind), log)
            assertEquals(2, calls)
            assertEquals(16L, meter.total)
        }
    }

    @Test fun newOpenDiscardsPriorStagingAndPendingErrors() {
        val meter = LiveTraffic().apply { reads = 3 }
        var calls = 0
        val reader = LiveReadAhead(meter, { 2 }, { 42L }) { data, at, _ ->
            if (++calls == 2) throw IOException("fixture")
            data[at] = calls.toByte()
            2
        }
        val out = ByteArray(2)
        assertEquals(1, reader.read(out, 0, 1))
        assertTrue(reader.pending)
        reader.reset()
        meter.reads = 1
        assertEquals(2, reader.read(out, 0, 2))
        assertEquals(3, out[0].toInt())
    }
}
