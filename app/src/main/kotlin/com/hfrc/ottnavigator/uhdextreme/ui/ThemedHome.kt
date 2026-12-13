package com.hfrc.ottnavigator.uhdextreme.ui

import android.view.KeyEvent as K
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hfrc.ottnavigator.uhdextreme.net.XtreamLiveStream
import java.util.Date

private val mint = Color(0xFF83F7DE)
private val night = Color(0xFF06141E)
private val soft = Color(0xFFCEE1EC)
private val mist = Color(0x3428485B)
private enum class Zone { RAIL, THEMES, ACTIONS, CARDS, SIGNALS }
private enum class Choice { RESUME, TUNE, SOURCES, OPTIONS }

private fun HomeEvent.headline() =
    if (!homeTeam.isNullOrBlank() && !awayTeam.isNullOrBlank()) "$homeTeam vs $awayTeam" else title

private fun timeAt(seconds: Long) = ClockTextFormatter.formatTime(Date(seconds * 1000))

@Composable
private fun Caption(text: String, size: Float, modifier: Modifier = Modifier, color: Color = Color.White,
                    bold: Boolean = false, lines: Int = 1, icon: Boolean = false) {
    BasicText(text, modifier, maxLines = lines, overflow = TextOverflow.Ellipsis,
        style = TextStyle(fontFamily = if (icon) Mdi else Fira, fontSize = size.sp,
            fontWeight = if (bold && !icon) FontWeight.SemiBold else FontWeight.Normal,
            lineHeight = (size * 1.1f).sp, color = color))
}

private fun Modifier.tile(on: Boolean, label: String, tap: () -> Unit) =
    background(if (on) mint else mist, RoundedCornerShape(7.dp))
        .semantics { selected = on; contentDescription = label }.clickable(onClick = tap)

