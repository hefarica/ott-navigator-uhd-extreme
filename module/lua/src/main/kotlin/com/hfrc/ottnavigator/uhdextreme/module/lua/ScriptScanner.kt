package com.hfrc.ottnavigator.uhdextreme.module.lua

/**
 * One forbidden-API finding in a user script.
 *
 * @property ruleId stable rule id (used by tests and logs).
 * @property line the 1-based line the match starts on.
 * @property reason the sentence a person reads.
 */
data class ScanViolation(
    val ruleId: String,
    val line: Int,
    val reason: String,
)

/**
 * Static scan of a user script before it is handed to the Lua host.
 *
 * The sandbox prelude removes the dangerous globals at runtime, but a script that *references*
 * them is rejected outright (`fail closed`): a script relying on `io`, `os`, `require`, `dofile`,
 * `loadfile`, `loadstring`, `package` or `debug` was written for an unconfined host and must not
 * run even if the prelude would stub it. Comments are scanned too: a false positive is safer
 * than a silent gap.
 */
object ScriptScanner {

    private data class Rule(val id: String, val pattern: Regex, val reason: String)

    private val RULES = listOf(
        Rule(
            "io_access",
            Regex("\\bio\\s*[.:]"),
            "the script references the removed 'io' library (direct file access is forbidden)",
        ),
        Rule(
            "os_access",
            Regex("\\bos\\s*[.:]"),
            "the script references the removed 'os' library (process/clock calls are forbidden)",
        ),
        Rule(
            "require_call",
            Regex("\\brequire\\s*\\("),
            "the script calls the removed 'require' (module loading is forbidden)",
        ),
        Rule(
            "dofile_call",
            Regex("\\bdofile\\s*\\("),
            "the script calls the removed 'dofile' (arbitrary code loading is forbidden)",
        ),
        Rule(
            "loadfile_call",
            Regex("\\bloadfile\\s*\\("),
            "the script calls the removed 'loadfile' (arbitrary code loading is forbidden)",
        ),
        Rule(
            "loadstring_call",
            Regex("\\bloadstring\\s*\\("),
            "the script calls the removed 'loadstring' (dynamic code loading is forbidden)",
        ),
        Rule(
            "debug_access",
            Regex("\\bdebug\\s*[.:]"),
            "the script references the removed 'debug' library",
        ),
        Rule(
            "package_access",
            Regex("\\bpackage\\s*[.:]"),
            "the script references the removed 'package' library",
        ),
    )

    /** The rule ids the scanner enforces, in order. */
    val ruleIds: List<String> = RULES.map { it.id }

    /** Every violation in [source]; an empty list means the static scan passed. */
    fun scan(source: String): List<ScanViolation> {
        val violations = mutableListOf<ScanViolation>()
        for ((index, line) in source.lineSequence().withIndex()) {
            for (rule in RULES) {
                if (rule.pattern.containsMatchIn(line)) {
                    violations += ScanViolation(rule.id, index + 1, rule.reason)
                }
            }
        }
        return violations
    }
}
