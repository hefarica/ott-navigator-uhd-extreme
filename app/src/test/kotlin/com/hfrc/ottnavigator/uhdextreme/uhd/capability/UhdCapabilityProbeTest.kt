package com.hfrc.ottnavigator.uhdextreme.uhd.capability

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.ColorClass
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.SourceBand
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPolicyInput
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresentationPolicy
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresented

private fun codec(
    name: String = "c2.test.video.encoder",
    mime: String = "video/avc",
    w: Int = 3840,
    h: Int = 2160,
    fps: Int = 30,
    hw: Boolean = true,
) = VideoCodecFact(name, mime, w, h, fps, hw)

private class Codecs(
    private val encoders: List<VideoCodecFact> = emptyList(),
    private val decoders: List<VideoCodecFact> = emptyList(),
) : CodecSource {
    override fun videoEncoders() = encoders
    override fun videoDecoders() = decoders
}

private class ThrowingCodecs : CodecSource {
    override fun videoEncoders(): List<VideoCodecFact> = throw IllegalStateException("codec service died")
    override fun videoDecoders(): List<VideoCodecFact> = emptyList()
}

private fun probe(
    codecs: CodecSource = Codecs(),
    gl: GlFacts = GlFacts(16384, setOf(RelevantGlExtensions.FLOAT_COLOR_BUFFER)),
    mem: MemoryFacts = MemoryFacts(1_000_000_000L, 2_000_000_000L, false),
) = UhdCapabilityProbe(codecs, GlSource { gl }, MemorySource { mem })

class UhdCapabilityProbeTest {

    // ---- video encoders: 4K is a measured declaration, not a projection ---------------------

    @Test
    fun `a declared 4K encoder is measured with its own bounds`() {
        val r = probe(Codecs(encoders = listOf(codec(w = 3840, h = 2160, fps = 60)))).probe()

        val measured = r.encode4k as Fact.Measured
        assertEquals(3840, measured.value.maxWidth)
        assertEquals(2160, measured.value.maxHeight)
        assertEquals(60, measured.value.maxFps)
        assertTrue(measured.value.hardwareAccelerated)
        assertTrue(r.anyMeasured)
    }

    @Test
    fun `the largest declared encoder wins`() {
        val r = probe(
            Codecs(encoders = listOf(codec(name = "small", w = 1920, h = 1080), codec(name = "big", w = 3840, h = 2160))),
        ).probe()

        assertEquals("big", (r.encode4k as Fact.Measured).value.componentName)
    }

    @Test
    fun `an encoder that only reaches 1080p is N-D and names the largest it declares`() {
        val r = probe(Codecs(encoders = listOf(codec(w = 1920, h = 1080)))).probe()

        val na = r.encode4k as Fact.NotAvailable
        assertTrue(na.reason, na.reason.contains("no video encoder reaches 3840x2160"))
        assertTrue(na.reason, na.reason.contains("1920x1080"))
        assertNull("N/D must not expose a value", r.encode4k.valueOrNull())
    }

    @Test
    fun `no encoder at all is N-D, never a zero`() {
        val r = probe(Codecs(encoders = emptyList())).probe()

        assertTrue(r.encode4k is Fact.NotAvailable)
        assertFalse("an absent encoder is not a measurement", r.encode4k.isMeasured())
        assertNull(r.encode4k.valueOrNull())
    }

    @Test
    fun `decode-only is distinguishable from encode 4K`() {
        // The device decodes 4K but has no 4K encoder: exactly the sticks' situation.
        val r = probe(Codecs(encoders = emptyList(), decoders = listOf(codec(name = "c2.amlogic.hevc.decoder", mime = "video/hevc")))).probe()

        assertTrue("a 4K decoder is measured", r.decode4k is Fact.Measured)
        assertEquals("c2.amlogic.hevc.decoder", (r.decode4k as Fact.Measured).value.componentName)
        assertTrue("no encoder means encode 4K is N/D", r.encode4k is Fact.NotAvailable)
    }

