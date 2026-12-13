package com.hfrc.ottnavigator.uhdextreme.playback

import android.net.Uri
import androidx.media3.common.Format
import androidx.media3.extractor.DiscardingTrackOutput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ForwardingExtractorOutput
import androidx.media3.extractor.ForwardingTrackOutput
import androidx.media3.extractor.TrackOutput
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

/** One probe per tune. Only isolate a PID if startup is blocked. Never carry a mute across zaps. */
internal class LiveAudioProbe {
    private class State(var packets: Int = 0, var errors: Int = 0, var samples: Int = 0)
    private val tracks = mutableMapOf<Int,State>()
    private val signatures = mutableMapOf<Int,MutableMap<Int,Int>>()
    @Volatile var repair = emptyMap<Int,Int>()
        private set

    /** Look only at the elementary sync word at a PES start. Never cache audio bytes. */
    @Synchronized fun inspect(pid: Int, data: ByteArray, start: Int, end: Int) {
        if (start < 0 || end > data.size || end-start < 11) return
        fun u(a: Int) = data[a].toInt() and 255
        if (u(start) != 0 || u(start+1) != 0 || u(start+2) != 1) return
        val offset = start + 9 + u(start+8)
        if (offset+1 >= end) return
        val a = u(offset)
        val b = u(offset+1)
        val kind = when {
            a == 11 && b == 119 -> TsExtractor.TS_STREAM_TYPE_AC3
            a == 255 && b and 246 == 240 -> TsExtractor.TS_STREAM_TYPE_AAC_ADTS
            a == 86 && b and 224 == 224 -> TsExtractor.TS_STREAM_TYPE_AAC_LATM
            a == 172 && b in 64..65 -> TsExtractor.TS_STREAM_TYPE_AC4
            a == 255 && b and 224 == 224 && b and 6 != 0 -> TsExtractor.TS_STREAM_TYPE_MPA
            else -> 0
        }
        val seen = signatures.getOrPut(pid) { mutableMapOf() }
        seen[kind] = (seen[kind] ?: 0)+1
    }
    @Volatile var excluded = emptySet<Int>()
        private set
    @Synchronized fun packet(id: Int) { if (id >= 0) tracks.getOrPut(id) { State() }.packets++ }
    @Synchronized fun bad(id: Int) { if (id >= 0) tracks.getOrPut(id) { State() }.errors++ }
    @Synchronized fun sample(id: Int) { if (id >= 0) tracks.getOrPut(id) { State() }.samples++ }
    @Synchronized fun isolate(blocked: Boolean, starved: Boolean = false): Boolean {
        if (!blocked || excluded.isNotEmpty()) return false
        if (repair.isEmpty()) {
            repair = signatures.mapNotNull { (id,counts) ->
                val best = counts.maxByOrNull { it.value } ?: return@mapNotNull null
                if (best.key != 0 && best.key != TsExtractor.TS_STREAM_TYPE_AC3 &&
                    best.value >= 3 && best.value * 5 >= counts.values.sum() * 4) id to best.key else null
            }.toMap()
            if (repair.isNotEmpty()) return true
        }
        excluded = tracks.filterValues { v ->
            starved && (v.errors > 0 || v.packets >= 64 && v.samples < 12) ||
            v.errors >= 2 && v.samples < 10 || v.samples == 0 && (v.errors > 0 || v.packets >= 160)
        }.keys.toSet()
        return excluded.isNotEmpty()
    }
    @Synchronized fun stats() = tracks.entries.joinToString(" ") { (id,s) ->
        "pid=$id packets=" + s.packets + " errors=" + s.errors + " samples=" + s.samples + " sync=" + signatures[id]
    }
}
private class InvalidAudioHeader : RuntimeException()

/** An invalid AC3/E-AC3 sync header in Media3 1.8.1 can index beyond the sample-rate table.
 * Recover inside this audio PID, while the TS packet limit and video clock are still intact.
 * Do not restart the demuxer, mute good audio or treat unrelated loader errors as corruption.
 */
