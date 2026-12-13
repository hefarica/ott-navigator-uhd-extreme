package com.hfrc.ottnavigator.uhdextreme.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hfrc.ottnavigator.uhdextreme.ingest.IngestUiState
import com.hfrc.ottnavigator.uhdextreme.net.EpgListing
import com.hfrc.ottnavigator.uhdextreme.net.ExternalPlaylistConfig
import com.hfrc.ottnavigator.uhdextreme.net.MetadataChannel
import com.hfrc.ottnavigator.uhdextreme.net.MetadataPresentation
import com.hfrc.ottnavigator.uhdextreme.net.XtreamLiveStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Live/EPG ingestion tab: editable panel base URL + credentials, the live category and channel
 * lists, the short EPG of the selected channel and the catch-up action.
 *
 * Base-URL switching is the same flow with another URL (the presets only prefill the field): the
 * PHP fixture server and a real Xtream panel differ only in that value. Every failure is rendered
 * inline in this tree — there is no dialog anywhere — and loading/empty states are explicit.
 */
@Composable
fun IngestScreen(state: AppUiState, actions: UiActions) {
    val ingest = state.ingest
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp)) {
        PanelForm(ingest, actions)
        Spacer(Modifier.height(6.dp))
        ingest.error?.let { error ->
            BasicText(
                text = "ERROR — " + error,
                style = TextStyle(color = Palette.warn, fontSize = OriginalType.snap(12).sp),
                maxLines = 2,
            )
        }
        if (ingest.connected) {
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CategoriesPane(ingest, actions, Modifier.weight(0.27f))
                StreamsPane(ingest, actions, Modifier.weight(0.39f))
                EpgPane(ingest, actions, Modifier.weight(0.34f))
            }
        } else {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = if (ingest.loading) {
                        "connecting to the panel…"
                    } else {
                        "enter a panel base URL and credentials, then press Connect"
                    },
                    style = TextStyle(color = Palette.dim, fontSize = OriginalType.snap(15).sp),
                )
            }
        }
        BasicText(
            text = ingest.status + (if (ingest.panelLabel.isEmpty()) "" else "  ·  " + ingest.panelLabel),
            style = TextStyle(color = Palette.dim, fontSize = OriginalType.snap(11).sp),
            maxLines = 1,
        )
    }
}

// ---------------------------------------------------------------------- panel form

@Composable
private fun PanelForm(ingest: IngestUiState, actions: UiActions) {
    var baseUrl by remember(ingest.baseUrl) { mutableStateOf(ingest.baseUrl) }
    var username by remember(ingest.username) { mutableStateOf(ingest.username) }
    var password by remember(ingest.password) { mutableStateOf(ingest.password) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Palette.panel)
            .border(1.dp, Palette.line)
            .padding(12.dp),
    ) {
        BasicText(
            text = "PANEL — base URL switch (PHP fixture server or a real Xtream panel)",
            style = TextStyle(color = Palette.blue, fontSize = OriginalType.snap(13).sp, fontWeight = FontWeight.Bold),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (preset in PRESETS) {
                IngestActionButton(preset.label) { baseUrl = preset.url }
            }
            BasicText(
                text = if (ingest.encryptionAvailable) {
                    "credentials: encrypted at rest"
                } else {
                    "ENCRYPTION UNAVAILABLE — " + (ingest.encryptionError ?: "private file fallback")
                },
                style = TextStyle(
                    color = if (ingest.encryptionAvailable) Palette.dim else Palette.warn,
                    fontSize = OriginalType.snap(11).sp,
                ),
                maxLines = 1,
            )
        }
        FieldRow("Base URL", baseUrl) { baseUrl = it }
        FieldRow("Username", username) { username = it }
        FieldRow("Password", password, password = true) { password = it }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IngestActionButton(
                label = if (ingest.loading) "Working…" else "Save & connect",
                enabled = !ingest.loading,
            ) {
                actions.ingestConnect(baseUrl.trim(), username.trim(), password)
            }
            IngestActionButton("Disconnect") { actions.ingestDisconnect() }
            IngestActionButton("Forget saved") { actions.ingestForget() }
            if (ingest.savedCredential) {
                BasicText(
                    text = "saved credentials present",
                    style = TextStyle(color = Palette.dim, fontSize = OriginalType.snap(11).sp),
                )
            }
        }
        ExternalPlaylistForm(ingest, actions)
    }
}

