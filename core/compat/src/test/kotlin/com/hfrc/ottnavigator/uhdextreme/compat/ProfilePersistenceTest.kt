package com.hfrc.ottnavigator.uhdextreme.compat

import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The encrypted-persistence contract: the module only declares the store seam, but the probe
 * version rule is real and testable here.
 */
class ProfilePersistenceTest {

    private class FakeStore(
        var blob: StoredProfileBlob? = null,
        var writes: Int = 0,
        var erases: Int = 0,
    ) : EncryptedProfileStore {
        override fun read(): StoredProfileBlob? = blob

        override fun write(blob: StoredProfileBlob) {
            this.blob = blob
            writes += 1
        }

        override fun erase() {
            blob = null
            erases += 1
        }
    }

    @Test
    fun `nothing stored is reported as absent`() {
        val cache = ProfileCache(FakeStore())
        assertEquals(ProfileLoad.Absent, cache.load())
    }

    @Test
    fun `a stored profile loads when the probe version matches`() {
        val ciphertext = byteArrayOf(1, 2, 3, 4)
        val store = FakeStore(StoredProfileBlob(Mechanics.Probe.probe_version, ciphertext))
        val cache = ProfileCache(store)
        val loaded = cache.load()
        assertTrue(loaded is ProfileLoad.Loaded)
        val blob = (loaded as ProfileLoad.Loaded).blob
        assertEquals(Mechanics.Probe.probe_version, blob.probeVersion)
        assertArrayEquals(ciphertext, blob.ciphertext)
    }

    @Test
    fun `a stale probe version is erased and reported instead of used`() {
        val staleVersion = Mechanics.Probe.probe_version - 1
        val store = FakeStore(StoredProfileBlob(staleVersion, byteArrayOf(9)))
        val cache = ProfileCache(store)
        val loaded = cache.load()
        assertTrue(loaded is ProfileLoad.StaleProbeVersion)
        val stale = loaded as ProfileLoad.StaleProbeVersion
        assertEquals(staleVersion, stale.stored)
        assertEquals(Mechanics.Probe.probe_version, stale.expected)
        assertEquals(1, store.erases)
        assertNull(store.blob)
    }

    @Test
    fun `storing stamps the profile's probe version and writes ciphertext only`() {
        val store = FakeStore()
        val cache = ProfileCache(store)
        val profile = CompatibilityPolicy.profile(TestFacts.probed2Gb())
        val ciphertext = byteArrayOf(7, 7, 7)
        cache.store(profile, ciphertext)
        assertEquals(1, store.writes)
        assertEquals(profile.probeVersion, store.blob!!.probeVersion)
        assertArrayEquals(ciphertext, store.blob!!.ciphertext)

        cache.erase()
        assertEquals(1, store.erases)
        assertEquals(ProfileLoad.Absent, cache.load())
    }

    @Test
    fun `a profile built against another contract version is refused on load`() {
        val store = FakeStore()
        val cache = ProfileCache(store, expectedProbeVersion = Mechanics.Probe.probe_version)
        val profile = CompatibilityPolicy.profile(
            TestFacts.probed2Gb().copy(probeVersion = Mechanics.Probe.probe_version + 1),
        )
        cache.store(profile, byteArrayOf(5))
        val loaded = cache.load()
        assertTrue(loaded is ProfileLoad.StaleProbeVersion)
    }
}
