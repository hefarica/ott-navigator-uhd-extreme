package com.hfrc.ottnavigator.uhdextreme.ui

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import com.hfrc.ottnavigator.uhdextreme.AppGraph
import com.hfrc.ottnavigator.uhdextreme.R
import com.hfrc.ottnavigator.uhdextreme.net.EpgListing
import com.hfrc.ottnavigator.uhdextreme.net.XtreamLiveStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * Replica of the original OTT Navigator home and its side panels.
 *
 * Geometry, fonts, icon glyphs, colours and wallpaper were measured/extracted from the installed
 * original APK (studio.scillarium.ottnavigator 1.7.6.1) on the emulator: rail 56 dp, three central
 * tiles at 120 dp pitch, bottom row at y≈87 %, panel right 780 dp, Fira Sans Condensed + Material
 * Design Icons. The playback/service plumbing is the already-tested UhdApp backend, not a second
 * player.
 */
private object OriginalLook {
    val rail = Color(0xE635363D)
    val railSelected = Color(0x33FFFFFF)
    val panel = Color(0xF0171919)
    val panelHeader = Color(0xFF121316)
    val accent = Color(0xFF807663)
    val accentBright = Color(0xFFD7C49A)
    val text = Color(0xFFF2F0EA)
    val dim = Color(0xFFAAA79E)
    val line = Color(0x22FFFFFF)
    val danger = Color(0xFFFFB74D)
}

private val Fira = FontFamily(
    Font(R.font.fira_condensed_regular, FontWeight.Normal),
    Font(R.font.fira_condensed_semibold, FontWeight.SemiBold),
)

private val Mdi = FontFamily(Font(R.font.mdi))

private object MdiIcons {
    const val search = "\uF349"
    const val live = "\uF7F3"
    const val guide = "\uF503"
    const val library = "\uF333"
    const val radio = "\uF439"
    const val settings = "\uF493"
    const val power = "\uF425"
    const val back = "\uF04D"
    const val chevron = "\uF142"
    const val playlist = "\uF411"
    const val database = "\uF1B8"
    const val monitor = "\uF379"
    const val image = "\uF2E9"
    const val list = "\uF279"
    const val play = "\uF40D"
    const val gamepad = "\uF296"
    const val lock = "\uF33E"
    const val info = "\uF2FC"
    const val crown = "\uF1A5"
    const val close = "\uF156"
    const val calendar = "\uF0ED"
    const val television = "\uF502"
    const val account = "\uF004"
}

private enum class HomePanel { HOME, LIVE, GUIDE, LIBRARY, RADIO, SEARCH, SETTINGS, PROVIDER, ABOUT, PLAYER }

private data class SettingsRow(
    val label: String,
    val icon: String,
    val value: String = "",
    val premium: Boolean = false,
    val chevron: Boolean = true,
)

