package com.hfrc.ottnavigator.uhdextreme.ui

import com.hfrc.ottnavigator.uhdextreme.ingest.HomeProgramme
import com.hfrc.ottnavigator.uhdextreme.net.XtreamLiveStream
import java.text.Normalizer
import java.util.Locale

internal enum class HomeTheme(val label: String) {
    FOOTBALL("Fútbol"), SPORTS("Otros deportes"), MOVIES("Películas"), SERIES("Series"),
    NEWS("Noticias"), KIDS("Infantil"), CULTURE("Cultura"), MUSIC("Música")
}

internal enum class HomeQuality(val label: String) {
    AUTO("Automática"), UHD("4K UHD"), FHD("Full HD"), HD("HD")
}

internal data class HomeEvent(
    val key: String,
    val theme: HomeTheme,
    val title: String,
    val start: Long,
    val end: Long,
    val artwork: String?,
    val homeTeam: String?,
    val awayTeam: String?,
    val homeBadge: String?,
    val awayBadge: String?,
    val sources: List<XtreamLiveStream>,
) {
    override fun toString() = "HomeEvent(theme=$theme,start=$start,end=$end)"
}

/** Local matching of current guide entries. No network, player or URL inspection. */
internal object HomeEvents {
    private val accents = Regex("\\p{M}+")
    private val spaces = Regex("\\s+")
    private fun plain(value: String) =
        spaces.replace(accents.replace(Normalizer.normalize(value, Normalizer.Form.NFD), "")
            .lowercase(Locale.ROOT), " ").trim()

    private fun terms(words: String) = Regex("(?<![\\p{L}\\d])(?:$words)(?![\\p{L}\\d])")
    private val football = terms("futbol|futebol|soccer|football|calcio|ucl|uefa|fifa|conmebol|champions league|premier league|liga betplay|la ?liga|bundesliga|serie a|libertadores|sudamericana|copa del rey|liga mx|liga de campeones")
    private val sports = terms("sports?|deportes?|deportivo|espn|dazn|eurosport|olimpicos|olympics")
    private val otherSport = terms("nfl|american football|futbol americano|rugby|nba|wnba|baloncesto|basketball|tenis|tennis|beisbol|baseball|mlb|f1|formula 1|moto ?gp|golf|boxeo|boxing|ufc|cricket|hockey|ciclismo|cycling|voleibol|volleyball")
    private val genres = listOf(
        HomeTheme.KIDS to terms("infantil(?:es)?|ninos|kids|children|cartoons?|disney junior|nickelodeon|dibujos animados"),
        HomeTheme.NEWS to terms("noticias|noticieros?|noticiarios?|news|informativos?|telediario|actualidad|cnn"),
        HomeTheme.MUSIC to terms("musical?|music|conciertos?|concerts?|videoclips?|mtv"),
        HomeTheme.CULTURE to terms("cultural?|documental(?:es)?|documentar(?:y|ies)|historia|naturaleza|arte|history|discovery|national geographic|nat geo"),
        HomeTheme.SERIES to terms("series|novelas?|telenovelas?|episodios?|temporada|sitcom|s\\d{1,2}e\\d{1,3}"),
        HomeTheme.MOVIES to terms("cine|peliculas?|movies?|films?|cinema|cinemax|cinecanal"),
    )

    private fun classify(text: String): HomeTheme? {
        if (text.isBlank()) return null
        if (otherSport.containsMatchIn(text)) return HomeTheme.SPORTS
        if (football.containsMatchIn(text)) return HomeTheme.FOOTBALL
        for ((theme, pattern) in genres) if (pattern.containsMatchIn(text)) return theme
        return if (sports.containsMatchIn(text)) HomeTheme.SPORTS else null
    }

    private val uhd = terms("4k|uhd|ultra[ -]?hd|(?:3840x)?2160(?:[pi](?:24|25|30|50|60)?)?")
    private val fhd = terms("fhd|full[ -]?hd|(?:1920x)?1080(?:[pi](?:24|25|30|50|60)?)?")
    private val hd = terms("hd|(?:1280x)?720(?:[pi](?:24|25|30|50|60)?)?")
    private val sd = terms("sd|(?:480|576)[pi]?")
    private fun advertised(name: String): Int = when {
        uhd.containsMatchIn(name) -> 4
        fhd.containsMatchIn(name) -> 3
        hd.containsMatchIn(name) -> 2
        sd.containsMatchIn(name) -> 1
        else -> 0
    }

    /** Directory label only. Actual dimensions are only known after track selection. */
    fun qualityLabel(stream: XtreamLiveStream): String = when (advertised(plain(stream.name))) {
        4 -> HomeQuality.UHD.label
        3 -> HomeQuality.FHD.label
        2 -> HomeQuality.HD.label
        1 -> "SD"
        else -> "Sin dato"
    }

