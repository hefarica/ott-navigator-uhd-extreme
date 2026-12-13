@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
package com.hfrc.ottnavigator.uhdextreme.ui

import android.content.Context
import android.view.KeyEvent as K
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import com.hfrc.ottnavigator.uhdextreme.AppGraph
import com.hfrc.ottnavigator.uhdextreme.net.EpgListing
import com.hfrc.ottnavigator.uhdextreme.net.XtreamLiveStream
import com.hfrc.ottnavigator.uhdextreme.playback.UhdPlayerViewConfig
import java.util.Date
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withPermit

internal enum class CrystalPanel { HOME, LIVE, GUIDE, RADIO, LIBRARY, SEARCH, SETTINGS, PROVIDER, PLAYER }
private data class Destination(val label: String, val icon: String, val panel: CrystalPanel, val source: Source = Source.ALL)
private val menu = listOf(
    Destination("Buscar", MdiIcons.search, CrystalPanel.SEARCH),
    Destination("Emisión en directo", MdiIcons.live, CrystalPanel.LIVE),
    Destination("Guía de TV", MdiIcons.guide, CrystalPanel.GUIDE),
    Destination("Emisiones recién iniciadas", MdiIcons.television, CrystalPanel.LIVE, Source.RECENT),
    Destination("Biblioteca multimedia", MdiIcons.library, CrystalPanel.LIBRARY, Source.SAVED),
    Destination("Centro deportivo", "\uEA30", CrystalPanel.LIVE, Source.SPORTS),
    Destination("Emisoras de radio", MdiIcons.radio, CrystalPanel.RADIO, Source.RADIO),
    Destination("Ajustes", MdiIcons.settings, CrystalPanel.SETTINGS),
)
private val homeRail = menu.map { it.label to it.icon }
private val side = listOf(0,1,2,4,5,6,7,-1)
internal class CrystalState(context: Context) {
    val prefs = context.getSharedPreferences("crystal-tv", Context.MODE_PRIVATE)
    var preferences by mutableStateOf(HomePreferences.load(prefs))
    private var homeCatalog = java.lang.ref.WeakReference<List<XtreamLiveStream>>(null)
    private var window = HomeWindow()
    fun homeWindowFor(channels: List<XtreamLiveStream>): HomeWindow {
        if (homeCatalog.get() !== channels) {
            window = HomeWindow()
            homeCatalog = java.lang.ref.WeakReference(channels)
        }
        return window
    }
    var home by mutableStateOf(1)
    var rail by mutableStateOf(1)
    var pane by mutableStateOf(Pane.CHANNELS)
    var source by mutableStateOf(Source.ALL)
    var group by mutableStateOf(0)
    var index by mutableStateOf(0)
    var slot by mutableStateOf(0)
    var playing by mutableStateOf<XtreamLiveStream?>(null)
    var tuned by mutableStateOf(0)
    var favourites by mutableStateOf(prefs.getStringSet("fav", emptySet()).orEmpty().mapNotNull { it.toIntOrNull() }.toSet())
    var history by mutableStateOf(prefs.getString("recent", "").orEmpty().split(",").mapNotNull { it.toIntOrNull() })
    val listings = mutableStateMapOf<Int,List<EpgListing>>()
    fun played(s: XtreamLiveStream) {
        playing = s
        tuned++
        history = (listOf(s.streamId) + history).distinct().take(60)
        prefs.edit().putString("recent",history.joinToString(",")).apply()
    }
    fun favourite(id: Int) {
        favourites = if (id in favourites) favourites - id else favourites + id
        prefs.edit().putStringSet("fav",favourites.map { it.toString() }.toSet()).apply()
    }
}

private val dim = Color(0xD8DBE6EE)
private val ice = Color(0xFFADE9FF)
private val glass = Color(0x42051A2B)
private val edge = Color(0x1EFFFFFF)
private val amber = Color(0xB293805E)
private val txtShadow = Shadow(Color(0xEE010610), Offset(1.5f,2f), 4.5f)
@Composable
private fun Ink(text: String, size: Int, modifier: Modifier = Modifier, tint: Color = Color.White,
                strong: Boolean = false, icon: Boolean = false, lines: Int = 1) {
    BasicText(text, modifier, style = TextStyle(color = tint, fontFamily = if (icon) Mdi else Fira,
        fontSize = size.sp, lineHeight = (size * 1.13f).sp, shadow = txtShadow,
        fontWeight = if (strong && !icon) FontWeight.SemiBold else FontWeight.Normal),
        maxLines = lines, overflow = TextOverflow.Ellipsis)
}

