package com.hfrc.ottnavigator.uhdextreme.uhd.remux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

private val encoder4k = EncoderResolution.Declared(3840, 2160)
private val encoder1080 = EncoderResolution.Declared(1920, 1080)
private val noEncoder = EncoderResolution.NotDeclared("no video encoder declared")

private fun request(
    container: SourceContainer = SourceContainer.TS,
    video: String = "video/hevc",
    width: Int = 1920,
    height: Int = 1080,
    audio: String? = "audio/mp4a-latm",
    startMs: Long = 0,
    seconds: Long = RemuxLimits.DEFAULT_WINDOW_SECONDS,
    bitrate: Long? = 8_000_000,
    declared: DeclaredTranscode = DeclaredTranscode(),
    encoder: EncoderResolution = encoder4k,
) = RemuxRequest(
    sourceContainer = container,
    sourceVideoMime = video,
    sourceWidth = width,
    sourceHeight = height,
    sourceAudioMime = audio,
    windowStartMs = startMs,
    windowSeconds = seconds,
    sourceBitrateBps = bitrate,
    declaredTranscode = declared,
    videoEncoder = encoder,
)

private fun ready(r: RemuxPlan): ReadyPlan = r as? ReadyPlan ?: throw AssertionError("expected ReadyPlan, got $r")
private fun refused(r: RemuxPlan): RefusedPlan = r as? RefusedPlan ?: throw AssertionError("expected RefusedPlan, got $r")

class UhdRemuxWindowTest {

    // ---- Transformer without effects; video passthrough ------------------------------------

    @Test
    fun `the planned transformer config never carries effects`() {
        val plan = ready(UhdRemuxWindow.plan(request()))
        assertEquals(emptyList<String>(), plan.config.effects)
        assertFalse(plan.config.hasEffects)
        assertEquals("fmp4", plan.config.muxerFormat)
        assertTrue(plan.videoPassthrough)
    }

    @Test
    fun `the config type refuses any effect`() {
        val bad = runCatching {
            TransformerConfig(
                outputContainer = OutputContainer.FMP4,
                clippingStartMs = 0,
                clippingEndMs = 120_000,
                audioPolicy = AudioPolicy.NoAudio,
                effects = listOf("cas"),
            )
        }
        assertTrue("an effect must be impossible in a passthrough export", bad.isFailure)
    }

    @Test
    fun `every passthrough-capable video mime is copied, and only those`() {
        for (mime in listOf("video/avc", "video/hevc", "video/av01", "video/x-vnd.on2.vp9")) {
            val plan = ready(UhdRemuxWindow.plan(request(video = mime)))
            assertTrue("$mime must be accepted as passthrough", plan.videoPassthrough)
        }
        val refusedPlan = refused(UhdRemuxWindow.plan(request(video = "video/mpeg2")))
        assertEquals(RefusalCode.VIDEO_TRANSCODE_FORBIDDEN, refusedPlan.code)
    }

    @Test
    fun `asking for a video re-encode is refused`() {
        val r = refused(UhdRemuxWindow.plan(request(declared = DeclaredTranscode(video = true))))
        assertEquals(RefusalCode.VIDEO_TRANSCODE_FORBIDDEN, r.code)
        assertTrue(r.reason, r.reason.contains("passthrough only"))
    }

    @Test
    fun `all four source containers become fMP4`() {
        for (c in SourceContainer.values()) {
            val plan = ready(UhdRemuxWindow.plan(request(container = c)))
            assertSame(OutputContainer.FMP4, plan.config.outputContainer)
        }
    }

    // ---- the window: 120 s default, 600 s nominal -------------------------------------------

    @Test
    fun `the default window is 120 s`() {
        val plan = ready(UhdRemuxWindow.plan(request()))
        assertEquals(120L, plan.windowSeconds)
        assertEquals(0L, plan.config.clippingStartMs)
        assertEquals(120_000L, plan.config.clippingEndMs)
        assertEquals(120L, RemuxLimits.DEFAULT_WINDOW_SECONDS)
    }

