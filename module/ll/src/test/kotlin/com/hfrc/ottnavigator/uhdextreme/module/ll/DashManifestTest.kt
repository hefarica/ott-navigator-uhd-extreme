package com.hfrc.ottnavigator.uhdextreme.module.ll

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The generated DASH/fMP4 manifest, its templates/timeline and the dynamic-MPD parser path. */
class DashManifestTest {

    private val manifest: DashManifest
        get() = DashManifestParser.parse(Fixtures.text("dash/manifest.mpd"))

    @Test
    fun `the generated DASH MPD is a static fMP4 presentation`() {
        val parsed = manifest

        assertEquals("static", parsed.type)
        assertFalse(parsed.isDynamic)
        assertEquals(16000L, parsed.mediaPresentationDurationMs)
        assertEquals(4000L, parsed.minBufferTimeMs)
        assertNull("the static ffmpeg MPD carries no availabilityStartTime", parsed.availabilityStartTimeMs)
        assertEquals(2, parsed.segmentTemplates.size)
        assertTrue(parsed.usesFragmentedMp4)
    }

    @Test
    fun `the video template declares 8 two-second CMAF segments`() {
        val template = manifest.primaryTemplate!!

        assertEquals(12800L, template.timescale)
        assertEquals(1L, template.startNumber)
        assertEquals("init-\$RepresentationID\$.m4s", template.initialization)
        assertEquals("chunk-\$RepresentationID\$-\$Number\$.m4s", template.media)
        assertEquals(8, template.segmentCount)
        assertEquals(2.0, template.segmentDurationSeconds!!, 0.0001)
    }

    @Test
    fun `the audio template declares 9 short segments`() {
        val template = manifest.segmentTemplates[1]

        assertEquals(48000L, template.timescale)
        assertEquals(9, template.segmentCount)
        assertEquals(1.92, template.segmentDurationSeconds!!, 0.0001)
    }

    @Test
    fun `every DASH init and media segment exists and is a CMAF fragment`() {
        assertEquals("ftyp", Fixtures.boxType(Fixtures.file("dash/init-0.m4s")))
        assertEquals("ftyp", Fixtures.boxType(Fixtures.file("dash/init-1.m4s")))
        for (number in 1..8) {
            assertTrue("missing video segment " + number, Fixtures.file("dash/chunk-0-$number.m4s").isFile)
        }
        for (number in 1..9) {
            assertTrue("missing audio segment " + number, Fixtures.file("dash/chunk-1-$number.m4s").isFile)
        }
        assertEquals("styp", Fixtures.boxType(Fixtures.file("dash/chunk-0-1.m4s")))
    }

    @Test
    fun `a dynamic MPD parses its availability start and constant segment duration`() {
        val dynamic = """<?xml version="1.0" encoding="utf-8"?>
<MPD xmlns="urn:mpeg:dash:schema:mpd:2011" type="dynamic"
     availabilityStartTime="2026-12-10T10:00:00Z"
     minimumUpdatePeriod="PT2S" minBufferTime="PT4S" timeShiftBufferDepth="PT30S">
  <Period id="0" start="PT0S">
    <AdaptationSet mimeType="video/mp4" contentType="video">
      <Representation id="0" bandwidth="200000">
        <SegmentTemplate timescale="1000" duration="2000" startNumber="1"
          initialization="init-${'$'}RepresentationID${'$'}.m4s"
          media="chunk-${'$'}RepresentationID${'$'}-${'$'}Number${'$'}.m4s"/>
      </Representation>
    </AdaptationSet>
  </Period>
</MPD>"""

        val parsed = DashManifestParser.parse(dynamic)

        assertTrue(parsed.isDynamic)
        assertNotNull(parsed.availabilityStartTimeMs)
        assertEquals(2.0, parsed.primaryTemplate!!.segmentDurationSeconds!!, 0.0)
        assertEquals("chunk-\$RepresentationID\$-\$Number\$.m4s", parsed.primaryTemplate!!.media)
    }

    @Test
    fun `a document without an MPD root is refused`() {
        val error = runCatching { DashManifestParser.parse("not xml") }.exceptionOrNull()

        assertNotNull("malformed XML must not be accepted silently", error)
    }
}
