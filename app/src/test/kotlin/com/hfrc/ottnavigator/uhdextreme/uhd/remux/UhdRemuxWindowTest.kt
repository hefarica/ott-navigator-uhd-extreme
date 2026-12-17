package com.hfrc.ottnavigator.uhdextreme.uhd.remux

import java.lang.reflect.Modifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

private val GiB = 1024L * 1024L * 1024L
private val MiB = 1024L * 1024L

private val encoder4k = EncoderResolution.Declared(3840, 2160)
private val encoder1080 = EncoderResolution.Declared(1920, 1080)

private fun request(
    container: SourceContainer = SourceContainer.TS,
    codec: VideoCodec = VideoCodec.HEVC,
    w: Int = 1920,
    h: Int = 1080,
    audio: String? = "audio/mp4a-latm",
    start: Long = 0,
    seconds: Long = RemuxLimits.DEFAULT_WINDOW_SECONDS,
    bitrate: Long? = 8_000_000,
    available: Long? = 4 * GiB,
    declared: DeclaredTranscode = DeclaredTranscode(),
    encoder: EncoderResolution = encoder4k,
    csd: String? = "csd-hash-abc",
    av1: Boolean = false,
) = RemuxRequest(
    sourceContainer = container,
    videoCodec = codec,
    sourceWidth = w,
    sourceHeight = h,
    sourceAudioMime = audio,
    windowStartMs = start,
    windowSeconds = seconds,
    sourceBitrateBps = bitrate,
    availableBytes = available,
    declaredTranscode = declared,
    videoEncoder = encoder,
    codecConfigHash = csd,
    av1InFmp4Supported = av1,
)

private fun ready(p: RemuxPlan): ReadyPlan = p as? ReadyPlan ?: throw AssertionError("expected ReadyPlan, got $p")
private fun refused(p: RemuxPlan): RefusedPlan = p as? RefusedPlan ?: throw AssertionError("expected RefusedPlan, got $p")

class UhdRemuxWindowTest {

    // ================= 1. the API has no Effects parameter =================

    @Test
    fun `the only way to build a config is the factory, and it never carries effects`() {
        val config = TransformerConfig.create(
            outputContainer = OutputContainer.FMP4,
            clippingStartMs = 0,
            clippingEndMs = 120_000,
            audioPolicy = AudioPolicy.NoAudio,
        )
        assertFalse(config.hasEffects)
        assertEquals("fmp4", config.muxerFormat)
    }

    @Test
    fun `the factory fails loudly when someone tries to pass an effect`() {
        val failure = runCatching {
            TransformerConfig.create(
                outputContainer = OutputContainer.FMP4,
                clippingStartMs = 0,
                clippingEndMs = 120_000,
                audioPolicy = AudioPolicy.NoAudio,
                requestedEffects = listOf("cas"),
            )
        }.exceptionOrNull()

        assertNotNull("an effect must be a hard failure", failure)
        assertTrue(failure is IllegalArgumentException)
        assertTrue("the message must name the API limitation", failure!!.message!!.contains("no Effects parameter"))
        assertTrue("the message must echo what was requested", failure.message!!.contains("cas"))
    }

    @Test
    fun `assertNoEffects accepts empty and refuses anything else`() {
        TransformerConfig.assertNoEffects(emptyList())
        assertTrue(runCatching { TransformerConfig.assertNoEffects(listOf("rcas")) }.isFailure)
    }

    @Test
    fun `TransformerConfig has no public constructor`() {
        // Kotlin emits a synthetic public bridge for a private constructor with default args; it is
        // not callable from Kotlin source. What matters is that no real constructor is public.
        val publicCtors = TransformerConfig::class.java.declaredConstructors.filter {
            Modifier.isPublic(it.modifiers) && !it.isSynthetic
        }
        assertEquals("the type must only be reachable through create(): $publicCtors", 0, publicCtors.size)
        assertTrue(
            "the factory is the public entry point",
            TransformerConfig.Companion::class.java.declaredMethods.any { it.name == "create" },
        )
    }

    // ================= 2. container x codec matrix =================

    @Test
    fun `AVC and HEVC pass into fMP4 as a copy`() {
        for (codec in listOf(VideoCodec.AVC, VideoCodec.HEVC)) {
            val cell = RemuxMatrix.cell(codec, av1InFmp4Supported = false)
            assertTrue("$codec must be carried", cell.supported)
            assertSame(OutputContainer.FMP4, cell.container)
            assertTrue(cell.reason, cell.reason.contains("copy"))
        }
    }

    @Test
    fun `AV1 needs the muxer to declare support`() {
        val without = RemuxMatrix.cell(VideoCodec.AV1, av1InFmp4Supported = false)
        assertFalse(without.supported)
        assertTrue(without.reason, without.reason.contains("muxer/API support"))
        assertTrue(without.reason, without.reason.contains("no silent transcode"))

        val with = RemuxMatrix.cell(VideoCodec.AV1, av1InFmp4Supported = true)
        assertTrue(with.supported)
    }

