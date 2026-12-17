package com.hfrc.ottnavigator.uhdextreme.modules

/**
 * The persistence contract for module on/off flags.
 *
 * The serialized form is a plain `Map<String, Boolean>` keyed by [ModuleId.wire]: that is the
 * shape `DeviceProfile.moduleFlags` carries to and from the encrypted profile store. This object
 * only defines the defaults and a deterministic text form, so the store implementation (the
 * encrypted profile blob, Android preferences, a test double) never has to invent a rule.
 *
 * Defaults: every heavy module is off; every other module is on.
 */
object ModuleFlags {
    /** The separator of the canonical text form. */
    const val SEPARATOR: String = ";"

    /** The default flag map: one entry per planned module, with heavy modules off. */
    fun defaults(): Map<String, Boolean> = ModuleId.entries.associate { it.wire to it.defaultEnabled }

    /**
     * Fill absent ids with their default and drop ids this build does not know.
     *
     * Unknown ids are dropped, never guessed: a flag written by a future build for a module this
     * build does not have must not silently switch something on.
     */
    fun resolve(stored: Map<String, Boolean>): Map<String, Boolean> {
        val known = stored.filterKeys { ModuleId.fromWire(it) != null }
        return defaults() + known
    }

    /** The canonical text form: `wire=true;wire=false`, in [ModuleId] order. */
    fun encode(flags: Map<String, Boolean>): String =
        ModuleId.entries.mapNotNull { id -> flags[id.wire]?.let { id.wire + "=" + it } }
            .joinToString(SEPARATOR)

    /** Parse the canonical text form; an empty string is an empty map. */
    fun decode(encoded: String): Map<String, Boolean> {
        if (encoded.isBlank()) return emptyMap()
        val out = LinkedHashMap<String, Boolean>()
        for (token in encoded.split(SEPARATOR)) {
            if (token.isBlank()) continue
            val parts = token.split("=", limit = 2)
            require(parts.size == 2) { "module flag '" + token + "' is not id=boolean" }
            val id = parts[0].trim()
            val value = when (parts[1].trim().lowercase()) {
                "true" -> true
                "false" -> false
                else -> throw IllegalArgumentException("module flag '" + token + "' is not a boolean")
            }
            out[id] = value
        }
        return out
    }
}

/**
 * Where the app keeps the module flags.
 *
 * The real implementation is the encrypted profile store in `:app`; this interface exists so the
 * registry and its tests do not care which storage is behind it.
 */
interface ModuleFlagStore {
    /** The last written flags, already resolved against the defaults. */
    fun read(): Map<String, Boolean>

    /** Replace the stored flags. */
    fun write(flags: Map<String, Boolean>)
}

/** An in-memory [ModuleFlagStore] for tests and for the first run before storage exists. */
class InMemoryModuleFlagStore(initial: Map<String, Boolean> = emptyMap()) : ModuleFlagStore {
    private var stored: Map<String, Boolean> = ModuleFlags.resolve(initial)

    override fun read(): Map<String, Boolean> = stored

    override fun write(flags: Map<String, Boolean>) {
        stored = ModuleFlags.resolve(flags)
    }
}
