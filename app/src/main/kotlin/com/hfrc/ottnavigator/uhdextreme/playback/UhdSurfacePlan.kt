package com.hfrc.ottnavigator.uhdextreme.playback

import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.ActiveRegion
import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.AspectRatio
import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.UhdBand
import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.UhdGeometryResolver
import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.UhdSource
import kotlin.math.sqrt

/**
 * Option B for 480p: a fixed 16:9 PlayerView surface with [AspectRatioFrameLayout.RESIZE_MODE_FIT],
 * rendered at 1920x1080 while the shader chain owns the 3840x2160 canvas. A 4:3 source keeps the
 * same surface (the source is pillarboxed inside the canvas by [UhdGeometryResolver]); the layout
 * never computes a second geometry.
 *
 * [PlayerView] cannot be exercised in a local JVM test, so [UhdPlayerViewConfig] is a thin Android
 * adapter and the decisions live in the pure [UhdSurfacePolicy] plan.
 */
enum class UhdResizeMode {
    FIT,
}

data class UhdPlayerViewSpec(
    val aspectRatioNumerator: Int = UhdSurfacePolicy.ASPECT_NUMERATOR,
    val aspectRatioDenominator: Int = UhdSurfacePolicy.ASPECT_DENOMINATOR,
    val resizeMode: UhdResizeMode = UhdResizeMode.FIT,
) {
    val aspectRatio: Float
        get() = aspectRatioNumerator.toFloat() / aspectRatioDenominator.toFloat()
}

data class UhdSurfacePlan(
    val source: UhdSource,
    val playerView: UhdPlayerViewSpec,
    val surfaceWidth: Int,
    val surfaceHeight: Int,
    val canvasWidth: Int,
    val canvasHeight: Int,
    val activeRegion: ActiveRegion,
    val pillarboxPx: Int,
    val letterboxPx: Int,
    val supersampleFactor: Double,
    val canvasLimited: Boolean,
) {
    val surfacePixels: Long
        get() = surfaceWidth.toLong() * surfaceHeight.toLong()

    val canvasPixels: Long
        get() = canvasWidth.toLong() * canvasHeight.toLong()
}

object UhdSurfacePolicy {
    const val SURFACE_WIDTH: Int = 1920
    const val SURFACE_HEIGHT: Int = 1080
    const val CANVAS_WIDTH: Int = 3840
    const val CANVAS_HEIGHT: Int = 2160
    const val ASPECT_NUMERATOR: Int = 16
    const val ASPECT_DENOMINATOR: Int = 9

    /** 480p and lower use the fixed 16:9 surface; larger sources keep their real surface. */
    fun appliesTo(sourceHeight: Int): Boolean = sourceHeight <= 480

    /**
     * Build the option-B plan for a 480p source. The active region and pillarbox come from the
     * single [UhdGeometryResolver], so the surface plan and the shader chain agree by construction.
     */
    fun planFor(
        sourceWidth: Int,
        sourceHeight: Int,
        sar: AspectRatio = AspectRatio(1, 1),
        dar: AspectRatio? = null,
    ): UhdSurfacePlan? {
        if (!appliesTo(sourceHeight)) return null
        val source = UhdSource(sourceWidth, sourceHeight, sar, dar)
        val geometry = UhdGeometryResolver.resolve(source, CANVAS_WIDTH, CANVAS_HEIGHT)
        check(geometry.band == UhdBand.P5 || geometry.band == UhdBand.P5_5) {
            "480p surface plan selected for band " + geometry.band
        }
        val surfacePixels = SURFACE_WIDTH.toLong() * SURFACE_HEIGHT.toLong()
        val canvasPixels = CANVAS_WIDTH.toLong() * CANVAS_HEIGHT.toLong()
        return UhdSurfacePlan(
            source = source,
            playerView = UhdPlayerViewSpec(),
            surfaceWidth = SURFACE_WIDTH,
            surfaceHeight = SURFACE_HEIGHT,
            canvasWidth = CANVAS_WIDTH,
            canvasHeight = CANVAS_HEIGHT,
            activeRegion = geometry.activeRegion,
            pillarboxPx = geometry.pillarboxPx,
            letterboxPx = geometry.letterboxPx,
            supersampleFactor = sqrt(canvasPixels.toDouble() / surfacePixels.toDouble()),
            canvasLimited = false,
        )
    }
}

/** Android adapter for the PlayerView part of option B; called by the player UI when it binds. */
object UhdPlayerViewConfig {
    fun apply(view: PlayerView) {
        view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
        // Android TV can composite a 1080p UI over a UHD SurfaceView buffer.
        // Request the larger video buffer only when the active physical mode supports it.
        val surface = view.videoSurfaceView as? android.view.SurfaceView
        if (surface != null && android.os.Build.VERSION.SDK_INT >= 23) {
            val manager = view.context.getSystemService(android.content.Context.DISPLAY_SERVICE)
                as android.hardware.display.DisplayManager
            val mode = manager.getDisplay(android.view.Display.DEFAULT_DISPLAY)?.mode
            if (mode != null && mode.physicalWidth >= UhdGeometryResolver.CANVAS_WIDTH &&
                mode.physicalHeight >= UhdGeometryResolver.CANVAS_HEIGHT) {
                surface.holder.setFixedSize(UhdGeometryResolver.CANVAS_WIDTH, UhdGeometryResolver.CANVAS_HEIGHT)
            }
        }
        // Media3 1.8.1 PlayerView has no public setAspectRatio(float); its first child is the
        // public AspectRatioFrameLayout used for the video surface. Forcing it to 16:9 keeps a
        // 4:3 source on the 1920x1080 surface instead of shrinking it to 1440x1080.
        (view.getChildAt(0) as? AspectRatioFrameLayout)
            ?.setAspectRatio(
                UhdSurfacePolicy.ASPECT_NUMERATOR.toFloat() /
                    UhdSurfacePolicy.ASPECT_DENOMINATOR.toFloat(),
            )
    }
}
