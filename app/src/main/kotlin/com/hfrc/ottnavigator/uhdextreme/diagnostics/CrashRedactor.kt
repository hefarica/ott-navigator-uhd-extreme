package com.hfrc.ottnavigator.uhdextreme.diagnostics

/**
 * Removes credentials from crash text before it is written to a local report.
 *
 * The app accepts HTTP Xtream panels whose playback URLs contain `user:pass@` and query
 * credentials; an uncaught exception stack can echo them. This is a best-effort textual scrubber
 * for the report, not a security boundary.
 */
object CrashRedactor {

    private val userInfo = Regex("(://[^/\\s:@]+:)[^/\\s@]+@")
    private val xtreamPath = Regex("(/(?:live|movie|series)/)[^/\\s]+/[^/\\s]+")
    private val querySecret = Regex(
        "(?i)([?&](?:username|password|pass|token|api[_-]?key|key)=)[^&\\s]+",
    )
    private val bearer = Regex("(?i)(Authorization\\s*:\\s*Bearer\\s+)\\S+")
    private val urlUserPass = Regex("(?i)(password|pass|username)=\\S+")

    fun redact(text: String): String =
        text
            .replace(userInfo, "$1<redacted>@")
            .replace(xtreamPath, "$1<redacted>/<redacted>")
            .replace(querySecret, "$1<redacted>")
            .replace(bearer, "$1<redacted>")
            .replace(urlUserPass, "$1=<redacted>")
}