/**
 * Optional external JWT/HLS playlist (t55). Header values are never rendered back from the saved
 * config: the field starts blank and only the URL/token-endpoint metadata is prefilled.
 */
@Composable
private fun ExternalPlaylistForm(ingest: IngestUiState, actions: UiActions) {
    val saved = ingest.externalPlaylist
    var playlistUrl by remember(saved?.playlistUrl) { mutableStateOf(saved?.playlistUrl ?: "") }
    var headers by remember(saved?.playlistUrl) { mutableStateOf("") }
    var tokenEndpoint by remember(saved?.playlistUrl) { mutableStateOf(saved?.tokenEndpoint ?: "") }
    var tokenUser by remember(saved?.playlistUrl) { mutableStateOf(saved?.tokenUserId ?: "") }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .background(Palette.backdrop)
            .border(1.dp, Palette.line)
            .padding(8.dp),
    ) {
        BasicText(
            text = "EXTERNAL PLAYLIST — optional JWT/HLS (headers stored encrypted; token redacted)",
            style = TextStyle(color = Palette.blue, fontSize = OriginalType.snap(11).sp, fontWeight = FontWeight.Bold),
        )
        FieldRow("Playlist URL", playlistUrl) { playlistUrl = it }
        FieldRow("Headers", headers) { headers = it }
        BasicText(
            text = "Headers format: Name: value; Name2: value2 (Authorization accepted). " +
                "Leave blank to keep only the saved config.",
            style = TextStyle(color = Palette.dim, fontSize = OriginalType.snap(9).sp),
            maxLines = 2,
        )
        FieldRow("Token endpoint", tokenEndpoint) { tokenEndpoint = it }
        FieldRow("Token user id", tokenUser) { tokenUser = it }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IngestActionButton("Save external") {
                val parsedHeaders = if (headers.isBlank() && saved != null) {
                    saved.headers
                } else {
                    ExternalPlaylistConfig.parseHeaders(headers)
                }
                actions.ingestSaveExternal(
                    ExternalPlaylistConfig(
                        playlistUrl = playlistUrl.trim(),
                        headers = parsedHeaders,
                        tokenEndpoint = tokenEndpoint.trim().ifBlank { null },
                        tokenUserId = tokenUser.trim().ifBlank { null },
                    ),
                )
            }
            IngestActionButton("Play external") { actions.ingestPlayExternal() }
            if (saved != null) {
                BasicText(
                    text = "saved · headers redacted · token " +
                        (if (saved.tokenEndpoint.isNullOrBlank()) "static" else "refresh"),
                    style = TextStyle(color = Palette.dim, fontSize = OriginalType.snap(9).sp),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun FieldRow(
    label: String,
    value: String,
    password: Boolean = false,
    onValueChange: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = label,
            modifier = Modifier.width(110.dp),
            style = TextStyle(color = Palette.text, fontSize = OriginalType.snap(12).sp),
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = Palette.text, fontSize = OriginalType.snap(13).sp),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            modifier = Modifier
                .weight(1f)
                .background(Palette.backdrop)
                .border(1.dp, Palette.line)
                .padding(horizontal = 8.dp, vertical = 6.dp),
        )
    }
}

// ---------------------------------------------------------------------- lists

@Composable
private fun CategoriesPane(ingest: IngestUiState, actions: UiActions, modifier: Modifier) {
    Column(modifier) {
        PaneTitle("Categories (" + ingest.categories.size + ")")
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
                SelectableRow(
                    text = "All channels",
                    selected = ingest.selectedCategoryId == null,
                ) { actions.ingestSelectCategory(null) }
            }
            items(ingest.categories) { category ->
                SelectableRow(
                    text = category.categoryName + "  [" + category.categoryId + "]",
                    selected = ingest.selectedCategoryId == category.categoryId,
                ) { actions.ingestSelectCategory(category.categoryId) }
            }
        }
    }
}

