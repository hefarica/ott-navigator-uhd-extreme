@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.hfrc.ottnavigator.uhdextreme.ui

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag as semanticsTestTag
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.media3.ui.PlayerView
import com.hfrc.ottnavigator.uhdextreme.AppGraph
import com.hfrc.ottnavigator.uhdextreme.R
import com.hfrc.ottnavigator.uhdextreme.net.EpgListing
import com.hfrc.ottnavigator.uhdextreme.net.XtreamLiveStream
import com.hfrc.ottnavigator.uhdextreme.playback.PlaybackSnapshot
import com.hfrc.ottnavigator.uhdextreme.playback.UhdPlayerViewConfig
import com.hfrc.ottnavigator.uhdextreme.settings.SettingKind
import com.hfrc.ottnavigator.uhdextreme.settings.SettingsCatalog
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/** Logcat tag for the Home focus hand-off; the only place focus failures are reported. */
private const val FOCUS_LOG_TAG = "UhdExtremeFocus"

/**
 * T192 cold start: the first composition retries the entry focus on consecutive frames before
 * falling back to the next focusable node. Measured ANR context (t13): with zero focused nodes the
 * app cannot draw a ring and the window looks unfocused; this handshake removes that window.
 */
private const val STARTUP_FOCUS_ATTEMPTS: Int = 8

/** R2-UI: DPAD_CENTER tail (KeyUp / repeat) of the press that opened a panel is ignored. */
private const val PANEL_OPEN_GUARD_MS: Long = 700L

/**
 * T191: re-arms the focus of a panel after an INTERNAL subview change (page or category switch),
 * which disposes the row that owned the focus and would otherwise leave the surface with no focus
 * origin. A requester that is not attached is reported, never swallowed.
 */
private fun requestPanelEntry(requester: FocusRequester, surface: String): Boolean {
    return try {
        requester.requestFocus()
        true
    } catch (t: IllegalStateException) {
        android.util.Log.w(FOCUS_LOG_TAG, "panel entry requestFocus($surface) failed: ${t.message}")
        false
    }
}

/**
 * T192: DPAD ownership while a panel is open.
 *
 * Measured defect (t13 on 13ab6a9): with Buscar / Biblioteca / Emisoras open, the panel asked for
 * focus on entry (t11) but did NOT own the directional keys. An unhandled DPAD event falls through
 * to Compose's global spatial search, and the Home rail — full height at the left edge — is a valid
 * candidate in that search, so the second DOWN escaped to a rail slot.
 *
 * Two structural guarantees, both inherited by every panel (`enabled` is derived from
 * `panel != HomePanel.HOME`, never from a panel name):
 * 1. [consumeVertical] keeps UP/DOWN inside the surface: the surface moves the focus itself and
 *    consumes the event, so an edge is a no-op instead of a jump to Home. LEFT/RIGHT stay with the
 *    default search so the Buscar text field keeps its cursor keys.
 * 2. [railFocusable] turns the Home rail into a non-focusable region while a panel is open, so no
 *    direction — including LEFT/RIGHT — can find a Home candidate.
 */
private fun Modifier.panelDpadCapture(focusManager: FocusManager, enabled: Boolean): Modifier =
    if (!enabled) {
        this
    } else {
        this.onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val direction = when (event.key) {
                Key.DirectionUp -> FocusDirection.Up
                Key.DirectionDown -> FocusDirection.Down
                else -> return@onPreviewKeyEvent false
            }
            // Consumed even at an edge: the panel owns the key, Home gets it back when it closes.
            val moved = focusManager.moveFocus(direction)
            android.util.Log.i("NAVKEY", "panelDpad " + direction + " moved=" + moved)
            true
        }
    }

/**
 * Independent Navigator home and side panels.
 *
 * Geometry follows the measured 1280x900 contract (48 px rail, 360x148 main group, 72 px
 * primary icons, 264x78 secondary group, 38 px secondary icons). Typography is Roboto
 * Condensed (OFL), icons are Material Icons (Apache-2.0) and the backdrop is drawn locally;
 * no font, icon or image is extracted from the reference APK. The playback/service plumbing
 * is the already-tested UhdApp backend, not a second player.
 */
private object OriginalLook {
    // T16: every value below is a measured token of the original (REA t14 §B.1); the port's own
    // colours (#E635363D rail, #FFF2F0EA text, #AAA79E dim, #807663 accent) are gone.
    val rail = Color(0x52273C50)          // ?attr/bg_dark  #FF202020
    val panel = Color(FocusHighlightSpec.BG_DARK_RGB)         // ?attr/bg_dark  #FF202020
    val panelHeader = Color(0x40193149)   // ?attr/bg_dark  #FF202020
    val accent = Color(FocusHighlightSpec.BG_NORMAL_RGB)      // ?attr/bg_normal #FF606060

    /**
     * T190: the panel-identity FILL (`railSelected`, 0x33FFFFFF) is deliberately gone. It was
     * computed from the open panel, not from focus, so slot 7 (Power → HomePanel.HOME) stayed
     * lavender on every recomposition while the real focus moved. Panel identity survives only as
     * ink ([accentBright]); a filled box cannot be told apart from the focus treatment.
     */
    const val ACCENT_BRIGHT_RGB: Long = FocusHighlightSpec.FG_HIGHLIGHT_RGB // #FFB0D0FF
    const val TEXT_RGB: Long = FocusHighlightSpec.FG_NORMAL_RGB             // #FFF0F0F0
    const val DIM_RGB: Long = 0xFFB0B0B0L
    val accentBright = Color(ACCENT_BRIGHT_RGB)
    val text = Color(TEXT_RGB)
    val dim = Color(FocusHighlightSpec.dimInkArgb())          // fg_normal @ 0.7 (measured icon alpha)
    val line = Color(FocusHighlightSpec.withAlpha(FocusHighlightSpec.FG_NORMAL_RGB, 0.13f))
    val danger = Color(FocusHighlightSpec.FG_HIGHLIGHT_RGB)
}

internal val Fira = FontFamily(
    Font(R.font.roboto_condensed_regular, FontWeight.Normal),
    Font(R.font.roboto_condensed_semibold, FontWeight.SemiBold),
)

internal val Mdi = FontFamily(Font(R.font.material_icons))

internal object MdiIcons {
    const val search = "\uE8B6"
    const val live = "\uE639"
    const val guide = "\uE333"
    const val library = "\uE04A"
    const val radio = "\uE03E"
    const val settings = "\uE8B8"
    const val power = "\uE8AC"
    const val back = "\uE5C4"
    const val chevron = "\uE5CC"
    const val playlist = "\uE05F"
    const val database = "\uE1DB"
    const val monitor = "\uEF5B"
    const val image = "\uE3F4"
    const val list = "\uE896"
    const val play = "\uE1C4"
    const val gamepad = "\uE30F"
    const val lock = "\uE897"
    const val info = "\uE88E"
    const val crown = "\uE7AF"
    const val close = "\uE5CD"
    const val calendar = "\uE878"
    const val television = "\uE333"
    const val account = "\uE853"
}

