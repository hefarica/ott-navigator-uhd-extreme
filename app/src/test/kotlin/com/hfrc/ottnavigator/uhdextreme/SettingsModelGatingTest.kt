package com.hfrc.ottnavigator.uhdextreme

import com.hfrc.ottnavigator.uhdextreme.compat.SettingsGate
import com.hfrc.ottnavigator.uhdextreme.settings.SettingsCatalog
import com.hfrc.ottnavigator.uhdextreme.settings.SettingsModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The mutating proof that a capability the resolved profile did not support cannot be switched
 * on, and that a stale persisted `true` is forced off. Pure JVM; no Android call.
 */
class SettingsModelGatingTest {

    @Test
    fun `unsupported capabilities cannot be enabled`() {
        val profile = TestFacts.twoGigabyteProfile()
        val model = SettingsModel()
        val refused = listOf(
            SettingsGate.TUNNELED_PLAYBACK,
            SettingsGate.ML_CHAIN_X4,
            SettingsGate.ML_MODEL_REAL_ESRGAN_X4,
            SettingsGate.RESOLUTION_6K,
            SettingsGate.AUDIO_PASSTHROUGH_ATMOS,
        )
        for (id in refused) {
            val before = model.value(id)
            val mutation = model.setToggle(id, true, profile)
            assertFalse(id + " must be refused by the 2 GB profile", mutation.accepted)
            assertNotNull(id + " refusal must carry a visible reason", mutation.reason)
            assertEquals(id + " stored value must not change on refusal", before, model.value(id))
            assertFalse(id + " effective state must stay off", model.effectiveOn(id, profile))
        }
    }

    @Test
    fun `xiaomi profile refuses operating rate and tunneled playback`() {
        val profile = TestFacts.xiaomiProfile()
        val model = SettingsModel()
        val rate = model.setToggle(SettingsGate.OPERATING_RATE, true, profile)
        val tunnel = model.setToggle(SettingsGate.TUNNELED_PLAYBACK, true, profile)
        assertFalse("KEY_OPERATING_RATE must be refused on the Xiaomi quirk", rate.accepted)
        assertTrue(rate.reason.orEmpty().contains("KEY_OPERATING_RATE", ignoreCase = true))
        assertFalse("tunneled playback must be refused", tunnel.accepted)
        assertNotNull(tunnel.reason)
    }

    @Test
    fun `sanitize forces a stale persisted true off`() {
        val profile = TestFacts.twoGigabyteProfile()
        val model = SettingsModel()
        assertTrue(model.load(mapOf(SettingsGate.ML_CHAIN_X4 to "true")) > 0)
        assertTrue("precondition: the stale value is stored as on", model.isOn(SettingsGate.ML_CHAIN_X4))
        val changed = model.sanitize(profile)
        assertEquals("false", changed[SettingsGate.ML_CHAIN_X4])
        assertFalse(model.isOn(SettingsGate.ML_CHAIN_X4))
        assertFalse(model.effectiveOn(SettingsGate.ML_CHAIN_X4, profile))
    }

    @Test
    fun `a supported toggle still changes`() {
        val profile = TestFacts.twoGigabyteProfile()
        val model = SettingsModel()
        val mutation = model.setToggle(SettingsGate.SHARPEN_CHAIN_CAS, true, profile)
        assertTrue("CAS is in the 2 GB sharpen chain", mutation.accepted)
        assertEquals("true", mutation.value)
        assertTrue(model.effectiveOn(SettingsGate.SHARPEN_CHAIN_CAS, profile))
    }

    @Test
    fun `snapshot is deterministic and excludes per-launch verdicts`() {
        val profile = TestFacts.twoGigabyteProfile()
        val model = SettingsModel()
        val first = model.snapshotJson(profile)
        val second = model.snapshotJson(profile)
        assertEquals(first, second)
        assertTrue(first.contains("\"probeVersion\":1"))
        assertFalse("per-launch capability verdicts would break settings-integrity", first.contains("\"supported\""))
        assertFalse("the snapshot must not carry a timestamp", first.contains("\"at\""))
    }

    @Test
    fun `every SettingsGate id has a catalogue row`() {
        val catalogueIds = SettingsCatalog.rows.map { it.id }.toSet()
        for (id in SettingsGate.knownIds) {
            assertTrue(id + " is missing from SettingsCatalog", id in catalogueIds)
        }
    }
}
