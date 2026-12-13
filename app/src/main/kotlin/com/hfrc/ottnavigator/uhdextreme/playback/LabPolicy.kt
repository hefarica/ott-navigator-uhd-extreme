package com.hfrc.ottnavigator.uhdextreme.playback

import org.json.JSONObject

internal data class LabRule(
    val id: String, val height: Int, val targetMs: Int, val startMs: Int,
    val resumeMs: Int, val denoise: Float, val requestedHeight: Int,
    val network: RefillPlan = RefillPlan(capMs = targetMs),
)

internal data class LabPolicy(val version: String, val rules: Map<String,LabRule>, val values: Int) {
    fun select(height: Int, forced: String): LabRule {
        rules[forced]?.let { return it }
        // Half-step variants describe a different output path, never proof of input quality.
        val id = when {
            height > 2160 -> "P0"
            height > 1080 -> "P1"
            height > 720 -> "P3"
            height > 480 -> "P4"
            else -> "P5"
        }
        return rules.getValue(id)
    }
    companion object {
        val ids = (0..5).flatMap { listOf("P$it","P$it.5") }
        fun parse(bytes: ByteArray): LabPolicy {
            require(bytes.size in 32..4_194_304)
            val text = String(bytes, Charsets.UTF_8).removePrefix("\uFEFF").trim()
            require(text.startsWith("{") && text.endsWith("}"))
            var depth = 0
            var literal = false
            var escaped = false
            text.forEachIndexed { i,c ->
                if (escaped) escaped = false
                else if (literal && c.code == 92) escaped = true
                else if (c == '"') literal = !literal
                else if (!literal) {
                    if (c == '{' || c == '[') depth++
                    if (c == '}' || c == ']') depth--
                    require(depth in 0..48 && (depth != 0 || i == text.lastIndex))
                }
            }
            require(!literal && depth == 0)
            val root = JSONObject(text)
            val version = root.getJSONObject("_meta").getString("version")
            require(version.matches(Regex("[A-Za-z0-9_ .-]{1,100}")))
            val profiles = root.getJSONObject("profiles")
            require(profiles.length() == ids.size)
            val mapped = ids.associateWith { id ->
                val p = profiles.getJSONObject(id)
                require(p.getString("id") == id)
                val b = p.getJSONObject("buffer_policy")
                val policy = b.getJSONObject("policy")
                val output = p.getJSONObject("output_scale")
                val target = b.getJSONObject("effective").getInt("target_s")
                val cap = policy.getInt("cap_s")
                val start = policy.getInt("startup_ms")
                val resume = policy.getInt("resume_ms")
                val sourceHeight = output.getJSONArray("real_source_px").getInt(1)
                val canvas = output.getJSONArray("canvas_px").getInt(1)
                require(target in 3..180 && cap in 3..180 && start in 300..8000 && resume in 500..12000)
                require(sourceHeight in 96..8640 && canvas in 240..8640)
                val params = p.optJSONObject("image_engine")?.optJSONObject("dnr_calibration")
                    ?.optJSONArray("params")?.optString(0).orEmpty()
                val strength = Regex("(?:luma_spatial|nlmeans=s)=([0-9.]+)").find(params)
                    ?.groupValues?.get(1)?.toFloatOrNull() ?: 0f
                val cfg = p.optJSONObject("prefetch_config")
                val effective = b.getJSONObject("effective")
                val count = effective.optInt("prefetch_segments",
                    cfg?.optInt("segments_ahead",cfg.optInt("prefetch_segments",4)) ?: 4)
                val floor = cfg?.optInt("buffer_floor_pct",30) ?: 30
                val restored = cfg?.optInt("recovery_target_pct",80) ?: 80
                val segment = policy.optDouble("segment_duration_s",4.0)
                val minimum = cfg?.optDouble("min_bandwidth_mbps",0.0) ?: 0.0
                require(count in 0..128 && segment in 0.1..60.0 && minimum in 0.0..10000.0)
                require(floor in 1..90 && restored in (floor+1)..100)
                // A TS body has no independently fetchable segments. Translate the look-ahead
                // into a time horizon and a bounded series of reads on the same transport.
                val network = RefillPlan(cap * 1000, count.coerceAtMost(12),
                    (segment * 1000 * count).toInt().coerceIn(3000,24000),
                    (minimum * 1000).toInt(),floor,restored,
                    count > 0 && (cfg?.optBoolean("continuous_prefetch",true) ?: true))
                LabRule(id, sourceHeight, minOf(target,cap)*1000, start, resume,
                    (strength * 0.05f).coerceIn(0f,0.18f), canvas, network)
            }
            // Walk unknown metadata too. Never interpret strings as commands, HTTP headers or URLs.
            fun leaves(v: Any?,depth: Int): Int {
                require(depth <= 48)
                return when (v) {
                    is JSONObject -> v.keys().asSequence().sumOf { leaves(v.opt(it),depth+1) }
                    is org.json.JSONArray -> (0 until v.length()).sumOf { leaves(v.opt(it),depth+1) }
                    else -> 1
                }
            }
            return LabPolicy(version,mapped,leaves(root,0))
        }
    }
}
