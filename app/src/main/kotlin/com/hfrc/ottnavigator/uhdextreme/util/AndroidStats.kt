package com.hfrc.ottnavigator.uhdextreme.util

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Debug
import android.os.Process

/**
 * The one process-memory number the `UHDSTATS` line reports.
 *
 * On API 23+ it is the process `totalPss` from `Debug.getMemoryInfo`; on API 21-22 it falls back
 * to the ActivityManager equivalent. Both are measurements of this process, not a target and not
 * a threshold: the soak gate derives its memory budget from the device
 * (`scripts/device/memory-budget.ps1`); there is no fixed 350 MB threshold.
 */
object AndroidStats {

    private const val KB_PER_MB: Int = 1024

    fun rssMb(context: Context): Int {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val info = Debug.MemoryInfo()
                Debug.getMemoryInfo(info)
                info.totalPss / KB_PER_MB
            } else {
                val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                    ?: return 0
                val pids = intArrayOf(Process.myPid())
                val infos = manager.getProcessMemoryInfo(pids) ?: return 0
                val first = infos.firstOrNull() ?: return 0
                first.totalPss / KB_PER_MB
            }
        } catch (t: Throwable) {
            0
        }
    }
}
