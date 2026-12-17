package com.hfrc.ottnavigator.uhdextreme

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.StatFs
import android.util.Log
import com.hfrc.ottnavigator.uhdextreme.compat.DeviceProfile
import com.hfrc.ottnavigator.uhdextreme.ingest.IngestController
import com.hfrc.ottnavigator.uhdextreme.ingest.IngestSettingsStore
import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics
import com.hfrc.ottnavigator.uhdextreme.net.ExternalPlaylistConfig
import com.hfrc.ottnavigator.uhdextreme.net.ExternalPlaylistSession
import com.hfrc.ottnavigator.uhdextreme.playback.PipDecision
import com.hfrc.ottnavigator.uhdextreme.playback.PipPolicy
import com.hfrc.ottnavigator.uhdextreme.playback.PlaybackController
import com.hfrc.ottnavigator.uhdextreme.playback.TestHooks
import com.hfrc.ottnavigator.uhdextreme.profile.ProfileRepository
import com.hfrc.ottnavigator.uhdextreme.profile.ResolvedProfile
import com.hfrc.ottnavigator.uhdextreme.settings.SettingMutation
import com.hfrc.ottnavigator.uhdextreme.settings.SettingsModel
import com.hfrc.ottnavigator.uhdextreme.settings.SettingsStore
import com.hfrc.ottnavigator.uhdextreme.ui.AppUiState

/** The recording quota check shown in the UI: both figures are bytes on internal storage. */
data class RecordingQuota(
    val freeBytes: Long,
    val requiredBytes: Long,
    val freeMb: Long,
    val requiredMb: Long,
    val sufficient: Boolean,
)

/**
 * Process-wide wiring: the resolved profile, the settings model, the probe repository and the
 * single playback controller hand-off between the activity and the foreground service.
 *
 * This is not a service locator for teammates: every dependency is created once here from the
 * application context, and the classes remain constructor-injectable for the pure tests.
 */
object AppGraph {

    private lateinit var appContext: Context

    val ui: AppUiState = AppUiState()

    lateinit var settingsStore: SettingsStore
        private set

