package com.hfrc.ottnavigator.uhdextreme.uhd.receipt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

/** t185: live SIDEBAND receipt is N_D because no GL_READBACK artifact/distance exists. */
class T185SidebandLiveReceiptTest {
    private fun receiptPath(): Path {
        val candidates = listOf(
            Path.of("docs/devices/xiaomi-real/t185-sideband-complete/receipt-v2-sideband-live-n_d.json"),
            Path.of("../docs/devices/xiaomi-real/t185-sideband-complete/receipt-v2-sideband-live-n_d.json"),
            Path.of("../../docs/devices/xiaomi-real/t185-sideband-complete/receipt-v2-sideband-live-n_d.json"),
            Path.of("app/port/docs/devices/xiaomi-real/t185-sideband-complete/receipt-v2-sideband-live-n_d.json"),
        )
        return candidates.map { it.toAbsolutePath().normalize() }.first { Files.exists(it) }
    }

    @Test
    fun `t185 live sideband receipt is N D and records PTS APK HWC`() {
        val receipt = UhdReceipt.parse(receiptPath().toFile().readText(Charsets.UTF_8))
        assertEquals(UhdReceiptState.N_D, receipt.effectiveState)
        assertEquals(UhdReceiptState.PASS, receipt.state)
        assertEquals(false, receipt.accreditsPresentation)
        assertEquals("TUNNEL", receipt.presentationPath?.name)
        assertEquals("SIDEBAND", receipt.hwcCompositionType?.name)
        assertEquals(true, receipt.tunnelEngaged)
        assertEquals(1920, receipt.presented?.width)
        assertEquals(1080, receipt.presented?.height)
        assertEquals(1920, receipt.canvas?.width)
        assertEquals(1080, receipt.canvas?.height)
        assertEquals(90000007L, receipt.ptsUs)
        assertEquals(0L, receipt.drops)
        assertEquals("a7952b69bfa350bffbc2784c0a73d6e1b20b892f59707899368aaa148594f4c9", receipt.apk?.sha256)
        assertEquals("base", receipt.apk?.flavor)
        assertEquals("armeabi-v7a", receipt.apk?.abi)
        assertEquals(true, receipt.apk?.signed)
        assertTrue(receipt.missingFields.contains("reconstruction_method"))
        assertTrue(receipt.missingFields.contains("artifact_hash"))
        assertTrue(receipt.missingFields.contains("distance_measured_m"))
    }
}