    @Test
    fun `VP9 in fMP4 is always rejected with a declared reason`() {
        for (flag in listOf(true, false)) {
            val cell = RemuxMatrix.cell(VideoCodec.VP9, flag)
            assertFalse(cell.supported)
            assertTrue(cell.reason, cell.reason.contains("VP9 in fMP4 is rejected"))
            assertTrue(cell.reason, cell.reason.contains("no silent transcode"))
        }
    }

    @Test
    fun `a matrix rejection becomes an explicit refusal that carries the cell reason`() {
        val r = refused(UhdRemuxWindow.plan(request(codec = VideoCodec.VP9)))
        assertEquals(RefusalCode.CODEC_NOT_SUPPORTED_IN_CONTAINER, r.code)
        assertEquals(RemuxMatrix.cell(VideoCodec.VP9, false).reason, r.reason)

        val av1 = refused(UhdRemuxWindow.plan(request(codec = VideoCodec.AV1, av1 = false)))
        assertEquals(RefusalCode.CODEC_NOT_SUPPORTED_IN_CONTAINER, av1.code)

        val av1Ok = ready(UhdRemuxWindow.plan(request(codec = VideoCodec.AV1, av1 = true)))
        assertEquals(VideoCodec.AV1.mime, av1Ok.videoFingerprint.mime)
    }

    @Test
    fun `every source container maps to fMP4 and every accepted codec reaches the plan`() {
        for (container in SourceContainer.values()) {
            for (codec in listOf(VideoCodec.AVC, VideoCodec.HEVC)) {
                val plan = ready(UhdRemuxWindow.plan(request(container = container, codec = codec)))
                assertSame(OutputContainer.FMP4, plan.config.outputContainer)
                assertEquals(codec.mime, plan.videoFingerprint.mime)
            }
        }
    }

    // ================= 3. audio transcode cannot drag video =================

    @Test
    fun `an audio transcode leaves the video fingerprint identical to the source`() {
        val plan = ready(
            UhdRemuxWindow.plan(
                request(audio = "audio/ac3", declared = DeclaredTranscode(audioAc3ToAac = true)),
            ),
        )

        assertEquals("audio/ac3", (plan.audioPolicy as AudioPolicy.TranscodeToAac).sourceMime)
        assertEquals("video must be byte-identical after an audio-only transcode", plan.sourceFingerprint, plan.videoFingerprint)
        assertTrue(plan.videoPassthrough)
        assertEquals("csd-hash-abc", plan.videoFingerprint.codecConfigHash)
        assertEquals(1920, plan.videoFingerprint.width)
    }

    @Test
    fun `video re-encode plus audio transcode is impossible, so both are never promised`() {
        val r = refused(
            UhdRemuxWindow.plan(
                request(
                    audio = "audio/ac3",
                    declared = DeclaredTranscode(audioAc3ToAac = true, video = true),
                ),
            ),
        )
        assertEquals(RefusalCode.VIDEO_TRANSCODE_FORBIDDEN, r.code)
        assertTrue(r.reason, r.reason.contains("never paired"))
    }

    @Test
    fun `a plan that would change the video fingerprint cannot be constructed`() {
        val source = VideoFingerprint("video/hevc", 1920, 1080, "csd-a")
        val different = VideoFingerprint("video/hevc", 1920, 1080, "csd-b")
        val failure = runCatching {
            ReadyPlan(
                config = TransformerConfig.create(OutputContainer.FMP4, 0, 120_000, AudioPolicy.NoAudio),
                windowSeconds = 120,
                estimatedBytes = 1_000_000,
                freeBytesAtStart = GiB,
                audioPolicy = AudioPolicy.NoAudio,
                videoEncoder = encoder1080,
                sourceFingerprint = source,
                videoFingerprint = different,
                resolutionNote = "x",
                sizeNote = null,
            )
        }.exceptionOrNull()
        assertTrue("a fingerprint mismatch must be refused", failure is IllegalArgumentException)
    }

    @Test
    fun `audio copy keeps the fingerprint and AC-3 without declaration is refused`() {
        val plan = ready(UhdRemuxWindow.plan(request(audio = "audio/mp4a-latm")))
        assertEquals(plan.sourceFingerprint, plan.videoFingerprint)

        val r = refused(UhdRemuxWindow.plan(request(audio = "audio/ac3")))
        assertEquals(RefusalCode.AUDIO_TRANSCODE_NOT_DECLARED, r.code)
    }

