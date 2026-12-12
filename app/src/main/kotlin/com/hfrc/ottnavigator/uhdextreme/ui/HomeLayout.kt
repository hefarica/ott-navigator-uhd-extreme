package com.hfrc.ottnavigator.uhdextreme.ui

/**
 * Pure geometry for the Navigator home contract measured from the original 1.7.6.1 XML at
 * 1280x900. Everything is a fraction of the usable app area; no fixed dp is used for positions.
 * The candidate verifier tolerances live in HOME-LAYOUT-CONTRACT.json.
 *
 * Reference rectangles (px at 1280x900):
 * rail 48x900; main group 360x148 at (484,346); primary tile 120x148; icon 72x72;
 * label 112x52; secondary group 264x78 at (532,730); tile 88x78; icon 38x38; label 84x38;
 * clock/date right margin 44; 7 rail slots of 48 with 50 px center pitch.
 */
data class HomeLayout(
    val widthDp: Float,
    val heightDp: Float,
) {
    init {
        require(widthDp > 0f) { "widthDp must be positive" }
        require(heightDp > 0f) { "heightDp must be positive" }
    }

    val railWidth: Float = widthDp * RAIL
    val railSlotWidth: Float = widthDp * RAIL_SLOT_WIDTH
    val railItemHeight: Float = heightDp * RAIL_ITEM_HEIGHT
    val railIconSize: Float = heightDp * RAIL_ICON_SIZE

    val clockRight: Float = widthDp * CLOCK_RIGHT
    val clockTop: Float = heightDp * CLOCK_TOP
    val clockTimeSize: Float = heightDp * CLOCK_TIME
    val clockDateSize: Float = heightDp * CLOCK_DATE
    val clockDateHeight: Float = heightDp * CLOCK_DATE_HEIGHT

    val mainGroupLeft: Float = widthDp * MAIN_GROUP_LEFT
    val mainGroupTop: Float = heightDp * MAIN_GROUP_TOP
    val mainGroupWidth: Float = widthDp * MAIN_GROUP_WIDTH
    val mainGroupHeight: Float = heightDp * MAIN_GROUP_HEIGHT

    val primaryTileWidth: Float = widthDp * PRIMARY_TILE_WIDTH
    val primaryTileHeight: Float = heightDp * PRIMARY_TILE_HEIGHT
    val primaryIconSize: Float = heightDp * PRIMARY_ICON
    val primaryLabelWidth: Float = widthDp * PRIMARY_LABEL_WIDTH
    val primaryLabelHeight: Float = heightDp * PRIMARY_LABEL_HEIGHT
    val primaryLabelSize: Float = heightDp * PRIMARY_LABEL_SIZE

    val secondaryGroupLeft: Float = widthDp * SECONDARY_GROUP_LEFT
    val secondaryGroupTop: Float = heightDp * SECONDARY_GROUP_TOP
    val secondaryGroupWidth: Float = widthDp * SECONDARY_GROUP_WIDTH
    val secondaryGroupHeight: Float = heightDp * SECONDARY_GROUP_HEIGHT

    val secondaryTileWidth: Float = widthDp * SECONDARY_TILE_WIDTH
    val secondaryTileHeight: Float = heightDp * SECONDARY_TILE_HEIGHT
    val secondaryIconSize: Float = heightDp * SECONDARY_ICON
    val secondaryLabelWidth: Float = widthDp * SECONDARY_LABEL_WIDTH
    val secondaryLabelHeight: Float = heightDp * SECONDARY_LABEL_HEIGHT
    val secondaryLabelSize: Float = heightDp * SECONDARY_LABEL_SIZE

    val primaryIconTop: Float = heightDp * PRIMARY_ICON_TOP
    val primaryLabelTop: Float = heightDp * PRIMARY_LABEL_TOP
    val secondaryIconTop: Float = heightDp * SECONDARY_ICON_TOP
    val secondaryLabelTop: Float = heightDp * SECONDARY_LABEL_TOP

    fun primaryCenterX(index: Int): Float {
        require(index in PRIMARY_CENTERS.indices)
        return mainGroupLeft + primaryTileWidth * (index + 0.5f)
    }

    fun secondaryCenterX(index: Int): Float {
        require(index in SECONDARY_CENTERS.indices)
        return secondaryGroupLeft + secondaryTileWidth * (index + 0.5f)
    }

    val primaryCenterY: Float get() = mainGroupTop + mainGroupHeight / 2f
    val secondaryCenterY: Float get() = secondaryGroupTop + secondaryGroupHeight / 2f

    companion object {
        const val RAIL = 0.0375f
        const val RAIL_SLOT_WIDTH = 38f / 1280f
        const val RAIL_ITEM_HEIGHT = 48f / 900f
        const val RAIL_ICON_SIZE = 36f / 900f

        const val CLOCK_RIGHT = 1236f / 1280f
        const val CLOCK_TOP = 32f / 900f
        const val CLOCK_TIME = 32f / 900f
        const val CLOCK_DATE = 22f / 900f
        const val CLOCK_DATE_HEIGHT = 38f / 900f

        const val MAIN_GROUP_LEFT = 484f / 1280f
        const val MAIN_GROUP_TOP = 346f / 900f
        const val MAIN_GROUP_WIDTH = 360f / 1280f
        const val MAIN_GROUP_HEIGHT = 148f / 900f

        const val PRIMARY_TILE_WIDTH = 120f / 1280f
        const val PRIMARY_TILE_HEIGHT = 148f / 900f
        const val PRIMARY_ICON = 72f / 900f
        const val PRIMARY_LABEL_WIDTH = 112f / 1280f
        const val PRIMARY_LABEL_HEIGHT = 52f / 900f
        const val PRIMARY_LABEL_SIZE = 20f / 900f
        const val PRIMARY_ICON_TOP = 20f / 900f
        const val PRIMARY_LABEL_TOP = 84f / 900f

        const val SECONDARY_GROUP_LEFT = 532f / 1280f
        const val SECONDARY_GROUP_TOP = 730f / 900f
        const val SECONDARY_GROUP_WIDTH = 264f / 1280f
        const val SECONDARY_GROUP_HEIGHT = 78f / 900f

        const val SECONDARY_TILE_WIDTH = 88f / 1280f
        const val SECONDARY_TILE_HEIGHT = 78f / 900f
        const val SECONDARY_ICON = 38f / 900f
        const val SECONDARY_LABEL_WIDTH = 84f / 1280f
        const val SECONDARY_LABEL_HEIGHT = 38f / 900f
        const val SECONDARY_LABEL_SIZE = 15f / 900f
        const val SECONDARY_ICON_TOP = 2f / 900f
        const val SECONDARY_LABEL_TOP = 38f / 900f

        val PRIMARY_CENTERS = floatArrayOf(
            (484f + 60f) / 1280f,
            (484f + 180f) / 1280f,
            (484f + 300f) / 1280f,
        )
        val SECONDARY_CENTERS = floatArrayOf(
            (532f + 44f) / 1280f,
            (532f + 132f) / 1280f,
            (532f + 220f) / 1280f,
        )
    }
}
