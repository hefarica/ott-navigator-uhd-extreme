package com.hfrc.ottnavigator.uhdextreme.playback

import com.hfrc.ottnavigator.uhdextreme.playback.Continuidad.Cadence
import com.hfrc.ottnavigator.uhdextreme.playback.Continuidad.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContinuidadTest {
    private val monitor = Continuidad()
    private fun tick(
        t: Long, pos: Long = t, v: Int = 100, a: Int = 75, lost: Int = 0,
        epoch: Long = 1L, enabled: Boolean = true, fps: Float = 50f, hz: Float = 60f,
        speed: Float = 1f
    ) = monitor.sample(t, epoch, enabled, pos, v, a, lost, fps, hz, speed)

    private fun moving(fps: Float, hz: Float, speed: Float = 1f): Continuidad.Reading {
        monitor.reset()
        tick(0, fps = fps, hz = hz, speed = speed)
        return tick(1_000, (speed * 1_000).toLong(), 100 + fps.toInt().coerceIn(1, 240), 122,
            fps = fps, hz = hz, speed = speed)
    }

    @Test fun expectedVsyncJitterCannotBecomeDrops() {
        val mixed = moving(50f, 60f)
        assertEquals(Cadence.FRACTIONAL, mixed.cadence)
        assertEquals(200, mixed.idealOver30Permille)
        assertEquals(33_333, mixed.idealP95Us)
        assertEquals(State.PROGRESS, mixed.state)
        assertEquals(0, mixed.dropsDelta)
        assertFalse(mixed.confirmedStall)
        for (hz in listOf(50f, 100f)) {
            val aligned = moving(50f, hz)
            assertEquals(Cadence.INTEGER, aligned.cadence)
            assertEquals(0, aligned.idealOver30Permille)
            assertEquals(20_000, aligned.idealP95Us)
            assertEquals(0, aligned.dropsDelta)
        }
    }

    @Test fun lowFrameRatesCanLegitimatelyExceedThirtyMsOnEveryFrame() {
        val aligned = moving(25f, 50f)
        assertEquals(Cadence.INTEGER, aligned.cadence)
        assertEquals(40_000, aligned.idealP95Us)
        assertEquals(1_000, aligned.idealOver30Permille)
        val mixed = moving(25f, 60f)
        assertEquals(Cadence.FRACTIONAL, mixed.cadence)
        assertEquals(50_000, mixed.idealP95Us)
        assertEquals(1_000, mixed.idealOver30Permille)
        assertEquals(0, mixed.dropsDelta)
        assertEquals(Cadence.INTEGER, moving(29.97f, 59.94f).cadence)
        assertEquals(Cadence.FRACTIONAL, moving(50f, 59.94f).cadence)
        assertEquals(Cadence.FRACTIONAL, moving(50f, 50f, 0.985f).cadence)
        val slower = moving(60f, 50f)
        assertEquals(Cadence.PANEL_SLOWER, slower.cadence)
        assertNull(slower.idealP95Us)
        assertEquals(0, slower.dropsDelta)
    }

    @Test fun countOnlyObservedIncrementAndDoNotReuseOldTrackLosses() {
        assertNull(tick(0, lost = 1_200).dropsDelta)
        val burst = tick(1_000, v = 145, a = 115, lost = 1_205, hz = 50f)
        assertEquals(5, burst.dropsDelta)
        assertEquals(45, burst.videoDelta)
        assertEquals(40, burst.audioDelta)
        assertFalse(burst.confirmedStall)
        assertEquals(0, tick(2_000, v = 195, a = 165, lost = 1_205).dropsDelta)
        assertNull(tick(3_000, v = 248, a = 211, lost = 0).dropsDelta)
        assertNull(tick(4_000, v = 10, a = 10, lost = 35, epoch = 2).dropsDelta)
        assertEquals(0, tick(5_000, v = 60, a = 60, lost = 35, epoch = 2).dropsDelta)
    }

    @Test fun holdForTwoIntervalsAndReleaseOnProgress() {
        // Position and sampling times from b1. Frame counts here are synthetic.
        tick(0, 192_514)
        assertEquals(State.OBSERVING, tick(1_167, 192_514).state)
        val hold = tick(2_328, 192_514)
        assertTrue(hold.confirmedStall)
        assertEquals(2_328L, hold.stallMs)
        assertEquals(0L, hold.positionDeltaMs)
        val next = tick(3_490, 193_670, 158, 127)
        assertFalse(next.confirmedStall)
        assertEquals(0L, next.stallMs)
    }

    @Test fun requireTheDurationAndTheSampleCountIndependently() {
        tick(0, 700)
        assertFalse(tick(1_000, 700).confirmedStall)
        assertFalse(tick(1_599, 700).confirmedStall)
        assertTrue(tick(1_600, 700).confirmedStall)
        monitor.reset()
        tick(0, 700)
        assertFalse(tick(2_400, 700).confirmedStall)
        assertTrue(tick(3_500, 700).confirmedStall)
    }

    @Test fun independentSignalsAreNotTransportFailuresOrLipsyncMeasurements() {
        tick(0)
        tick(1_000, v = 150)
        val audio = tick(2_000, v = 200)
        assertEquals(State.AUDIO_HELD, audio.state)
        assertTrue(audio.logLine().contains("avSyncMs=N_D"))
        assertFalse(audio.confirmedStall)
        tick(3_000, v = 200, a = 120)
        val video = tick(4_000, v = 200, a = 160)
        assertEquals(State.VIDEO_HELD, video.state)
        assertFalse(video.confirmedStall)
        tick(5_000, 4_000, 250, 205)
        val clock = tick(6_000, 4_000, 300, 245)
        assertEquals(State.POSITION_HELD, clock.state)
        assertFalse(clock.confirmedStall)
        tick(7_000, 4_000, 300, 292)
        assertFalse(tick(8_000, 4_000, 300, 333).confirmedStall)
        tick(9_000, 4_000, 300, 333, lost = 1)
        assertFalse(tick(10_000, 4_000, 300, 333, lost = 5).confirmedStall)
    }

    @Test fun pauseZapSeekAndSchedulingGapsBreakTheRun() {
        tick(0, 500)
        tick(1_000, 500)
        assertEquals(State.EXCLUDED, tick(2_000, 500, enabled = false).state)
        assertEquals(State.BASELINE, tick(3_000, 500).state)
        assertEquals(State.BASELINE, tick(4_000, 500, epoch = 2).state)
        assertEquals(State.DISCONTINUITY, tick(8_861, 500, epoch = 2).state)
        assertEquals(State.DISCONTINUITY, tick(9_861, 7_000, epoch = 2).state)
        assertEquals(State.DISCONTINUITY, tick(10_861, 500, epoch = 2).state)
        assertEquals(State.DISCONTINUITY, tick(10_861, 500, epoch = 2).state)
        assertEquals(State.DISCONTINUITY, tick(9_000, 500, epoch = 2).state)
        assertEquals(State.DISCONTINUITY, tick(10_000, 500, epoch = 2, speed = 0.985f).state)
        monitor.reset()
        assertNull(tick(11_000, 500, epoch = 2, speed = 0.985f).positionDeltaMs)
    }

    @Test fun unavailableEvidenceStaysUnknown() {
        assertEquals(State.NO_DATA, tick(0, v = 0).state)
        tick(1_000, a = -1, lost = -1)
        val x = tick(2_000, v = 160, a = -1, lost = -1, fps = Float.NaN, hz = 0f)
        assertEquals(Cadence.UNKNOWN, x.cadence)
        assertNull(x.audioDelta)
        assertNull(x.dropsDelta)
        assertNull(x.idealOver30Permille)
        assertNull(x.idealP95Us)
        assertTrue(x.logLine().contains("dropsDelta=N_D"))
        assertEquals(State.NO_DATA, tick(3_000, v = -1).state)
        assertEquals(State.NO_DATA, tick(4_000, pos = -1).state)
        assertEquals(State.NO_DATA, tick(5_000, speed = Float.NaN).state)
        assertEquals(State.NO_DATA, tick(6_000, speed = 0f).state)
        assertEquals(State.BASELINE, tick(7_000).state)
    }
}