    @Test
    fun `an unreadable codec list is UNKNOWN, not an absence`() {
        val r = probe(ThrowingCodecs()).probe()

        val unknown = r.encode4k as Fact.Unknown
        assertTrue(unknown.reason, unknown.reason.contains("codec service died") || unknown.reason.contains("IllegalStateException"))
        assertFalse(r.encode4k.isMeasured())
    }

    // ---- GL: maxTextureSize and the relevant extensions -----------------------------------

    @Test
    fun `maxTextureSize is measured when the driver reports it`() {
        val r = probe(gl = GlFacts(16384, emptySet())).probe()

        assertEquals(16384, (r.maxTextureSize as Fact.Measured).value)
    }

    @Test
    fun `a driver that reports zero texture size is UNKNOWN, never 0`() {
        val r = probe(gl = GlFacts(0, emptySet())).probe()

        assertTrue(r.maxTextureSize is Fact.Unknown)
        assertNull("a zero must not survive as a value", r.maxTextureSize.valueOrNull())
    }

    @Test
    fun `no GL context is UNKNOWN with a reason`() {
        val r = probe(gl = GlFacts(null, null)).probe()

        val unknown = r.maxTextureSize as Fact.Unknown
        assertTrue(unknown.reason, unknown.reason.contains("no current GL context"))
        assertTrue(r.glExtensions is Fact.Unknown)
        assertTrue(r.relevantExtensions is Fact.Unknown)
    }

    @Test
    fun `the relevant extension list is reported per extension`() {
        val r = probe(
            gl = GlFacts(
                8192,
                setOf(RelevantGlExtensions.FLOAT_COLOR_BUFFER, RelevantGlExtensions.ANISOTROPIC, "GL_OES_egl_image"),
            ),
        ).probe()

        val map = (r.relevantExtensions as Fact.Measured).value
        assertEquals(RelevantGlExtensions.ALL.size, map.size)
        assertEquals(true, map[RelevantGlExtensions.FLOAT_COLOR_BUFFER])
        assertEquals(true, map[RelevantGlExtensions.ANISOTROPIC])
        assertEquals("an extension the driver did not list is false, not unknown", false, map[RelevantGlExtensions.YUV_TARGET])
    }

    @Test
    fun `an empty extension set is a real measurement`() {
        val r = probe(gl = GlFacts(4096, emptySet())).probe()

        assertEquals(emptySet<String>(), (r.glExtensions as Fact.Measured).value)
        assertTrue((r.relevantExtensions as Fact.Measured).value.values.none { it })
    }

    // ---- memory ---------------------------------------------------------------------------

    @Test
    fun `memory is measured in bytes with the low-memory flag`() {
        val r = probe(mem = MemoryFacts(500_000_000L, 2_000_000_000L, true)).probe()

        val m = (r.memory as Fact.Measured).value
        assertEquals(500_000_000L, m.freeBytes)
        assertEquals(2_000_000_000L, m.totalBytes)
        assertTrue(m.lowMemory)
    }

    @Test
    fun `unreadable memory is UNKNOWN, never 0`() {
        val r = probe(mem = MemoryFacts(null, null, null, error = "ActivityManager unavailable")).probe()

        val unknown = r.memory as Fact.Unknown
        assertTrue(unknown.reason, unknown.reason.contains("ActivityManager unavailable"))
        assertNull(r.memory.valueOrNull())
    }

    @Test
    fun `negative memory is UNKNOWN rather than a value`() {
        val r = probe(mem = MemoryFacts(-1L, 2_000_000_000L, false)).probe()

        assertTrue(r.memory is Fact.Unknown)
    }

    // ---- the report never claims a capability --------------------------------------------

    @Test
    fun `a completely unreadable device reports no measurement at all`() {
        val r = UhdCapabilityProbe(
            ThrowingCodecs(),
            GlSource { GlFacts(null, null, error = "no EGL context") },
            MemorySource { MemoryFacts(null, null, null, error = "no service") },
        ).probe()

        assertFalse("nothing was measured, so the report must say so", r.anyMeasured)
        for (f in listOf(r.encode4k, r.decode4k, r.maxTextureSize, r.glExtensions, r.relevantExtensions, r.memory)) {
            assertFalse(f.isMeasured())
            assertNull(f.valueOrNull())
            assertNotNull("every unmeasured fact carries a reason", reasonOf(f))
        }
    }

