package com.hfrc.ottnavigator.uhdextreme.ui

import com.hfrc.ottnavigator.uhdextreme.net.EpgListing
import com.hfrc.ottnavigator.uhdextreme.net.XtreamCategory
import com.hfrc.ottnavigator.uhdextreme.net.XtreamLiveStream

internal enum class Pane { RAIL, GROUPS, CHANNELS, GUIDE }
internal enum class Source { ALL, SPORTS, RECENT, RADIO, SAVED }
internal data class Shelf @JvmOverloads constructor(val name: String, val streams: List<XtreamLiveStream>,
    val id: String = "builtin:" + name)

/** Index the complete provider response once, including secondary category membership. */
internal class CrystalCatalog(categories: List<XtreamCategory>, streams: List<XtreamLiveStream>) {
    val all = streams.distinctBy { it.streamId }
    val search = ChannelNavigator.searchIndex(all)
    private val byId = all.associateBy { it.streamId }
    private val byGroup = HashMap<String, MutableList<XtreamLiveStream>>()
    init {
        for (s in all) {
            for (group in (s.categoryIds + s.categoryId).distinct()) {
                byGroup.getOrPut(group) { ArrayList() }.add(s)
            }
        }
    }
    val groups = categories.distinctBy { it.categoryId }.mapNotNull { category ->
        byGroup[category.categoryId]?.let { Shelf(category.categoryName, it, "category:" + category.categoryId) }
    }
    private val sport = Regex("SPORT|DEPORT|FÚTBOL|FUTBOL|SOCCER|UCL|CHAMPIONS|ESPN|NBA|NFL|F1\\b|DAZN|LIGA|TENNIS|MOTO GP", RegexOption.IGNORE_CASE)
    val sports by lazy { groups.filter { sport.containsMatchIn(it.name) } }
    private val sportsChannels by lazy {
        (sports.flatMap { it.streams } + all.filter { sport.containsMatchIn(it.name) }).distinctBy { it.streamId }
    }
    val stations by lazy { RadioCatalog.stations(categories, all).ifEmpty { all.filter { it.streamType == "radio" } } }
    fun resolve(ids: Collection<Int>) = ids.mapNotNull(byId::get)
    fun shelves(source: Source, saved: Set<Int>, history: List<Int>, recent: Set<Int>): List<Shelf> {
        val favourites = Shelf("Favoritos", resolve(saved))
        val played = Shelf("Vistos recientemente", resolve(history))
        return when (source) {
            Source.SPORTS -> listOf(Shelf("Centro deportivo", sportsChannels)) + sports
            Source.RADIO -> listOf(Shelf("Emisoras de radio", stations))
            Source.SAVED -> listOf(favourites, played)
            Source.RECENT -> listOf(Shelf("Emisiones recién iniciadas", resolve(recent)))
            Source.ALL -> listOf(Shelf("Todos los canales", all, ChannelNavigator.ALL), favourites, played) + groups
        }
    }
}

internal fun epgSeconds(value: String): Long? = value.toLongOrNull()?.let {
    if (it > 10_000_000_000L) it / 1000 else it
}
internal fun EpgListing.isCurrent(now: Long): Boolean {
    val from = epgSeconds(startTimestamp) ?: return false
    val until = epgSeconds(stopTimestamp) ?: return false
    return from <= now && now < until
}
internal fun EpgListing.recentlyStarted(now: Long): Boolean =
    isCurrent(now) && now - (epgSeconds(startTimestamp) ?: 0L) <= 1800
internal fun indexWindow(index: Int, count: Int, visible: Int): IntRange {
    if (count <= 0 || visible <= 0) return IntRange.EMPTY
    val first = (index - visible / 2).coerceIn(0, (count - visible).coerceAtLeast(0))
    return first until minOf(first + visible, count)
}
