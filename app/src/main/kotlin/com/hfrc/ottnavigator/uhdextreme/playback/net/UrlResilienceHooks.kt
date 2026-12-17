package com.hfrc.ottnavigator.uhdextreme.playback.net

/**
 * Injectable URL recovery points for the resilient data source.
 *
 * Nothing here contains credentials. A 401/403 resolver (token refresh / URL rotation) and a 404
 * resolver (re-resolve a moved stream) return a new absolute URL, or null when they cannot recover.
 * The app wires the resolver from the external-playlist token provider; without a provider the
 * default is an explicit failure rather than a guessed URL.
 */
fun interface ForbiddenUrlResolver {
    fun resolve(currentUrl: String, attempt: Int): String?
}

fun interface NotFoundUrlResolver {
    fun resolve(currentUrl: String, attempt: Int): String?
}

data class UrlResilienceHooks(
    val onForbidden: ForbiddenUrlResolver? = null,
    val onNotFound: NotFoundUrlResolver? = null,
) {
    companion object {
        val NONE: UrlResilienceHooks = UrlResilienceHooks()
    }
}