@Composable
fun OriginalHome(state: AppUiState, actions: UiActions) {
    var panel by remember { mutableStateOf(HomePanel.HOME) }
    var selectedRail by remember { mutableStateOf(HomePanel.HOME) }
    val connected = state.ingest.connected
    val playbackActive = state.playback.active

    BackHandler(enabled = panel != HomePanel.HOME) {
        panel = HomePanel.HOME
        selectedRail = HomePanel.HOME
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(R.drawable.ott_wallpaper),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.02f)))

        Rail(
            selected = when (panel) {
                HomePanel.HOME -> HomePanel.HOME
                HomePanel.PROVIDER -> HomePanel.SETTINGS
                else -> panel
            },
            onSelect = { next ->
                selectedRail = next
                panel = when (next) {
                    HomePanel.HOME -> HomePanel.HOME
                    HomePanel.SEARCH -> HomePanel.SEARCH
                    HomePanel.LIVE -> HomePanel.LIVE
                    HomePanel.GUIDE -> HomePanel.GUIDE
                    HomePanel.LIBRARY -> HomePanel.LIBRARY
                    HomePanel.RADIO -> HomePanel.RADIO
                    HomePanel.SETTINGS -> HomePanel.SETTINGS
                    else -> HomePanel.HOME
                }
            },
        )

        if (panel == HomePanel.HOME) {
            Clock(Modifier.align(Alignment.TopEnd))
            HomeCenter(
                modifier = Modifier.align(Alignment.Center),
                onLive = { panel = HomePanel.LIVE },
                onGuide = { panel = HomePanel.GUIDE },
                onLibrary = { panel = HomePanel.LIBRARY },
            )
            HomeBottom(
                modifier = Modifier.align(Alignment.BottomCenter),
                onSearch = { panel = HomePanel.SEARCH },
                onRadio = { panel = HomePanel.RADIO },
                onSettings = { panel = HomePanel.SETTINGS },
            )
            if (playbackActive) {
                MiniPlaying(
                    state = state,
                    modifier = Modifier.align(Alignment.BottomStart),
                    onOpen = { panel = HomePanel.PLAYER },
                )
            }
        } else {
            when (panel) {
                HomePanel.LIVE -> LivePanel(
                    state = state,
                    actions = actions,
                    onClose = { panel = HomePanel.HOME },
                    onAddProvider = { panel = HomePanel.PROVIDER },
                    onPlay = { panel = HomePanel.PLAYER },
                )
                HomePanel.GUIDE -> GuidePanel(
                    state = state,
                    actions = actions,
                    onClose = { panel = HomePanel.HOME },
                )
                HomePanel.LIBRARY -> LibraryPanel(onClose = { panel = HomePanel.HOME })
                HomePanel.RADIO -> RadioPanel(onClose = { panel = HomePanel.HOME })
                HomePanel.SEARCH -> SearchPanel(
                    state = state,
                    onClose = { panel = HomePanel.HOME },
                    onPlay = { panel = HomePanel.PLAYER },
                    actions = actions,
                )
                HomePanel.SETTINGS -> SettingsPanel(
                    state = state,
                    onClose = { panel = HomePanel.HOME },
                    onOpen = { next -> panel = next },
                )
                HomePanel.PROVIDER -> ProviderPanel(
                    state = state,
                    actions = actions,
                    onClose = { panel = HomePanel.SETTINGS },
                )
                HomePanel.ABOUT -> AboutPanel(onClose = { panel = HomePanel.SETTINGS })
                HomePanel.PLAYER -> PlayerLayer(
                    state = state,
                    actions = actions,
                    onHome = { panel = HomePanel.HOME },
                )
                HomePanel.HOME -> Unit
            }
        }

        state.message?.let { message ->
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 72.dp, bottom = 18.dp)
                    .background(OriginalLook.panel.copy(alpha = 0.92f))
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            ) {
                BasicText(
                    text = message,
                    style = TextStyle(fontFamily = Fira, color = OriginalLook.accentBright, fontSize = 13.sp),
                )
            }
        }
    }
}

// ----------------------------------------------------------------------------- home

@Composable
private fun Rail(selected: HomePanel, onSelect: (HomePanel) -> Unit) {
    Column(
        modifier = Modifier
            .width(56.dp)
            .fillMaxHeight()
            .background(OriginalLook.rail),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(6.dp))
        RailItem(MdiIcons.search, selected == HomePanel.SEARCH) { onSelect(HomePanel.SEARCH) }
        RailItem(MdiIcons.live, selected == HomePanel.LIVE) { onSelect(HomePanel.LIVE) }
        RailItem(MdiIcons.guide, selected == HomePanel.GUIDE) { onSelect(HomePanel.GUIDE) }
        RailItem(MdiIcons.library, selected == HomePanel.LIBRARY) { onSelect(HomePanel.LIBRARY) }
        RailItem(MdiIcons.radio, selected == HomePanel.RADIO) { onSelect(HomePanel.RADIO) }
        RailItem(MdiIcons.settings, selected == HomePanel.SETTINGS) { onSelect(HomePanel.SETTINGS) }
        Spacer(Modifier.height(8.dp))
        RailItem(MdiIcons.power, false) { onSelect(HomePanel.HOME) }
    }
}

@Composable
private fun RailItem(icon: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .width(56.dp)
            .height(48.dp)
            .background(
                when {
                    selected -> OriginalLook.railSelected
                    focused -> Color.White.copy(alpha = 0.10f)
                    else -> Color.Transparent
                },
            )
            .clickable(onClick = onClick)
            .focusable(),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = icon,
            style = TextStyle(
                fontFamily = Mdi,
                fontSize = 26.sp,
                color = if (selected || focused) OriginalLook.accentBright else OriginalLook.text.copy(alpha = 0.82f),
            ),
        )
    }
}