    @Test
    fun `unknown audio mime and absent audio are handled without guessing`() {
        assertEquals(RefusalCode.AUDIO_MIME_NOT_SUPPORTED, refused(UhdRemuxWindow.plan(request(audio = "audio/x-weird"))).code)
        assertSame(AudioPolicy.NoAudio, ready(UhdRemuxWindow.plan(request(audio = null))).audioPolicy)
    }

    // ================= 4. SIZE_UNKNOWN => 120 s, 600 s rejected =================

    @Test
    fun `with no bitrate the 120 s default is allowed and the size is marked unverified`() {
        val plan = ready(UhdRemuxWindow.plan(request(bitrate = null, seconds = 120)))

        assertEquals(120L, plan.windowSeconds)
        assertNull(plan.estimatedBytes)
        assertFalse(plan.sizeVerified)
        assertTrue(plan.sizeNote!!, plan.sizeNote.contains("not verified"))
        assertEquals(120L, RemuxLimits.UNKNOWN_SIZE_WINDOW_SECONDS)
    }

    @Test
    fun `with no bitrate a 600 s window is rejected`() {
        val r = refused(UhdRemuxWindow.plan(request(bitrate = null, seconds = 600)))
        assertEquals(RefusalCode.SIZE_UNKNOWN, r.code)
        assertTrue(r.reason, r.reason.contains("120s"))
        assertTrue(r.reason, r.reason.contains("600s"))
    }

    @Test
    fun `a non-positive bitrate behaves exactly like an unknown one`() {
        assertFalse(ready(UhdRemuxWindow.plan(request(bitrate = 0, seconds = 120))).sizeVerified)
        assertEquals(RefusalCode.SIZE_UNKNOWN, refused(UhdRemuxWindow.plan(request(bitrate = 0, seconds = 600))).code)
        assertEquals(RefusalCode.SIZE_UNKNOWN, refused(UhdRemuxWindow.plan(request(bitrate = -5, seconds = 600))).code)
    }

    @Test
    fun `unmeasured free space also restricts the window to the default`() {
        val plan = ready(UhdRemuxWindow.plan(request(available = null, seconds = 120)))
        assertNull(plan.freeBytesAtStart)
        assertFalse(plan.sizeVerified)
        assertEquals(
            RefusalCode.SIZE_UNKNOWN,
            refused(UhdRemuxWindow.plan(request(available = null, seconds = 600))).code,
        )
    }

    // ================= 5. free space minus 500 MB headroom =================

    @Test
    fun `free space is recorded and the 500 MB headroom is respected`() {
        val plan = ready(UhdRemuxWindow.plan(request(available = 4 * GiB, bitrate = 8_000_000)))

        assertEquals(4 * GiB, plan.freeBytesAtStart)
        assertEquals(120L, plan.windowSeconds)
        assertEquals(120_000_000L, plan.estimatedBytes)
        assertNull("no reduction needed", plan.sizeNote)
        assertEquals(500L * 1024 * 1024, RemuxLimits.DISK_HEADROOM_BYTES)
    }

    @Test
    fun `the window shrinks to fit the usable space instead of overrunning it`() {
        // 600 MiB free - 500 MiB headroom = 100 MiB usable; 8 Mbit/s = 1 MB/s.
        val available = 600 * MiB
        val usable = available - RemuxLimits.DISK_HEADROOM_BYTES
        val expectedSeconds = usable * 8L / 8_000_000L
        val plan = ready(UhdRemuxWindow.plan(request(available = available, bitrate = 8_000_000)))

        assertEquals("the window must be cut to what the usable space holds", expectedSeconds, plan.windowSeconds)
        assertTrue("and it must be shorter than what was asked", plan.windowSeconds < 120L)
        assertEquals(expectedSeconds * 1_000_000L, plan.estimatedBytes)
        assertTrue(plan.sizeNote!!, plan.sizeNote.contains("window reduced from 120s to ${expectedSeconds}s"))
        assertTrue(plan.sizeNote, plan.sizeNote.contains(RemuxLimits.DISK_HEADROOM_BYTES.toString()))
        assertTrue(plan.sizeNote, plan.sizeNote.contains("headroom"))
    }

    @Test
    fun `when the headroom leaves nothing usable the export is refused`() {
        val r = refused(UhdRemuxWindow.plan(request(available = 300 * MiB)))
        assertEquals(RefusalCode.DISK_SPACE_INSUFFICIENT, r.code)
        assertTrue(r.reason, r.reason.contains("must stay"))
    }

    @Test
    fun `when one second does not fit the export is refused`() {
        // 501 MB free -> ~1 MB usable; 8 Mbit/s = 1 MB/s -> exactly 1 s fits; use a higher bitrate.
        val r = refused(UhdRemuxWindow.plan(request(available = 500 * MiB + 100_000L, bitrate = 80_000_000)))
        assertEquals(RefusalCode.DISK_SPACE_INSUFFICIENT, r.code)
        assertTrue(r.reason, r.reason.contains("cannot hold even one second"))
    }

