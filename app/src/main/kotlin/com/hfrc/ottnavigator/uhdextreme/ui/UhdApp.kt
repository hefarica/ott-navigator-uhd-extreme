package com.hfrc.ottnavigator.uhdextreme.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import com.hfrc.ottnavigator.uhdextreme.AppGraph
import com.hfrc.ottnavigator.uhdextreme.StartupTrace
import com.hfrc.ottnavigator.uhdextreme.compat.DeviceProfile
import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics
import com.hfrc.ottnavigator.uhdextreme.net.XtreamLiveStream
import com.hfrc.ottnavigator.uhdextreme.net.ExternalPlaylistConfig
import com.hfrc.ottnavigator.uhdextreme.playback.PlaybackSnapshot
import com.hfrc.ottnavigator.uhdextreme.settings.SettingKind
import com.hfrc.ottnavigator.uhdextreme.settings.SettingSpec
import com.hfrc.ottnavigator.uhdextreme.settings.SettingsCatalog
import com.hfrc.ottnavigator.uhdextreme.settings.SettingsModel

/** What the TV UI can ask the activity to do; the activity owns service/probe/PiP access. */
interface UiActions {
    fun togglePlayPause()
    fun togglePip()
    fun cycleQuality()
    fun nextChannel()
    fun setSetting(id: String, requested: String)
    fun flipSetting(id: String)
    fun reProbe()

    // ---- Live/EPG ingestion (base URL switching, lists, EPG, catch-up) ----
    fun ingestConnect(baseUrl: String, username: String, password: String)
    fun ingestSelectCategory(categoryId: String?)
    fun ingestLoadEpg(stream: XtreamLiveStream)
    fun ingestPlayLive(streamId: Int)
    fun ingestPlayCatchUp(streamId: Int, listingId: String)
    fun ingestDisconnect()
    fun ingestForget()
    fun ingestSaveExternal(config: ExternalPlaylistConfig)
    fun ingestPlayExternal()
}

/**
 * The single Compose-for-TV tree: profile header, four tabs (Player, Live/EPG, Gated settings,
 * Device profile), D-pad focus on every actionable row and touch through the same clickable
 * modifiers. One activity, one tree: the settings screen, the ingestion screen and the player are
 * tabs of the same surface.
 */
@Composable
fun UhdApp(state: AppUiState, actions: UiActions) {
    var tab by remember { mutableStateOf(0) }
    val firstTabFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // The first Compose frame is the user-visible launch boundary; `am start -W` TotalTime
        // and this mark are the two halves of the cold-start measurement.
        withFrameNanos { StartupTrace.mark("compose_first_frame") }
        try {
            firstTabFocus.requestFocus()
        } catch (t: Throwable) {
            // Focus is a nicety: the harness drives playback from extras/key events anyway.
        }
    }
    Column(modifier = Modifier.fillMaxSize().background(Palette.backdrop)) {
        Header(state)
        TabRow(
            selected = tab,
            firstTabFocus = firstTabFocus,
            onSelect = { tab = it },
        )
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                0 -> PlayerScreen(state, actions)
                1 -> IngestScreen(state, actions)
                2 -> SettingsScreen(state, actions)
                else -> ProfileScreen(state, actions)
            }
        }
        state.message?.let { message ->
            BasicText(
                text = message,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Palette.panel)
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                style = TextStyle(color = Palette.blue, fontSize = 13.sp),
            )
        }
    }
}

// ---------------------------------------------------------------------- header / tabs

@Composable
private fun Header(state: AppUiState) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Palette.panel)
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = "OTT NAVIGATOR UHD EXTREME",
                style = TextStyle(
                    color = Palette.accent,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Spacer(Modifier.width(20.dp))
            BasicText(
                text = profileLine(state),
                style = TextStyle(color = Palette.text, fontSize = 12.sp),
                maxLines = 1,
            )
        }
        if (state.probing) {
            BasicText(
                text = "probing device capabilities…",
                style = TextStyle(color = Palette.blue, fontSize = 12.sp),
            )
        }
        val profile = state.profile
        if (profile != null && profile.degraded) {
            val first = profile.degradations.firstOrNull()
            BasicText(
                text = "limited profile: " + profile.degradations.size + " degradation(s) — " +
                    (first?.code ?: "") + ": " + (first?.detail ?: ""),
                style = TextStyle(color = Palette.warn, fontSize = 12.sp),
                maxLines = 2,
            )
        }
    }
}

private fun profileLine(state: AppUiState): String {
    val profile = state.profile ?: return "profile pending"
    val facts = state.facts
    return (facts?.model ?: "") + " · " + profile.ramClass.name +
        " · ceiling " + profile.budget.maxWidth + "x" + profile.budget.maxHeight + "@" + profile.budget.maxFps +
        " · " + profile.capabilities.dynamicRange +
        " · " + profile.budget.maxPanels + " panels" +
        " · sdk " + (facts?.sdkInt ?: 0)
}

