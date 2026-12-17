package com.hfrc.ottnavigator.uhdextreme.diagnostics

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Local, offline crash reporting: an uncaught exception writes one bounded, redacted text file
 * under `filesDir/crashes/` and then delegates to the previous handler (so the process still
 * crashes exactly as before). No network, no GMS, no upload. `docs/CRASH_REPORTING.md` documents
 * how to pull and read the reports.
 */
object CrashReporter {

    private const val TAG = "UHDCRASH"
    private const val MAX_REPORT_BYTES = 64 * 1024

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                writeReport(appContext, thread, error)
            } catch (ignored: Throwable) {
                Log.w(TAG, "crash report could not be written: " + ignored.javaClass.simpleName)
            } finally {
                previous?.uncaughtException(thread, error)
            }
        }
    }

    private fun writeReport(context: Context, thread: Thread, error: Throwable) {
        val dir = File(context.filesDir, "crashes")
        if (!dir.exists() && !dir.mkdirs()) {
            Log.w(TAG, "crash directory unavailable")
            return
        }
        val text = buildString {
            appendLine("app=com.hfrc.ottnavigator.uhdextreme")
            appendLine("version=" + versionName(context))
            appendLine("sdk=" + Build.VERSION.SDK_INT)
            appendLine("device=" + Build.MANUFACTURER + " " + Build.MODEL)
            appendLine("time=" + SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.US).format(Date()))
            appendLine("thread=" + thread.name)
            appendLine("---")
            val sw = StringWriter()
            error.printStackTrace(PrintWriter(sw))
            append(CrashRedactor.redact(sw.toString()))
        }
        val bounded = if (text.length > MAX_REPORT_BYTES) text.substring(0, MAX_REPORT_BYTES) else text
        val file = File(dir, "crash-" + System.currentTimeMillis() + ".txt")
        file.writeText(bounded)
        Log.e(TAG, "crash report written to " + file.name)
    }

    private fun versionName(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown"
    } catch (t: Throwable) {
        "unknown"
    }
}
