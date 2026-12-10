package com.hfrc.ottnavigator.uhdextreme

import android.Manifest
import android.app.PictureInPictureParams
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.hfrc.ottnavigator.uhdextreme.ingest.IngestPlaybackRequest
import com.hfrc.ottnavigator.uhdextreme.ingest.IngestionPlayerEngine
import com.hfrc.ottnavigator.uhdextreme.net.XtreamLiveStream
import com.hfrc.ottnavigator.uhdextreme.playback.FixtureChannels
import com.hfrc.ottnavigator.uhdextreme.playback.KeyAction
import com.hfrc.ottnavigator.uhdextreme.playback.KeyMapping
import com.hfrc.ottnavigator.uhdextreme.playback.PlaybackController
import com.hfrc.ottnavigator.uhdextreme.playback.TestHooks
import com.hfrc.ottnavigator.uhdextreme.player.ContentMeta
import com.hfrc.ottnavigator.uhdextreme.player.MediaSpec
import com.hfrc.ottnavigator.uhdextreme.settings.SettingMutation
import com.hfrc.ottnavigator.uhdextreme.ui.UhdApp
import com.hfrc.ottnavigator.uhdextreme.ui.UiActions

/**
 * The single TV activity: one Compose tree (profile panel, gated settings, player) plus the
 * deterministic debug hooks the device harness drives.
 *
 * Launch behaviour is intentionally deterministic: when the debug harness passes
 * `uhdextreme.test.url` the URL plays as soon as the probe has resolved and the service is bound;
 * `uhdextreme.test.channels=fixture-30` seeds the 30-channel list and starts channel 1. No manual
 * navigation is required for either. The [TestHooks.ACTION_DEBUG_COMMAND] broadcast remains the
 * alternative control path (handled by the debug-only receiver in src/debug).
 */
class MainActivity : ComponentActivity() {