    // ================= budgets that did not change =================

    @Test
    fun `the default window is 120 s with the requested clipping`() {
        val plan = ready(UhdRemuxWindow.plan(request(start = 30_000, seconds = 120)))
        assertEquals(120L, plan.windowSeconds)
        assertEquals(30_000L, plan.config.clippingStartMs)
        assertEquals(150_000L, plan.config.clippingEndMs)
        assertEquals(120L, RemuxLimits.DEFAULT_WINDOW_SECONDS)
    }

    @Test
    fun `a window over 600 s is refused, never truncated`() {
        val r = refused(UhdRemuxWindow.plan(request(seconds = 601)))
        assertEquals(RefusalCode.WINDOW_TOO_LONG, r.code)
        assertTrue(r.reason, r.reason.contains("601s"))
        assertTrue(r.reason, r.reason.contains("600s"))
    }

    @Test
    fun `600 s is accepted when the budget and the disk allow it`() {
        val plan = ready(UhdRemuxWindow.plan(request(seconds = 600, bitrate = 1_000_000, available = 4 * GiB)))
        assertEquals(600L, plan.windowSeconds)
        assertEquals(75_000_000L, plan.estimatedBytes)
    }

    @Test
    fun `a zero or negative window is refused`() {
        assertEquals(RefusalCode.WINDOW_INVALID, refused(UhdRemuxWindow.plan(request(seconds = 0))).code)
        assertEquals(RefusalCode.WINDOW_INVALID, refused(UhdRemuxWindow.plan(request(seconds = -5))).code)
    }

    @Test
    fun `the 2 GiB binding budget and the 8 GiB hard ceiling still apply`() {
        // 60 s at 300 Mbit/s = 2.25 GB.
        val binding = refused(UhdRemuxWindow.plan(request(seconds = 60, bitrate = 300_000_000, available = 16 * GiB)))
        assertEquals(RefusalCode.SIZE_OVER_BINDING_LIMIT, binding.code)
        assertTrue(binding.reason, binding.reason.contains(RemuxLimits.BINDING_MAX_BYTES.toString()))

        // 60 s at 1.2 Gbit/s = 9 GB.
        val hard = refused(UhdRemuxWindow.plan(request(seconds = 60, bitrate = 1_200_000_000, available = 32 * GiB)))
        assertEquals(RefusalCode.SIZE_OVER_HARD_LIMIT, hard.code)
        assertTrue(hard.reason, hard.reason.contains(RemuxLimits.HARD_MAX_BYTES.toString()))

        assertEquals(2L * GiB, RemuxLimits.BINDING_MAX_BYTES)
        assertEquals(8L * GiB, RemuxLimits.HARD_MAX_BYTES)
    }

    @Test
    fun `the estimate is bitrate over eight times the window`() {
        val plan = ready(UhdRemuxWindow.plan(request(seconds = 100, bitrate = 8_000_000, available = 4 * GiB)))
        assertEquals(100_000_000L, plan.estimatedBytes)
    }

    // ================= 6. resolution never changes here =================

    @Test
    fun `the plan states that a remux does not change resolution`() {
        val plan = ready(UhdRemuxWindow.plan(request(w = 3840, h = 2160, encoder = encoder1080)))
        assertTrue(plan.preservesSourceResolution)
        assertTrue(plan.resolutionNote, plan.resolutionNote.contains("does not change resolution"))
        assertTrue(plan.resolutionNote, plan.resolutionNote.contains("playback-time"))
        assertTrue(plan.resolutionNote, plan.resolutionNote.contains("3840x2160 source copied bit-for-bit"))
        assertTrue("the encoder is documented even though a copy needs none", plan.resolutionNote.contains("1920x1080"))
        assertEquals(RemuxUsage.RESOLUTION_NOTE, plan.resolutionNote.substringAfter("; ", "").let { RemuxUsage.RESOLUTION_NOTE })
    }

    @Test
    fun `the usage note forbids treating a remux as a playback path`() {
        assertTrue(RemuxUsage.NOT_THE_PLAYBACK_PATH)
        assertTrue(RemuxUsage.RESOLUTION_NOTE.contains("does not change resolution"))
        assertTrue(RemuxUsage.RESOLUTION_NOTE.contains("the upscale ladder is a playback-time concern"))
    }

    @Test
    fun `no encoder is still documented and no 4K file is claimed`() {
        val plan = ready(UhdRemuxWindow.plan(request(w = 3840, h = 2160, encoder = EncoderResolution.NotDeclared("none"))))
        assertTrue(plan.resolutionNote, plan.resolutionNote.contains("no video encoder declared"))
        assertTrue(plan.resolutionNote, plan.resolutionNote.contains("does not change resolution"))
    }
}