package com.hfrc.ottnavigator.uhdextreme.ui

/** Directional keys handled by the Home focus graph. */
enum class HomeFocusDirection { UP, DOWN, LEFT, RIGHT }

/**
 * Explicit, deterministic Home DPAD policy for the 7 rail slots and 6 action buttons.
 *
 * Geometry is unchanged; this policy replaces Compose's implicit spatial focus search, which
 * produced the t59 anomalies (Search LEFT → main Live, Settings RIGHT → main Library, rail Home
 * DOWN → main Live, Radio DOWN no-op). Every direction is either mapped here or consumed as a
 * deliberate edge no-op; the app never falls back to an accidental cross-group jump.
 *
 * BACK policy: at Home BACK is consumed and keeps/restores the logical focus; it never finishes
 * the activity. From a panel BACK closes the panel to Home and restores the logical focus id.
 */
object HomeFocusPolicy {

    const val INITIAL: String = HomeTags.LIVE

    /** BACK at Home must stay in Home, not leave to the launcher/original app. */
    const val BACK_AT_HOME_EXITS: Boolean = false

    val FOCUSABLE: List<String> = HomeTags.railSlots + HomeTags.actions

    fun next(from: String?, direction: HomeFocusDirection): String? {
        val current = from?.takeIf { it in FOCUSABLE } ?: return INITIAL
        val railIndex = HomeTags.railSlots.indexOf(current)
        if (railIndex >= 0) return railNext(railIndex, direction)

        return when (current) {
            HomeTags.LIVE -> primaryNext(0, direction)
            HomeTags.GUIDE -> primaryNext(1, direction)
            HomeTags.LIBRARY -> primaryNext(2, direction)
            HomeTags.SEARCH -> secondaryNext(0, direction)
            HomeTags.RADIO -> secondaryNext(1, direction)
            HomeTags.SETTINGS -> secondaryNext(2, direction)
            else -> null
        }
    }

    /** Logical focus restoration after BACK; unavailable ids fall back to the deterministic start. */
    fun restoreTarget(last: String?, available: Collection<String> = FOCUSABLE): String {
        return last?.takeIf { it in available } ?: INITIAL
    }

    private fun railNext(index: Int, direction: HomeFocusDirection): String? = when (direction) {
        HomeFocusDirection.UP -> HomeTags.railSlots.getOrNull(index - 1)
        HomeFocusDirection.DOWN -> HomeTags.railSlots.getOrNull(index + 1)
        // Right enters the semantically matching action; Home enters the first primary action.
        HomeFocusDirection.RIGHT -> when (index) {
            0 -> HomeTags.SEARCH
            1 -> HomeTags.LIVE
            2 -> HomeTags.GUIDE
            3 -> HomeTags.LIBRARY
            4 -> HomeTags.RADIO
            5 -> HomeTags.SETTINGS
            else -> HomeTags.LIVE
        }
        HomeFocusDirection.LEFT -> null
    }

    private fun primaryNext(index: Int, direction: HomeFocusDirection): String? = when (direction) {
        HomeFocusDirection.LEFT -> when (index) {
            0 -> HomeTags.railSlots.last() // main Live → rail Home, as the reference flow does
            1 -> HomeTags.LIVE
            else -> HomeTags.GUIDE
        }
        HomeFocusDirection.RIGHT -> when (index) {
            0 -> HomeTags.GUIDE
            1 -> HomeTags.LIBRARY
            else -> null
        }
        // Main row ↔ bottom row by semantic column.
        HomeFocusDirection.DOWN -> listOf(HomeTags.SEARCH, HomeTags.RADIO, HomeTags.SETTINGS)[index]
        HomeFocusDirection.UP -> HomeTags.railSlots[index + 1]
    }

    private fun secondaryNext(index: Int, direction: HomeFocusDirection): String? = when (direction) {
        HomeFocusDirection.LEFT -> when (index) {
            0 -> null // Search is the left edge: never jumps to main Live
            1 -> HomeTags.SEARCH
            else -> HomeTags.RADIO
        }
        HomeFocusDirection.RIGHT -> when (index) {
            0 -> HomeTags.RADIO
            1 -> HomeTags.SETTINGS
            else -> null // Settings is the right edge: never jumps to main Library
        }
        // Both vertical keys close the row's loop through its semantic main action.
        HomeFocusDirection.UP, HomeFocusDirection.DOWN ->
            listOf(HomeTags.LIVE, HomeTags.GUIDE, HomeTags.LIBRARY)[index]
    }
}
