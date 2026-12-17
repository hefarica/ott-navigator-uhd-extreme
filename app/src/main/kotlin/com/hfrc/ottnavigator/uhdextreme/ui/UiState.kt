package com.hfrc.ottnavigator.uhdextreme.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hfrc.ottnavigator.uhdextreme.compat.DeviceFacts
import com.hfrc.ottnavigator.uhdextreme.compat.DeviceProfile
import com.hfrc.ottnavigator.uhdextreme.ingest.IngestUiState
import com.hfrc.ottnavigator.uhdextreme.playback.PlaybackSnapshot
import com.hfrc.ottnavigator.uhdextreme.settings.SettingsModel

/**
 * The single UI state slot tree. One activity, one Compose tree, one observable app state: the
 * probe result, the resolved profile, the persistence flags, the playback snapshot and the
 * settings revision all live here.
 *
 * It is deliberately a plain class of Compose state holders (no ViewModel dependency), so the
 * activity and the service can update it without a lifecycle owner.
 */
class AppUiState {
    var probing by mutableStateOf(true)
    var probeDurationMs by mutableStateOf(0L)
    var probeError by mutableStateOf<String?>(null)
    var profile by mutableStateOf<DeviceProfile?>(null)
    var facts by mutableStateOf<DeviceFacts?>(null)
    var evidence by mutableStateOf<List<String>>(emptyList())
    var fireOsName by mutableStateOf<String?>(null)
    var encryptionAvailable by mutableStateOf(false)
    var encryptionError by mutableStateOf<String?>(null)
    var profilePersisted by mutableStateOf(false)
    var profileLoadedFromCache by mutableStateOf(false)
    var profileFingerprint by mutableStateOf("")
    var storeName by mutableStateOf("")
    var requestedLargeHeap by mutableStateOf(false)
    var serviceConnected by mutableStateOf(false)
    var playback by mutableStateOf(PlaybackSnapshot())
    var settingsRevision by mutableStateOf(0)
    var message by mutableStateOf<String?>(null)
    var selfCheck by mutableStateOf<String?>(null)
    var probeFailureCount by mutableStateOf(0)

    /** The Live/EPG ingestion state (panel entry, lists, EPG, catch-up). */
    var ingest by mutableStateOf(IngestUiState())

    /**
     * The settings model instance. Not a Compose state itself: every mutation bumps
     * [settingsRevision], which is what recomposes the rows.
     */
    var settingsModel: SettingsModel? = null
}
