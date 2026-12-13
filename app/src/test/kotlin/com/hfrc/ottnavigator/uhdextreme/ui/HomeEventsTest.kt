package com.hfrc.ottnavigator.uhdextreme.ui

import com.hfrc.ottnavigator.uhdextreme.ingest.HomeProgramme
import com.hfrc.ottnavigator.uhdextreme.net.XtreamLiveStream
import org.junit.Assert.*
import org.junit.Test

class HomeEventsTest {
    private val now = 1_797_168_000L
    private val all = HomeTheme.values().toSet()
    private fun channel(id: Int, name: String = "Canal $id") =
        XtreamLiveStream(id, name, "live", id, "", "", "", "1", "", 0, "", 0)
    private fun game(id: Int) = HomeProgramme(id, "Cali vs. América", now, now + 7200, category = "Fútbol")
    private fun select(rows: List<HomeProgramme>, streams: List<XtreamLiveStream>,
                       themes: Set<HomeTheme> = all, q: HomeQuality = HomeQuality.AUTO) =
        HomeEvents.select(rows, streams, themes, q, now)

    @Test fun onlyCurrentMappedProgrammesWithSaneEpochSeconds() {
        val current = game(1)
        val invalid = listOf(current.copy(start = now + 1), current.copy(start = now - 30, end = now),
            current.copy(start = 0), current.copy(end = now + 86_401),
            current.copy(end = now - 1), current.copy(title = "  "), game(2))
        assertTrue(select(invalid, listOf(channel(1))).isEmpty())
        assertEquals(now, select(listOf(current), listOf(channel(1))).single().start)
        assertTrue(select(listOf(current), listOf(channel(1)), emptySet()).isEmpty())
        assertTrue(select(emptyList(), listOf(channel(1, "UCL Fútbol 4K"))).isEmpty())
    }

    @Test fun adultAndRadioNeverEnterHome() {
        val channels = listOf(channel(1).copy(isAdult = 1), channel(2).copy(streamType = "RADIO"))
        assertTrue(select(listOf(game(1), game(2)), channels).isEmpty())
    }

    @Test fun preferredVariantFirstWithDeterministicFallbackAndNoDuplicateIds() {
        val channels = listOf(channel(1, "UCL HD"), channel(2, "UCL 4K"), channel(3, "UCL Full HD"), channel(4))
        val rows = (1..4).map(::game) + game(3)
        fun ids(q: HomeQuality) = select(rows, channels, q = q).single().sources.map { it.streamId }
        assertEquals(listOf(2, 3, 1, 4), ids(HomeQuality.AUTO))
        assertEquals(listOf(2, 3, 1, 4), ids(HomeQuality.UHD))
        assertEquals(listOf(3, 2, 1, 4), ids(HomeQuality.FHD))
        assertEquals(listOf(1, 2, 3, 4), ids(HomeQuality.HD))
        assertEquals(3, select(rows, channels.filter { it.streamId != 2 }, q = HomeQuality.UHD)
            .single().sources.first().streamId)
    }

    @Test fun recognisesRealTokensOnlyAndDoesNotInferFromDescriptionOrPlaylistUrl() {
        fun label(name: String) = HomeEvents.qualityLabel(channel(1, name))
        assertEquals(HomeQuality.UHD.label, label("CO | Deportes 2160p50"))
        assertEquals(HomeQuality.FHD.label, label("Películas 1920x1080"))
        assertEquals(HomeQuality.HD.label, label("Noticias HD"))
        assertEquals("SD", label("Canal 480p"))
        assertEquals("Sin dato", label("SHD 24K"))
        assertEquals("Sin dato", HomeEvents.qualityLabel(channel(1).copy(directSource = "4K")))
    }

    @Test fun orderedTeamsAndBadgesSurviveMergingSimulcasts() {
        val rows = listOf(game(1), game(2).copy(title = "Cali VS America",
            artwork = "match", homeTeam = "Cali", awayTeam = "América", homeBadge = "a", awayBadge = "b"))
        val x = select(rows, listOf(channel(1),channel(2))).single()
        assertEquals("Cali", x.homeTeam)
        assertEquals("América", x.awayTeam)
        assertEquals("a", x.homeBadge)
        assertEquals("b", x.awayBadge)
        assertEquals("match", x.artwork)
        assertFalse(x.toString().contains("match"))
    }

    @Test fun separateSportsDatesSidesAndDistinctTeamNames() {
        val rows = listOf(game(1), game(2).copy(category = "Baloncesto"),
            game(3).copy(category = "Tenis"), game(4).copy(start = now - 1),
            game(5).copy(title = "América vs. Cali"), game(6).copy(title = "Cali vs. América Femenino"))
        val events = select(rows, (1..6).map { channel(it) })
        assertEquals(6, events.map { it.key }.distinct().size)
        assertEquals(2, events.count { it.theme == HomeTheme.SPORTS })
    }

    @Test fun unknownMatchupsDoNotInventFootballOrMergeLocalShows() {
        val rows = listOf(game(1).copy(category = "Fútbol americano"),
            game(2).copy(category = "", title = "Ciencia vs ficción"),
            game(3).copy(category = "Noticias", title = "Mediodía"),
            game(4).copy(category = "Noticias", title = "Mediodía"))
        val events = select(rows, (1..4).map { channel(it) })
        assertEquals(3, events.size)
        assertTrue(events.none { it.theme == HomeTheme.FOOTBALL })
        assertEquals(2, events.count { it.theme == HomeTheme.NEWS })
    }

    @Test fun allThemesAndChannelFallback() {
        val cues = listOf("UEFA", "NBA", "Película", "Temporada 1", "Noticias", "Niños", "Documental", "Música")
        val rows = cues.indices.map { game(it + 1).copy(category = "", title = "Hoy") }
        val streams = cues.mapIndexed { i, cue -> channel(i + 1, cue) }
        assertEquals(all, select(rows, streams).map { it.theme }.toSet())
        val onlyNews = select(rows, streams, setOf(HomeTheme.NEWS)).single()
        assertEquals(5, onlyNews.sources.first().streamId)
        assertNull(onlyNews.homeTeam)
    }

    @Test fun lateChannelInLargeDirectoryIsReachable() {
        val streams = (1..26568).map { channel(it) }
        assertEquals(26568, select(listOf(game(26568)), streams).single().sources.single().streamId)
    }
}
