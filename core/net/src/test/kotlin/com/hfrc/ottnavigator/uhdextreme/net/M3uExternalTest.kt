package com.hfrc.ottnavigator.uhdextreme.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class M3uExternalTest {

    @Test
    fun `relative URLs are resolved against the playlist base URL`() {
        val playlist = M3uParser.parse(
            """
                #EXTM3U
                #EXTINF:-1 tvg-id="one",One
                live/one.ts
                #EXTINF:-1 tvg-id="two",Two
                https://cdn.example/two.ts
            """.trimIndent(),
            baseUrl = "https://panel.example/path/list.m3u8",
        )
        assertEquals("https://panel.example/path/live/one.ts", playlist.entries[0].url)
        assertEquals("https://cdn.example/two.ts", playlist.entries[1].url)
        assertEquals("one", playlist.entries[0].attributes["tvg-id"])
    }

    @Test
    fun `unknown VLC and APE directives are ignored, not interpreted as codecs`() {
        val playlist = M3uParser.parse(
            """
                #EXTM3U
                #EXTINF:-1 tvg-id="x" tvg-name="Channel" group-title="G",Channel
                #EXTVLCOPT:http-referrer=https://ref.example/
                #EXTVLCOPT:http-user-agent=VLC/3.0
                #EXT-X-APE-DV:profile=8.1
                #EXT-X-APE-LCEVC:on
                relative/channel.ts
            """.trimIndent(),
            baseUrl = "https://panel.example/a/b.m3u8",
        )
        assertEquals(1, playlist.entries.size)
        assertEquals("Channel", playlist.entries[0].name)
        assertEquals("https://panel.example/a/relative/channel.ts", playlist.entries[0].url)
        // The model has no HDR/LCEVC/color fields, so these directives cannot leak into playback.
        assertEquals(setOf("tvg-id", "tvg-name", "group-title"), playlist.entries[0].attributes.keys)
    }

    @Test
    fun `a 16_7 MB playlist parses without blocking the caller`() {
        val targetChars = (16.7 * 1024 * 1024).toInt()
        val entry = "#EXTINF:-1 tvg-id=\"x\" tvg-name=\"Channel\" group-title=\"Group\",Channel\n" +
            "https://cdn.example/live/channel.ts\n"
        val count = targetChars / entry.length
        val text = buildString(targetChars + 32) {
            append("#EXTM3U\n")
            repeat(count) { append(entry) }
        }
        assertTrue("fixture should be around 16.7 MB", text.length >= 16 * 1024 * 1024)
        val started = System.nanoTime()
        val playlist = M3uParser.parse(text, baseUrl = "https://panel.example/list.m3u8")
        val elapsedMs = (System.nanoTime() - started) / 1_000_000L
        assertEquals(count, playlist.entries.size)
        assertTrue("parsing must stay bounded (was " + elapsedMs + " ms)", elapsedMs < 10_000)
    }

    @Test
    fun `over-limit playlists are rejected explicitly`() {
        val error = try {
            M3uParser.parse("#EXTM3U\n#EXTINF:-1,One\none.ts", maxChars = 5)
            null
        } catch (e: IngestException) {
            e
        }
        assertEquals(IngestException.PLAYLIST_INVALID, error?.code)
    }
}
