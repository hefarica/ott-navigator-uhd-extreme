package com.hfrc.ottnavigator.uhdextreme

import com.hfrc.ottnavigator.uhdextreme.compat.ThermalFacts
import com.hfrc.ottnavigator.uhdextreme.compat.ThermalSource
import com.hfrc.ottnavigator.uhdextreme.compat.ThermalStatus
import com.hfrc.ottnavigator.uhdextreme.profile.ProfileCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The encrypted-profile payload codec and its persistence fingerprint rules: a round-trip keeps
 * the measured facts, volatile readings do not change the fingerprint, and a stable fact does.
 */
class ProfileCodecTest {

    @Test
    fun `round trip preserves the measured facts`() {
        val facts = TestFacts.xiaomiFacts()
        val decoded = ProfileCodec.decode(ProfileCodec.encode(facts))
        assertEquals(facts, decoded)
    }

    @Test
    fun `garbage is rejected instead of guessed`() {
        assertNull(ProfileCodec.decode(""))
        assertNull(ProfileCodec.decode("not a profile"))
        assertNull(ProfileCodec.decode(ProfileCodec.HEADER + "\nsdk=not-a-number\n"))
    }

    @Test
    fun `fingerprint ignores volatile thermal and available ram`() {
        val facts = TestFacts.xiaomiFacts()
        val moved = facts.copy(
            availableRamMb = 777,
            thermal = ThermalFacts(status = ThermalStatus.SEVERE, source = ThermalSource.PLATFORM_STATUS),
        )
        assertEquals(ProfileCodec.fingerprint(facts), ProfileCodec.fingerprint(moved))
    }

    @Test
    fun `fingerprint tracks a stable fact`() {
        val facts = TestFacts.xiaomiFacts()
        assertNotEquals(
            ProfileCodec.fingerprint(facts),
            ProfileCodec.fingerprint(facts.copy(model = facts.model + "-other")),
        )
    }

    @Test
    fun `encoding is line-oriented and starts with the format header`() {
        val encoded = ProfileCodec.encode(TestFacts.twoGigabyteFacts())
        assertTrue(encoded.startsWith(ProfileCodec.HEADER + "\n"))
        assertTrue(encoded.contains("sdk=30"))
        assertTrue(encoded.contains("probeVersion="))
    }
}
