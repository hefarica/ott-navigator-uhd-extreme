package com.hfrc.ottnavigator.uhdextreme.uhd.engine

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.util.Log
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import java.net.URLEncoder

/**
 * Motor Shaka Player (JS + MSE) dentro de una WebView. Solo decodifica lo que
 * expone la WebView de la TV (H.264, VP9); NO HEVC ni AV1. Coste CPU alto: es el
 * ultimo recurso de la tabla de motores. El JS recibe la URL por fragmento de
 * document.location (sin ejecutar texto arbitrario).
 */
class ShakaEngine(ctx: Context) {
    companion object { const val TAG = "UHDSHAKA" }

    val view: WebView = WebView(ctx)
    @Volatile var state: String = "new"; private set

    inner class Bridge {
        @JavascriptInterface fun onError(msg: String) { state = "error:" + msg; Log.w(TAG, msg) }
        @JavascriptInterface fun onReady(codec: String) { state = "ready:" + codec; Log.i(TAG, "ready " + codec) }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun init() {
        with(view.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            loadWithOverviewMode = true
            useWideViewPort = true
            cacheMode = WebSettings.LOAD_DEFAULT
        }
        view.setBackgroundColor(0xFF000000.toInt())
        view.addJavascriptInterface(Bridge(), "UhdNative")
        view.webViewClient = WebViewClient()
        val lp = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        view.layoutParams = lp
    }

    fun open(url: String) {
        val enc = URLEncoder.encode(url, "UTF-8")
        view.loadUrl("file:///android_asset/krystal/shaka/index.html#url=" + enc)
        state = "loading"
        Log.i(TAG, "load shaka")
    }

    fun release() {
        runCatching { view.loadUrl("about:blank"); view.stopLoading(); view.destroy() }
        state = "released"
    }
}
