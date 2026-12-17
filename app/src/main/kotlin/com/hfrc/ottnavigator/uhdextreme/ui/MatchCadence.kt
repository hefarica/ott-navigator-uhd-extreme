package com.hfrc.ottnavigator.uhdextreme.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.Log
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.Window
import androidx.compose.runtime.*
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.hfrc.ottnavigator.lab.Cadence924
import com.hfrc.ottnavigator.uhdextreme.AppGraph
import com.hfrc.ottnavigator.uhdextreme.playback.Flujo
import kotlinx.coroutines.delay

/** Compatibility entry point for the original selector tests. */
internal fun bestRate(fps: Float, current: Float, available: List<Float>): Float? =
    Cadence924.select(fps, Cadence924.Mode(1,1,1,current,true),
        Array(available.size) { Cadence924.Mode(it+2,1,1,available[it],true) },Cadence924.ANY)?.hz

private tailrec fun activityOf(context: Context): Activity? = when (context) {
    is Activity -> context
    is ContextWrapper -> activityOf(context.baseContext)
    else -> null
}

internal val LocalCadenceView924 = staticCompositionLocalOf<PlayerView?> { null }

internal object CadenceReport924 {
    @Volatile var summary = "idle"
        private set
    fun label(): String {
        val line = summary
        val code = line.substringBefore(" · ")
        val en = Ajustes924.en()
        val name = when (code) {
            "matched" -> if (en) "Display matched" else "Frecuencia confirmada"
            "disabled" -> if (en) "Disabled" else "Desactivado"
            "system_disabled" -> if (en) "Disabled in Android" else "Desactivado en Android"
            "seamless_only" -> if (en) "Only seamless switches allowed" else "Android sólo permite cambios sin interrupción"
            "no_matching_mode" -> if (en) "No compatible mode" else "Sin modo compatible"
            "surface_requested" -> if (en) "Surface request sent" else "Solicitud enviada a la superficie"
            "window_requested" -> if (en) "Window mode requested" else "Modo de pantalla solicitado"
            "unconfirmed" -> if (en) "Switch unconfirmed" else "Cambio sin confirmar"
            "unavailable" -> if (en) "Unavailable" else "No disponible"
            "unknown_fps" -> if (en) "Unknown source fps" else "Frecuencia de origen desconocida"
            "confirming" -> if (en) "Checking fps" else "Comprobando frecuencia"
            else -> if (en) "Waiting for playback" else "Esperando reproducción"
        }
        return name + line.removePrefix(code).replace("display ", if (en) "display " else "pantalla ")
    }
    fun update(code: String, fps: Float=0f, request: Float=0f, actual: Float=0f) {
        val value = buildString {
            append(code)
            if (Cadence924.valid(fps)) append(" · ").append(fps).append(" fps")
            if (request>0f) append(" → ").append(request).append(" Hz")
            if (actual>0f) append(" · display ").append(actual).append(" Hz")
        }
        if (summary != value) {
            summary = value
            Log.i("UHDREFRESH",value)
        }
    }
}

private fun sourceFps924(player: ExoPlayer, observed: Float): Float {
    // The renderer format is the actual selected track, including an ABR change.
    player.videoFormat?.frameRate?.takeIf { Cadence924.valid(it) }?.let { return it }
    var candidate = 0f
    for (group in player.currentTracks.groups) {
        if (group.type != C.TRACK_TYPE_VIDEO) continue
        for (i in 0 until group.length) {
            if (!group.isTrackSelected(i)) continue
            val fps = group.getTrackFormat(i).frameRate
            if (!Cadence924.valid(fps)) continue
            if (candidate > 0f && !Cadence924.same(candidate,fps)) return 0f
            candidate = fps
        }
    }
    return if (candidate > 0f) candidate else observed.takeIf { Cadence924.valid(it) } ?: 0f
}

