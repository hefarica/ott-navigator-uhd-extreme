package com.hfrc.ottnavigator.uhdextreme.ingest

import com.hfrc.ottnavigator.uhdextreme.compat.DeviceProfile
import com.hfrc.ottnavigator.uhdextreme.playback.PlaybackController
import com.hfrc.ottnavigator.uhdextreme.playback.PlaybackSnapshot
import com.hfrc.ottnavigator.uhdextreme.player.EngineId
import com.hfrc.ottnavigator.uhdextreme.player.MediaSpec
import com.hfrc.ottnavigator.uhdextreme.player.PlayerEngine
import com.hfrc.ottnavigator.uhdextreme.player.PlayerStats
import com.hfrc.ottnavigator.uhdextreme.player.ShaderChain
import com.hfrc.ottnavigator.uhdextreme.player.VideoSurface

/**
 * PlayerEngine adapter for the ingestion screens.
 *
 * The app has exactly one playback engine: the t7/t23 `PlaybackController` (Media3 ExoPlayer +
 * QoE). This adapter exposes it through the `:core:player` [PlayerEngine] contract so the live and
 * catch-up actions go through the same seam as any future engine, without creating a second
 * player:
 *
 * - [prepare] delegates to [PlaybackController.playUrl] (the existing player path);
 * - [play]/[pause] delegate to the same controller;
 * - [stats] reads the last published snapshot.
 *
 * Deliberate no-ops, each with a reason: the `PlayerView` is already attached to that player (the
 * Player tab owns the surface), live/catch-up starts at the live edge (no seek UI in this slice),
 * shader chains are not wired into `:app` in this slice, and the foreground service owns the
 * controller lifecycle so this adapter must not release it.
 */
class IngestionPlayerEngine(
    private val controllerProvider: () -> PlaybackController?,
    private val snapshotProvider: () -> PlaybackSnapshot,
) : PlayerEngine {

    override val id: EngineId = EngineId.MEDIA3

    @Volatile
    private var lastRung: Int = 0

    override fun attachTo(surface: VideoSurface) {
        // The Player tab's PlayerView is already attached to the same ExoPlayer instance.
    }

    override fun prepare(media: MediaSpec, profile: DeviceProfile) {
        val controller = controllerProvider()
            ?: throw IllegalStateException("playback service is not bound")
        controller.playUrl(media.url, media.format)
    }

    override fun play() {
        controllerProvider()?.resumePlayback()
    }

    override fun pause() {
        controllerProvider()?.pausePlayback()
    }

    override fun seekTo(positionMs: Long) {
        // Live and catch-up streams start at the live edge in this slice; no seek contract yet.
    }

    override fun setRung(rung: Int) {
        lastRung = rung
    }

    override fun setShaderChain(chain: ShaderChain?) {
        // The shader module is not wired into :app in this slice.
    }

    override fun stats(): PlayerStats {
        val snapshot = snapshotProvider()
        return PlayerStats(
            droppedFrames = snapshot.droppedFrames,
            bufferMs = snapshot.bufferMs,
            rung = snapshot.rung,
            codecMime = null,
            thermalStatus = snapshot.thermal,
            playerState = snapshot.playerState,
        )
    }

    override fun release() {
        // The foreground service owns the shared controller; ingestion must not release it.
    }
}
