package com.hfrc.ottnavigator.uhdextreme.ui

/**
 * Pure geometry for the Navigator home contracts.
 *
 * 1280x900 keeps the fractions measured from the original XML (rail 48x900; main 360x148 at
 * 484,346; primary tile 120x148; icon 72; label 112x52; secondary 264x78 at 532,730; tile
 * 88x78; icon 38; label 84x38; clock/date right 1236).
 *
 * 16:9 uses the fixed t86 measurements at 1280x720 and scales them with width/1280: rail 48,
 * pitch 50 (slot 38x48) and icon 36; main 360x139 at 484,260 with tile 120x139, icon 72 and
 * label 112x43 at y+84; secondary 264x70 at 532,558 with tile 88x70, icon 38 and label 84x30
 * at y+38; clock/date right 1236, top 32/64. The same branch serves 1920x1080 and 3840x2160.
 */
data class HomeLayout(
    val widthDp: Float,
    val heightDp: Float,
) {
    init {
        require(widthDp > 0f) { "widthDp must be positive" }
        require(heightDp > 0f) { "heightDp must be positive" }
    }

    private val is16x9: Boolean = kotlin.math.abs(widthDp * 9f - heightDp * 16f) <= 8f
    private val wideScale: Float = widthDp / 1280f

    /** 16:9 uses the fixed px measurements of t86 at 1280x720; 1280x900 keeps the old fractions. */
    private fun wide(px720: Float, legacy: Float): Float =
        if (is16x9) px720 * wideScale else legacy

    val railWidth: Float = wide(48f, widthDp * RAIL)
    val railSlotWidth: Float = wide(38f, widthDp * RAIL_SLOT_WIDTH)
    val railItemHeight: Float = wide(48f, heightDp * RAIL_ITEM_HEIGHT)
    val railIconSize: Float = wide(36f, heightDp * RAIL_ICON_SIZE)
    val railTopInset: Float = wide(5f, heightDp * (5f / 900f))
    val railGap: Float = wide(2f, heightDp * (2f / 900f))

    val clockRight: Float = wide(1236f, widthDp * CLOCK_RIGHT)
    val clockTop: Float = wide(32f, heightDp * CLOCK_TOP)
    val clockWidth: Float = wide(50f, widthDp * CLOCK_WIDTH)
    val clockHeight: Float = wide(25f, heightDp * CLOCK_HEIGHT)
    val dateWidth: Float = wide(167f, widthDp * CLOCK_DATE_WIDTH)
    val dateHeight: Float = wide(32f, 32f)
    val clockTimeSize: Float = wide(32f, heightDp * CLOCK_TIME)
    val clockDateSize: Float = wide(22f, heightDp * CLOCK_DATE)
    val clockDateHeight: Float = wide(32f, heightDp * CLOCK_DATE_HEIGHT)

    val mainGroupLeft: Float = wide(484f, widthDp * MAIN_GROUP_LEFT)
    val mainGroupTop: Float = wide(260f, heightDp * MAIN_GROUP_TOP)
    val mainGroupWidth: Float = wide(360f, widthDp * MAIN_GROUP_WIDTH)
    val mainGroupHeight: Float = wide(139f, heightDp * MAIN_GROUP_HEIGHT)

    val primaryTileWidth: Float = wide(120f, widthDp * PRIMARY_TILE_WIDTH)
    val primaryTileHeight: Float = wide(139f, heightDp * PRIMARY_TILE_HEIGHT)
    val primaryIconSize: Float = wide(72f, heightDp * PRIMARY_ICON)
    val primaryLabelWidth: Float = wide(112f, widthDp * PRIMARY_LABEL_WIDTH)
    val primaryLabelHeight: Float = wide(43f, heightDp * PRIMARY_LABEL_HEIGHT)
    val primaryLabelSize: Float = wide(20f, heightDp * PRIMARY_LABEL_SIZE)

    val secondaryGroupLeft: Float = wide(532f, widthDp * SECONDARY_GROUP_LEFT)
    val secondaryGroupTop: Float = wide(558f, heightDp * SECONDARY_GROUP_TOP)
    val secondaryGroupWidth: Float = wide(264f, widthDp * SECONDARY_GROUP_WIDTH)
    val secondaryGroupHeight: Float = wide(70f, heightDp * SECONDARY_GROUP_HEIGHT)

    val secondaryTileWidth: Float = wide(88f, widthDp * SECONDARY_TILE_WIDTH)
    val secondaryTileHeight: Float = wide(70f, heightDp * SECONDARY_TILE_HEIGHT)
    val secondaryIconSize: Float = wide(38f, heightDp * SECONDARY_ICON)
    val secondaryLabelWidth: Float = wide(84f, widthDp * SECONDARY_LABEL_WIDTH)
    val secondaryLabelHeight: Float = wide(30f, heightDp * SECONDARY_LABEL_HEIGHT)
    val secondaryLabelSize: Float = wide(15f, heightDp * SECONDARY_LABEL_SIZE)

    val primaryIconTop: Float = wide(20f, heightDp * PRIMARY_ICON_TOP)
    val primaryLabelTop: Float = wide(84f, heightDp * PRIMARY_LABEL_TOP)
    val secondaryIconTop: Float = wide(2f, heightDp * SECONDARY_ICON_TOP)
    val secondaryLabelTop: Float = wide(38f, heightDp * SECONDARY_LABEL_TOP)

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
        const val CLOCK_WIDTH = 72f / 1280f
        const val CLOCK_HEIGHT = 38f / 900f
        const val CLOCK_DATE_WIDTH = 187f / 1280f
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
