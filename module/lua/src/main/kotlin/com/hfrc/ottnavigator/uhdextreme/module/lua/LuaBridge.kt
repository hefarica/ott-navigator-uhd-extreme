package com.hfrc.ottnavigator.uhdextreme.module.lua

/**
 * Whether the mpv bridge can host Lua scripts, and why not when it cannot.
 *
 * @property available whether scripts can be loaded at all.
 * @property reason the sentence a person reads when [available] is false; mandatory then.
 */
data class BridgeAvailability(
    val available: Boolean,
    val reason: String? = null,
) {
    init {
        require(available || !reason.isNullOrBlank()) {
            "an unavailable bridge must explain why"
        }
    }

    companion object {
        /** A bridge that can host scripts. */
        fun available(): BridgeAvailability = BridgeAvailability(available = true)

        /** A bridge that cannot, with the sentence a person reads. */
        fun unavailable(reason: String): BridgeAvailability = BridgeAvailability(available = false, reason = reason)
    }
}

/**
 * The seam between this module and the mpv Lua host.
 *
 * Lua is embedded in libmpv, so this module never executes Lua itself: it verifies a script,
 * composes the sandbox prelude + user script and hands the text to the bridge, which persists it
 * in the app's private scripts directory and starts it with mpv's `script-add`. When the real
 * libmpv bridge lands in `:player:mpv`, it implements this interface; tests use a fake.
 */
interface LuaBridge {
    /** Whether the bridge can load scripts on this host/device. */
    val availability: BridgeAvailability

    /** Hand [source] to the Lua host under [id]; true when the host accepted it. */
    fun loadScript(id: String, source: String): Boolean

    /** Stop and remove the script [id]; a no-op when it is not loaded. */
    fun unloadScript(id: String)

    /** Whether [id] is currently loaded in the host. */
    fun isLoaded(id: String): Boolean
}

/**
 * The real bridge on this host: it cannot exist.
 *
 * `libmpv.so` was never produced (mpv 0.38.0 compiles but fails to link because libplacebo was
 * built without a graphics API, so mpv's `ra_gl`/EGL symbols are undefined). Lua is embedded in
 * mpv, so without libmpv there is no Lua engine to host scripts. No JNI is written against a
 * library that does not exist; this object reports the exact reason and the resume path.
 */
object UnavailableMpvBridge : LuaBridge {

    /** The exact reason and resume path; also what the module availability reports. */
    const val REASON: String = "libmpv.so is not present on this host: mpv 0.38.0 compiles but " +
        "fails to link because libplacebo was built without a graphics API, leaving mpv's " +
        "ra_gl/EGL symbols undefined. Lua is embedded in mpv, so no Lua host can start. " +
        "Resume path: docs/NATIVE_ENGINE.md section 2 (failure) and section 3 (rebuild " +
        "libplacebo with -Dopengl enabled and mpv with default gl/egl), then rebuild libmpv " +
        "and implement LuaBridge in :player:mpv."

    override val availability: BridgeAvailability = BridgeAvailability.unavailable(REASON)

    override fun loadScript(id: String, source: String): Boolean = false

    override fun unloadScript(id: String) = Unit

    override fun isLoaded(id: String): Boolean = false
}
