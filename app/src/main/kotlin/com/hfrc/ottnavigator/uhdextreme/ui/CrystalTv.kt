@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.hfrc.ottnavigator.uhdextreme.ui

import android.content.Context
import android.view.KeyEvent as K
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import kotlinx.coroutines.flow.first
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
import com.hfrc.ottnavigator.uhdextreme.playback.CaptionRenderer924
import com.hfrc.ottnavigator.uhdextreme.playback.CaptionTiming924
import com.hfrc.ottnavigator.uhdextreme.epg.EpgRepository
import com.hfrc.ottnavigator.uhdextreme.epg.EpgStats
import com.hfrc.ottnavigator.uhdextreme.epg.GuidePage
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
private val side = listOf(0,1,2,4,5,6,7,-1)
internal class CrystalState(context: Context) {
    val prefs = context.getSharedPreferences("crystal-tv", Context.MODE_PRIVATE)
    var home by mutableStateOf(1)
    var rail by mutableStateOf(1)
    var pane by mutableStateOf(Pane.CHANNELS)
    var source by mutableStateOf(Source.ALL)
    var group by mutableStateOf(0)
    var slot by mutableStateOf(-1)
    var archived by mutableStateOf(false)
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
private fun EpgListing.time(): String {
    val a = epgSeconds(startTimestamp)
    val b = epgSeconds(stopTimestamp)
    return if (a != null && b != null) ClockTextFormatter.formatTime(Date(a * 1000L)) +
        " – " + ClockTextFormatter.formatTime(Date(b * 1000L))
    else start.substringAfterLast(' ').take(5) + " – " + end.substringAfterLast(' ').take(5)
}

private fun Modifier.eventButton(on: Boolean, click: () -> Unit, archive: () -> Unit): Modifier =
    this.background(if (on) amber else Color.Transparent, RoundedCornerShape(2.dp))
        .then(if (on) Modifier.border(0.7.dp, Color(0x75FFEFCC), RoundedCornerShape(2.dp)) else Modifier)
        .semantics { selected = on }
        .combinedClickable(onClick = click, onLongClick = archive,
            onClickLabel = "Ver en directo", onLongClickLabel = "Reproducir archivo")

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
private fun VideoSurface(state: AppUiState, reportView: (PlayerView?) -> Unit) {
    val service = state.serviceConnected
    val active = state.playback.active
    var cadenceView by remember { mutableStateOf<PlayerView?>(null) }
    CompositionLocalProvider(LocalCadenceView924 provides cadenceView) { MatchCadence(active) }
    androidx.compose.ui.viewinterop.AndroidView(
        factory = { c -> android.widget.FrameLayout(c).also { com.hfrc.ottnavigator.uhdextreme.uhd.engine.EngineHost.bind(it) } },
        modifier = Modifier.fillMaxSize(),
        onRelease = { com.hfrc.ottnavigator.uhdextreme.uhd.engine.EngineHost.bind(null) })
    AndroidView(
        factory = { context -> PlayerView(context).apply {
            useController = false
            setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
            // Keep the previous surface content through a same-channel Media3 reset.
            setKeepContentOnPlayerReset(true)
            isFocusable = false
            descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
            UhdPlayerViewConfig.apply(this)
            cadenceView = this
            reportView(this)
        } },
        modifier = Modifier.fillMaxSize(),
        onReset = null,
        onRelease = {
            if (cadenceView === it) { cadenceView = null; reportView(null) }
            it.keepScreenOn = false
            it.player = null
        },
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
    val player = panel == CrystalPanel.PLAYER
    val browser = !home && !player
    val navigator = rememberNavigation(activity)
    val provider = remember(input.baseUrl,input.username) {
        ChannelNavigator.provider(input.baseUrl,input.username)
    }
    val catalog by produceState<CrystalCatalog?>(null, input.connected, provider, input.streams, input.categories) {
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
    val shelf = groups.getOrNull(group)
    val category = provider + ":" + (shelf?.id ?: "loading")
    fun lastKey(key: String) = "lastChannelPerCategory:" + key
    var lastId by remember(category) {
        val k = lastKey(category)
        mutableStateOf(if (tv.prefs.contains(k)) tv.prefs.getInt(k,0) else null)
    }
    val base = rememberViewport(navigator,category,lastId)
    val query = base.query
    val viewport = base.active()
    var editing by remember(panel,category) { mutableStateOf(false) }
    var toolbar by remember(panel,category) { mutableStateOf(-1) }
    var filterInputAt by remember(category) { mutableStateOf(0L) }
    val available = shelf?.streams.orEmpty()
    var matches by remember(category,available,query) { mutableStateOf<List<XtreamLiveStream>?>(null) }
    LaunchedEffect(category,available,query,catalog) {
        if (query.isBlank()) return@LaunchedEffect
        val current = catalog ?: return@LaunchedEffect
        val started = filterInputAt.takeIf { it > 0L } ?: android.os.SystemClock.elapsedRealtime()
        filterInputAt = 0L
        val filtered = withContext(Dispatchers.Default) { ChannelNavigator.filter(available,current.search,query) }
        matches = filtered
        withFrameNanos { }
        android.util.Log.i("CRISTALNAV","size=" + available.size + " results=" + filtered.size +
            " filterUiMs=" + (android.os.SystemClock.elapsedRealtime()-started))
    }
    val channels = if (query.isBlank()) available else matches.orEmpty()
    val index = remember(channels,viewport.selectedId,viewport.selectedIndex) {
        ChannelNavigator.position(channels,viewport.selectedId,viewport.selectedIndex)
    }
    val channel = channels.getOrNull(index)
    val loaded = ChannelNavigator.loaded(channels.size,viewport.limit,index)
    fun select(i: Int) {
        val selected = channels.getOrNull(i) ?: return
        viewport.select(i,selected.streamId)
        tv.slot = -1
    }
    val stats by EpgRepository.stats
    var pages by remember(stats.session, input.connected) { mutableStateOf<Map<Int,GuidePage>>(emptyMap()) }
    var guideError by remember(stats.session, input.connected) { mutableStateOf(false) }
    var guideTools by remember(panel) { mutableStateOf(-1) }
    var diagnostic by remember(panel) { mutableStateOf(false) }
    var diagnosticIndex by remember(panel) { mutableStateOf(0) }
    var guideHour by remember(panel) { mutableStateOf(0) }
    var guideDown by remember(panel) { mutableStateOf<Pair<Int,String>?>(null) }
    val hourPoint = GuideLogic.pivot(now, guideHour)
    val minute = now / 60
    LaunchedEffect(browser, input.connected, minute, stats.session, stats.nextUtc) {
        if (browser && input.connected) EpgRepository.checkDue()
    }
    // Only the visible page and its neighbours are queried, not the complete catalogue.
    val scrollPage by remember(viewport) { derivedStateOf { viewport.list.firstVisibleItemIndex / 10 } }
    val pageFirst = (scrollPage * 10 - 10).coerceIn(0,channels.size)
    val neighbours = remember(channels,pageFirst,index / 10) {
        val rows = channels.subList(pageFirst, minOf(pageFirst + 30,channels.size)).toList()
        // Keep the selected channel available while the user scrolls by touch.
        if (channel != null && index !in pageFirst until pageFirst + rows.size) rows + channel else rows
    }
    LaunchedEffect(stats.session, input.connected) {
        tv.listings.clear()
        tv.slot = -1
    }
    LaunchedEffect(browser, input.connected, neighbours, minute, stats.session,
        stats.revision, input.metadata, input.epgListings) {
        if (!browser || !input.connected || neighbours.isEmpty()) return@LaunchedEffect
        val started = android.os.SystemClock.elapsedRealtime()
        try {
            val result = withContext(Dispatchers.IO) {
                EpgRepository.guideFor(neighbours, minute * 60 - GuideLogic.WINDOW,
                    minute * 60 + 60 + GuideLogic.WINDOW, input.metadata)
            }
            pages = result
            guideError = false
            android.util.Log.i("CRISTALEPG","visible_rows=" + result.size + " query_ms=" +
                (android.os.SystemClock.elapsedRealtime() - started))
        } catch (c: CancellationException) {
            throw c
        } catch (_: Exception) {
            guideError = true
        }
    }
    val selectedPage = pages[channel?.streamId]
    val selectedFallback = if (channel != null && input.selectedStream?.streamId == channel.streamId)
        input.epgListings else tv.listings[channel?.streamId].orEmpty()
    val guide = remember(selectedPage,selectedFallback,minute) {
        selectedPage?.listings.orEmpty().ifEmpty { selectedFallback }
            .filter { GuideLogic.overlap(it, now) }
            .sortedBy { epgSeconds(it.startTimestamp) }
    }
    val slot = if (tv.slot < 0) GuideLogic.pick(guide, hourPoint) else range(tv.slot,0,guide.size)
    val event = guide.getOrNull(slot)
    // Only a new selection opens the automatic panel. A recovery must not reopen
    // it on either transition of renderedFirstFrame. The remote has its own timer.
    val returning = snapshot.rejoiningLive
    var autoOsd by remember(panel,tv.tuned) { mutableStateOf(!returning) }
    var manualOsd by remember(panel,tv.tuned) { mutableStateOf(false) }
    val osd = manualOsd || (autoOsd && !returning)
    var action by remember { mutableStateOf(0) }
    var trim by remember(tv.tuned) { mutableStateOf<Int?>(null) }
    var originalTrim by remember(tv.tuned) { mutableStateOf(0) }
    var relativeVideo by remember(tv.tuned) { mutableStateOf(false) }
    var captionView by remember { mutableStateOf<PlayerView?>(null) }
    var showCaptions by remember(panel,tv.tuned) { mutableStateOf(false) }
    var captionStyle by remember(captionView) { mutableStateOf(0) }
    fun closeTrim(save: Boolean) {
        val adjusted = trim ?: return
        AppGraph.controller?.adjustAudio(if (save) adjusted else originalTrim,save)
        trim = null
        action = 0
        autoOsd = false
        manualOsd = false
    }
    var interaction by remember(panel,tv.tuned) { mutableStateOf(0) }
    var digits by remember { mutableStateOf("") }
    var hint by remember { mutableStateOf("") }
    LaunchedEffect(panel, tv.tuned, returning, snapshot.renderedFirstFrame) {
        if (returning) autoOsd = false
        else if (player && autoOsd && snapshot.renderedFirstFrame) {
            delay(4000)
            autoOsd = false
        }
    }
    LaunchedEffect(panel, tv.tuned, interaction) {
        if (player && interaction > 0) {
            autoOsd = false
            manualOsd = true
            delay(4000)
            manualOsd = false
        }
    }
    LaunchedEffect(hint) { if (hint.isNotBlank()) { delay(2500); hint = "" } }
    LaunchedEffect(panel,editing,tv.pane,channel == null,showCaptions) {
        if (!editing && !showCaptions) { withFrameNanos { }; focus.requestFocus() }
    }
    LaunchedEffect(input.selectedStream, input.epgListings, input.loading) {
        val id = input.selectedStream?.streamId
        if (id != null && !input.loading && input.epgListings.isNotEmpty()) {
            if (tv.listings.size >= 75) tv.listings.remove(tv.listings.keys.first())
            tv.listings[id] = input.epgListings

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
        if (tv.source != dest.source) tv.group = 0
        tv.source = dest.source
        tv.slot = -1
        navigate(dest.panel)
    }
    fun play(s: XtreamLiveStream, archive: String? = null, force: Boolean = false, numberIndex: Int? = null) {
        if (state.profile == null) { hint = "Preparando el dispositivo…"; return }
        val key = if (numberIndex == null) category else provider + ":" + ChannelNavigator.ALL
        if (numberIndex != null) {
            val all = navigator.get(key,null)
            all.filter("")
            all.select(numberIndex,s.streamId)
        } else if (channel?.streamId == s.streamId) {
            viewport.select(index,s.streamId)
        }
        if (key == category) lastId = s.streamId
        if (shelf != null) tv.prefs.edit().putInt(lastKey(key),s.streamId).apply()
        if (force || s.streamId != tv.playing?.streamId || !snapshot.active || snapshot.error != null || archive != null || tv.archived) {
            tv.archived = archive != null
            tv.played(s)
            if (archive != null) actions.ingestPlayCatchUp(s.streamId,archive)
            else actions.ingestPlayLive(s.streamId)
        }
        action = 0
        interaction++
        if (!player) push(CrystalPanel.PLAYER)
    }
    fun archive(s: XtreamLiveStream, entry: EpgListing) {
        val issue = GuideLogic.replayError(if (s.hasCatchUp) s.tvArchiveDuration else 0, entry, now)
        if (issue != null) hint = issue else play(s, entry.id)
    }
    fun retryGuide() {
        if (!input.connected) { push(CrystalPanel.PROVIDER); return }
        EpgRepository.refresh()
        if (channel != null && !input.loading && guide.isEmpty()) actions.ingestLoadEpg(channel)
    }
    fun guideTool(tool: Int) {
        when (tool) {
            0,1,2 -> {
                guideHour = if (tool == 1) 0 else GuideLogic.hour(guideHour, if (tool == 0) -1 else 1)
                tv.slot = -1
                tv.pane = Pane.GUIDE
            }
            3 -> {
                diagnostic = true
                diagnosticIndex = 0
                if (input.connected && !stats.refreshing) EpgRepository.refresh()
            }
            4 -> retryGuide()
            5 -> { diagnostic = false; open(7) }
        }
    }
    fun diagnosticAction(i: Int) {
        when (i) {
            1 -> retryGuide()
            2 -> guideTool(5)
            else -> { diagnostic = false; guideTools = -1 }
        }
    }
    fun zap(by: Int) {
        val start = ChannelNavigator.position(channels,tv.playing?.streamId,index)
        val target = ChannelNavigator.next(start,by,channels.size)
        if (target < 0) return
        select(target)
        play(channels[target])
    }
    fun lastChannel(): Boolean {
        val id = lastId ?: return false
        val i = available.indexOfFirst { it.streamId == id }
        if (i < 0) return false
        val visible = channels.indexOfFirst { it.streamId == id }
        if (visible < 0) { base.filter(""); base.select(i,id) }
        else select(visible)
        tv.slot = -1
        tv.pane = Pane.CHANNELS
        return true
    }
    fun channelTool(i: Int) {
        toolbar = -1
        guideTools = -1
        tv.pane = Pane.CHANNELS
        when (i) {
            0 -> editing = !editing
            1 -> if (!lastChannel()) hint = "Aún no hay un último canal en esta categoría"
            2 -> if (loaded < channels.size) {
                viewport.limit = loaded + ChannelNavigator.PAGE
                select(loaded)
            } else hint = "Ya están todos los canales"
            3 -> { base.filter(""); editing = false; tv.slot = -1 }
        }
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
                        relativeVideo = false
                        originalTrim = controller.audioTrimMs
                        trim = originalTrim
                        digits = ""
                    } else hint = "El ajuste A/V necesita audio PCM de un canal en directo"
                }
                8 -> { digits = ""; showCaptions = true }
            }
            tv.pane == Pane.RAIL -> open(side[tv.rail])
            !input.connected && !input.loading -> {
                if (input.savedCredential) actions.ingestConnect(input.baseUrl,input.username,input.password)
                else push(CrystalPanel.PROVIDER)
            }
            tv.pane == Pane.GROUPS -> tv.pane = Pane.CHANNELS
            channel == null -> tv.pane = Pane.GROUPS
            tv.pane == Pane.GUIDE && event == null -> guideTool(3)
            else -> play(channel)
        }
    }
    fun goBack() {
        when {
            editing -> editing = false
            toolbar >= 0 -> toolbar = -1
            diagnostic -> diagnosticAction(0)
            guideTools >= 0 -> guideTools = -1
            showCaptions -> showCaptions = false
            trim != null -> closeTrim(false)
            digits.isNotEmpty() -> digits = ""
            player -> back()
            home -> if (snapshot.active && tv.playing != null) push(CrystalPanel.PLAYER) else tv.home = 1
            tv.pane == Pane.GUIDE && panel != CrystalPanel.GUIDE -> tv.pane = Pane.CHANNELS
            tv.pane == Pane.CHANNELS && query.isNotBlank() -> channelTool(3)
            tv.pane == Pane.CHANNELS && channel?.streamId != lastId && lastChannel() -> Unit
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
                tv.group = 0; tv.source = Source.ALL
                tv.slot = -1
                play(catalog!!.all[target],numberIndex=target)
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
                K.KEYCODE_0 -> 0
                K.KEYCODE_MENU -> { relativeVideo = !relativeVideo; return true }
                K.KEYCODE_DPAD_CENTER, K.KEYCODE_ENTER -> { closeTrim(true); return true }
                K.KEYCODE_BACK -> return false
                else -> return true
            }
            trim = CaptionTiming924.manualAudioMs(trim ?: 0,step,relativeVideo,code == K.KEYCODE_0)
            AppGraph.controller?.adjustAudio(trim ?: 0,false)
            return true
        }
        val delta = if (code == K.KEYCODE_DPAD_UP || code == K.KEYCODE_DPAD_LEFT) -1 else 1
        val vertical = code == K.KEYCODE_DPAD_UP || code == K.KEYCODE_DPAD_DOWN
        val horizontal = code == K.KEYCODE_DPAD_LEFT || code == K.KEYCODE_DPAD_RIGHT
        when {
            diagnostic -> when {
                code == K.KEYCODE_BACK -> return false
                horizontal || vertical -> diagnosticIndex = range(diagnosticIndex, delta, 3)
                code == K.KEYCODE_DPAD_CENTER || code == K.KEYCODE_ENTER -> diagnosticAction(diagnosticIndex)
                else -> return true
            }
            browser && (code == K.KEYCODE_SEARCH || code == K.KEYCODE_PROG_GREEN) -> {
                guideTools = -1
                channelTool(0)
            }
            browser && code == K.KEYCODE_LAST_CHANNEL -> channelTool(1)
            browser && toolbar >= 0 -> when {
                code == K.KEYCODE_BACK -> return false
                vertical -> toolbar = -1
                horizontal -> toolbar = range(toolbar,delta,4)
                code == K.KEYCODE_DPAD_CENTER || code == K.KEYCODE_ENTER -> channelTool(toolbar)
                else -> return true
            }
            browser && (code == K.KEYCODE_INFO || code == K.KEYCODE_GUIDE) -> guideTool(3)
            browser && guideTools >= 0 -> when {
                code == K.KEYCODE_BACK -> return false
                horizontal || vertical -> {
                    val move = guideTools + (if (horizontal) delta else 3 * delta)
                    guideTools = if (move in 0..5) move else -1
                }
                code == K.KEYCODE_DPAD_CENTER || code == K.KEYCODE_ENTER -> guideTool(guideTools)
                else -> return true
            }
            browser && tv.pane == Pane.GUIDE && code == K.KEYCODE_DPAD_RIGHT ->
                guideTools = if (guide.isEmpty()) 3 else 1
            browser && tv.pane == Pane.GUIDE && (code == K.KEYCODE_PAGE_UP || code == K.KEYCODE_PAGE_DOWN) ->
                guideTool(if (code == K.KEYCODE_PAGE_UP) 0 else 2)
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
            player && code == K.KEYCODE_CAPTIONS -> { digits = ""; showCaptions = true }
            code == K.KEYCODE_MEDIA_PLAY_PAUSE && snapshot.active -> actions.togglePlayPause()
            code == K.KEYCODE_CHANNEL_UP || code == K.KEYCODE_CHANNEL_DOWN -> zap(if (code == K.KEYCODE_CHANNEL_UP) 1 else -1)
            home && vertical -> tv.home = range(tv.home,delta,menu.size)
            home && horizontal -> if (snapshot.active) push(CrystalPanel.PLAYER) else open(tv.home)
            player && vertical -> zap(-delta)
            player && horizontal -> { interaction++; action = range(action,delta,9) }
            browser && horizontal -> {
                tv.pane = Pane.values()[range(tv.pane.ordinal,delta,Pane.values().size)]
            }
            browser && (vertical || code == K.KEYCODE_PAGE_UP || code == K.KEYCODE_PAGE_DOWN) -> {
                val step = if(vertical) delta else if(code == K.KEYCODE_PAGE_UP) -10 else 10
                when(tv.pane) {
                    Pane.RAIL -> tv.rail = range(tv.rail,step,side.size)
                    Pane.GROUPS -> { tv.group = range(group,step,groups.size); tv.slot = -1 }
                    Pane.CHANNELS -> if ((index == 0 && step < 0) || channels.isEmpty()) toolbar = 0
                        else select(range(index,step,channels.size))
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
            val ok = k.keyCode == K.KEYCODE_DPAD_CENTER || k.keyCode == K.KEYCODE_ENTER
            if (showCaptions) false else if (editing) {
                if (ok && k.action == K.ACTION_DOWN) { editing = false; true } else false
            } else if (ok && browser && tv.pane == Pane.GUIDE && !diagnostic && guideTools < 0 &&
                channel != null && event != null) {
                when (k.action) {
                    K.ACTION_DOWN -> if (k.repeatCount == 0) guideDown = channel.streamId to event.id
                    K.ACTION_UP -> {
                        val same = guideDown == (channel.streamId to event.id)
                        guideDown = null
                        if (!k.isCanceled && same) {
                            if (k.eventTime - k.downTime >= android.view.ViewConfiguration.getLongPressTimeout())
                                archive(channel,event)
                            else play(channel)
                        }
                    }
                }
                true
            } else k.action == K.ACTION_DOWN && (if (k.repeatCount > 0 &&
                k.keyCode in listOf(K.KEYCODE_DPAD_CENTER,K.KEYCODE_ENTER,K.KEYCODE_MENU)) true else key(k.keyCode))
        }.focusable().semantics { testTagsAsResourceId = true }) {
        if (!player && !snapshot.active) WallpaperBackdrop(Modifier.fillMaxSize())
        if (player || snapshot.active) VideoSurface(state) { captionView = it }
        // Do not show the previous channel while tuning a different one.
        if ((player || snapshot.active) && snapshot.showInitialMessage) Box(Modifier.fillMaxSize().background(Color.Black))
        if (snapshot.active && !player) Box(Modifier.fillMaxSize().background(Color(0x58000A14)))
        when {
            home -> TvHome(tv,now,::open)
            player && showCaptions -> CaptionPanel924(captionView,captionStyle,{ captionStyle = it }) {
                showCaptions = false
                action = 0
                focus.requestFocus()
            }
            player && trim != null -> Column(Modifier.align(Alignment.BottomCenter).padding(bottom=20.dp)
                .background(Color(0xA916273C),RoundedCornerShape(8.dp)).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                val value = trim ?: 0
                Ink("Audio " + value + " ms   ·   Vídeo relativo " + (-value) + " ms",19,strong=true)
                Ink(if (relativeVideo) "← Adelantar vídeo relativo    ·    Retrasar vídeo relativo →    50 ms"
                    else "← Adelantar sonido    ·    Retrasar sonido →    50 ms",15,tint=ice)
                Ink("Menú cambia la referencia. Se ajusta el audio PCM del canal.",13,tint=dim)
                Ink("Arriba +1 s    ·    Abajo −1 s    ·    0 Restablecer    ·    OK Guardar    ·    Atrás Cancelar",13)
            }
            player -> PlayerHud(tv,state,osd,action) { action = it; interaction++; confirm() }
            else -> GuideColumns(tv,state,groups,group,channels,index,guide,slot,now,::confirm,
                pages,stats,guideError,guideHour,guideTools,::guideTool,{ play(it) },::archive,
                viewport,loaded,::select,toolbar,editing,query,matches == null && query.isNotBlank(),
                {
                    if (query != it) {
                        filterInputAt = if (it.isBlank()) 0L else android.os.SystemClock.elapsedRealtime()
                        base.filter(it)
                        tv.slot = -1
                    }
                },::channelTool)
        }
        if (diagnostic) EpgDiagnostic(stats,guideError,diagnosticIndex,::diagnosticAction)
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
private fun ChannelTools(toolbar: Int, editing: Boolean, query: String, loaded: Int, total: Int,
        update: (String) -> Unit, tool: (Int) -> Unit) {
    if (editing) {
        val field = remember { FocusRequester() }
        LaunchedEffect(Unit) { withFrameNanos { }; field.requestFocus() }
        Row(Modifier.fillMaxWidth().background(glass).padding(4.dp),verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(query,{ update(it.take(80)) },
                modifier = Modifier.weight(1f).focusRequester(field).testTag("tv_filter")
                    .border(1.dp,ice,RoundedCornerShape(3.dp)).padding(6.dp),
                singleLine = true, textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                cursorBrush = SolidColor(ice), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { tool(0) }),
                decorationBox = { content ->
                    Box { if (query.isEmpty()) Ink("Nombre o número",13,tint=dim); content() }
                })
            Ink("OK  ·  " + total,13,Modifier.marked(true) { tool(0) }.padding(6.dp),ice,true)
        }
    } else {
        Row(Modifier.fillMaxWidth().background(glass),verticalAlignment = Alignment.CenterVertically) {
            val labels = listOf(query.ifBlank { "Filtrar" }, "Último", if (loaded < total) "+200" else total.toString(), "✕")
            labels.forEachIndexed { i,label ->
                val title = when (i) {
                    0 -> "Filtrar canales"
                    1 -> "Volver al último canal"
                    2 -> "Cargar más"
                    else -> "Borrar filtro"
                }
                Ink(if (toolbar == i && i == 2 && loaded < total) title else label,12,
                    Modifier.weight(if (i == 3) .5f else if (toolbar == i) 1.6f else 1f)
                        .testTag("tv_channel_tool_" + i).semantics { contentDescription = title }
                        .marked(toolbar == i) { tool(i) }.padding(horizontal=4.dp,vertical=8.dp),ice,true)
            }
        }
    }
}

@Composable
private fun GuideColumns(tv: CrystalState, state: AppUiState, groups: List<Shelf>, group: Int,
            channels: List<XtreamLiveStream>, index: Int, guide: List<EpgListing>, slot: Int,
            now: Long, confirm: () -> Unit,
            pages: Map<Int,GuidePage>, stats: EpgStats, guideError: Boolean, guideHour: Int,
            guideTools: Int, onTool: (Int) -> Unit, playNow: (XtreamLiveStream) -> Unit,
            archive: (XtreamLiveStream,EpgListing) -> Unit, viewport: ChannelViewport, loaded: Int,
            selectRow: (Int) -> Unit, toolbar: Int, editing: Boolean, query: String, searching: Boolean,
            onQuery: (String) -> Unit, channelTool: (Int) -> Unit) {
    val input = state.ingest
    val rail = tv.pane == Pane.RAIL
    val categories = rail || tv.pane == Pane.GROUPS
    val program = tv.pane == Pane.GUIDE
    val selectedChannel = channels.getOrNull(index)
    val page = pages[selectedChannel?.streamId]
    val selectedSource = when {
        !page?.listings.isNullOrEmpty() -> page?.source
        guide.isNotEmpty() && input.selectedStream?.streamId == selectedChannel?.streamId -> stats.source
        else -> null
    }
    val cause = GuideLogic.cause(stats.error).ifBlank {
        if (guideError) "Error local de lectura. Vuelve a probar." else ""
    }
    val pivot = GuideLogic.pivot(now,guideHour)
    val anchorLabel = remember(pivot / 60,guideHour) {
        if (guideHour == 0) "Ahora" else
            java.text.SimpleDateFormat("EEE HH:mm",java.util.Locale.getDefault()).format(Date(pivot * 1000L))
    }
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
                            tv.group = i; tv.slot = -1; tv.pane = Pane.CHANNELS
                        }.padding(horizontal = 10.dp),verticalAlignment = Alignment.CenterVertically) {
                            Ink(MdiIcons.live,17,tint = dim,icon=true)
                            Spacer(Modifier.width(9.dp))
                            Ink(groups[i].name,15,Modifier.weight(1f),strong=true)
                        }
                    }
                }
            }
            Column(Modifier.width(w * (if (program) .249f else .342f)).fillMaxHeight().background(glass)) {
                ChannelTools(toolbar,editing,query,loaded,channels.size,onQuery,channelTool)
                if (channels.isEmpty()) {
                    val message = when {
                        searching -> "Buscando canales…"
                        query.isNotBlank() -> "Sin coincidencias. Pulsa Atrás para borrar el filtro."
                        input.loading || (input.connected && groups.isEmpty()) -> "Cargando canales…"
                        !input.connected && input.savedCredential -> "Sin conexión. Pulsa Aceptar para reintentar."
                        !input.connected -> "Pulsa Aceptar para abrir el proveedor"
                        tv.source == Source.RECENT -> "Sin estrenos en la guía consultada durante los últimos 30 minutos"
                        groups.getOrNull(group)?.name == "Favoritos" -> "Pulsa Menú en un canal para guardarlo aquí"
                        else -> "No hay canales en esta categoría"
                    }
                    Ink(message,16,Modifier.fillMaxWidth().marked(tv.pane == Pane.CHANNELS) { confirm() }.padding(18.dp),lines=5)
                }
                val cursor = remember(viewport) { FocusRequester() }
                val list = viewport.list
                val requestRow = tv.pane == Pane.CHANNELS && !editing && toolbar < 0
                if (loaded > 0) {
                    LaunchedEffect(viewport) {
                        list.scrollToItem(list.firstVisibleItemIndex.coerceAtMost(loaded-1),
                            list.firstVisibleItemScrollOffset)
                    }
                    LaunchedEffect(viewport,index,requestRow,loaded) {
                        snapshotFlow { list.layoutInfo.totalItemsCount }.first { it >= loaded }
                        val layout = list.layoutInfo
                        val item = layout.visibleItemsInfo.firstOrNull { it.index == index }
                        if (item == null || item.offset < layout.viewportStartOffset ||
                                item.offset + item.size > layout.viewportEndOffset) {
                            val rows = (layout.visibleItemsInfo.size - 2).coerceIn(1,8)
                            val top = if (index < list.firstVisibleItemIndex) index else (index - rows).coerceAtLeast(0)
                            list.scrollToItem(top)
                        }
                    }
                }
                key(viewport) {
                  LazyColumn(Modifier.fillMaxWidth().weight(1f).testTag("tv_channels"),state = list) {
                    items(count = loaded, key = { channels[it].streamId }) { i ->
                    val s = channels[i]
                    val meta = input.metadata.channels[s.streamId]
                    val rowPage = pages[s.streamId]
                    val entries = rowPage?.listings.orEmpty().ifEmpty { tv.listings[s.streamId].orEmpty() }
                    val entry = entries.firstOrNull { it.isCurrent(pivot) }
                    val next = entries.firstOrNull { (epgSeconds(it.startTimestamp) ?: Long.MIN_VALUE) > pivot }
                    val title = entry?.title ?: (if (guideHour == 0) meta?.current?.title else null)
                        ?: when {
                            entries.isNotEmpty() -> "Sin emisión a esta hora"
                            rowPage == null && cause.isBlank() -> "Consultando guía…"
                            stats.channels > 0 -> "Canal sin datos en el XMLTV"
                            cause.isNotBlank() -> cause
                            else -> "Guía sin datos. Pulsa Info."
                        }
                    val nextText = next?.title ?: (if (guideHour == 0) meta?.next?.title else null)
                    val start = epgSeconds(entry?.startTimestamp.orEmpty())
                    val stop = epgSeconds(entry?.stopTimestamp.orEmpty())
                    val prog = if(start!=null && stop!=null && stop>start) ((pivot-start).toFloat()/(stop-start)).coerceIn(0f,1f) else 0f
                    key(s.streamId) {
                        if (requestRow && i == index) LaunchedEffect(cursor,i) {
                            // The request lives on this row. Removing the row cancels it before detachment.
                            snapshotFlow { list.layoutInfo.visibleItemsInfo.any { it.index == i } }.first { it }
                            withFrameNanos { }
                            if (list.layoutInfo.visibleItemsInfo.any { it.index == i }) cursor.requestFocus()
                        }
                        Row(Modifier.fillMaxWidth().height((h / 10).coerceAtLeast(53.dp)).testTag("tv_channel_" + i)
                            .then(if (i == index) Modifier.focusRequester(cursor) else Modifier)
                            .marked(requestRow && i==index) {
                                selectRow(i); tv.pane = Pane.CHANNELS
                                playNow(s)
                            }.padding(horizontal=7.dp),verticalAlignment = Alignment.CenterVertically) {
                            Logo(meta?.logo ?: s.streamIcon, if(showNumbers) s.num else 0)
                            Spacer(Modifier.width(6.dp))
                            Column(Modifier.weight(1f)) {
                                Ink((if(s.streamId in tv.favourites) "★ " else "") +
                                    (if (showNumbers) s.num.toString() + ". " else "") + s.name,13,
                                    tint=if(s.streamId == tv.playing?.streamId) ice else Color.White,strong = true)
                                Ink(title,14,tint=dim)
                                if (!nextText.isNullOrBlank()) Ink("Sigue · " + nextText,11,tint=ice)
                                Spacer(Modifier.height(2.dp))
                                Box(Modifier.fillMaxWidth().height(2.dp).background(edge)) {
                                    if(prog > 0f) Box(Modifier.fillMaxWidth(prog).fillMaxHeight().background(dim))
                                }
                            }
                        }
                    }
                    }
                    if (loaded < channels.size) item(key = "more") {
                        Ink("Cargar más  ·  " + loaded + " / " + channels.size,14,
                            Modifier.fillMaxWidth().marked(false) { channelTool(2) }.padding(12.dp),ice,true)
                    }
                  }
                }
            }
            if (!categories) {
                Column(Modifier.width(w * (if (program) .38f else .287f)).fillMaxHeight()
                    .background(Color(0x27041A2B)).padding(horizontal = 7.dp)) {
                    Ink(anchorLabel + "  ·  " + GuideLogic.source(selectedSource),14,
                        Modifier.align(Alignment.CenterHorizontally).padding(vertical=5.dp),ice,true)
                    if (guide.isEmpty()) {
                        val reason = when {
                            !input.connected -> "Conecta el proveedor en Ajustes."
                            cause.isNotBlank() -> cause
                            !page?.message.isNullOrBlank() -> page?.message.orEmpty()
                            stats.channels > 0 && page != null -> "Canal sin datos en el XMLTV"
                            stats.refreshing || input.loading || page == null -> "Consultando guía…"
                            else -> "El proveedor no devolvió la guía."
                        }
                        Ink(reason + "  ·  Probar EPG",14,
                            Modifier.fillMaxWidth().marked(program && guideTools < 0) { onTool(3) }.padding(12.dp),dim,lines=5)
                    }
                    for (i in indexWindow(slot,guide.size,11)) {
                        val item = guide[i]
                        Column(Modifier.height(h * .084f).fillMaxWidth().eventButton(
                            program && i == slot && guideTools < 0,
                            { tv.slot=i; tv.pane=Pane.GUIDE; selectedChannel?.let(playNow) },
                            { tv.slot=i; tv.pane=Pane.GUIDE; selectedChannel?.let { archive(it,item) } }
                        ).padding(horizontal=10.dp,vertical=3.dp)) {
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
                    Column(Modifier.weight(1f).fillMaxWidth()) {
                        if (current != null) {
                            Ink(current.title,18,Modifier.padding(vertical=7.dp),ice,true,lines=3)
                            Ink(current.time(),14,tint=dim)
                            Ink(current.description,15,Modifier.padding(top=10.dp),lines=10)
                        }
                    }
                    if (cause.isNotBlank()) Ink(cause + if (stats.stale) " · Copia guardada" else "",
                        12, tint=ice, lines=2)
                    listOf(listOf("−1 h", "Ahora", "+1 h"), listOf("Probar EPG","Reintentar","Ajustes"))
                        .forEachIndexed { row,labels ->
                            Row(Modifier.fillMaxWidth().padding(vertical=2.dp),horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                                labels.forEachIndexed { col,label ->
                                    val id = row * 3 + col
                                    Box(Modifier.weight(1f).background(glass)
                                        .testTag("guide_tool_" + id).marked(guideTools == id) { onTool(id) }
                                        .padding(vertical=6.dp),contentAlignment=Alignment.Center) {
                                        Ink(label,12,tint=ice,strong=true)
                                    }
                                }
                            }
                        }
                    Ink(groups.getOrNull(group)?.name.orEmpty(),13,tint=ice)
                    Ink(if (channels.isEmpty()) "" else if (input.status == "preview") "Cargando lista…" else (index+1).toString()+" / "+channels.size,12,tint=dim)
                    Ink(if (program) "OK · Directo    Mantén OK · Archivo    → Opciones" else "← Categorías    •    Menú  ★    •    → Guía",
                        12,Modifier.padding(top=6.dp),dim,lines=2)
                }
            }
        }
    }
}

