package com.hfrc.ottnavigator.uhdextreme.playback

import android.content.Context
import android.os.SystemClock
import java.io.File

/** Debug builds only. A one-shot private marker interrupts this read, never device networking. */
internal class LiveCutProbe(context: Context) {
    private val eof = File(context.cacheDir,"live-eof.once")
    private val io = File(context.cacheDir,"live-io.once")
    private val slow = File(context.cacheDir,"live-slow.once")
    private var next = 0L
    fun take(): String? {
        val now = SystemClock.elapsedRealtime()
        if (now < next) return null
        next = now + 300
        return when {
            eof.isFile && eof.delete() -> "eof"
            io.isFile && io.delete() -> "io"
            slow.isFile && slow.delete() -> {
                android.util.Log.i("UHDLIVE","probe=slow millis=2600")
                try { Thread.sleep(2600L) } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                }
                null
            }
            else -> null
        }
    }
}
