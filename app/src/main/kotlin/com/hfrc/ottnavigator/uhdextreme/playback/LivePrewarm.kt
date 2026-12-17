package com.hfrc.ottnavigator.uhdextreme.playback

import android.util.Log
import java.net.URL
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.URI
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.Future

/** Store only the public root, never the channel URL or its credentials. */
internal data class WarmOrigin(val root: URI, val dnsOnly: Boolean) {
    override fun toString() = "WarmOrigin(dnsOnly=$dnsOnly)"

    companion object {
        fun parse(url: String): WarmOrigin? {
            if (url.length !in 8..8192 || '\\' in url) return null
            return try {
                val src = URI(url)
                val scheme = src.scheme?.lowercase(Locale.ROOT) ?: return null
                if (scheme != "http" && scheme != "https") return null
                val host = src.host ?: return null
                if (host.isBlank() || '%' in host || src.port !in -1..65535 || src.port == 0) return null
                WarmOrigin(URI(scheme, null, host, src.port, "/", null, null), src.rawUserInfo != null)
            } catch (_: Exception) { null }
        }
    }
}

/** Shared across rapid zaps. Cancelling an attempt does not grant another probe. */
internal class WarmInterval {
    private var last = -1L
    fun ready(now: Long) = now >= 0L && (last < 0 || now - last >= 90_000L)
    fun claim(now: Long): Boolean {
        if (!ready(now)) return false
        last = now
        return true
    }
}

/**
 * Prepare DNS and ONE unconnected GET off the UI thread. No HEAD, redirects, TCP connection,
 * credentials on the wire or video request until the normal reader obtains the shared permit.
 * Same-channel only. Never retain the prepared object in storage or log an address.
 */
internal class LivePrewarm {
    private val worker = Executors.newSingleThreadExecutor { r ->
        Thread(r,"uhd-prewarm").apply { isDaemon = true }
    }
    private val interval = WarmInterval()
    private var generation = 0L
    private var ready: HttpURLConnection? = null
    private var job: Future<*>? = null

    @Synchronized fun request(url: String, now: Long) {
        if (worker.isShutdown || job?.isDone == false) return
        val origin = WarmOrigin.parse(url) ?: return
        val dns = interval.claim(now)
        if (ready != null && !dns) return
        val ticket = generation
        job = worker.submit {
            try {
                if (!origin.dnsOnly) {
                    val http = URL(url).openConnection() as HttpURLConnection
                    http.instanceFollowRedirects = false
                    http.requestMethod = "GET"
                    http.useCaches = false
                    synchronized(this) {
                        if (generation != ticket) return@submit
                        ready = http
                    }
                    Log.i("UHDRESERVE","prewarm=request socketOpened=false")
                }
                if (dns && ProxySelector.getDefault()?.select(origin.root)?.all {
                        it.type() == Proxy.Type.DIRECT } != false) {
                    InetAddress.getAllByName(origin.root.host.removeSurrounding("[", "]"))
                    if (!Thread.currentThread().isInterrupted) Log.i("UHDRESERVE","prewarm=dns")
                }
            } catch (_: Exception) { /* Normal HTTP is always the fallback. */ }
        }
    }

    @Synchronized fun take(url: String): HttpURLConnection? {
        val next = ready ?: return null
        if (next.url.toExternalForm() != url) return null
        ready = null
        return next
    }

    @Synchronized fun cancel() {
        generation++
        job?.cancel(true)
        job = null
        ready = null
    }

    fun release() {
        cancel()
        worker.shutdownNow()
    }
}
