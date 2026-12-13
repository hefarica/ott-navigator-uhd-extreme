package com.hfrc.ottnavigator.uhdextreme.playback

import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.TimestampAdjuster
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ts.TsPayloadReader
import org.junit.Assert.*
import org.junit.Test

class SyncAudioReaderTest {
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
