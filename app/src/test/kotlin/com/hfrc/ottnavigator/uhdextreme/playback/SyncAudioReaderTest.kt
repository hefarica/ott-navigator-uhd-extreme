package com.hfrc.ottnavigator.uhdextreme.playback

import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.TimestampAdjuster
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ts.TsPayloadReader
import org.junit.Assert.*
import org.junit.Test

class SyncAudioReaderTest {
    @Test fun neverReclassifyOnOneSyncWordOrHealthyPlayback() {
        val p = LiveAudioProbe()
        val header = byteArrayOf(0,0,1,-67,0,0,-128,0,1,0,-1,-15,0)
        repeat(2) { p.inspect(257,header,0,header.size) }
        assertFalse(p.isolate(true))
        p.inspect(257,header,0,header.size)
        assertFalse(p.isolate(false))
        assertTrue(p.isolate(true))
        assertEquals(15,p.repair[257])
        assertFalse(p.isolate(true))
    }
    @Test fun blockedAudioAfterMalformedSamplesAndHealthySecondPid() {
        val p = LiveAudioProbe()
        repeat(95) { p.packet(257); p.packet(258); p.sample(257); p.sample(258) }
        p.bad(257)
        assertFalse(p.isolate(true))
        assertTrue(p.isolate(true,true))
        assertEquals(setOf(257),p.excluded)
    }

    @Test fun isolateOnlyBrokenPidWhenStartupCannotAdvance() {
        val p = LiveAudioProbe()
        repeat(180) { p.packet(257); p.packet(258) }
        repeat(20) { p.sample(258) }
        p.bad(257)
        assertFalse(p.isolate(false))
        assertTrue(p.isolate(true))
        assertEquals(setOf(257),p.excluded)
        assertFalse(p.isolate(true))
        assertTrue(LiveAudioProbe().excluded.isEmpty())
    }
    @Test fun healthyOrBrieflyDelayedAudioRemainsEligible() {
        val p = LiveAudioProbe()
        repeat(10) { p.packet(19) }
        p.bad(20)
        repeat(200) { p.packet(20); p.sample(20) }
        assertFalse(p.isolate(true))
        assertTrue(p.excluded.isEmpty())
    }

    private class Fake(val source: String) : TsPayloadReader {
        var resets = 0
        var good = 0
        override fun seek() { resets++ }
        override fun init(t: TimestampAdjuster, o: ExtractorOutput, g: TsPayloadReader.TrackIdGenerator) {}
        override fun consume(data: ParsableByteArray, flags: Int) {
            if (flags == 1) {
                data.setLimit(80)
                throw ArrayIndexOutOfBoundsException().apply {
                    stackTrace = arrayOf(StackTraceElement(source,"parseAc3SyncframeInfo","Ac3Util.java",319))
                }
            }
            good++
        }
    }
    @Test fun headerFailurePreservesTsBoundaryAndFollowingAudio() {
        val f = Fake("androidx.media3.extractor.Ac3Util")
        var logged = 0
        val guarded = SyncAudioReader(f) { logged = it }
        val data = ParsableByteArray(ByteArray(376),188)
        guarded.consume(data,1)
        assertEquals(188,data.limit())
        assertEquals(188,data.position)
        assertEquals(1,f.resets)
        assertEquals(1,logged)
        data.setLimit(376)
        guarded.consume(data,0)
        assertEquals(1,f.good)
    }
    @Test(expected = ArrayIndexOutOfBoundsException::class)
    fun unrelatedBugStillPropagates() {
        SyncAudioReader(Fake("other.Reader")).consume(ParsableByteArray(188),1)
    }
}
