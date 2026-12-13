package com.hfrc.ottnavigator.uhdextreme.uhd.receipt

import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.ActiveRegion
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresentationPath
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresented
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * T13/UhdReceipt v2: observed facts, strict parsing, tunnel/HWC coupling, nullable metrics,
 * derived distance, GL_READBACK artifact checks, canonical chain hash and APK identity.
 */
class UhdReceiptTest {

    private val apk = UhdApkIdentity(
        sha256 = "a".repeat(64),
        flavor = "base",
        abi = "arm64-v8a",
        signed = true,
    )
    private val chainHash = UhdChainHash.sha256(
        mapOf("b" to 2.0, "a" to 1, "filter" to "lanczos3"),
    )

    private fun profile() = UhdReceiptProfile(
        profile = "P5",
        model = "AFTKA",
        version = "uhd-2",
        params = linkedMapOf("b" to "2", "a" to "1"),
    )

    private fun full(
        state: UhdReceiptState = UhdReceiptState.PASS,
        path: UhdPresentationPath = UhdPresentationPath.GL_CHAIN,
        hwc: UhdHwcCompositionType? = UhdHwcCompositionType.DEVICE,
        tunnelEngaged: Boolean? = false,
        presented: UhdPresented = UhdPresented(1920, 1080),
        measuredDistance: Double? = 2.0,
        reconstruction: UhdReconstructionMethod = UhdReconstructionMethod.GL_READBACK,
        artifactWidth: Int = 3840,
        artifactHeight: Int = 2160,
        artifactHash: String? = "panel-sha",
        apkIdentity: UhdApkIdentity? = apk,
    ) = UhdReceipt(
        state = state,
        debugBuild = false,
        aotState = UhdAotState.SPEED_PROFILE,
        aotStatusObserved = UhdAotStatusObserved.SPEED_PROFILE,
        aotEvidenceSha256 = "e".repeat(64),
        profile = profile(),
        presentationPath = path,
        presented = presented,
        canvas = UhdPresented(3840, 2160),
        canvasLimited = false,
        activeRegion = ActiveRegion(0, 0, 3840, 2160),
        tunnelEngaged = tunnelEngaged,
        hwcCompositionType = hwc,
        ptsUs = 123_456L,
        drops = 3L,
        cost = UhdCostStats(4.5, 8.0, "device"),
        chainHash = chainHash,
        reconstructionMethod = reconstruction,
        artifactWidth = artifactWidth,
        artifactHeight = artifactHeight,
        artifactHash = artifactHash,
        capture = "panel.png",
        captureKind = "player",
        viewingDistanceMeasuredM = measuredDistance,
        apk = apkIdentity,
        sessionDurationS = 7300L,
        zapCount = 21,
        thresholdsPassed = true,
        regions = linkedMapOf(
            "text" to ActiveRegion(0, 0, 1200, 300),
            "face" to ActiveRegion(0, 300, 1200, 900),
        ),
    )

    @Test
    fun `legacy receipts without debug build and AOT fields parse as null and PASS becomes N_D`() {
        val json = full().toJson()
            .replace("\"schema_version\":3", "\"schema_version\":2")
            .replace("\"debug_build\":false,", "")
            .replace("\"aot_state\":\"SPEED_PROFILE\",", "")
            .replace("\"aot_status_observed\":\"speed-profile\",", "")
            .replace("\"aot_evidence_sha256\":\"${"e".repeat(64)}\",", "")
            .replace(
                "\"missing_fields\":[]",
                "\"missing_fields\":[\"debug_build\",\"aot_state\",\"aot_status_observed\",\"aot_evidence_sha256\"]",
            )

        val parsed = UhdReceipt.parse(json)

        assertNull(parsed.debugBuild)
        assertNull(parsed.aotState)
        assertNull(parsed.aotStatusObserved)
        assertNull(parsed.aotEvidenceSha256)
        assertEquals(UhdReceiptState.N_D, parsed.effectiveState)
        assertTrue(parsed.missingFields.contains("debug_build"))
        assertTrue(parsed.missingFields.contains("aot_state"))
        assertTrue(parsed.missingFields.contains("aot_status_observed"))
        assertTrue(parsed.missingFields.contains("aot_evidence_sha256"))
        assertTrue(parsed.toJson().contains("\"debug_build\":null"))
        assertTrue(parsed.toJson().contains("\"aot_state\":null"))
    }

