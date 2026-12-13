package com.hfrc.ottnavigator.uhdextreme.playback

import androidx.media3.common.C
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.upstream.DefaultAllocator

/** Other playback modes retain the repo's load-control plan. */
internal class LiveLoadControl(plan: LoadControlPlan) : DefaultLoadControl(
    DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE), plan.minBufferMs, plan.maxBufferMs,
    plan.bufferForPlaybackMs, plan.bufferForPlaybackAfterRebufferMs, plan.targetBufferBytes,
    false, 0, false,
) {
    val reserve = LiveReserve(plan.maxBufferMs,plan.bufferForPlaybackMs,plan.targetBufferBytes)
    @Volatile private var live = false
    fun confirmHls() { live = true }
    fun select(enabled: Boolean, returning: Boolean = false) {
        live = enabled
        reserve.reset(returning)
    }
    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean =
        if (live) reserve.ready(parameters.bufferedDurationUs / 1000,
            parameters.rebuffering, allocator.totalBytesAllocated)
        else super.shouldStartPlayback(parameters)
    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean {
        if (!live) return super.shouldContinueLoading(parameters)
        return reserve.load(parameters.bufferedDurationUs / 1000,allocator.totalBytesAllocated)
    }
}
