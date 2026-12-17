package com.hfrc.ottnavigator.uhdextreme.playback

import androidx.media3.common.C
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.upstream.DefaultAllocator

/** Other playback modes retain the repo's load-control plan. */
internal class LiveLoadControl private constructor(
    plan: LoadControlPlan, private val pool: DefaultAllocator,
) : DefaultLoadControl(
    // Media3 1.11 groups the streaming and local values in pairs. Keep the
    // original plan for both. Inherit every PlayerId callback from the concrete
    // controller, since forwarding an interface skips its Java default methods.
    pool, plan.minBufferMs, plan.minBufferMs, plan.maxBufferMs, plan.maxBufferMs,
    plan.bufferForPlaybackMs, plan.bufferForPlaybackMs,
    plan.bufferForPlaybackAfterRebufferMs, plan.bufferForPlaybackAfterRebufferMs,
    plan.targetBufferBytes, false, false, 0, false, emptyMap(),
) {
    constructor(plan: LoadControlPlan) : this(plan, DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE))
    val reserve = LiveReserve(plan.maxBufferMs,plan.bufferForPlaybackMs,plan.targetBufferBytes)
    @Volatile private var live = false
    fun confirmHls() { live = true }
    fun select(enabled: Boolean, returning: Boolean = false) {
        live = enabled
        reserve.reset(returning)
    }
    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean {
        if (!live) return super.shouldStartPlayback(parameters)
        val buffered = parameters.bufferedDurationUs / 1000
        return synchronized(reserve) {
            val fresh = reserve.lastReturnBufferMs < 0
            val play = reserve.ready(buffered, parameters.rebuffering, pool.totalBytesAllocated)
            if (fresh && reserve.lastReturnBufferMs >= 0) {
                android.util.Log.i("UHDLIVE", "returnReadyMs=" + reserve.lastReturnBufferMs +
                    " minimumMs=" + reserve.lastReturnMinimumMs + " memoryCap=" + reserve.lastReturnAtCap)
            }
            play
        }
    }
    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean {
        if (!live) return super.shouldContinueLoading(parameters)
        val buffered = parameters.bufferedDurationUs / 1000
        val allocated = pool.totalBytesAllocated
        val load = reserve.load(buffered,allocated)
        val horizon = com.hfrc.ottnavigator.uhdextreme.net.TomaNet.prefetchMs
        return load || (buffered < minOf(horizon,reserve.maxMs.toLong()) && allocated < reserve.byteLimit)
    }
}
