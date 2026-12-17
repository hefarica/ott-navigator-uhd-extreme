package com.hfrc.ottnavigator.uhdextreme.playback

import android.os.SystemClock
import java.io.IOException

/** One loader writes the counters. A new source gets a new meter. */
internal class LiveTraffic {
    @Volatile var total = 0L
        private set
    @Volatile var lastByte = -1L
        private set
    @Volatile var extraReads = 0L
        private set
    @Volatile var reads = 1
        set(value) { field = value.coerceIn(1, MAX_READS) }

    fun received(n: Int, now: Long, extra: Boolean = false) {
        if (n <= 0) return
        if (extra) extraReads++
        lastByte = now
        total += n
    }

    companion object { const val MAX_READS = 12 }
}

/**
 * Serial TS prefetch. Only the first read may wait for input. Subsequent reads
 * ask for at most the bytes reported ready and share a short time budget.
 * No new thread, HTTP request or allocation on the steady playback path.
 */
internal class LiveReadAhead(
    private val traffic: LiveTraffic,
    private val available: () -> Int,
    private val clock: () -> Long = { SystemClock.elapsedRealtime() },
    private val input: (ByteArray, Int, Int) -> Int,
) {
    private var queueSource: androidx.media3.datasource.DataSource? = null
    fun bindQueue(source: androidx.media3.datasource.DataSource) { queueSource = source }
    // The socket belongs to Serial. A nonempty socket does not imply the
    // extractor can read a second block now. Do not wait on a speculative read.
    private fun readyBytes(): Int {
        val src = queueSource ?: return available()
        val queued = cristal.voraz.Wire.readyBytes(src)
        return if (queued < 0) available() else queued
    }
    private var staging: ByteArray? = null
    private var at = 0
    private var end = 0
    private var deferred: IOException? = null
    private var eof = false
    val pending get() = at < end || deferred != null || eof

    fun reset() {
        at = 0
        end = 0
        deferred = null
        eof = false
    }

    fun read(out: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (at == end) {
            deferred?.let { throw it }
            if (eof) return -1
            val count = (traffic.reads + com.hfrc.ottnavigator.uhdextreme.net.TomaNet.ahead).coerceAtMost(LiveTraffic.MAX_READS)
            if (count == 1) {
                val n = input(out, offset, length)
                if (n > 0) traffic.received(n, clock())
                return n
            }
            val data = staging ?: ByteArray(BLOCK * LiveTraffic.MAX_READS).also { staging = it }
            at = 0
            end = 0
            val first = input(data, 0, BLOCK)
            if (first <= 0) return first
            end = first
            val start = clock()
            traffic.received(first, start)
            for (i in 1 until count) {
                if (Thread.currentThread().isInterrupted || i >= traffic.reads + com.hfrc.ottnavigator.uhdextreme.net.TomaNet.ahead) break
                val ready = try { minOf(BLOCK, readyBytes()) } catch (_: IOException) { break }
                if (ready <= 0) break
                val n = try { input(data, end, ready) } catch (failure: IOException) {
                    deferred = failure
                    break
                }
                if (n <= 0) { eof = n < 0; break }
                end += n
                val now = clock()
                traffic.received(n, now, extra = true)
                if (now - start >= 2L) break
            }
        }
        val n = minOf(length, end - at)
        checkNotNull(staging).copyInto(out, offset, at, at + n)
        at += n
        return n
    }

    private companion object { const val BLOCK = 32 * 1024 }
}
