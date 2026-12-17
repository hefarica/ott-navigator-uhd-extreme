package com.hfrc.ottnavigator.uhdextreme.playback
import com.hfrc.ottnavigator.uhdextreme.playback.LiveProgress.Action
import org.junit.Assert.assertEquals
import org.junit.Test

class LiveProgressTest {
    @Test fun frozenPlayerHasBoundedRecovery() {
        val w = LiveProgress()
        listOf(Action.REOPEN, Action.REOPEN, Action.STOP).forEachIndexed { n, result ->
            val time = n * 10_000L
            assertEquals(Action.OK, w.sample(time, true, 500, 12))
            assertEquals(Action.OK, w.sample(time + 7_990, true, 500, 12))
            assertEquals(result, w.sample(time + 8_000, true, 500, 12))
        }
    }

    @Test fun noRecoveryForPauseAudioBackgroundOrProgress() {
        val w = LiveProgress()
        repeat(100) { n ->
            assertEquals(Action.OK, w.sample(n * 1000L, true, n * 1000L, n * 25))
        }
        repeat(12) { assertEquals(Action.OK, w.sample(120_000L + it * 1000, false, 12, 1)) }
        assertEquals(Action.OK, w.sample(145_000L, true, 12, 1))
        assertEquals(Action.REOPEN, w.sample(153_000L, true, 8012, 1))
        w.reset()
        assertEquals(Action.OK, w.sample(163_000L, true, 12, 1))
    }
}
