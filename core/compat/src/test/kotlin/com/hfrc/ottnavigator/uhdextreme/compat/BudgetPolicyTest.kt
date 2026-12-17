package com.hfrc.ottnavigator.uhdextreme.compat

import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Budget boundaries: the RAM classes, the cache split, the 2 GB ceiling, the 6K refusal and the
 * buffer formula `min(cap, cacheBytes * bitsPerByte / targetBitrateBps)`.
 */
class BudgetPolicyTest {

    // ------------------------------------------------------------------ RAM classes and cache

    @Test
    fun `the RAM classes split exactly at the contract boundaries`() {
        assertEquals(RamClass.TWO_GB, BudgetPolicy.ramClassFor(Mechanics.Budget.ram_class_2gb_max_mb))
        assertEquals(RamClass.MID, BudgetPolicy.ramClassFor(Mechanics.Budget.ram_class_2gb_max_mb + 1))
        assertEquals(RamClass.MID, BudgetPolicy.ramClassFor(Mechanics.Budget.ram_class_4gb_min_mb - 1))
        assertEquals(
            RamClass.FOUR_GB_PLUS,
            BudgetPolicy.ramClassFor(Mechanics.Budget.ram_class_4gb_min_mb),
        )
    }

    @Test
    fun `the cache budget is 32 MB on 2 GB, 48 MB between and 64 MB from 4 GB`() {
        assertEquals(Mechanics.Budget.cache_budget_2gb_mb, BudgetPolicy.cacheBudgetMbFor(2048))
        assertEquals(Mechanics.Budget.cache_budget_mid_mb, BudgetPolicy.cacheBudgetMbFor(3072))
        assertEquals(Mechanics.Budget.cache_budget_4gb_mb, BudgetPolicy.cacheBudgetMbFor(4096))

        assertEquals(
            Mechanics.Budget.cache_budget_2gb_mb.toLong() * Mechanics.Budget.bytes_per_megabyte,
            BudgetPolicy.cacheBudgetBytesFor(2048),
        )
        assertEquals(
            Mechanics.Budget.cache_budget_4gb_mb.toLong() * Mechanics.Budget.bytes_per_megabyte,
            BudgetPolicy.cacheBudgetBytesFor(4096),
        )
    }

    @Test
    fun `a 4 GB box gets twice the cache budget of a 2 GB box`() {
        val twoGb = BudgetPolicy.cacheBudgetBytesFor(2048)
        val fourGb = BudgetPolicy.cacheBudgetBytesFor(4096)
        assertEquals(2L * twoGb, fourGb)
        assertTrue(fourGb > twoGb)
    }

    // ------------------------------------------------------------------ ceilings

    @Test
    fun `the 2 GB ceiling is 1080p60 and 4K is only an upscale when thermal facts miss`() {
        val facts = TestFacts.probed2Gb().copy(
            decode = TestFacts.probed2Gb().decode.copy(maxWidth = 3840, maxHeight = 2160, maxFps = 60),
            thermal = ThermalFacts(),
        )
        val budget = BudgetPolicy.budget(facts)
        assertEquals(Mechanics.Decoder.two_gb_max_width_px, budget.maxWidth)
        assertEquals(Mechanics.Decoder.two_gb_max_height_px, budget.maxHeight)
        assertEquals(Mechanics.Decoder.two_gb_max_fps, budget.maxFps)
        assertTrue(budget.isTwoGigabyteClass)
        assertEquals(Mechanics.Decoder.multiview_max_panels_2gb, budget.maxPanels)
        assertTrue(budget.allowPip)
    }

    @Test
    fun `native 4K on 2 GB needs the thermal facts to sustain it`() {
        val declared = TestFacts.probed2Gb().copy(
            decode = TestFacts.probed2Gb().decode.copy(maxWidth = 3840, maxHeight = 2160, maxFps = 60),
        )
        val sustained = BudgetPolicy.budget(
            declared.copy(thermal = ThermalFacts(status = ThermalStatus.NONE, source = ThermalSource.PLATFORM_STATUS)),
        )
        assertTrue(BudgetPolicy.thermalSustains4k(declared.copy(thermal = ThermalFacts(status = ThermalStatus.NONE))))
        assertEquals(3840, sustained.maxWidth)

        val throttled = BudgetPolicy.budget(
            declared.copy(thermal = ThermalFacts(status = ThermalStatus.SEVERE, source = ThermalSource.PLATFORM_STATUS)),
        )
        assertFalse(BudgetPolicy.thermalSustains4k(declared.copy(thermal = ThermalFacts(status = ThermalStatus.SEVERE))))
        assertEquals(Mechanics.Decoder.two_gb_max_width_px, throttled.maxWidth)
    }

    @Test
    fun `headroom stands in for a missing thermal status and silence is never a yes`() {
        val declared = TestFacts.probed2Gb().copy(
            decode = TestFacts.probed2Gb().decode.copy(maxWidth = 3840, maxHeight = 2160),
        )
        assertTrue(
            BudgetPolicy.thermalSustains4k(
                declared.copy(thermal = ThermalFacts(headroomCelsius = Mechanics.Director.thermal_margin)),
            ),
        )
        assertFalse(
            BudgetPolicy.thermalSustains4k(
                declared.copy(thermal = ThermalFacts(headroomCelsius = Mechanics.Director.thermal_margin - 1)),
            ),
        )
        assertFalse(BudgetPolicy.thermalSustains4k(declared.copy(thermal = ThermalFacts())))
    }