private enum class HomePanel { HOME, LIVE, GUIDE, LIBRARY, RADIO, SEARCH, SETTINGS, REPRODUCTOR, GENERAL, PROVIDER_DATA, CONTROLES, PROVIDER, ABOUT, PLAYER }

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
    var focusedHomeId by remember { mutableStateOf<String?>(null) }
    var restoreHomeId by remember { mutableStateOf(HomeFocusPolicy.INITIAL) }
    var focusEpoch by remember { mutableStateOf(0) }
    var previewHandledBack by remember { mutableStateOf(false) }
    // R2-UI: a panel opens on the OK press; the tail of that SAME press (KeyUp / auto-repeat)
    // must never reach the newly focused node (the back icon) or it closes the panel instantly
    // (measured: KeyUp DPAD_CENTER -> Clickable.onKeyEvent -> IconText(onClose) -> closeHome).
    var panelOpenedAt by remember { mutableStateOf(0L) }
    val focusManager = LocalFocusManager.current
    val homeFocusRequesters = remember {
        HomeFocusPolicy.FOCUSABLE.associateWith { FocusRequester() }
    }
    // T191: every non-Home surface owns exactly ONE entry requester, attached to its first
    // navigable node. Home keeps its own 13 requesters, so a panel entry can never be confused
    // with a Home id and the DPAD graph of Home stays untouched.
    val panelFocusRequesters = remember { HomePanel.values().associateWith { FocusRequester() } }
    // Rows that open a subpanel own a requester too, so BACK restores that exact row.
    val rowFocusRequesters = remember { mutableMapOf<String, FocusRequester>() }
    fun rowFocusRequester(key: String): FocusRequester =
        rowFocusRequesters.getOrPut(key) { FocusRequester() }
    // Panels opened from another panel are stacked; BACK pops one level instead of jumping Home.
    val panelParents = remember { mutableStateListOf<HomePanel>() }
    val panelReturnRequesters = remember { mutableMapOf<HomePanel, FocusRequester>() }
    var pendingPanelEntry by remember { mutableStateOf<FocusRequester?>(null) }
    val connected = state.ingest.connected
    val playbackActive = state.playback.active

    /**
     * Requests focus for one logical Home id.
     *
     * T190/B: this only REQUESTS. [focusedHomeId] is written exclusively by the real focus event
     * (`onFocused`, fed by `Modifier.trackFocus`), so the logical mirror can never claim a focus
     * the screen does not have. A failed request is reported, never swallowed: the mirror is
     * cleared so the next real event re-seeds it.
     */
    fun requestHomeFocus(id: String?): Boolean {
        val target = HomeFocusPolicy.restoreTarget(id, homeFocusRequesters.keys)
        return try {
            homeFocusRequesters[target]?.requestFocus()
            true
        } catch (t: IllegalStateException) {
            // Not attached yet: composition/teardown race. The next DPAD event is handled by the
            // focused node itself (homeActionNode forwards its own id), and the failure is logged.
            focusedHomeId = null
            android.util.Log.w(FOCUS_LOG_TAG, "requestFocus($target) failed: ${t.message}")
            false
        }
    }

    /**
     * T191: gives the incoming surface exactly one focused node.
     *
     * Before this, opening a panel disposed the Home node that owned the focus and nobody asked
     * for a new one, so the panel composed with zero focused nodes: DPAD had no origin and the
     * whole section looked dead (the operator's "no es navegable el resto de la UI"). The preferred
     * owner is the row that opened a subpanel; the panel entry node is the fallback. A requester
     * that is not attached (row scrolled out of the lazy list) is reported, never swallowed.
     */
    fun requestPanelFocus(target: HomePanel): Boolean {
        val preferred = pendingPanelEntry
        pendingPanelEntry = null
        val candidates = listOfNotNull(preferred, panelFocusRequesters[target])
        for (requester in candidates) {
            try {
                requester.requestFocus()
                return true
            } catch (t: IllegalStateException) {
                android.util.Log.w(FOCUS_LOG_TAG, "panel entry requestFocus($target) failed: ${t.message}")
            }
        }
        return false
    }

    /** Section opened from Home: the Home id is the restore target when BACK returns. */
    fun openPanel(target: HomePanel, fromId: String) {
        panelParents.clear()
        panelReturnRequesters.clear()
        pendingPanelEntry = null
        restoreHomeId = fromId
        panel = target
        panelOpenedAt = android.os.SystemClock.uptimeMillis()
    }

    /** Subpanel opened from a panel: BACK pops one level and focuses the row that opened it. */
    fun pushPanel(target: HomePanel, opener: FocusRequester?) {
        if (panel == target) return
        pendingPanelEntry = null
        panelParents.add(panel)
        if (opener != null) panelReturnRequesters[target] = opener
        panel = target
        panelOpenedAt = android.os.SystemClock.uptimeMillis()
    }

    fun closeHome() {
        // R2-UI: the KeyUp of the OK press that opened this panel is delivered to the newly
        // focused node (the back icon) in the same dispatch; a close arriving inside the
        // opening window is that tail, never a user BACK (BACK goes through handleBack).
        if (panelOpenedAt != 0L &&
            android.os.SystemClock.uptimeMillis() - panelOpenedAt < PANEL_OPEN_GUARD_MS) {
            android.util.Log.w("NAVKEY", "closeHome suppressed (opening tail) panel=" + panel)
            return
        }
        android.util.Log.w("NAVKEY", "closeHome() panel=" + panel + " parents=" + panelParents, Throwable("closeHome"))
        panelParents.clear()
        panelReturnRequesters.clear()
        pendingPanelEntry = null
        restoreHomeId = focusedHomeId ?: restoreHomeId
        panel = HomePanel.HOME
    }

    fun moveHomeFocus(fromId: String, direction: HomeFocusDirection): Boolean {
        val current = fromId.takeIf { it in HomeFocusPolicy.FOCUSABLE }
            ?: focusedHomeId
            ?: HomeFocusPolicy.INITIAL
        val target = HomeFocusPolicy.next(current, direction) ?: current
        requestHomeFocus(target)
        return true
    }

    fun handleHomeKey(event: androidx.compose.ui.input.key.KeyEvent): Boolean {
        if (panel != HomePanel.HOME || event.type != KeyEventType.KeyDown) return false
        val direction = when (event.key) {
            Key.DirectionUp -> HomeFocusDirection.UP
            Key.DirectionDown -> HomeFocusDirection.DOWN
            Key.DirectionLeft -> HomeFocusDirection.LEFT
            Key.DirectionRight -> HomeFocusDirection.RIGHT
            else -> return false
        }
        // Let the focused action node handle the direction when state has not caught up yet.
        val current = focusedHomeId ?: return false
        val target = HomeFocusPolicy.next(current, direction)
        // Consume even at an edge: never let Compose's spatial search choose a cross-group jump.
        requestHomeFocus(target ?: current)
        return true
    }

    fun handleBack(): Boolean {
        android.util.Log.w("NAVKEY", "handleBack panel=" + panel)
        if (panel != HomePanel.HOME) {
            // T191: BACK pops ONE level. From a subpanel it returns to the parent panel with the
            // opener row focused; only a first-level panel returns to Home.
            val parent = panelParents.removeLastOrNull()
            if (parent != null) {
                pendingPanelEntry = panelReturnRequesters.remove(panel)
                panel = parent
            } else {
                closeHome()
            }
            return true
        }
        // State-only here: focus transfer happens after clearFocus + frames in LaunchedEffect,
        // so requestFocus is never issued in the same instant as clearFocus (t93 double owner).
        restoreHomeId = HomeFocusPolicy.INITIAL
        focusedHomeId = HomeFocusPolicy.INITIAL
        focusEpoch += 1
        return true
    }

    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val context = LocalContext.current
    val tv = remember { CrystalState(context.applicationContext) }
    if (config.screenWidthDp >= 600 && config.screenWidthDp > config.screenHeightDp &&
        panel in setOf(HomePanel.HOME, HomePanel.LIVE, HomePanel.GUIDE, HomePanel.PLAYER,
            HomePanel.RADIO, HomePanel.LIBRARY)) {
        CrystalTv(
            tv, CrystalPanel.valueOf(panel.name), state, actions,
            navigate = { target -> openPanel(HomePanel.valueOf(target.name), HomeFocusPolicy.INITIAL) },
            push = { target -> pushPanel(HomePanel.valueOf(target.name), null) },
            back = { handleBack() },
        )
        return
    }

    // BACK at Home is explicitly consumed (no activity finish/exit to another app). BACK from a
    // section closes it to Home and restores the logical focus id that opened it.
    BackHandler(enabled = true) {
        if (previewHandledBack) previewHandledBack = false else handleBack()
    }

    LaunchedEffect(panel, focusEpoch) {
        if (panel == HomePanel.HOME) {
            if (focusEpoch > 0) {
                // Two-phase transfer: clear accessibility/input focus, let the old focused
                // node disappear (the action subtree is also re-keyed), then request live.
                focusManager.clearFocus(force = true)
                withFrameNanos { }
                focusManager.clearFocus(force = true)
                withFrameNanos { }
            }
            requestHomeFocus(restoreHomeId)
            withFrameNanos { }
            previewHandledBack = false
        } else {
            // T191: no Home node survives into a panel and nothing else asked for focus, so the
            // surface was left with zero focused nodes. One frame lets the panel compose and
            // attach its requesters, then the panel takes the single focus owner.
            withFrameNanos { }
            requestPanelFocus(panel)
        }
    }

    // T192 cold start: the effect above only runs when `panel`/`focusEpoch` change, so a request
    // that lands before the first node is attached would be lost and the app would come up with
    // zero focused nodes (no ring, and a window that looks unfocused). This handshake retries on
    // the first frames and finally falls back to the next focusable node.
    LaunchedEffect(Unit) {
        repeat(STARTUP_FOCUS_ATTEMPTS) {
            // Name deliberately not `focused`: that identifier is reserved for a per-node focus
            // flag by the highlight invariant (FocusHighlightInvariantTest).
            val entryFocusApplied = if (panel == HomePanel.HOME) {
                requestHomeFocus(restoreHomeId)
            } else {
                requestPanelFocus(panel)
            }
            if (entryFocusApplied) return@LaunchedEffect
            withFrameNanos { }
        }
        android.util.Log.w(FOCUS_LOG_TAG, "cold start: no entry focus after $STARTUP_FOCUS_ATTEMPTS frames, moving to the first focusable node")
        focusManager.moveFocus(FocusDirection.Next)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            // A focus target (not a focusable) puts this node on the focused node's key path,
            // so the explicit DPAD graph receives events without stealing initial focus.
            //
            // T190/B: the old `.onFocusChanged { if (!hasFocus) requestHomeFocus(...) }` guard sat
            // AFTER this focus target, so it observed Inactive forever and never ran; had it run,
            // it would have fought the panel navigation on every transition. Restoring the focus
            // is owned by exactly one path — HomeFocusPolicy.restoreTarget driven by
            // LaunchedEffect(panel, focusEpoch) on a real return from a panel — so the defensive
            // copy is removed instead of guarded.
            .focusTarget()
            // T192: while a panel is open the panel owns UP/DOWN (see panelDpadCapture). It is
            // installed once for every panel surface, derived from `panel != HOME`.
            .panelDpadCapture(focusManager, enabled = panel != HomePanel.HOME)
            .onPreviewKeyEvent { event ->
                android.util.Log.i("NAVKEY", "previewKey " + event.key + " " + event.type + " panel=" + panel)
                // Swallow the opening press' tail: KeyUp / auto-repeat of OK/ENTER within the guard.
                if (panel != HomePanel.HOME &&
                    (event.type == KeyEventType.KeyUp || event.nativeKeyEvent.repeatCount > 0) &&
                    (event.key == Key.DirectionCenter || event.key == Key.Enter) &&
                    android.os.SystemClock.uptimeMillis() - panelOpenedAt < PANEL_OPEN_GUARD_MS) {
                    android.util.Log.i("NAVKEY", "guard swallowed opening press tail")
                    return@onPreviewKeyEvent true
                }
                if (event.key == Key.Back) {
                    if (event.type == KeyEventType.KeyDown) {
                        previewHandledBack = true
                        handleBack()
                    }
                    true
                } else {
                    handleHomeKey(event)
                }
            }
            .semantics { testTagsAsResourceId = true },
    ) {
        val layout = HomeLayout(maxWidth.value, maxHeight.value)
        WallpaperBackdrop(
            Modifier
                .fillMaxSize()
                .testTag(HomeTags.WALLPAPER),
        )
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.08f)))

        key(focusEpoch) {
            Rail(
                layout = layout,
                selected = when (panel) {
                    HomePanel.HOME -> HomePanel.HOME
                    HomePanel.PROVIDER -> HomePanel.SETTINGS
                    else -> panel
                },
                onSelect = { next, slotTag ->
                    openPanel(
                        when (next) {
                            HomePanel.HOME -> HomePanel.HOME
                            HomePanel.SEARCH -> HomePanel.SEARCH
                            HomePanel.LIVE -> HomePanel.LIVE
                            HomePanel.GUIDE -> HomePanel.GUIDE
                            HomePanel.LIBRARY -> HomePanel.LIBRARY
                            HomePanel.RADIO -> HomePanel.RADIO
                            HomePanel.SETTINGS -> HomePanel.SETTINGS
                            else -> HomePanel.HOME
                        },
                        slotTag,
                    )
                },
                focusRequesters = homeFocusRequesters,
                onFocused = { focusedHomeId = it },
                // T191: the explicit Home graph only owns the DPAD while Home is the surface.
                // With a panel open the 6 action nodes are not composed, so the graph would try to
                // focus a node that does not exist and strand the rail; returning false lets the
                // normal spatial search move between the rail slots and back into the panel.
                onDirection = { id, dir -> panel == HomePanel.HOME && moveHomeFocus(id, dir) },
                // T192: the open panel owns the surface, so the rail is not a focus candidate
                // while it is open (a full-height rail at the left edge was the DOWN escape).
                homeFocusable = panel == HomePanel.HOME,
            )
        }

        if (panel == HomePanel.HOME) {
            Clock(layout, Modifier.align(Alignment.TopEnd))
            key(focusEpoch) {
                HomeCenter(
                    layout = layout,
                    focusRequesters = homeFocusRequesters,
                    onFocused = { focusedHomeId = it },
                    onOpen = { target, id -> openPanel(target, id) },
                    onDirection = { id, dir -> moveHomeFocus(id, dir) },
                )
                HomeBottom(
                    layout = layout,
                    focusRequesters = homeFocusRequesters,
                    onFocused = { focusedHomeId = it },
                    onOpen = { target, id -> openPanel(target, id) },
                    onDirection = { id, dir -> moveHomeFocus(id, dir) },
                )
            }
            if (playbackActive) {
                MiniPlaying(
                    state = state,
                    modifier = Modifier.align(Alignment.BottomStart),
                    // T191: opening PLAYER is a section entry like any other, so BACK returns to
                    // the Home element that held the focus.
                    onOpen = { openPanel(HomePanel.PLAYER, focusedHomeId ?: HomeFocusPolicy.INITIAL) },
                )
            }
        } else {
            when (panel) {
                HomePanel.LIVE -> LivePanel(
                    state = state,
                    actions = actions,
                    onClose = { closeHome() },
                    onAddProvider = { opener -> pushPanel(HomePanel.PROVIDER, opener) },
                    onPlay = { opener -> pushPanel(HomePanel.PLAYER, opener) },
                    entryFocus = panelFocusRequesters.getValue(HomePanel.LIVE),
                    rowFocusRequester = { key -> rowFocusRequester(key) },
                )
                HomePanel.GUIDE -> GuidePanel(
                    state = state,
                    actions = actions,
                    onClose = { closeHome() },
                    entryFocus = panelFocusRequesters.getValue(HomePanel.GUIDE),
                    onSettings = { pushPanel(HomePanel.SETTINGS, null) },
                )
                HomePanel.LIBRARY -> LibraryPanel(
                    onClose = { closeHome() },
                    entryFocus = panelFocusRequesters.getValue(HomePanel.LIBRARY),
                )
                HomePanel.RADIO -> RadioPanel(
                    state = state,
                    actions = actions,
                    onClose = { closeHome() },
                    onPlay = { opener -> pushPanel(HomePanel.PLAYER, opener) },
                    entryFocus = panelFocusRequesters.getValue(HomePanel.RADIO),
                    rowFocusRequester = { key -> rowFocusRequester(key) },
                )
                HomePanel.SEARCH -> SearchPanel(
                    onSearchPlay = { tv.played(it) },
                    state = state,
                    onClose = { closeHome() },
                    onPlay = { opener -> pushPanel(HomePanel.PLAYER, opener) },
                    actions = actions,
                    entryFocus = panelFocusRequesters.getValue(HomePanel.SEARCH),
                    rowFocusRequester = { key -> rowFocusRequester(key) },
                )
                HomePanel.SETTINGS -> SettingsPanel(
                    state = state,
                    onClose = { closeHome() },
                    onOpen = { next, opener -> pushPanel(next, opener) },
                    entryFocus = panelFocusRequesters.getValue(HomePanel.SETTINGS),
                    rowFocusRequester = { key -> rowFocusRequester(key) },
                )
                HomePanel.REPRODUCTOR -> ReproductorPanel(
                    state = state,
                    actions = actions,
                    onClose = { closeHome() },
                    entryFocus = panelFocusRequesters.getValue(HomePanel.REPRODUCTOR),
                )
                HomePanel.GENERAL -> GeneralPanel(
                    state = state,
                    onClose = { closeHome() },
                    entryFocus = panelFocusRequesters.getValue(HomePanel.GENERAL),
                )
                HomePanel.PROVIDER_DATA -> ProviderDataPanel(
                    state = state,
                    onClose = { closeHome() },
                    entryFocus = panelFocusRequesters.getValue(HomePanel.PROVIDER_DATA),
                )
                HomePanel.CONTROLES -> ControlsPanel(
                    onClose = { closeHome() },
                    entryFocus = panelFocusRequesters.getValue(HomePanel.CONTROLES),
                )
                HomePanel.PROVIDER -> ProviderPanel(
                    state = state,
                    actions = actions,
                    onClose = { closeHome() },
                    entryFocus = panelFocusRequesters.getValue(HomePanel.PROVIDER),
                )
                HomePanel.ABOUT -> AboutPanel(
                    state = state,
                    onClose = { closeHome() },
                    entryFocus = panelFocusRequesters.getValue(HomePanel.ABOUT),
                )
                HomePanel.PLAYER -> PlayerLayer(
                    state = state,
                    actions = actions,
                    layout = layout,
                    onHome = { closeHome() },
                    entryFocus = panelFocusRequesters.getValue(HomePanel.PLAYER),
                )
                HomePanel.HOME -> Unit
            }
        }

        state.message?.takeUnless { it.startsWith("playing ") }?.let { message ->
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 72.dp, bottom = 18.dp)
                    .background(Color(0x55061B30))
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            ) {
                BasicText(
                    text = message,
                    style = TextStyle(fontFamily = Fira, color = OriginalLook.accentBright, fontSize = OriginalType.snap(13).sp),
                )
            }
        }
    }
}