    @Test
    fun `a window longer than 600 s is refused, not silently truncated`() {
        val r = refused(UhdRemuxWindow.plan(request(seconds = 601)))
        assertEquals(RefusalCode.WINDOW_TOO_LONG, r.code)
        assertTrue(r.reason, r.reason.contains("601s"))
        assertTrue(r.reason, r.reason.contains("600s"))
    }

    @Test
    fun `600 s is accepted when the size budget allows it`() {
        // 600 s at 1 Mbit/s = 75 MB, far under the 2 GB binding budget.
        val plan = ready(UhdRemuxWindow.plan(request(seconds = 600, bitrate = 1_000_000)))
        assertEquals(600L, plan.windowSeconds)
    }

    @Test
    fun `the clipping window follows the requested start`() {
        val plan = ready(UhdRemuxWindow.plan(request(startMs = 30_000, seconds = 60)))
        assertEquals(30_000L, plan.config.clippingStartMs)
        assertEquals(90_000L, plan.config.clippingEndMs)
    }

    // ---- the byte budget: 2 GB binding, 8 GB hard -------------------------------------------

    @Test
    fun `a plan over the 2 GB binding budget is refused`() {
        // 60 s at 300 Mbit/s = 2.25 GB.
        val r = refused(UhdRemuxWindow.plan(request(seconds = 60, bitrate = 300_000_000)))
        assertEquals(RefusalCode.SIZE_OVER_BINDING_LIMIT, r.code)
        assertTrue(r.reason, r.reason.contains(RemuxLimits.BINDING_MAX_BYTES.toString()))
    }

    @Test
    fun `a plan over the 8 GB hard ceiling is refused with the hard code`() {
        // 60 s at 1.2 Gbit/s = 9 GB.
        val r = refused(UhdRemuxWindow.plan(request(seconds = 60, bitrate = 1_200_000_000)))
        assertEquals(RefusalCode.SIZE_OVER_HARD_LIMIT, r.code)
        assertTrue(r.reason, r.reason.contains(RemuxLimits.HARD_MAX_BYTES.toString()))
    }

    @Test
    fun `the limits are exactly 2 GiB binding and 8 GiB hard`() {
        assertEquals(120L, RemuxLimits.DEFAULT_WINDOW_SECONDS)
        assertEquals(600L, RemuxLimits.NOMINAL_MAX_WINDOW_SECONDS)
        assertEquals(2L * 1024 * 1024 * 1024, RemuxLimits.BINDING_MAX_BYTES)
        assertEquals(8L * 1024 * 1024 * 1024, RemuxLimits.HARD_MAX_BYTES)
    }

    @Test
    fun `no bitrate means the budget cannot be enforced, so the plan is refused`() {
        val r = refused(UhdRemuxWindow.plan(request(bitrate = null)))
        assertEquals(RefusalCode.SIZE_UNKNOWN, r.code)
        assertTrue(r.reason, r.reason.contains("cannot be enforced"))

        val zero = refused(UhdRemuxWindow.plan(request(bitrate = 0)))
        assertEquals(RefusalCode.SIZE_UNKNOWN, zero.code)
    }

    @Test
    fun `the estimate is bitrate over eight times the window`() {
        val plan = ready(UhdRemuxWindow.plan(request(seconds = 100, bitrate = 8_000_000)))
        assertEquals(100_000_000L, plan.estimatedBytes)
    }

    @Test
    fun `a ready plan can never exceed the binding budget`() {
        val bad = runCatching {
            ReadyPlan(
                config = TransformerConfig(OutputContainer.FMP4, 0, 1000, AudioPolicy.NoAudio),
                windowSeconds = 120,
                estimatedBytes = RemuxLimits.BINDING_MAX_BYTES + 1,
                audioPolicy = AudioPolicy.NoAudio,
                videoEncoder = encoder4k,
                preservesSourceResolution = true,
                resolutionNote = "x",
            )
        }
        assertTrue(bad.isFailure)
    }

    // ---- audio: nothing is transcoded silently ---------------------------------------------