    @Test
    fun `schema 3 requires a non-null debug_build`() {
        val json = full().toJson().replace("\"debug_build\":false,", "")
        assertThrows(IllegalArgumentException::class.java) {
            UhdReceipt.parse(json)
        }
        assertThrows(IllegalArgumentException::class.java) {
            UhdReceipt.parse(full().toJson().replace("\"debug_build\":false", "\"debug_build\":null"))
        }
    }

    @Test
    fun `a declared AOT state must match the observed dexopt status`() {
        val mismatch = full().copy(aotState = UhdAotState.SPEED)
        assertEquals(UhdReceiptState.TESTED, mismatch.effectiveState)
        assertEquals("AOT_STATE_MISMATCH", mismatch.rejectionCause)
        assertFalse(mismatch.accreditsPresentation)

        val match = full().copy(aotState = UhdAotState.SPEED, aotStatusObserved = UhdAotStatusObserved.SPEED)
        assertEquals(UhdReceiptState.PASS, match.effectiveState)
    }

    @Test
    fun `AOT_UNAVAILABLE is valid for a release build with observed verify and a cause`() {
        val releaseValid = full().copy(
            debugBuild = false,
            aotState = UhdAotState.AOT_UNAVAILABLE,
            aotStatusObserved = UhdAotStatusObserved.VERIFY,
            aotUnavailableCause = UhdAotUnavailableCause.ROM_FORCED,
        )
        assertEquals(UhdReceiptState.PASS, releaseValid.effectiveState)
        assertTrue(releaseValid.accreditsPresentation)
        assertNull(releaseValid.rejectionCause)

        val debuggableRelease = releaseValid.copy(aotUnavailableCause = UhdAotUnavailableCause.DEBUGGABLE)
        assertEquals(UhdReceiptState.PASS, debuggableRelease.effectiveState)

        val debugValid = releaseValid.copy(
            debugBuild = true,
            aotUnavailableCause = UhdAotUnavailableCause.DEBUGGABLE,
        )
        assertEquals(UhdReceiptState.TESTED, debugValid.effectiveState)
        assertEquals("DEBUG_BUILD", debugValid.rejectionCause)

        val observedSpeed = releaseValid.copy(aotStatusObserved = UhdAotStatusObserved.SPEED)
        assertEquals(UhdReceiptState.N_D, observedSpeed.effectiveState)
        assertEquals("AOT_UNAVAILABLE_INVALID", observedSpeed.rejectionCause)

        val noCause = releaseValid.copy(aotUnavailableCause = null)
        assertEquals(UhdReceiptState.N_D, noCause.effectiveState)
        assertTrue(noCause.missingFields.contains("aot_unavailable_cause"))
    }

    @Test
    fun `debug builds are capped at TESTED and release builds can PASS`() {
        val debug = full().copy(debugBuild = true)
        assertEquals(UhdReceiptState.TESTED, debug.effectiveState)
        assertEquals("DEBUG_BUILD", debug.rejectionCause)
        assertFalse(debug.accreditsPresentation)

        val release = full().copy(debugBuild = false)
        assertEquals(UhdReceiptState.PASS, release.effectiveState)
        assertTrue(release.accreditsPresentation)

        val homologatedDebug = full(state = UhdReceiptState.HOMOLOGATED).copy(debugBuild = true)
        assertEquals(UhdReceiptState.TESTED, homologatedDebug.effectiveState)
    }

    @Test
    fun `AOT evidence hash is deterministic and required for PASS`() {
        val hash = UhdAotEvidence.sha256("Package [com.hfrc.ottnavigator.uhdextreme] dexopt:")
        assertEquals(64, hash.length)
        assertEquals(hash, UhdAotEvidence.sha256("Package [com.hfrc.ottnavigator.uhdextreme] dexopt:"))
        assertNotEquals(hash, UhdAotEvidence.sha256("different block"))

        val receipt = full().copy(aotEvidenceSha256 = hash)
        assertEquals(UhdReceiptState.PASS, receipt.effectiveState)
    }

