package com.hfrc.ottnavigator.uhdextreme.playback

import android.content.Context
import android.os.SystemClock
import java.io.File

/** Debug builds only. A one-shot private marker interrupts this read, never device networking. */
internal class LiveCutProbe(context: Context) {
    private val eof = File(context.cacheDir,"live-eof.once")
    private val io = File(context.cacheDir,"live-io.once")
    private var next = 0L
    fun take(): String? {
        val now = SystemClock.elapsedRealtime()
        if (now < next) return null
        next = now + 300
        return when {
            eof.isFile && eof.delete() -> "eof"
            io.isFile && io.delete() -> "io"
            else -> null
        }
    }
}