/** The screen owns the remote only on the optional TV home. Navigation never tunes a preview. */
@Composable
internal fun ThemedHome(
    tv: CrystalState, state: AppUiState, programmes: List<HomeEvent>, now: Long,
    menu: List<Pair<String,String>>, open: (Int) -> Unit, resume: () -> Unit,
    tune: (HomeEvent, XtreamLiveStream) -> Unit,
) {
    val active = state.playback.active
    val canResume = active && tv.playing != null
    val prefs = tv.preferences
    val themes = remember(prefs) { listOf<HomeTheme?>(null) + HomeTheme.values().filter { it in prefs.themes } }
    var tab by remember(prefs) { mutableStateOf(0) }
    val shows = remember(programmes, tab, themes, now) {
        programmes.filter { it.sources.isNotEmpty() && it.start <= now && it.end > now &&
            it.theme in prefs.themes && (tab == 0 || themes.getOrNull(tab) == it.theme) }
    }
    var picked by remember(tab) { mutableStateOf<String?>(null) }
    val index = shows.indexOfFirst { it.key == picked }.coerceAtLeast(0)
    val hero = shows.getOrNull(index)
    val source = hero?.sources?.firstOrNull()
    val buttons = buildList {
        if (canResume) add(Choice.RESUME)
        add(Choice.TUNE)
        if (hero != null && hero.sources.size > 1) add(Choice.SOURCES)
        add(Choice.OPTIONS)
    }
    var button by remember(hero?.key, canResume) { mutableStateOf(0) }
    val chosen = button.coerceIn(buttons.indices)
    var zone by remember { mutableStateOf(Zone.ACTIONS) }
    var rail by remember { mutableStateOf(tv.home.coerceIn(menu.indices)) }
    var selection by remember(hero?.key) { mutableStateOf(0) }
    var showPrefs by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(showPrefs) {
        if (!showPrefs) { withFrameNanos { }; focus.requestFocus() }
    }
    LaunchedEffect(hero?.key, hero?.sources?.size) {
        if ((zone == Zone.CARDS && hero == null) || zone == Zone.SIGNALS) zone = Zone.ACTIONS
    }
    fun activate(choice: Choice) {
        when (choice) {
            Choice.RESUME -> resume()
            Choice.TUNE -> if (hero == null || source == null) open(1) else tune(hero,source)
            Choice.SOURCES -> { selection = 0; zone = Zone.SIGNALS }
            Choice.OPTIONS -> showPrefs = true
        }
    }
    fun selectCard(n: Int) {
        picked = shows[n].key
        zone = Zone.CARDS
    }
    fun key(code: Int): Boolean {
        val ok = code == K.KEYCODE_DPAD_CENTER || code == K.KEYCODE_ENTER || code == K.KEYCODE_NUMPAD_ENTER
        val left = code == K.KEYCODE_DPAD_LEFT
        val right = code == K.KEYCODE_DPAD_RIGHT
        val up = code == K.KEYCODE_DPAD_UP
        val down = code == K.KEYCODE_DPAD_DOWN
        val step = if (left || up) -1 else 1
        if (code == K.KEYCODE_MENU) { showPrefs = true; return true }
        if (!ok && !left && !right && !up && !down) return false
        when (zone) {
            Zone.RAIL -> when {
                ok -> open(rail)
                right -> zone = Zone.ACTIONS
                up || down -> rail = (rail + step).coerceIn(menu.indices)
            }
            Zone.THEMES -> when {
                left && tab == 0 -> zone = Zone.RAIL
                left || right -> tab = (tab + step).coerceIn(themes.indices)
                down || ok -> zone = Zone.ACTIONS
            }
            Zone.ACTIONS -> when {
                ok -> activate(buttons[chosen])
                left && chosen == 0 -> zone = Zone.RAIL
                left || right -> button = (chosen + step).coerceIn(buttons.indices)
                up -> zone = Zone.THEMES
                down && hero != null -> selectCard(index)
            }
            Zone.CARDS -> when {
                up || hero == null -> zone = Zone.ACTIONS
                left && index == 0 -> zone = Zone.RAIL
                left || right -> selectCard((index + step).coerceIn(shows.indices))
                ok -> activate(Choice.TUNE)
            }
            Zone.SIGNALS -> if (hero != null) when {
                left -> zone = Zone.ACTIONS
                up || down -> selection = (selection + step).coerceIn(hero.sources.indices)
                ok -> hero.sources.getOrNull(selection)?.let { tune(hero,it) }
            }
        }
        return true
    }
    BackHandler(enabled = zone != Zone.ACTIONS && !showPrefs) { zone = Zone.ACTIONS }
    if (showPrefs) HomePreferencesDialog(tv) { showPrefs = false; zone = Zone.ACTIONS }
    BoxWithConstraints(Modifier.fillMaxSize().testTag("thematic_home").focusRequester(focus)
        .onPreviewKeyEvent {
            val k = it.nativeKeyEvent
            if (k.action != K.ACTION_DOWN) false
            else if (k.repeatCount > 0 && k.keyCode in listOf(K.KEYCODE_ENTER, K.KEYCODE_DPAD_CENTER,
                K.KEYCODE_NUMPAD_ENTER, K.KEYCODE_MENU)) true else key(k.keyCode)
        }.focusable()) {
        val w = maxWidth
        val h = maxHeight
        val s = minOf(w.value / 960f, h.value / 540f).coerceIn(.6f, 2.2f)
        val x = w * .105f
        val railWidth = w * .075f
        val radius = RoundedCornerShape((8*s).dp)
        if (!active) {
            if (hero != null) HomeArt(hero, Modifier.matchParentSize(), !showPrefs)
            else Box(Modifier.matchParentSize().background(Brush.linearGradient(
                listOf(night,Color(0xFF123A4B),Color(0xFF0B1D36)))))
        }
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
            0f to Color(0xDD03101A), .4f to Color(0xA003101A), .8f to Color.Transparent)))
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to Color(0x9903101A), .25f to Color.Transparent, .55f to Color.Transparent,
            1f to Color(if (active) 0xA003101A else 0xFF03101A))))
        Row(Modifier.offset(x,h * .049f).height(h * .068f),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((7*s).dp)) {
            Caption("CRISTAL", 19*s, Modifier.padding(end = (13*s).dp), mint, true)
            val start = (tab - 2).coerceIn(0,(themes.size - 4).coerceAtLeast(0))
            for (i in start until minOf(start+4,themes.size)) {
                val label = themes[i]?.label ?: "Para ti"
                val on = zone == Zone.THEMES && tab == i
                Caption(label, 14*s, Modifier.tile(on,label) { tab = i; zone = Zone.THEMES }
                    .padding(horizontal = (13*s).dp, vertical = (6*s).dp),
                    if (on) night else if (tab == i) mint else soft, true)
            }
        }
        Caption(timeAt(now), 18*s, Modifier.align(Alignment.TopEnd)
            .padding(top = h * .061f, end = w * .05f), soft, true)
        val subtitle = when {
            hero == null && !state.ingest.connected -> if (state.ingest.loading) "Cargando canales…" else "Abre Directo para conectar el proveedor"
            hero == null -> "Sin emisiones identificadas en esta selección. Puedes abrir los canales."
            hero.headline() != hero.title -> hero.title
            else -> "Según la guía de TV"
        }
        Column(Modifier.offset(x,h * .183f).width(w * .58f).height(h * .32f),
            verticalArrangement = Arrangement.Center) {
            Caption(if (hero != null) "●  AHORA     /     " + hero.theme.label + "     ·     " +
                timeAt(hero.start) + " – " + timeAt(hero.end) else "GUÍA DE TV",14*s,color = mint,bold = true)
            Spacer(Modifier.height(h * .013f))
            Caption(hero?.headline() ?: "Tus temas", 35*s,bold = true,lines = 2)
            Spacer(Modifier.height(h * .013f))
            Caption(subtitle,15*s,color = soft)
            if (hero != null && source != null) {
                Caption(source.name + "     ·     Calidad anunciada: " + HomeEvents.qualityLabel(source),
                    14*s,Modifier.padding(top = (3*s).dp),color = soft)
                val progress = ((now-hero.start).toFloat() / (hero.end-hero.start)).coerceIn(0f,1f)
                Box(Modifier.padding(top = h * .02f).fillMaxWidth(.53f).height((3*s).dp)
                    .background(Color(0x45FFFFFF))) {
                    Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(mint))
                }
            }
        }
        Row(Modifier.offset(x,h * .535f),horizontalArrangement = Arrangement.spacedBy((9*s).dp)) {
            buttons.forEachIndexed { i, choice ->
                val label = when (choice) {
                    Choice.RESUME -> "Volver al vídeo"
                    Choice.TUNE -> if (hero != null) "▶   Ver canal" else "Ver canales"
                    Choice.SOURCES -> "Señales  ·  " + hero?.sources?.size
                    Choice.OPTIONS -> "Mis temas"
                }
                val on = zone == Zone.ACTIONS && chosen == i
                Caption(label, 16*s, Modifier.testTag("home_action_" + choice.name)
                    .tile(on,label) { button = i; zone = Zone.ACTIONS; activate(choice) }
                    .padding(horizontal = (19*s).dp, vertical = (10*s).dp),if (on) night else Color.White,true)
            }
        }
        if (hero != null) {
            Caption("En emisión     " + (index+1) + " / " + shows.size,16*s,
                Modifier.offset(x,h * .681f),soft,true)
            val first = (index - 1).coerceIn(0,(shows.size - 4).coerceAtLeast(0))
            Row(Modifier.offset(x,h * .735f),horizontalArrangement = Arrangement.spacedBy(w * .013f)) {
                for (i in first until minOf(first+4,shows.size)) {
                    val show = shows[i]
                    val on = zone == Zone.CARDS && index == i
                    val title = show.headline()
                    Box(Modifier.size(w * .204f,h * .208f).clip(radius).testTag("home_event_$i")
                        .semantics { selected = on; contentDescription = title }
                        .clickable { if (on) activate(Choice.TUNE) else selectCard(i) }) {
                        HomeArt(show,Modifier.matchParentSize(),!active && !showPrefs,compact = true)
                        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                            listOf(Color.Transparent,Color(0xEC03101A)))))
                        Caption(show.theme.label,11*s,Modifier.padding((9*s).dp)
                            .background(Color(0x9903101A),radius).padding(horizontal = (7*s).dp,vertical = (3*s).dp),
                            color = mint,bold = true)
                        Caption(title,14*s,Modifier.align(Alignment.BottomStart).fillMaxWidth()
                            .background(if (on) mint else Color.Transparent)
                            .padding((10*s).dp),if (on) night else Color.White,true,2)
                    }
                }
            }
        } else {
            Caption("Mis temas     ·     " + prefs.themes.joinToString("   /   ") { it.label },
                15*s,Modifier.offset(x,h * .78f).width(w*.8f),soft,lines=2)
        }
        val expanded = zone == Zone.RAIL
        Column(Modifier.fillMaxHeight().width(if (expanded) w * .34f else railWidth)
            .background(if (expanded) Color(0xF1071725) else Color(0x40030F1A))
            .padding(horizontal = w * .012f),verticalArrangement = Arrangement.Center) {
            menu.forEachIndexed { i, row ->
                val on = expanded && rail == i
                Row(Modifier.fillMaxWidth().height(h * .106f).testTag("thematic_rail_$i")
                    .tile(on, row.first) { open(i) },verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(railWidth - w * .024f),contentAlignment = Alignment.Center) {
                        Caption(row.second,23*s,color = if (on) night else soft,icon = true)
                    }
                    if (expanded) Caption(row.first,16*s,color = if (on) night else soft,bold = true)
                }
            }
        }
        if (hero != null && zone == Zone.SIGNALS) {
            Box(Modifier.matchParentSize().background(Color(0x7302101C))
                .clickable { zone = Zone.ACTIONS })
            Column(Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(.47f)
                .background(Color(0xE00A2031)).padding((22*s).dp), verticalArrangement = Arrangement.Center) {
                Caption("Señales disponibles",24*s,bold = true)
                Caption("Calidad anunciada por el canal",14*s,Modifier.padding(vertical = (10*s).dp),soft)
                val first = (selection-3).coerceIn(0,(hero.sources.size - 7).coerceAtLeast(0))
                for (i in first until minOf(first+7,hero.sources.size)) {
                    val item = hero.sources[i]
                    val label = HomeEvents.qualityLabel(item) + "    ·    " + item.name
                    Caption(label,16*s,Modifier.fillMaxWidth().padding(vertical = (3*s).dp)
                        .tile(selection == i,label) { tune(hero,item) }.padding((12*s).dp),
                        if (selection == i) night else Color.White,true)
                }
            }
        }
    }
}
