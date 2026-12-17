package com.hfrc.ottnavigator.uhdextreme.module.ll

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The generated HLS/fMP4 playlist, the LL short-segment fixture and the parser edge cases. */
class HlsManifestTest {

    private val playlist: HlsPlaylist
        get() = HlsPlaylistParser.parse(Fixtures.text("hls_fmp4/index.m3u8"))

    @Test
    fun `the generated HLS playlist is fMP4 with the documented window`() {
        val parsed = playlist

        assertEquals(7, parsed.version)
        assertEquals(2, parsed.targetDurationSeconds)
        assertEquals(2L, parsed.mediaSequence)
        assertNull("the fixture does not declare a playlist type", parsed.playlistType)
        assertEquals("init.mp4", parsed.mapUri)
        assertEquals(6, parsed.segments.size)
        assertEquals(12.0, parsed.windowSeconds, 0.0)
        for (segment in parsed.segments) {
            assertEquals(2.0, segment.durationSeconds, 0.0)
            assertTrue(segment.uri.endsWith(".m4s"))
        }
        assertTrue("the finite fixture ends with ENDLIST", parsed.endList)
        assertFalse(parsed.usesPartialSegments)
    }

    @Test
    fun `the generated segments are real CMAF fragments and the window trimmed the list`() {
        val parsed = playlist
        val onDisk = Fixtures.file("hls_fmp4").listFiles()!!
            .filter { it.name.endsWith(".m4s") }
            .sortedBy { it.name }

        assertEquals("8 segments were produced", 8, onDisk.size)
        assertEquals("the playlist lists only the 6-entry window", 6, parsed.segments.size)
        assertEquals("the window starts at segment 2", "seg_002.m4s", parsed.segments.first().uri)
        assertEquals("ftyp", Fixtures.boxType(Fixtures.file("hls_fmp4/init.mp4")))
        for (segment in parsed.segments) {
            val file = Fixtures.file("hls_fmp4/" + segment.uri)
            assertTrue("missing generated segment " + segment.uri, file.isFile)
            assertEquals("styp", Fixtures.boxType(file))
        }
    }

    @Test
    fun `the LL short-segment fixture is 1 s segments and is explicitly not LL-HLS`() {
        val text = Fixtures.text("ll_short/index.m3u8")
        val parsed = HlsPlaylistParser.parse(text)

        assertEquals(1, parsed.targetDurationSeconds)
        assertEquals(4L, parsed.mediaSequence)
        assertEquals(12, parsed.segments.size)
        for (segment in parsed.segments) assertEquals(1.0, segment.durationSeconds, 0.0)
        assertFalse("the short-segment approximation carries no EXT-X-PART", parsed.usesPartialSegments)
        assertFalse(text.contains("#EXT-X-PART"))
        assertFalse(text.contains("#EXT-X-PRELOAD-HINT"))
        assertEquals(
            "the LL set keeps 16 one-second segments on disk",
            16,
            Fixtures.file("ll_short").listFiles()!!.count { it.name.endsWith(".m4s") },
        )
    }

    @Test
    fun `a live-style playlist parses its media sequence and edge data`() {
        val live = """
            #EXTM3U
            #EXT-X-VERSION:7
            #EXT-X-TARGETDURATION:2
            #EXT-X-MEDIA-SEQUENCE:10
            #EXT-X-MAP:URI="init.mp4"
            #EXTINF:2.0,
            seg10.m4s
            #EXTINF:2.0,
            seg11.m4s
        """.trimIndent()

        val parsed = HlsPlaylistParser.parse(live)

        assertEquals(10L, parsed.mediaSequence)
        assertEquals(2, parsed.targetDurationSeconds)
        assertEquals(2, parsed.segments.size)
        assertEquals("init.mp4", parsed.mapUri)
        assertFalse(parsed.endList)
    }

    @Test
    fun `an empty or malformed playlist parses without data and without throwing`() {
        val empty = HlsPlaylistParser.parse("")

        assertNull(empty.version)
        assertNull(empty.targetDurationSeconds)
        assertNull(empty.mediaSequence)
        assertEquals(emptyList<HlsSegment>(), empty.segments)
        assertFalse(empty.endList)
    }

    @Test
    fun `LL-HLS part tags are counted and marked as not modelled`() {
        val text = "#EXTM3U\n#EXT-X-TARGETDURATION:1\n#EXT-X-MEDIA-SEQUENCE:5\n" +
            "#EXT-X-PART:DURATION=0.2,URI=\"p0.m4s\"\n" +
            "#EXT-X-PART:DURATION=0.2,URI=\"p1.m4s\"\n" +
            "#EXTINF:1.0,\nseg5.m4s\n"

        val parsed = HlsPlaylistParser.parse(text)

        assertEquals(2, parsed.partCount)
        assertTrue(parsed.usesPartialSegments)
    }
}
