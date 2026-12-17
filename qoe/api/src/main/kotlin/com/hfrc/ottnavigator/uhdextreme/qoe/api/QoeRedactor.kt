package com.hfrc.ottnavigator.uhdextreme.qoe.api

/**
 * Credential redaction for anything that could reach a QoE event.
 *
 * The QoE contract is explicit: never emit a URL with user and password; it is redacted before
 * emission, and event types only carry an asset name and metadata (no URL, MAC address, IP
 * address or device identifier).
 *
 * Two layers are provided:
 * - [redactUrl] / [redactCredentials] strip the `user:password@` userinfo of any URL (and the
 *   common credential query parameters), keeping the rest of the URL intact.
 * - [safeAssetName] goes further for the one free-text field the event model has: when the
 *   caller only has a URL it returns the last path segment (or the host when the path is empty)
 *   and never the credentials.
 *
 * This object has no platform dependency; it is pure Kotlin/JVM.
 */
object QoeRedactor {

    /** `scheme://user:password@` -> `scheme://`, for every URL embedded in the text. */
    private val URL_USERINFO = Regex("([A-Za-z][A-Za-z0-9+.\\-]*://)[^/@\\s]+@")

    /** Common credential-carrying query parameters: `?username=x&password=y`. */
    private val QUERY_CREDENTIALS = Regex(
        "(?i)([?&](?:user|username|pass|password|token|auth)=)[^&#\\s]+",
    )

    /** Anything that starts like an absolute URL. */
    private val URL_LIKE = Regex("^[A-Za-z][A-Za-z0-9+.\\-]*://")

    private const val REDACTED = "REDACTED"

    /**
     * Removes the `user:password@` userinfo (and credential query parameters) from [url],
     * leaving the scheme, host, port, path, query and fragment intact.
     */
    fun redactUrl(url: String): String = redactCredentials(url)

    /**
     * Removes credentials from every URL-looking token in [text]: userinfo first, then the
     * common credential query parameters. Text without a URL is returned unchanged.
     */
    fun redactCredentials(text: String): String {
        val withoutUserInfo = URL_USERINFO.replace(text) { match -> match.groupValues[1] }
        return QUERY_CREDENTIALS.replace(withoutUserInfo) { match -> match.groupValues[1] + REDACTED }
    }

    /** Whether [text] contains userinfo or a credential query parameter of a URL. */
    fun containsCredentials(text: String): Boolean =
        URL_USERINFO.containsMatchIn(text) || QUERY_CREDENTIALS.containsMatchIn(text)

    /**
     * The safe value for [ContentMeta.assetName].
     *
     * A human-readable name is returned unchanged (after credential redaction). A URL is
     * reduced to its last path segment, or to its host when it has no path segment, so the
     * event never carries a URL or its credentials.
     */
    fun safeAssetName(raw: String): String {
        val redacted = redactCredentials(raw).trim()
        if (!URL_LIKE.containsMatchIn(redacted)) return redacted
        val afterScheme = redacted.substringAfter("://")
        val path = afterScheme.substringAfter('/', missingDelimiterValue = "")
        val lastSegment = path
            .substringBefore('?')
            .substringBefore('#')
            .trimEnd('/')
            .substringAfterLast('/')
        if (lastSegment.isNotBlank()) return lastSegment
        return afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
    }
}
