package com.hfrc.ottnavigator.uhdextreme.playback

/** Why PiP entry is refused; each value maps to one visible user-facing reason. */
enum class PipBlockReason {
    SETTING_OFF,
    PROFILE_DISALLOWS,
    NO_PLAYBACK,
}

data class PipDecision(
    val allowed: Boolean,
    val reason: PipBlockReason? = null,
)

/**
 * Pure PiP entry policy. Manual `togglePip` and [onUserLeaveHint] both go through it:
 * `pip=false` always wins, then the profile's `budget.allowPip`, then active playback.
 */
object PipPolicy {

    fun decide(
        pipSettingEnabled: Boolean,
        profileAllowsPip: Boolean,
        playbackActive: Boolean,
    ): PipDecision = when {
        !pipSettingEnabled -> PipDecision(false, PipBlockReason.SETTING_OFF)
        !profileAllowsPip -> PipDecision(false, PipBlockReason.PROFILE_DISALLOWS)
        !playbackActive -> PipDecision(false, PipBlockReason.NO_PLAYBACK)
        else -> PipDecision(true, null)
    }
}
