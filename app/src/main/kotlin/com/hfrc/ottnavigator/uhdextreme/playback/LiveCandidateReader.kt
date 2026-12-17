package com.hfrc.ottnavigator.uhdextreme.playback

import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.util.TimestampAdjuster
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.DiscardingTrackOutput
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ForwardingTrackOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor
import java.io.InterruptedIOException

/** Parse a bounded prefix from the caller's existing live connection, without a decoder. */
internal object LiveCandidateReader {
    fun inspect(input: DataReader, candidate: LiveCandidate, floorUs: () -> Long?): Boolean {
        val clock = TimestampAdjuster(0L)
        val source = DefaultExtractorInput(input, 0L, C.LENGTH_UNSET.toLong())
        val position = PositionHolder()
        val extractor = TsExtractor(TsExtractor.MODE_SINGLE_PMT, 0, DefaultSubtitleParserFactory(),
            clock, DefaultTsPayloadReaderFactory(0, emptyList()), TsExtractor.DEFAULT_TIMESTAMP_SEARCH_BYTES)
        try {
            extractor.init(object : ExtractorOutput {
                override fun endTracks() = Unit
                override fun seekMap(seekMap: SeekMap) = Unit
                override fun track(id: Int, type: Int): TrackOutput {
                    val video = type == C.TRACK_TYPE_VIDEO
                    if (!video && type != C.TRACK_TYPE_AUDIO) return DiscardingTrackOutput()
                    return object : ForwardingTrackOutput(DiscardingTrackOutput()) {
                        private var valid = false
                        override fun format(format: Format) {
                            valid = if (video) {
                                format.sampleMimeType?.startsWith("video/") == true &&
                                    format.width > 0 && format.height > 0
                            } else {
                                format.sampleMimeType?.startsWith("audio/") == true &&
                                    format.channelCount > 0 && format.sampleRate > 0
                            }
                        }

                        override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int,
                            cryptoData: TrackOutput.CryptoData?) {
                            val shift = clock.timestampOffsetUs
                            if (!valid || size <= 0 || timeUs == C.TIME_UNSET || shift == C.TIME_UNSET) return
                            // The floor is in sender time, not the extractor's local zero-based time.
                            candidate.sample(video, flags and C.BUFFER_FLAG_KEY_FRAME != 0,
                                timeUs - shift, true)
                        }
                    }
                }
            })
            while (!Thread.currentThread().isInterrupted) {
                if (extractor.read(source, position) != Extractor.RESULT_CONTINUE) return false
                if (candidate.ready(floorUs())) return !Thread.currentThread().isInterrupted
            }
            throw InterruptedIOException("live candidate cancelled")
        } finally {
            extractor.release()
        }
    }
}
