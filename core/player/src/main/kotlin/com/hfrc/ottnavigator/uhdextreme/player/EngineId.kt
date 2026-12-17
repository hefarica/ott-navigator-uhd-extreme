package com.hfrc.ottnavigator.uhdextreme.player

/**
 * The stable identity of one player engine.
 *
 * It is a value, not an enum, so a later engine can be added without editing this module and the
 * selector can be driven by an ordered candidate list. [value] is the persistence and logging
 * key: never localise it and never reuse it for a different engine.
 *
 * @property value the stable engine id, e.g. [MEDIA3] or [MPV].
 */
data class EngineId(val value: String) {
    init {
        require(value.isNotBlank()) { "an engine id cannot be blank" }
    }

    override fun toString(): String = value

    companion object {
        /** Media3 / ExoPlayer: the default engine on every flavor. */
        val MEDIA3: EngineId = EngineId("media3")

        /** libmpv: full flavor only. */
        val MPV: EngineId = EngineId("mpv")
    }
}