private fun Modifier.marked(on: Boolean, click: () -> Unit): Modifier = this
    .background(if (on) amber else Color.Transparent, RoundedCornerShape(2.dp))
    .then(if (on) Modifier.border(0.7.dp, Color(0x75FFEFCC), RoundedCornerShape(2.dp)) else Modifier)
    .semantics { selected = on }
    .clickable(onClick = click)

private fun range(n: Int, delta: Int, total: Int) = (n + delta).coerceIn(0,(total-1).coerceAtLeast(0))
private fun EpgListing.time() = start.substringAfterLast(' ').take(5) + " – " + end.substringAfterLast(' ').take(5)

@Composable
private fun TvHome(tv: CrystalState, now: Long, open: (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val line = maxHeight * 0.074f
        Column(Modifier.align(Alignment.TopEnd).padding(end = maxWidth * 0.054f, top = maxHeight * 0.068f),
            horizontalAlignment = Alignment.End) {
            val date = Date(now * 1000)
            Ink(ClockTextFormatter.formatTime(date),21,strong = true)
            Spacer(Modifier.height(5.dp))
            Ink(ClockTextFormatter.formatDate(date),19)
        }
        Column(Modifier.align(Alignment.Center).fillMaxWidth(0.315f)) {
            menu.forEachIndexed { i, row ->
                val active = i == tv.home
                Row(Modifier.fillMaxWidth().height(line).testTag("tv_home_" + i)
                    .marked(active) { open(i) }.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(50.dp), contentAlignment = Alignment.Center) {
                        Ink(row.icon, if (active) 31 else 27,tint = if(active) Color.White else dim,icon = true)
                    }
                    Ink(row.label,if (active) 18 else 16,strong = true)
                }
            }
        }
        if (tv.playing != null) Ink("▶   " + tv.playing!!.name,13,
            Modifier.align(Alignment.BottomStart).padding(16.dp).background(glass).padding(7.dp),ice)
    }
}

@Composable
private fun VideoSurface(state: AppUiState) {
    val service = state.serviceConnected
    val active = state.playback.active
    MatchCadence(active)
    AndroidView(
        factory = { context -> PlayerView(context).apply {
            useController = false
            setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
            isFocusable = false
            descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
            UhdPlayerViewConfig.apply(this)
        } },
        modifier = Modifier.fillMaxSize(),
        onReset = null,
        onRelease = { it.keepScreenOn = false; it.player = null },
        update = { view ->
            val player = if (active || service) AppGraph.controller?.exoPlayer else null
            if (view.player !== player) view.player = player
            // Limit the stay-awake request to a visible player, including its menu overlay.
            view.keepScreenOn = active && state.playback.error == null &&
                (state.playback.playerState.name == "PLAYING" || state.playback.playerState.name == "BUFFERING")
        })
}

