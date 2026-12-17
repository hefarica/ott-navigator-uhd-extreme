package com.hfrc.ottnavigator.uhdextreme.modules

/**
 * The planned modules of the port, with their stable identity.
 *
 * [wire] is the persistence and logging key and matches the `MODULE_ID` the Gradle module already
 * declares, so a stored flag map and the compiled module agree on one name. Never localise [wire]
 * and never reuse it for a different module.
 *
 * [heavy] marks the modules that add a native payload, a proprietary SDK or an expensive GPU/CPU
 * runtime: they default to disabled and are opt-in. [fullFlavorOnly] marks the modules that are
 * not compiled into the base flavor at all, so a base build reports them unavailable instead of
 * pretending they are merely switched off.
 *
 * @property wire the stable id used in persisted maps, probe verdicts and logs.
 * @property gradlePath the Gradle project that owns the module.
 * @property displayName the label the settings screen shows.
 * @property heavy whether the module is heavy and therefore opt-in.
 * @property fullFlavorOnly whether the module exists only in the full flavor.
 */
enum class ModuleId(
    val wire: String,
    val gradlePath: String,
    val displayName: String,
    val heavy: Boolean,
    val fullFlavorOnly: Boolean,
) {
    SHADERS("module-shaders", ":module:shaders", "SR / shader chain", heavy = true, fullFlavorOnly = false),
    VVC("module-vvc", ":module:vvc", "VVC (H.266) decode", heavy = true, fullFlavorOnly = false),
    LUA("module-lua", ":module:lua", "Lua scripting", heavy = true, fullFlavorOnly = false),
    LL("module-ll", ":module:ll", "Low-latency playback", heavy = true, fullFlavorOnly = false),
    QOE_API("qoe-api", ":qoe:api", "QoE API", heavy = false, fullFlavorOnly = false),
    QOE_OTEL("qoe-otel", ":qoe:otel", "QoE OpenTelemetry", heavy = false, fullFlavorOnly = false),
    QOE_CONVIVA("qoe-conviva", ":qoe:conviva", "QoE Conviva", heavy = true, fullFlavorOnly = true),
    MPV_ENGINE("player-mpv", ":player:mpv", "libmpv engine", heavy = true, fullFlavorOnly = true),
    INGESTION("core-net", ":core:net", "Ingestion (Xtream / M3U / XMLTV)", heavy = false, fullFlavorOnly = false),
    ;

    /** The flag default: every heavy module is opt-in, every other module is on. */
    val defaultEnabled: Boolean
        get() = !heavy

    companion object {
        /** The module for a stored [wire] id, or null when this build does not know the id. */
        fun fromWire(wire: String): ModuleId? = entries.firstOrNull { it.wire == wire }
    }
}
