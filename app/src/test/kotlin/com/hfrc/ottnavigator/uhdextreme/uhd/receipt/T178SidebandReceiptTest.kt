package com.hfrc.ottnavigator.uhdextreme.uhd.receipt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

/**
 * t178: the SIDEBAND observation is a real v2 receipt, but it is deliberately N_D:
 * the tunnel/SIDEBAND facts are present, while active_region, pixel reconstruction,
 * PTS/cost, measured distance and a complete APK identity are absent.
 */
class T178SidebandReceiptTest {
    private fun receiptPath(): Path {
        val candidates = listOf(
            Path.of("docs/devices/xiaomi-real/t178-sideband-receipt/receipt-v2-sideband-n_d.json"),
            Path.of("../docs/devices/xiaomi-real/t178-sideband-receipt/receipt-v2-sideband-n_d.json"),
            Path.of("../../docs/devices/xiaomi-real/t178-sideband-receipt/receipt-v2-sideband-n_d.json"),
            Path.of("app/port/docs/devices/xiaomi-real/t178-sideband-receipt/receipt-v2-sideband-n_d.json"),
        )
        return candidates.map { it.toAbsolutePath().normalize() }.first { Files.exists(it) }
    }

    @Test
    fun `t178 sideband receipt is N D and preserves observed tunnel facts`() {
        val receipt = UhdReceipt.parse(receiptPath().toFile().readText(Charsets.UTF_8))
        assertEquals(UhdReceiptState.N_D, receipt.effectiveState)
        assertEquals(UhdReceiptState.PASS, receipt.state) // requested, not granted
        assertEquals(false, receipt.accreditsPresentation)
        assertEquals("TUNNEL", receipt.presentationPath?.name)
        assertEquals("SIDEBAND", receipt.hwcCompositionType?.name)
        assertEquals(true, receipt.tunnelEngaged)
        assertEquals(3840, receipt.presented?.width)
        assertEquals(2160, receipt.presented?.height)
        assertEquals(3840, receipt.canvas?.width)
        assertEquals(2160, receipt.canvas?.height)
        assertEquals(0L, receipt.drops)
        assertEquals(2.5, receipt.distanceRequiredM)
        assertTrue(receipt.missingFields.contains("active_region"))
        assertTrue(receipt.missingFields.contains("apk"))
        assertTrue(receipt.missingFields.contains("reconstruction_method"))
    }
}
