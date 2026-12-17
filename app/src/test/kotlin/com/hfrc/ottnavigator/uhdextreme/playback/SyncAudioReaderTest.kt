package com.hfrc.ottnavigator.uhdextreme.playback

import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.TimestampAdjuster
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ts.TsPayloadReader
import org.junit.Assert.*
import org.junit.Test

class SyncAudioReaderTest {
    @Test fun alignMalformedTimestampWithoutShiftingAHealthyClock() {
        assertEquals(500_000L,AacTime.anchor(500_000L,-300_000_000L))
        assertEquals(500_000L,AacTime.anchor(500_000L,3_000_000_000L))
        assertEquals(506_400L,AacTime.anchor(500_000L,506_400L))
        assertEquals(0L,AacTime.anchor(null,null))
    }

    private fun frames(): ByteArray {
        val bytes = ByteArray(2048)
        for (i in listOf(19,360,701,1042)) {
            byteArrayOf(-1,-15,76,-128,42,-65,-4).copyInto(bytes,i)
        }
        return bytes
    }
    @Test fun singleDolbyPrefixDoesNotHideContinuousAdts() {
        val bytes = frames()
        bytes[0]=11
        bytes[1]=119
        assertEquals(19,AdtsProbe.find(bytes,bytes.size))
    }
    @Test fun validatesAudioAcrossTransportBoundaries() {
        val bytes = frames()
        assertEquals(-1,AdtsProbe.find(bytes,1043))
        assertEquals(19,AdtsProbe.find(bytes,1050))
        bytes[703]=80
        assertEquals(-1,AdtsProbe.find(bytes,bytes.size))
    }
    @Test fun randomWordsAndInvalidFramesCannotReplaceTheCodec() {
        val bytes = frames()
        bytes[23]=0
        assertEquals(-1,AdtsProbe.find(bytes,bytes.size))
        assertEquals(-1,AdtsProbe.find(ByteArray(64) { -1 },64))
        assertEquals(-1,AdtsProbe.find(bytes,bytes.size+1))
    }

    @Test fun payloadFingerprintRespectsPacketEndsAndSplitSync() {
        val p = AudioSignatures()
        p.read(byteArrayOf(11),0,1,false,257)
        p.read(byteArrayOf(119,0,11,119),0,2,false,257)
        assertTrue(p.report().contains("ac3=1 "))
        assertFalse(p.read(byteArrayOf(0),0,9,false,257))
    }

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
        repeat(95) { p.packet(257); p.packet(258); if (it < 18) p.sample(257); p.sample(258) }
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
