package com.hfrc.ottnavigator.uhdextreme.ui

/**
 * Stable semantic tags from HOME-LAYOUT-CONTRACT.json (38 elements). The tags are deliberately
 * separate from localized labels: they are test/automation identifiers, not user-visible text.
 */
object HomeTags {
    const val WALLPAPER = "uhd_home_wallpaper"
    const val RAIL = "uhd_home_rail"
    const val MAIN_GROUP = "uhd_home_main_group"
    const val SECONDARY_GROUP = "uhd_home_secondary_group"
    const val CLOCK = "uhd_home_clock"
    const val DATE = "uhd_home_date"

    const val LIVE = "uhd_home_live"
    const val GUIDE = "uhd_home_guide"
    const val LIBRARY = "uhd_home_library"
    const val SEARCH = "uhd_home_search"
    const val RADIO = "uhd_home_radio"
    const val SETTINGS = "uhd_home_settings"

    val actions: List<String> = listOf(LIVE, GUIDE, LIBRARY, SEARCH, RADIO, SETTINGS)
    val railSlots: List<String> = (1..7).map { "uhd_home_rail_slot_$it" }
    val railIcons: List<String> = (1..7).map { "uhd_home_rail_icon_$it" }
    val actionIcons: List<String> = actions.map { "${it}_icon" }
    val actionLabels: List<String> = actions.map { "${it}_label" }

    val all: List<String> = buildList {
        add(WALLPAPER)
        add(RAIL)
        addAll(railSlots)
        addAll(railIcons)
        add(MAIN_GROUP)
        add(SECONDARY_GROUP)
        addAll(actions)
        addAll(actionIcons)
        addAll(actionLabels)
        add(CLOCK)
        add(DATE)
    }

    init {
        require(all.size == 38) { "Home contract must expose exactly 38 tags, got ${all.size}" }
        require(all.distinct().size == all.size) { "Home tags must be unique" }
    }
}
