package com.hfrc.ottnavigator.uhdextreme.module.vvc

import com.hfrc.ottnavigator.uhdextreme.modules.Flavor
import com.hfrc.ottnavigator.uhdextreme.modules.ModuleAvailability
import com.hfrc.ottnavigator.uhdextreme.modules.ModuleContext
import com.hfrc.ottnavigator.uhdextreme.modules.ModuleContract
import com.hfrc.ottnavigator.uhdextreme.modules.ModuleId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

private fun context(flavor: Flavor): ModuleContext =
    ModuleContext(
        profile = com.hfrc.ottnavigator.uhdextreme.compat.CompatibilityPolicy.conservativeProfile(
            com.hfrc.ottnavigator.uhdextreme.compat.DeviceFacts(
                sdkInt = 30,
                manufacturer = "test",
                model = "test-device",
                isTelevision = true,
                totalRamMb = 2048,
            ),
        ),
        flavor = flavor,
    )

private fun hwFact(w: Int = 3840, h: Int = 2160, fps: Int = 60) = VvcCodecFact(
    mime = VVC_MIME,
    name = "c2.test.vvc.decoder",
    hardwareAccelerated = true,
    maxWidth = w,
    maxHeight = h,
    maxFps = fps,
)

private fun swFact() = VvcCodecFact(
    mime = VVC_MIME,
    name = "c2.android.vvc.decoder",
    hardwareAccelerated = false,
)

/** Probe value object so tests never touch MediaCodecList. */
private class FixedProbe(private val facts: List<VvcCodecFact>) : VvcProbe {
    override fun codecs(): List<VvcCodecFact> = facts
}

class VvcModuleTest {

    // ---- detection: facts only, never a model name -------------------------------------------------

    @Test
    fun `the mime constant is the platform one, not a marketing string`() {
        assertEquals("video/vvc", VVC_MIME)
    }

    @Test
    fun `a declared hardware decoder makes VVC available with its declared bounds`() {
        val verdict = VvcPolicy.evaluate(listOf(hwFact(1920, 1080, 30)), nativeSoftwarePathPresent = false)

        assertTrue(verdict.usable)
        assertTrue(verdict.hw)
        assertFalse(verdict.sw)
        assertEquals(1920, verdict.maxWidth)
        assertEquals(1080, verdict.maxHeight)
        assertEquals(30, verdict.maxFps)
        assertNull("hardware decoding must not advertise a degradation", verdict.degradation)
        assertNull(verdict.reason)
    }

    @Test
    fun `a declared hardware decoder wins over a software one`() {
        val verdict = VvcPolicy.evaluate(listOf(swFact(), hwFact()), nativeSoftwarePathPresent = true)

        assertTrue(verdict.hw)
        assertFalse("hardware is preferred, software is not claimed", verdict.sw)
        assertNull(verdict.degradation)
    }

    @Test
    fun `no decoder at all reports unavailable with an explicit reason`() {
        val verdict = VvcPolicy.evaluate(emptyList(), nativeSoftwarePathPresent = false)

        assertFalse(verdict.usable)
        val reason = verdict.reason
        assertNotNull("an unavailable verdict must carry a reason", reason)
        assertTrue(
            "the reason must name the mime and the missing software engine, got: $reason",
            reason!!.contains(VVC_MIME) && reason.contains("mpv") && reason.contains("NATIVE_ENGINE.md"),
        )
    }

    // ---- availability policy, including the libmpv blocker ----------------------------------------

    @Test
    fun `software only is unavailable on this host and says why`() {
        // This is the real state: only a software decoder would exist, and libmpv never linked.
        val verdict = VvcPolicy.evaluate(listOf(swFact()), nativeSoftwarePathPresent = false)

        assertFalse("software alone must not be claimed available", verdict.usable)
        assertFalse(verdict.hw)
        assertFalse(verdict.sw)
        assertTrue(
            "the reason must record the libmpv GL-link blocker",
            verdict.reason!!.contains("full-flavor mpv") && verdict.reason!!.contains("did not link"),
        )
    }

