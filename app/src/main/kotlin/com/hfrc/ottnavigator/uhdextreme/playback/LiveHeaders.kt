package com.hfrc.ottnavigator.uhdextreme.playback

import org.json.JSONObject

/** The LAB is data, not authority for credentials, byte positions, routing or identity. */
internal object LiveHeaders {
    private val allowed = listOf("Accept","Accept-Language","X-Request-Priority","X-QoS-Priority-Class",
        "X-Bandwidth-Preference","X-Buffer-Strategy","X-Prefetch-Segments","X-Prefetch-Enabled")
    private val media = Regex("""(?:\*|[a-zA-Z0-9.+-]+)/(?:\*|[a-zA-Z0-9.+-]+)(?:;q=[01](?:\.\d{1,3})?)?""")
    private val lang = Regex("""(?:\*|[a-zA-Z]{2,8}(?:-[a-zA-Z0-9]{1,8})*)(?:;q=[01](?:\.\d{1,3})?)?""")
    fun read(profile: JSONObject): Map<String,String> {
        val overrides = profile.optJSONObject("headerOverrides")
        val headers = profile.optJSONObject("headers")
        return allowed.mapNotNull { key ->
            val raw = overrides?.opt(key) ?: headers?.opt(key) ?: return@mapNotNull null
            normalized(key,raw.toString())?.let { key to it }
        }.toMap()
    }

    fun normalized(key: String, value: String): String? {
        if (value.length !in 1..384 || value.any { it.code !in 32..126 }) return null
        val parts = value.split(',').map { it.trim() }
        return when (key) {
            "Accept" -> value.takeIf { parts.all(media::matches) }
            "Accept-Language" -> value.takeIf { parts.all(lang::matches) }
            "X-Prefetch-Segments" -> parts.firstOrNull { it.toIntOrNull() in 1..64 }
            "X-Prefetch-Enabled" -> parts.firstOrNull { it in listOf("true","false","adaptive","auto") }
            "X-Request-Priority","X-QoS-Priority-Class","X-Bandwidth-Preference","X-Buffer-Strategy" ->
                parts.firstOrNull { it in listOf("ultra-high","high","normal","adaptive-predictive","adaptive",
                    "balanced","conservative","unlimited","low") }
            else -> null
        }
    }

    fun build(rule: LabRule?, urgent: Boolean, target: Int): Map<String,String> {
        val result = LinkedHashMap(rule?.headers.orEmpty())
        val b = rule?.buffer
        result["Priority"] = if (urgent) "u=0, i" else "u=2, i"
        result["Cache-Control"] = "no-cache, no-store"
        result["Pragma"] = "no-cache"
        if (b != null) {
            val desired = target.coerceIn(3000,b.maxMs)
            result["X-Buffer-Min"] = minOf(b.minMs,desired).toString()
            result["X-Buffer-Target"] = desired.toString()
            result["X-Buffer-Max"] = b.maxMs.toString()
            result["X-Max-Buffer-Time"] = ((desired+999)/1000).toString()
            result["X-Prefetch-Segments"] = minOf(b.prefetchSegments,
                result["X-Prefetch-Segments"]?.toIntOrNull() ?: b.prefetchSegments).toString()
            if (!b.continuous) result["X-Prefetch-Enabled"] = "false"
            if (!urgent) result["X-Request-Priority"] = "normal"
        }
        return result
    }
}
