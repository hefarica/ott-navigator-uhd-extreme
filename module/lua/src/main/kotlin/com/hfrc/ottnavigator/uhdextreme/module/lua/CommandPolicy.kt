package com.hfrc.ottnavigator.uhdextreme.module.lua

/** The permission a command needs. The names are the strings the Lua prelude uses. */
enum class PermissionRequirement {
    NETWORK,
    DISK,
}

/**
 * One mpv command the sandbox wall understands.
 *
 * @property command the mpv command name.
 * @property networkWhenUrl true when an argument carrying a URL switches the requirement to
 *   [PermissionRequirement.NETWORK] (e.g. `loadfile http://...`).
 * @property localRequirement the permission needed when no URL is involved.
 */
data class CommandRule(
    val command: String,
    val networkWhenUrl: Boolean,
    val localRequirement: PermissionRequirement,
)

/** The sandbox wall's verdict for one mpv command. */
sealed class CommandDecision {
    /** The command may run with the declared permissions. */
    object Allowed : CommandDecision()

    /** The command is refused; [reason] is the sentence the script receives. */
    data class Denied(val reason: String) : CommandDecision()
}

/**
 * The single source of truth for the mpv command wall.
 *
 * The Kotlin [evaluate] decides privileged commands (used by the host/tests), and [luaRules]
 * renders the same [rules] table into the generated sandbox prelude, so the Lua guard and the
 * Kotlin policy cannot drift. Commands not listed are not privileged and pass through.
 */
object CommandPolicy {

    /** Every privileged command, in one table. */
    val rules: List<CommandRule> = listOf(
        CommandRule("loadfile", networkWhenUrl = true, localRequirement = PermissionRequirement.DISK),
        CommandRule("loadlist", networkWhenUrl = true, localRequirement = PermissionRequirement.DISK),
        CommandRule("http", networkWhenUrl = true, localRequirement = PermissionRequirement.NETWORK),
        CommandRule("subprocess", networkWhenUrl = false, localRequirement = PermissionRequirement.DISK),
        CommandRule("run", networkWhenUrl = false, localRequirement = PermissionRequirement.DISK),
        CommandRule("screenshot-to-file", networkWhenUrl = false, localRequirement = PermissionRequirement.DISK),
        CommandRule("dump-cache", networkWhenUrl = false, localRequirement = PermissionRequirement.DISK),
        CommandRule("write-watch-later-config", networkWhenUrl = false, localRequirement = PermissionRequirement.DISK),
    )

    /** Decide [command] with [args] for a script holding [permissions]. */
    fun evaluate(
        command: String,
        args: List<String>,
        permissions: ScriptPermissions,
    ): CommandDecision {
        val rule = rules.firstOrNull { it.command == command } ?: return CommandDecision.Allowed
        val hasUrl = args.any { it.contains("://") }
        val required = if (rule.networkWhenUrl && hasUrl) {
            PermissionRequirement.NETWORK
        } else {
            rule.localRequirement
        }
        return if (permissions.grants(required)) {
            CommandDecision.Allowed
        } else {
            CommandDecision.Denied(
                "the command '" + command + "' requires the '" +
                    required.name.lowercase() + "' permission",
            )
        }
    }

    /** The Lua table literal the sandbox prelude uses; rendered from [rules]. */
    fun luaRules(): String = buildString {
        appendLine("local __rules = {")
        for (rule in rules) {
            appendLine(
                "    { command = \"" + rule.command + "\", networkWhenUrl = " +
                    rule.networkWhenUrl + ", localPermission = \"" +
                    rule.localRequirement.name.lowercase() + "\" },",
            )
        }
        appendLine("}")
    }
}