@Composable
private fun Clock(modifier: Modifier = Modifier) {
    val locale = remember { Locale("es", "ES") }
    val timeFormat = remember(locale) { SimpleDateFormat("HH:mm", locale) }
    val dateFormat = remember(locale) { SimpleDateFormat("EEEE, d MMMM", locale) }
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            delay(1000)
        }
    }
    Column(
        modifier = modifier.padding(top = 32.dp, end = 44.dp),
        horizontalAlignment = Alignment.End,
    ) {
        BasicText(
            text = timeFormat.format(now),
            style = TextStyle(
                fontFamily = Fira,
                fontSize = 32.sp,
                fontWeight = FontWeight.SemiBold,
                color = OriginalLook.text,
            ),
        )
        BasicText(
            text = dateFormat.format(now),
            style = TextStyle(fontFamily = Fira, fontSize = 22.sp, color = OriginalLook.text),
        )
    }
}

@Composable
private fun HomeCenter(
    modifier: Modifier = Modifier,
    onLive: () -> Unit,
    onGuide: () -> Unit,
    onLibrary: () -> Unit,
) {
    Row(
        modifier = modifier
            .offset(y = (-30).dp)
            .padding(start = 56.dp),
        horizontalArrangement = Arrangement.spacedBy(0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HomeTile(MdiIcons.live, "Emisión en\ndirecto", onLive)
        HomeTile(MdiIcons.guide, "Guía de TV", onGuide)
        HomeTile(MdiIcons.library, "Biblioteca\nmultimedia", onLibrary)
    }
}

@Composable
private fun HomeTile(icon: String, label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .width(120.dp)
            .clickable(onClick = onClick)
            .focusable()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = icon,
            style = TextStyle(
                fontFamily = Mdi,
                fontSize = 60.sp,
                color = if (focused) OriginalLook.accentBright else OriginalLook.text,
            ),
        )
        Spacer(Modifier.height(4.dp))
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = Fira,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (focused) OriginalLook.accentBright else OriginalLook.text,
                textAlign = TextAlign.Center,
                lineHeight = 23.sp,
            ),
            modifier = Modifier.height(44.dp),
        )
    }
}

@Composable
private fun HomeBottom(
    modifier: Modifier = Modifier,
    onSearch: () -> Unit,
    onRadio: () -> Unit,
    onSettings: () -> Unit,
) {
    Row(
        modifier = modifier
            .offset(x = 24.dp)
            .padding(bottom = 94.dp),
        horizontalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        BottomTile(MdiIcons.search, "Buscar", onSearch)
        BottomTile(MdiIcons.radio, "Emisoras de\nradio", onRadio)
        BottomTile(MdiIcons.settings, "Ajustes", onSettings)
    }
}

@Composable
private fun BottomTile(icon: String, label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .width(88.dp)
            .clickable(onClick = onClick)
            .focusable()
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = icon,
            style = TextStyle(
                fontFamily = Mdi,
                fontSize = 28.sp,
                color = if (focused) OriginalLook.accentBright else OriginalLook.text,
            ),
        )
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = Fira,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (focused) OriginalLook.accentBright else OriginalLook.text,
                textAlign = TextAlign.Center,
                lineHeight = 16.sp,
            ),
        )
    }
}

@Composable
private fun MiniPlaying(state: AppUiState, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    Box(
        modifier = modifier
            .padding(start = 72.dp, bottom = 22.dp)
            .background(OriginalLook.panel.copy(alpha = 0.94f))
            .border(1.dp, OriginalLook.accent)
            .clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        BasicText(
            text = "▣  " + (state.ingest.selectedStream?.name ?: "Reproduciendo"),
            style = TextStyle(fontFamily = Fira, fontSize = 14.sp, color = OriginalLook.text),
        )
    }
}

// ----------------------------------------------------------------------------- live

