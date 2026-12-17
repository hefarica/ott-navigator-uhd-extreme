package com.hfrc.ottnavigator.uhdextreme.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.extractor.ts.AdtsReader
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

/** Require four consecutive ADTS frame boundaries with the same audio configuration.
 * A single ADTS-looking word in AC3 or arbitrary data is not a codec identification. */
internal object AdtsProbe {
    fun find(bytes: ByteArray, end: Int): Int {
        if (end !in 28..bytes.size) return -1
        fun b(i: Int) = bytes[i].toInt() and 255
        for (at in 0..end-28) {
            if (b(at) != 255 || b(at+1) and 246 != 240) continue
            val rate = (b(at+2) shr 2) and 15
            val channels = ((b(at+2) and 1) shl 2) or (b(at+3) shr 6)
            if (rate > 12 || channels == 0) continue
            var next = at
            var n = 0
            while (next <= end - 7 && b(next)==255 && b(next+1) and 246 == 240 &&
                (b(next+2) and 253)==(b(at+2) and 253) && (b(next+3) shr 6)==(b(at+3) shr 6)) {
                val size = ((b(next+3) and 3) shl 11) or (b(next+4) shl 3) or (b(next+5) shr 5)
                if (size < 10 || size > 4096) break
                if (++n == 4) return at
                next += size
            }
        }
        return -1
    }
}

/** Bounded counters only. No audio, stream addresses or user identifiers are retained. */
internal class AudioSignatures {
    private var sync = 0
    private var packets = 0
    private var starts = 0
    private var pes = 0
    private var ac3 = 0
    private var swapped = 0
    private var ac4 = 0
    private var aac = 0
    private var mp = 0
    private var latm = 0
    private var zero = 0
    private var stuffing = 0
    private var bytes = 0
    private var nal = 0
    private var dts = 0
    private var iec = 0
    private var lastSync = -1
    private var regular = 0
    private var previousSpacing = 0
    private var previousStart = -1
    private var sameLength = 0
    private var previousLength = 0
    private var pusiAc3 = 0
    private var genuinePES = 0
    private var swapPES = 0
    private var pidMatches = 0
    private var flagged = 0
    private var clear = 0
    private var carriesPts = 0
    fun read(raw: ByteArray, start: Int, end: Int, unitStart: Boolean, pid: Int): Boolean {
        if (packets >= 12000 || start < 0 || start >= end || end > raw.size) return false
        packets++
        fun u(n: Int) = raw[n].toInt() and 255
        // Read only the TS header and elementary frame signatures. A protected stream is not modified.
        val header = end - 188
        if (header >= 0 && u(header)==71 && ((u(header+1) and 31)*256 + u(header+2))==pid) {
            pidMatches++
            if (u(header+3) and 192 != 0) { flagged++; return reportNow() } else clear++
        }
        var offset = start
        if (unitStart) {
            starts++
            if (start+9 <= end && u(start)==0 && u(start+1)==0 && u(start+2)==1) {
                pes++
                if (u(start+3) in 192..223 || u(start+3)==189) genuinePES++
                if (u(start+7) and 128 != 0) carriesPts++
                offset += 9 + u(start+8)
                if (offset+1 < end) {
                    val word = u(offset)*256+u(offset+1)
                    if (word == 0x0b77) pusiAc3++
                    if (word == 0x770b) swapPES++
                }
            }
            if (previousStart >= 0) {
                val length = bytes - previousStart
                if (length==previousLength) sameLength++
                previousLength = length
            }
            previousStart = bytes
        }
        for (i in offset until end) {
            val b = u(i)
            bytes++
            if (b==0) zero++ else if (b==255) stuffing++
            sync = (sync shl 8) or b
            val word = sync and 65535
            when {
                word==0x0b77 -> {
                    ac3++
                    val distance = bytes - lastSync
                    if (lastSync >= 0 && distance==previousSpacing && distance in 64..4096) regular++
                    previousSpacing = distance
                    lastSync = bytes
                }
                word==0x770b -> swapped++
                word==0xac40 || word==0xac41 -> ac4++
                word and 0xfff6 == 0xfff0 -> aac++
                word and 0xffe0 == 0x56e0 -> latm++
                word and 0xfffe == 0xfffa || word and 0xfffe == 0xfffc -> mp++
            }
            if (sync and 0xffffff == 1) nal++
            if (sync == 0x7ffe8001) dts++
            if (sync == 0x72f81f4e || sync == 0xf8724e1f.toInt()) iec++
        }
        return reportNow()
    }
    private fun reportNow() = packets==60 || packets==600 || packets==2400 || packets==12000
    fun report(): String = "n=$packets bytes=$bytes pusi=$starts pes=$pes audioPES=$genuinePES pts=$carriesPts " +
        "ac3=$ac3 aligned=$pusiAc3 regular=$regular swap=$swapped swapPES=$swapPES ac4=$ac4 adts=$aac " +
        "latm=$latm mp=$mp dts=$dts iec=$iec nal=$nal zero=$zero ff=$stuffing matched=$pidMatches " +
        "flagged=$flagged clear=$clear sameSize=$sameLength"
}
/** One probe per tune. Only isolate a PID if startup is blocked. Never carry a mute across zaps. */
internal class LiveAudioProbe {
    @Volatile var firstKeyUs: Long? = null
    @Volatile var lastVideoUs = 0L
    @Volatile var aacRebuilt = false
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
    @Synchronized fun fallback() {
        if (excluded.isEmpty()) excluded = tracks.keys.toSet()
    }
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
            starved && (v.errors > 0 && v.samples < 40 || v.packets >= 24 && v.samples < 12) ||
            v.errors >= 2 && v.samples < 10 || v.samples == 0 && (v.errors > 0 || v.packets >= 160)
        }.keys.toSet()
        return excluded.isNotEmpty()
    }
    @Synchronized fun stats() = tracks.entries.joinToString(" ") { (id,s) ->
        "pid=$id packets=" + s.packets + " errors=" + s.errors + " samples=" + s.samples + " sync=" + signatures[id]
    }
}
/** Use input PTS if it plausibly belongs to the same timeline. Never advance on packet count. */
internal object AacTime {
    fun anchor(video: Long?, audio: Long?): Long {
        val first = video ?: 0L
        return if (audio != null && audio in first-500_000L..first+500_000L)
            audio.coerceAtLeast(0L) else first.coerceAtLeast(0L)
    }
}
private class TimedVideo(
    private val delegate: TsPayloadReader, private val probe: LiveAudioProbe
) : TsPayloadReader by delegate {
    override fun init(adjuster: TimestampAdjuster, output: ExtractorOutput, ids: TsPayloadReader.TrackIdGenerator) {
        probe.firstKeyUs = null
        delegate.init(adjuster,object: ForwardingExtractorOutput(output) {
            override fun track(id: Int, type: Int): TrackOutput {
                val track = super.track(id,type)
                if (type != C.TRACK_TYPE_VIDEO) return track
                return object: ForwardingTrackOutput(track) {
                    override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int,
                        cryptoData: TrackOutput.CryptoData?) {
                        if (timeUs != C.TIME_UNSET) {
                            if (probe.firstKeyUs == null && flags and C.BUFFER_FLAG_KEY_FRAME != 0) {
                                probe.firstKeyUs = timeUs
                                Log.i("UHDAUDIO","firstKeyUs=$timeUs")
                            }
                            probe.lastVideoUs = timeUs
                        }
                        super.sampleMetadata(timeUs,flags,size,offset,cryptoData)
                    }
                }
            }
        },ids)
    }
}

