package com.hfrc.ottnavigator.uhdextreme.playback.net

import java.io.FilterInputStream
import java.io.InputStream
import java.net.SocketTimeoutException
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * A live TS may have only one body. Expire a single outstanding read instead of
 * racing it with another request. Silence while the queue is full, paused or
 * handed off between readers never counts. The loader still owns close/permit.
 */
internal class LiveReadWatch(
    private val quietMs: Int,
    private val disconnect: () -> Unit,
) : AutoCloseable, Runnable {
    private val since = AtomicLong(IDLE)
    private val quietNs = TimeUnit.MILLISECONDS.toNanos(quietMs.toLong())
    private val task = timer.scheduleWithFixedDelay(this, quietMs.toLong(),
        minOf(200L, quietMs.toLong()), TimeUnit.MILLISECONDS)

    override fun run() {
        val start = since.get()
        if (start == IDLE || start == EXPIRED || start == CLOSED) return
        if (System.nanoTime() - start >= quietNs && since.compareAndSet(start, EXPIRED)) {
            // Do not release the single connection permit until the reader has
            // observed the disconnect and closed its own response.
            try { disconnect() } catch (_: Exception) { /* HTTP timeout remains in force */ }
        }
    }

    fun begin() {
        if (!since.compareAndSet(IDLE, System.nanoTime())) throw SocketTimeoutException("inactive live read")
    }

    fun finish() {
        val start = since.get()
        if (start == CLOSED || start == EXPIRED || !since.compareAndSet(start, IDLE))
            throw SocketTimeoutException("live TS input silent for ${quietMs}ms")
    }

    fun observe(input: InputStream): InputStream = object : FilterInputStream(input) {
        override fun read(): Int {
            begin()
            return try { input.read() } finally { finish() }
        }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            begin()
            return try { input.read(b, off, len) } finally { finish() }
        }
    }

    override fun close() {
        since.set(CLOSED)
        task.cancel(false)
    }

    private companion object {
        const val IDLE = Long.MIN_VALUE
        const val EXPIRED = Long.MIN_VALUE + 1
        const val CLOSED = Long.MIN_VALUE + 2
        val timer = ScheduledThreadPoolExecutor(1) { work ->
            Thread(work, "cristal-live-silence").apply { isDaemon = true }
        }.apply { removeOnCancelPolicy = true }
    }
}
