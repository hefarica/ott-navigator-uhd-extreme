package com.hfrc.ottnavigator.uhdextreme

import com.hfrc.ottnavigator.uhdextreme.playback.KeyAction
import com.hfrc.ottnavigator.uhdextreme.playback.KeyMapping
import com.hfrc.ottnavigator.uhdextreme.playback.TestHooks
import com.hfrc.ottnavigator.uhdextreme.player.StreamFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The exact harness key map (166/167/186/digits 7..16/23) and the DEBUG_COMMAND/extras parser.
 */
class KeyMapAndHooksTest {

    @Test
    fun `the documented key codes decode to the documented actions`() {
        assertTrue(KeyMapping.decode(166) is KeyAction.Next)
        assertTrue(KeyMapping.decode(167) is KeyAction.Previous)
        assertTrue(KeyMapping.decode(186) is KeyAction.CycleQuality)
        assertTrue(KeyMapping.decode(23) is KeyAction.Commit)
    }

    @Test
    fun `digits 7 through 16 map to 0 through 9`() {
        for (digit in 0..9) {
            val action = KeyMapping.decode(7 + digit)
            assertTrue("code " + (7 + digit) + " must be a digit", action is KeyAction.Digit)
            assertEquals(digit, (action as KeyAction.Digit).value)
        }
        assertNull("code 6 is outside the map", KeyMapping.decode(6))
        assertNull("code 17 is outside the map", KeyMapping.decode(17))
    }

    @Test
    fun `format parsing accepts ts and hls only`() {
        assertEquals(StreamFormat.MPEG_TS, TestHooks.formatFromName("ts"))
        assertEquals(StreamFormat.HLS, TestHooks.formatFromName("hls"))
        assertNull(TestHooks.formatFromName("flv"))
        assertEquals(StreamFormat.HLS, TestHooks.formatFromUrl("http://192.168.1.3:18080/live.m3u8"))
        assertEquals(StreamFormat.MPEG_TS, TestHooks.formatFromUrl("http://192.168.1.3:18080/live.ts"))
        assertEquals(StreamFormat.UNKNOWN, TestHooks.formatFromUrl("http://192.168.1.3:18080/live"))
    }

    @Test
    fun `debug command parsing accepts the three commands and rejects the rest`() {
        val play = TestHooks.parseDebugCommand("play", "http://192.168.1.3:18080/live.m3u8", null)
        assertTrue(play is TestHooks.DebugCommand.Play)
        assertEquals(StreamFormat.HLS, (play as TestHooks.DebugCommand.Play).format)
        assertNull("play without a URL is rejected", TestHooks.parseDebugCommand("play", "  ", null))
        assertTrue(TestHooks.parseDebugCommand("zap", null, null) is TestHooks.DebugCommand.Zap)
        assertTrue(TestHooks.parseDebugCommand("quit", null, null) is TestHooks.DebugCommand.Quit)
        assertNull(TestHooks.parseDebugCommand("reboot", null, null))
        assertNull(TestHooks.parseDebugCommand(null, "http://x/live.ts", "ts"))
    }

    @Test
    fun `explicit format wins over the url suffix`() {
        val command = TestHooks.parseDebugCommand("play", "http://host/live.ts", "hls")
        assertEquals(StreamFormat.HLS, (command as TestHooks.DebugCommand.Play).format)
    }
}
