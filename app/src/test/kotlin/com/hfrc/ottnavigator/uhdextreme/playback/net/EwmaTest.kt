package com.hfrc.ottnavigator.uhdextreme.playback.net

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EwmaTest {

    @Test
    fun `alpha is exp(-ln2 over halfLife)`() {
        assertEquals(exp(-ln(2.0) / 3.0), Ewma(3.0).alpha, 1e-12)
        assertEquals(exp(-ln(2.0) / 9.0), Ewma(9.0).alpha, 1e-12)
        assertTrue(Ewma(3.0).alpha < Ewma(9.0).alpha)
    }

    @Test
    fun `one sample is returned without bias after zero-factor correction`() {
        val ewma = Ewma(3.0)
        ewma.sample(0.25, 2_000_000.0)
        assertEquals(2_000_000.0, ewma.getEstimate(), 1e-6)
        assertEquals(0.25, ewma.totalWeight, 1e-12)
    }

    @Test
    fun `weighted samples follow the hlsjs recurrence`() {
        val halfLife = 3.0
        val ewma = Ewma(halfLife)
        val alpha = exp(-ln(2.0) / halfLife)
        ewma.sample(1.0, 1_000_000.0)
        val afterFirst = (1.0 - alpha) * 1_000_000.0 + alpha * 0.0
        ewma.sample(2.0, 3_000_000.0)
        val expectedEstimate = (1.0 - alpha.pow(2.0)) * 3_000_000.0 + alpha.pow(2.0) * afterFirst
        val expectedWeight = alpha.pow(2.0) * 1.0 + 2.0
        assertEquals(expectedWeight, ewma.totalWeight, 1e-12)
        val zeroFactor = 1.0 - alpha.pow(expectedWeight)
        assertEquals(expectedEstimate / zeroFactor, ewma.getEstimate(), 1e-6)
    }

    @Test
    fun `larger weight moves the estimate towards the new value`() {
        val short = Ewma(3.0)
        val long = Ewma(3.0)
        short.sample(1.0, 1_000_000.0)
        long.sample(4.0, 1_000_000.0)
        short.sample(1.0, 3_000_000.0)
        long.sample(4.0, 3_000_000.0)
        assertTrue(long.getEstimate() > short.getEstimate())
    }
}