@Composable
private fun LivePanel(
    state: AppUiState,
    actions: UiActions,
    onClose: () -> Unit,
    onAddProvider: () -> Unit,
    onPlay: () -> Unit,
) {
    var showStreams by remember { mutableStateOf(false) }
    val ingest = state.ingest
    val categories = ingest.categories
    val streams = ingest.streams
    Box(Modifier.fillMaxSize()) {
        Spacer(Modifier.width(56.dp))
        Column(
            modifier = Modifier
                .padding(start = 56.dp)
                .width(330.dp)
                .fillMaxHeight()
                .background(OriginalLook.panel.copy(alpha = 0.86f))
                .padding(vertical = 10.dp),
        ) {
            if (!ingest.connected) {
                PanelHeader("Emisión en directo", onClose = onClose)
                PanelRow(MdiIcons.playlist, "Añadir proveedor", onClick = onAddProvider)
                PanelRow(MdiIcons.settings, "Ajustes", onClick = onClose)
                Spacer(Modifier.height(10.dp))
                BasicText(
                    text = "Conecta tu proveedor para cargar los canales.",
                    modifier = Modifier.padding(horizontal = 16.dp),
                    style = TextStyle(fontFamily = Fira, fontSize = 14.sp, color = OriginalLook.dim),
                )
                return@Column
            }
            if (!showStreams) {
                PanelHeader("Emisión en directo", onClose = onClose)
                PanelRow(
                    MdiIcons.playlist,
                    ingest.panelLabel.ifBlank { "Proveedor" },
                    selected = true,
                    onClick = { showStreams = false },
                )
                PanelRow(
                    MdiIcons.calendar,
                    "Todos los canales  " + streams.size,
                    onClick = {
                        // The current ingestion screen filters the stream list by category.
                        val first = categories.firstOrNull()
                        if (first != null) {
                            // No category selection is needed to show all: the panel keeps the
                            // already-downloaded list and the controller plays by stream id.
                        }
                        showStreams = true
                    },
                )
                categories.take(40).forEach { category ->
                    PanelRow(
                        MdiIcons.database,
                        category.categoryName,
                        selected = ingest.selectedCategoryId == category.categoryId,
                        onClick = {
                            showStreams = true
                        },
                    )
                }
            } else {
                PanelHeader("Todos los canales", onBack = { showStreams = false }, onClose = onClose)
                if (streams.isEmpty()) {
                    BasicText(
                        text = "Sin canales en este proveedor.",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        style = TextStyle(fontFamily = Fira, fontSize = 14.sp, color = OriginalLook.dim),
                    )
                }
                LazyColumn(Modifier.fillMaxSize()) {
                    items(streams.take(200), key = { it.streamId }) { stream ->
                        PanelRow(
                            MdiIcons.live,
                            stream.name,
                            onClick = {
                                actions.ingestPlayLive(stream.streamId)
                                onPlay()
                            },
                        )
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------------------- settings

@Composable
private fun SettingsPanel(
    state: AppUiState,
    onClose: () -> Unit,
    onOpen: (HomePanel) -> Unit,
) {
    var selected by remember { mutableStateOf("Proveedor") }
    val rows = listOf(
        SettingsRow("Proveedor", MdiIcons.playlist),
        SettingsRow("Datos del proveedor", MdiIcons.database),
        SettingsRow("Pantalla principal", MdiIcons.monitor),
        SettingsRow("Estilo visual", MdiIcons.image),
        SettingsRow("Ajustes de listas", MdiIcons.list),
        SettingsRow("Reproductor", MdiIcons.play),
        SettingsRow("Controles", MdiIcons.gamepad),
        SettingsRow("Tele-guía EPG", MdiIcons.guide),
        SettingsRow("Biblioteca multimedia", MdiIcons.library),
        SettingsRow("Grabaciones", MdiIcons.lock, premium = true),
        SettingsRow("Acceso y control parental", MdiIcons.lock),
        SettingsRow("General", MdiIcons.settings),
        SettingsRow("Premium", MdiIcons.crown),
        SettingsRow("Acerca de la aplicación", MdiIcons.info, value = "v0.1.0", chevron = false),
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 500.dp)
            .background(OriginalLook.panel.copy(alpha = 0.96f)),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(OriginalLook.panelHeader)
                    .padding(start = 200.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconText(MdiIcons.back, 20, OriginalLook.text, onClick = onClose)
                Spacer(Modifier.weight(1f))
                BasicText(
                    text = "Ajustes",
                    style = TextStyle(
                        fontFamily = Fira,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OriginalLook.text,
                    ),
                )
                Spacer(Modifier.weight(1f))
                IconText(MdiIcons.settings, 18, OriginalLook.dim)
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(rows) { row ->
                    SettingsRowView(
                        row = row,
                        selected = selected == row.label,
                        onClick = {
                            selected = row.label
                            when (row.label) {
                                "Proveedor" -> onOpen(HomePanel.PROVIDER)
                                "Datos del proveedor" -> Unit
                                "Reproductor", "Controles" -> Unit
                                "Tele-guía EPG" -> onOpen(HomePanel.GUIDE)
                                "Biblioteca multimedia" -> onOpen(HomePanel.LIBRARY)
                                "Acerca de la aplicación" -> onOpen(HomePanel.ABOUT)
                                else -> Unit
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsRowView(row: SettingsRow, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (row.premium) 44.dp else 36.dp)
            .background(
                when {
                    selected -> OriginalLook.accent
                    focused -> Color.White.copy(alpha = 0.07f)
                    else -> Color.Transparent
                },
            )
            .clickable(onClick = onClick)
            .focusable()
            .padding(start = 240.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        BasicText(
            text = row.icon,
            style = TextStyle(fontFamily = Mdi, fontSize = 19.sp, color = OriginalLook.text.copy(alpha = 0.85f)),
        )
        Column(Modifier.weight(1f)) {
            BasicText(
                text = row.label,
                style = TextStyle(
                    fontFamily = Fira,
                    fontSize = 17.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = OriginalLook.text,
                ),
            )
            if (row.premium) {
                BasicText(
                    text = "Esta función requiere premium",
                    style = TextStyle(fontFamily = Fira, fontSize = 12.sp, color = OriginalLook.dim),
                )
            }
        }
        if (row.value.isNotEmpty()) {
            BasicText(
                text = row.value,
                style = TextStyle(fontFamily = Fira, fontSize = 12.sp, color = OriginalLook.dim),
            )
        }
        if (row.chevron) {
            BasicText(
                text = MdiIcons.chevron,
                style = TextStyle(fontFamily = Mdi, fontSize = 15.sp, color = OriginalLook.dim),
            )
        }
    }
}

// ----------------------------------------------------------------------------- provider

@Composable
private fun ProviderPanel(state: AppUiState, actions: UiActions, onClose: () -> Unit) {
    Box(Modifier.fillMaxSize().background(OriginalLook.panel.copy(alpha = 0.97f))) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(OriginalLook.panelHeader)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconText(MdiIcons.back, 20, OriginalLook.text, onClick = onClose)
                BasicText(
                    text = "Proveedor",
                    style = TextStyle(
                        fontFamily = Fira,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OriginalLook.text,
                    ),
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                IngestScreen(state, actions)
            }
        }
    }
}

// ----------------------------------------------------------------------------- guide / search / library / radio

@Composable
private fun GuidePanel(state: AppUiState, actions: UiActions, onClose: () -> Unit) {
    val listing = state.ingest.epgListings
    val channels = state.ingest.streams
    Box(
        Modifier
            .fillMaxSize()
            .padding(start = 56.dp)
            .background(OriginalLook.panel.copy(alpha = 0.94f)),
    ) {
        Column(Modifier.fillMaxSize()) {
            PanelHeader("Guía de TV", onClose = onClose)
            val selected = state.ingest.selectedStream
            if (selected == null) {
                BasicText(
                    text = "Selecciona un canal para cargar su guía.",
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                    style = TextStyle(fontFamily = Fira, fontSize = 14.sp, color = OriginalLook.dim),
                )
                LazyColumn(Modifier.fillMaxSize()) {
                    items(channels.take(100), key = { it.streamId }) { stream ->
                        PanelRow(
                            MdiIcons.television,
                            stream.name,
                            onClick = {
                                actions.ingestLoadEpg(stream)
                            },
                        )
                    }
                }
            } else {
                BasicText(
                    text = selected.name,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                    style = TextStyle(fontFamily = Fira, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = OriginalLook.text),
                )
                if (listing.isEmpty()) {
                    BasicText(
                        text = "Sin EPG para este canal.",
                        modifier = Modifier.padding(horizontal = 18.dp),
                        style = TextStyle(fontFamily = Fira, fontSize = 14.sp, color = OriginalLook.dim),
                    )
                }
                LazyColumn(Modifier.fillMaxSize()) {
                    items(listing) { epg ->
                        PanelRow(MdiIcons.calendar, epg.title + "  " + epg.start.take(16), onClick = {})
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchPanel(
    state: AppUiState,
    onClose: () -> Unit,
    onPlay: () -> Unit,
    actions: UiActions,
) {
    var query by remember { mutableStateOf("") }
    val results = state.ingest.streams.filter { it.name.contains(query, ignoreCase = true) }
    Box(
        Modifier
            .fillMaxSize()
            .padding(start = 56.dp)
            .background(OriginalLook.panel.copy(alpha = 0.92f)),
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 38.dp, vertical = 28.dp)) {
            PanelHeader("Buscar", onClose = onClose)
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                cursorBrush = SolidColor(OriginalLook.accentBright),
                textStyle = TextStyle(fontFamily = Fira, fontSize = 20.sp, color = OriginalLook.text),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(OriginalLook.panelHeader)
                    .border(1.dp, OriginalLook.line)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .focusable(),
            )
            if (query.isBlank()) {
                BasicText(
                    text = "Buscar por canales o programas",
                    modifier = Modifier.padding(top = 10.dp),
                    style = TextStyle(fontFamily = Fira, fontSize = 15.sp, color = OriginalLook.dim),
                )
            }
            LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp)) {
                items(results.take(100), key = { it.streamId }) { stream ->
                    PanelRow(MdiIcons.live, stream.name, onClick = {
                        actions.ingestPlayLive(stream.streamId)
                        onPlay()
                    })
                }
            }
        }
    }
}

@Composable
private fun LibraryPanel(onClose: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .padding(start = 56.dp)
            .background(OriginalLook.panel.copy(alpha = 0.94f)),
    ) {
        Column(Modifier.fillMaxSize()) {
            PanelHeader("Biblioteca multimedia", onClose = onClose)
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                BasicText("Todo", style = TextStyle(fontFamily = Fira, fontSize = 15.sp, color = OriginalLook.text, fontWeight = FontWeight.SemiBold))
                BasicText("Favoritos", style = TextStyle(fontFamily = Fira, fontSize = 15.sp, color = OriginalLook.dim))
                BasicText("Carpetas", style = TextStyle(fontFamily = Fira, fontSize = 15.sp, color = OriginalLook.dim))
            }
            BasicText(
                text = "Sin contenido VOD cargado. Conecta un proveedor con películas o series.",
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
                style = TextStyle(fontFamily = Fira, fontSize = 15.sp, color = OriginalLook.dim),
            )
        }
    }
}

@Composable
private fun RadioPanel(onClose: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .padding(start = 56.dp)
                .width(420.dp)
                .fillMaxHeight()
                .background(OriginalLook.panel.copy(alpha = 0.90f)),
        ) {
            PanelHeader("Emisoras de radio", onClose = onClose)
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                BasicText("Todas", style = TextStyle(fontFamily = Fira, fontSize = 15.sp, color = OriginalLook.text, fontWeight = FontWeight.SemiBold))
                BasicText("Favoritas", style = TextStyle(fontFamily = Fira, fontSize = 15.sp, color = OriginalLook.dim))
                BasicText("Recientes", style = TextStyle(fontFamily = Fira, fontSize = 15.sp, color = OriginalLook.dim))
            }
            BasicText(
                text = "Sin emisoras cargadas.",
                modifier = Modifier.padding(horizontal = 16.dp),
                style = TextStyle(fontFamily = Fira, fontSize = 15.sp, color = OriginalLook.dim),
            )
        }
    }
}

@Composable
private fun AboutPanel(onClose: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .width(560.dp)
                .background(OriginalLook.panel)
                .border(1.dp, OriginalLook.line)
                .padding(24.dp),
        ) {
            BasicText(
                "Acerca de la aplicación",
                style = TextStyle(fontFamily = Fira, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = OriginalLook.text),
            )
            Spacer(Modifier.height(12.dp))
            BasicText(
                "OTT Navigator UHD Extreme 0.1.0",
                style = TextStyle(fontFamily = Fira, fontSize = 16.sp, color = OriginalLook.text),
            )
            BasicText(
                "Réplica de interfaz basada en OTT Navigator 1.7.6.1",
                style = TextStyle(fontFamily = Fira, fontSize = 14.sp, color = OriginalLook.dim),
            )
            Spacer(Modifier.height(18.dp))
            PanelRow(MdiIcons.back, "Volver", onClick = onClose)
        }
    }
}

// ----------------------------------------------------------------------------- player

@Composable
private fun PlayerLayer(state: AppUiState, actions: UiActions, onHome: () -> Unit) {
    val snapshot = state.playback
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { context ->
                PlayerView(context).apply {
                    useController = false
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                }
            },
            update = { view -> view.player = AppGraph.controller?.exoPlayer },
            modifier = Modifier.fillMaxSize(),
        )
        if (!snapshot.renderedFirstFrame) {
            Column(
                modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BasicText(
                    text = state.ingest.selectedStream?.name ?: "Canal",
                    style = TextStyle(fontFamily = Fira, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = OriginalLook.text),
                )
                BasicText(
                    text = if (snapshot.active) "Conectando…" else "Sin reproducción",
                    style = TextStyle(fontFamily = Fira, fontSize = 16.sp, color = OriginalLook.dim),
                )
            }
        }
        Clock(Modifier.align(Alignment.TopEnd))
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 56.dp, bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "‹  Inicio",
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(onClick = onHome)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                style = TextStyle(fontFamily = Fira, fontSize = 15.sp, color = OriginalLook.text),
            )
            BasicText(
                text = "Play/Pausa",
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable { actions.togglePlayPause() }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                style = TextStyle(fontFamily = Fira, fontSize = 14.sp, color = OriginalLook.text),
            )
            BasicText(
                text = "Calidad",
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable { actions.cycleQuality() }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                style = TextStyle(fontFamily = Fira, fontSize = 14.sp, color = OriginalLook.text),
            )
            BasicText(
                text = "Siguiente",
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable { actions.nextChannel() }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                style = TextStyle(fontFamily = Fira, fontSize = 14.sp, color = OriginalLook.text),
            )
            BasicText(
                text = (state.ingest.selectedStream?.name ?: "Canal"),
                style = TextStyle(fontFamily = Fira, fontSize = 14.sp, color = OriginalLook.text.copy(alpha = 0.85f)),
            )
        }
    }
}