    private val versus = Regex("(?i)\\s+(?:vs?\\.?|versus)\\s+")
    private val team = Regex("[\\p{L}\\p{M}\\d .’'&-]{1,64}")
    private val generic = terms("en vivo|en directo|directo|live|programacion|sin informacion|sin programacion|sin titulo|no information|tba|tbd")
    private fun teams(p: HomeProgramme, title: String): Pair<String, String>? {
        val first = p.homeTeam?.trim().orEmpty()
        val second = p.awayTeam?.trim().orEmpty()
        if (first.isNotEmpty() || second.isNotEmpty()) {
            return if (first.isNotEmpty() && second.isNotEmpty() && plain(first) != plain(second))
                first to second else null
        }
        val sides = versus.split(title.substringAfterLast(':').trim(), limit = 3)
        if (sides.size != 2 || sides.any { !team.matches(it) || it.none(Char::isLetter) }) return null
        return if (plain(sides[0]) == plain(sides[1])) null else sides[0] to sides[1]
    }

    private class Group(val event: HomeEvent) {
        val sources = LinkedHashMap<Int, XtreamLiveStream>()
        var artwork: String? = null
        var homeBadge: String? = null
        var awayBadge: String? = null
    }

    /** Epoch seconds. Exact intervals and ordered opponents keep overlapping games separate. */
    fun select(
        programmes: List<HomeProgramme>, streams: List<XtreamLiveStream>,
        themes: Set<HomeTheme>, quality: HomeQuality, now: Long,
    ): List<HomeEvent> {
        if (programmes.isEmpty() || streams.isEmpty() || themes.isEmpty()) return emptyList()
        val channels = HashMap<Int, XtreamLiveStream>(streams.size)
        for (s in streams) {
            if (s.streamId > 0 && s.isAdult == 0 && !s.streamType.equals("radio", true) && s.streamId !in channels)
                channels[s.streamId] = s
        }
        val preferred = when (quality) {
            HomeQuality.AUTO -> 0
            HomeQuality.UHD -> 4
            HomeQuality.FHD -> 3
            HomeQuality.HD -> 2
        }
        val rank = HashMap<Int, Int>()
        val groups = LinkedHashMap<String, Group>()
        for (p in programmes) {
            if (p.start <= 0L || p.start > now || now >= p.end || p.end - p.start > 86_400L) continue
            val stream = channels[p.streamId] ?: continue
            val title = p.title.trim()
            if (title.isEmpty() || title.length > 512) continue
            val text = plain(title)
            if (generic.matches(text)) continue
            val genre = plain(p.category.take(128))
            val channel = plain(stream.name.take(256))
            val category = classify(genre)
            // A generic "Sports" category can be refined by a football competition.
            val theme = when {
                category == HomeTheme.SPORTS && otherSport.containsMatchIn(genre) -> category
                category == HomeTheme.SPORTS -> classify(text) ?: classify(channel) ?: category
                category != null -> category
                else -> classify(text) ?: classify(channel) ?: classify(plain(p.description.take(192)))
            } ?: continue
            if (theme !in themes) continue
            val rivals = if (theme == HomeTheme.FOOTBALL || theme == HomeTheme.SPORTS)
                teams(p, title) else null
            val identity = versus.replace(text, " vs ")
            // Titles alone can describe local bulletins, episodes or different games.
            val match = if (rivals != null) {
                val sport = if (theme == HomeTheme.SPORTS) otherSport.find("$genre $text $channel")?.value else null
                listOf(sport.orEmpty(), plain(rivals.first), plain(rivals.second)).joinToString("|")
            } else stream.epgChannelId.trim().takeIf { it.isNotEmpty() && it != "0" }
                ?.let { "epg:$it" } ?: "id:" + stream.streamId
            val key = theme.name + ":" + p.start + ":" + p.end + ":" + identity.length + ":$identity:$match"
            val group = groups.getOrPut(key) {
                Group(HomeEvent(key, theme, title, p.start, p.end, null, rivals?.first, rivals?.second,
                    null, null, emptyList()))
            }
            group.artwork = group.artwork ?: p.artwork?.takeIf { it.isNotBlank() }
            if (rivals != null) {
                group.homeBadge = group.homeBadge ?: p.homeBadge?.takeIf { it.isNotBlank() }
                group.awayBadge = group.awayBadge ?: p.awayBadge?.takeIf { it.isNotBlank() }
            }
            group.sources[stream.streamId] = stream
            rank.getOrPut(stream.streamId) {
                val q = advertised(channel)
                if (preferred != 0 && preferred == q) 5 else q
            }
        }
        return groups.values.map { g ->
            g.event.copy(artwork = g.artwork, homeBadge = g.homeBadge, awayBadge = g.awayBadge,
                sources = g.sources.values.sortedByDescending { rank.getValue(it.streamId) })
        }
    }
}
