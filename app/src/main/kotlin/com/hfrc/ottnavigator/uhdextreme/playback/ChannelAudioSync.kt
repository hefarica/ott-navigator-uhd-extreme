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
    fun delta(ms: Int, rate: Int, available: Int): Int {
        val want = ms.coerceIn(-12000,12000).toLong() * rate / 1000
        val shift = (want - appliedFrames).coerceIn(-available.toLong(),(rate/25).toLong())
        appliedFrames += shift
        return shift.toInt()
    }
}

internal class ChannelAudioSync : BaseAudioProcessor() {
    private val adjust = PcmAdjustment()
    @Volatile var requestedMs = 0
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
    }
    override fun onReset() {
        adjust.clear()
        pcmActive = false
    }
    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val unit = inputAudioFormat.bytesPerFrame
        val shift = adjust.delta(requestedMs,inputAudioFormat.sampleRate,inputBuffer.remaining()/unit)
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