internal class SyncAudioReader(
    private var reader: TsPayloadReader,
    private val alternative: ((Int) -> TsPayloadReader?)? = null,
    private val probe: LiveAudioProbe = LiveAudioProbe(),
    private val notifySkip: (Int) -> Unit = { Log.w("UHDTS","invalid_ac3_sync skipped=$it") }
) : TsPayloadReader by reader {
    private var skips = 0
    private var pid = -1
    private var muted = false
    private var invalid = false
    private var corrected = false
    override fun seek() = reader.seek()
    override fun init(adjuster: TimestampAdjuster, output: ExtractorOutput, ids: TsPayloadReader.TrackIdGenerator) {
        reader.init(adjuster, object : ForwardingExtractorOutput(output) {
            override fun track(id: Int, type: Int): TrackOutput {
                pid = id
                muted = id in probe.excluded
                if (muted) return DiscardingTrackOutput()
                return object : ForwardingTrackOutput(super.track(id,type)) {
                    override fun format(format: Format) {
                        invalid = format.sampleMimeType.isNullOrBlank() ||
                            format.sampleRate <= 0 || format.channelCount <= 0
                        if (invalid) throw InvalidAudioHeader()
                        super.format(format)
                    }
                    override fun sampleData(data: ParsableByteArray, length: Int) {
                        if (invalid) throw InvalidAudioHeader()
                        super.sampleData(data,length)
                    }
                    override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int,
                        cryptoData: TrackOutput.CryptoData?) {
                        if (invalid) throw InvalidAudioHeader()
                        super.sampleMetadata(timeUs,flags,size,offset,cryptoData)
                        if (size > 0) probe.sample(id)
                    }
                }
            }
        },ids)
        val kind = probe.repair[pid]
        if (!muted && kind != null) {
            val other = alternative?.invoke(kind) ?: return
            reader = other
            corrected = true
            reader.init(adjuster,output,TsPayloadReader.TrackIdGenerator(pid,8192))
            Log.i("UHDTS","corrected audio PID=$pid type=$kind")
        }
    }
    override fun consume(data: ParsableByteArray, flags: Int) {
        val end = data.limit()
        if (muted) {
            data.setPosition(end)
            return
        }
        if (corrected) {
            reader.consume(data,flags)
            return
        }
        probe.packet(pid)
        if (flags and TsPayloadReader.FLAG_PAYLOAD_UNIT_START_INDICATOR != 0) {
            probe.inspect(pid,data.data,data.position,end)
        }
        try {
            reader.consume(data, flags)
        } catch (bad: RuntimeException) {
            if (bad !is InvalidAudioHeader && bad !is ArrayIndexOutOfBoundsException) throw bad
            if (bad !is InvalidAudioHeader && bad.stackTrace.none { it.className == Ac3Util::class.java.name &&
                    it.methodName == "parseAc3SyncframeInfo" }) throw bad
            // PesReader can temporarily shorten the limit. Reset it before returning to TsExtractor.
            data.setLimit(end)
            data.setPosition(end)
            reader.seek()
            probe.bad(pid)
            skips++
            if (skips == 1 || skips % 128 == 0) notifySkip(skips)
        }
    }
}

internal class LiveTsReaders(
    private val probe: LiveAudioProbe,
    private val stock: TsPayloadReader.Factory = DefaultTsPayloadReaderFactory(0, emptyList())
) : TsPayloadReader.Factory by stock {
    override fun createPayloadReader(streamType: Int, esInfo: TsPayloadReader.EsInfo): TsPayloadReader? {
        val reader = stock.createPayloadReader(streamType, esInfo) ?: return null
        return when (streamType) {
            TsExtractor.TS_STREAM_TYPE_AC3, TsExtractor.TS_STREAM_TYPE_E_AC3 -> SyncAudioReader(reader,{ kind -> stock.createPayloadReader(kind,esInfo) },probe)
            else -> reader
        }
    }
}

internal class LiveTsExtractors(
    private val probe: LiveAudioProbe,
    private val factory: DefaultExtractorsFactory = DefaultExtractorsFactory()
) : ExtractorsFactory by factory {
    private fun protect(list: Array<Extractor>): Array<Extractor> {
        for (i in list.indices) if (list[i] is TsExtractor) {
            list[i] = TsExtractor(TsExtractor.MODE_SINGLE_PMT, 0, DefaultSubtitleParserFactory(),
                TimestampAdjuster(0L), LiveTsReaders(probe), TsExtractor.DEFAULT_TIMESTAMP_SEARCH_BYTES)
        }
        return list
    }
    override fun createExtractors() = protect(factory.createExtractors())
    override fun createExtractors(uri: Uri, responseHeaders: Map<String,List<String>>) =
        protect(factory.createExtractors(uri, responseHeaders))
}
