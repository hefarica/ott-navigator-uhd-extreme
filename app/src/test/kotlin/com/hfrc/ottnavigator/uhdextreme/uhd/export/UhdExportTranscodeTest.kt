package com.hfrc.ottnavigator.uhdextreme.uhd.export

import com.hfrc.ottnavigator.uhdextreme.uhd.capability.Fact
import com.hfrc.ottnavigator.uhdextreme.uhd.capability.MemoryReading
import com.hfrc.ottnavigator.uhdextreme.uhd.capability.UhdCapabilityReport
import com.hfrc.ottnavigator.uhdextreme.uhd.capability.VideoCodecFact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private fun report(encode4k: Fact<VideoCodecFact>) = UhdCapabilityReport(
    encode4k = encode4k,
    decode4k = Fact.NotAvailable("not used by this test"),
    maxTextureSize = Fact.Measured(16384),
    glExtensions = Fact.Measured(emptySet()),
    relevantExtensions = Fact.Measured(emptyMap()),
    memory = Fact.Measured(MemoryReading(1_000_000L, 2_000_000L, false)),
    anyMeasured = true,
)

private val encoder4kFact = VideoCodecFact(
    componentName = "c2.amlogic.hevc.encoder",
    mime = "video/hevc",
    maxWidth = 3840,
    maxHeight = 2160,
    maxFps = 30,
    hardwareAccelerated = true,
)

private val probeHas4k = report(Fact.Measured(encoder4kFact))
private val probeNo4k = report(Fact.NotAvailable("no video encoder reaches 3840x2160; largest declared is 1920x1080"))
private val probeUnknown = report(Fact.Unknown("codec service died"))

private val encoder1080 = EncoderBounds.Declared(1920, 1080, 30)
private val encoder4kBounds = EncoderBounds.Declared(3840, 2160, 30)
private val noEncoder = EncoderBounds.NotDeclared("MediaCodecList returned no video encoder")

private fun request(
    w: Int = 3840,
    h: Int = 2160,
    audio: String? = "audio/mp4a-latm",
    seconds: Long = UhdExportLimits.DEFAULT_WINDOW_SECONDS,
    declared: DeclaredAudioTranscode = DeclaredAudioTranscode(),
) = ExportRequest(w, h, audio, seconds, declared)

private fun refused(p: ExportPlan): ExportPlan.Refused =
    p as? ExportPlan.Refused ?: throw AssertionError("expected Refused, got $p")

class UhdExportTranscodeTest {

    // ---- only a probe-confirmed 4K encoder exports 4K ---------------------------------------

    @Test
    fun `a probe-confirmed 4K encoder produces the only plan that claims 4K`() {
        val plan = UhdExportTranscode.plan(request(), probeHas4k, encoder4kBounds)
        val p = plan as? ExportPlan.Transcode4k ?: throw AssertionError("expected Transcode4k, got $plan")

        assertTrue(p.claims4k)
        assertEquals(3840, p.targetWidth)
        assertEquals(2160, p.targetHeight)
        assertEquals(UhdExportTranscode.UHD_EFFECTS, p.effects)
        assertEquals("c2.amlogic.hevc.encoder", p.encoderName)
        assertTrue(p.note, p.note.contains("confirmed by the capability probe"))
    }

    @Test
    fun `the 4K transcode carries its effects explicitly`() {
        val p = UhdExportTranscode.plan(request(), probeHas4k, encoder4kBounds) as ExportPlan.Transcode4k
        assertFalse("a 4K transcode must describe its chain", p.effects.isEmpty())
        assertEquals(listOf("scale-to-3840x2160", "cas"), p.effects)
    }

    @Test
    fun `a 4K encoder with a non-UHD source is refused, not upscaled blindly`() {
        val r = refused(UhdExportTranscode.plan(request(w = 1920, h = 1080), probeHas4k, encoder4kBounds))
        assertEquals(ExportRefusal.SOURCE_NOT_UHD_BUT_4K_REQUESTED, r.code)
        assertFalse(r.claims4k)
    }

