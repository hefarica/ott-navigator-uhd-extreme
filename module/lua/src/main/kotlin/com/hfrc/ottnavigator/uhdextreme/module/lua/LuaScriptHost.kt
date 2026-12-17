package com.hfrc.ottnavigator.uhdextreme.module.lua

import com.hfrc.ottnavigator.uhdextreme.modules.Flavor
import com.hfrc.ottnavigator.uhdextreme.modules.ModuleAvailability
import com.hfrc.ottnavigator.uhdextreme.modules.ModuleContext
import java.security.MessageDigest

/** The state of one script known to the host. */
enum class ScriptState {
    /** Listed in the manifest, not loaded yet. */
    DISCOVERED,
    /** Verified and handed to the bridge. */
    LOADED,
    /** Loaded before, now stopped. */
    UNLOADED,
    /** Refused before execution (hash, scan, bridge, manifest). */
    REJECTED,
    /** Unloaded by the watchdog after a callback overran the budget. */
    VIOLATED,
}

/** The host's view of one whitelisted script. */
data class ScriptStatus(
    val id: String,
    val state: ScriptState,
    val reason: String?,
)

/** The outcome of [LuaScriptHost.load]. */
sealed class ScriptLoadResult {
    /** Verified, sandboxed and accepted by the bridge. */
    data class Loaded(val id: String) : ScriptLoadResult()

    /** Refused; [reason] says exactly why and the script never reached the bridge. */
    data class Rejected(val id: String, val reason: String) : ScriptLoadResult()

    /** The bridge cannot host Lua on this host/device; [reason] is the bridge reason. */
    data class Unavailable(val reason: String) : ScriptLoadResult()
}

/** The outcome of [LuaScriptHost.runGuarded]. */
sealed class GuardedCallbackResult {
    /** The callback returned inside the budget. */
    data class Ok(val elapsedMs: Long) : GuardedCallbackResult()

    /** The script was not loaded, so the callback was not run. */
    data class NotLoaded(val id: String, val reason: String) : GuardedCallbackResult()

    /** The callback overran the budget; the script has been unloaded. */
    data class Violation(val id: String, val elapsedMs: Long, val reason: String) : GuardedCallbackResult()
}

/**
 * The Lua script host: whitelist + hash verification + sandbox prelude + cooperative watchdog.
 *
 * It never executes Lua itself (Lua is embedded in mpv); it verifies the script, composes the
 * sandbox prelude and hands the text to [LuaBridge]. A missing or mismatched hash, an unsafe
 * manifest entry or a script using a forbidden API is rejected and logged before the bridge is
 * called. Callbacks are wrapped by [runGuarded], which measures them against
 * [LuaWatchdog.budgetMs] and unloads a script that overruns it.
 *
 * The real bridge is unavailable on this host ([UnavailableMpvBridge], no libmpv.so); tests use
 * a fake bridge and never execute Lua, so no runtime Lua claim is made.
 */
