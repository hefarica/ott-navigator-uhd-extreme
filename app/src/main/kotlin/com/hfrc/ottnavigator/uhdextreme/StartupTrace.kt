package com.hfrc.ottnavigator.uhdextreme

import android.os.SystemClock
import android.util.Log
import java.util.concurrent.atomic.AtomicLong

/**
 * Cold-start phase timing for the G2-fix work.
 *
 * Every mark is one logcat line under `UHDSTARTUP`:
 * `phase=<name> t=<ms since process start> delta=<ms since the previous mark>`.
 * The origin is taken the first time this object is touched, which is
 * [UhdApplication.onCreate], before the activity exists.
 *
 * The harness reads these lines with `adb logcat -d -s UHDSTARTUP` and pairs them with
 * `am start -W` TotalTime. Timing is measurement only: it never changes startup policy and it
 * remains in release builds (one Looper-free Log.i per phase, only at startup).
 */
object StartupTrace {

    private val originMs: Long = SystemClock.elapsedRealtime()
    private val lastMs = AtomicLong(originMs)

    fun mark(phase: String) {
        val now = SystemClock.elapsedRealtime()
        val sinceStart = now - originMs
        val previous = lastMs.getAndSet(now)
        Log.i(TAG, "phase=" + phase + " t=" + sinceStart + "ms delta=" + (now - previous) + "ms")
    }

    /** Milliseconds since the first mark (0 before [mark] is ever called). */
    fun sinceStartMs(): Long = SystemClock.elapsedRealtime() - originMs

    const val TAG: String = "UHDSTARTUP"
}
