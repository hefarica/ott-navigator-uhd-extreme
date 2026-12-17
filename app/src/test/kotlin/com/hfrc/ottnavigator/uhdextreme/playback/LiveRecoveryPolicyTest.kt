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
    fun `live ended restarts only live URLs within the retry budget`() {
        val live = "http://line.example/live/user/pass/894968.ts"
        assertTrue(LiveRecoveryPolicy.shouldRestartAfterEnded(live, attempts = 0, maxAttempts = 3))
        assertTrue(LiveRecoveryPolicy.shouldRestartAfterEnded(live, attempts = 2, maxAttempts = 3))
        assertFalse("budget exhausted", LiveRecoveryPolicy.shouldRestartAfterEnded(live, 3, 3))
        assertFalse("VOD stays ended", LiveRecoveryPolicy.shouldRestartAfterEnded("http://p/movie/u/p/1.mp4", 0, 3))
        assertFalse("catch-up stays ended", LiveRecoveryPolicy.shouldRestartAfterEnded("http://p/streaming/timeshift.php?id=1", 0, 3))
    }

    @Test
    fun `non-404 and non-HLS errors use the normal retry budget`() {
        assertFalse(LiveRecoveryPolicy.shouldReloadLive(StreamFormat.HLS, 500, 3, 3, 0))
        assertFalse(LiveRecoveryPolicy.shouldReloadLive(StreamFormat.HLS, null, 3, 3, 0))
        assertFalse(LiveRecoveryPolicy.shouldReloadLive(StreamFormat.MPEG_TS, 404, 3, 3, 0))
    }
}
