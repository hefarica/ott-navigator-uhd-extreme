package com.hfrc.ottnavigator.uhdextreme.playback.net

import androidx.media3.common.DataReader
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
    private val prefix: java.util.ArrayDeque<ByteArray>,
    val size: Int,
    val rolled: Long,
) : Closeable {
    private var offset = 0
    private var consumed = 0
    fun read(data: ByteArray, at: Int, length: Int): Int {
        if (length == 0) return 0
        if (consumed == size) return connection.read(data,at,length)
        val page = prefix.first
        val n = minOf(size - consumed,page.size-offset,length)
        page.copyInto(data,at,offset,offset+n)
        offset += n
        consumed += n
        if (offset == page.size || consumed == size) { prefix.removeFirst(); offset = 0 }
        return n
    }
    override fun close() {
        engine.cancel()
        connection.close()
    }
    companion object {
        // Inspect one response, then deliver the retained TS window and live tail once.
        // Pages are allocated on demand, then released as the player consumes them.
        fun prepare(engine: ResilientHttpEngine, url: String, capacity: Int,
                    mayRoll: (() -> Boolean)? = null, verify: ((DataReader) -> Boolean)? = null): LiveHandoff {
            val ceiling = capacity.coerceIn(188,12*1024*1024)
            val limit = if (mayRoll == null) ceiling else ceiling - ceiling % 188
            val pages = java.util.ArrayDeque<ByteArray>()
            val connection = engine.open(url,0L,ResilientHttpEngine.LENGTH_UNSET)
            try {
                val start = System.nanoTime()
                var size = 0
                var rolled = 0L
                var read = 0
                var index = 0
                var current = ByteArray(0)
                fun pull(): Int {
                    if (Thread.currentThread().isInterrupted) throw IOException("handoff cancelled")
                    if (size >= limit) {
                        if (read != size || pages.size < 2 || mayRoll?.invoke() != true)
                            throw IOException("candidate limit")
                        // No new HTTP request. Reuse the oldest complete page, retaining
                        // TS packet alignment and bounding RAM even on long overlaps.
                        current = pages.removeFirst()
                        size -= current.size
                        read -= current.size
                        rolled += current.size
                        pages.addLast(current)
                        index = 0
                    } else if (index == current.size) {
                        current = ByteArray(minOf(188 * 348,limit-size))
                        pages.addLast(current)
                        index = 0
                    }
                    val n = connection.read(current,index,current.size-index)
                    if (n <= 0) throw IOException("incomplete live body")
                    index += n
                    size += n
                    return n
                }
                if (verify == null) {
                    do { pull() } while (size < limit && System.nanoTime()-start < 450_000_000L)
                } else {
                    val input = DataReader { data,offset,length ->
                        if (length == 0) return@DataReader 0
                        if (read == size) pull()
                        val n = minOf(size-read,length)
                        val at = index-(size-read)
                        current.copyInto(data,offset,at,at+n)
                        read += n
                        n
                    }
                    if (!verify(input) || size == 0 || Thread.currentThread().isInterrupted)
                        throw IOException("no usable live sample")
                }
                return LiveHandoff(engine,connection,pages,size,rolled)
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