    /**
     * Heavy objects are created lazily, off the first-frame path (G2 cold-start fix):
     * the encrypted profile store + probe repository on the probe worker, and the encrypted
     * ingest settings store on a background warm thread after the first frame. Constructing
     * `EncryptedSharedPreferences`/`MasterKey` on the main thread was a measurable startup cost.
     */
    val profileRepository: ProfileRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        ProfileRepository(appContext)
    }

    /** Secure panel settings + the ingestion client controller for the Live/EPG tab. */
    val ingestStore: IngestSettingsStore by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        IngestSettingsStore(appContext)
    }

    val ingestController: IngestController by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        IngestController(ingestStore) { newState -> ui.ingest = newState }.also { controller ->
            val loaded = controller.loadSaved()
            ui.ingest = loaded
            loaded.externalPlaylist?.let { setExternalPlaylist(it) }
        }
    }

    @Volatile
    private var ingestWarmStarted: Boolean = false

    /** Runtime external JWT/HLS playlist config; null means Xtream-only playback. */
    @Volatile
    var externalConfig: ExternalPlaylistConfig? = null
        private set

    @Volatile
    private var externalSession: ExternalPlaylistSession? = null

    var settings: SettingsModel? = null
        private set

    var resolved: ResolvedProfile? = null
        private set

    /** Set by [PlaybackService] when its controller exists; null until the service is bound. */
    var controller: PlaybackController? = null

    /** Set by [PlaybackService] so the debug broadcast receiver can drive the live player. */
    var debugCommandHandler: ((TestHooks.DebugCommand) -> Unit)? = null

    val isDebuggable: Boolean
        get() = (appContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    val context: Context
        get() = appContext

    /** Idempotent: Application.onCreate and the first Activity both call it. */
    fun initialize(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext
        com.hfrc.ottnavigator.uhdextreme.playback.LabStore.start(appContext)
        settingsStore = SettingsStore(appContext)
        // Deliberately no ProfileRepository / IngestSettingsStore here: both create an
        // EncryptedSharedPreferences + MasterKey, which is keystore/prefs I/O on the main thread.
        // The probe worker creates the profile repository and the ingest warm thread creates the
        // ingestion store, both after the UI exists.
    }

    /**
     * Create the encrypted ingest store/controller off the main thread and load any saved panel.
     * Called after the first frame; safe to call more than once. A failure only leaves the
     * Live/EPG tab in its default state, never blocks startup.
     */
    fun warmIngestAsync() {
        if (ingestWarmStarted) return
        ingestWarmStarted = true
        Thread {
            try {
                StartupTrace.mark("ingest_warm_start")
                // Accessing the lazy property performs the encrypted store creation + loadSaved.
                @Suppress("UNUSED_VARIABLE")
                val warm = ingestController
                StartupTrace.mark("ingest_warm_done")
            } catch (t: Throwable) {
                Log.w(StartupTrace.TAG, "ingest warm failed: " + t.javaClass.simpleName)
            }
        }.apply {
            name = "uhd-ingest-warm"
            isDaemon = true
        }.start()
    }

    /** Install the runtime external-playlist config used by playback headers/token refresh. */
    fun setExternalPlaylist(config: ExternalPlaylistConfig?) {
        externalConfig = config
        externalSession = config
            ?.takeIf { it.validationError() == null }
            ?.let { ExternalPlaylistSession(it) }
    }

    fun externalPlaybackHeaders(): Map<String, String> =
        try {
            externalSession?.headers() ?: emptyMap()
        } catch (t: Throwable) {
            emptyMap()
        }

    fun refreshExternalToken(): Boolean =
        try {
            externalSession?.refreshToken() == true
        } catch (t: Throwable) {
            false
        }

    /**
     * Install a resolved profile: load persisted settings, force refused gated toggles off,
     * publish the evidence and write the deterministic debug snapshot. Runs on the UI thread.
     */
    fun applyResolved(result: ResolvedProfile) {
        resolved = result
        val model = SettingsModel()
        model.load(settingsStore.readAll())
        // Deliberately do not persist a "sanitised" value for a gate the profile currently
        // refuses: the profile's support verdict can move with the thermal sample (native-4K
        // support on a 2 GB box), and a write here would make the harness settings-integrity
        // hashes differ between two launches. Effective state is enforced by the model and shown
        // by the UI; the stored value only changes when the user's accepted mutation changes it.
        settings = model

        ui.profile = result.profile
        ui.facts = result.facts
        ui.evidence = result.evidence
        ui.fireOsName = result.fireOsName
        ui.encryptionAvailable = result.encryptionAvailable
        ui.encryptionError = result.encryptionError
        ui.profilePersisted = result.persisted
        ui.profileLoadedFromCache = result.loadedFromCache
        ui.profileFingerprint = result.fingerprint
        ui.storeName = result.storeName
        ui.requestedLargeHeap = result.requestedLargeHeap
        ui.probeFailureCount = result.probeFailureCount
        ui.settingsModel = model
        ui.probeError = null
        ui.probing = false
        ui.settingsRevision++
        settingsStore.writeDebugSnapshot(model.snapshotJson(result.profile))
        // SelfCheck is debug-only and CPU-bound: the activity runs it after the first frame and
        // publishes the summary here. It no longer runs on the main thread inside this method.
    }

    /** Publish the deferred debug self-check summary (called after the first frame). */
    fun applySelfCheck(summary: String?) {
        ui.selfCheck = summary
    }

    /** Record a failed probe (the repository already resolves to the conservative profile). */
    fun recordProbeFailure(message: String) {
        ui.probing = false
        ui.probeError = message
    }

    /** Apply one settings mutation through the model's gate-aware setter and persist it. */
    fun setSetting(id: String, requested: String): SettingMutation {
        val model = settings ?: return SettingMutation(false, null, "no settings model")
        val profile = ui.profile ?: return SettingMutation(false, null, "no device profile")
        val mutation = model.setValue(id, requested, profile)
        if (mutation.accepted) {
            settingsStore.write(id, mutation.value ?: requested)
            ui.settingsRevision++
            ui.message = null
            settingsStore.writeDebugSnapshot(model.snapshotJson(profile))
        }
        return mutation
    }

    /** Flip a boolean row through the same gate-aware path. */
    fun flipSetting(id: String): SettingMutation {
        val model = settings ?: return SettingMutation(false, null, "no settings model")
        val profile = ui.profile ?: return SettingMutation(false, null, "no device profile")
        val mutation = model.flip(id, profile)
        if (mutation.accepted) {
            settingsStore.write(id, mutation.value ?: "false")
            ui.settingsRevision++
            ui.message = null
            settingsStore.writeDebugSnapshot(model.snapshotJson(profile))
        }
        return mutation
    }

    /** Rewrite the deterministic debug snapshot on demand (`TEST_SNAPSHOT` broadcast). */
    fun writeDebugSnapshot() {
        val model = settings ?: return
        val profile = ui.profile ?: return
        settingsStore.writeDebugSnapshot(model.snapshotJson(profile))
    }

    /** PiP requires the persisted setting, the profile gate and active playback. */
    fun pipDecision(): PipDecision = PipPolicy.decide(
        pipSettingEnabled = settings?.value("pip") != "false",
        profileAllowsPip = ui.profile?.budget?.allowPip == true,
        playbackActive = ui.playback.active,
    )

    /** Kept for callers that only need the boolean; the decision carries the refusal reason. */
    fun pipEnabled(): Boolean = pipDecision().allowed

    /**
     * Estimate the internal-storage need for a full-length recording at the contract's maximum
     * ladder bitrate, and compare it with the free space. Both figures derive from Mechanics:
     * the ceiling bitrate and the 2 h conformance window; the 1000 factor is the kbps unit.
     */
    fun recordingQuota(): RecordingQuota {
        val freeBytes = try {
            StatFs(appContext.filesDir.absolutePath).availableBytes
        } catch (t: Throwable) {
            0L
        }
        val requiredBytes = Mechanics.Ladder.bitrate_max.toLong() * KILOBIT_IN_BITS *
            Mechanics.Conformance.soak_seconds.toLong() / Mechanics.Budget.bits_per_byte
        return RecordingQuota(
            freeBytes = freeBytes,
            requiredBytes = requiredBytes,
            freeMb = freeBytes / Mechanics.Budget.bytes_per_megabyte,
            requiredMb = requiredBytes / Mechanics.Budget.bytes_per_megabyte,
            sufficient = freeBytes >= requiredBytes,
        )
    }

    private const val KILOBIT_IN_BITS: Long = 1000L
}