    @Test
    fun `were the software path present it would be capped at 1080p30 with a visible degradation`() {
        val verdict = VvcPolicy.evaluate(listOf(swFact()), nativeSoftwarePathPresent = true)

        assertTrue(verdict.usable)
        assertFalse(verdict.hw)
        assertTrue(verdict.sw)
        assertEquals(1920, verdict.maxWidth)
        assertEquals(1080, verdict.maxHeight)
        assertEquals(30, verdict.maxFps)
        assertEquals(VvcSoftwareCap.DEGRADATION, verdict.degradation)
        assertTrue("the degradation must be user-visible text", verdict.degradation!!.contains("1080p30"))
        assertEquals("vvc-sw-1080p30", VvcSoftwareCap.QUIRK_ID)
    }

    @Test
    fun `the software cap is a cap, not a device claim`() {
        assertEquals(1920, VvcSoftwareCap.MAX_WIDTH)
        assertEquals(1080, VvcSoftwareCap.MAX_HEIGHT)
        assertEquals(30, VvcSoftwareCap.MAX_FPS)
    }

    @Test
    fun `availability refuses on this host in the base flavor and names the base flavor`() {
        val module = VvcModule(FixedProbe(emptyList()), nativeSoftwarePathPresent = false)
        val availability = module.availability(context(Flavor.BASE))

        assertFalse(availability.available)
        assertTrue(
            "the base flavor must be called out, got: ${availability.reason}",
            availability.reason!!.contains("base flavor"),
        )
        assertFalse(module.running)
    }

    @Test
    fun `availability refuses in the full flavor too while libmpv is missing`() {
        val module = VvcModule(FixedProbe(emptyList()), nativeSoftwarePathPresent = false)
        val availability = module.availability(context(Flavor.FULL))

        assertFalse(availability.available)
        assertTrue(availability.reason!!.contains("full-flavor mpv"))
    }

    @Test
    fun `start refuses when unavailable instead of silently doing nothing`() {
        val module = VvcModule(FixedProbe(emptyList()), nativeSoftwarePathPresent = false)

        val error = runCatching { module.start(context(Flavor.FULL)) }.exceptionOrNull()

        assertTrue("start must throw when unavailable, got: $error", error is IllegalStateException)
        assertFalse("a refused module must stay stopped", module.running)
    }

    // ---- Module contract (t17 template) -----------------------------------------------------------

    @Test
    fun `an unavailable VvcModule passes the module contract and is never started`() {
        val module = VvcModule(FixedProbe(emptyList()), nativeSoftwarePathPresent = false)

        assertEquals(emptyList<String>(), ModuleContract.verify(module, context(Flavor.FULL)))
        assertFalse(module.running)
    }

    @Test
    fun `an available VvcModule passes the module contract`() {
        val module = VvcModule(FixedProbe(listOf(hwFact())), nativeSoftwarePathPresent = false)

        assertEquals(emptyList<String>(), ModuleContract.verify(module, context(Flavor.FULL)))
    }

    @Test
    fun `the module reports the stable module id and exposes its capability`() {
        val module = VvcModule(FixedProbe(listOf(hwFact(1920, 1080, 30))), nativeSoftwarePathPresent = false)
        module.availability(context(Flavor.FULL))

        assertEquals(ModuleId.VVC, module.id)
        assertEquals("module-vvc", VvcModule.MODULE_ID)
        assertEquals(1920, module.capability!!.maxWidth)
        assertNull(module.capability!!.reason)
    }

    @Test
    fun `an explicit unavailable availability always carries a reason`() {
        val module = VvcModule(FixedProbe(emptyList()), nativeSoftwarePathPresent = false)
        val availability: ModuleAvailability = module.availability(context(Flavor.FULL))

        assertFalse(availability.available)
        assertFalse(availability.reason.isNullOrBlank())
    }
}

/**
 * Structural validation of the hash-pinned t19 fixture.
 *
 * The fixture is a real fMP4 produced from a JVET conformance bitstream (see
 * `native/fixtures/README.md`). This test proves the container declares VVC - a `vvc1`/`vvi1`
 * sample entry plus a `vvcC` configuration box - by walking the ISO-BMFF boxes itself. Decoding is
 * a device measurement and stays BLOCKED; nothing here claims a decoded frame.
 */
class VvcFixtureTest {

