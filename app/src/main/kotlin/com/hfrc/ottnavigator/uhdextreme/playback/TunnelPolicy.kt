package com.hfrc.ottnavigator.uhdextreme.playback

/**
 * The opt-in tunnelling request.
 *
 * Tunnelling is **off by default**: only a hidden global (`uhd_tunneling`) set by the device
 * harness enables it. There is no UI toggle and no app setting. The value is parsed here so the
 * decision is unit-testable without an Android context.
 *
 * Public API only: the player applies it through
 * `DefaultTrackSelector.Parameters.Builder.setTunnelingEnabled(true)`. No renderer field or
 * method is ever touched by reflection.
 */
object TunnelPolicy {

    /** The hidden global the harness sets before launching the player. */
    const val SETTING: String = "uhd_tunneling"

    /** True only for an explicit affirmative value; null/empty/unknown stay off. */
    fun isRequested(value: String?): Boolean = when (value?.trim()?.lowercase()) {
        "1", "true", "on", "enabled", "tunnel", "tunneling" -> true
        else -> false
    }
}
