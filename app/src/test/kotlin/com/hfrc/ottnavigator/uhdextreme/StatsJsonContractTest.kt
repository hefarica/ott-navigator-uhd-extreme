package com.hfrc.ottnavigator.uhdextreme

import com.hfrc.ottnavigator.uhdextreme.compat.ThermalStatus
import com.hfrc.ottnavigator.uhdextreme.playback.StatsJson
import com.hfrc.ottnavigator.uhdextreme.player.PlayerState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The `UHDSTATS {json}` line the soak script parses: one line, one JSON object, every required
 * key, and escaping that cannot break the parser.
 */
class StatsJsonContractTest {

    @Test
    fun `line is a single JSON object with the contract keys`() {
        val json = StatsJson.line(
            droppedFrames = 12,
            thermalStatus = ThermalStatus.MODERATE,
            bufferMs = 4321,
            playerState = PlayerState.PLAYING,
            rssMb = 210,
            rung = 1,
            codecMime = "video/avc",
        )
        assertFalse("a newline would split the logcat line", json.contains('\n'))
        assertTrue(json.startsWith("{"))
        assertTrue(json.endsWith("}"))
        for (key in listOf(
            "droppedFrames",
            "thermalStatus",
            "bufferMs",
            "playerState",
            "rssMb",
            "rung",
            "codecMime",
        )) {
            assertTrue("missing key " + key, json.contains("\"" + key + "\""))
        }
        assertTrue(json.contains("\"droppedFrames\":12"))
        assertTrue(json.contains("\"bufferMs\":4321"))
        assertTrue(json.contains("\"rssMb\":210"))
        assertTrue(json.contains("\"rung\":1"))
        assertTrue(json.contains("\"playerState\":\"PLAYING\""))
        assertTrue(json.contains("\"codecMime\":\"video/avc\""))
    }

    @Test
    fun `a null codec mime is JSON null`() {
        val json = StatsJson.line(0, ThermalStatus.NONE, 0, PlayerState.IDLE, 0, 0, null)
        assertTrue(json.contains("\"codecMime\":null"))
    }

    @Test
    fun `quotes in the mime cannot break the JSON`() {
        val json = StatsJson.line(1, ThermalStatus.NONE, 0, PlayerState.IDLE, 0, 0, "a\"b")
        assertTrue(json, json.contains("a\\\"b"))
        assertFalse(json.contains("a\"b\""))
    }

    @Test
    fun `negative counters are clamped`() {
        val json = StatsJson.line(-5, ThermalStatus.SEVERE, -7, PlayerState.ERROR, -1, -2, null)
        assertTrue(json.contains("\"droppedFrames\":0"))
        assertTrue(json.contains("\"bufferMs\":0"))
        assertTrue(json.contains("\"rssMb\":0"))
        assertTrue(json.contains("\"rung\":0"))
    }
}
