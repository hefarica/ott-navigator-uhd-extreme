package com.hfrc.ottnavigator.uhdextreme.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Static audit evidence for `docs/HDR_LCEVC_FEASIBILITY.md`.
 *
 * The vendor HDR/LCEVC/AI directives are **inert** in this tree: the M3U parser ignores every
 * `#` comment line (`M3uParser.kt:36`), the wire model (`M3uEntry`) carries only name, url and the
 * `#EXTINF` attributes, and no code path can turn a directive into a quality claim. These tests
 * fail if a future change starts modelling or activating such a tag.
 */
class HdrTagAuditTest {

    /** Every vendor directive the skill asks about, with deliberately aggressive values. */
    private val vendorTags: String = listOf(
        "#EXT-X-APE-HDR-DV:PEAK_NITS=5000,MASTERING_DISPLAY=BT2020,OOTF=BT2446A",
        "#EXT-X-APE-LCEVC-PHASE:4",
        "#EXT-X-VNOVA-LCEVC:VERSION=4,ENHANCEMENT_LAYER=TRUE",
        "#EXT-X-APE-AI-PIPELINE:UPSCALER=RealESRGAN_x4Plus,INTERPOLATION=RIFE_V4",
        "#EXTVLCOPT:video-color-space=bt2020nc",
        "#EXTVLCOPT:video-color-primaries=bt2020",
        "#EXTVLCOPT:video-color-trc=smpte2084",
        "#EXTVLCOPT:hdr-peak-luminance=5000",
        "#EXTVLCOPT:avcodec-hw=any",
        "#KODIPROP:inputstream.adaptive.play_timeshift=true",
    ).joinToString("\n")

    @Test
    fun `vendor HDR LCEVC AI tags are ignored without crashing and activate nothing`() {
        val playlist = M3uParser.parse(
            "#EXTM3U\n" + vendorTags + "\n" +
                "#EXTINF:-1 tvg-id=\"sdr-1\",SDR Channel\n" +
                "http://panel/live/demo/demo/1001.ts\n",
        )

        assertEquals(1, playlist.entries.size)
        val entry = playlist.entries.single()
        assertEquals("SDR Channel", entry.name)
        assertEquals("http://panel/live/demo/demo/1001.ts", entry.url)
        assertEquals(mapOf("tvg-id" to "sdr-1"), entry.attributes)

        val modelFields = M3uEntry::class.java.declaredFields.map { it.name.lowercase() }
        assertTrue(
            "the wire model must not gain an HDR/LCEVC/AI field: " + modelFields,
            modelFields.none { field ->
                field.contains("hdr") || field.contains("lcevc") || field.contains("nits") ||
                    field.contains("tone") || field.contains("esrgan") || field.contains("rife") ||
                    field == "ai"
            },
        )
        val rendered = entry.toString()
        assertFalse(rendered.contains("5000"))
        assertFalse(rendered.contains("BT2020", ignoreCase = true))
        assertFalse(rendered.contains("LCEVC", ignoreCase = true))
        assertFalse(rendered.contains("RealESRGAN", ignoreCase = true))
        assertFalse(rendered.contains("RIFE", ignoreCase = true))
    }

    @Test
    fun `a playlist containing only vendor tags parses to no entries`() {
        val playlist = M3uParser.parse("#EXTM3U\n" + vendorTags + "\n")

        assertEquals(0, playlist.entries.size)
    }

    @Test
    fun `tags between EXTINF and its URL do not detach the URL`() {
        val playlist = M3uParser.parse(
            "#EXTM3U\n#EXTINF:-1,Channel A\n" + vendorTags + "\n" +
                "http://panel/live/demo/demo/1002.ts\n",
        )

        assertEquals(1, playlist.entries.size)
        assertEquals("Channel A", playlist.entries.single().name)
        assertEquals("http://panel/live/demo/demo/1002.ts", playlist.entries.single().url)
    }
}