@Composable
private fun TabRow(selected: Int, firstTabFocus: FocusRequester, onSelect: (Int) -> Unit) {
    val tabs = listOf("Player", "Live / EPG", "Settings (gated)", "Device profile")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Palette.backdrop)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        tabs.forEachIndexed { index, label ->
            val focused = remember { mutableStateOf(false) }
            var modifier = Modifier
                .onFocusChanged { focused.value = it.isFocused }
                .clickable { onSelect(index) }
                .background(if (index == selected) Palette.accent.copy(alpha = 0.22f) else Palette.panel)
                .border(
                    1.dp,
                    if (focused.value) Palette.accent else Palette.line,
                )
                .padding(horizontal = 18.dp, vertical = 8.dp)
            if (index == 0) {
                modifier = modifier.focusRequester(firstTabFocus)
            }
            BasicText(
                text = label,
                modifier = modifier,
                style = TextStyle(
                    color = if (index == selected) Palette.accent else Palette.text,
                    fontSize = 14.sp,
                    fontWeight = if (index == selected) FontWeight.Bold else FontWeight.Normal,
                ),
            )
        }
    }
}

// ---------------------------------------------------------------------- player

@Composable
private fun PlayerScreen(state: AppUiState, actions: UiActions) {
    val snapshot = state.playback
    val controller = AppGraph.controller
    // Subscribe to serviceConnected so the surface binds the player when the service comes up.
    val connected = state.serviceConnected
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black),
        ) {
            // G2-fix: do not inflate Media3's PlayerView on the first frame. Before the service
            // is bound there is nothing to render, and PlayerView inflation was pure startup
            // cost. The overlay below already paints the placeholder.
            val surfaceReady = connected || controller != null || snapshot.active
            if (surfaceReady) {
                AndroidView(
                    factory = { context ->
                        PlayerView(context).apply {
                            useController = false
                            setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                            setKeepContentOnPlayerReset(true)
                        }
                    },
                    update = { view ->
                        view.player = if (connected || controller != null) AppGraph.controller?.exoPlayer else null
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (!snapshot.renderedFirstFrame) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Palette.backdrop.copy(alpha = 0.92f))
                        .padding(20.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    BasicText(
                        text = if (snapshot.active) {
                            "CHANNEL " + snapshot.channelNumber + " · CONNECTING"
                        } else {
                            "NO PLAYBACK"
                        },
                        style = TextStyle(
                            color = Palette.accent,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    BasicText(
                        text = snapshot.quality.ifEmpty { "quality —" } + " · " + snapshot.playerState.name,
                        style = TextStyle(color = Palette.text, fontSize = 16.sp),
                    )
                    BasicText(
                        text = "the picture appears as soon as the first frame is rendered",
                        style = TextStyle(color = Palette.dim, fontSize = 12.sp),
                    )
                }
            }
        }
        Spacer(Modifier.width(1.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ActionButton("Play / pause", onClick = actions::togglePlayPause)
            ActionButton("PiP", onClick = actions::togglePip)
            ActionButton("Next channel", onClick = actions::nextChannel)
            ActionButton("Quality", onClick = actions::cycleQuality)
            Spacer(Modifier.width(12.dp))
            BasicText(
                text = snapshot.summary,
                style = TextStyle(color = Palette.text, fontSize = 13.sp),
            )
        }
        BasicText(
            text = statusLine(snapshot),
            style = TextStyle(color = Palette.dim, fontSize = 12.sp),
            maxLines = 2,
        )
    }
}

private fun statusLine(snapshot: PlaybackSnapshot): String =
    "dropped=" + snapshot.droppedFrames +
        " buffer=" + snapshot.bufferMs + "ms" +
        " thermal=" + snapshot.thermal.name +
        " rung=" + snapshot.rung +
        " channels=" + snapshot.channelCount +
        " digits='" + snapshot.digits + "'" +
        " last=" + snapshot.lastSwitch +
        (if (snapshot.error != null) " error=" + snapshot.error else "")

// ---------------------------------------------------------------------- settings

@Composable
private fun SettingsScreen(state: AppUiState, actions: UiActions) {
    val profile = state.profile
    val revision = state.settingsRevision
    if (profile == null) {
        WaitingForProfile()
        return
    }
    val model = state.settingsModel ?: return
    val gateStates = remember(profile, revision) {
        model.gateStates(profile).associate { (spec, gate) -> spec.id to gate }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        SettingsCatalog.sections.forEach { section ->
            item(key = "section-" + section) { SectionHeader(section) }
            items(SettingsCatalog.rowsIn(section), key = { it.id }) { spec ->
                val gate = gateStates[spec.id]
                val enabled = gate?.enabled ?: (spec.kind != SettingKind.INFO)
                SettingRow(
                    spec = spec,
                    enabled = enabled,
                    capabilityGated = gate != null,
                    value = model.value(spec.id) ?: "",
                    reason = gate?.reason,
                    onActivate = {
                        when (spec.kind) {
                            SettingKind.TOGGLE -> actions.flipSetting(spec.id)
                            SettingKind.CHOICE -> {
                                if (spec.values.isNotEmpty()) {
                                    val current = spec.values.indexOf(model.value(spec.id))
                                    val next = spec.values[(current + 1) % spec.values.size]
                                    actions.setSetting(spec.id, next)
                                }
                            }
                            SettingKind.INFO -> Unit
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun SettingRow(
    spec: SettingSpec,
    enabled: Boolean,
    capabilityGated: Boolean,
    value: String,
    reason: String?,
    onActivate: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val actionable = enabled && spec.kind != SettingKind.INFO
    var modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 3.dp)
    if (actionable) {
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .clickable { onActivate() }
    }
    modifier = modifier
        .background(if (enabled) Palette.panel else Palette.panel.copy(alpha = 0.35f))
        .border(1.dp, if (focused) Palette.accent else Palette.line)
        .padding(horizontal = 14.dp, vertical = 8.dp)
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                text = spec.label,
                style = TextStyle(
                    color = if (enabled) Palette.text else Palette.dim,
                    fontSize = 15.sp,
                ),
            )
            BasicText(
                text = if (spec.kind == SettingKind.TOGGLE && capabilityGated && !enabled) {
                    "OFF"
                } else {
                    displayValue(spec, value)
                },
                style = TextStyle(
                    color = if (enabled) Palette.accent else Palette.dim,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }
        BasicText(
            text = spec.description,
            style = TextStyle(color = Palette.dim, fontSize = 11.sp),
            maxLines = 1,
        )
        if (!enabled) {
            if (capabilityGated) {
                BasicText(
                    text = "DISABLED — " + (reason ?: "not supported by the device profile"),
                    style = TextStyle(color = Palette.warn, fontSize = 11.sp),
                    maxLines = 2,
                )
            } else {
                BasicText(
                    text = "read-only in this slice",
                    style = TextStyle(color = Palette.dim, fontSize = 11.sp),
                )
            }
        }
    }
}

private fun displayValue(spec: SettingSpec, value: String): String = when (spec.kind) {
    SettingKind.TOGGLE -> if (value == "true") "ON" else "OFF"
    SettingKind.CHOICE, SettingKind.INFO -> value
}

// ---------------------------------------------------------------------- profile

@Composable
private fun ProfileScreen(state: AppUiState, actions: UiActions) {
    val profile = state.profile
    val quota = remember(profile, state.settingsRevision) { AppGraph.recordingQuota() }
    val recordingOn = state.settingsModel?.isOn("recording") != false
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ActionButton("Re-probe", onClick = actions::reProbe)
                BasicText(
                    text = "probe: " + state.probeDurationMs + " ms" +
                        (if (state.probeError != null) " · FAILED: " + state.probeError else ""),
                    style = TextStyle(color = Palette.text, fontSize = 13.sp),
                )
            }
        }
        item { SectionHeader("Resolved profile") }
        if (profile == null) {
            item { BodyText("waiting for the probe…") }
        } else {
            items(profileRows(profile)) { row -> InfoRow(row.first, row.second) }
            item { SectionHeader("Degradations (visible reasons)") }
            if (profile.degradations.isEmpty()) {
                item { BodyText("none: every capability was proven by the probe") }
            } else {
                items(profile.degradations) { degradation ->
                    InfoRow(degradation.code, degradation.detail)
                }
            }
        }
        item { SectionHeader("Persistence") }
        item { InfoRow("encryption", if (state.encryptionAvailable) "encrypted (EncryptedSharedPreferences, API 23+)" else "UNAVAILABLE — " + (state.encryptionError ?: "no encrypted store")) }
        item { InfoRow("store", state.storeName) }
        item { InfoRow("profile persisted", state.profilePersisted.toString()) }
        item { InfoRow("loaded from cache", state.profileLoadedFromCache.toString()) }
        item { InfoRow("facts fingerprint", state.profileFingerprint.take(24)) }
        item { InfoRow("probe failures", state.probeFailureCount.toString()) }
        item { InfoRow("fire os name", state.fireOsName ?: "<absent>") }
        item { InfoRow("large heap requested", state.requestedLargeHeap.toString()) }
        item { SectionHeader("Recording quota (internal storage)") }
        item {
            InfoRow(
                "free / required",
                quota.freeMb.toString() + " MB / " + quota.requiredMb + " MB (2 h at the ladder ceiling bitrate)",
            )
        }
        if (recordingOn && !quota.sufficient) {
            item {
                BasicText(
                    text = "WARNING: internal storage is below the estimated recording quota; " +
                        "recordings would be refused rather than silently truncated.",
                    style = TextStyle(color = Palette.warn, fontSize = 12.sp),
                    maxLines = 3,
                )
            }
        }
        item { SectionHeader("Executed self-check") }
        item { BodyText(state.selfCheck ?: "not run (release build)") }
        item { SectionHeader("Probe evidence") }
        items(state.evidence) { line -> InfoRow("", line) }
    }
}

private fun profileRows(profile: DeviceProfile): List<Pair<String, String>> {
    val capabilities = profile.capabilities
    val budget = profile.budget
    val passthrough = capabilities.audioPassthrough.map { it.name }.sorted().joinToString(",")
    return listOf(
        "ceiling" to (budget.maxWidth.toString() + "x" + budget.maxHeight + "@" + budget.maxFps),
        "ram class" to profile.ramClass.name,
        "cache budget" to (budget.cacheBudgetBytes.toString() + " bytes"),
        "targetBufferBytes" to (budget.targetBufferBytes.toString() + " bytes (explicit, never -1)"),
        "panic buffer" to (budget.panicBufferSeconds.toString() + " s"),
        "tunneled playback" to budget.allowTunneled.toString(),
        "6K allowed" to budget.allowSixK.toString(),
        "multiview panels" to budget.maxPanels.toString(),
        "picture in picture" to budget.allowPip.toString(),
        "decoder instances" to capabilities.maxDecoderInstances.toString(),
        "surface view required" to capabilities.surfaceViewRequired.toString(),
        "KEY_OPERATING_RATE allowed" to capabilities.operatingRateAllowed.toString(),
        "dynamic range" to capabilities.dynamicRange,
        "hevc main10 / av1" to (capabilities.hevcMain10.toString() + " / " + capabilities.av1),
        "hdr10 / hlg / dolby vision" to
            (capabilities.hdr10.toString() + " / " + capabilities.hlg + " / " + capabilities.dolbyVision),
        "audio passthrough" to (if (passthrough.isEmpty()) "<none announced>" else passthrough),
        "ml upscaling / x4 chain" to (profile.ml.upscaling.toString() + " / " + profile.ml.x4Chain),
        "forbidden ml models" to (profile.ml.forbiddenModels.sorted().joinToString(",").ifEmpty { "<none>" }),
        "quirks" to profile.quirks.joinToString(",") { it.quirk.id }.ifEmpty { "<none applied>" },
    )
}

// ---------------------------------------------------------------------- small components

@Composable
private fun WaitingForProfile() {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = "probing the device before showing capabilities…",
            style = TextStyle(color = Palette.accent, fontSize = 18.sp),
        )
    }
}

@Composable
private fun ActionButton(label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    BasicText(
        text = label,
        modifier = Modifier
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .background(if (focused) Palette.accent.copy(alpha = 0.28f) else Palette.panel)
            .border(1.dp, if (focused) Palette.accent else Palette.line)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        style = TextStyle(
            color = if (focused) Palette.accent else Palette.text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        ),
    )
}

@Composable
private fun SectionHeader(text: String) {
    BasicText(
        text = text,
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp),
        style = TextStyle(
            color = Palette.blue,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        ),
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (label.isNotEmpty()) {
            BasicText(
                text = label,
                modifier = Modifier.width(230.dp),
                style = TextStyle(color = Palette.accent, fontSize = 12.sp),
            )
        }
        BasicText(
            text = value,
            style = TextStyle(color = Palette.text, fontSize = 12.sp),
            maxLines = 3,
        )
    }
}

@Composable
private fun BodyText(text: String) {
    BasicText(
        text = text,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        style = TextStyle(color = Palette.dim, fontSize = 12.sp),
        maxLines = 4,
    )
}

/** Theme colours parsed from the mechanics visual constants plus neutral panel tints. */
internal object Palette {
    private fun mechanic(raw: String): Color = Color(android.graphics.Color.parseColor(raw))

    val backdrop: Color = mechanic(Mechanics.Look.backdrop)
    val accent: Color = mechanic(Mechanics.Look.accent_mint)
    val blue: Color = mechanic(Mechanics.Look.accent_blue)
    val panel: Color = Color.White.copy(alpha = 0.06f)
    val line: Color = Color.White.copy(alpha = 0.18f)
    val text: Color = Color.White.copy(alpha = 0.92f)
    val dim: Color = Color.White.copy(alpha = 0.48f)
    val warn: Color = mechanic("#FFB74D")
}