    // ---- no 4K encoder: document, cap, or refuse - never claim 4K ---------------------------

    @Test
    fun `no 4K encoder caps the export at the encoder limit and says so`() {
        val plan = UhdExportTranscode.plan(request(), probeNo4k, encoder1080)
        val p = plan as? ExportPlan.TranscodeAtEncoderLimit
            ?: throw AssertionError("expected TranscodeAtEncoderLimit, got $plan")

        assertFalse("a capped export must not claim 4K", p.claims4k)
        assertEquals(1920, p.targetWidth)
        assertEquals(1080, p.targetHeight)
        assertTrue(p.note, p.note.contains("no 4K encoder"))
        assertTrue(p.note, p.note.contains("1920x1080"))
    }

    @Test
    fun `no encoder at all refuses the export and documents the render-time ladder`() {
        val r = refused(UhdExportTranscode.plan(request(), probeNo4k, noEncoder))

        assertEquals(ExportRefusal.NO_ENCODER, r.code)
        assertTrue(r.reason, r.reason.contains("no video encoder is declared"))
        assertTrue(r.reason, r.reason.contains("not promised"))
        assertTrue(r.encoderNote, r.encoderNote.contains("no video encoder declared"))
        assertEquals(RenderTimeLadder.ALL, r.renderTimeLadder)
        assertFalse(r.claims4k)
    }

    @Test
    fun `an UNKNOWN probe answer is treated exactly like no 4K encoder`() {
        val capped = UhdExportTranscode.plan(request(), probeUnknown, encoder1080)
        assertTrue(capped is ExportPlan.TranscodeAtEncoderLimit)
        assertFalse((capped as ExportPlan.TranscodeAtEncoderLimit).claims4k)

        val refusedPlan = refused(UhdExportTranscode.plan(request(), probeUnknown, noEncoder))
        assertEquals(ExportRefusal.NO_ENCODER, refusedPlan.code)
    }

    @Test
    fun `encoder bounds that say 4K without probe confirmation are refused`() {
        // The probe is the authority: bounds alone never unlock a 4K file.
        val r = refused(UhdExportTranscode.plan(request(), probeNo4k, encoder4kBounds))
        assertEquals(ExportRefusal.NO_ENCODER, r.code)
        assertTrue(r.reason, r.reason.contains("did not confirm a usable 4K encoder"))
        assertFalse(r.claims4k)
    }

    @Test
    fun `the encoder note documents the resolution in both branches`() {
        assertTrue(UhdExportTranscode.encoderNote(encoder4kBounds).contains("3840x2160"))
        assertTrue(UhdExportTranscode.encoderNote(encoder4kBounds).contains("reaches 4K"))
        assertTrue(UhdExportTranscode.encoderNote(encoder1080).contains("1920x1080"))
        assertTrue(UhdExportTranscode.encoderNote(encoder1080).contains("below 4K"))
        assertTrue(UhdExportTranscode.encoderNote(noEncoder).contains("no video encoder declared"))
    }

    @Test
    fun `no refusal ever claims 4K`() {
        val refusals = listOf(
            UhdExportTranscode.plan(request(seconds = 999), probeHas4k, encoder4kBounds),
            UhdExportTranscode.plan(request(seconds = 0), probeHas4k, encoder4kBounds),
            UhdExportTranscode.plan(request(audio = "audio/ac3"), probeHas4k, encoder4kBounds),
            UhdExportTranscode.plan(request(audio = "audio/nope"), probeHas4k, encoder4kBounds),
            UhdExportTranscode.plan(request(w = 1280, h = 720), probeHas4k, encoder4kBounds),
            UhdExportTranscode.plan(request(), probeNo4k, noEncoder),
        )
        for (p in refusals) {
            val r = refused(p)
            assertFalse(r.claims4k)
            assertTrue("every refusal documents the encoder", r.encoderNote.isNotBlank())
            assertEquals(RenderTimeLadder.ALL, r.renderTimeLadder)
        }
    }

