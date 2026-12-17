package com.hfrc.ottnavigator.uhdextreme.playback

import com.hfrc.ottnavigator.uhdextreme.compat.ThermalStatus
import com.hfrc.ottnavigator.uhdextreme.player.PlayerState

/**
 * Everything the TV UI needs to know about the current playback session.
 *
 * Immutable so it can live in one Compose `mutableStateOf` slot and be replaced atomically by the
 * player callbacks. Every field is a measurement or a label, never a capability decision.
 */
data class PlaybackSnapshot(
    val active: Boolean = false,
    val testMode: Boolean = false,
    val channelNumber: Int = 0,
    val channelName: String = "",
    val channelCount: Int = 0,
    val quality: String = "",
    val rung: Int = 0,
    val playerState: PlayerState = PlayerState.IDLE,
    val renderedFirstFrame: Boolean = false,
    val droppedFrames: Long = 0,
    val bufferMs: Long = 0,
    val thermal: ThermalStatus = ThermalStatus.NONE,
    val statsLine: String = "",
    val lastSwitch: String = "",
    val digits: String = "",
    val error: String? = null,
    val availableTracks: List<String> = emptyList(),
    val selectedTracks: List<String> = emptyList(),
    val videoFormat: String? = null,
    val decoderInit: String? = null,
    val errorCode: Int? = null,
    val errorCodeName: String? = null,
    val errorCause: String? = null,
) {
    /** A short line for the settings/profile screen and the notification. */
    val summary: String
        get() = if (!active) {
            "idle"
        } else {
            "ch " + channelNumber + " · " + playerState.name + " · " + quality +
                " · rung " + rung + " · thermal " + thermal.name
        }
}
