package com.hfrc.ottnavigator.uhdextreme.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.util.Log
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalView
import com.hfrc.ottnavigator.uhdextreme.AppGraph
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/** Prefer an integer multiple, preserving the current UHD raster and avoiding needless switches. */
internal fun bestRate(fps: Float, current: Float, available: List<Float>): Float? {
    if (!fps.isFinite() || fps !in 12f..120.1f) return null
    fun fits(rate: Float): Boolean {
        val multiple = (rate / fps).roundToInt()
        return multiple in 1..10 && abs(rate - multiple * fps) < 0.09f
    }
    if (fits(current)) return current
    return available.filter(::fits).minByOrNull { abs(it - fps) }
}

private tailrec fun activityOf(context: Context): Activity? = when (context) {
    is Activity -> context
    is ContextWrapper -> activityOf(context.baseContext)
    else -> null
}

@Composable
internal fun MatchCadence(active: Boolean) {
    if (!active || Build.VERSION.SDK_INT < 23) return
    val view = LocalView.current
    val window = activityOf(view.context)?.window ?: return
    val previous = remember(window) { window.attributes.preferredDisplayModeId }
    DisposableEffect(window) {
        onDispose {
            if (window.attributes.preferredDisplayModeId != previous) {
                window.attributes = window.attributes.apply { preferredDisplayModeId = previous }
            }
        }
    }
    LaunchedEffect(window) {
        var previousFps = 0f
        var requested = -1
        while (true) {
            delay(1000)
            val fps = AppGraph.controller?.cadenceFps ?: 0f
            if (fps <= 0 || abs(previousFps - fps) > .05f) { previousFps = fps; continue }
            val display = view.display ?: continue
            val current = display.mode
            val modes = display.supportedModes.filter {
                it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight
            }
            val target = bestRate(fps,current.refreshRate,modes.map { it.refreshRate }) ?: continue
            val mode = modes.firstOrNull { it.refreshRate == target } ?: continue
            if (mode.modeId == requested) continue
            requested = mode.modeId
            if (current.modeId != requested || window.attributes.preferredDisplayModeId != previous) {
                window.attributes = window.attributes.apply { preferredDisplayModeId = requested }
            }
            Log.i("UHDREFRESH","sourceFps=" + fps + " requestHz=" + target + " beforeHz=" + current.refreshRate)
        }
    }
}
