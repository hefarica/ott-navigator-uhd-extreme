package com.hfrc.ottnavigator.uhdextreme.player

import com.hfrc.ottnavigator.uhdextreme.compat.ThermalStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The PlayerEngine contract: every method the app needs is on the interface, the fake engine can
 * be driven through all of them, and the value types keep the data they were given.
 */
class PlayerEngineContractTest {

    private val profile = PlayerTestProfile.profile()
    private val surface = TestSurface()
    private val media = MediaSpec(
        url = "http://192.168.1.50:8080/lan.ts",
        format = StreamFormat.MPEG_TS,
        meta = ContentMeta(title = "LAN TS fixture", live = true, startPositionMs = 12_000L),
    )

    @Test
    fun `a fake engine can be driven through the whole contract`() {
        val engine = FakeEngine(EngineId.MEDIA3)

        engine.attachTo(surface)
        engine.prepare(media, profile)
        engine.play()
        engine.pause()
        engine.seekTo(12_000L)
        engine.setRung(2)
        engine.setShaderChain(ShaderChain(id = "cas", passes = listOf("cas")))
        engine.setShaderChain(null)
        engine.stats()
        engine.release()

        assertEquals(
            listOf(
                "attachTo", "prepare", "play", "pause", "seekTo", "setRung",
                "setShaderChain", "setShaderChain", "release",
            ),
            engine.calls,
        )
        assertSame(surface, engine.lastSurface)
        assertSame(media, engine.lastMedia)
        assertSame(profile, engine.lastProfile)
        assertEquals(12_000L, engine.lastSeekPositionMs)
        assertEquals(2, engine.lastRung)
        assertNull("null clears the shader chain", engine.lastShaderChain)
        assertTrue(engine.released)
    }

    @Test
    fun `the engine id is stable`() {
        assertEquals("media3", EngineId.MEDIA3.value)
        assertEquals("mpv", EngineId.MPV.value)
        assertEquals(EngineId.MEDIA3, EngineId("media3"))
        assertFalse(EngineId.MEDIA3 == EngineId.MPV)
    }

    @Test
    fun `a blank engine id is refused`() {
        val error = runCatching { EngineId(" ") }.exceptionOrNull()

        assertTrue("expected an IllegalArgumentException, got " + error, error is IllegalArgumentException)
    }

    @Test
    fun `the media spec keeps the url, the format and the metadata`() {
        assertEquals("http://192.168.1.50:8080/lan.ts", media.url)
        assertEquals(StreamFormat.MPEG_TS, media.format)
        assertEquals("LAN TS fixture", media.meta.title)
        assertTrue(media.meta.live)
        assertEquals(12_000L, media.meta.startPositionMs)
    }

    @Test
    fun `a blank media url is refused at the API boundary`() {
        val error = runCatching { MediaSpec(url = "  ", format = StreamFormat.HLS) }.exceptionOrNull()

        assertTrue("expected an IllegalArgumentException, got " + error, error is IllegalArgumentException)
    }

    @Test
    fun `the stream formats cover the LAN fixtures and the low-latency profiles`() {
        assertTrue(StreamFormat.HLS in StreamFormat.entries)
        assertTrue(StreamFormat.MPEG_TS in StreamFormat.entries)
        assertTrue(StreamFormat.CMAF_FMP4 in StreamFormat.entries)
    }

    @Test
    fun `the stats carry every measurement the HUD needs`() {
        val stats = PlayerStats(
            droppedFrames = 7L,
            bufferMs = 2_500L,
            rung = 1,
            codecMime = "video/avc",
            thermalStatus = ThermalStatus.LIGHT,
            playerState = PlayerState.PLAYING,
        )

        assertEquals(7L, stats.droppedFrames)
        assertEquals(2_500L, stats.bufferMs)
        assertEquals(1, stats.rung)
        assertEquals("video/avc", stats.codecMime)
        assertEquals(ThermalStatus.LIGHT, stats.thermalStatus)
        assertEquals(PlayerState.PLAYING, stats.playerState)
    }

    @Test
    fun `the fake engine reports the stats it was given`() {
        val expected = PlayerStats(
            droppedFrames = 3L,
            bufferMs = 1_000L,
            rung = 0,
            codecMime = "video/hevc",
            thermalStatus = ThermalStatus.NONE,
            playerState = PlayerState.READY,
        )
        val engine = FakeEngine(EngineId.MEDIA3, expected)

        assertEquals(expected, engine.stats())
    }

    @Test
    fun `the empty shader chain is the documented no-op`() {
        assertEquals("none", ShaderChain.NONE.id)
        assertEquals(emptyList<String>(), ShaderChain.NONE.passes)
        val error = runCatching { ShaderChain(id = " ") }.exceptionOrNull()
        assertTrue("expected an IllegalArgumentException, got " + error, error is IllegalArgumentException)
    }
}
