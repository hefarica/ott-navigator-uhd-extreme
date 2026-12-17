package com.hfrc.ottnavigator.uhdextreme.player

import com.hfrc.ottnavigator.uhdextreme.compat.ThermalStatus

/** Where an engine is in its lifecycle, as reported by [PlayerStats.playerState]. */
enum class PlayerState {
    IDLE,
    PREPARING,
    READY,
    PLAYING,
    PAUSED,
    BUFFERING,
    ENDED,
    ERROR,
    RELEASED,
}

/**
 * The counters one engine reports for the HUD and the QoE session.
 *
 * Every field is a measurement taken from the engine; no ceiling or threshold is decided here.
 * The thermal reading is the platform's, carried through the compatibility module so this module
 * stays free of Android types.
 *
 * @property droppedFrames frames dropped since the engine started.
 * @property bufferMs media buffered ahead of the current position, in milliseconds.
 * @property rung index into the device ladder the engine is pinned to; `0` is the ceiling rung
 *   and larger numbers step down.
 * @property codecMime the MIME type of the active video decoder, or null before one is chosen.
 * @property thermalStatus the latest platform thermal status the engine observed.
 * @property playerState the engine lifecycle state.
 */
data class PlayerStats(
    val droppedFrames: Long,
    val bufferMs: Long,
    val rung: Int,
    val codecMime: String?,
    val thermalStatus: ThermalStatus,
    val playerState: PlayerState,
)
