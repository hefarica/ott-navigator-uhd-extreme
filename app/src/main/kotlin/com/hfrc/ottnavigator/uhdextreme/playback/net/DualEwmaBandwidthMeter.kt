package com.hfrc.ottnavigator.uhdextreme.playback.net

import android.os.Handler
import android.os.SystemClock
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.upstream.BandwidthMeter
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Media3 [BandwidthMeter] backed by the dual-track hls.js EWMA ([DualEwmaEstimator]).
 *
 * Media3 asks the meter for `getBitrateEstimate()`; the meter is fed by the `TransferListener`
 * that ExoPlayer attaches to the data source. No URL, header or credential is read or logged here.
 *
 * `clock` is injectable so the sampling/weight tests run on the JVM with a fake clock; production
 * uses `SystemClock.elapsedRealtime()`.
 */
class DualEwmaBandwidthMeter(
    private val estimator: DualEwmaEstimator = DualEwmaEstimator(),
    private val clock: () -> Long = { SystemClock.elapsedRealtime() },
) : BandwidthMeter {

    private data class ListenerEntry(
        val handler: Handler,
        val listener: BandwidthMeter.EventListener,
    )

    private val listeners = CopyOnWriteArrayList<ListenerEntry>()
    private val transferLock = Any()

    private var transferStartMs: Long = 0L
    private var transferBytes: Long = 0L
    private var transferActive: Boolean = false

    override fun getBitrateEstimate(): Long = estimator.estimateBps()

    override fun getTransferListener(): TransferListener = transferListener

    override fun addEventListener(handler: Handler, eventListener: BandwidthMeter.EventListener) {
        listeners += ListenerEntry(handler, eventListener)
    }

    override fun removeEventListener(eventListener: BandwidthMeter.EventListener) {
        listeners.removeAll { entry -> entry.listener === eventListener }
    }

    /**
     * Feed one sample directly. Exposed for the unit tests and for callers that already measured
     * a download; the production path arrives through [transferListener].
     */
    fun sample(durationMs: Long, bytes: Long): Boolean {
        val accepted = estimator.sample(durationMs, bytes)
        if (accepted) notifyListeners(durationMs, bytes)
        return accepted
    }

    fun canEstimate(): Boolean = estimator.canEstimate()

    fun sampleCount(): Long = estimator.sampleCount

    private fun notifyListeners(durationMs: Long, bytes: Long) {
        if (listeners.isEmpty()) return
        val estimate = estimator.estimateBps()
        for (entry in listeners) {
            entry.handler.post {
                entry.listener.onBandwidthSample(
                    durationMs.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
                    bytes,
                    estimate,
                )
            }
        }
    }

    private val transferListener = object : TransferListener {
        override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
            // No-op: sampling starts on onTransferStart.
        }

        override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
            if (!isNetwork) return
            synchronized(transferLock) {
                transferStartMs = clock()
                transferBytes = 0L
                transferActive = true
            }
        }

        override fun onBytesTransferred(
            source: DataSource,
            dataSpec: DataSpec,
            isNetwork: Boolean,
            bytesTransferred: Int,
        ) {
            if (!isNetwork || bytesTransferred <= 0) return
            // A live MPEG-TS body can last for hours. Feed both estimators during
            // the transfer, without counting the same bytes again on close.
            val duration: Long
            val bytes: Long
            synchronized(transferLock) {
                if (!transferActive) return
                transferBytes += bytesTransferred
                val now = clock()
                duration = now - transferStartMs
                if (duration < 1_000L) return
                bytes = transferBytes
                transferBytes = 0L
                transferStartMs = now
            }
            sample(duration, bytes)
        }

        override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
            if (!isNetwork) return
            val durationMs: Long
            val bytes: Long
            synchronized(transferLock) {
                if (!transferActive) return
                transferActive = false
                durationMs = (clock() - transferStartMs).coerceAtLeast(0L)
                bytes = transferBytes
                transferBytes = 0L
            }
            if (durationMs > 0L && bytes > 0L) sample(durationMs, bytes)
        }
    }
}
