package com.hfrc.ottnavigator.uhdextreme.uhd.vpp

import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresentationPath
import org.junit.Assert.*
import org.junit.Test

class CrystalPolicyTest {
    private val uhd = "3840x2160"
    private val normal = CadenceSample(1000L, 50, 20.0, 0, 50.0, 50, 0, 50.0)

    private fun bypass(
        signal: Signal = Signal.SDR, width: Int = 1920, height: Int = 1080,
        drm: Boolean = false, path: UhdPresentationPath? = UhdPresentationPath.GL_CHAIN,
        heat: Int? = 0, surface: Boolean = true,
    ) = CrystalPolicy.bypass(signal, width, height, drm, path, heat, surface)

    @Test fun admissionRequiresClearSdrAndSafeDevice() {
        for (height in listOf(360, 480, 576, 720, 1080, 1440)) assertNull(bypass(height = height))
        for (signal in listOf(Signal.HDR, Signal.DV, Signal.UNKNOWN)) assertNotNull(bypass(signal))
        assertNotNull(bypass(width = 3840))
        assertNotNull(bypass(height = 2160))
        assertNotNull(bypass(height = -1))
        assertNotNull(bypass(drm = true))
        assertNotNull(bypass(path = UhdPresentationPath.TUNNEL))
        assertNotNull(bypass(path = null))
        assertNotNull(bypass(heat = null))
        assertNotNull(bypass(heat = 2))
        assertNotNull(bypass(surface = false))
    }

    @Test fun nativeReferenceNeedsAnEntireCleanWindow() {
        val c = ChannelReference()
        repeat(10) { c.add(uhd, 50f, normal, it != 3) }
        assertNull(c.reference)
        repeat(10) { c.add(uhd, 50f, normal.copy(videoDropped = if (it == 4) 1 else 0), true) }
        assertFalse(c.latest!!.onPace)
        assertNull(c.reference)
        repeat(10) { c.add(uhd, 50f, normal, true) }
        assertEquals(50.0, c.reference!!.fps, 0.0)
        c.reset()
        assertNull(c.latest)
        assertNotNull(c.reference)
        c.reset(clearReference = true)
        assertNull(c.reference)
    }

    @Test fun stableChannelsAreComparedToTheirOwnNominalRate() {
        for (rate in listOf(24, 25, 30, 50, 60)) {
            val c = ChannelReference()
            repeat(10) { c.add("1280x720", rate.toFloat(), normal.copy(videoRendered = rate), false) }
            assertTrue(c.latest!!.onPace)
            assertEquals(1.0, c.latest!!.rate, 0.0)
            assertNull(c.reference)
        }
    }

    @Test fun staleCountersAndChangesDoNotBridgeWindows() {
        val c = ChannelReference()
        repeat(9) { c.add(uhd, 50f, normal, true) }
        c.add(uhd, 50f, normal.copy(videoRendered = null), true)
        repeat(9) { c.add(uhd, 50f, normal, true) }
        c.add(uhd, 50f, normal.copy(durationMs = 1800L), true)
        repeat(9) { c.add(uhd, 50f, normal, true) }
        c.add(uhd, 25f, normal, true)
        repeat(9) { c.add("720x576", 25f, normal, true) }
        assertNull(c.latest)
        assertNull(c.reference)
    }

    @Test fun sustainedDeficitFailsWithoutInventingDrops() {
        val c = ChannelReference()
        repeat(10) { c.add(uhd, 50f, normal.copy(videoRendered = 49), true) }
        assertEquals(10.0, c.latest!!.frameDeficit, 0.0001)
        assertEquals(0L, c.latest!!.drops)
        assertFalse(c.latest!!.onPace)
        assertNull(c.reference)
    }

    @Test fun liveModeRetainsSafetyGuardsBeyondLabDeadline() {
        val guard = TrialGuard(VppMode.CRYSTAL, 0)
        assertNull(guard.stopReason(60_000L, true, null, normal, 50f))
        assertEquals("DECODER_DROPS", guard.stopReason(61_000L, true, null, normal.copy(videoDropped = 1), 50f))
    }
}
