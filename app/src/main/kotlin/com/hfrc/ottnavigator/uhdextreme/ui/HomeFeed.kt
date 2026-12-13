package com.hfrc.ottnavigator.uhdextreme.ui

import android.os.SystemClock
import android.view.View
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalView
import com.hfrc.ottnavigator.uhdextreme.ingest.HomeGuide
import com.hfrc.ottnavigator.uhdextreme.ingest.HomeProgramme
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Activity-scoped, in-memory programme window. No account, URLs or guide rows in preferences. */
internal class HomeWindow {
    var entries by mutableStateOf<List<HomeProgramme>>(emptyList(),referentialEqualityPolicy())
    var nextFetchMs = 0L
    var topics: Set<HomeTheme> = emptySet()
}

private val guideAccess = Mutex()
private fun hint(themes: Set<HomeTheme>) = Regex(themes.joinToString("|") {
    when (it) {
        HomeTheme.FOOTBALL -> "f[uú]tbol|football|soccer|champions|liga|premier|ucl|espn|dazn|sports?"
        HomeTheme.SPORTS -> "sports?|deportes?|nba|nfl|tennis|espn|dazn"
        HomeTheme.MOVIES -> "cine|films?|movies?|pel[ií]culas?"
        HomeTheme.SERIES -> "series|novelas?"
        HomeTheme.NEWS -> "news|noticias|informativos|cnn"
        HomeTheme.KIDS -> "kids|infantil|junior|cartoon"
        HomeTheme.CULTURE -> "documental|cultur|history|discovery"
        HomeTheme.MUSIC -> "m[uú]sica?|mtv|concierto"
    }
},RegexOption.IGNORE_CASE)

@Composable
internal fun homeEvents(tv: CrystalState, state: AppUiState): List<HomeEvent> {
    val input = state.ingest
    if (!input.connected || input.streams.isEmpty() || input.status == "preview") return emptyList()
    val prefs = tv.preferences
    val view = LocalView.current
    var foreground by remember(view) { mutableStateOf(view.hasWindowFocus()) }
    DisposableEffect(view) {
        val observer = view.viewTreeObserver
        val listener = android.view.ViewTreeObserver.OnWindowFocusChangeListener { foreground = it }
        observer.addOnWindowFocusChangeListener(listener)
        onDispose { if (observer.isAlive) observer.removeOnWindowFocusChangeListener(listener) }
    }
    // The ingestion controller gives each login a new list. Identity avoids comparing 26k rows.
    val window = tv.homeWindowFor(input.streams)
    val idle = !state.playback.active && foreground && view.visibility == View.VISIBLE
    var local by remember(window) { mutableStateOf<List<HomeProgramme>>(emptyList()) }
    LaunchedEffect(window,input.metadata,input.epgListings,input.selectedStream) {
        local = withContext(Dispatchers.Default) { HomeGuide.cached(input,System.currentTimeMillis()/1000) }
    }
    LaunchedEffect(window,idle,prefs.themes) {
        if (!idle) return@LaunchedEffect
        delay(1200) // No competing work while entering Directo or changing preferences.
        while (isActive) {
            val now = SystemClock.elapsedRealtime()
            if (window.topics != prefs.themes || now >= window.nextFetchMs) {
                val job = coroutineContext.job
                val fresh = guideAccess.withLock {
                    withContext(Dispatchers.IO) {
                        HomeGuide.refresh(input, System.currentTimeMillis()/1000, {
                            job.isActive && !state.playback.active && state.ingest.streams === input.streams
                        },hint(prefs.themes))
                    }
                }
                ensureActive()
                if (state.ingest.streams !== input.streams || state.playback.active) return@LaunchedEffect
                if (fresh.isNotEmpty()) window.entries = fresh
                window.topics = prefs.themes
                // Keep a working snapshot on errors. Short guides need renewal at their last event.
                val until = (fresh.maxOfOrNull { it.end } ?: 0) - System.currentTimeMillis()/1000
                window.nextFetchMs = SystemClock.elapsedRealtime() + when {
                    fresh.isEmpty() -> 300_000L
                    else -> until.coerceIn(60L,7200L)*1000
                }
            }
            delay((window.nextFetchMs-SystemClock.elapsedRealtime()).coerceIn(1000L,7200_000L))
        }
    }
    var cards by remember(window,prefs) { mutableStateOf<List<HomeEvent>>(emptyList()) }
    val remote = window.entries
    LaunchedEffect(window,prefs,local,remote,foreground) {
        if (!foreground) return@LaunchedEffect
        val programmes = withContext(Dispatchers.Default) { (local+remote).distinctBy { it.streamId to it.start } }
        while (isActive) {
            val now = System.currentTimeMillis()/1000
            val (events,changeAt) = withContext(Dispatchers.Default) {
                val events = HomeEvents.select(programmes,input.streams,prefs.themes,prefs.quality,now)
                val bound = programmes.fold(now+300) { time, p ->
                    if (p.start > now) minOf(time,p.start) else if (p.end > now) minOf(time,p.end) else time
                }
                events to bound
            }
            cards = events
            delay(((changeAt-now)*1000L).coerceIn(1000L,300_000L))
        }
    }
    return cards
}
