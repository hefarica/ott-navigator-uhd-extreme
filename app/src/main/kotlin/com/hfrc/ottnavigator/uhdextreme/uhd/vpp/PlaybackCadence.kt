package com.hfrc.ottnavigator.uhdextreme.uhd.vpp

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.SystemClock
import android.view.Choreographer
import android.view.Display

/** Owned by the player on the main looper. Schedule callbacks only while playing. */
internal class PlaybackCadence(context: Context) : Choreographer.FrameCallback {
    private val displays = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
    private val window = CadenceWindow()
    private var choreographer: Choreographer? = null

    fun start() {
        if (choreographer != null) return
        reset()
        choreographer = Choreographer.getInstance()
        choreographer?.postFrameCallback(this)
    }

    fun stop() {
        choreographer?.removeFrameCallback(this)
        choreographer = null
        reset()
    }

    /** Forget both clocks and decoder baselines on a source, route or decoder change. */
    fun reset() = window.reset()

    override fun doFrame(frameTimeNanos: Long) {
        val active = choreographer ?: return
        window.frame(frameTimeNanos)
        active.postFrameCallback(this)
    }

    fun sample(rendered: Int?, dropped: Int?): CadenceSample {
        if (choreographer == null) return CadenceSample(0L, 0, null, null, null, null, null, null)
        val nowMs = SystemClock.elapsedRealtime()
        val refresh = try {
            displays?.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate?.toDouble()
        } catch (_: RuntimeException) {
            null
        }
        return window.sample(nowMs, refresh, rendered, dropped)
    }
}
