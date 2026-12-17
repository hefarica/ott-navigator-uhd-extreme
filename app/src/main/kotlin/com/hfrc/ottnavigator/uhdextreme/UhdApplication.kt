package com.hfrc.ottnavigator.uhdextreme

import android.app.Application
import com.hfrc.ottnavigator.uhdextreme.diagnostics.CrashReporter

/**
 * Process entry point. It stamps the cold-start origin and installs local crash reporting; all
 * stores, the probe and the encrypted profile are deliberately not created here (G2-fix: keep
 * `Application.onCreate` cheap so the first Compose frame is not blocked by keystore work).
 */
class UhdApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        StartupTrace.mark("application_oncreate")
    }
}