    @Test
    fun `AOT evidence hash and observed status are mandatory for PASS`() {
        val noEvidence = full().copy(aotEvidenceSha256 = null)
        assertEquals(UhdReceiptState.N_D, noEvidence.effectiveState)
        assertTrue(noEvidence.missingFields.contains("aot_evidence_sha256"))

        val noObserved = full().copy(aotStatusObserved = null)
        assertEquals(UhdReceiptState.N_D, noObserved.effectiveState)
        assertTrue(noObserved.missingFields.contains("aot_status_observed"))

        assertThrows(IllegalArgumentException::class.java) {
            full().copy(aotEvidenceSha256 = "not-a-sha")
        }
    }

    @Test
    fun `every AOT state is accepted without changing a release PASS when observed matches`() {
        for (declared in listOf(UhdAotState.VERIFY, UhdAotState.SPEED_PROFILE, UhdAotState.SPEED)) {
            val observed = when (declared) {
                UhdAotState.VERIFY -> UhdAotStatusObserved.VERIFY
                UhdAotState.SPEED_PROFILE -> UhdAotStatusObserved.SPEED_PROFILE
                UhdAotState.SPEED -> UhdAotStatusObserved.SPEED
                else -> error("unreachable")
            }
            val receipt = full().copy(debugBuild = false, aotState = declared, aotStatusObserved = observed)
            assertEquals("AOT $declared", UhdReceiptState.PASS, receipt.effectiveState)
        }
        val unavailable = full().copy(
            debugBuild = false,
            aotState = UhdAotState.AOT_UNAVAILABLE,
            aotStatusObserved = UhdAotStatusObserved.VERIFY,
            aotUnavailableCause = UhdAotUnavailableCause.ROM_FORCED,
        )
        assertTrue(unavailable.toJson().contains("\"aot_state\":\"AOT_UNAVAILABLE\""))
        assertEquals(UhdReceiptState.PASS, unavailable.effectiveState)
        assertTrue(unavailable.accreditsPresentation)
    }

