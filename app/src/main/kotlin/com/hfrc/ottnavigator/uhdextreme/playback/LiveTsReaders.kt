package com.hfrc.ottnavigator.uhdextreme.playback

import android.net.Uri
import android.util.Log
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.TimestampAdjuster
import androidx.media3.extractor.Ac3Util
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor
import androidx.media3.extractor.ts.TsPayloadReader

/** An invalid AC3/E-AC3 sync header in Media3 1.8.1 can index beyond the sample-rate table.
 * Recover inside this audio PID, while the TS packet limit and video clock are still intact.
 * Do not restart the demuxer, mute good audio or treat unrelated loader errors as corruption.
 */
internal class SyncAudioReader(
    private val reader: TsPayloadReader,
    private val notifySkip: (Int) -> Unit = { Log.w("UHDTS","invalid_ac3_sync skipped=$it") }
) : TsPayloadReader by reader {
    private var skips = 0
    override fun consume(data: ParsableByteArray, flags: Int) {
        val end = data.limit()
        try {
            reader.consume(data, flags)
        } catch (bad: ArrayIndexOutOfBoundsException) {
            if (bad.stackTrace.none { it.className == Ac3Util::class.java.name &&
                    it.methodName == "parseAc3SyncframeInfo" }) throw bad
            // PesReader can temporarily shorten the limit. Reset it before returning to TsExtractor.
            data.setLimit(end)
            data.setPosition(end)
            reader.seek()
            skips++
            if (skips == 1 || skips % 128 == 0) notifySkip(skips)
        }
    }
}

internal class LiveTsReaders(
    private val stock: TsPayloadReader.Factory = DefaultTsPayloadReaderFactory(0, emptyList())
) : TsPayloadReader.Factory by stock {
    override fun createPayloadReader(streamType: Int, esInfo: TsPayloadReader.EsInfo): TsPayloadReader? {
        val reader = stock.createPayloadReader(streamType, esInfo) ?: return null
        return when (streamType) {
            TsExtractor.TS_STREAM_TYPE_AC3, TsExtractor.TS_STREAM_TYPE_E_AC3 -> SyncAudioReader(reader)
            else -> reader
        }
    }
}

internal class LiveTsExtractors(
    private val factory: DefaultExtractorsFactory = DefaultExtractorsFactory()
) : ExtractorsFactory by factory {
    private fun protect(list: Array<Extractor>): Array<Extractor> {
        for (i in list.indices) if (list[i] is TsExtractor) {
            list[i] = TsExtractor(TsExtractor.MODE_SINGLE_PMT, 0, DefaultSubtitleParserFactory(),
                TimestampAdjuster(0L), LiveTsReaders(), TsExtractor.DEFAULT_TIMESTAMP_SEARCH_BYTES)
        }
        return list
    }
    override fun createExtractors() = protect(factory.createExtractors())
    override fun createExtractors(uri: Uri, responseHeaders: Map<String,List<String>>) =
        protect(factory.createExtractors(uri, responseHeaders))
}