@Composable
internal fun CrystalTv(tv: CrystalState, panel: CrystalPanel, state: AppUiState, actions: UiActions,
        navigate: (CrystalPanel) -> Unit, push: (CrystalPanel) -> Unit, back: () -> Unit) {
    val input = state.ingest
    val snapshot = state.playback
    val activity = androidx.compose.ui.platform.LocalContext.current
    var now by remember { mutableStateOf(System.currentTimeMillis() / 1000) }
    LaunchedEffect(Unit) { while (true) { delay(10000); now = System.currentTimeMillis() / 1000 } }
    val focus = remember { FocusRequester() }
    val home = panel == CrystalPanel.HOME
    val themed = home && tv.preferences.enabled
    val player = panel == CrystalPanel.PLAYER
    val browser = !home && !player
    val catalog by produceState<CrystalCatalog?>(null, input.streams, input.categories) {
        if (!input.connected) value = null
        if (input.connected) {
            val start = android.os.SystemClock.elapsedRealtime()
            value = withContext(Dispatchers.Default) { CrystalCatalog(input.categories,input.streams) }
            android.util.Log.i("UHDCATALOG","indexMs=" + (android.os.SystemClock.elapsedRealtime()-start) +
                " size=" + value?.all?.size)
        }
    }
    val source = when(panel) {
        CrystalPanel.RADIO -> Source.RADIO
        CrystalPanel.LIBRARY -> Source.SAVED
        CrystalPanel.GUIDE -> Source.ALL
        else -> tv.source
    }
    val recent = remember(now, tv.listings.size, source, input.metadata) {
        if (source != Source.RECENT) emptySet() else {
            val ids = tv.listings.filterValues { entries -> entries.any { it.recentlyStarted(now) } }.keys.toMutableSet()
            input.metadata.channels.forEach { (id, meta) ->
                val start = meta.current?.start?.let { epgSeconds(it) }
                if (start != null && now - start in 0..1800L) ids.add(id)
            }
            ids
        }
    }
    val groups = remember(catalog,source,tv.favourites,tv.history,recent) {
        catalog?.shelves(source,tv.favourites,tv.history,recent).orEmpty()
    }
    val group = range(tv.group,0,groups.size)
    val channels = groups.getOrNull(group)?.streams.orEmpty()
    val index = range(tv.index,0,channels.size)
    val channel = channels.getOrNull(index)
    val guide = if (input.selectedStream?.streamId == channel?.streamId) input.epgListings
        else tv.listings[channel?.streamId].orEmpty()
    val slot = range(tv.slot,0,guide.size)
    val event = guide.getOrNull(slot)
    var osd by remember { mutableStateOf(true) }
    var action by remember { mutableStateOf(0) }
    var trim by remember(tv.tuned) { mutableStateOf<Int?>(null) }
    var originalTrim by remember(tv.tuned) { mutableStateOf(0) }
    fun closeTrim(save: Boolean) {
        val adjusted = trim ?: return
        AppGraph.controller?.adjustAudio(if (save) adjusted else originalTrim,save)
        trim = null
        action = 0
        osd = false
    }
    var interaction by remember { mutableStateOf(0) }
    var digits by remember { mutableStateOf("") }
    var hint by remember { mutableStateOf("") }
    LaunchedEffect(panel, tv.tuned, interaction, snapshot.renderedFirstFrame) {
        osd = true
        if (player && snapshot.renderedFirstFrame) { delay(4000); osd = false }
    }
    LaunchedEffect(hint) { if (hint.isNotBlank()) { delay(2500); hint = "" } }
    LaunchedEffect(panel, themed) { if (!themed) { withFrameNanos { }; focus.requestFocus() } }
    LaunchedEffect(input.selectedStream, input.epgListings, input.loading) {
        val id = input.selectedStream?.streamId
        if (id != null && !input.loading && input.epgListings.isNotEmpty()) {
            if (tv.listings.size >= 75) tv.listings.remove(tv.listings.keys.first())
            tv.listings[id] = input.epgListings
            if (channel?.streamId == id) tv.slot = input.epgListings.indexOfFirst { it.isCurrent(now) }.coerceAtLeast(0)
        }
    }
    LaunchedEffect(panel, channel?.streamId, tv.pane, input.loading) {
        if (browser && channel != null && !input.loading && input.connected &&
            tv.pane in listOf(Pane.CHANNELS,Pane.GUIDE) && channel.streamId != input.selectedStream?.streamId) {
            delay(420)
            actions.ingestLoadEpg(channel)
        }
    }
    fun open(n: Int) {
        if (n == -1) { navigate(CrystalPanel.HOME);return }
        val dest = menu[n]
        tv.home = n
        tv.rail = side.indexOf(n).takeIf { it >= 0 } ?: 1
        tv.pane = when(dest.panel) {
            CrystalPanel.GUIDE -> Pane.GUIDE
            CrystalPanel.LIBRARY -> Pane.GROUPS
            else -> Pane.CHANNELS
        }
        if (tv.source != dest.source) { tv.index = 0; tv.group = 0 }
        tv.source = dest.source
        tv.slot = 0
        navigate(dest.panel)
    }
    fun play(s: XtreamLiveStream, archive: String? = null, force: Boolean = false) {
        if (state.profile == null) { hint = "Preparando el dispositivo…"; return }
        if (force || s.streamId != tv.playing?.streamId || !snapshot.active || snapshot.error != null || archive != null) {
            tv.played(s)
            if (archive != null) actions.ingestPlayCatchUp(s.streamId,archive)
            else actions.ingestPlayLive(s.streamId)
        }
        action = 0
        interaction++
        if (!player) push(CrystalPanel.PLAYER)
    }
    fun zap(by: Int) {
        if (channels.isEmpty()) return
        val start = channels.indexOfFirst { it.streamId == tv.playing?.streamId }.takeIf { it >= 0 } ?: index
        tv.index = (start + by + channels.size) % channels.size
        tv.slot = 0
        play(channels[tv.index])
    }
    fun confirm() {
        when {
            home -> open(tv.home)
            player && snapshot.error != null -> tv.playing?.let { play(it,force = true) }
            player && !osd -> { interaction++; action = 0 }
            player -> when (action) {
                0 -> back()
                1 -> actions.togglePlayPause()
                2 -> actions.cycleQuality()
                3 -> zap(1)
                4 -> tv.playing?.let { tv.favourite(it.streamId) }
                5 -> LabActivity.open(activity)
                6 -> navigate(CrystalPanel.HOME)
                7 -> {
                    val controller = AppGraph.controller
                    if (controller?.audioAdjustable == true) {
                        originalTrim = controller.audioTrimMs
                        trim = originalTrim
                        digits = ""
                    } else hint = "El ajuste A/V necesita audio PCM de un canal en directo"
                }
            }
            tv.pane == Pane.RAIL -> open(side[tv.rail])
            !input.connected && !input.loading -> {
                if (input.savedCredential) actions.ingestConnect(input.baseUrl,input.username,input.password)
                else push(CrystalPanel.PROVIDER)
            }
            tv.pane == Pane.GROUPS -> tv.pane = Pane.CHANNELS
            channel == null -> tv.pane = Pane.GROUPS
            tv.pane == Pane.GUIDE && event != null && !event.isCurrent(now) -> {
                val end = epgSeconds(event.stopTimestamp)
                if (end != null && end <= now && channel.hasCatchUp &&
                    input.selectedStream?.streamId == channel.streamId && !input.loading) play(channel,event.id)
                else hint = if (end != null && end <= now) "Sin archivo disponible" else "Este programa aún no ha empezado"
            }
            else -> play(channel)
        }
    }
    fun goBack() {
        when {
            trim != null -> closeTrim(false)
            digits.isNotEmpty() -> digits = ""
            player -> back()
            home -> if (snapshot.active && tv.playing != null) push(CrystalPanel.PLAYER) else tv.home = 1
            tv.pane == Pane.GUIDE && panel != CrystalPanel.GUIDE -> tv.pane = Pane.CHANNELS
            else -> back()
        }
    }
    BackHandler { goBack() }
    LaunchedEffect(digits) {
        if (digits.isNotBlank()) {
            delay(620)
            if (input.status == "preview" && catalog?.all?.none { it.num == digits.toIntOrNull() } == true) {
                withTimeoutOrNull(8000) {
                    while (state.ingest.status == "preview" || catalog?.all?.size != state.ingest.streams.size) delay(80)
                }
            }
            val target = catalog?.all?.indexOfFirst { it.num == digits.toIntOrNull() } ?: -1
            digits = ""
            if (target < 0) hint = "Número de canal no disponible" else {
                tv.group = 0; tv.source = Source.ALL; tv.index = target
                play(catalog!!.all[target])
            }
        }
    }
    fun key(code: Int): Boolean {
        if (player && trim != null) {
            val step = when (code) {
                K.KEYCODE_DPAD_LEFT -> -50
                K.KEYCODE_DPAD_RIGHT -> 50
                K.KEYCODE_DPAD_UP -> 1000
                K.KEYCODE_DPAD_DOWN -> -1000
                K.KEYCODE_0 -> -(trim ?: 0)
                K.KEYCODE_DPAD_CENTER, K.KEYCODE_ENTER -> { closeTrim(true); return true }
                K.KEYCODE_BACK -> return false
                else -> return true
            }
            trim = ((trim ?: 0) + step).coerceIn(-12000,12000)
            AppGraph.controller?.adjustAudio(trim ?: 0,false)
            return true
        }
        val delta = if (code == K.KEYCODE_DPAD_UP || code == K.KEYCODE_DPAD_LEFT) -1 else 1
        val vertical = code == K.KEYCODE_DPAD_UP || code == K.KEYCODE_DPAD_DOWN
        val horizontal = code == K.KEYCODE_DPAD_LEFT || code == K.KEYCODE_DPAD_RIGHT
        when {
            code in K.KEYCODE_0..K.KEYCODE_9 && (player || panel == CrystalPanel.LIVE) ->
                digits = (digits + (code - K.KEYCODE_0)).takeLast(6)
            code == K.KEYCODE_DPAD_CENTER || code == K.KEYCODE_ENTER -> {
                if (player && osd) interaction++
                confirm()
            }
            code == K.KEYCODE_MENU || code == K.KEYCODE_BOOKMARK -> {
                val target = if (player) tv.playing else channel
                if (target != null && !home) {
                    tv.favourite(target.streamId)
                    hint = if (target.streamId in tv.favourites) "Guardado en favoritos" else "Eliminado de favoritos"
                } else open(7)
            }
            code == K.KEYCODE_MEDIA_PLAY_PAUSE && snapshot.active -> actions.togglePlayPause()
            code == K.KEYCODE_CHANNEL_UP || code == K.KEYCODE_CHANNEL_DOWN -> zap(if (code == K.KEYCODE_CHANNEL_UP) 1 else -1)
            home && vertical -> tv.home = range(tv.home,delta,menu.size)
            home && horizontal -> if (snapshot.active) push(CrystalPanel.PLAYER) else open(tv.home)
            player && vertical -> zap(-delta)
            player && horizontal -> { interaction++; action = range(action,delta,8) }
            browser && horizontal -> {
                tv.pane = Pane.values()[range(tv.pane.ordinal,delta,Pane.values().size)]
            }
            browser && (vertical || code == K.KEYCODE_PAGE_UP || code == K.KEYCODE_PAGE_DOWN) -> {
                val step = if(vertical) delta else if(code == K.KEYCODE_PAGE_UP) -10 else 10
                when(tv.pane) {
                    Pane.RAIL -> tv.rail = range(tv.rail,step,side.size)
                    Pane.GROUPS -> { tv.group = range(group,step,groups.size); tv.index = 0; tv.slot = 0 }
                    Pane.CHANNELS -> { tv.index = range(index,step,channels.size); tv.slot = 0 }
                    Pane.GUIDE -> tv.slot = range(slot,step,guide.size)
                }
            }
            else -> return false
        }
        return true
    }

    Box(Modifier.fillMaxSize().background(Color.Black).focusRequester(focus)
        .onPreviewKeyEvent {
            val k = it.nativeKeyEvent
            if (themed && k.keyCode !in listOf(K.KEYCODE_MEDIA_PLAY_PAUSE,
                    K.KEYCODE_CHANNEL_UP, K.KEYCODE_CHANNEL_DOWN)) return@onPreviewKeyEvent false
            k.action == K.ACTION_DOWN && (if (k.repeatCount > 0 &&
                k.keyCode in listOf(K.KEYCODE_DPAD_CENTER,K.KEYCODE_ENTER,K.KEYCODE_MENU)) true else key(k.keyCode))
        }.focusable(enabled = !themed).semantics { testTagsAsResourceId = true }) {
        if (!themed && !player && !snapshot.active) WallpaperBackdrop(Modifier.fillMaxSize())
        if (player || snapshot.active) VideoSurface(state)
        if (snapshot.active && !player) Box(Modifier.fillMaxSize().background(Color(0x58000A14)))
        when {
            themed -> {
                val current = homeEvents(tv, state)
                ThemedHome(tv, state, current, now, homeRail, ::open, ::goBack) { item, stream ->
                    // Account, programme and channel must still match when OK is pressed.
                    val live = state.ingest
                    val stamp = System.currentTimeMillis() / 1000
                    val all = catalog?.all.orEmpty()
                    val selected = all.indexOfFirst { it.streamId == stream.streamId }
                    if (!live.connected || live.streams !== input.streams ||
                        stamp < item.start || stamp >= item.end ||
                        item.sources.none { it === stream } || selected < 0 ||
                        all[selected].name != stream.name || all[selected].isAdult != 0 ||
                        live.streams.none { it.streamId == stream.streamId && it.name == stream.name && it.isAdult == 0 }) {
                        hint = "La guía cambió. Selecciona de nuevo el programa."
                    } else {
                        tv.source = Source.ALL
                        tv.pane = Pane.CHANNELS
                        tv.group = 0
                        tv.slot = 0
                        tv.index = selected
                        play(all[selected])
                    }
                }
            }
            home -> TvHome(tv,now,::open)
            player && trim != null -> Column(Modifier.align(Alignment.BottomCenter).padding(bottom=20.dp)
                .background(Color(0xA916273C),RoundedCornerShape(8.dp)).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                val value = trim ?: 0
                Ink("Sincronía del canal   ·   " + (if (value > 0) "+" else "") + value + " ms",19,strong=true)
                Ink("← Adelantar sonido     ·     Retrasar sonido →      50 ms",15,tint=ice)
                Ink("Arriba +1 s    ·    Abajo −1 s    ·    0 Restablecer    ·    OK Guardar    ·    Atrás Cancelar",13)
            }
            player -> PlayerHud(tv,state,osd,action) { action = it; interaction++; confirm() }
            else -> GuideColumns(tv,state,groups,group,channels,index,guide,slot,now,::confirm)
        }
        if (digits.isNotEmpty() || hint.isNotBlank()) Ink(digits.ifBlank { hint },20,
            Modifier.align(Alignment.TopEnd).padding(24.dp).background(Color(0x99031C2C)).padding(14.dp))
    }
}

