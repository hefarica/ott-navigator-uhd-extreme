package com.hfrc.ottnavigator.uhdextreme.profile

import android.content.Context
import android.os.Build
import com.hfrc.ottnavigator.uhdextreme.StartupTrace
import com.hfrc.ottnavigator.uhdextreme.compat.CompatibilityPolicy
import com.hfrc.ottnavigator.uhdextreme.compat.DeviceFacts
import com.hfrc.ottnavigator.uhdextreme.compat.DeviceProfile
import com.hfrc.ottnavigator.uhdextreme.compat.ProbeFailure
import com.hfrc.ottnavigator.uhdextreme.compat.ProfileCache
import com.hfrc.ottnavigator.uhdextreme.compat.ProfileLoad
import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics
import com.hfrc.ottnavigator.uhdextreme.probe.AndroidCapabilityProbe
import com.hfrc.ottnavigator.uhdextreme.probe.ProbeResult
/**
 * The resolved profile and the evidence behind it, as the UI and the service consume it.
 *
 * @property profile the resolved profile; the conservative fallback when the probe failed or the
 *   facts were incoherent (the reasons are in [DeviceProfile.degradations]).
 * @property facts the measured facts the profile came from.
 * @property evidence human-readable probe rows for the profile screen.
 * @property fireOsName `ro.build.version.name` when the device exposed it.
 * @property persisted whether a profile blob is stored right now.
 * @property loadedFromCache whether a stored blob existed before this probe.
 * @property encryptionAvailable whether the stored blob is encrypted at rest (API 23+).
 * @property encryptionError why encryption is unavailable, when it is.
 * @property storeName the SharedPreferences file holding the blob.
 * @property fingerprint the stable facts fingerprint; changes only when a measured fact changes.
 * @property probeFailureCount probe steps that failed (non-zero forces the fallback profile).
 */
data class ResolvedProfile(
    val profile: DeviceProfile,
    val facts: DeviceFacts,
    val fireOsName: String?,
    val evidence: List<String>,
    val persisted: Boolean,
    val loadedFromCache: Boolean,
    val encryptionAvailable: Boolean,
    val encryptionError: String?,
    val storeName: String,
    val fingerprint: String,
    val probeFailureCount: Int,
    val requestedLargeHeap: Boolean,
)

/**
 * Probe -> policy -> encrypted persistence.
 *
 * The probe always runs at launch (it is the law: probe first), and the stored blob is the
 * crash-safe copy. It is rewritten only when the stable fingerprint changes, so a relaunch does
 * not rewrite an encrypted value with a new IV and break the device harness's settings-integrity
 * hashes.
 */
class ProfileRepository(context: Context) {

    private val probe = AndroidCapabilityProbe(context)
    private val store = EncryptedProfileStoreImpl(context).also {
        StartupTrace.mark("profile_store_created")
    }

    /** Resolve the profile for this launch. Never throws: a failed probe yields the fallback. */
    fun resolve(): ResolvedProfile {
        val cache = ProfileCache(store)
        val load: ProfileLoad = try {
            cache.load()
        } catch (t: Throwable) {
            ProfileLoad.Absent
        }
        StartupTrace.mark("profile_cache_loaded")
        val probeResult: ProbeResult = try {
            StartupTrace.mark("probe_begin")
            probe.probe().also { StartupTrace.mark("probe_end") }
        } catch (t: Throwable) {
            failedProbe(t)
        }
        val profile: DeviceProfile = try {
            CompatibilityPolicy.profile(probeResult.facts)
        } catch (t: Throwable) {
            CompatibilityPolicy.conservativeProfile(probeResult.facts)
        }
        val fingerprint = ProfileCodec.fingerprint(probeResult.facts)
        val storedFingerprint = storedFingerprint(load)
        val wantPersist = probeResult.facts.probeFailures.isEmpty() &&
            profile.probeVersion == Mechanics.Probe.probe_version
        if (wantPersist && storedFingerprint != fingerprint) {
            try {
                cache.store(profile, ProfileCodec.encode(probeResult.facts).toByteArray(Charsets.UTF_8))
            } catch (t: Throwable) {
                // Persistence is a cache, not a precondition: the resolved profile still stands.
            }
        }
        val blob = try {
            store.read()
        } catch (t: Throwable) {
            null
        }
        return ResolvedProfile(
            profile = profile,
            facts = probeResult.facts,
            fireOsName = probeResult.fireOsName,
            evidence = probeResult.evidence,
            persisted = blob != null,
            loadedFromCache = load is ProfileLoad.Loaded,
            encryptionAvailable = store.encryptionAvailable,
            encryptionError = store.encryptionError,
            storeName = store.storeName,
            fingerprint = fingerprint,
            probeFailureCount = probeResult.facts.probeFailures.size,
            requestedLargeHeap = probeResult.requestedLargeHeap,
        )
    }

    private fun storedFingerprint(load: ProfileLoad): String? {
        if (load !is ProfileLoad.Loaded) return null
        return try {
            val encoded = String(load.blob.ciphertext, Charsets.UTF_8)
            ProfileCodec.decode(encoded)?.let { ProfileCodec.fingerprint(it) }
        } catch (t: Throwable) {
            null
        }
    }

    private fun failedProbe(t: Throwable): ProbeResult {
        val sdk = Build.VERSION.SDK_INT
        val facts = DeviceFacts(
            sdkInt = sdk,
            manufacturer = Build.MANUFACTURER ?: "",
            model = Build.MODEL ?: "",
            isTelevision = false,
            totalRamMb = 0,
            device = Build.DEVICE ?: "unknown",
            abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown",
            probeFailures = listOf(
                ProbeFailure(
                    "probe",
                    t.javaClass.simpleName + ": " + (t.message ?: "no detail"),
                ),
            ),
        )
        return ProbeResult(
            facts = facts,
            fireOsName = null,
            evidence = listOf("probe: fatal " + t.javaClass.simpleName + ": " + (t.message ?: "no detail")),
            requestedLargeHeap = false,
        )
    }
}
