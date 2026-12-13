package com.hfrc.ottnavigator.uhdextreme.ingest

import com.hfrc.ottnavigator.uhdextreme.net.EpgListing
import com.hfrc.ottnavigator.uhdextreme.net.ExternalPlaylistConfig
import com.hfrc.ottnavigator.uhdextreme.net.MetadataDocument
import com.hfrc.ottnavigator.uhdextreme.net.XtreamCategory
import com.hfrc.ottnavigator.uhdextreme.net.XtreamLiveStream
import com.hfrc.ottnavigator.uhdextreme.player.StreamFormat

/**
 * Everything the Live/EPG tab renders. Immutable, so one `mutableStateOf` slot publishes a new
 * state atomically after each worker result.
 *
 * [error] is always rendered inline; this screen never opens a dialog. [loading] drives the
 * inline progress text, and an empty list with no error is a visible "empty" state.
 */
data class IngestUiState(
    val baseUrl: String = "",
    val username: String = "",
    val password: String = "",
    val loading: Boolean = false,
    val connected: Boolean = false,
    val panelLabel: String = "",
    val categories: List<XtreamCategory> = emptyList(),
    val streams: List<XtreamLiveStream> = emptyList(),
    /** Optional t53 metadata sidecar; EMPTY is the exact pre-t54 behaviour. */
    val metadata: MetadataDocument = MetadataDocument.EMPTY,
    /** Optional t55 external JWT/HLS playlist; null keeps the Xtream-only screen. */
    val externalPlaylist: ExternalPlaylistConfig? = null,
    val selectedCategoryId: String? = null,
    val selectedStream: XtreamLiveStream? = null,
    val epgListings: List<EpgListing> = emptyList(),
    val guidePages: Map<Int,GuidePage> = emptyMap(),
    val guidePending: Int? = null,
    val error: String? = null,
    val status: String = "not connected",
    val encryptionAvailable: Boolean = false,
    val encryptionError: String? = null,
    val savedCredential: Boolean = false,
    /** `max_connections` from the panel `user_info`, used to serialize playback HTTP. */
    val maxConnections: Int = 1,
)

/** A playback request the existing player path can start; no second player is created. */
data class IngestPlaybackRequest(
    val url: String,
    val format: StreamFormat,
    val label: String,
)