class LuaScriptHost(
    private val repository: ScriptRepository,
    private val bridge: LuaBridge,
    private val watchdog: LuaWatchdog = LuaWatchdog(),
    private val log: (String) -> Unit = {},
) : LuaEngine {

    private var entries: List<ScriptManifestEntry> = emptyList()
    private val statuses = LinkedHashMap<String, ScriptStatus>()
    private var started = false

    /** A human-readable reason when the manifest could not be read or parsed, else null. */
    var manifestError: String? = null
        private set

    init {
        reloadManifest()
    }

    /** The whitelist entries currently accepted, in manifest order. */
    fun manifestEntries(): List<ScriptManifestEntry> = entries

    /** Re-read and re-validate `scripts/index.json`, unloading anything currently loaded. */
    fun reloadManifest(): List<ScriptManifestEntry> {
        unloadAll()
        statuses.clear()
        entries = emptyList()
        val text = repository.manifest()
        if (text == null) {
            manifestError = "scripts/index.json is missing"
            log("lua: " + manifestError)
            return entries
        }
        entries = try {
            val parsed = LuaManifest.parse(text)
            manifestError = null
            parsed
        } catch (error: IllegalArgumentException) {
            manifestError = error.message
            log("lua: invalid scripts/index.json: " + error.message)
            emptyList()
        }
        for (entry in entries) {
            statuses[entry.id] = ScriptStatus(entry.id, ScriptState.DISCOVERED, null)
        }
        log("lua: manifest accepted " + entries.size + " whitelisted scripts")
        return entries
    }

    /** Whether [id] is currently verified and loaded in the bridge. */
    fun isLoaded(id: String): Boolean = statuses[id]?.state == ScriptState.LOADED

    /** The current status for [id], or null when the manifest does not list it. */
    fun status(id: String): ScriptStatus? = statuses[id]

    /** Every status in manifest order. */
    fun statuses(): List<ScriptStatus> = entries.map { entry ->
        statuses[entry.id] ?: ScriptStatus(entry.id, ScriptState.DISCOVERED, null)
    }

    /** Verify and load [id]; nothing reaches the bridge unless every check passes. */
    fun load(id: String): ScriptLoadResult {
        val availability = bridge.availability
        if (!availability.available) {
            val reason = availability.reason ?: "the mpv bridge is unavailable"
            log("lua: cannot load '" + id + "': " + reason)
            return ScriptLoadResult.Unavailable(reason)
        }
        val entry = entries.firstOrNull { it.id == id }
            ?: return reject(id, "not listed in scripts/index.json")
        val bytes = repository.read(entry.file)
            ?: return reject(id, "missing script file '" + entry.file + "'")
        val actualHash = sha256(bytes)
        if (actualHash != entry.sha256) {
            return reject(
                id,
                "sha256 mismatch for '" + entry.file + "': manifest " + entry.sha256 +
                    " actual " + actualHash,
            )
        }
        val source = String(bytes, Charsets.UTF_8)
        val violations = ScriptScanner.scan(source)
        if (violations.isNotEmpty()) {
            return reject(
                id,
                "static scan rejected " + violations.size + " forbidden reference(s): " +
                    violations.joinToString("; ") { "line " + it.line + " " + it.reason },
            )
        }
        val composed = LuaSandbox.compose(entry.permissions, source)
        if (!bridge.loadScript(id, composed)) {
            return reject(id, "the mpv bridge refused the script")
        }
        statuses[id] = ScriptStatus(id, ScriptState.LOADED, null)
        log(
            "lua: loaded '" + id + "' (network=" + entry.permissions.network +
                ", disk=" + entry.permissions.disk + ", " + composed.length + " bytes with prelude)",
        )
        return ScriptLoadResult.Loaded(id)
    }

    /** Stop and remove [id]; a no-op when it was not loaded. */
    fun unload(id: String) {
        if (bridge.isLoaded(id)) bridge.unloadScript(id)
        if (statuses[id]?.state == ScriptState.LOADED) {
            statuses[id] = ScriptStatus(id, ScriptState.UNLOADED, null)
            log("lua: unloaded '" + id + "'")
        }
    }

    /** Unload then load [id]. */
    fun reload(id: String): ScriptLoadResult {
        unload(id)
        return load(id)
    }

    /**
     * Run one script callback under the watchdog and unload the script when it overruns.
     *
     * The callback wrapper is where mpv event handlers call into the script; the host measures
     * the call, and on a violation unloads the script, logs the violation and returns; the
     * player is not stopped or thrown through.
     */
    fun runGuarded(id: String, callback: () -> Unit): GuardedCallbackResult {
        if (statuses[id]?.state != ScriptState.LOADED) {
            return GuardedCallbackResult.NotLoaded(
                id,
                statuses[id]?.reason ?: "script '" + id + "' is not loaded",
            )
        }
        return when (val result = watchdog.measure(id, callback)) {
            is WatchdogResult.Ok -> GuardedCallbackResult.Ok(result.elapsedMs)
            is WatchdogResult.Violated -> {
                if (bridge.isLoaded(id)) bridge.unloadScript(id)
                val reason = "callback overran the " + result.budgetMs + " ms budget (" +
                    result.elapsedMs + " ms); script unloaded"
                statuses[id] = ScriptStatus(id, ScriptState.VIOLATED, reason)
                log("lua: watchdog violation '" + id + "': " + reason)
                GuardedCallbackResult.Violation(id, result.elapsedMs, reason)
            }
        }
    }

    override fun availability(context: ModuleContext): ModuleAvailability {
        if (context.flavor == Flavor.BASE) {
            return ModuleAvailability.unavailable(
                "the Lua host is libmpv's embedded Lua and libmpv exists only in the full " +
                    "flavor; the base flavor ships the module without an engine (docs/LUA.md)",
            )
        }
        return if (bridge.availability.available) {
            ModuleAvailability.available()
        } else {
            ModuleAvailability.unavailable(
                bridge.availability.reason ?: "the mpv bridge is unavailable",
            )
        }
    }

    override fun start(context: ModuleContext) {
        val availability = availability(context)
        if (!availability.available) {
            log("lua: host not started: " + availability.reason)
            return
        }
        if (started) return
        reloadManifest()
        started = true
        log("lua: host started with " + entries.size + " whitelisted scripts")
    }

    override fun stop() {
        if (!started) return
        unloadAll()
        started = false
        log("lua: host stopped")
    }

    private fun reject(id: String, reason: String): ScriptLoadResult.Rejected {
        statuses[id] = ScriptStatus(id, ScriptState.REJECTED, reason)
        log("lua: rejected '" + id + "': " + reason)
        return ScriptLoadResult.Rejected(id, reason)
    }

    private fun unloadAll() {
        for ((id, status) in statuses) {
            if (status.state == ScriptState.LOADED && bridge.isLoaded(id)) bridge.unloadScript(id)
        }
    }

    private fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { byte -> "%02x".format(byte) }
    }
}