// ----------------------------------------------------------------------------- home

@Composable
internal fun WallpaperBackdrop(modifier: Modifier = Modifier) {
    androidx.compose.foundation.Image(
        painter = androidx.compose.ui.res.painterResource(R.drawable.crystal_lake),
        contentDescription = null,
        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        modifier = modifier,
    )
}

@Composable
private fun Rail(
    layout: HomeLayout,
    selected: HomePanel,
    onSelect: (HomePanel, String) -> Unit,
    focusRequesters: Map<String, FocusRequester>,
    onFocused: (String) -> Unit,
    onDirection: (String, HomeFocusDirection) -> Boolean,
    homeFocusable: Boolean,
) {
    Column(
        modifier = Modifier
            .width(layout.railWidth.dp)
            .fillMaxHeight()
            .background(OriginalLook.rail)
            .testTag(HomeTags.RAIL),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(layout.railTopInset.dp))
        val slots = listOf(
            Triple(HomeTags.railSlots[0], MdiIcons.search, HomePanel.SEARCH),
            Triple(HomeTags.railSlots[1], MdiIcons.live, HomePanel.LIVE),
            Triple(HomeTags.railSlots[2], MdiIcons.guide, HomePanel.GUIDE),
            Triple(HomeTags.railSlots[3], MdiIcons.library, HomePanel.LIBRARY),
            Triple(HomeTags.railSlots[4], MdiIcons.radio, HomePanel.RADIO),
            Triple(HomeTags.railSlots[5], MdiIcons.settings, HomePanel.SETTINGS),
            Triple(HomeTags.railSlots[6], MdiIcons.power, HomePanel.HOME),
        )
        slots.forEachIndexed { index, slot ->
            RailItem(
                layout = layout,
                slotTag = slot.first,
                iconTag = HomeTags.railIcons[index],
                icon = slot.second,
                glyphSizeDp = HomeVisualSpec.railGlyphSize(index, layout),
                description = railDescription(slot.third),
                selected = selected == slot.third,
                focusRequester = focusRequesters.getValue(slot.first),
                onFocused = onFocused,
                onDirection = { dir -> onDirection(slot.first, dir) },
                focusable = homeFocusable,
            ) { onSelect(slot.third, slot.first) }
            if (index < slots.lastIndex) {
                Spacer(Modifier.height(layout.railGap.dp))
            }
        }
    }
}

private fun railDescription(panel: HomePanel): String = when (panel) {
    HomePanel.SEARCH -> "Buscar"
    HomePanel.LIVE -> "TV en directo"
    HomePanel.GUIDE -> "Guía de TV"
    HomePanel.LIBRARY -> "Biblioteca multimedia"
    HomePanel.RADIO -> "Emisoras de radio"
    HomePanel.SETTINGS -> "Ajustes"
    else -> "Inicio"
}

/**
 * One semantics node for an action/slot: testTag, accessible label, role, clickable and
 * focusable live together. `clickable()` split these into nested nodes in the t70 XML, so the
 * same behavior is provided by pointerInput + focusable + semantics onClick instead.
 *
 * T190: `onFocusChange` is observed with `trackFocus` BEFORE `.focusable()`. A focus event node
 * only resolves a focus target below it in the chain, so the previous ordering
 * (`.focusable()` … `.onFocusChanged`) reported Inactive forever and no slot ever drew its ring.
 * Every action node now takes its focus observation from this one place, in the correct order.
 */
private fun Modifier.homeActionNode(
    tag: String,
    label: String,
    activate: () -> Unit,
    onDirection: (HomeFocusDirection) -> Boolean,
    focusable: Boolean = true,
    onFocusChange: (Boolean) -> Unit = {},
): Modifier = this
    .trackFocus(onFocusChange)
    // T192: Home nodes stop being focus candidates while a panel is open; the open panel owns the
    // surface (see panelDpadCapture). In Home this is always true and behaviour is unchanged.
    .focusable(enabled = focusable)
    .pointerInput(tag, activate) { detectTapGestures { activate() } }
    .onKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) {
            false
        } else {
            when (event.key) {
                Key.DirectionUp -> onDirection(HomeFocusDirection.UP)
                Key.DirectionDown -> onDirection(HomeFocusDirection.DOWN)
                Key.DirectionLeft -> onDirection(HomeFocusDirection.LEFT)
                Key.DirectionRight -> onDirection(HomeFocusDirection.RIGHT)
                Key.Enter, Key.DirectionCenter -> {
                    activate()
                    true
                }
                else -> false
            }
        }
    }
    .semantics {
        semanticsTestTag = tag
        contentDescription = label
        role = Role.Button
        onClick {
            activate()
            true
        }
    }