@Composable
private fun StreamsPane(ingest: IngestUiState, actions: UiActions, modifier: Modifier) {
    val channels = ingest.metadata.channels
    val hasMetadata = channels.isNotEmpty()
    var hideDuplicates by remember { mutableStateOf(false) }
    val visible = if (hasMetadata) {
        MetadataPresentation.visibleStreams(ingest.streams, channels, hideDuplicates)
    } else {
        ingest.streams
    }
    Column(modifier) {
        PaneTitle("Channels (" + visible.size + ")")
        if (hasMetadata) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IngestActionButton(
                    label = if (hideDuplicates) "Show duplicates" else "Hide duplicates",
                ) { hideDuplicates = !hideDuplicates }
                val hidden = MetadataPresentation.hiddenCount(ingest.streams, channels, hideDuplicates)
                if (hideDuplicates && hidden > 0) {
                    BasicText(
                        text = hidden.toString() + " hidden",
                        style = TextStyle(color = Palette.dim, fontSize = OriginalType.snap(10).sp),
                    )
                }
            }
        }
        val rows = visible
        if (rows.isEmpty()) {
            EmptyText(if (ingest.loading) "loading channels…" else "no channels — empty panel or empty category filter")
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(rows) { stream ->
                    StreamRow(
                        stream = stream,
                        metadata = channels[stream.streamId],
                        selected = ingest.selectedStream?.streamId == stream.streamId,
                        onSelect = { actions.ingestLoadEpg(stream) },
                    )
                }
            }
        }
    }
}