private val iconSlots = kotlinx.coroutines.sync.Semaphore(2)
private val icons = object : android.util.LruCache<String, ImageBitmap>(3072) {
    override fun sizeOf(key: String, value: ImageBitmap) = maxOf(1, value.width*value.height/256)
}
@Composable
private fun Logo(url: String?, number: Int) {
    val logo by produceState<ImageBitmap?>(null,url) {
        value = null
        if (url.isNullOrBlank() || !url.startsWith("http")) return@produceState
        value = icons.get(url) ?: run {
            delay(320)
            while (AppGraph.controller?.prioritiseVideo == true) delay(750)
            iconSlots.withPermit {
                withContext(Dispatchers.IO) { loadLogo(url)?.also { icons.put(url,it) } }
            }
        }
    }
    Box(Modifier.size(34.dp,25.dp).background(Color(0x182D708A), RoundedCornerShape(3.dp)),
        contentAlignment = Alignment.Center) {
        val bitmap = logo
        if (bitmap == null) Ink(if (number > 0) number.toString() else "TV",11,tint=ice,strong=true)
        else Image(bitmap, null, Modifier.fillMaxSize())
    }
}

@Composable
private fun GuideColumns(tv: CrystalState, state: AppUiState, groups: List<Shelf>, group: Int,
            channels: List<XtreamLiveStream>, index: Int, guide: List<EpgListing>, slot: Int,
            now: Long, confirm: () -> Unit) {
    val input = state.ingest
    val rail = tv.pane == Pane.RAIL
    val categories = rail || tv.pane == Pane.GROUPS
    val program = tv.pane == Pane.GUIDE
    val selectedChannel = channels.getOrNull(index)
    val current = guide.getOrNull(slot)
    val showNumbers = remember(state.settingsRevision) { state.settingsModel?.isOn("show_numbers") != false }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth
        val h = maxHeight
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.width(w * (if (rail) .212f else .05f)).fillMaxHeight()
                .background(Color(0x4A506278)).border(0.5.dp,edge)) {
                side.forEachIndexed { i,n ->
                    val dest = menu.getOrNull(n)
                    Row(Modifier.fillMaxWidth().height(h * .093f).marked(rail && tv.rail == i) {
                        tv.rail = i; tv.pane = Pane.RAIL; confirm()
                    }, verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(w * .05f),contentAlignment = Alignment.Center) {
                            Ink(dest?.icon ?: MdiIcons.power,23,tint=if(rail && tv.rail==i) Color.White else dim,icon=true)
                        }
                        if (rail) Ink(dest?.label ?: "Inicio",15,strong=true)
                    }
                }
            }
            if (categories) {
                Column(Modifier.width(w * .249f).fillMaxHeight().background(glass)) {
                    for (i in indexWindow(group,groups.size,13)) {
                        Row(Modifier.height(h / 13).fillMaxWidth().marked(!rail && group == i) {
                            tv.group = i; tv.index = 0; tv.slot = 0; tv.pane = Pane.CHANNELS
                        }.padding(horizontal = 10.dp),verticalAlignment = Alignment.CenterVertically) {
                            Ink(MdiIcons.live,17,tint = dim,icon=true)
                            Spacer(Modifier.width(9.dp))
                            Ink(groups[i].name,15,Modifier.weight(1f),strong=true)
                        }
                    }
                }
            }
            Column(Modifier.width(w * (if (program) .249f else .342f)).fillMaxHeight().background(glass)) {
                if (channels.isEmpty()) {
                    val message = when {
                        input.loading || (input.connected && groups.isEmpty()) -> "Cargando canales…"
                        !input.connected && input.savedCredential -> "Sin conexión. Pulsa Aceptar para reintentar."
                        !input.connected -> "Pulsa Aceptar para abrir el proveedor"
                        tv.source == Source.RECENT -> "Sin estrenos en la guía consultada durante los últimos 30 minutos"
                        groups.getOrNull(group)?.name == "Favoritos" -> "Pulsa Menú en un canal para guardarlo aquí"
                        else -> "No hay canales en esta categoría"
                    }
                    Ink(message,16,Modifier.fillMaxWidth().marked(tv.pane == Pane.CHANNELS) { confirm() }.padding(18.dp),lines=5)
                }
                for(i in indexWindow(index,channels.size,10)) {
                    val s = channels[i]
                    val meta = input.metadata.channels[s.streamId]
                    val entry = tv.listings[s.streamId]?.firstOrNull { it.isCurrent(now) }
                    val title = entry?.title ?: meta?.current?.title ?: if (i==index && input.loading && input.status != "preview") "Cargando guía…" else "Sin tele-guía EPG"
                    val start = epgSeconds(entry?.startTimestamp.orEmpty())
                    val stop = epgSeconds(entry?.stopTimestamp.orEmpty())
                    val prog = if(start!=null && stop!=null && stop>start) ((now-start).toFloat()/(stop-start)).coerceIn(0f,1f) else 0f
                    key(s.streamId) {
                        Row(Modifier.fillMaxWidth().height(h / 10).testTag("tv_channel_" + i)
                            .marked(tv.pane == Pane.CHANNELS && i==index) {
                                tv.index = i; tv.pane = Pane.CHANNELS
                                if(i == index) confirm()
                            }.padding(horizontal=7.dp),verticalAlignment = Alignment.CenterVertically) {
                            Logo(meta?.logo ?: s.streamIcon, if(showNumbers) s.num else 0)
                            Spacer(Modifier.width(6.dp))
                            Column(Modifier.weight(1f)) {
                                Ink((if(s.streamId in tv.favourites) "★ " else "") +
                                    (if (showNumbers) s.num.toString() + ". " else "") + s.name,13,
                                    tint=if(s.streamId == tv.playing?.streamId) ice else Color.White,strong = true)
                                Ink(title,15,tint=dim)
                                Spacer(Modifier.height(4.dp))
                                Box(Modifier.fillMaxWidth().height(2.dp).background(edge)) {
                                    if(prog > 0f) Box(Modifier.fillMaxWidth(prog).fillMaxHeight().background(dim))
                                }
                            }
                        }
                    }
                }
            }
            if (!categories) {
                Column(Modifier.width(w * (if (program) .38f else .287f)).fillMaxHeight()
                    .background(Color(0x27041A2B)).padding(horizontal = 7.dp)) {
                    Ink("Hoy",16,Modifier.align(Alignment.CenterHorizontally).padding(vertical=6.dp),ice,true)
                    if (guide.isEmpty()) {
                        Ink(if (input.loading) "Consultando…" else "Sin tele-guía EPG",15,
                            Modifier.fillMaxWidth().marked(program) { tv.pane = Pane.GUIDE; confirm() }.padding(12.dp), dim)
                    }
                    for (i in indexWindow(slot,guide.size,11)) {
                        val item = guide[i]
                        Column(Modifier.height(h * .084f).fillMaxWidth().marked(program && i==slot) {
                            tv.slot=i; tv.pane=Pane.GUIDE; if(program && i==slot) confirm()
                        }.padding(horizontal=10.dp,vertical=3.dp)) {
                            Ink(item.time(),11,tint=dim)
                            Ink(item.title,15,tint=if(item.isCurrent(now)) ice else Color.White,strong=true)
                        }
                    }
                }
                Column(Modifier.weight(1f).fillMaxHeight().padding(end=14.dp)
                    .background(Color(0x420C2838)).border(0.5.dp,edge).padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Ink(selectedChannel?.name.orEmpty(),12,Modifier.weight(1f),dim,true)
                        Ink(ClockTextFormatter.formatTime(Date(now*1000)),15,strong=true)
                    }
                    if(current != null) {
                        Ink(current.title,18,Modifier.padding(vertical=7.dp),ice,true,lines=3)
                        Ink(current.time(),14,tint=dim)
                        Ink(current.description,15,Modifier.padding(top=14.dp),lines=14)
                    }
                    Spacer(Modifier.weight(1f))
                    Ink(groups.getOrNull(group)?.name.orEmpty(),13,tint=ice)
                    Ink(if (channels.isEmpty()) "" else if (input.status == "preview") "Cargando lista…" else (index+1).toString()+" / "+channels.size,12,tint=dim)
                    Ink("← Categorías    •    Menú  ★",12,Modifier.padding(top=8.dp),dim)
                }
            }
        }
    }
}