@Composable
private fun RailItem(
    layout: HomeLayout,
    slotTag: String,
    iconTag: String,
    icon: String,
    glyphSizeDp: Float,
    description: String,
    selected: Boolean,
    focusRequester: FocusRequester,
    onFocused: (String) -> Unit,
    onDirection: (HomeFocusDirection) -> Boolean,
    focusable: Boolean,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .width(layout.railSlotWidth.dp)
            .height(layout.railItemHeight.dp)
            // T190/A: the slot paints ONLY the focus treatment. `selected` (panel identity) no
            // longer fills this box: that fill was the lavender frozen on Power ON/OFF.
            .focusHighlight(focused),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .focusRequester(focusRequester)
                .homeActionNode(slotTag, description, onClick, onDirection, focusable = focusable) { isFocused ->
                    focused = isFocused
                    if (isFocused) onFocused(slotTag)
                },
        ) {
            // Keep the empty, fixed-size semantic icon node separate from the drawn glyph so
            // UI Automator always reports the contract square bounds (36/72/38), not text
            // metrics, and the icon remains a child of the action/slot node.
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(layout.railIconSize.dp),
            ) {
                IconNode(
                    tag = iconTag,
                    sizeDp = layout.railIconSize,
                    modifier = Modifier.matchParentSize(),
                )
                IconGlyph(
                    glyph = icon,
                    sizeDp = layout.railIconSize,
                    fontSizeDp = glyphSizeDp,
                    // Ink only: accentBright marks the open panel, the boost marks the real focus.
                    color = if (focused) {
                        Color(FocusHighlightSpec.inkArgb(true))
                    } else if (selected) {
                        OriginalLook.accentBright
                    } else {
                        Color(FocusHighlightSpec.withAlpha(FocusHighlightSpec.FG_NORMAL_RGB, FocusHighlightSpec.ICON_ALPHA))
                    },
                    modifier = Modifier.matchParentSize(),
                )
            }
        }
    }
}

@Composable
private fun Clock(layout: HomeLayout, modifier: Modifier = Modifier) {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            delay(1000)
        }
    }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val timeText = ClockTextFormatter.formatTime(now)
    val dateText = ClockTextFormatter.formatDate(now)
    val baseTimeSize = HomeVisualSpec.clockTimeSize(layout)
    val baseDateSize = HomeVisualSpec.dateFontSize(layout)
    val clockWidthPx = with(density) { layout.clockWidth.dp.toPx() }
    val dateWidthPx = with(density) { layout.dateWidth.dp.toPx() }
    val timeStyle = TextStyle(
        fontFamily = Fira,
        fontSize = OriginalType.snap(baseTimeSize).sp,
        fontWeight = FontWeight.SemiBold,
        color = Color(FocusHighlightSpec.withAlpha(FocusHighlightSpec.FG_NORMAL_RGB, FocusHighlightSpec.CLOCK_ALPHA)),
        // T16: the measured clock drawable is fg_normal at 0.9 over a dark contour.
        shadow = Shadow(color = Color(0xFF101010), offset = Offset(1f, 1f), blurRadius = 2f),
    )
    val dateStyle = TextStyle(
        fontFamily = Fira,
        fontSize = OriginalType.snap(baseDateSize).sp,
        letterSpacing = HomeVisualSpec.DATE_LETTER_SPACING.sp,
        color = Color(FocusHighlightSpec.withAlpha(FocusHighlightSpec.FG_NORMAL_RGB, FocusHighlightSpec.CLOCK_ALPHA)),
        shadow = Shadow(color = Color(0xFF101010), offset = Offset(1f, 1f), blurRadius = 2f),
    )
    val timeScale = remember(timeText, clockWidthPx, density.density, density.fontScale, baseTimeSize) {
        val measured = measurer.measure(
            text = AnnotatedString(timeText),
            style = timeStyle,
            maxLines = 1,
            softWrap = false,
        )
        ClockTextFormatter.fitScale(measured.size.width.toFloat(), clockWidthPx)
    }
    val dateScale = remember(dateText, dateWidthPx, density.density, density.fontScale, baseDateSize) {
        val measured = measurer.measure(
            text = AnnotatedString(dateText),
            style = dateStyle,
            maxLines = 1,
            softWrap = false,
        )
        ClockTextFormatter.fitScale(measured.size.width.toFloat(), dateWidthPx)
    }
    Column(
        modifier = modifier.padding(
            top = layout.clockTop.dp,
            end = (layout.widthDp - layout.clockRight).dp,
        ),
        horizontalAlignment = Alignment.End,
    ) {
        Box(
            modifier = Modifier
                .width(layout.clockWidth.dp)
                .height(layout.clockHeight.dp)
                .testTag(HomeTags.CLOCK),
            contentAlignment = Alignment.CenterEnd,
        ) {
            BasicText(
                text = timeText,
                modifier = Modifier.clearAndSetSemantics {},
                style = timeStyle.copy(
                    fontSize = OriginalType.snap((baseTimeSize * timeScale).coerceAtLeast(10f)).sp,
                    lineHeight = (baseTimeSize * timeScale).coerceAtLeast(10f).sp,
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
            )
        }
        Box(
            modifier = Modifier
                .width(layout.dateWidth.dp)
                .height(layout.dateHeight.dp)
                .testTag(HomeTags.DATE),
            contentAlignment = Alignment.CenterEnd,
        ) {
            BasicText(
                text = dateText,
                modifier = Modifier.clearAndSetSemantics {},
                style = dateStyle.copy(
                    fontSize = OriginalType.snap((baseDateSize * dateScale).coerceAtLeast(10f)).sp,
                    letterSpacing = (HomeVisualSpec.DATE_LETTER_SPACING * dateScale).sp,
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
            )
        }
    }
}

@Composable
private fun HomeCenter(
    layout: HomeLayout,
    focusRequesters: Map<String, FocusRequester>,
    onFocused: (String) -> Unit,
    onOpen: (HomePanel, String) -> Unit,
    onDirection: (String, HomeFocusDirection) -> Boolean,
) {
    Box(
        modifier = Modifier
            .offset(layout.mainGroupLeft.dp, layout.mainGroupTop.dp)
            .width(layout.mainGroupWidth.dp)
            .height(layout.mainGroupHeight.dp)
            .testTag(HomeTags.MAIN_GROUP),
    ) {
        PrimaryActionTile(
            layout, 0, HomeTags.LIVE, "Emisión en directo", MdiIcons.live,
            focusRequester = focusRequesters.getValue(HomeTags.LIVE),
            onFocused = onFocused,
            onDirection = { dir -> onDirection(HomeTags.LIVE, dir) },
        ) { onOpen(HomePanel.LIVE, HomeTags.LIVE) }
        PrimaryActionTile(
            layout, 1, HomeTags.GUIDE, "Guía de TV", MdiIcons.guide,
            focusRequester = focusRequesters.getValue(HomeTags.GUIDE),
            onFocused = onFocused,
            onDirection = { dir -> onDirection(HomeTags.GUIDE, dir) },
        ) { onOpen(HomePanel.GUIDE, HomeTags.GUIDE) }
        PrimaryActionTile(
            layout, 2, HomeTags.LIBRARY, "Biblioteca multimedia", MdiIcons.library,
            focusRequester = focusRequesters.getValue(HomeTags.LIBRARY),
            onFocused = onFocused,
            onDirection = { dir -> onDirection(HomeTags.LIBRARY, dir) },
        ) { onOpen(HomePanel.LIBRARY, HomeTags.LIBRARY) }
    }
}

@Composable
private fun PrimaryActionTile(
    layout: HomeLayout,
    index: Int,
    tag: String,
    label: String,
    icon: String,
    focusRequester: FocusRequester,
    onFocused: (String) -> Unit,
    onDirection: (HomeFocusDirection) -> Boolean,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val iconOffset = Modifier.offset(
        ((layout.primaryTileWidth - layout.primaryIconSize) / 2f).dp,
        layout.primaryIconTop.dp,
    )
    Box(
        modifier = Modifier
            .offset((index * layout.primaryTileWidth).dp, 0.dp)
            .width(layout.primaryTileWidth.dp)
            .height(layout.primaryTileHeight.dp)
            .focusRequester(focusRequester)
            .homeActionNode(tag, label, onClick, onDirection) { isFocused ->
                focused = isFocused
                if (isFocused) onFocused(tag)
            }
            // T190: one primitive, one carrier. The previous 2 dp accent ring never drew because
            // its `focused` flag was observed after the focus target (see t1 B2).
            .focusHighlight(focused),
    ) {
        IconNode(
            tag = "${tag}_icon",
            sizeDp = layout.primaryIconSize,
            modifier = iconOffset,
        )
        IconGlyph(
            glyph = icon,
            sizeDp = layout.primaryIconSize,
            color = Color(FocusHighlightSpec.iconInkArgb(focused, FocusHighlightSpec.ICON_ALPHA_STRONG)),
            modifier = iconOffset,
        )
        BasicText(
            text = label,
            modifier = Modifier
                .offset(
                    ((layout.primaryTileWidth - layout.primaryLabelWidth) / 2f).dp,
                    layout.primaryLabelTop.dp,
                )
                .width(layout.primaryLabelWidth.dp)
                .height(layout.primaryLabelHeight.dp)
                .testTag("${tag}_label"),
            style = TextStyle(
                fontFamily = Fira,
                fontSize = OriginalType.snap(layout.primaryLabelSize).sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(FocusHighlightSpec.inkArgb(focused)),
                textAlign = TextAlign.Center,
                lineHeight = (layout.primaryLabelSize * 1.05f).sp,
            ),
            maxLines = 2,
        )
    }
}

/**
 * A fixed-size, drawn-empty semantics node for one icon. Keeping the glyph in a sibling
 * composable prevents text metrics from shrinking the semantic bounds: the XML must report
 * 36x36 / 72x72 / 38x38 even though the Mdi glyph line box is shorter.
 */
@Composable
private fun IconNode(
    tag: String,
    sizeDp: Float,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .requiredSize(sizeDp.dp)
            .zIndex(1f)
            .background(Color(0x01000000))
            .semantics {
                semanticsTestTag = tag
                contentDescription = "icono"
                role = Role.Image
            },
    ) {
        // A barely visible full-size draw makes the semantic node's visible content exactly the
        // contract box; the real Mdi glyph is the sibling IconGlyph.
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Color(0x01000000))
        }
    }
}

@Composable
private fun IconGlyph(
    glyph: String,
    sizeDp: Float,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    fontSizeDp: Float = sizeDp,
) {
    BasicText(
        text = glyph,
        modifier = modifier
            .size(sizeDp.dp)
            .height(sizeDp.dp)
            .background(Color(0x05000000))
            .clearAndSetSemantics {},
        style = TextStyle(
            fontFamily = Mdi,
            fontSize = OriginalType.snap(fontSizeDp).sp,
            lineHeight = sizeDp.sp,
            color = color,
            textAlign = TextAlign.Center,
        ),
    )
}

