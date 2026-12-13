package com.hfrc.ottnavigator.uhdextreme.playback.net

import java.io.Closeable
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference

/**
 * One already-open live body, never a second stream. The old reader releases the
 * connection permit first. Only the fresh prefix is retained, briefly, in memory.
 */
internal class LiveHandoff private constructor(
    val engine: ResilientHttpEngine,
    val connection: ResilientHttpConnection,
    private val prefix: ByteArray,
    val size: Int,
) : Closeable {
    private var offset = 0
    val hasPrefix get() = offset < size
    fun read(data: ByteArray, at: Int, length: Int): Int {
        if (offset == size) return connection.read(data,at,length)
        val n = minOf(size - offset,length)
        prefix.copyInto(data,at,offset,offset+n)
        offset += n
        return n
    }
    override fun close() {
        engine.cancel()
        connection.close()
    }
    companion object {
        fun prepare(engine: ResilientHttpEngine, url: String, capacity: Int, warmMs: Long = 450L): LiveHandoff {
            val prefix = ByteArray(capacity.coerceIn(188,1024*1024))
            val connection = engine.open(url,0L,ResilientHttpEngine.LENGTH_UNSET)
            try {
                val start = System.nanoTime()
                var size = 0
                while (size < prefix.size) {
                    if (Thread.currentThread().isInterrupted) throw IOException("handoff cancelled")
                    val n = connection.read(prefix,size,prefix.size-size)
                    if (n <= 0) throw IOException("incomplete live body")
                    size += n
                    if (System.nanoTime()-start >= warmMs.coerceIn(100,1500)*1_000_000L) break
                }
                return LiveHandoff(engine,connection,prefix,size)
            } catch (failure: Throwable) {
                connection.close()
                throw failure
            }
        }
    }
}

/** Loader ownership and zap cancellation race through the same atomic exchange. */
internal class LiveSlot(body: LiveHandoff) {
    private val pending = AtomicReference<LiveHandoff?>(body)
    fun take(): LiveHandoff? = pending.getAndSet(null)
}
