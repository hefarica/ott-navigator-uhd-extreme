package com.hfrc.ottnavigator.uhdextreme.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer

/** Positive values delay audio. Process at most 40 ms of extra PCM in one call.
 * No phase shift, resampling, disc access or player reconstruction on the audio thread.
 */
internal class PcmAdjustment {
    var appliedFrames = 0L
        private set
    fun clear() { appliedFrames = 0 }
    fun delta(ms: Int, rate: Int, available: Int): Int = delta(ms, rate, available, 0L)
    fun delta(ms: Int, rate: Int, available: Int, automaticFrames: Long): Int {
        // Manual trim is absolute. Deduct PCM already inserted by the guard.
        val want = ms.coerceIn(-12000,12000).toLong() * rate / 1000 - automaticFrames
        val shift = (want - appliedFrames).coerceIn(-available.toLong(),(rate/25).toLong())
        appliedFrames += shift
        return shift.toInt()
    }
}

internal class ChannelAudioSync : BaseAudioProcessor() {
    private val adjust = PcmAdjustment()
    val clocks = com.hfrc.ottnavigator.lab.OutputClocks()
    @Volatile var requestedMs = 0
        set(value) {
            // A synchronous controller call from the A/V guard must not
            // overwrite the user's trim or enter the manual padding path.
            if (clocks.acceptAutomatic(value)) return
            clocks.manual(value)
            field = value
        }
    @Volatile var pcmActive = false
        private set
    private val zeros = ByteArray(4096)
    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT &&
            inputAudioFormat.sampleRate in 8000..192000 && inputAudioFormat.channelCount in 1..8)
            inputAudioFormat else AudioFormat.NOT_SET

    override fun onFlush() {
        adjust.clear()
        pcmActive = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT && isActive
        clocks.pcm.format(if (pcmActive) inputAudioFormat.sampleRate else 0)
    }
    override fun onReset() {
        adjust.clear()
        clocks.pcm.format(0)
        pcmActive = false
    }
    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val unit = inputAudioFormat.bytesPerFrame
        if (requestedMs==0 && adjust.appliedFrames==0L && unit>0 && inputBuffer.remaining()%unit==0) {
            val channels=inputAudioFormat.channelCount
            val n=clocks.pcm.plan(inputBuffer,channels,System.nanoTime())
            val dest=replaceOutputBuffer(inputBuffer.remaining()+n*unit)
            com.hfrc.ottnavigator.lab.SlewPcm.write(inputBuffer,dest,channels,n)
            dest.flip()
            return
        }
        val manual = requestedMs
        val shift = adjust.delta(manual,inputAudioFormat.sampleRate,inputBuffer.remaining()/unit,
            if (manual == 0) 0L else clocks.pcm.generatedFrames())
        if (shift < 0) inputBuffer.position(inputBuffer.position()-shift*unit)
        var pad = maxOf(0,shift)*unit
        val output = replaceOutputBuffer(inputBuffer.remaining()+pad)
        while (pad > 0) {
            val n = minOf(pad,zeros.size)
            output.put(zeros,0,n)
            pad -= n
        }
        output.put(inputBuffer)
        output.flip()
    }
}
