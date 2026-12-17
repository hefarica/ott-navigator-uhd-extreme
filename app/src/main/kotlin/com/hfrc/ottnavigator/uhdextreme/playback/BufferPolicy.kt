package com.hfrc.ottnavigator.uhdextreme.playback

import org.json.JSONObject

/** Declarative inputs only. No profile may install headers, change the endpoint or open a second reader. */
internal data class BufferPolicy(
    val targetMs: Int,
    val startupMs: Int,
    val resumeMs: Int,
    val minMs: Int = targetMs * 5 / 8,
    val maxMs: Int = (targetMs * 2).coerceAtMost(180_000),
    val floorPct: Int = 30,
    val recoveryPct: Int = 80,
    val segmentMs: Int = 4_000,
    val prefetchSegments: Int = 6,
    val maxBytes: Int = Int.MAX_VALUE,
    val jitterMs: Int = 4_000,
    val stallMs: Int = 750,
    val fastRetries: Int = 8,
    val floorBps: Long = 1_000_000L,
    val targetBps: Long = 6_500_000L,
    val maxBps: Long = 12_000_000L,
    val continuous: Boolean = true,
    val adaptive: Boolean = true,
    val prediction: Boolean = true,
    val lowLatency: Boolean = false,
    val thresholds: List<Pair<Int,Float>> = emptyList(),
) {
    fun pressure(pct: Int): Float {
        if (!adaptive) return 1f
        var value = if (pct < floorPct) 2f else 1f
        for ((below,multiplier) in thresholds) {
            if (pct < below) value = maxOf(value,multiplier)
        }
        return value.coerceIn(1f,4f)
    }

    companion object {
        // Some original exports encoded only a prefix of an object as text. Extract only
        // complete, delimited numeric pairs. Never deserialize arbitrary nested strings.
        private val pair = Regex(
            """"below_pct"\s*:\s*(\d{1,3})\s*,\s*(?:"action"\s*:\s*"[A-Za-z_]{1,40}"\s*,\s*)?"prefetch_multiplier"\s*:\s*(\d(?:\.\d{1,4})?)\s*[,}]"""
        )
        internal fun levels(text: String): List<Pair<Int,Float>> =
            pair.findAll(text.take(4096)).take(16).map {
                it.groupValues[1].toInt() to it.groupValues[2].toFloat()
            }.filter { it.first in 1..100 && it.second in 1f..4f }.toList()

        private fun levels(p: JSONObject): List<Pair<Int,Float>> {
            val entry = p.opt("buffer_aggression_policy")
            if (entry is String) return levels(entry)
            val items = (entry as? JSONObject)?.optJSONArray("thresholds") ?: return emptyList()
            return (0 until minOf(items.length(),16)).mapNotNull { i ->
                val t = items.optJSONObject(i) ?: return@mapNotNull null
                val below = t.number("below_pct")?.toInt() ?: return@mapNotNull null
                val factor = t.number("prefetch_multiplier")?.toFloat() ?: return@mapNotNull null
                if (below in 1..100 && factor in 1f..4f) below to factor else null
            }
        }

        private fun JSONObject?.number(key: String): Double? =
            this?.opt(key)?.toString()?.takeIf { it.length <= 24 }?.toDoubleOrNull()
                ?.takeIf { it.isFinite() && it >= 0.0 }

        private fun JSONObject?.n(key: String): Int? = number(key)?.toInt()?.takeIf { it > 0 }
        private fun JSONObject?.flag(key: String, fallback: Boolean): Boolean =
            this?.optBoolean(key,fallback) ?: fallback

        fun parse(p: JSONObject, base: Int, start: Int, resume: Int): BufferPolicy {
            val b = p.getJSONObject("buffer_policy")
            val e = b.getJSONObject("effective")
            val policy = b.getJSONObject("policy")
            val d = b.optJSONObject("declared")
            val s = p.optJSONObject("settings")
            val h = p.optJSONObject("hlsjs")
            val f = p.optJSONObject("prefetch_config")
            val floor = (f.n("buffer_floor_pct") ?: s.n("bufferFloorPct") ?: 30).coerceIn(1,90)
            val recovery = (f.n("recovery_target_pct") ?: 80).coerceIn(floor+1,100)
            val segment = (policy.number("segment_duration_s") ?: s.number("segment_duration_s")
                ?: 4.0).times(1000).toInt().coerceIn(250,30_000)
            val segments = (e.n("prefetch_segments") ?: f.n("segments_ahead") ?: s.n("prefetchSegments")
                ?: f.n("prefetch_segments") ?: (base + segment - 1) / segment).coerceIn(1,64)
            val requested = d.n("target_s") ?: s.n("bufferTargetSec") ?: f.n("buffer_target_seconds")
                ?: s.n("buffer_total_ms")?.div(1000) ?: base / 1000
            // cap_s bounds the base, max_ms bounds the short-term adaptive reserve.
            // exo_min_ms may exceed target_ms. It must never become startup pre-roll.
            val maxDeclared = d.n("max_sec") ?: s.n("bufferMaxSec") ?: 180
            val maxMs = minOf(
                e.n("max_ms") ?: h.n("maxMaxBufferLength")?.coerceAtMost(180)?.times(1000)
                    ?: minOf(180,requested)*2000,
                e.n("exo_max_ms") ?: 180_000,
                maxDeclared.coerceAtMost(180)*1000,
            ).coerceIn(base,180_000)
            val cache = d.n("buffer_ms") ?: s.n("networkCachingMs") ?: s.n("buffer")
                ?: s.n("bufferSeconds")?.coerceAtMost(180)?.times(1000)
            val player = d.n("player_buffer_ms") ?: s.n("playerBuffer")
            val minMs = (e.n("min_ms") ?: player ?: cache ?: e.n("exo_min_ms") ?: base*5/8)
                .coerceIn(minOf(resume,base),base)
            val fallbackJitter = maxOf(s.n("buffer_c1_ms") ?: 0,s.n("buffer_c2_ms") ?: 0,segment)
            val bitrate = s.number("bitrate") ?: p.optJSONObject("source_truth").number("declared_bitrate_mbps")
            val floorBps = (s.number("bandwidth_floor") ?: (f.number("min_bandwidth_mbps")
                ?: s.number("bitrate_floor_mbps") ?: 1.0)*1e6).toLong().coerceIn(64_000L,1_000_000_000L)
            val targetBps = (s.number("bandwidth_target") ?: (bitrate ?: 6.5)*1e6).toLong()
                .coerceIn(floorBps,1_000_000_000L)
            val maxBps = (s.number("bandwidth_max")?.toLong() ?: targetBps * 3/2)
                .coerceIn(targetBps,1_000_000_000L)
            return BufferPolicy(
                targetMs = base, startupMs = start, resumeMs = resume,
                minMs = minMs, maxMs = maxMs, floorPct = floor, recoveryPct = recovery,
                segmentMs = segment, prefetchSegments = segments,
                maxBytes = (h.n("maxBufferSize") ?: Int.MAX_VALUE).coerceAtLeast(2*1024*1024),
                jitterMs = (s.n("jitter_max_ms") ?: fallbackJitter).coerceIn(250,60_000),
                stallMs = (h.n("detectStallWithCurrentTimeMs") ?: 750).coerceIn(250,5000),
                fastRetries = (s.n("fragLoadMaxRetry") ?: h.n("fragLoadPolicy_maxNumRetry") ?: 8).coerceIn(1,30),
                floorBps = floorBps, targetBps = targetBps, maxBps = maxBps,
                continuous = f.flag("continuous_prefetch",true), adaptive = f.flag("adaptive_enabled",true),
                prediction = f.flag("ai_prediction_enabled",true),
                lowLatency = policy.flag("low_latency_mode", h.flag("lowLatencyMode",false)),
                thresholds = levels(p),
            )
        }
    }
}
