package com.hfrc.ottnavigator.uhdextreme.playback

/**
 * One key action the zap contract asks the player screen to perform.
 *
 * These are actions, not policy values: the key codes themselves are `android.view.KeyEvent`
 * protocol constants, repeated as numbers so this mapper stays plain Kotlin/JVM and testable
 * without the Android runtime (the harness sends `input keyevent <n>`).
 */
sealed class KeyAction {
    /** KEYCODE_CHANNEL_UP (166): next channel, wrapping from the last. */
    object Next : KeyAction()

    /** KEYCODE_CHANNEL_DOWN (167): previous channel, wrapping from the first. */
    object Previous : KeyAction()

    /** KEYCODE_PROG_BLUE (186): cycle the fixed quality presets. */
    object CycleQuality : KeyAction()

    /** One decimal digit (KEYCODE_0 = 7 ... KEYCODE_9 = 16). */
    data class Digit(val value: Int) : KeyAction()

    /** KEYCODE_DPAD_CENTER (23): commit the direct-entry buffer. */
    object Commit : KeyAction()
}

/** The exact key map from `scripts/device/README.md` section 2 / `zap30.ps1`. */
object KeyMapping {

    const val KEYCODE_CHANNEL_UP: Int = 166
    const val KEYCODE_CHANNEL_DOWN: Int = 167
    const val KEYCODE_PROG_BLUE: Int = 186
    const val KEYCODE_DPAD_CENTER: Int = 23

    /** KEYCODE_0 = 7 ... KEYCODE_9 = 16: ten consecutive codes. */
    const val KEYCODE_DIGIT_ZERO: Int = 7
    const val KEYCODE_DIGIT_NINE: Int = 16

    /** Decode one key code, or null when the code is not part of the zap contract. */
    fun decode(keyCode: Int): KeyAction? = when (keyCode) {
        KEYCODE_CHANNEL_UP -> KeyAction.Next
        KEYCODE_CHANNEL_DOWN -> KeyAction.Previous
        KEYCODE_PROG_BLUE -> KeyAction.CycleQuality
        KEYCODE_DPAD_CENTER -> KeyAction.Commit
        in KEYCODE_DIGIT_ZERO..KEYCODE_DIGIT_NINE -> KeyAction.Digit(keyCode - KEYCODE_DIGIT_ZERO)
        else -> null
    }
}