    @Test
    fun `AC-3 without a declared transcode is refused`() {
        val r = refused(UhdRemuxWindow.plan(request(audio = "audio/ac3")))
        assertEquals(RefusalCode.AUDIO_TRANSCODE_NOT_DECLARED, r.code)
        assertTrue(r.reason, r.reason.contains("never done silently"))
    }

    @Test
    fun `E-AC-3 without a declared transcode is refused too`() {
        val r = refused(UhdRemuxWindow.plan(request(audio = "audio/eac3")))
        assertEquals(RefusalCode.AUDIO_TRANSCODE_NOT_DECLARED, r.code)
    }

    @Test
    fun `AC-3 becomes AAC only when the transcode is declared`() {
        val plan = ready(
            UhdRemuxWindow.plan(request(audio = "audio/ac3", declared = DeclaredTranscode(audioAc3ToAac = true))),
        )
        val policy = plan.audioPolicy as AudioPolicy.TranscodeToAac
        assertEquals("audio/ac3", policy.sourceMime)
        assertEquals(policy, plan.config.audioPolicy)
    }

    @Test
    fun `AAC is copied, not transcoded`() {
        val plan = ready(UhdRemuxWindow.plan(request(audio = "audio/mp4a-latm")))
        assertEquals(AudioPolicy.Copy("audio/mp4a-latm"), plan.audioPolicy)
    }

    @Test
    fun `a missing audio track is allowed and reported as no audio`() {
        val plan = ready(UhdRemuxWindow.plan(request(audio = null)))
        assertSame(AudioPolicy.NoAudio, plan.audioPolicy)
    }

    @Test
    fun `an unknown audio mime is refused, never guessed`() {
        val r = refused(UhdRemuxWindow.plan(request(audio = "audio/x-unknown")))
        assertEquals(RefusalCode.AUDIO_MIME_NOT_SUPPORTED, r.code)
    }

    // ---- 4K: a copy preserves it, an encode is never promised --------------------------------

    @Test
    fun `a 4K source with no declared encoder still preserves 4K through the copy`() {
        val plan = ready(UhdRemuxWindow.plan(request(width = 3840, height = 2160, encoder = noEncoder)))
        assertTrue(plan.preservesSourceResolution)
        val enc = plan.videoEncoder as EncoderResolution.NotDeclared
        assertEquals("no video encoder declared", enc.reason)
        assertTrue(plan.resolutionNote, plan.resolutionNote.contains("no encoded 4K is promised"))
        assertTrue(plan.resolutionNote, plan.resolutionNote.contains("none is needed for a copy"))
    }

    @Test
    fun `a 4K source on a 1080p encoder documents the encoder limit`() {
        val plan = ready(UhdRemuxWindow.plan(request(width = 3840, height = 2160, encoder = encoder1080)))
        assertTrue(plan.resolutionNote, plan.resolutionNote.contains("1920x1080"))
        assertTrue(plan.resolutionNote, plan.resolutionNote.contains("no encoded 4K is promised"))
    }

    @Test
    fun `a 4K encoder is documented when it exists`() {
        val plan = ready(UhdRemuxWindow.plan(request(width = 3840, height = 2160, encoder = encoder4k)))
        assertTrue(plan.resolutionNote, plan.resolutionNote.contains("device encoder also declares 4K"))
        assertTrue((plan.videoEncoder as EncoderResolution.Declared).reachesUhd)
    }

    @Test
    fun `there is no path that promises an encoded 4K file`() {
        // Video transcode is refused outright, so a 4K *encode* can never be planned.
        val refusedPlan = refused(UhdRemuxWindow.plan(request(width = 3840, height = 2160, declared = DeclaredTranscode(video = true))))
        assertEquals(RefusalCode.VIDEO_TRANSCODE_FORBIDDEN, refusedPlan.code)
        // And a declared encoder that cannot reach 4K is reported as such.
        assertFalse(encoder1080.reachesUhd)
    }

    @Test
    fun `remuxing is explicitly not the playback path`() {
        assertTrue(RemuxUsage.NOT_THE_PLAYBACK_PATH)
    }
}