private class RateLink924(private val playerView: PlayerView, private val window: Window,
                          private val enabled: Boolean) : SurfaceHolder.Callback {
    private val holder = (playerView.videoSurfaceView as? SurfaceView)?.holder
    private val stable = Cadence924.Stable()
    private var previousMode = 0
    private var ownedMode = 0
    private var owner: ExoPlayer? = null
    private var strategy: Int? = null
    private var lastGeneration = -1L
    private var hinted = false
    private var requestedFps = 0f
    private var requestedId = 0
    private var requestedPolicy = -1
    private var requestType = ""
    private var waiting = 0

    fun start() { holder?.addCallback(this) }
    fun stop() {
        holder?.removeCallback(this)
        unbind()
        CadenceReport924.update("idle")
    }
    override fun surfaceCreated(holder: SurfaceHolder) { stable.reset() }
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit
    override fun surfaceDestroyed(holder: SurfaceHolder) {
        clear()
        stable.reset()
        CadenceReport924.update("waiting_surface")
    }
    private fun clear() {
        if (hinted && Build.VERSION.SDK_INT >= 30) {
            runCatching { holder?.surface?.takeIf { it.isValid }
                ?.setFrameRate(0f, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT) }
        }
        if (ownedMode != 0 && window.attributes.preferredDisplayModeId == ownedMode) {
            runCatching { window.attributes = window.attributes.apply { preferredDisplayModeId = previousMode } }
        }
        ownedMode = 0
        requestedId = 0
        requestedFps = 0f
        requestedPolicy = -1
        waiting = 0
        hinted = false
    }
    private fun unbind() {
        clear()
        stable.reset()
        val player = owner
        val old = strategy
        if (player != null && old != null && Build.VERSION.SDK_INT >= 30) {
            runCatching {
                if (player.getVideoChangeFrameRateStrategy() == C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF)
                    player.setVideoChangeFrameRateStrategy(old)
            }
        }
        strategy = null
        owner = null
    }
    private fun bind(player: ExoPlayer) {
        if (player === owner) return
        unbind()
        // Only one writer on the final Surface. With the setting off this also
        // prevents Media3 from independently applying its default hint.
        if (Build.VERSION.SDK_INT >= 30) {
            val old = player.getVideoChangeFrameRateStrategy()
            player.setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF)
            strategy = old
        }
        owner = player
    }
    private fun policy(): Int {
        if (Build.VERSION.SDK_INT < 31) return Cadence924.ANY
        val service = playerView.context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        return when (service?.matchContentFrameRateUserPreference) {
            DisplayManager.MATCH_CONTENT_FRAMERATE_NEVER -> Cadence924.NEVER
            DisplayManager.MATCH_CONTENT_FRAMERATE_ALWAYS -> Cadence924.ANY
            else -> Cadence924.SEAMLESS
        }
    }
    private fun hint(surface: Surface, fps: Float, policy: Int): Boolean {
        if (Build.VERSION.SDK_INT < 30 || !surface.isValid) return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= 31) {
                val change = if (policy == Cadence924.ANY) Surface.CHANGE_FRAME_RATE_ALWAYS
                    else Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS
                surface.setFrameRate(fps, Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE, change)
            } else surface.setFrameRate(fps, Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE)
            true
        }.getOrDefault(false)
    }
    private fun mode(id: Int) {
        if (ownedMode == id) return
        if (ownedMode == 0) previousMode = window.attributes.preferredDisplayModeId
        window.attributes = window.attributes.apply { preferredDisplayModeId = id }
        ownedMode = id
        requestType = "window_requested"
    }
    fun poll() {
        val controller = AppGraph.controller
        val player = controller?.exoPlayer
        if (controller == null || player == null || player !== playerView.player) {
            if (owner != null) unbind()
            CadenceReport924.update("waiting_player")
            return
        }
        bind(player)
        if (!enabled) { CadenceReport924.update("disabled");return }
        val display = playerView.display ?: return
        val current = display.mode
        val hz = current.refreshRate
        val policy = policy()
        if (policy == Cadence924.NEVER) {
            clear()
            CadenceReport924.update("system_disabled",actual=hz)
            return
        }
        if (!player.isPlaying) {
            stable.reset()
            CadenceReport924.update("waiting_playback",actual=hz)
            return
        }
        val generation = Flujo.lastAv?.optLong("generation",-1L) ?: -1L
        if (generation != lastGeneration) {
            lastGeneration = generation
            stable.reset()
        }
        val fps = sourceFps924(player,controller.cadenceFps)
        if (!stable.observe(fps)) {
            if (!Cadence924.valid(fps)) clear()
            CadenceReport924.update(if (fps>0f) "confirming" else "unknown_fps",fps,actual=hz)
            return
        }
        val alternatives = if (Build.VERSION.SDK_INT >= 31) current.alternativeRefreshRates else floatArrayOf()
        val list = display.supportedModes
        val modes = Array(list.size) { i ->
            val m = list[i]
            Cadence924.Mode(m.modeId,m.physicalWidth,m.physicalHeight,m.refreshRate,
                m.modeId == current.modeId || alternatives.any { Cadence924.same(it,m.refreshRate) })
        }
        val base = Cadence924.Mode(current.modeId,current.physicalWidth,current.physicalHeight,hz,true)
        val target = Cadence924.select(fps,base,modes,policy)
        if (target == null) {
            clear()
            val blocked = policy == Cadence924.SEAMLESS &&
                Cadence924.select(fps,base,modes,Cadence924.ANY) != null
            CadenceReport924.update(if (blocked) "seamless_only" else "no_matching_mode",fps,actual=hz)
            return
        }
        val surface = holder?.surface
        if (holder != null && surface?.isValid != true) {
            clear()
            CadenceReport924.update("waiting_surface",fps,actual=hz)
            return
        }
        if (requestedId != target.id || !Cadence924.same(requestedFps,fps) || requestedPolicy != policy) {
            clear()
            hinted = surface != null && hint(surface,fps,policy)
            requestType = if (hinted) "surface_requested" else "unchanged"
            if (!hinted && current.modeId != target.id) mode(target.id)
            requestedId = target.id
            requestedFps = fps
            requestedPolicy = policy
        }
        if (Cadence924.fits(fps,hz)) {
            waiting = 0
            CadenceReport924.update("matched",fps,target.hz,hz)
        } else {
            waiting++
            // A successful API call is only a request. Observe Display.Mode;
            // request the exact same-raster fallback once when permitted.
            if (waiting == 5 && policy == Cadence924.ANY && ownedMode == 0) mode(target.id)
            CadenceReport924.update(if (waiting > 8) "unconfirmed" else requestType,fps,target.hz,hz)
        }
    }
    fun unavailable() {
        clear()
        CadenceReport924.update("unavailable")
    }
}

@Composable
internal fun MatchCadence(active: Boolean) {
    if (!active || Build.VERSION.SDK_INT < 23) return
    val playerView = LocalCadenceView924.current ?: return
    val enabled = remember(AppGraph.ui.settingsRevision,AppGraph.ui.settingsModel) {
        AppGraph.ui.settingsModel?.isOn("auto_frame_rate")
            ?: (AppGraph.settingsStore.readAll()["auto_frame_rate"] != "false")
    }
    val window = activityOf(playerView.context)?.window ?: return
    val link = remember(window,playerView,enabled) { RateLink924(playerView,window,enabled) }
    DisposableEffect(link) {
        link.start()
        onDispose { link.stop() }
    }
    LaunchedEffect(link) {
        while (true) {
            try { link.poll() }
            catch (_: RuntimeException) { link.unavailable() }
            catch (_: LinkageError) { link.unavailable() }
            delay(1000L)
        }
    }
}
