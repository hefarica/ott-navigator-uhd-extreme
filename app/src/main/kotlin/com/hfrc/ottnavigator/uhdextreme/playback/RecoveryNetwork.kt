package com.hfrc.ottnavigator.uhdextreme.playback

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper

/** Cover only the transition where the failed player has left READY/BUFFERING.
 * Media3's WAKE_MODE_NETWORK handles playback. No effect on other LAN devices. */
@Suppress("DEPRECATION")
internal class RecoveryNetwork(context: Context) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var lease: WifiManager.WifiLock? = null
    private val expire = Runnable { clear() }
    fun hold() {
        if (lease != null) return
        runCatching {
            val wifi = app.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
            if (!wifi.isWifiEnabled) return
            val kind = if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                else WifiManager.WIFI_MODE_FULL_HIGH_PERF
            val lock = wifi.createWifiLock(kind,"UhdExtreme:live-return")
            lock.setReferenceCounted(false)
            lock.acquire()
            lease = lock
            main.postDelayed(expire,15_000L)
        }
    }
    fun clear() {
        main.removeCallbacks(expire)
        val lock = lease ?: return
        lease = null
        runCatching { if (lock.isHeld) lock.release() }
    }
}
