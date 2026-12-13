package com.hfrc.ottnavigator.uhdextreme.uhd.receipt

import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.ActiveRegion
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresentationPath
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresented
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class UhdReceiptTest {

    private fun profile() = UhdReceiptProfile(
        profile = "P5",
        model = "AFTKA",
        version = "uhd-1",
        params = mapOf("b" to "2", "a" to "1"),
    )

    private fun full(
        state: UhdReceiptState = UhdReceiptState.PASS,
        buffer: Boolean? = true,
        observed: Boolean? = true,
    ) = UhdReceipt(
        state = state,
        profile = profile(),
        presentationPath = UhdPresentationPath.GL_CHAIN,
        presented = UhdPresented(1920, 1080),
        canvas = UhdPresented(3840, 2160),
        canvasLimited = false,
        activeRegion = ActiveRegion(0, 0, 2880, 2160),
        ptsUs = 123_456L,
        drops = 3L,
        costMs = 4.5,
        chainHash = "abc123",
        bufferReconstructed = buffer,
        presentationObserved = observed,
        capture = "panel.png",
        captureKind = "player",
        viewingDistanceM = 2.0,
        regions = mapOf(
            "text" to ActiveRegion(0, 0, 1200, 300),
            "face" to ActiveRegion(0, 300, 1200, 900),
        ),
    )

    @Test
    fun `a complete observed receipt is PASS and includes every mandatory field`() {
        val receipt = full()
        assertEquals(UhdReceiptState.PASS, receipt.effectiveState)
        assertTrue(receipt.accreditsPresentation)
        assertTrue(receipt.missingFields.isEmpty())
        val json = receipt.toJson()
        for (field in listOf(
            "\"profile\":\"P5\"",
            "\"model\":\"AFTKA\"",
            "\"version\":\"uhd-1\"",
            "\"presentation_path\":\"GL_CHAIN\"",
            "\"presented_size\":[1920,1080]",
            "\"canvas\":[3840,2160]",
            "\"active_region\":[0,0,2880,2160]",
            "\"pts_us\":123456",
            "\"drops\":3",
            "\"cost_ms\":4.5",
            "\"chain_hash\":\"abc123\"",
            "\"buffer_reconstructed\":true",
            "\"presentation_observed\":true",
            "\"capture\":\"panel.png\"",
            "\"viewing_distance_m\":2",
        )) {
            assertTrue("missing $field in $json", json.contains(field))
        }
        assertFalse(json.contains("\n"))
    }

    @Test
    fun `a 4K canvas alone is N_D and does not accredit presentation`() {
        val receipt = UhdReceipt(
            state = UhdReceiptState.PASS,
            profile = profile(),
            presentationPath = UhdPresentationPath.GL_CHAIN,
            presented = UhdPresented(3840, 2160),
            canvas = UhdPresented(3840, 2160),
            canvasLimited = false,
            activeRegion = ActiveRegion(0, 0, 3840, 2160),
        )
        assertEquals(UhdReceiptState.N_D, receipt.effectiveState)
        assertFalse(receipt.accreditsPresentation)
        assertTrue(receipt.missingFields.contains("pts_us"))
        assertTrue(receipt.missingFields.contains("drops"))
        assertTrue(receipt.missingFields.contains("cost_ms"))
        assertTrue(receipt.missingFields.contains("chain_hash"))
        assertTrue(receipt.missingFields.contains("buffer_reconstructed"))
        assertTrue(receipt.toJson().contains("\"state\":\"N_D\""))
    }

    @Test
    fun `PASS without reconstructed buffer or presentation falls to N_D`() {
        assertEquals(UhdReceiptState.N_D, full(buffer = false).effectiveState)
        assertEquals(UhdReceiptState.N_D, full(observed = false).effectiveState)
        assertEquals(UhdReceiptState.N_D, full(buffer = null).effectiveState)
    }

    @Test
    fun `missing profile or active region is N_D`() {
        val receipt = full().copy(profile = null, activeRegion = null)
        assertEquals(UhdReceiptState.N_D, receipt.effectiveState)
        assertTrue(receipt.missingFields.contains("profile"))
        assertTrue(receipt.missingFields.contains("active_region"))
    }

    @Test
    fun `BLOCKED cannot carry invented numbers`() {
        assertThrows(IllegalArgumentException::class.java) {
            UhdReceipt(state = UhdReceiptState.BLOCKED, ptsUs = 1L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            UhdReceipt(state = UhdReceiptState.BLOCKED, drops = 0L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            UhdReceipt(state = UhdReceiptState.BLOCKED, costMs = 0.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            UhdReceipt(state = UhdReceiptState.BLOCKED, viewingDistanceM = 2.0)
        }
        val blocked = UhdReceipt(
            state = UhdReceiptState.BLOCKED,
            profile = profile(),
            canvas = UhdPresented(3840, 2160),
        )
        assertEquals(UhdReceiptState.BLOCKED, blocked.effectiveState)
        val json = blocked.toJson()
        assertTrue(json.contains("\"pts_us\":null"))
        assertTrue(json.contains("\"drops\":null"))
        assertTrue(json.contains("\"cost_ms\":null"))
    }

    @Test
    fun `JSON is stable regardless of parameter and region insertion order`() {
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
    fun `negative measurements and missing limited cause are rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            UhdReceipt(state = UhdReceiptState.TESTED, ptsUs = -1L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            UhdReceipt(state = UhdReceiptState.TESTED, drops = -1L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            UhdReceipt(state = UhdReceiptState.TESTED, canvasLimited = true)
        }
    }
}