    @Test
    fun `2 GB never gets 6K, even when the decoder declares it`() {
        val declaring6k = TestFacts.probed2Gb().copy(
            decode = TestFacts.probed2Gb().decode.copy(maxWidth = 6016, maxHeight = 3384),
            displayWidthPx = 6016,
            displayHeightPx = 3384,
        )
        assertTrue(BudgetPolicy.claims6k(declaring6k.decode.maxWidth!!))
        assertFalse(BudgetPolicy.budget(declaring6k).allowSixK)
    }

    @Test
    fun `6K needs both 4 GB of RAM and a 6K decoder row`() {
        assertTrue(BudgetPolicy.budget(TestFacts.probed6kCapable()).allowSixK)

        val threeGb = TestFacts.probed6kCapable().copy(totalRamMb = 3072)
        assertFalse(BudgetPolicy.budget(threeGb).allowSixK)

        val fourGbNo6k = TestFacts.probed4Gb()
        assertFalse(BudgetPolicy.budget(fourGbNo6k).allowSixK)
    }

    @Test
    fun `4K follows the declared decoder limits on 4 GB`() {
        val facts = TestFacts.probed4Gb()
        val budget = BudgetPolicy.budget(facts)
        assertEquals(3840, budget.maxWidth)
        assertEquals(2160, budget.maxHeight)
        assertEquals(60, budget.maxFps)
        assertEquals(Mechanics.Decoder.multiview_max_panels_default, budget.maxPanels)

        val smaller = facts.copy(decode = facts.decode.copy(maxWidth = 1280, maxHeight = 720))
        assertEquals(1280, BudgetPolicy.budget(smaller).maxWidth)
        assertFalse(BudgetPolicy.claims4k(1280, 720))
    }

    // ------------------------------------------------------------------ buffer plan

    @Test
    fun `the buffer plan is min of cap and cache times bits over bitrate`() {
        val budget = BudgetPolicy.budget(TestFacts.probed2Gb())
        val cacheBits = budget.cacheBudgetBytes * Mechanics.Budget.bits_per_byte

        val slowStream = BudgetPolicy.bufferPlan(budget, cacheBits / 44)
        assertTrue(slowStream.targetBufferSeconds in 30..90)

        // 24 Mbps cannot fill 32 MiB within the cap, so the floor applies.
        assertEquals(
            Mechanics.Budget.target_buffer_seconds_floor,
            BudgetPolicy.bufferPlan(budget, 24_000_000L).targetBufferSeconds,
        )
        // A 1 Mbps stream would fill the cache long before the cap, so the cap applies.
        assertEquals(
            Mechanics.Budget.target_buffer_seconds_cap,
            BudgetPolicy.bufferPlan(budget, 1_000_000L).targetBufferSeconds,
        )
        // 6 Mbps lands strictly between floor and cap: 33,554,432 * 8 / 6,000,000 = 44.
        assertEquals(44, BudgetPolicy.bufferPlan(budget, 6_000_000L).targetBufferSeconds)
    }

    @Test
    fun `an unknown bitrate gets the floor, not a divide by zero`() {
        val budget = BudgetPolicy.budget(TestFacts.probed2Gb())
        assertEquals(
            Mechanics.Budget.target_buffer_seconds_floor,
            BudgetPolicy.bufferPlan(budget, 0L).targetBufferSeconds,
        )
        assertEquals(
            Mechanics.Budget.target_buffer_seconds_floor,
            BudgetPolicy.bufferPlan(budget, -1L).targetBufferSeconds,
        )
    }

    @Test
    fun `the buffer plan never leaves the contract range`() {
        val budget = BudgetPolicy.budget(TestFacts.probed4Gb())
        val bitrates = listOf(0L, 1L, 128_000L, 6_000_000L, 24_000_000L, 120_000_000L, Long.MAX_VALUE)
        for (bitrate in bitrates) {
            val seconds = BudgetPolicy.bufferPlan(budget, bitrate).targetBufferSeconds
            assertTrue(
                "seconds " + seconds + " out of range at " + bitrate + " bps",
                seconds >= Mechanics.Budget.target_buffer_seconds_floor &&
                    seconds <= Mechanics.Budget.target_buffer_seconds_cap,
            )
        }
    }

    @Test
    fun `target buffer bytes are explicit and never -1`() {
        for (facts in listOf(TestFacts.probed2Gb(), TestFacts.probed4Gb(), TestFacts.unprobed())) {
            val budget = BudgetPolicy.budget(facts)
            assertEquals(budget.cacheBudgetBytes, budget.targetBufferBytes)
            assertTrue(
                "targetBufferBytes must be positive on " + facts.model,
                budget.targetBufferBytes > 0L,
            )
            assertNotEquals(-1L, budget.targetBufferBytes)
            assertEquals(
                budget.targetBufferBytes,
                BudgetPolicy.bufferPlan(budget, 6_000_000L).targetBufferBytes,
            )
        }
        assertTrue(Mechanics.Budget.target_buffer_bytes_never_negative)
    }

    @Test
    fun `panic refill sits below the floor`() {
        val budget = BudgetPolicy.budget(TestFacts.probed2Gb())
        assertEquals(Mechanics.Budget.target_buffer_seconds_panic, budget.panicBufferSeconds)
        assertTrue(budget.panicBufferSeconds < Mechanics.Budget.target_buffer_seconds_floor)
    }

    @Test
    fun `tunneled playback is off unless the probe proves it`() {
        assertFalse(BudgetPolicy.budget(TestFacts.probed2Gb()).allowTunneled)
        val proven = TestFacts.probed2Gb().copy(decode = TestFacts.probed2Gb().decode.copy(tunneled = true))
        assertTrue(BudgetPolicy.budget(proven).allowTunneled)
        assertFalse(Mechanics.Probe.tunnel_default_enabled)
    }
}
