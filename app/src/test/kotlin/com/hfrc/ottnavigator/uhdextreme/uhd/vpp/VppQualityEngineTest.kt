package com.hfrc.ottnavigator.uhdextreme.uhd.vpp

import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresentationPath
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresented
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class VppQualityEngineTest {
    private val ready = TrialContext(true, true, Signal.SDR, true, UhdPresentationPath.FALLBACK_GL, true, true)
    private val sport = MqfProfile("id-1", "Sport", 1)
    private val available = MqfFacts("AVAILABLE", profiles = listOf(sport))
    private val measured = CadenceSample(1000, 50, 20.0, 0, 50.0, 50, 0, 50.0)

    @Test fun automaticModePreservesNormalPolicyAndLocalControl() {
        val normal = ready.copy(localMp4 = false)
        assertEquals(VppMode.AUTO, VppQualityEngine.decide(VppMode.AUTO, normal, available).mode)
        assertEquals(VppMode.DIRECT, VppQualityEngine.decide(VppMode.AUTO, ready, available).mode)
        assertEquals(VppMode.DIRECT, VppQualityEngine.decide(VppMode.GL, normal, available).mode)
    }

    @Test fun dolbyVisionPrecedesSdrClaimsAndMissingMetadataIsProtected() {
        for (codec in listOf("dvhe.05", "avc1, DVH1.8", "dvav", "dva1", "dav1.10")) {
            assertEquals(Signal.DV, VppQualityEngine.signal("video/hevc", codec, Signal.SDR, false))
        }
        assertEquals(Signal.DV, VppQualityEngine.signal("video/dolby-vision", null, Signal.UNKNOWN, true))
        assertEquals(Signal.HDR, VppQualityEngine.signal("video/hevc", null, Signal.SDR, true))
        assertEquals(Signal.UNKNOWN, VppQualityEngine.signal(null, null, Signal.SDR, false))
        assertEquals(Signal.UNKNOWN, VppQualityEngine.signal("video/avc", null, Signal.UNKNOWN, false))
        assertEquals(Signal.SDR, VppQualityEngine.signal("video/avc", null, Signal.SDR, false))
    }

    @Test fun bothExperimentsFailClosedForEveryMissingPrecondition() {
        for (ctx in listOf(
            ready.copy(localMp4 = false), ready.copy(oneClearVideoTrack = false),
            ready.copy(signal = Signal.HDR), ready.copy(signal = Signal.DV), ready.copy(signal = Signal.UNKNOWN),
            ready.copy(surfaceUhd = false), ready.copy(thermalSafe = false), ready.copy(playing = false),
            ready.copy(path = UhdPresentationPath.TUNNEL), ready.copy(path = null),
        )) for (mode in listOf(VppMode.MQF, VppMode.GL)) {
            val decision = VppQualityEngine.decide(mode, ctx, available, sport.id)
            assertEquals(VppMode.DIRECT, decision.mode)
            assertNull(decision.profile)
        }
    }

    @Test fun noApiNoProfileNoImplicitSubstitution() {
        for (status in listOf("API_LT_36", "DENIED", "UNAVAILABLE", "NO_SERVICE", "PARTIAL")) {
            val result = VppQualityEngine.decide(VppMode.MQF, ready, available.copy(status = status), sport.id)
            assertEquals(VppMode.DIRECT, result.mode)
            assertEquals(status, result.reason)
        }
        assertNull(VppQualityEngine.decide(VppMode.MQF, ready, available, "Sport").profile)
        assertNull(VppQualityEngine.decide(VppMode.MQF, ready, available).profile)
        assertEquals(sport, VppQualityEngine.decide(VppMode.MQF, ready, available, sport.id).profile)
        assertEquals(VppMode.GL, VppQualityEngine.decide(VppMode.GL, ready, MqfFacts("API_LT_36")).mode)
    }

    @Test fun deniedNodesAndMalformedDataDoNotBecomeCapabilityOrZero() {
        val visited = mutableListOf<String>()
        val map = AmvecmProbe.inspect {
            visited.add(it)
            when (it) {
                "brightness1" -> throw SecurityException()
                "brightness2" -> throw IOException()
                "contrast1" -> " -192\n"
                else -> "7=unsafe"
            }
        }
        assertEquals(4, visited.distinct().size)
        assertEquals("DENIED", map["brightness1"])
        assertEquals("UNREADABLE", map["brightness2"])
        assertEquals("-192", map["contrast1"])
        assertEquals("INVALID", map["contrast2"])
    }

    @Test fun trialLossOfActivityAndMissingEvidenceEndExperiment() {
        val guard = TrialGuard(VppMode.MQF, 10)
        assertTrue(guard.awaitingFormat(5009, true))
        assertFalse(guard.awaitingFormat(5010, true))
        assertFalse(guard.awaitingFormat(1500, false))
        assertNull(guard.stopReason(100, true, null, measured, 50f))
        assertEquals("PROFILE_UNCONFIRMED", guard.stopReason(5010, true, null, measured, 50f))
        assertNull(guard.stopReason(5500, true, true, measured, 50f))
        assertEquals("PROFILE_UNCONFIRMED", guard.stopReason(5600, true, false, measured, 50f))
        assertEquals("CONTEXT_CHANGED", guard.stopReason(6000, false, true, measured, 50f))
        assertEquals("TRIAL_TIMEOUT", guard.stopReason(30010, true, true, measured, 50f))
    }

    @Test fun trialUsesDecoderDeltasNotUiJank() {
        val guard = TrialGuard(VppMode.GL, 0)
        assertNull(guard.stopReason(6000, true, null, measured.copy(uiMissed = 30), 50f))
        assertEquals("DECODER_DROPS", guard.stopReason(6100, true, null, measured.copy(videoDropped = 1), 50f))
        assertEquals("COUNTERS_N_D", guard.stopReason(6200, true, null, measured.copy(videoFps = null), 50f))
        assertEquals("SOURCE_FPS_N_D", guard.stopReason(6200, true, null, measured, Float.NaN))
        val slow = measured.copy(videoFps = 30.0)
        assertNull(guard.stopReason(7000, true, null, slow, 50f))
        assertEquals("SLOW_DECODER", guard.stopReason(8000, true, null, slow, 50f))
    }

    @Test fun receiptIsNeverAVisualPass() {
        val line = VppEvidence().receipt(false, "fixture", 2, UhdPresentationPath.FALLBACK_GL,
            UhdPresented(3840, 2160), VppDecision(VppMode.DIRECT, "SPORT_NATIVE"), null)
        assertTrue(line.contains("\"presented_size\":[3840,2160]"))
        assertTrue(line.contains("\"presentation_path\":\"FALLBACK_GL\""))
        assertTrue(line.contains("\"state\":\"N_D\""))
        assertTrue(line.contains("\"drops\":null"))
        assertTrue(line.contains("\"hwc_composition_type\":null"))
    }
}
