package com.hfrc.ottnavigator.uhdextreme.ui

import com.hfrc.ottnavigator.uhdextreme.playback.PlaybackSnapshot

/** Automatic recovery stays silent. A definitive error must still be actionable. */
internal val PlaybackSnapshot.rejoiningLive: Boolean
    get() = active && error == null && (lastSwitch.startsWith("live_return ") ||
        (!renderedFirstFrame && lastSwitch == "requested live_edge"))

internal val PlaybackSnapshot.showInitialMessage: Boolean
    get() = !renderedFirstFrame && !rejoiningLive
