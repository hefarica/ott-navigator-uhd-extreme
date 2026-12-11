package com.hfrc.ottnavigator.uhdextreme

import android.app.Application

/**
 * Process entry point. It does nothing except stamp the cold-start origin; all stores, the probe
 * and the encrypted profile are deliberately not created here (G2-fix: keep `Application.onCreate`
 * cheap so the first Compose frame is not blocked by keystore/SharedPreferences work).
 */
class UhdApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        StartupTrace.mark("application_oncreate")
    }
}