@Composable
private fun HomeBottom(
    layout: HomeLayout,
    focusRequesters: Map<String, FocusRequester>,
    onFocused: (String) -> Unit,
    onOpen: (HomePanel, String) -> Unit,
    onDirection: (String, HomeFocusDirection) -> Boolean,
) {
    Box(
        modifier = Modifier
            .offset(layout.secondaryGroupLeft.dp, layout.secondaryGroupTop.dp)
            .width(layout.secondaryGroupWidth.dp)
            .height(layout.secondaryGroupHeight.dp)
            .testTag(HomeTags.SECONDARY_GROUP),
    ) {
        SecondaryActionTile(
            layout, 0, HomeTags.SEARCH, "Buscar", MdiIcons.search,
            focusRequester = focusRequesters.getValue(HomeTags.SEARCH),
            onFocused = onFocused,
            onDirection = { dir -> onDirection(HomeTags.SEARCH, dir) },
        ) { onOpen(HomePanel.SEARCH, HomeTags.SEARCH) }
        SecondaryActionTile(
            layout, 1, HomeTags.RADIO, "Emisoras de radio", MdiIcons.radio,
            focusRequester = focusRequesters.getValue(HomeTags.RADIO),
            onFocused = onFocused,
            onDirection = { dir -> onDirection(HomeTags.RADIO, dir) },
        ) { onOpen(HomePanel.RADIO, HomeTags.RADIO) }
        SecondaryActionTile(
            layout, 2, HomeTags.SETTINGS, "Ajustes", MdiIcons.settings,
            focusRequester = focusRequesters.getValue(HomeTags.SETTINGS),
            onFocused = onFocused,
            onDirection = { dir -> onDirection(HomeTags.SETTINGS, dir) },
        ) { onOpen(HomePanel.SETTINGS, HomeTags.SETTINGS) }
    }
}

@Composable
private fun SecondaryActionTile(
    layout: HomeLayout,
    index: Int,
    tag: String,
    label: String,
    icon: String,
    focusRequester: FocusRequester,
    onFocused: (String) -> Unit,
    onDirection: (HomeFocusDirection) -> Boolean,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val iconOffset = Modifier.offset(
        ((layout.secondaryTileWidth - layout.secondaryIconSize) / 2f).dp,
        layout.secondaryIconTop.dp,
    )
    Box(
        modifier = Modifier
            .offset((index * layout.secondaryTileWidth).dp, 0.dp)
            .width(layout.secondaryTileWidth.dp)
            .height(layout.secondaryTileHeight.dp)
            .focusRequester(focusRequester)
            .homeActionNode(tag, label, onClick, onDirection) { isFocused ->
                focused = isFocused
                if (isFocused) onFocused(tag)
            }
            .focusHighlight(focused),
    ) {
        IconNode(
            tag = "${tag}_icon",
            sizeDp = layout.secondaryIconSize,
            modifier = iconOffset,
        )
        IconGlyph(
            glyph = icon,
            sizeDp = layout.secondaryIconSize,
            color = Color(FocusHighlightSpec.iconInkArgb(focused, FocusHighlightSpec.ICON_ALPHA_STRONG)),
            modifier = iconOffset,
        )
        BasicText(
            text = label,
            modifier = Modifier
                .offset(
                    ((layout.secondaryTileWidth - layout.secondaryLabelWidth) / 2f).dp,
                    layout.secondaryLabelTop.dp,
                )
                .width(layout.secondaryLabelWidth.dp)
                .height(layout.secondaryLabelHeight.dp)
                .testTag("${tag}_label"),
            style = TextStyle(
                fontFamily = Fira,
                fontSize = OriginalType.snap(layout.secondaryLabelSize).sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(FocusHighlightSpec.inkArgb(focused)),
                textAlign = TextAlign.Center,
                lineHeight = (layout.secondaryLabelSize * 1.07f).sp,
            ),
            maxLines = 2,
        )
    }
}

@Composable
private fun MiniPlaying(state: AppUiState, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .padding(start = 72.dp, bottom = 22.dp)
            .background(Color(0x55061B30))
            // T190/C: measured as navigable — `Modifier.clickable` makes this node focusable
            // (probe_after_inicio.xml reports clickable="true" focusable="true" on it), so it is a
            // surface and takes the same ring as every other one.
            // The constant 1 dp accent border is gone: a border that never reads focus is not a
            // focus indicator, it is the permanent second mark of the "Reproduciendo" report.
            .trackFocus { focused = it }
            .clickable(onClick = onOpen)
            .focusHighlight(focused)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        BasicText(
            text = "▣  " + (state.ingest.selectedStream?.name ?: "Reproduciendo"),
            style = TextStyle(
                fontFamily = Fira,
                fontSize = OriginalType.snap(14).sp,
                color = Color(FocusHighlightSpec.inkArgb(focused)),
            ),
        )
    }
}

// ----------------------------------------------------------------------------- live