    private var bound = false
    private var probeRunning = false
    private var pendingUrl: String? = null
    private var pendingChannels: String? = null
    private var pendingFormat: String? = null
    private var pendingIngestPlay: IngestPlaybackRequest? = null

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val local = binder as? PlaybackService.LocalBinder ?: return
            val controller = local.controller()
            if (controller == null) {
                AppGraph.ui.serviceConnected = false
                return
            }
            AppGraph.controller = controller
            AppGraph.ui.serviceConnected = true
            applyPending(controller)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            AppGraph.controller = null
            AppGraph.ui.serviceConnected = false
        }
    }

    private val actions = object : UiActions {
        override fun togglePlayPause() {
            val controller = AppGraph.controller
            if (controller == null) {
                pendingChannels = FixtureChannels.DIRECTORY
                ensureService()
                return
            }
            if (!controller.isActive) {
                controller.seedChannels(FixtureChannels.DIRECTORY)
                controller.playFirstChannel()
            } else {
                controller.togglePlayPause()
            }
        }

        override fun togglePip() {
            enterPipIfPossible()
        }

        override fun cycleQuality() {
            AppGraph.controller?.cycleQuality()
        }

        override fun nextChannel() {
            AppGraph.controller?.zapNext()
        }

        override fun setSetting(id: String, requested: String) {
            val mutation = AppGraph.setSetting(id, requested)
            AppGraph.ui.message = mutationMessage(id, mutation)
        }

        override fun flipSetting(id: String) {
            val mutation = AppGraph.flipSetting(id)
            AppGraph.ui.message = mutationMessage(id, mutation)
        }

        override fun reProbe() {
            startProbe()
        }

        // ---- Live/EPG ingestion: the controller does the network work, the activity owns
        // service start and the player hand-off. ----
        override fun ingestConnect(baseUrl: String, username: String, password: String) {
            AppGraph.ingestController.connect(baseUrl, username, password)
        }

        override fun ingestSelectCategory(categoryId: String?) {
            AppGraph.ingestController.selectCategory(categoryId)
        }

        override fun ingestLoadEpg(stream: XtreamLiveStream) {
            AppGraph.ingestController.loadEpg(stream)
        }

        override fun ingestPlayLive(streamId: Int) {
            startIngestPlayback(AppGraph.ingestController.liveRequest(streamId))
        }

        override fun ingestPlayCatchUp(streamId: Int, listingId: String) {
            startIngestPlayback(AppGraph.ingestController.catchUpRequest(streamId, listingId))
        }

        override fun ingestDisconnect() {
            AppGraph.ingestController.disconnect()
        }

        override fun ingestForget() {
            AppGraph.ingestController.forget()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppGraph.initialize(applicationContext)
        readLauncherExtras(intent)
        setContent {
            UhdApp(state = AppGraph.ui, actions = actions)
        }
        requestNotificationPermissionIfNeeded()
        startProbe()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readLauncherExtras(intent)
        val controller = AppGraph.controller
        if (controller != null) {
            applyPending(controller)
        } else {
            maybeAutoStart()
        }
    }

    override fun onStart() {
        super.onStart()
        // A controller that already exists (activity recreated while playback continued) is used
        // directly by the Compose player surface; nothing else to bind.
    }

    override fun onDestroy() {
        if (bound) {
            try {
                unbindService(connection)
            } catch (t: Throwable) {
                // The service may already be gone; unbinding is best effort.
            }
            bound = false
        }
        super.onDestroy()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val controller = AppGraph.controller
            if (controller != null && controller.isTestMode()) {
                when (val action = KeyMapping.decode(event.keyCode)) {
                    is KeyAction.Next -> {
                        controller.zapNext()
                        return true
                    }
                    is KeyAction.Previous -> {
                        controller.zapPrevious()
                        return true
                    }
                    is KeyAction.CycleQuality -> {
                        controller.cycleQuality()
                        return true
                    }
                    is KeyAction.Digit -> {
                        controller.takeDigit(action.value)
                        return true
                    }
                    is KeyAction.Commit -> {
                        controller.commitDirectEntry()
                        return true
                    }
                    null -> Unit
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (AppGraph.pipEnabled() && AppGraph.ui.playback.active) enterPipIfPossible()
    }

    // ------------------------------------------------------------------ probe / playback wiring

    private fun startProbe() {
        if (probeRunning) return
        probeRunning = true
        AppGraph.ui.probing = true
        AppGraph.ui.probeError = null
        val startedAt = SystemClock.elapsedRealtime()
        Thread {
            val result = try {
                AppGraph.profileRepository.resolve()
            } catch (t: Throwable) {
                null
            }
            val elapsed = SystemClock.elapsedRealtime() - startedAt
            runOnUiThread {
                probeRunning = false
                if (result == null) {
                    AppGraph.ui.probing = false
                    AppGraph.recordProbeFailure("probe failed before a profile could be resolved")
                    Log.e("UHDPROBE", "probe failed before a profile could be resolved")
                } else {
                    AppGraph.ui.probeDurationMs = elapsed
                    AppGraph.applyResolved(result)
                    maybeAutoStart()
                }
            }
        }.apply { name = "uhd-probe" }.start()
    }

    private fun readLauncherExtras(intent: Intent?) {
        if (intent == null || !AppGraph.isDebuggable) return
        pendingUrl = intent.getStringExtra(TestHooks.EXTRA_TEST_URL)?.takeIf { it.isNotBlank() }
        pendingChannels = intent.getStringExtra(TestHooks.EXTRA_TEST_CHANNELS)?.takeIf { it.isNotBlank() }
        pendingFormat = intent.getStringExtra(TestHooks.EXTRA_FORMAT)
    }

    private fun maybeAutoStart() {
        if (!AppGraph.isDebuggable) return
        if (pendingUrl == null && pendingChannels == null && pendingIngestPlay == null) return
        val existing = AppGraph.controller
        if (existing != null) {
            applyPending(existing)
        } else {
            ensureService()
        }
    }

    private fun applyPending(controller: PlaybackController) {
        val channels = pendingChannels
        val url = pendingUrl
        val ingest = pendingIngestPlay
        if (channels == null && url == null && ingest == null) return
        if (channels != null) controller.seedChannels(channels)
        if (url != null) {
            val format = pendingFormat?.let { TestHooks.formatFromName(it) } ?: TestHooks.formatFromUrl(url)
            controller.playUrl(url, format)
        } else if (channels != null) {
            controller.playFirstChannel()
        }
        if (ingest != null) {
            playIngestThroughPlayerEngine(ingest)
            AppGraph.ui.message = "playing " + ingest.label
            pendingIngestPlay = null
        }
        pendingUrl = null
        pendingChannels = null
        pendingFormat = null
    }

    /**
     * Play one ingestion request through the existing playback controller (the same Media3 +
     * QoE-wired path the Player tab uses). If no service is bound yet, remember the request and
     * start/bind the service; [applyPending] hands it over on connection.
     */
    private fun startIngestPlayback(request: IngestPlaybackRequest?) {
        if (request == null) {
            AppGraph.ui.ingest = AppGraph.ui.ingest.copy(
                error = "playback unavailable: connect a panel and select a catch-up channel first",
            )
            return
        }
        val controller = AppGraph.controller
        if (controller != null) {
            playIngestThroughPlayerEngine(request)
            AppGraph.ui.message = "playing " + request.label
        } else {
            pendingIngestPlay = request
            ensureService()
        }
    }

    /**
     * Reuse the existing single player through the `:core:player` PlayerEngine seam: the adapter
     * only delegates to the same PlaybackController, so no second engine or player is created.
     */
    private fun playIngestThroughPlayerEngine(request: IngestPlaybackRequest) {
        val profile = AppGraph.ui.profile
        if (profile == null) {
            AppGraph.ui.ingest = AppGraph.ui.ingest.copy(error = "device profile is not resolved yet")
            return
        }
        val engine = IngestionPlayerEngine(
            controllerProvider = { AppGraph.controller },
            snapshotProvider = { AppGraph.ui.playback },
        )
        try {
            engine.prepare(
                MediaSpec(
                    url = request.url,
                    format = request.format,
                    meta = ContentMeta(title = request.label, live = true),
                ),
                profile,
            )
        } catch (t: Throwable) {
            AppGraph.ui.ingest = AppGraph.ui.ingest.copy(
                error = "playback could not start: " + (t.message ?: t.javaClass.simpleName),
            )
        }
    }

    private fun ensureService() {
        if (AppGraph.resolved == null) {
            AppGraph.ui.message = "device profile is not resolved yet"
            return
        }
        val intent = Intent(this, PlaybackService::class.java)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
            if (!bound) {
                bindService(intent, connection, Context.BIND_AUTO_CREATE)
                bound = true
            }
        } catch (t: Throwable) {
            AppGraph.ui.message = "playback service could not start: " + t.javaClass.simpleName
            Log.e("UHDSERVICE", "service start failed: " + t.javaClass.simpleName)
        }
    }

    // ------------------------------------------------------------------ PiP / notifications

    private fun enterPipIfPossible() {
        if (!AppGraph.ui.playback.active) {
            AppGraph.ui.message = "PiP needs an active playback session"
            return
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                enterPictureInPictureMode(PictureInPictureParams.Builder().build())
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                @Suppress("DEPRECATION")
                enterPictureInPictureMode()
            }
        } catch (t: Throwable) {
            AppGraph.ui.message = "PiP unavailable: " + t.javaClass.simpleName
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            return
        }
        try {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
        } catch (t: Throwable) {
            // The foreground service still runs; only the notification is hidden by the platform.
        }
    }

    private fun mutationMessage(id: String, mutation: SettingMutation): String {
        return if (mutation.accepted) {
            "saved " + id + " = " + (mutation.value ?: "")
        } else {
            "refused " + id + ": " + (mutation.reason ?: "not supported")
        }
    }

    private companion object {
        const val REQUEST_NOTIFICATIONS: Int = 4102
    }
}
