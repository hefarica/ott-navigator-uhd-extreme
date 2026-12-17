package com.hfrc.ottnavigator.uhdextreme.module.ll

import androidx.media3.common.MediaItem
import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics

/**
 * A live playback profile.
 *
 * Both profiles are policy-free: every number comes from [Mechanics.Ll], so the module never
 * carries a target offset or a speed bound of its own.
 *
 * - [LL] is the low-latency profile: target offset 2500 ms, catch-up speed 0.97 .. 1.03.
 * - [STABLE] is the fallback for a normal live stream: target offset 9000 ms, same catch-up
 *   bounds.
 */
enum class LlProfile(val wire: String) {
    LL("ll"),
    STABLE("stable"),
    ;

    /** The live-edge offset this profile aims for, in milliseconds. */
    val targetOffsetMs: Long
        get() = when (this) {
            LL -> Mechanics.Ll.target_offset_ll_ms.toLong()
            STABLE -> Mechanics.Ll.target_offset_stable_ms.toLong()
        }

    /** The slowest catch-up speed this profile allows. */
    val minPlaybackSpeed: Float
        get() = Mechanics.Ll.min_playback_speed.toFloat()

    /** The fastest catch-up speed this profile allows. */
    val maxPlaybackSpeed: Float
        get() = Mechanics.Ll.max_playback_speed.toFloat()

    /** Whether this is the low-latency (as opposed to the stable fallback) profile. */
    val isLowLatency: Boolean
        get() = this == LL

    companion object {
        /** The profile for a persisted wire id, or null when the id is unknown. */
        fun fromWire(wire: String): LlProfile? = entries.firstOrNull { it.wire == wire }
    }
}

/**
 * Builds the Media3 live configuration for a profile.
 *
 * Media3 1.4.1 models live settings on `MediaItem.LiveConfiguration` (the player-level
 * `LiveConfiguration` type arrives in later Media3 releases); the app attaches [liveMediaItem]
 * to the MediaItem it builds for the stream. The factory is pure data mapping, so it is
 * unit-testable off-device.
 */
object LiveConfigFactory {

    /** The Media3 live configuration for [profile]. */
    fun liveConfiguration(profile: LlProfile): MediaItem.LiveConfiguration =
        MediaItem.LiveConfiguration.Builder()
            .setTargetOffsetMs(profile.targetOffsetMs)
            .setMinPlaybackSpeed(profile.minPlaybackSpeed)
            .setMaxPlaybackSpeed(profile.maxPlaybackSpeed)
            .build()

    /** A MediaItem for [url] carrying the live configuration of [profile]. */
    fun liveMediaItem(url: String, profile: LlProfile): MediaItem =
        MediaItem.Builder()
            .setUri(url)
            .setLiveConfiguration(liveConfiguration(profile))
            .build()
}