// ----------------------------------------------------------------------------- small pieces

@Composable
private fun PanelHeader(title: String, onBack: (() -> Unit)? = null, onClose: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(OriginalLook.panelHeader)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconText(
            icon = if (onBack != null) MdiIcons.back else MdiIcons.chevron,
            size = 18,
            color = OriginalLook.text,
            onClick = onBack ?: onClose,
        )
        BasicText(
            text = title,
            modifier = Modifier.weight(1f),
            style = TextStyle(
                fontFamily = Fira,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = OriginalLook.text,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        IconText(MdiIcons.close, 16, OriginalLook.dim, onClick = onClose)
    }
}

@Composable
private fun PanelRow(
    icon: String,
    label: String,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .background(
                when {
                    selected -> OriginalLook.accent.copy(alpha = 0.85f)
                    focused -> Color.White.copy(alpha = 0.08f)
                    else -> Color.Transparent
                },
            )
            .clickable(onClick = onClick)
            .focusable()
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BasicText(
            text = icon,
            style = TextStyle(fontFamily = Mdi, fontSize = 16.sp, color = OriginalLook.text.copy(alpha = 0.8f)),
        )
        BasicText(
            text = label,
            modifier = Modifier.weight(1f),
            style = TextStyle(fontFamily = Fira, fontSize = 15.sp, color = OriginalLook.text),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        BasicText(
            text = MdiIcons.chevron,
            style = TextStyle(fontFamily = Mdi, fontSize = 13.sp, color = OriginalLook.dim),
        )
    }
}

@Composable
private fun IconText(icon: String, size: Int, color: Color, onClick: (() -> Unit)? = null) {
    BasicText(
        text = icon,
        modifier = Modifier
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .focusable(enabled = onClick != null)
            .padding(2.dp),
        style = TextStyle(fontFamily = Mdi, fontSize = size.sp, color = color),
    )
}