/** Receives only validated clear ADTS data. The bad Dolby multiplex can split an AAC frame
 * at an arbitrary byte and put several seconds in one PES. Keep the native AAC sample clock
 * across PES boundaries and use the original TS timing only as the initial anchor.
 */
internal class ContinuousAac(
    private val probe: LiveAudioProbe, private val pid: Int, private val prefix: Int
) : TsPayloadReader {
    private val aac = AdtsReader(false,"video/mp2t")
    private var pending = prefix
    private var started = false
    private var count = 0
    private var pes = 0
    private var firstAudio: Long? = null
    private lateinit var pts: TimestampAdjuster

    override fun init(adjuster: TimestampAdjuster, output: ExtractorOutput, ids: TsPayloadReader.TrackIdGenerator) {
        pts = adjuster
        aac.createTracks(object : ForwardingExtractorOutput(output) {
            override fun track(id: Int, type: Int): TrackOutput {
                return object : ForwardingTrackOutput(super.track(id,type)) {
                    override fun format(format: Format) {
                        Log.i("UHDAUDIO","AAC rate=" + format.sampleRate + " channels=" + format.channelCount)
                        super.format(format)
                    }
                    override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int,
                        cryptoData: TrackOutput.CryptoData?) {
                        super.sampleMetadata(timeUs,flags,size,offset,cryptoData)
                        if (size > 0) probe.sample(pid)
                        count++
                        if (count == 1 || count % 500 == 0) {
                            Log.i("UHDAUDIO","samples=$count audioUs=$timeUs videoUs=" + probe.lastVideoUs)
                        }
                    }
                }
            }
        },ids)
    }
    override fun seek() {
        aac.seek()
        started = false
        pending = 0
        firstAudio = null
    }
    override fun consume(data: ParsableByteArray, flags: Int) {
        val start = data.position
        val end = data.limit()
        val raw = data.data
        fun b(i: Int) = raw[start+i].toLong() and 255L
        probe.packet(pid)
        if (flags and TsPayloadReader.FLAG_PAYLOAD_UNIT_START_INDICATOR != 0) {
            if (end-start < 9 || b(0)!=0L || b(1)!=0L || b(2)!=1L) {
                data.setPosition(end)
                return
            }
            val pos = start+9+b(8).toInt()
            if (pos > end) { data.setPosition(end); return }
            data.setPosition(pos)
            var stamp: Long? = null
            if (b(7) and 128L != 0L && b(8)>=5 && pts.timestampOffsetUs != C.TIME_UNSET) {
                val ticks = ((b(9) and 14L) shl 29) or (b(10) shl 22) or
                    ((b(11) and 254L) shl 14) or (b(12) shl 7) or (b(13) shr 1)
                stamp = TimestampAdjuster.ptsToUs(ticks)+pts.timestampOffsetUs
            }
            if (!started) firstAudio = stamp
            if (++pes <= 4) Log.i("UHDAUDIO","PES=$pes stampUs=$stamp lastVideoUs=" + probe.lastVideoUs)
        }
        if (pending > 0) {
            val n = minOf(pending,data.bytesLeft())
            pending -= n
            data.skipBytes(n)
        }
        if (data.bytesLeft()==0) return
        if (!started) {
            val origin = AacTime.anchor(probe.firstKeyUs,firstAudio)
            aac.packetStarted(origin,TsPayloadReader.FLAG_DATA_ALIGNMENT_INDICATOR)
            started = true
            probe.aacRebuilt = true
            Log.i("UHDAUDIO","rebaseUs=$origin")
        }
        aac.consume(data)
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
    private val signatures = AudioSignatures()
    private var invalid = false
    private var corrected = false
    private var tryProbe = true
    private var activateAac: ((Int) -> TsPayloadReader?)? = null
    private val retained = mutableListOf<Pair<ByteArray,Int>>()
    private var inspected = 0
    private var elementary: ByteArray? = null
    private fun clearPending() {
        retained.clear()
        elementary = null
        inspected = 0
    }
    override fun seek() {
        clearPending()
        reader.seek()
    }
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
        activateAac = { skip ->
            ContinuousAac(probe,pid,skip).also {
                it.init(adjuster,output,TsPayloadReader.TrackIdGenerator(pid,8192))
            }
        }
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
        if (pid >= 0 && signatures.read(data.data,data.position,end,
            flags and TsPayloadReader.FLAG_PAYLOAD_UNIT_START_INDICATOR != 0,pid)) {
            Log.i("UHDAUDIO","pid=$pid muted=$muted " + signatures.report())
        }
        if (muted) {
            data.setPosition(end)
            return
        }
        if (tryProbe && !corrected && pid >= 0 && alternative != null) {
            val first = flags and TsPayloadReader.FLAG_PAYLOAD_UNIT_START_INDICATOR != 0
            val raw = data.data
            val pos = data.position
            val protectedPacket = end >= 188 && raw[end-188].toInt()==71 &&
                raw[end-185].toInt() and 192 != 0
            if (protectedPacket) {
                tryProbe = false
                for ((saved,oldFlags) in retained) forward(ParsableByteArray(saved),oldFlags)
                clearPending()
            } else if (first || retained.isNotEmpty()) {
                val from = if (first && pos+9 <= end) minOf(end,pos+9+(raw[pos+8].toInt() and 255)) else pos
                // A spurious 0B77 at the start of a single PES is exactly the observed mislabelling.
                // Only trust repeated aligned Dolby headers after ruling out coherent ADTS.
                if (first && retained.isNotEmpty() && inspected >= 1024 && from+1 < end &&
                    raw[from].toInt()==11 && raw[from+1].toInt()==119 &&
                    elementary?.let { it[0].toInt()==11 && it[1].toInt()==119 } == true &&
                    AdtsProbe.find(checkNotNull(elementary),inspected) < 0) {
                    for ((saved,oldFlags) in retained) forward(ParsableByteArray(saved),oldFlags)
                    clearPending()
                    tryProbe = false
                } else {
                    // Preserve original packet boundaries, timestamps and flags while sniffing.
                    val bytes = elementary ?: ByteArray(64 * 188).also { elementary = it }
                    val take = minOf(end-from,bytes.size-inspected)
                    raw.copyInto(bytes,inspected,from,from+take)
                    inspected += take
                    retained.add(raw.copyOfRange(pos,end) to flags)
                    data.setPosition(end)
                    val offset = if (retained.size % 8 == 0 || first) AdtsProbe.find(bytes,inspected) else -1
                    if (offset < 0 && retained.size < 32) return
                    tryProbe = false
                    if (offset >= 0) {
                        val candidate = activateAac?.invoke(offset)
                        if (candidate != null) {
                            reader = candidate
                            corrected = true
                        }
                    }
                    Log.i("UHDAUDIO","validatedAdts=$corrected pid=$pid offset=$offset inspected=$inspected")
                    try {
                        for ((saved,oldFlags) in retained) forward(ParsableByteArray(saved),oldFlags)
                    } finally { clearPending() }
                    return
                }
            }
        }
        forward(data,flags)
    }
    private fun forward(data: ParsableByteArray, flags: Int) {
        val end = data.limit()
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

private class EdgeReader(
    private val original: TsPayloadReader,
    private val clock: LiveEdgeClock
) : TsPayloadReader by original {
    override fun init(adjuster: TimestampAdjuster, output: ExtractorOutput, ids: TsPayloadReader.TrackIdGenerator) {
        original.init(adjuster, object : ForwardingExtractorOutput(output) {
            override fun track(id: Int, type: Int): TrackOutput {
                val track = super.track(id,type)
                if (type != C.TRACK_TYPE_VIDEO && type != C.TRACK_TYPE_AUDIO) return track
                return object : ForwardingTrackOutput(track) {
                    private var pending = if (clock.splicing)
                        OverlapBuffer(if (type == C.TRACK_TYPE_VIDEO) 4 * 1024 * 1024 else 256 * 1024)
                    else null
                    override fun sampleData(data: ParsableByteArray, length: Int) {
                        val tail = pending
                        if (tail == null) { super.sampleData(data,length); return }
                        tail.append(data.data,data.position,length)
                        data.skipBytes(length)
                    }
                    override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int,
                        cryptoData: TrackOutput.CryptoData?) {
                        val base = adjuster.timestampOffsetUs
                        val tail = pending
                        val pts = if (timeUs == C.TIME_UNSET || base == C.TIME_UNSET) {
                            if (tail == null) timeUs else null
                        } else clock.map(timeUs,base,type == C.TRACK_TYPE_VIDEO,
                            flags and C.BUFFER_FLAG_KEY_FRAME != 0,size,staged = tail != null)
                        if (pts == null) {
                            tail?.discard(offset)
                            return
                        }
                        if (tail != null) {
                            if (size < 0 || offset < 0 || size > tail.size - offset) throw StaleLiveTransport()
                            val data = ParsableByteArray(tail.bytes,tail.size)
                            data.setPosition(tail.size - size - offset)
                            super.sampleData(data,size + offset)
                            pending = null
                        }
                        super.sampleMetadata(pts,flags,size,offset,cryptoData)
                    }
                }
            }
        },ids)
    }
}