    @Test
    fun `the report exposes no pass or supported boolean`() {
        val members = UhdCapabilityReport::class.java.methods.map { it.name.lowercase() }
        for (forbidden in listOf("pass", "supported", "can4k", "cando4k", "canexport")) {
            assertTrue(
                "UhdCapabilityReport must not expose a '$forbidden' member; found $members",
                members.none { it == "get$forbidden" || it == forbidden },
            )
        }
        // The only capability answers are the Fact-typed properties.
        val encoded = (probe(Codecs(encoders = listOf(codec()))).probe().encode4k)
        assertTrue(encoded is Fact.Measured)
    }

    @Test
    fun `a 4K encoder does not carry any visual claim`() {
        val r = probe(Codecs(encoders = listOf(codec(w = 3840, h = 2160)))).probe()
        // The report is facts only: its text never asserts a rendered result.
        val text = listOf(r.encode4k, r.decode4k, r.maxTextureSize, r.glExtensions, r.relevantExtensions, r.memory)
            .joinToString(" ") { it.toString() }
        assertFalse("the report must not claim a PASS", text.contains("PASS"))
        assertFalse("the report must not claim visual success", text.contains("upscaled") || text.contains("4K ready"))
    }

    private fun reasonOf(f: Fact<*>): String? = when (f) {
        is Fact.Unknown -> f.reason
        is Fact.NotAvailable -> f.reason
        is Fact.Measured -> null
    }

    @Test
    fun `the probe reports viewport and real FBO formats`() {
        val checks = listOf(
            FboCheck("RGBA8", 0x8058, 0x1908, 0x1401, 0x8CD5, true),
            FboCheck("RGBA1010102", 0x8059, 0x1908, 0x8368, 0x8CD6, false),
            FboCheck("R11F_G11F_B10F", 0x8C3A, 0x1907, 0x8C3B, 0x8CD6, false),
        )
        val r = probe(
            gl = GlFacts(
                maxTextureSize = 16383,
                extensions = setOf(RelevantGlExtensions.FLOAT_COLOR_BUFFER),
                maxViewportDims = listOf(16384, 16384),
                fbo4kChecks = checks,
                glVersion = "OpenGL ES 3.2 v1.r38p1",
            ),
        ).probe()

        assertEquals(listOf(16384, 16384), r.maxViewportDims.valueOrNull())
        assertEquals(3, r.fbo4k.valueOrNull()?.size)
        assertTrue(r.fbo4kSupported == true)
        assertEquals("RGBA8", r.fbo4kPreferred)
        assertEquals("OpenGL ES 3.2 v1.r38p1", r.glVersion)
    }

    @Test
    fun `all incomplete FBO formats report no 4K support`() {
        val r = probe(
            gl = GlFacts(
                maxTextureSize = 16383,
                extensions = emptySet(),
                maxViewportDims = listOf(16384, 16384),
                fbo4kChecks = listOf(
                    FboCheck("RGBA8", 0x8058, 0x1908, 0x1401, 0x8CD6, false),
                    FboCheck("RGBA1010102", 0x8059, 0x1908, 0x8368, 0x8CD6, false),
                    FboCheck("R11F_G11F_B10F", 0x8C3A, 0x1907, 0x8C3B, 0x8CD6, false),
                ),
            ),
        ).probe()

        assertFalse(r.fbo4kSupported == true)
        assertNull(r.fbo4kPreferred)
    }

    @Test
    fun `policy limits the canvas when the real 4K FBO is incomplete`() {
        val decision = UhdPresentationPolicy.decide(
            UhdPolicyInput(
                presented = UhdPresented(1920, 1080),
                band = SourceBand.B720,
                color = ColorClass.SDR,
                tunnelSupported = false,
                maxTextureSize = 16383,
                fbo4kSupported = false,
            ),
        )
        assertTrue(decision.canvasLimited)
        assertEquals(1920, decision.canvasWidth)
        assertEquals(1080, decision.canvasHeight)
        assertEquals(UhdPresentationPolicy.CAUSE_FBO_4K_INCOMPLETE, decision.canvasLimitedCause)
    }
}