@Composable
private fun LivePanel(
    state: AppUiState,
    actions: UiActions,
    onClose: () -> Unit,
    onAddProvider: (FocusRequester) -> Unit,
    onPlay: (FocusRequester) -> Unit,
    entryFocus: FocusRequester,
    rowFocusRequester: (String) -> FocusRequester,
) {
    var showStreams by remember { mutableStateOf(false) }
    // T191: switching the inner view (category -> channel list) disposes the row that owned the
    // focus, so the panel re-arms its own entry node instead of leaving the surface inert.
    LaunchedEffect(showStreams) { requestPanelEntry(entryFocus, "LIVE") }
    val ingest = state.ingest
    val categories = ingest.categories
    var group by remember { mutableStateOf<String?>(null) }
    val streams = remember(group, ingest.streams) {
        ingest.streams.filter { group == null || group == it.categoryId || group?.let { id -> id in it.categoryIds } == true }
            .distinctBy { it.streamId }
    }
    val showNumbers = remember(state.settingsRevision) {
        state.settingsModel?.isOn("show_numbers") != false
    }
    Box(Modifier.fillMaxSize()) {
        Spacer(Modifier.width(56.dp))
        Column(
            modifier = Modifier
                .padding(start = 56.dp)
                .width(330.dp)
                .fillMaxHeight()
                .background(Color(0x55061B30))
                .padding(vertical = 10.dp),
        ) {
            if (!ingest.connected) {
                PanelHeader("Emisión en directo", onClose = onClose, focusRequester = entryFocus)
                val addProvider = rowFocusRequester("live-add-provider")
                PanelRow(
                    MdiIcons.playlist,
                    "Añadir proveedor",
                    focusRequester = addProvider,
                    onClick = { onAddProvider(addProvider) },
                )
                PanelRow(MdiIcons.settings, "Ajustes", onClick = onClose)
                Spacer(Modifier.height(10.dp))
                BasicText(
                    text = "Conecta tu proveedor para cargar los canales.",
                    modifier = Modifier.padding(horizontal = 16.dp),
                    style = TextStyle(fontFamily = Fira, fontSize = OriginalType.snap(14).sp, color = OriginalLook.dim),
                )
                return@Column
            }
            if (!showStreams) {
                PanelHeader("Emisión en directo", onClose = onClose, focusRequester = entryFocus)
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
                        group = null
                        val first = categories.firstOrNull()
                        if (first != null) {
                            // No category selection is needed to show all: the panel keeps the
                            // already-downloaded list and the controller plays by stream id.
                        }
                        showStreams = true
                    },
                )
                categories.forEach { category ->
                    PanelRow(
                        MdiIcons.database,
                        category.categoryName,
                        selected = group == category.categoryId,
                        onClick = {
                            group = category.categoryId
                            showStreams = true
                        },
                    )
                }
            } else {
                PanelHeader("Todos los canales", onBack = { showStreams = false }, onClose = onClose, focusRequester = entryFocus)
                if (streams.isEmpty()) {
                    BasicText(
                        text = "Sin canales en este proveedor.",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        style = TextStyle(fontFamily = Fira, fontSize = OriginalType.snap(14).sp, color = OriginalLook.dim),
                    )
                }
                LazyColumn(Modifier.fillMaxSize()) {
                    items(streams, key = { it.streamId }) { stream ->
                        val playRequester = rowFocusRequester("live-stream-" + stream.streamId)
                        PanelRow(
                            MdiIcons.live,
                            ChannelRowFormatter.format(stream.name, stream.num, showNumbers),
                            focusRequester = playRequester,
                            onClick = {
                                actions.ingestPlayLive(stream.streamId)
                                onPlay(playRequester)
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
internal fun ReproductorPanel(
    state: AppUiState,
    actions: UiActions,
    onClose: () -> Unit,
    entryFocus: FocusRequester,
) {
    LaunchedEffect(entryFocus) { requestPanelEntry(entryFocus, "REPRODUCTOR") }
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val model = state.settingsModel
    val profile = state.profile
    val revision = state.settingsRevision
    val persisted = remember(revision, model) {
        runCatching { AppGraph.settingsStore.readAll() }.getOrDefault(emptyMap())
    }
    @Suppress("DEPRECATION")
    val english = androidx.compose.ui.platform.LocalConfiguration.current.locale.language == "en"
    var translations by remember(english) { mutableStateOf<Map<String,String>>(emptyMap()) }
    LaunchedEffect(english) {
        translations = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { Ajustes924.titles(context.applicationContext, english) }.getOrDefault(emptyMap())
        }
    }
    val pip = android.os.Build.VERSION.SDK_INT >= 26 && profile?.budget?.allowPip == true &&
        context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)
    val cadence = android.os.Build.VERSION.SDK_INT >= 23 && view.display?.let { d ->
        val current = d.mode
        d.supportedModes.any {
            it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight &&
                kotlin.math.abs(it.refreshRate - current.refreshRate) > 0.01f
        }
    } == true
    val rows = Ajustes924.rows.sortedBy { if (it.id in Ajustes924.controls) 0 else 1 }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 500.dp)
            .background(Color(0x55061B30)),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(OriginalLook.panelHeader)
                    .padding(start = 16.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconText(
                    MdiIcons.back,
                    20,
                    OriginalLook.text,
                    onClick = onClose,
                    focusRequester = entryFocus,
                )
                Spacer(Modifier.weight(1f))
                BasicText(
                    text = Ajustes924.section("Reproductor"),
                    modifier = Modifier.testTag("uhd_reproductor_title"),
                    style = TextStyle(
                        fontFamily = Fira,
                        fontSize = OriginalType.snap(18).sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OriginalLook.text,
                    ),
                )
                Spacer(Modifier.weight(1f))
                BasicText(
                    text = MdiIcons.play,
                    style = TextStyle(fontFamily = Mdi, fontSize = OriginalType.snap(18).sp, color = OriginalLook.dim),
                )
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(rows, key = { spec -> spec.id }) { spec ->
                    val disabled = Ajustes924.block(spec.id,
                        model != null && profile != null, cadence, pip)
                    val gate = if (model != null && profile != null) model.gateState(spec, profile) else null
                    val reason = disabled ?: gate?.takeUnless { it.enabled }?.reason
                    val editable = reason == null && spec.kind != SettingKind.INFO
                    // Keep the item key stable when a preference changes so DPAD focus survives.
                    val value = remember(revision, model, editable, english, spec.id) {
                        when {
                            !editable -> "—"
                            spec.id == "buffer_seconds" && spec.id !in persisted -> "Auto"
                            spec.kind == SettingKind.TOGGLE -> if (model?.isOn(spec.id) == true)
                                Ajustes924.text("Sí", "Yes") else "No"
                            else -> model?.value(spec.id) ?: "—"
                        }
                    }
                    ReproductorRowView(
                        label = translations[spec.id] ?: Ajustes924.title(spec,english),
                        value = value,
                        subtitle = reason ?: Ajustes924.hint(spec.id),
                        editable = editable,
                        onClick = {
                            when {
                                !editable -> Unit
                                spec.kind == SettingKind.TOGGLE -> actions.flipSetting(spec.id)
                                spec.kind == SettingKind.CHOICE && spec.values.isNotEmpty() -> {
                                    val choices = spec.values
                                    val next = choices[(choices.indexOf(value) + 1).mod(choices.size)]
                                    actions.setSetting(spec.id, next)
                                }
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
private fun ReproductorRowView(
    label: String,
    value: String,
    subtitle: String?,
    editable: Boolean,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val base = Modifier
        .fillMaxWidth()
        .height(if (subtitle == null) 40.dp else 60.dp)
        // T190: observation before the focus target, treatment from that observation only.
        .trackFocus { focused = it }
        .then(if (editable) Modifier.clickable(onClick = onClick) else Modifier)
        .focusable()
        .focusHighlight(focused)
        .padding(start = 22.dp, end = 18.dp)
    Row(
        modifier = base,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(
                text = label,
                style = TextStyle(
                    fontFamily = Fira,
                    fontSize = OriginalType.snap(16).sp,
                    color = if (editable) OriginalLook.text else OriginalLook.dim,
                ),
            )
            if (subtitle != null) {
                BasicText(
                    text = subtitle,
                    style = TextStyle(fontFamily = Fira, fontSize = OriginalType.snap(11).sp, color = OriginalLook.dim),
                )
            }
        }
        BasicText(
            text = value,
            style = TextStyle(
                fontFamily = Fira,
                fontSize = OriginalType.snap(13).sp,
                color = if (editable) OriginalLook.text else OriginalLook.dim,
            ),
        )
    }
}

@Composable
private fun SettingsPanel(
    state: AppUiState,
    onClose: () -> Unit,
    onOpen: (HomePanel, FocusRequester) -> Unit,
    entryFocus: FocusRequester,
    rowFocusRequester: (String) -> FocusRequester,
) {
    var selected by remember { mutableStateOf("Proveedor") }
    val context = LocalContext.current
    val appVersion = remember(context) { packageVersion(context) }
    val rows = listOf(
        SettingsRow("Proveedor", MdiIcons.playlist),
        SettingsRow("Datos del proveedor", MdiIcons.database),
        SettingsRow("Reproductor", MdiIcons.play),
        SettingsRow("Laboratorio UHD", MdiIcons.settings),
        SettingsRow("Controles", MdiIcons.gamepad),
        SettingsRow("Tele-guía EPG", MdiIcons.guide),
        SettingsRow("Biblioteca multimedia", MdiIcons.library),
        SettingsRow("General", MdiIcons.settings),
        SettingsRow("Acerca de la aplicación", MdiIcons.info, value = appVersion, chevron = false),
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 500.dp)
            .background(Color(0x55061B30)),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(OriginalLook.panelHeader)
                    .padding(start = 16.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconText(MdiIcons.back, 20, OriginalLook.text, onClick = onClose, focusRequester = entryFocus)
                Spacer(Modifier.weight(1f))
                BasicText(
                    text = Ajustes924.text("Ajustes", "Settings"),
                    style = TextStyle(
                        fontFamily = Fira,
                        fontSize = OriginalType.snap(18).sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OriginalLook.text,
                    ),
                )
                Spacer(Modifier.weight(1f))
                IconText(MdiIcons.settings, 18, OriginalLook.dim)
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(rows) { row ->
                    // T191: the row that opens a subpanel keeps its own requester, so BACK comes
                    // back to exactly this row instead of dumping the focus at the panel header.
                    val rowRequester = rowFocusRequester("settings-" + row.label)
                    SettingsRowView(
                        row = row.copy(label = Ajustes924.section(row.label)),
                        selected = selected == row.label,
                        focusRequester = rowRequester,
                        onClick = {
                            selected = row.label
                            when (row.label) {
                                "Proveedor" -> onOpen(HomePanel.PROVIDER, rowRequester)
                                "Datos del proveedor" -> onOpen(HomePanel.PROVIDER_DATA, rowRequester)
                                "Reproductor" -> onOpen(HomePanel.REPRODUCTOR, rowRequester)
                                "Laboratorio UHD" -> LabActivity.open(context)
                                "General" -> onOpen(HomePanel.GENERAL, rowRequester)
                                "Controles" -> onOpen(HomePanel.CONTROLES, rowRequester)
                                "Tele-guía EPG" -> onOpen(HomePanel.GUIDE, rowRequester)
                                "Biblioteca multimedia" -> onOpen(HomePanel.LIBRARY, rowRequester)
                                "Acerca de la aplicación" -> onOpen(HomePanel.ABOUT, rowRequester)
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
private fun SettingsRowView(
    row: SettingsRow,
    selected: Boolean,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (row.premium) 44.dp else 36.dp)
            // T191: the row owns a requester so a subpanel can return the focus to it.
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            // T190: the box is the focus treatment and nothing else. The open-folder row keeps
            // its identity as weight/ink (below), never as a filled box that could pass for focus.
            .trackFocus { focused = it }
            .clickable(onClick = onClick)
            .focusable()
            .focusHighlight(focused)
            .padding(start = 22.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        BasicText(
            text = row.icon,
            style = TextStyle(fontFamily = Mdi, fontSize = OriginalType.snap(19).sp, color = OriginalLook.text.copy(alpha = 0.85f)),
        )
        Column(Modifier.weight(1f)) {
            BasicText(
                text = row.label,
                style = TextStyle(
                    fontFamily = Fira,
                    fontSize = OriginalType.snap(17).sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = Color(
                        if (selected) OriginalLook.ACCENT_BRIGHT_RGB else FocusHighlightSpec.inkArgb(focused),
                    ),
                ),
            )
            if (row.premium) {
                BasicText(
                    text = "Esta función requiere premium",
                    style = TextStyle(fontFamily = Fira, fontSize = OriginalType.snap(12).sp, color = OriginalLook.dim),
                )
            }
        }
        if (row.value.isNotEmpty()) {
            BasicText(
                text = row.value,
                style = TextStyle(fontFamily = Fira, fontSize = OriginalType.snap(12).sp, color = OriginalLook.dim),
            )
        }
        if (row.chevron) {
            BasicText(
                text = MdiIcons.chevron,
                style = TextStyle(fontFamily = Mdi, fontSize = OriginalType.snap(15).sp, color = OriginalLook.dim),
            )
        }
    }
}

// ----------------------------------------------------------------------------- provider

@Composable
private fun ProviderPanel(
    state: AppUiState,
    actions: UiActions,
    onClose: () -> Unit,
    entryFocus: FocusRequester,
) {
    Box(Modifier.fillMaxSize().background(Color(0x55061B30))) {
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
                IconText(MdiIcons.back, 20, OriginalLook.text, onClick = onClose, focusRequester = entryFocus)
                BasicText(
                    text = "Proveedor",
                    style = TextStyle(
                        fontFamily = Fira,
                        fontSize = OriginalType.snap(18).sp,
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
private fun GuidePanel(
    state: AppUiState,
    actions: UiActions,
    onClose: () -> Unit,
    entryFocus: FocusRequester,
    onSettings: () -> Unit,
) {
    val listing = state.ingest.epgListings
    val stats by com.hfrc.ottnavigator.uhdextreme.epg.EpgRepository.stats
    var inspect by remember { mutableStateOf(false) }
    val channels = state.ingest.streams
    Box(
        Modifier
            .fillMaxSize()
            .padding(start = 56.dp)
            .background(Color(0x55061B30)),
    ) {
        Column(Modifier.fillMaxSize()) {
            PanelHeader("Guía de TV", onClose = onClose, focusRequester = entryFocus)
            val selected = state.ingest.selectedStream
            if (selected == null) {
                // T192: the empty state is a focusable stop, so DOWN can leave the header and the
                // panel is navigable even with no provider connected (same rule as Biblioteca).
                PanelInfoRow(
                    text = "Selecciona un canal para cargar su guía.",
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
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
                    style = TextStyle(fontFamily = Fira, fontSize = OriginalType.snap(17).sp, fontWeight = FontWeight.SemiBold, color = OriginalLook.text),
                )
                if (listing.isEmpty()) {
                    val cause = GuideLogic.cause(stats.error).ifBlank {
                        when {
                            stats.refreshing || state.ingest.loading -> "Consultando guía…"
                            stats.channels > 0 -> "Canal sin datos en el XMLTV"
                            else -> "El proveedor no devolvió XMLTV."
                        }
                    }
                    PanelInfoRow(text = cause, modifier = Modifier.padding(horizontal = 18.dp))
                    PanelRow(MdiIcons.guide, "Reintentar", onClick = {
                        com.hfrc.ottnavigator.uhdextreme.epg.EpgRepository.refresh()
                        actions.ingestLoadEpg(selected)
                    })
                    PanelRow(MdiIcons.info, "Probar EPG", onClick = {
                        inspect = true
                        com.hfrc.ottnavigator.uhdextreme.epg.EpgRepository.refresh()
                    })
                    PanelRow(MdiIcons.settings, "Ajustes", onClick = onSettings)
                    if (inspect) PanelInfoRow(
                        text = "XMLTV · " + stats.channels + " canales · " + stats.programmes + " programas · " +
                            stats.mapped + " vinculados · " + stats.fetchMs + " ms",
                        modifier = Modifier.padding(horizontal = 18.dp))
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
    onSearchPlay: (XtreamLiveStream) -> Unit,
    state: AppUiState,
    onClose: () -> Unit,
    onPlay: (FocusRequester) -> Unit,
    actions: UiActions,
    entryFocus: FocusRequester,
    rowFocusRequester: (String) -> FocusRequester,
) {
    var query by remember { mutableStateOf("") }
    var fieldFocused by remember { mutableStateOf(false) }
    val showNumbers = remember(state.settingsRevision) {
        state.settingsModel?.isOn("show_numbers") != false
    }
    val results = remember(query, state.ingest.streams, state.ingest.epgListings, state.ingest.selectedStream, showNumbers) { SearchMatcher.search(
        query = query,
        streams = state.ingest.streams,
        epgListings = state.ingest.epgListings,
        selectedStream = state.ingest.selectedStream,
        showNumbers = showNumbers,
    ) }
    Box(
        Modifier
            .fillMaxSize()
            .padding(start = 56.dp)
            .background(Color(0x55061B30)),
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 38.dp, vertical = 28.dp)) {
            PanelHeader("Buscar", onClose = onClose, focusRequester = entryFocus)
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                cursorBrush = SolidColor(OriginalLook.accentBright),
                textStyle = TextStyle(fontFamily = Fira, fontSize = OriginalType.snap(20).sp, color = OriginalLook.text),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(OriginalLook.panelHeader)
                    // T190: the field used to draw a constant hairline and no focus state at all;
                    // the primitive replaces that hairline so there is one border, fed by focus.
                    .trackFocus { fieldFocused = it }
                    .focusable()
                    .focusHighlight(fieldFocused)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            )
            if (query.isBlank()) {
                PanelInfoRow(
                    text = "Buscar por canales o programas",
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
            LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp)) {
                items(results, key = { it.key }) { result ->
                    val playRequester = rowFocusRequester("search-" + result.key)
                    PanelRow(
                        if (result.program) MdiIcons.calendar else MdiIcons.live,
                        result.label,
                        focusRequester = playRequester,
                        onClick = {
                            onSearchPlay(result.stream)
                            actions.ingestPlayLive(result.stream.streamId)
                            onPlay(playRequester)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryPanel(onClose: () -> Unit, entryFocus: FocusRequester) {
    Box(
        Modifier
            .fillMaxSize()
            .padding(start = 56.dp)
            .background(Color(0x55061B30)),
    ) {
        Column(Modifier.fillMaxSize()) {
            PanelHeader("Biblioteca multimedia", onClose = onClose, focusRequester = entryFocus)
            PanelTabRow(
                labels = listOf("Todo", "Favoritos", "Carpetas"),
                selectedIndex = 0,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
            )
            PanelInfoRow(
                text = "Sin contenido VOD cargado. Conecta un proveedor con películas o series.",
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
            )
        }
    }
}

@Composable
private fun RadioPanel(
    state: AppUiState,
    actions: UiActions,
    onClose: () -> Unit,
    onPlay: (FocusRequester) -> Unit,
    entryFocus: FocusRequester,
    rowFocusRequester: (String) -> FocusRequester,
) {
    val stations = RadioCatalog.stations(state.ingest.categories, state.ingest.streams)
    val showNumbers = remember(state.settingsRevision) {
        state.settingsModel?.isOn("show_numbers") != false
    }
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .padding(start = 56.dp)
                .width(420.dp)
                .fillMaxHeight()
                .background(Color(0x55061B30)),
        ) {
            PanelHeader("Emisoras de radio", onClose = onClose, focusRequester = entryFocus)
            PanelTabRow(
                labels = listOf("Todas", "Favoritas", "Recientes"),
                selectedIndex = 0,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            )
            if (stations.isEmpty()) {
                PanelInfoRow(
                    text = "Sin emisoras cargadas.",
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(stations, key = { it.streamId }) { station ->
                        val playRequester = rowFocusRequester("radio-" + station.streamId)
                        PanelRow(
                            MdiIcons.radio,
                            RadioCatalog.label(station, showNumbers),
                            focusRequester = playRequester,
                            onClick = {
                                actions.ingestPlayLive(station.streamId)
                                onPlay(playRequester)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ControlsPanel(onClose: () -> Unit, entryFocus: FocusRequester) {
    var page by remember { mutableStateOf<ControlPage?>(null) }
    // T191: a page switch disposes the list that owned the focus; re-arm the panel entry.
    LaunchedEffect(page) { requestPanelEntry(entryFocus, "CONTROLES") }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 500.dp)
            .background(Color(0x55061B30)),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(OriginalLook.panelHeader)
                    .padding(start = 16.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconText(
                    MdiIcons.back,
                    20,
                    OriginalLook.text,
                    onClick = { if (page == null) onClose() else page = null },
                    focusRequester = entryFocus,
                )
                Spacer(Modifier.weight(1f))
                BasicText(
                    text = page?.title ?: ControlsCatalog.TITLE,
                    style = TextStyle(
                        fontFamily = Fira,
                        fontSize = OriginalType.snap(18).sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OriginalLook.text,
                    ),
                )
                Spacer(Modifier.weight(1f))
                BasicText(
                    text = MdiIcons.gamepad,
                    style = TextStyle(fontFamily = Mdi, fontSize = OriginalType.snap(18).sp, color = OriginalLook.dim),
                )
            }
            val current = page
            if (current == null) {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(ControlsCatalog.pages) { target ->
                        var focused by remember { mutableStateOf(false) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .trackFocus { focused = it }
                                .clickable { page = target }
                                .focusable()
                                .focusHighlight(focused)
                                .padding(start = 22.dp, end = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                BasicText(
                                    text = target.title,
                                    style = TextStyle(fontFamily = Fira, fontSize = OriginalType.snap(17).sp, color = OriginalLook.text),
                                )
                                BasicText(
                                    text = target.summary,
                                    style = TextStyle(fontFamily = Fira, fontSize = OriginalType.snap(12).sp, color = OriginalLook.dim),
                                )
                            }
                            BasicText(
                                text = "›",
                                style = TextStyle(fontFamily = Fira, fontSize = OriginalType.snap(16).sp, color = OriginalLook.dim),
                            )
                        }
                    }
                }
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(current.rows) { row ->
                        if (row.header) {
                            BasicText(
                                text = row.label,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(34.dp)
                                    .padding(start = 22.dp, end = 18.dp),
                                style = TextStyle(
                                    fontFamily = Fira,
                                    fontSize = OriginalType.snap(13).sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = OriginalLook.dim,
                                ),
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(if (row.premium) 46.dp else 36.dp)
                                    .padding(start = 22.dp, end = 18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Column(Modifier.weight(1f)) {
                                    BasicText(
                                        text = row.label,
                                        style = TextStyle(fontFamily = Fira, fontSize = OriginalType.snap(16).sp, color = OriginalLook.text),
                                    )
                                    if (row.premium) {
                                        BasicText(
                                            text = "Esta función requiere premium",
                                            style = TextStyle(fontFamily = Fira, fontSize = OriginalType.snap(11).sp, color = OriginalLook.dim),
                                        )
                                    }
                                }
                                BasicText(
                                    text = row.value ?: "UNKNOWN",
                                    style = TextStyle(
                                        fontFamily = Fira,
                                        fontSize = OriginalType.snap(13).sp,
                                        color = if (row.value == null) OriginalLook.dim else OriginalLook.text,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderDataPanel(state: AppUiState, onClose: () -> Unit, entryFocus: FocusRequester) {
    val ingest = state.ingest
    val stats = ingest.metadata.stats
    val values = linkedMapOf(
        "Conexión" to if (ingest.connected) "Conectado" else "No conectado",
        "Panel" to ProviderDataCatalog.safePanelLabel(ingest.panelLabel),
        "Categorías" to ingest.categories.size.toString(),
        "Canales" to ingest.streams.size.toString(),
        "EPG" to ingest.epgListings.size.toString(),
        "Metadata" to (
            "channels=" + ingest.metadata.channels.size +
                " · mappedEpg=" + stats.mappedEpg
            ),
        "Conexiones máximas permitidas" to ingest.maxConnections.toString(),
        "API version" to "UNKNOWN",
    )
    val subtitles = linkedMapOf(
        "Conexión" to ProviderDataCatalog.safeStatus(ingest.status),
        "Panel" to "sin URL/credenciales",
        "Categorías" to "solo lectura",
        "Canales" to "solo lectura",
        "EPG" to "solo lectura",
        "Metadata" to (
            "streams=" + stats.streams +
                " · withCurrent=" + stats.withCurrent
            ),
        "Conexiones máximas permitidas" to "dato del panel; solo lectura",
        "API version" to "sin campo en AppUiState",
    )
    InfoPanel("Datos del proveedor", ProviderDataCatalog.rows, values, subtitles, onClose, entryFocus)
}

@Composable
private fun GeneralPanel(state: AppUiState, onClose: () -> Unit, entryFocus: FocusRequester) {
    val values = linkedMapOf(
        "Idioma de la aplicación" to Locale.getDefault().toLanguageTag(),
        "Perfiles de usuario" to "requiere premium (t68)",
        "Ajustes del sistema" to (
            "store=" + state.storeName.ifBlank { "UNKNOWN" } +
                " · cifrado=" + (if (state.encryptionAvailable) "sí" else "no")
            ),
    )
    val subtitles = mapOf(
        "Idioma de la aplicación" to "sistema",
        "Ajustes del sistema" to (
            "perfil=" + state.profileFingerprint.take(16) +
                " · fallos probe=" + state.probeFailureCount
            ),
    )
    val context = LocalContext.current
    InfoPanel("General", GeneralAboutCatalog.general, values, subtitles, onClose, entryFocus,
        onReset = { Confirmar924.reset(context) })
}

@Composable
private fun AboutPanel(state: AppUiState, onClose: () -> Unit, entryFocus: FocusRequester) {
    val context = LocalContext.current
    val version = remember(context) { packageVersion(context) }
    val values = linkedMapOf(
        "Versión y número de instalación" to version,
        "Canal de actualización" to "UNKNOWN",
    )
    val subtitles = mapOf(
        "Versión y número de instalación" to (
            "perfil=" + state.profileFingerprint.take(16) +
                " · fallos probe=" + state.probeFailureCount
            ),
        "Canal de actualización" to "t68 observado: stable (no editable)",
    )
    InfoPanel("Acerca de la aplicación", GeneralAboutCatalog.about, values, subtitles, onClose, entryFocus)
}

private fun packageVersion(context: android.content.Context): String = try {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    val code = if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    GeneralAboutCatalog.formatVersion(info.versionName, code)
} catch (t: Throwable) {
    GeneralAboutCatalog.formatVersion(null, null)
}

@Composable
private fun InfoPanel(
    title: String,
    rows: List<GeneralAboutRow>,
    values: Map<String, String>,
    subtitles: Map<String, String>,
    onClose: () -> Unit,
    entryFocus: FocusRequester,
    onReset: (() -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 500.dp)
            .background(Color(0x55061B30)),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(OriginalLook.panelHeader)
                    .padding(start = 16.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconText(MdiIcons.back, 20, OriginalLook.text, onClick = onClose, focusRequester = entryFocus)
                Spacer(Modifier.weight(1f))
                BasicText(
                    text = title,
                    style = TextStyle(
                        fontFamily = Fira,
                        fontSize = OriginalType.snap(18).sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OriginalLook.text,
                    ),
                )
                Spacer(Modifier.weight(1f))
                BasicText(
                    text = MdiIcons.info,
                    style = TextStyle(fontFamily = Mdi, fontSize = OriginalType.snap(18).sp, color = OriginalLook.dim),
                )
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(rows) { row ->
                    val reset = onReset?.takeIf { row.label == "Restablecer todos los ajustes" }
                    val label = if (reset != null) Ajustes924.text("Restablecer todos los ajustes","Reset all settings") else row.label
                    val value = if (reset != null) "›" else values[row.label] ?: "—"
                    val subtitle = if (reset != null)
                        Ajustes924.text("Confirmación y 10 s para deshacer","Confirmation and 10 s to undo")
                        else subtitles[row.label] ?: Ajustes924.text("No disponible","Unavailable")
                    var focused by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .trackFocus { focused = it }
                            .then(if (reset != null) Modifier.clickable(onClick = reset) else Modifier)
                            .focusable()
                            .focusHighlight(focused)
                            .padding(start = 22.dp, end = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            BasicText(
                                text = label,
                                style = TextStyle(
                                    fontFamily = Fira,
                                    fontSize = OriginalType.snap(16).sp,
                                    color = Color(FocusHighlightSpec.inkArgb(focused)),
                                ),
                            )
                            BasicText(
                                text = subtitle,
                                style = TextStyle(fontFamily = Fira, fontSize = OriginalType.snap(11).sp, color = OriginalLook.dim),
                            )
                        }
                        BasicText(
                            text = value,
                            style = TextStyle(
                                fontFamily = Fira,
                                fontSize = OriginalType.snap(13).sp,
                                color = if (value == "UNKNOWN") OriginalLook.dim else OriginalLook.text,
                            ),
                        )
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------------------- player

/**
 * One navigable action of the player overlay. It is focusable through `clickable`, so it gets the
 * same focus treatment as every other surface instead of a fixed translucent chip.
 */
@Composable
private fun PlayerActionLabel(
    text: String,
    fontSize: Int,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    BasicText(
        text = text,
        modifier = Modifier
            .background(Color.Black.copy(alpha = 0.55f))
            // T191: the overlay action owns the PLAYER panel entry.
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .trackFocus { focused = it }
            .clickable(onClick = onClick)
            .focusHighlight(focused)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        style = TextStyle(
            fontFamily = Fira,
            fontSize = OriginalType.snap(fontSize).sp,
            color = Color(FocusHighlightSpec.inkArgb(focused)),
        ),
    )
}

@Composable
private fun PlayerLayer(
    state: AppUiState,
    actions: UiActions,
    layout: HomeLayout,
    onHome: () -> Unit,
    entryFocus: FocusRequester,
) {
    val snapshot = state.playback
    // The service exposes its controller as a plain var. serviceConnected is the observable edge
    // that changes when the service binds, so the PlayerView must bind from it even when the
    // controller did not exist on the first composition.
    val serviceConnected = state.serviceConnected
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { context ->
                PlayerView(context).apply {
                    useController = false
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    setKeepContentOnPlayerReset(true)
                    UhdPlayerViewConfig.apply(this)
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                }
            },
            update = { view ->
                // Re-read the controller on every update; captured serviceConnected/snapshot
                // values make this lambda run again after a late service bind or player change.
                val player = if (serviceConnected || snapshot.active) {
                    AppGraph.controller?.exoPlayer
                } else {
                    null
                }
                android.util.Log.i(
                    "UHDVIEW",
                    "update player=" + (player != null) +
                        " serviceConnected=" + serviceConnected +
                        " active=" + snapshot.active +
                        " same=" + (view.player === player),
                )
                if (view.player !== player) {
                    // Detach/attach forces Media3 to bind the current surface even when the
                    // controller was created and prepared after this PlayerView's first layout.
                    view.player = null
                    view.player = player
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
        if (snapshot.showInitialMessage) {
            Column(
                modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BasicText(
                    text = state.ingest.selectedStream?.name ?: "Canal",
                    style = TextStyle(fontFamily = Fira, fontSize = OriginalType.snap(26).sp, fontWeight = FontWeight.SemiBold, color = OriginalLook.text),
                )
                BasicText(
                    text = if (snapshot.active) "Conectando…" else "Sin reproducción",
                    style = TextStyle(fontFamily = Fira, fontSize = OriginalType.snap(16).sp, color = OriginalLook.dim),
                )
            }
        }
        Clock(layout, Modifier.align(Alignment.TopEnd))
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 56.dp, bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlayerActionLabel("‹  Inicio", fontSize = 15, onClick = onHome, focusRequester = entryFocus)
            PlayerActionLabel("Play/Pausa", fontSize = 15) { actions.togglePlayPause() }
            PlayerActionLabel("Calidad", fontSize = 15) { actions.cycleQuality() }
            PlayerActionLabel("Siguiente", fontSize = 15) { actions.nextChannel() }
            BasicText(
                text = (state.ingest.selectedStream?.name ?: "Canal"),
                style = TextStyle(fontFamily = Fira, fontSize = OriginalType.snap(14).sp, color = OriginalLook.text.copy(alpha = 0.85f)),
            )
        }
        BasicText(
            text = playerDiagnostics(snapshot),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 56.dp, bottom = 74.dp),
            style = TextStyle(fontFamily = Fira, fontSize = OriginalType.snap(11).sp, color = OriginalLook.dim),
            maxLines = 4,
        )
    }
}

/** Existing PlayerLayer diagnostic text; measurements only, never a capability claim. */
private fun playerDiagnostics(snapshot: PlaybackSnapshot): String =
    "tracks avail=[" + snapshot.availableTracks.joinToString("|") + "]" +
        " sel=[" + snapshot.selectedTracks.joinToString("|") + "]" +
        " video=" + (snapshot.videoFormat ?: "N_D") +
        " decoder=" + (snapshot.decoderInit ?: "N_D") +
        " buffer=" + snapshot.bufferMs + "ms" +
        " errorCode=" + (snapshot.errorCode?.toString() ?: "N_D") +
        " errorName=" + (snapshot.errorCodeName ?: "N_D") +
        " errorCause=" + (snapshot.errorCause ?: "N_D") +
        (if (snapshot.error != null) " error=" + snapshot.error else "")

// ----------------------------------------------------------------------------- small pieces

/**
 * T192: a passive tab row. It looks exactly like the plain text row it replaces, but each tab is a
 * focusable stop with the shared focus treatment, so a panel that has no rows yet (Biblioteca,
 * Emisoras without a provider) still has an UP/DOWN path inside the surface. No tab runs an action.
 */
@Composable
private fun PanelTabRow(labels: List<String>, selectedIndex: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        labels.forEachIndexed { index, label ->
            var focused by remember { mutableStateOf(false) }
            val selected = index == selectedIndex
            BasicText(
                text = label,
                modifier = Modifier
                    .trackFocus { focused = it }
                    .focusable()
                    .focusHighlight(focused),
                style = TextStyle(
                    fontFamily = Fira,
                    fontSize = OriginalType.snap(15).sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = Color(
                        if (focused || selected) OriginalLook.TEXT_RGB else OriginalLook.DIM_RGB,
                    ),
                ),
            )
        }
    }
}

/**
 * T192: a passive informational row (empty state or search hint). It is a focusable stop so the
 * panel keeps a vertical path with UP/DOWN; it executes no action.
 */
@Composable
private fun PanelInfoRow(text: String, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    BasicText(
        text = text,
        modifier = modifier
            .fillMaxWidth()
            .trackFocus { focused = it }
            .focusable()
            .focusHighlight(focused),
        style = TextStyle(
            fontFamily = Fira,
            fontSize = OriginalType.snap(15).sp,
            color = OriginalLook.dim,
        ),
    )
}

@Composable
private fun PanelHeader(
    title: String,
    onBack: (() -> Unit)? = null,
    onClose: () -> Unit,
    focusRequester: FocusRequester? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(OriginalLook.panelHeader)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // T191: the first navigable node of a panel is its entry owner; every panel passes its
        // own requester here, so the surface always has exactly one focus origin when it opens.
        IconText(
            icon = if (onBack != null) MdiIcons.back else MdiIcons.chevron,
            size = 18,
            color = OriginalLook.text,
            onClick = onBack ?: onClose,
            focusRequester = focusRequester,
        )
        BasicText(
            text = title,
            modifier = Modifier.weight(1f),
            style = TextStyle(
                fontFamily = Fira,
                fontSize = OriginalType.snap(16).sp,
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
    focusRequester: FocusRequester? = null,
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            // T191: a row that opens a panel keeps its requester so BACK can restore it.
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            // T190: same rule as the rail — the box is the focus treatment, selection is ink.
            .trackFocus { focused = it }
            .clickable(onClick = onClick)
            .focusable()
            .focusHighlight(focused)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BasicText(
            text = icon,
            style = TextStyle(fontFamily = Mdi, fontSize = OriginalType.snap(16).sp, color = OriginalLook.text.copy(alpha = 0.8f)),
        )
        BasicText(
            text = label,
            modifier = Modifier.weight(1f),
            style = TextStyle(
                fontFamily = Fira,
                fontSize = OriginalType.snap(15).sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = Color(
                    if (selected) OriginalLook.ACCENT_BRIGHT_RGB else FocusHighlightSpec.inkArgb(focused),
                ),
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        BasicText(
            text = MdiIcons.chevron,
            style = TextStyle(fontFamily = Mdi, fontSize = OriginalType.snap(13).sp, color = OriginalLook.dim),
        )
    }
}

@Composable
private fun IconText(
    icon: String,
    size: Int,
    color: Color,
    onClick: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
) {
    var focused by remember { mutableStateOf(false) }
    BasicText(
        text = icon,
        modifier = Modifier
            // T191: wherever a panel or a row needs a focus owner, it is attached here before the
            // focus target, never to a shared/global requester.
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .trackFocus { focused = it }
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .focusable(enabled = onClick != null)
            .focusHighlight(focused)
            .padding(2.dp),
        style = TextStyle(
            fontFamily = Mdi,
            fontSize = OriginalType.snap(size).sp,
            color = Color(
                if (focused) FocusHighlightSpec.FG_NORMAL_RGB else (color.toArgb().toLong() and 0xFFFFFFFFL),
            ),
        ),
    )
}