@Composable
private fun StreamRow(
    stream: XtreamLiveStream,
    metadata: MetadataChannel?,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onSelect() }
            .background(if (selected) Palette.accent.copy(alpha = 0.16f) else Palette.panel)
            .border(1.dp, if (focused) Palette.accent else Palette.line)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        if (metadata == null) {
            // Exact pre-t54 fallback: no logo row, no extra metadata lines.
            BasicText(
                text = stream.num.toString() + ". " + stream.name,
                style = TextStyle(color = Palette.text, fontSize = OriginalType.snap(13).sp),
                maxLines = 1,
            )
            val badges = buildString {
                append("id ").append(stream.streamId)
                append(" · ").append(stream.categoryId)
                if (stream.hasCatchUp) append(" · catch-up ").append(stream.tvArchiveDuration).append(" min")
            }
            BasicText(
                text = badges,
                style = TextStyle(color = Palette.dim, fontSize = OriginalType.snap(10).sp),
                maxLines = 1,
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChannelLogo(metadata.logo ?: stream.streamIcon)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    BasicText(
                        text = stream.num.toString() + ". " + stream.name,
                        style = TextStyle(color = Palette.text, fontSize = OriginalType.snap(13).sp),
                        maxLines = 1,
                    )
                    val badges = buildString {
                        append("id ").append(stream.streamId)
                        append(" · ").append(metadata.category ?: stream.categoryId)
                        if (stream.hasCatchUp) append(" · catch-up ").append(stream.tvArchiveDuration).append(" min")
                        if (!metadata.duplicateGroup.isNullOrBlank()) {
                            append(" · group ").append(metadata.duplicateGroup)
                        }
                    }
                    BasicText(
                        text = badges,
                        style = TextStyle(color = Palette.dim, fontSize = OriginalType.snap(10).sp),
                        maxLines = 1,
                    )
                    metadata.current?.let { program ->
                        BasicText(
                            text = "NOW · " + programLine(program),
                            style = TextStyle(color = Palette.accent, fontSize = OriginalType.snap(10).sp),
                            maxLines = 1,
                        )
                    }
                    metadata.next?.let { program ->
                        BasicText(
                            text = "NEXT · " + programLine(program),
                            style = TextStyle(color = Palette.dim, fontSize = OriginalType.snap(10).sp),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelLogo(url: String?) {
    if (url.isNullOrBlank()) return
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = url) {
        value = withContext(Dispatchers.IO) { loadLogo(url) }
    }
    val image = bitmap
    if (image != null) {
        Image(
            bitmap = image,
            contentDescription = "channel logo",
            modifier = Modifier.size(32.dp),
        )
    } else {
        // The synthetic fixture logo host is intentionally invalid; keep a visible logo slot so
        // the metadata path is still observable and the layout does not jump when it loads.
        Box(
            modifier = Modifier
                .size(32.dp)
                .background(Palette.panel)
                .border(1.dp, Palette.line),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = "LOGO",
                style = TextStyle(color = Palette.dim, fontSize = OriginalType.snap(7).sp),
            )
        }
    }
}

internal fun loadLogo(url: String, cache: java.io.File? = null): ImageBitmap? {
    fun decode(raw: ByteArray): ImageBitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw,0,raw.size,opts)
        if (opts.outWidth !in 1..16384 || opts.outHeight !in 1..16384) return null
        opts.inSampleSize = 1
        while (maxOf(opts.outWidth,opts.outHeight) / opts.inSampleSize > 192) opts.inSampleSize *= 2
        opts.inJustDecodeBounds = false
        return BitmapFactory.decodeByteArray(raw,0,raw.size,opts)?.asImageBitmap()
    }
    var connection: HttpURLConnection? = null
    var code = 0
    return try {
        cache?.let { ChannelArt.read(it,url,System.currentTimeMillis()) }?.let { bytes ->
            decode(bytes)?.let {
                android.util.Log.i("UHDICON","source=disk decoded=true")
                return it
            }
        }
        val http = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 1800
            readTimeout = 2400
            instanceFollowRedirects = true
            useCaches = false
            setRequestProperty("Accept","image/webp,image/png,image/jpeg,image/*")
        }
        connection = http
        code = http.responseCode
        if (code !in 200..299 || http.contentLength > ChannelArt.MAX_BYTES) {
            android.util.Log.i("UHDICON","http=$code decoded=false")
            return null
        }
        val raw = http.inputStream.use { input ->
            val bytes = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(8192)
            while (true) {
                val n = input.read(chunk)
                if (n < 0) break
                if (bytes.size() + n > ChannelArt.MAX_BYTES) return null
                bytes.write(chunk,0,n)
            }
            bytes.toByteArray()
        }
        val image = decode(raw)
        android.util.Log.i("UHDICON","source=network http=$code decoded=" + (image != null))
        val control = http.getHeaderField("Cache-Control").orEmpty().lowercase()
        if (image != null && cache != null && "no-store" !in control && "no-cache" !in control &&
            "max-age=0" !in control) ChannelArt.store(cache,url,raw)
        image
    } catch (e: Exception) {
        android.util.Log.i("UHDICON","http=$code failure=" + e.javaClass.simpleName)
        null
    } finally {
        connection?.disconnect()
    }
}

private fun programLine(program: com.hfrc.ottnavigator.uhdextreme.net.MetadataProgram): String {
    val title = program.title ?: "—"
    val start = program.start.orEmpty()
    val end = program.end.orEmpty()
    return if (start.isBlank() && end.isBlank()) title else title + " · " + start + " → " + end
}

