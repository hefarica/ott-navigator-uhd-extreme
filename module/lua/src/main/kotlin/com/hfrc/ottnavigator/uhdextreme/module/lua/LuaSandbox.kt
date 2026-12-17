package com.hfrc.ottnavigator.uhdextreme.module.lua

/**
 * Builds the sandbox prelude injected before every user script.
 *
 * The prelude is generated, never hand-edited: the command wall table comes from
 * [CommandPolicy.rules] (the same source the Kotlin policy uses), and the removed globals are a
 * fixed list. It runs in the Lua host before the user script, so a script that calls a removed
 * global gets a Lua error instead of dangerous capability, and a script that calls a privileged
 * `mp.command` without the declared permission gets an error string instead of the action.
 *
 * Lua 5.2 is the Lua embedded in the mpv build recorded in docs/NATIVE_ENGINE.md; the prelude
 * uses only 5.1/5.2-compatible syntax.
 */
object LuaSandbox {

    /** The globals the prelude removes, in the documented order. */
    val REMOVED_GLOBALS: List<String> = listOf(
        "io", "os", "require", "dofile", "loadfile", "loadstring", "package", "debug",
    )

    /** The prelude for [permissions]; the user script is appended after it. */
    fun prelude(permissions: ScriptPermissions): String = buildString {
        appendLine("-- UHD Extreme Lua sandbox prelude (generated from CommandPolicy; do not edit)")
        appendLine("-- The host removes the dangerous globals and wraps mp.command / mp.command_native.")
        appendLine(REMOVED_GLOBALS.joinToString(separator = "; ") { it + " = nil" })
        appendLine("local __permissions = { network = " + permissions.network + ", disk = " + permissions.disk + " }")
        appendLine("local function __allowed(permission)")
        appendLine("    return __permissions[permission] == true")
        appendLine("end")
        appendLine(CommandPolicy.luaRules())
        appendLine("local function __deny(command, permission)")
        appendLine("    return \"uhd-extreme sandbox: command '\" .. tostring(command) .. \"' requires the '\" .. tostring(permission) .. \"' permission\"")
        appendLine("end")
        appendLine("local function __guard(command, args)")
        appendLine("    if type(args) ~= \"table\" then args = {} end")
        appendLine("    local rule = nil")
        appendLine("    for _, candidate in ipairs(__rules) do")
        appendLine("        if candidate.command == command then rule = candidate end")
        appendLine("    end")
        appendLine("    if rule == nil then return true end")
        appendLine("    local hasUrl = false")
        appendLine("    for _, value in ipairs(args) do")
        appendLine("        if type(value) == \"string\" and string.find(value, \"://\", 1, true) then hasUrl = true end")
        appendLine("    end")
        appendLine("    local permission = rule.localPermission")
        appendLine("    if rule.networkWhenUrl and hasUrl then permission = \"network\" end")
        appendLine("    if __allowed(permission) then return true end")
        appendLine("    return false, __deny(command, permission)")
        appendLine("end")
        appendLine("local __origCommand = mp.command")
        appendLine("local __origCommandNative = mp.command_native")
        appendLine("mp.command = function(command, ...)")
        appendLine("    local ok, err = __guard(command, {...})")
        appendLine("    if not ok then return err end")
        appendLine("    return __origCommand(command, ...)")
        appendLine("end")
        appendLine("mp.command_native = function(command, ...)")
        appendLine("    local ok, err = __guard(command, {...})")
        appendLine("    if not ok then return err end")
        appendLine("    return __origCommandNative(command, ...)")
        appendLine("end")
        appendLine("-- end of sandbox prelude")
    }

    /** Compose the text the host receives: prelude first, then the user script. */
    fun compose(preludePermissions: ScriptPermissions, userScript: String): String =
        prelude(preludePermissions) + "\n" + userScript
}
