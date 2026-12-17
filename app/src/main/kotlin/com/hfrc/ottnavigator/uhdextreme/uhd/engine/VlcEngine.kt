package com.hfrc.ottnavigator.uhdextreme.uhd.engine

import android.content.Context
import android.net.Uri
import android.util.Log
import android.view.SurfaceView
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer

/**
 * Motor libVLC (VLC 3.7 + FFmpeg). Decodificacion por hardware MediaCodec cuando el
 * dispositivo la ofrece; si no, FFmpeg en CPU. Solo se instancia bajo demanda
 * (lazy): cargar libvlc.so cuesta ~100 MB de RAM.
 */
class VlcEngine(ctx: Context) {
    companion object { const val TAG = "UHDVLC" }

    private val lib = LibVLC(ctx.applicationContext, arrayListOf(
        "--avcodec-hw=mediacodec", "--network-caching=2000", "--file-caching=2000",
        "--live-caching=2000", "--deinterlace=1", "--no-sub-autodetect-file",
        "--no-video-title-show", "--audio-time-stretch"))
    private val mp = MediaPlayer(lib)
    @Volatile var state: String = "new"; private set

    init { Log.i(TAG, "libvlc=" + LibVLC.version()) }

    fun attach(sv: SurfaceView) {
        runCatching {
            mp.vlcVout.setVideoView(sv)
            mp.vlcVout.attachViews()
        }.onFailure { Log.w(TAG, "attach: " + it.message) }
    }

    fun open(url: String): Boolean = runCatching {
        val m = Media(lib, Uri.parse(url))
        m.setHWDecoderEnabled(true, true)
        mp.media = m
        m.release()
        mp.play()
        state = "playing"
        Log.i(TAG, "open " + (url.length) + " chars, hw=mediacodec")
        true
    }.getOrElse { e -> state = "error:" + e.message; Log.w(TAG, "open: " + e.message); false }

    fun release() {
        runCatching { mp.stop() }
        runCatching { mp.vlcVout.detachViews() }
        runCatching { mp.release() }
        runCatching { lib.release() }
        state = "released"
    }
}
