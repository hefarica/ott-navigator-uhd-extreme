package com.hfrc.ottnavigator.uhdextreme

import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics
import com.hfrc.ottnavigator.uhdextreme.playback.DirectEntry
import com.hfrc.ottnavigator.uhdextreme.playback.FixtureChannels
import com.hfrc.ottnavigator.uhdextreme.playback.QualityPresets
import com.hfrc.ottnavigator.uhdextreme.playback.ZapModel
import com.hfrc.ottnavigator.uhdextreme.player.StreamFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The deterministic zap contract: 30 channels on the harness host, odd TS / even HLS, wrapping
 * next/previous, direct entry and the fixed quality ladder. Pure JVM; the device run is separate.
 */
class ZapContractTest {

    private val channels = FixtureChannels.fixture30()
    private val presets = QualityPresets.forProfile(TestFacts.twoGigabyteProfile())

    @Test
    fun `fixture list has the contract count and numbering`() {
        assertEquals(Mechanics.Conformance.zap_count, channels.size)
        assertEquals(1, channels.first().number)
        assertEquals(Mechanics.Conformance.zap_count, channels.last().number)
        assertTrue("the list must cover the progressive TS path", channels.any { it.format == StreamFormat.MPEG_TS })
        assertTrue("the list must cover the HLS path", channels.any { it.format == StreamFormat.HLS })
        assertTrue("all fixture URLs point at the harness host", channels.all { it.url.startsWith(FixtureChannels.HARNESS_HOST) })
    }

    @Test
    fun `quality ladder stays under the budget ceiling`() {
        assertTrue(presets.isNotEmpty())
        val ceiling = TestFacts.twoGigabyteProfile().budget
        for (preset in presets) {
            assertTrue(preset.label + " exceeds the ceiling width", preset.maxWidth <= ceiling.maxWidth)
            assertTrue(preset.label + " exceeds the ceiling height", preset.maxHeight <= ceiling.maxHeight)
        }
    }

    @Test
    fun `next walks the list and wraps 30 to 1`() {
        val zap = ZapModel(channels, presets)
        assertEquals(1, zap.currentChannel.number)
        for (expected in 2..channels.size) {
            assertEquals(expected, zap.next().number)
        }
        assertEquals("wrap after the last channel", 1, zap.next().number)
    }

    @Test
    fun `previous wraps 1 to 30`() {
        val zap = ZapModel(channels, presets)
        assertEquals(Mechanics.Conformance.zap_count, zap.previous().number)
    }

    @Test
    fun `direct selection uses channel numbers and refuses out of range`() {
        val zap = ZapModel(channels, presets)
        assertEquals(17, zap.select(17)?.number)
        assertNull(zap.select(99))
        assertNull(zap.select(0))
    }

    @Test
    fun `direct entry buffers digits and clears on commit`() {
        val entry = DirectEntry(2)
        assertTrue(entry.append(1))
        assertTrue(entry.append(2))
        assertEquals("12", entry.text)
        assertEquals(12, entry.commit())
        assertNull(entry.commit())
    }

    @Test
    fun `thirty quality cycles stay inside the ladder`() {
        val zap = ZapModel(channels, presets)
        repeat(Mechanics.Conformance.zap_count) {
            val preset = zap.cycleQuality()
            assertTrue("cycle left the ladder", preset in presets)
        }
    }
}
