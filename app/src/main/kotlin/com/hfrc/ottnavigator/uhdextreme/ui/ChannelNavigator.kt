package com.hfrc.ottnavigator.uhdextreme.ui

import com.hfrc.ottnavigator.uhdextreme.net.XtreamLiveStream
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale

/** No Android dependencies. The search index is built once on the catalogue worker. */
internal object ChannelNavigator {
    const val PAGE = 200
    const val ALL = "builtin:all"
    private val accents = Regex("\\p{M}+")
    private fun clean(text: String): String {
        val lower = text.trim().lowercase(Locale.ROOT)
        return if (lower.all { it.code < 128 }) lower
        else accents.replace(Normalizer.normalize(lower,Normalizer.Form.NFD),"")
    }

    fun provider(base: String, account: String): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(
            (base.trim().trimEnd('/') + '\u0000' + account).toByteArray(Charsets.UTF_8))
        return hash.take(16).joinToString("") { "%02x".format(Locale.ROOT, it.toInt() and 255) }
    }

    fun searchIndex(streams: List<XtreamLiveStream>): Map<Int, String> =
        streams.associate { it.streamId to (it.num.toString() + " " + clean(it.name)) }

    fun filter(streams: List<XtreamLiveStream>, search: Map<Int,String>, query: String): List<XtreamLiveStream> {
        val term = clean(query)
        if (term.isEmpty()) return streams
        return streams.filter { search[it.streamId]?.contains(term) == true }
    }

    /** Fast path for remote repeats. Re-resolve the ID on a refresh or a changed order. */
    fun position(streams: List<XtreamLiveStream>, selectedId: Int?, fallback: Int): Int {
        val current = fallback.coerceIn(0,streams.lastIndex.coerceAtLeast(0))
        if (selectedId == null || streams.getOrNull(current)?.streamId == selectedId) return current
        return streams.indexOfFirst { it.streamId == selectedId }.takeIf { it >= 0 } ?: current
    }

    fun next(start: Int, step: Int, count: Int) =
        if (count <= 0) -1 else ((start + step) % count + count) % count

    fun pageFor(index: Int) = (index.coerceAtLeast(0) / PAGE + 1) * PAGE
    fun loaded(count: Int, requested: Int, selected: Int) = minOf(count,maxOf(requested,pageFor(selected)))
}