@Composable
private fun EpgPane(ingest: IngestUiState, actions: UiActions, modifier: Modifier) {
    Column(modifier) {
        PaneTitle("EPG")
        val stream = ingest.selectedStream
        if (stream == null) {
            EmptyText("select a channel to load its EPG")
            return@Column
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicText(
                text = stream.name,
                modifier = Modifier.weight(1f),
                style = TextStyle(color = Palette.text, fontSize = OriginalType.snap(12).sp),
                maxLines = 1,
            )
            IngestActionButton("Play live") { actions.ingestPlayLive(stream.streamId) }
        }
        ingest.metadata.channels[stream.streamId]?.let { metadata ->
            MetadataSummary(metadata)
        }
        if (ingest.epgListings.isEmpty()) {
            EmptyText(if (ingest.loading) "loading EPG…" else "no EPG listings for this channel")
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(ingest.epgListings) { listing ->
                    EpgRow(
                        listing = listing,
                        catchUpEnabled = stream.hasCatchUp,
                        onCatchUp = { actions.ingestPlayCatchUp(stream.streamId, listing.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun MetadataSummary(metadata: MetadataChannel) {
    val hasSomething = metadata.logo != null || metadata.category != null ||
        metadata.current != null || metadata.next != null || metadata.duplicateGroup != null
    if (!hasSomething) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .background(Palette.panel)
            .border(1.dp, Palette.line)
            .padding(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChannelLogo(metadata.logo)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                metadata.category?.let { category ->
                    BasicText(
                        text = "category · " + category,
                        style = TextStyle(color = Palette.blue, fontSize = OriginalType.snap(10).sp),
                        maxLines = 1,
                    )
                }
                metadata.current?.let { program ->
                    BasicText(
                        text = "NOW · " + programLine(program),
                        style = TextStyle(color = Palette.accent, fontSize = OriginalType.snap(11).sp),
                        maxLines = 2,
                    )
                }
                metadata.next?.let { program ->
                    BasicText(
                        text = "NEXT · " + programLine(program),
                        style = TextStyle(color = Palette.dim, fontSize = OriginalType.snap(10).sp),
                        maxLines = 2,
                    )
                }
                if (!metadata.duplicateGroup.isNullOrBlank()) {
                    BasicText(
                        text = "duplicate group · " + metadata.duplicateGroup,
                        style = TextStyle(color = Palette.dim, fontSize = OriginalType.snap(10).sp),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun EpgRow(listing: EpgListing, catchUpEnabled: Boolean, onCatchUp: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .background(Palette.panel)
            .border(1.dp, Palette.line)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        BasicText(
            text = listing.title,
            style = TextStyle(color = Palette.text, fontSize = OriginalType.snap(13).sp),
            maxLines = 1,
        )
        BasicText(
            text = listing.start + " → " + listing.end,
            style = TextStyle(color = Palette.dim, fontSize = OriginalType.snap(10).sp),
            maxLines = 1,
        )
        if (listing.description.isNotBlank()) {
            BasicText(
                text = listing.description,
                style = TextStyle(color = Palette.dim, fontSize = OriginalType.snap(10).sp),
                maxLines = 2,
            )
        }
        if (catchUpEnabled) {
            IngestActionButton("Catch-up") { onCatchUp() }
        }
    }
}

// ---------------------------------------------------------------------- small components

@Composable
private fun SelectableRow(text: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    BasicText(
        text = text,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .background(if (selected) Palette.accent.copy(alpha = 0.16f) else Palette.panel)
            .border(1.dp, if (focused) Palette.accent else Palette.line)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        style = TextStyle(
            color = if (selected) Palette.accent else Palette.text,
            fontSize = OriginalType.snap(12).sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        ),
        maxLines = 2,
    )
}

@Composable
private fun IngestActionButton(
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    var modifier = Modifier
        .onFocusChanged { focused = it.isFocused }
    if (enabled) modifier = modifier.clickable { onClick() }
    modifier = modifier
        .background(if (focused) Palette.accent.copy(alpha = 0.26f) else Palette.panel)
        .border(1.dp, if (focused && enabled) Palette.accent else Palette.line)
        .padding(horizontal = 12.dp, vertical = 6.dp)
    BasicText(
        text = label,
        modifier = modifier,
        style = TextStyle(
            color = if (enabled) (if (focused) Palette.accent else Palette.text) else Palette.dim,
            fontSize = OriginalType.snap(12).sp,
            fontWeight = FontWeight.Bold,
        ),
    )
}

@Composable
private fun PaneTitle(text: String) {
    BasicText(
        text = text,
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        style = TextStyle(color = Palette.blue, fontSize = OriginalType.snap(13).sp, fontWeight = FontWeight.Bold),
    )
}

@Composable
private fun EmptyText(text: String) {
    BasicText(
        text = text,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        style = TextStyle(color = Palette.dim, fontSize = OriginalType.snap(12).sp),
        maxLines = 3,
    )
}

private data class PanelPreset(val label: String, val url: String)

private val PRESETS: List<PanelPreset> = listOf(
    PanelPreset("PHP · adb reverse", "http://127.0.0.1:8080"),
    PanelPreset("PHP · emulator", "http://10.0.2.2:8080"),
    PanelPreset("PHP · LAN", "http://192.168.1.3:8080"),
)
