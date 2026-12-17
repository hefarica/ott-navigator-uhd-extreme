package com.hfrc.ottnavigator.uhdextreme.module.lua

/** A test-only bridge that records exactly what the host handed it. */
class FakeMpvBridge(
    override val availability: BridgeAvailability = BridgeAvailability(available = true),
    private val acceptLoads: Boolean = true,
) : LuaBridge {

    val loaded: MutableMap<String, String> = LinkedHashMap()

    val unloaded: MutableList<String> = mutableListOf()

    override fun loadScript(id: String, source: String): Boolean {
        if (!acceptLoads) return false
        loaded[id] = source
        return true
    }

    override fun unloadScript(id: String) {
        loaded.remove(id)
        unloaded += id
    }

    override fun isLoaded(id: String): Boolean = loaded.containsKey(id)
}
