package com.hfrc.ottnavigator.uhdextreme.playback

import com.hfrc.ottnavigator.uhdextreme.player.StreamFormat
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveRecoveryPolicyTest {

    @Test
    fun `persistent live 404 reloads the manifest once after the retry budget`() {
        assertFalse(LiveRecoveryPolicy.shouldReloadLive(StreamFormat.HLS, 404, retryCount = 0, maxRetries = 3, liveReloads = 0))
        assertTrue(LiveRecoveryPolicy.shouldReloadLive(StreamFormat.HLS, 404, retryCount = 3, maxRetries = 3, liveReloads = 0))
        assertFalse("only one extra reload", LiveRecoveryPolicy.shouldReloadLive(StreamFormat.HLS, 404, 3, 3, 1))
    }

    @Test
    fun `non-404 and non-HLS errors use the normal retry budget`() {
        assertFalse(LiveRecoveryPolicy.shouldReloadLive(StreamFormat.HLS, 500, 3, 3, 0))
        assertFalse(LiveRecoveryPolicy.shouldReloadLive(StreamFormat.HLS, null, 3, 3, 0))
        assertFalse(LiveRecoveryPolicy.shouldReloadLive(StreamFormat.MPEG_TS, 404, 3, 3, 0))
    }
}