@Composable
private fun EpgDiagnostic(stats: EpgStats, readError: Boolean, choice: Int, select: (Int) -> Unit) {
    val total = stats.mapped + stats.unmapped
    val coverage = if (total > 0) java.lang.String.format(java.util.Locale.getDefault(),"%.2f %%",
        stats.covered * 100.0 / total) else "Pendiente"
    val stamp = remember(stats.savedUtc,stats.nextUtc) {
        val date = java.text.SimpleDateFormat("dd/MM HH:mm",java.util.Locale.getDefault())
        fun whenAt(seconds: Long) = if (seconds > 0L) date.format(Date(seconds * 1000L)) else "pendiente"
        val action = if (stats.error != null || stats.covered == 0) "Reintento" else "Próxima revisión"
        "Última guía  " + whenAt(stats.savedUtc) + "   ·   " + action + "  " + whenAt(stats.nextUtc)
    }
    Box(Modifier.fillMaxSize().background(Color(0xB3000A14)).clickable { select(0) },
        contentAlignment=Alignment.Center) {
        Column(Modifier.fillMaxWidth(.65f).background(Color(0xFA102639), RoundedCornerShape(8.dp))
            .border(0.7.dp,ice,RoundedCornerShape(8.dp)).padding(21.dp)) {
            Ink("Probar EPG",21,tint=ice,strong=true)
            Ink(GuideLogic.source(stats.source) + when {
                stats.refreshing -> "  ·  Actualizando…"
                stats.stale -> "  ·  Última copia disponible"
                else -> ""
            },16,Modifier.padding(vertical=7.dp))
            Ink(stamp,14,tint=ice)
            Ink("Descarga   " + stats.bytes + " bytes   ·   " + stats.fetchMs + " ms",15)
            Ink("XMLTV   " + stats.channels + " canales   ·   " + stats.programmes + " programas",15)
            Ink("Canales asociados   " + stats.mapped + "   ·   Sin asociar   " + stats.unmapped,15)
            Ink("Horarios inválidos   " + stats.badTimes,15)
            Ink("Con programación en 12 h   " + stats.covered + " / " + total + "   ·   " + coverage,
                16,Modifier.padding(vertical=7.dp),ice)
            val message = GuideLogic.cause(stats.error)
            if (message.isNotEmpty() || readError) Ink(message.ifEmpty { "Falló la lectura local. Reintenta." },14,lines=2)
            Row(Modifier.padding(top=10.dp),horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                listOf("Cerrar","Reintentar","Ajustes").forEachIndexed { i,label ->
                    Ink(label,15,Modifier.marked(choice==i) { select(i) }.padding(8.dp),strong=true)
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
        if (snapshot.showInitialMessage || snapshot.error != null) {
            Column(Modifier.align(Alignment.Center).background(Color(0x65102135)).padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Ink(channel?.name ?: "Emisión en directo",23,strong=true)
                Ink(when {
                    snapshot.error == "El acceso al directo requiere revisión." -> snapshot.error.orEmpty()
                    snapshot.error != null -> "No avanza la señal. Aceptar para reintentar."
                    snapshot.playerState.name == "PAUSED" -> "En pausa"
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
                        "Calidad", "Siguiente", if(channel?.streamId in tv.favourites) "★ Guardado" else "☆ Favorito","LAB","Inicio","A/V","CC")
                        .forEachIndexed { i,title ->
                            Ink(title,14,Modifier.marked(focus==i) { select(i) }.padding(horizontal=8.dp,vertical=7.dp),strong=true)
                        }
                }
            }
        }
    }
}

private data class CaptionOption924(val group: androidx.media3.common.Tracks.Group, val number: Int,
    val label: String, val selected: Boolean)

@Composable
private fun CaptionPanel924(view: PlayerView?, style: Int, updateStyle: (Int)->Unit, close: ()->Unit) {
    val player = view?.player as? androidx.media3.exoplayer.ExoPlayer
    val output = view?.subtitleView
    val text = androidx.media3.common.C.TRACK_TYPE_TEXT
    var tracks by remember(player) { mutableStateOf(player?.currentTracks) }
    DisposableEffect(player) {
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onTracksChanged(next: androidx.media3.common.Tracks) { tracks = next }
        }
        player?.addListener(listener)
        tracks = player?.currentTracks
        onDispose { player?.removeListener(listener) }
    }
    val choices = remember(tracks) {
        val result = mutableListOf<CaptionOption924>()
        tracks?.groups?.forEach { group ->
            if (group.type == text) for (i in 0 until group.length) {
                if (!group.isTrackSupported(i)) continue
                val format = group.getTrackFormat(i)
                val label = format.label ?: format.language ?: "Pista " + (result.size + 1)
                val mime = when (format.sampleMimeType) {
                    "text/vtt", "application/x-mp4-vtt" -> "WebVTT"
                    "application/x-subrip" -> "SRT"
                    "text/x-ssa" -> "SSA/ASS"
                    else -> format.sampleMimeType?.substringAfterLast('/').orEmpty()
                }
                result.add(CaptionOption924(group,i,label.take(32) + "  " + mime,group.isTrackSelected(i)))
            }
        }
        result
    }
    val renderers = remember(player) {
        val result = mutableListOf<CaptionRenderer924>()
        if (player != null) for (i in 0 until player.rendererCount) {
            (player.getRenderer(i) as? CaptionRenderer924)?.let { result.add(it) }
        }
        result
    }
    val selected = choices.indexOfFirst { it.selected }
    val reason = when {
        player == null || output == null -> "Salida de subtítulos no disponible. Vuelve al canal."
        choices.isEmpty() -> "El canal no ofrece pistas compatibles. Prueba otro canal."
        else -> ""
    }
    var delayMs by remember(player) { mutableStateOf(renderers.firstOrNull()?.delayMs ?: 0) }
    val styles = listOf("Original","Contorno","Grande sobre negro")
    val rows = mutableListOf<Int>()
    if (reason.isBlank()) {
        rows.add(0)
        if (selected >= 0) {
            if (renderers.isNotEmpty()) rows.add(1)
            rows.add(2)
        }
    }
    rows.add(3)
    var index by remember(player) { mutableStateOf(0) }
    val cursor = index.coerceIn(rows.indices)
    fun change(id: Int, step: Int) {
        if (id == 3) { close(); return }
        if (player == null || output == null || view?.player !== player || tracks != player.currentTracks) return
        when (id) {
            0 -> {
                val target = ChannelNavigator.next(selected + 1,step,choices.size + 1) - 1
                val choice = choices.getOrNull(target)
                val edit = player.trackSelectionParameters.buildUpon()
                    .clearOverridesOfType(text).setTrackTypeDisabled(text,choice == null)
                if (choice != null) {
                    output.visibility = android.view.View.VISIBLE
                    edit.setOverrideForType(androidx.media3.common.TrackSelectionOverride(
                        choice.group.mediaTrackGroup,choice.number))
                }
                player.trackSelectionParameters = edit.build()
            }
            1 -> {
                delayMs = CaptionTiming924.delayMs(if (step == 0) 0 else delayMs + 100 * step)
                renderers.forEach { it.delayMs = delayMs }
            }
            2 -> {
                val next = ChannelNavigator.next(style,step,styles.size)
                output.setApplyEmbeddedStyles(next == 0)
                if (next == 0) {
                    output.setUserDefaultStyle()
                    output.setUserDefaultTextSize()
                } else {
                    output.setStyle(androidx.media3.ui.CaptionStyleCompat(
                        android.graphics.Color.WHITE,
                        if (next == 1) android.graphics.Color.TRANSPARENT else android.graphics.Color.BLACK,
                        android.graphics.Color.TRANSPARENT,
                        androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                        android.graphics.Color.BLACK, null))
                    output.setFractionalTextSize(if (next == 1) .054f else .070f)
                }
                updateStyle(next)
            }
        }
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { withFrameNanos { }; focus.requestFocus() }
    Box(Modifier.fillMaxSize().focusRequester(focus).onPreviewKeyEvent { event ->
        val k = event.nativeKeyEvent
        if (k.keyCode == K.KEYCODE_BACK) false else {
            if (k.action == K.ACTION_DOWN) when (k.keyCode) {
                K.KEYCODE_DPAD_UP -> index = (cursor-1).coerceAtLeast(0)
                K.KEYCODE_DPAD_DOWN -> index = (cursor+1).coerceAtMost(rows.lastIndex)
                K.KEYCODE_DPAD_LEFT, K.KEYCODE_DPAD_RIGHT -> if (rows[cursor] != 3)
                    change(rows[cursor],if (k.keyCode == K.KEYCODE_DPAD_LEFT) -1 else 1)
                K.KEYCODE_ENTER, K.KEYCODE_DPAD_CENTER -> if (k.repeatCount == 0)
                    change(rows[cursor],if (rows[cursor] == 1) 0 else 1)
                K.KEYCODE_CAPTIONS -> close()
            }
            true
        }
    }.focusable(), contentAlignment = Alignment.CenterEnd) {
        Column(Modifier.padding(20.dp).fillMaxWidth(.47f)
            .background(Color(0xEE102639), RoundedCornerShape(8.dp)).padding(13.dp)) {
            Ink("Subtítulos",18,tint=ice,strong=true)
            if (reason.isNotBlank()) Ink(reason,14,lines=3)
            if (selected >= 0 && renderers.isEmpty()) Ink("Desfase no disponible en esta ruta.",13,tint=dim)
            rows.forEachIndexed { i,id ->
                val title = when (id) {
                    0 -> "Pista   ‹ " + (choices.getOrNull(selected)?.label ?: "Desactivada") + " ›"
                    1 -> "Desfase de texto   ‹ " + delayMs + " ms ›"
                    2 -> "Estilo   ‹ " + styles[style] + " ›"
                    else -> "Cerrar"
                }
                Ink(title,15,Modifier.fillMaxWidth().testTag("tv_cc_" + id)
                    .marked(cursor == i) { index = i; change(id,1) }.padding(9.dp),strong=true)
            }
            if (rows[cursor] == 1) Ink("← Adelantar   → Retrasar   ·   OK Restablecer",12,tint=dim)
        }
    }
}