@Composable
private fun PlayerHud(tv: CrystalState, state: AppUiState, show: Boolean, focus: Int, select: (Int)->Unit) {
    val snapshot = state.playback
    val channel = tv.playing
    Box(Modifier.fillMaxSize()) {
        if (!snapshot.renderedFirstFrame || snapshot.error != null) {
            Column(Modifier.align(Alignment.Center).background(Color(0x65102135)).padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Ink(channel?.name ?: "Emisión en directo",23,strong=true)
                Ink(when {
                    snapshot.error == "El acceso al directo requiere revisión." -> snapshot.error.orEmpty()
                    snapshot.error != null -> "No avanza la señal. Aceptar para reintentar."
                    snapshot.playerState.name == "PAUSED" -> "En pausa"
                    snapshot.lastSwitch.startsWith("live_return ") ->
                        "Reconectando al directo · Intento " + snapshot.lastSwitch.substringAfter(' ')
                    snapshot.playerState.name == "PLAYING" -> "Esperando imagen…"
                    else -> "Conectando…"
                },16,tint=ice)
            }
        }
        if (show || snapshot.error != null) {
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(.92f).padding(bottom=25.dp)
                .background(Brush.horizontalGradient(listOf(Color(0x7B02182C),Color(0x52011A29))),RoundedCornerShape(6.dp))
                .border(0.6.dp,edge,RoundedCornerShape(6.dp)).padding(13.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Ink(channel?.name ?: "Emisión en directo",19,Modifier.weight(1f),strong=true)
                    Ink(snapshot.videoFormat ?: "",13,tint=dim)
                    Ink(ClockTextFormatter.formatTime(Date()),17,Modifier.padding(start=18.dp),strong=true)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    listOf("Canales",if (snapshot.playerState.name == "PAUSED") "Reanudar" else "Pausa",
                        "Calidad", "Siguiente", if(channel?.streamId in tv.favourites) "★ Guardado" else "☆ Favorito","LAB","Inicio","A/V")
                        .forEachIndexed { i,title ->
                            Ink(title,14,Modifier.marked(focus==i) { select(i) }.padding(horizontal=8.dp,vertical=7.dp),strong=true)
                        }
                }
            }
        }
    }
}