internal class LiveTsReaders(
    private val probe: LiveAudioProbe,
    private val stock: TsPayloadReader.Factory = DefaultTsPayloadReaderFactory(0, emptyList()),
    private val clock: LiveEdgeClock = LiveEdgeClock()
) : TsPayloadReader.Factory by stock {
    override fun createPayloadReader(streamType: Int, esInfo: TsPayloadReader.EsInfo): TsPayloadReader? {
        val reader = stock.createPayloadReader(streamType, esInfo)
        Log.i("UHDAUDIO","declared=$streamType parsed=" + (reader != null))
        if (reader == null) return null
        val actual = when (streamType) {
            TsExtractor.TS_STREAM_TYPE_H265, TsExtractor.TS_STREAM_TYPE_H264 -> TimedVideo(reader,probe)
            TsExtractor.TS_STREAM_TYPE_AC3, TsExtractor.TS_STREAM_TYPE_E_AC3 -> SyncAudioReader(reader,{ kind -> stock.createPayloadReader(kind,esInfo) },probe)
            else -> reader
        }
        return EdgeReader(actual,clock)
    }
}

internal class LiveTsExtractors(
    private val probe: LiveAudioProbe,
    private val factory: DefaultExtractorsFactory = DefaultExtractorsFactory(),
    private val clock: LiveEdgeClock = LiveEdgeClock()
) : ExtractorsFactory by factory {
    private fun protect(list: Array<Extractor>): Array<Extractor> {
        for (i in list.indices) if (list[i] is TsExtractor) {
            list[i] = TsExtractor(TsExtractor.MODE_SINGLE_PMT, 0, DefaultSubtitleParserFactory(),
                TimestampAdjuster(0L), LiveTsReaders(probe,clock=clock), TsExtractor.DEFAULT_TIMESTAMP_SEARCH_BYTES)
        }
        return list
    }
    override fun createExtractors() = protect(factory.createExtractors())
    override fun createExtractors(uri: Uri, responseHeaders: Map<String,List<String>>) =
        protect(factory.createExtractors(uri, responseHeaders))
}
