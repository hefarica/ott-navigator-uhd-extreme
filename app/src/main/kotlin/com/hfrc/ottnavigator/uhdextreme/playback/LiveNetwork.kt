package com.hfrc.ottnavigator.uhdextreme.playback

import com.hfrc.ottnavigator.uhdextreme.module.lua.LiveLuaPolicy
import java.io.IOException

internal data class RefillPlan(
    val capMs: Int, val reads: Int = 4, val horizonMs: Int = 12000,
    val minimumKbps: Int = 0, val floorPct: Int = 30, val restoredPct: Int = 80,
    val continuous: Boolean = true
)

/** One writer on the loader. A replacement source never inherits old byte counters. */
internal class LiveTraffic {
    @Volatile var total = 0L
        private set
    @Volatile var lastByte = -1L
        private set
    @Volatile var reads = 1
    @Volatile var extraReads = 0L
    @Volatile var renewAt = -1L
    fun received(n: Int, now: Long) {
        if (n > 0) {
            lastByte = now
            total += n
        }
    }
    fun shouldRenew(now: Long): Boolean {
        val armed = renewAt
        return armed >= 0 && now - armed in 0L..1200L
    }
}

/** One non-overlapping batch. Additional reads are restricted to ready bytes. The
 * consumer drains all staged data before EOF/error, even after leaving burst mode. */
internal class LiveReadAhead(
    private val traffic: LiveTraffic,
    private val available: () -> Int,
    private val input: (ByteArray,Int,Int) -> Int
) {
    private val data = ByteArray(12 * BLOCK)
    private var at = 0
    private var end = 0
    private var deferred: IOException? = null
    private var eof = false
    fun reset() { at = 0; end = 0; deferred = null; eof = false }
    fun read(out: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (at == end) {
            deferred?.let { throw it }
            if (eof) return -1
            val count = traffic.reads.coerceIn(1,12)
            if (count == 1) return input(out,offset,length)
            at = 0
            end = input(data,0,BLOCK)
            if (end <= 0) { val n = end; end = 0; return n }
            for (i in 1 until count) {
                val n = try {
                    val ready = minOf(BLOCK,available())
                    if (ready <= 0) break
                    input(data,end,ready)
                } catch (e: IOException) { deferred = e; break }
                if (n <= 0) { eof = n < 0; break }
                end += n
                traffic.extraReads++
            }
        }
        val n = minOf(end-at,length)
        data.copyInto(out,offset,at,at+n)
        at += n
        return n
    }
    private companion object { const val BLOCK = 32 * 1024 }
}

internal data class NetworkReading(
    val level: Int, val kbps: Int, val loss: Int, val silent: Int, val target: Int,
    val reads: Int
)

/** Each instance belongs to a single generation. Sampled on the serial LAB worker.
 * A deliberate Media3 loading pause must never count as packet loss. */
internal class LiveNetwork {
    private var time = -1L
    private var bytes = 0L
    private var buffer = 0
    private var previous = 0
    private var slow = 0
    private var loadingSince = -1L
    fun step(lua: LiveLuaPolicy, now: Long, reserve: Int, target: Int, plan: RefillPlan,
             total: Long, lastByte: Long, loading: Boolean): NetworkReading {
        val elapsed = now - time
        val fresh = time < 0 || elapsed !in 100..2000 || total < bytes
        if (!loading || fresh) {
            slow = 0
            loadingSince = -1L
        }
        if (loading && loadingSince < 0) loadingSince = now
        val silent = if (loading) (now - maxOf(lastByte,loadingSince)).coerceIn(0,60000).toInt() else 0
        val loss = if (fresh || !loading) 0 else ((buffer-reserve)*1000L/elapsed).coerceIn(-60000,3000).toInt()
        val kbps = if (fresh) 0 else ((total-bytes)*8/elapsed).coerceIn(0,10000000).toInt()
        slow = if (loss > 300 && (silent >= 500 || kbps < plan.minimumKbps * 0.8))
            minOf(slow+1,60) else 0
        previous = lua.evaluate(reserve,target,loss,kbps,plan.minimumKbps,silent,
            plan.floorPct,plan.restoredPct,plan.horizonMs,previous,slow,loading)
        time = now
        buffer = reserve
        bytes = total
        val reads = when {
            !plan.continuous || previous == 0 -> 1
            previous == 1 -> minOf(plan.reads,2)
            else -> plan.reads
        }.coerceIn(1,12)
        return NetworkReading(previous,kbps,loss,silent,target,reads)
    }
}