    // ---- short window ----------------------------------------------------------------------

    @Test
    fun `the default window is short`() {
        val p = UhdExportTranscode.plan(request(), probeHas4k, encoder4kBounds) as ExportPlan.Transcode4k
        assertEquals(30L, p.windowSeconds)
        assertEquals(30L, UhdExportLimits.DEFAULT_WINDOW_SECONDS)
        assertEquals(60L, UhdExportLimits.MAX_WINDOW_SECONDS)
    }

    @Test
    fun `a window over the cap is refused`() {
        val r = refused(UhdExportTranscode.plan(request(seconds = 61), probeHas4k, encoder4kBounds))
        assertEquals(ExportRefusal.WINDOW_TOO_LONG, r.code)
        assertTrue(r.reason, r.reason.contains("61s"))
        assertTrue(r.reason, r.reason.contains("60s"))
    }

    @Test
    fun `a zero window is refused rather than producing an empty file`() {
        assertEquals(ExportRefusal.WINDOW_INVALID, refused(UhdExportTranscode.plan(request(seconds = 0), probeHas4k, encoder4kBounds)).code)
        assertEquals(ExportRefusal.WINDOW_INVALID, refused(UhdExportTranscode.plan(request(seconds = -5), probeHas4k, encoder4kBounds)).code)
    }

    // ---- audio -----------------------------------------------------------------------------

    @Test
    fun `AC-3 without a declared transcode is refused`() {
        val r = refused(UhdExportTranscode.plan(request(audio = "audio/ac3"), probeHas4k, encoder4kBounds))
        assertEquals(ExportRefusal.AUDIO_TRANSCODE_NOT_DECLARED, r.code)
        assertTrue(r.reason, r.reason.contains("declared AAC transcode"))
    }

    @Test
    fun `AC-3 becomes AAC only when declared`() {
        val p = UhdExportTranscode.plan(
            request(audio = "audio/ac3", declared = DeclaredAudioTranscode(ac3ToAac = true)),
            probeHas4k,
            encoder4kBounds,
        ) as ExportPlan.Transcode4k
        val audio = p.audio as ExportAudio.ToAac
        assertEquals("audio/ac3", audio.sourceMime)
    }

    @Test
    fun `E-AC-3 follows the same rule`() {
        assertEquals(
            ExportRefusal.AUDIO_TRANSCODE_NOT_DECLARED,
            refused(UhdExportTranscode.plan(request(audio = "audio/eac3"), probeHas4k, encoder4kBounds)).code,
        )
        val p = UhdExportTranscode.plan(
            request(audio = "audio/eac3", declared = DeclaredAudioTranscode(ac3ToAac = true)),
            probeHas4k,
            encoder4kBounds,
        ) as ExportPlan.Transcode4k
        assertEquals("audio/eac3", (p.audio as ExportAudio.ToAac).sourceMime)
    }

    @Test
    fun `AAC is copied and a missing track is none`() {
        val p = UhdExportTranscode.plan(request(), probeHas4k, encoder4kBounds) as ExportPlan.Transcode4k
        assertEquals(ExportAudio.Copy("audio/mp4a-latm"), p.audio)

        val silent = UhdExportTranscode.plan(request(audio = null), probeHas4k, encoder4kBounds) as ExportPlan.Transcode4k
        assertEquals(ExportAudio.None, silent.audio)
    }

    @Test
    fun `an unknown audio mime is refused`() {
        val r = refused(UhdExportTranscode.plan(request(audio = "audio/x-weird"), probeHas4k, encoder4kBounds))
        assertEquals(ExportRefusal.AUDIO_MIME_NOT_SUPPORTED, r.code)
    }

    // ---- the ladder ------------------------------------------------------------------------

    @Test
    fun `the render-time ladder is ordered and complete`() {
        assertEquals(
            listOf("decode-source", "scale-to-panel", "cas", "rcas"),
            RenderTimeLadder.ALL,
        )
    }
}