package com.hfrc.ottnavigator.uhdextreme.module.ll

import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The latency policy: latency = manifest edge - player position; every insufficient-data case is
 * an explicit unknown with a reason, never a guessed number.
 */
class LatencyCalculatorTest {

    private val target = Mechanics.Ll.target_latency_ms.toLong()

    private fun livePlaylist(): HlsPlaylist {
        val text = buildString {
            appendLine("#EXTM3U")
            appendLine("#EXT-X-VERSION:7")
            appendLine("#EXT-X-TARGETDURATION:2")
            appendLine("#EXT-X-MEDIA-SEQUENCE:10")
            appendLine("#EXT-X-MAP:URI=\"init.mp4\"")
            for (index in 0 until 6) {
                appendLine("#EXTINF:2.0,")
                appendLine("seg${10 + index}.m4s")
            }
        }
        return HlsPlaylistParser.parse(text)
    }

    @Test
    fun `the target comes from the mechanics contract`() {
        assertEquals(6000, LatencyCalculator.targetLatencyMs)
        assertEquals(Mechanics.Ll.target_latency_ms, LatencyCalculator.targetLatencyMs)
    }

    @Test
    fun `an HLS player inside the window gets a known latency`() {
        val playlist = livePlaylist()

        val result = LatencyCalculator.fromHls(playlist, playerPositionMs = 26_000L)

        assertTrue(result is LatencyResult.Known)
        val known = result as LatencyResult.Known
        assertEquals("edge is (10 * 2 s) + 6 * 2 s = 32 s", 6_000L, known.latencyMs)
        assertTrue("6 s is exactly the target", known.withinTarget)
    }

    @Test
    fun `a player closer to the edge reports a smaller latency above the target`() {
        val result = LatencyCalculator.fromHls(livePlaylist(), playerPositionMs = 30_000L)

        val known = result as LatencyResult.Known
        assertEquals(2_000L, known.latencyMs)
        assertTrue(known.withinTarget)
    }

    @Test
    fun `a player behind the target reports a known latency outside the target`() {
        val result = LatencyCalculator.fromHls(livePlaylist(), playerPositionMs = 20_000L)

        val known = result as LatencyResult.Known
        assertEquals(12_000L, known.latencyMs)
        assertEquals(target, 6_000L)
        assertTrue("12 s is outside the <6 s target", !known.withinTarget)
    }

    @Test
    fun `a position ahead of the edge is an explicit unknown`() {
        val result = LatencyCalculator.fromHls(livePlaylist(), playerPositionMs = 33_000L)

        assertTrue(result is LatencyResult.Unknown)
        assertTrue((result as LatencyResult.Unknown).reason.contains("ahead of the manifest live edge"))
    }

    @Test
    fun `a negative position is an explicit unknown`() {
        val result = LatencyCalculator.fromHls(livePlaylist(), playerPositionMs = -1L)

        assertTrue(result is LatencyResult.Unknown)
    }

    @Test
    fun `a finished fixture playlist is an explicit unknown, not a latency`() {
        val fixture = HlsPlaylistParser.parse(Fixtures.text("hls_fmp4/index.m3u8"))

        val result = LatencyCalculator.fromHls(fixture, playerPositionMs = 20_000L)

        assertTrue(result is LatencyResult.Unknown)
        assertTrue((result as LatencyResult.Unknown).reason.contains("EXT-X-ENDLIST"))
    }

    @Test
    fun `LL-HLS partial segments are an explicit unknown`() {
        val playlist = HlsPlaylistParser.parse(
            "#EXTM3U\n#EXT-X-TARGETDURATION:1\n#EXT-X-MEDIA-SEQUENCE:5\n" +
                "#EXT-X-PART:DURATION=0.2,URI=\"p0.m4s\"\n#EXTINF:1.0,\nseg5.m4s\n",
        )

        val result = LatencyCalculator.fromHls(playlist, playerPositionMs = 1_000L)

        assertTrue(result is LatencyResult.Unknown)
        assertTrue((result as LatencyResult.Unknown).reason.contains("EXT-X-PART"))
    }

    @Test
    fun `a playlist without the edge data is an explicit unknown`() {
        val noSequence = HlsPlaylistParser.parse("#EXTM3U\n#EXT-X-TARGETDURATION:2\n#EXTINF:2.0,\nseg0.m4s\n")
        val noTarget = HlsPlaylistParser.parse("#EXTM3U\n#EXT-X-MEDIA-SEQUENCE:1\n#EXTINF:2.0,\nseg0.m4s\n")
        val noSegments = HlsPlaylistParser.parse("#EXTM3U\n#EXT-X-TARGETDURATION:2\n#EXT-X-MEDIA-SEQUENCE:1\n")

        assertTrue((LatencyCalculator.fromHls(noSequence, 0L) as LatencyResult.Unknown).reason.contains("MEDIA-SEQUENCE"))
        assertTrue((LatencyCalculator.fromHls(noTarget, 0L) as LatencyResult.Unknown).reason.contains("TARGETDURATION"))
        assertTrue((LatencyCalculator.fromHls(noSegments, 0L) as LatencyResult.Unknown).reason.contains("no segments"))
    }

    @Test
    fun `the static DASH fixture cannot state a latency`() {
        val manifest = DashManifestParser.parse(Fixtures.text("dash/manifest.mpd"))

        val result = LatencyCalculator.fromDash(manifest, playerPositionMs = 5_000L, nowEpochMs = 10_000L)

        assertTrue(result is LatencyResult.Unknown)
        assertTrue((result as LatencyResult.Unknown).reason.contains("availabilityStartTime"))
    }

    @Test
    fun `a dynamic MPD gives a known latency from its availability start`() {
        val manifest = dynamicManifest()
        val start = manifest.availabilityStartTimeMs!!
        val now = start + 30_000L

        val result = LatencyCalculator.fromDash(manifest, playerPositionMs = 27_000L, nowEpochMs = now)

        val known = result as LatencyResult.Known
        assertEquals(3_000L, known.latencyMs)
        assertTrue(known.withinTarget)
    }

    @Test
    fun `a dynamic MPD clock before availability or a position ahead is an explicit unknown`() {
        val manifest = dynamicManifest()
        val start = manifest.availabilityStartTimeMs!!

        val early = LatencyCalculator.fromDash(manifest, playerPositionMs = 0L, nowEpochMs = start - 1_000L)
        val ahead = LatencyCalculator.fromDash(manifest, playerPositionMs = 30_000L, nowEpochMs = start + 20_000L)

        assertTrue((early as LatencyResult.Unknown).reason.contains("before the MPD availabilityStartTime"))
        assertTrue((ahead as LatencyResult.Unknown).reason.contains("ahead of the manifest live edge"))
    }

    private fun dynamicManifest(): DashManifest = DashManifestParser.parse(
        """<?xml version="1.0" encoding="utf-8"?>
<MPD xmlns="urn:mpeg:dash:schema:mpd:2011" type="dynamic"
     availabilityStartTime="2026-12-10T10:00:00Z" minBufferTime="PT4S">
  <Period id="0" start="PT0S">
    <AdaptationSet mimeType="video/mp4" contentType="video">
      <Representation id="0" bandwidth="200000">
        <SegmentTemplate timescale="1000" duration="2000" startNumber="1"
          initialization="init-${'$'}RepresentationID${'$'}.m4s"
          media="chunk-${'$'}RepresentationID${'$'}-${'$'}Number${'$'}.m4s"/>
      </Representation>
    </AdaptationSet>
  </Period>
</MPD>""",
    )
}