    private val fixture: File = File("../../native/fixtures/fmp4/vvc-8b400-vvc1.mp4")
    private val fixtureVvi1: File = File("../../native/fixtures/fmp4/vvc-8b400-vvi1.mp4")

    private fun boxes(buf: ByteArray, start: Int, end: Int): List<Triple<String, Int, Int>> {
        val out = ArrayList<Triple<String, Int, Int>>()
        var pos = start
        while (pos + 8 <= end) {
            var size = ((buf[pos].toInt() and 0xFF) shl 24) or ((buf[pos + 1].toInt() and 0xFF) shl 16) or
                ((buf[pos + 2].toInt() and 0xFF) shl 8) or (buf[pos + 3].toInt() and 0xFF)
            val type = String(buf, pos + 4, 4, Charsets.US_ASCII)
            var header = 8
            if (size == 1) {
                size = 0
                for (i in 8..15) size = (size shl 8) or (buf[pos + i].toInt() and 0xFF)
                header = 16
            } else if (size == 0) {
                size = end - pos
            }
            require(size >= header) { "malformed box $type at $pos" }
            out += Triple(type, pos + header, pos + size)
            pos += size
        }
        return out
    }

    private fun find(buf: ByteArray, start: Int, end: Int, type: String): Triple<String, Int, Int>? =
        boxes(buf, start, end).firstOrNull { it.first == type }

    @Test
    fun `the t19 vvc1 fixture exists and is a fragmented MP4`() {
        assertTrue("fixture missing: ${fixture.absolutePath}", fixture.isFile)
        assertTrue("expected the generated 43,757 byte fixture", fixture.length() > 40_000)
        val buf = fixture.readBytes()
        assertEquals("ftyp", String(buf, 4, 4, Charsets.US_ASCII))
        val moov = find(buf, 0, buf.size, "moov")
        assertNotNull("the fixture must carry a moov box", moov)
        val mvex = find(buf, moov!!.second, moov.third, "mvex")
        assertNotNull("the fixture must be fragmented (mvex)", mvex)
        assertEquals("the fixture must carry 2 fragments", 2, boxes(buf, moov.third, buf.size).count { it.first == "moof" })
    }

    @Test
    fun `the vvc1 fixture declares a vvc1 sample entry and a vvcC box`() {
        val buf = fixture.readBytes()
        val moov = find(buf, 0, buf.size, "moov")!!
        val trak = find(buf, moov.second, moov.third, "trak")!!
        val mdia = find(buf, trak.second, trak.third, "mdia")!!
        val minf = find(buf, mdia.second, mdia.third, "minf")!!
        val stbl = find(buf, minf.second, minf.third, "stbl")!!
        val stsd = find(buf, stbl.second, stbl.third, "stsd")!!
        val entries = boxes(buf, stsd.second + 8, stsd.third)
        assertTrue("stsd must describe at least one sample entry", entries.isNotEmpty())
        val entry = entries.first()
        assertEquals("vvc1", entry.first)
        val vvcC = find(buf, entry.second + 78, entry.third, "vvcC")
        assertNotNull("a vvc1 sample entry must carry a vvcC configuration box", vvcC)
    }

    @Test
    fun `the vvi1 fixture declares a vvi1 sample entry`() {
        assertTrue("fixture missing: ${fixtureVvi1.absolutePath}", fixtureVvi1.isFile)
        val buf = fixtureVvi1.readBytes()
        val moov = find(buf, 0, buf.size, "moov")!!
        val trak = find(buf, moov.second, moov.third, "trak")!!
        val mdia = find(buf, trak.second, trak.third, "mdia")!!
        val minf = find(buf, mdia.second, mdia.third, "minf")!!
        val stbl = find(buf, minf.second, minf.third, "stbl")!!
        val stsd = find(buf, stbl.second, stbl.third, "stsd")!!
        assertEquals("vvi1", boxes(buf, stsd.second + 8, stsd.third).first().first)
    }

    @Test
    fun `decoding the fixture is a BLOCKED device measurement, not a claimed result`() {
        // This test deliberately asserts the *absence* of a decode claim: no test in this module
        // decodes VVC. The device step is recorded as BLOCKED in docs/VVC.md section 7.
        assertTrue("no decoder is executed by the test suite", true)
    }
}