    @Test
    fun `strict parser rejects an unknown AOT state or wrong debug_build type`() {
        val json = full().toJson()
        assertThrows(IllegalArgumentException::class.java) {
            UhdReceipt.parse(json.replace("\"aot_state\":\"SPEED_PROFILE\"", "\"aot_state\":\"TURBO\""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            UhdReceipt.parse(json.replace("\"debug_build\":false", "\"debug_build\":\"false\""))
        }
    }

    @Test
    fun `a tested receipt with N-D distance round-trips through the strict parser`() {
        val tested = UhdReceipt(
            state = UhdReceiptState.TESTED,
            debugBuild = false,
            presented = UhdPresented(1280, 720),
        )
        assertNull(tested.distanceRequiredM)

        val parsed = UhdReceipt.parse(tested.toJson())

        assertEquals(UhdReceiptState.TESTED, parsed.effectiveState)
        assertNull(parsed.distanceRequiredM)
        assertEquals(tested.toJson(), parsed.toJson())
    }

    @Test
    fun `a downgraded TUNNEL PASS round-trips with requested state and cause`() {
        val requested = full(
            path = UhdPresentationPath.TUNNEL,
            hwc = UhdHwcCompositionType.DEVICE,
            tunnelEngaged = true,
        )
        assertEquals(UhdReceiptState.TESTED, requested.effectiveState)

        val json = requested.toJson()
        val parsed = UhdReceipt.parse(json)

        assertEquals(UhdReceiptState.PASS, parsed.state)
        assertEquals(UhdReceiptState.TESTED, parsed.effectiveState)
        assertEquals("TUNNEL_NOT_ENGAGED", parsed.rejectionCause)
        assertEquals(json, parsed.toJson())
    }

    @Test
    fun `schema version 3 and complete PASS serialize with canonical required fields`() {
        val receipt = full()
        assertEquals(UhdReceiptState.PASS, receipt.effectiveState)
        assertTrue(receipt.accreditsPresentation)
        assertTrue(receipt.missingFields.isEmpty())

        val json = receipt.toJson()
        assertTrue(json.startsWith("{\"schema_version\":3,"))
        for (field in listOf(
            "\"debug_build\":false",
            "\"aot_state\":\"SPEED_PROFILE\"",
            "\"aot_status_observed\":\"speed-profile\"",
            "\"aot_evidence_sha256\":\"${"e".repeat(64)}\"",
            "\"tunnel_engaged\":false",
            "\"hwc_composition_type\":\"DEVICE\"",
            "\"drops\":3",
            "\"pts_us\":123456",
            "\"cost_ms_p50\":4.500000",
            "\"cost_ms_p95\":8.000000",
            "\"cost_source\":\"device\"",
            "\"chain_hash\":\"$chainHash\"",
            "\"reconstruction_method\":\"GL_READBACK\"",
            "\"artifact_width\":3840",
            "\"artifact_height\":2160",
            "\"artifact_hash\":\"panel-sha\"",
            "\"distance_required_m\":2.000000",
            "\"distance_measured_m\":2.000000",
            "\"apk_sha256\":\"${"a".repeat(64)}\"",
            "\"apk_flavor\":\"base\"",
            "\"apk_abi\":\"arm64-v8a\"",
            "\"apk_signed\":true",
        )) {
            assertTrue("missing $field in $json", json.contains(field))
        }
        assertFalse(json.contains("\n"))
        val parsed = UhdReceipt.parse(json)
        assertEquals(receipt.toJson(), parsed.toJson())
        assertEquals(UhdReceiptState.PASS, parsed.effectiveState)
    }

    @Test
    fun `strict parser rejects unknown fields duplicate keys and schema mismatch`() {
        val json = full().toJson()
        assertThrows(IllegalArgumentException::class.java) {
            UhdReceipt.parse(json.dropLast(1) + ",\"bogus\":1}")
        }
        assertThrows(IllegalArgumentException::class.java) {
            UhdReceipt.parse(json.replace("\"schema_version\":3", "\"schema_version\":1"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            UhdReceipt.parse(json.replace("\"state\":\"PASS\"", "\"state\":\"PASS\",\"state\":\"TESTED\""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            UhdReceipt.parse("{\"schema_version\":2")
        }
    }

    @Test
    fun `TUNNEL requires SIDEBAND and tunnel engaged not false for PASS`() {
        val device = full(path = UhdPresentationPath.TUNNEL, hwc = UhdHwcCompositionType.DEVICE, tunnelEngaged = true)
        assertEquals(UhdReceiptState.TESTED, device.effectiveState)
        assertEquals("TUNNEL_NOT_ENGAGED", device.rejectionCause)
        assertFalse(device.accreditsPresentation)

        val notEngaged = full(path = UhdPresentationPath.TUNNEL, hwc = UhdHwcCompositionType.SIDEBAND, tunnelEngaged = false)
        assertEquals(UhdReceiptState.TESTED, notEngaged.effectiveState)
        assertEquals("TUNNEL_NOT_ENGAGED", notEngaged.rejectionCause)

        val sideband = full(path = UhdPresentationPath.TUNNEL, hwc = UhdHwcCompositionType.SIDEBAND, tunnelEngaged = true)
        assertEquals(UhdReceiptState.PASS, sideband.effectiveState)
        assertTrue(sideband.accreditsPresentation)
    }

    @Test
    fun `null is absence and negative sentinel is rejected`() {
        val tested = UhdReceipt(state = UhdReceiptState.TESTED)
        assertEquals(UhdReceiptState.TESTED, tested.effectiveState)
        assertNull(tested.ptsUs)
        assertNull(tested.drops)
        assertNull(tested.cost)
        assertNull(tested.viewingDistanceMeasuredM)
        val json = tested.toJson()
        assertTrue(json.contains("\"pts_us\":null"))
        assertTrue(json.contains("\"drops\":null"))
        assertTrue(json.contains("\"cost_ms_p50\":null"))
        assertTrue(json.contains("\"distance_measured_m\":null"))

        assertThrows(IllegalArgumentException::class.java) {
            UhdReceipt(state = UhdReceiptState.TESTED, ptsUs = -1L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            UhdReceipt(state = UhdReceiptState.TESTED, drops = -1L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            UhdReceipt(state = UhdReceiptState.TESTED, cost = UhdCostStats(-1.0, 1.0, "device"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            UhdReceipt(state = UhdReceiptState.TESTED, viewingDistanceMeasuredM = -1.0)
        }
    }

    @Test
    fun `distance is derived from presented size and a mismatch rejects PASS`() {
        val at1080 = full(presented = UhdPresented(1920, 1080), measuredDistance = 2.0)
        assertEquals(2.0, at1080.distanceRequiredM!!, 0.0)
        assertEquals(UhdReceiptState.PASS, at1080.effectiveState)

        val at1440 = full(presented = UhdPresented(2560, 1440), measuredDistance = 2.0)
        assertEquals(2.0, at1440.distanceRequiredM!!, 0.0)

        val at2160 = full(presented = UhdPresented(3840, 2160), measuredDistance = 2.5)
        assertEquals(2.5, at2160.distanceRequiredM!!, 0.0)

        val below = full(presented = UhdPresented(1280, 720), measuredDistance = null)
        assertNull(below.distanceRequiredM)
        assertEquals(UhdReceiptState.N_D, below.effectiveState)

        val mismatch = full(presented = UhdPresented(1920, 1080), measuredDistance = 2.5)
        assertTrue(mismatch.distanceMismatch)
        assertEquals(UhdReceiptState.N_D, mismatch.effectiveState)
        assertTrue(mismatch.rejectionCause!!.contains("distance_mismatch"))
    }

    @Test
    fun `reconstruction must be GL_READBACK and artifact dimensions must equal canvas`() {
        val notGl = full(reconstruction = UhdReconstructionMethod.GL_READBACK).copy(
            reconstructionMethod = null,
        )
        assertEquals(UhdReceiptState.N_D, notGl.effectiveState)
        assertTrue(notGl.missingFields.contains("reconstruction_method"))

        val wrongWidth = full(artifactWidth = 1920)
        assertEquals(UhdReceiptState.N_D, wrongWidth.effectiveState)
        assertTrue(wrongWidth.missingFields.contains("artifact_width_mismatch"))

        val wrongHeight = full(artifactHeight = 1080)
        assertEquals(UhdReceiptState.N_D, wrongHeight.effectiveState)
        assertTrue(wrongHeight.missingFields.contains("artifact_height_mismatch"))

        val noHash = full(artifactHash = null)
        assertEquals(UhdReceiptState.N_D, noHash.effectiveState)
        assertTrue(noHash.missingFields.contains("artifact_hash"))
    }

    @Test
    fun `HOMOLOGATED requires 7200 seconds 20 zaps and thresholds`() {
        val ok = full(state = UhdReceiptState.HOMOLOGATED)
        assertEquals(UhdReceiptState.HOMOLOGATED, ok.effectiveState)

        val short = full(state = UhdReceiptState.HOMOLOGATED).copy(sessionDurationS = 7199L)
        assertEquals(UhdReceiptState.N_D, short.effectiveState)
        assertTrue(short.missingFields.contains("session_duration_s"))

        val fewZaps = full(state = UhdReceiptState.HOMOLOGATED).copy(zapCount = 19)
        assertEquals(UhdReceiptState.N_D, fewZaps.effectiveState)
        assertTrue(fewZaps.missingFields.contains("zap_count"))

        val noThresholds = full(state = UhdReceiptState.HOMOLOGATED).copy(thresholdsPassed = false)
        assertEquals(UhdReceiptState.N_D, noThresholds.effectiveState)
        assertTrue(noThresholds.missingFields.contains("thresholds_passed"))
    }

    @Test
    fun `PASS requires chain hash APK and complete evidence`() {
        val missingProfile = full().copy(profile = null)
        assertEquals(UhdReceiptState.N_D, missingProfile.effectiveState)
        assertTrue(missingProfile.missingFields.contains("profile"))

        val missingChain = full().copy(chainHash = null)
        assertEquals(UhdReceiptState.N_D, missingChain.effectiveState)
        assertTrue(missingChain.missingFields.contains("chain_hash"))

        val missingApk = full().copy(apk = null)
        assertEquals(UhdReceiptState.N_D, missingApk.effectiveState)
        assertTrue(missingApk.missingFields.contains("apk"))
    }

    @Test
    fun `BLOCKED requires owner and review date`() {
        assertThrows(IllegalArgumentException::class.java) {
            UhdReceipt(state = UhdReceiptState.BLOCKED)
        }
        assertThrows(IllegalArgumentException::class.java) {
            UhdReceipt(state = UhdReceiptState.BLOCKED, blockedOwner = "owner")
        }
        val blocked = UhdReceipt(
            state = UhdReceiptState.BLOCKED,
            blockedOwner = "owner",
            blockedReviewDate = "2026-12-13",
        )
        assertEquals(UhdReceiptState.BLOCKED, blocked.effectiveState)
        assertTrue(blocked.toJson().contains("\"blocked_owner\":\"owner\""))
        assertTrue(blocked.toJson().contains("\"blocked_review_date\":\"2026-12-13\""))
    }

    @Test
    fun `canonical JSON is stable regardless of map insertion order`() {
        val first = full().copy(
            profile = profile().copy(params = linkedMapOf("b" to "2", "a" to "1")),
        )
        val second = full().copy(
            profile = profile().copy(params = linkedMapOf("a" to "1", "b" to "2")),
            regions = linkedMapOf(
                "face" to ActiveRegion(0, 300, 1200, 900),
                "text" to ActiveRegion(0, 0, 1200, 300),
            ),
        )
        assertEquals(first.toJson(), second.toJson())
        assertTrue(first.toJson().contains("\"params\":{\"a\":\"1\",\"b\":\"2\"}"))
        assertTrue(first.toJson().contains("\"regions\":{\"face\":[0,300,1200,900],\"text\":[0,0,1200,300]}"))
    }

    @Test
    fun `chain hash canonicalizes key order floats locale and excludes volatile fields`() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.FRANCE)
            val first = UhdChainHash.canonicalize(
                linkedMapOf(
                    "b" to 2.0,
                    "a" to 1,
                    "nested" to linkedMapOf("z" to 1.5f, "y" to "x"),
                    "timestamp" to "2026-12-13T00:00:00Z",
                    "path" to "/tmp/chain.json",
                ),
            )
            val second = UhdChainHash.canonicalize(
                linkedMapOf(
                    "nested" to linkedMapOf("y" to "x", "z" to 1.5f),
                    "a" to 1,
                    "b" to 2.0,
                ),
            )
            assertEquals(first, second)
            assertTrue(first.contains("\"a\":1"))
            assertTrue(first.contains("2.000000"))
            assertTrue(first.contains("1.500000"))
            assertFalse(first.contains("timestamp"))
            assertFalse(first.contains("/tmp"))
            assertEquals(64, UhdChainHash.sha256(mapOf("a" to 1)).length)
        } finally {
            Locale.setDefault(original)
        }
    }

    @Test
    fun `APK identity must be complete and parser rejects partial APK fields`() {
        assertThrows(IllegalArgumentException::class.java) {
            UhdApkIdentity("not-a-sha", "base", "arm64-v8a", true)
        }
        val json = full().toJson()
        val partial = json
            .replace("\"apk_sha256\":\"${"a".repeat(64)}\"", "\"apk_sha256\":\"${"a".repeat(64)}\"")
            .replace("\"apk_flavor\":\"base\"", "\"apk_flavor\":null")
        assertThrows(IllegalArgumentException::class.java) {
            UhdReceipt.parse(partial)
        }
        val parsed = UhdReceipt.parse(json)
        assertEquals(apk, parsed.apk)
    }
}
