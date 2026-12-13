package com.hfrc.ottnavigator.uhdextreme.ui

import com.hfrc.ottnavigator.uhdextreme.playback.PlaybackSnapshot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackVisibilityTest {
    @Test fun retriesNeverReannounceTheSelectedChannel() {
        for (firstFrame in listOf(false, true)) for (attempt in listOf(1, 4, 180)) {
            val state = PlaybackSnapshot(active = true, renderedFirstFrame = firstFrame,
                lastSwitch = "live_return $attempt")
            assertTrue(state.rejoiningLive)
            assertFalse(state.showInitialMessage)
        }
    }

    @Test fun accessFailureAndNewSelectionAreNotSilentRetries() {
        val denied = PlaybackSnapshot(active = true, renderedFirstFrame = false,
            lastSwitch = "live_return 2", error = "El acceso al directo requiere revisión.")
        assertFalse(denied.rejoiningLive)
        assertTrue(denied.showInitialMessage)
        val selected = PlaybackSnapshot(active = true, renderedFirstFrame = false, lastSwitch = "requested url")
        assertFalse(selected.rejoiningLive)
        assertTrue(selected.showInitialMessage)
    }
}
