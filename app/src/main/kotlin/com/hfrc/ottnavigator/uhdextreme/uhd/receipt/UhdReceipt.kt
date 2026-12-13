package com.hfrc.ottnavigator.uhdextreme.uhd.receipt

import com.hfrc.ottnavigator.uhdextreme.net.IngestException
import com.hfrc.ottnavigator.uhdextreme.net.Json
import com.hfrc.ottnavigator.uhdextreme.net.JsonValue
import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.ActiveRegion
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresentationPath
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresented
import java.security.MessageDigest
import java.util.Locale

/** Receipt state. A 4K canvas alone never accredits anything. */
enum class UhdReceiptState {
    UNTESTED,
    TESTED,
    PASS,
    HOMOLOGATED,
    N_D,
    BLOCKED,
}

/** Observed HWC composition type for the video layer. */
enum class UhdHwcCompositionType {
    SIDEBAND,
    DEVICE,
    CLIENT,
}

/** The only accepted reconstruction method for pixel evidence. */
enum class UhdReconstructionMethod {
    GL_READBACK,
}

/** APK ART/AOT state observed for this receipt; legacy receipts leave it null. */
enum class UhdAotState {
    VERIFY,
    SPEED_PROFILE,
    SPEED,
    AOT_UNAVAILABLE,
}

data class UhdReceiptProfile(
    val profile: String,
    val model: String,
    val version: String,
    val params: Map<String, String> = emptyMap(),
)

data class UhdCostStats(
    val p50Ms: Double?,
    val p95Ms: Double?,
    val source: String,
) {
    init {
        require(p50Ms == null || p50Ms >= 0.0) { "cost p50 must not be negative" }
        require(p95Ms == null || p95Ms >= 0.0) { "cost p95 must not be negative" }
        require(source.isNotBlank()) { "cost source is mandatory" }
    }
}

data class UhdApkIdentity(
    val sha256: String,
    val flavor: String,
    val abi: String,
    val signed: Boolean,
) {
    init {
        require(SHA256.matches(sha256)) { "apk_sha256 must be 64 lowercase hex chars" }
        require(flavor.isNotBlank()) { "apk_flavor is mandatory" }
        require(abi.isNotBlank()) { "apk_abi is mandatory" }
    }

    private companion object {
        val SHA256 = Regex("[0-9a-f]{64}")
    }
}

/**
 * UhdReceipt v2: observed facts, not intent.
 *
 * Differences from v1:
 * - `schema_version=2` and a strict parser ([parse]) that rejects unknown fields, duplicate keys
 *   and wrong types;
 * - `tunnel_engaged` and `hwc_composition_type` are observed fields; a TUNNEL PASS with a
 *   non-SIDEBAND layer or `tunnel_engaged=false` is downgraded to TESTED/TUNNEL_NOT_ENGAGED;
 * - drops/PTS/cost/distance are nullable; null is absence, never `-1`;
 * - distance_required_m is derived from presented_size (1080 -> 2.0 m, 1440 -> 2.0 m,
 *   2160 -> 2.5 m, below 1080 -> N/D) and distance_measured_m must match it;
 * - PASS/HOMOLOGATED require GL_READBACK reconstruction, artifact dimensions equal to the canvas,
 *   an artifact hash, a canonical chain hash and an identified APK;
 * - HOMOLOGATED requires >= 7200 s, >= 20 zaps and thresholds passed;
 * - BLOCKED requires an owner and a review date.
 */
data class UhdReceipt(
    val state: UhdReceiptState = UhdReceiptState.UNTESTED,
    /** True for a debuggable APK, false for a release/non-debuggable build; null = legacy. */
    val debugBuild: Boolean? = null,
    /** Observed ART/AOT mode; null = legacy receipt. */
    val aotState: UhdAotState? = null,
    val profile: UhdReceiptProfile? = null,
    val presentationPath: UhdPresentationPath? = null,
    val presented: UhdPresented? = null,
    val canvas: UhdPresented? = null,
    val canvasLimited: Boolean? = null,
    val canvasLimitedCause: String? = null,
    val activeRegion: ActiveRegion? = null,
    val tunnelEngaged: Boolean? = null,
    val hwcCompositionType: UhdHwcCompositionType? = null,
    val ptsUs: Long? = null,
    val drops: Long? = null,
    val cost: UhdCostStats? = null,
    val chainHash: String? = null,
    val reconstructionMethod: UhdReconstructionMethod? = null,
    val artifactWidth: Int? = null,
    val artifactHeight: Int? = null,
    val artifactHash: String? = null,
    val capture: String? = null,
    val captureKind: String? = null,
    val viewingDistanceMeasuredM: Double? = null,
    val apk: UhdApkIdentity? = null,
    val sessionDurationS: Long? = null,
    val zapCount: Int? = null,
    val thresholdsPassed: Boolean? = null,
    val blockedOwner: String? = null,
    val blockedReviewDate: String? = null,
    val regions: Map<String, ActiveRegion> = emptyMap(),
) {
    init {
        require(ptsUs == null || ptsUs >= 0L) { "PTS must not be negative" }
        require(drops == null || drops >= 0L) { "drops must not be negative" }
        require(cost == null || cost.p50Ms == null || cost.p50Ms >= 0.0) {
            "cost p50 must not be negative"
        }
        require(cost == null || cost.p95Ms == null || cost.p95Ms >= 0.0) {
            "cost p95 must not be negative"
        }
        require(viewingDistanceMeasuredM == null || viewingDistanceMeasuredM >= 0.0) {
            "distance must not be negative"
        }
        require(sessionDurationS == null || sessionDurationS >= 0L) {
            "session duration must not be negative"
        }
        require(zapCount == null || zapCount >= 0) { "zap count must not be negative" }
        require(artifactWidth == null || artifactWidth > 0) { "artifact width must be positive" }
        require(artifactHeight == null || artifactHeight > 0) { "artifact height must be positive" }
        require(artifactHash == null || artifactHash.isNotBlank()) { "artifact hash must not be blank" }
        require(chainHash == null || SHA256.matches(chainHash)) {
            "chain_hash must be 64 lowercase hex chars (canonical hash)"
        }
        require(canvasLimited != true || !canvasLimitedCause.isNullOrBlank()) {
            "canvas_limited=true requires a cause"
        }
        if (state == UhdReceiptState.BLOCKED) {
            require(!blockedOwner.isNullOrBlank()) { "BLOCKED requires blocked_owner" }
            require(!blockedReviewDate.isNullOrBlank()) { "BLOCKED requires blocked_review_date" }
        }
    }

    /** The required distance for the presented size; null means N/D (below 1080p). */
    val distanceRequiredM: Double? = presented?.let { value ->
        when {
            value.height >= 2160 -> 2.5
            value.height >= 1080 -> 2.0
            else -> null
        }
    }

    /** True when a measured distance is present and differs from the derived requirement. */
    val distanceMismatch: Boolean
        get() {
            val required = distanceRequiredM ?: return false
            val measured = viewingDistanceMeasuredM ?: return false
            return kotlin.math.abs(required - measured) > DISTANCE_EPSILON
        }

    /** The tunnel PASS rule: SIDEBAND layer and tunnel_engaged != false. */
    private val tunnelPassRejected: Boolean
        get() = (state == UhdReceiptState.PASS || state == UhdReceiptState.HOMOLOGATED) &&
            presentationPath == UhdPresentationPath.TUNNEL &&
            (hwcCompositionType != UhdHwcCompositionType.SIDEBAND || tunnelEngaged == false)

    /** Evidence required for PASS/HOMOLOGATED; TESTED may legitimately have null metrics. */
    val missingFields: List<String> = buildList {
        if (state != UhdReceiptState.PASS && state != UhdReceiptState.HOMOLOGATED) return@buildList
        if (debugBuild == null) add("debug_build")
        if (aotState == null) add("aot_state")
        if (profile == null) add("profile")
        if (presentationPath == null) add("presentation_path")
        if (presented == null) add("presented_size")
        if (canvas == null) add("canvas")
        if (canvasLimited == null) add("canvas_limited")
        if (activeRegion == null) add("active_region")
        if (chainHash.isNullOrBlank()) add("chain_hash")
        if (reconstructionMethod != UhdReconstructionMethod.GL_READBACK) add("reconstruction_method")
        if (artifactWidth == null) add("artifact_width")
        if (artifactHeight == null) add("artifact_height")
        if (artifactWidth != null && canvas != null && artifactWidth != canvas.width) {
            add("artifact_width_mismatch")
        }
        if (artifactHeight != null && canvas != null && artifactHeight != canvas.height) {
            add("artifact_height_mismatch")
        }
        if (artifactHash.isNullOrBlank()) add("artifact_hash")
        if (apk == null) add("apk")
        if (distanceRequiredM == null) add("distance_required_m")
        if (viewingDistanceMeasuredM == null) add("distance_measured_m")
        if (distanceMismatch) add("distance_mismatch")
        if (state == UhdReceiptState.HOMOLOGATED) {
            if (sessionDurationS == null || sessionDurationS < 7200L) add("session_duration_s")
            if (zapCount == null || zapCount < 20) add("zap_count")
            if (thresholdsPassed != true) add("thresholds_passed")
        }
    }

    /** The state the observed facts support; never inferred from canvas alone. */
    val effectiveState: UhdReceiptState by lazy {
        when (state) {
            UhdReceiptState.BLOCKED -> UhdReceiptState.BLOCKED
            UhdReceiptState.UNTESTED -> UhdReceiptState.UNTESTED
            UhdReceiptState.TESTED -> UhdReceiptState.TESTED
            UhdReceiptState.PASS, UhdReceiptState.HOMOLOGATED -> when {
                tunnelPassRejected -> UhdReceiptState.TESTED
                missingFields.isNotEmpty() -> UhdReceiptState.N_D
                else -> state
            }
            UhdReceiptState.N_D -> UhdReceiptState.N_D
        }
    }

    /** Why a requested PASS/HOMOLOGATED was downgraded, or null when it was not. */
    val rejectionCause: String? by lazy {
        when {
            state != UhdReceiptState.PASS && state != UhdReceiptState.HOMOLOGATED -> null
            tunnelPassRejected -> "TUNNEL_NOT_ENGAGED"
            missingFields.isNotEmpty() -> "INCOMPLETE: " + missingFields.joinToString(",")
            else -> null
        }
    }

    val accreditsPresentation: Boolean
        get() = effectiveState == UhdReceiptState.PASS ||
            effectiveState == UhdReceiptState.HOMOLOGATED

    /** Stable canonical JSON: schema_version first, then a fixed key order, sorted nested maps. */
    fun toJson(): String = buildString(2048) {
        append('{')
        appendField("schema_version", "2", first = true)
        appendField("state", quoted(effectiveState.name))
        appendField("requested_state", quoted(state.name))
        appendField("rejection_cause", stringOrNull(rejectionCause))
        appendField("debug_build", boolean(debugBuild))
        appendField("aot_state", quoted(aotState?.name))
        appendField("profile", quoted(profile?.profile))
        appendField("model", quoted(profile?.model))
        appendField("version", quoted(profile?.version))
        appendField("params", stringMap(profile?.params.orEmpty()))
        appendField("presentation_path", quoted(presentationPath?.name))
        appendField("presented_size", size(presented))
        appendField("canvas", size(canvas))
        appendField("canvas_limited", boolean(canvasLimited))
        appendField("canvas_limited_cause", stringOrNull(canvasLimitedCause))
        appendField("active_region", region(activeRegion))
        appendField("tunnel_engaged", boolean(tunnelEngaged))
        appendField("hwc_composition_type", quoted(hwcCompositionType?.name))
        appendField("pts_us", number(ptsUs))
        appendField("drops", number(drops))
        appendField("cost_ms_p50", decimal(cost?.p50Ms))
        appendField("cost_ms_p95", decimal(cost?.p95Ms))
        appendField("cost_source", stringOrNull(cost?.source))
        appendField("chain_hash", stringOrNull(chainHash))
        appendField("reconstruction_method", quoted(reconstructionMethod?.name))
        appendField("artifact_width", number(artifactWidth?.toLong()))
        appendField("artifact_height", number(artifactHeight?.toLong()))
        appendField("artifact_hash", stringOrNull(artifactHash))
        appendField("capture", stringOrNull(capture))
        appendField("capture_kind", stringOrNull(captureKind))
        appendField("distance_required_m", decimal(distanceRequiredM))
        appendField("distance_measured_m", decimal(viewingDistanceMeasuredM))
        appendField("apk_sha256", stringOrNull(apk?.sha256))
        appendField("apk_flavor", stringOrNull(apk?.flavor))
        appendField("apk_abi", stringOrNull(apk?.abi))
        appendField("apk_signed", boolean(apk?.signed))
        appendField("session_duration_s", number(sessionDurationS))
        appendField("zap_count", number(zapCount?.toLong()))
        appendField("thresholds_passed", boolean(thresholdsPassed))
        appendField("blocked_owner", stringOrNull(blockedOwner))
        appendField("blocked_review_date", stringOrNull(blockedReviewDate))
        appendField("regions", regionsJson(regions))
        appendField("missing_fields", stringList(missingFields))
        append('}')
    }

    override fun toString(): String = toJson()

    private fun StringBuilder.appendField(name: String, json: String, first: Boolean = false) {
        if (!first) append(',')
        append(quoted(name)).append(':').append(json)
    }

    private fun quoted(value: String?): String = if (value == null) "null" else "\"" + escape(value) + "\""
    private fun stringOrNull(value: String?): String = quoted(value)
    private fun boolean(value: Boolean?): String = value?.toString() ?: "null"
    private fun number(value: Long?): String = value?.toString() ?: "null"
    private fun decimal(value: Double?): String =
        value?.let { String.format(Locale.ROOT, "%.6f", it) } ?: "null"

    private fun size(value: UhdPresented?): String =
        value?.let { "[" + it.width + "," + it.height + "]" } ?: "null"

    private fun region(value: ActiveRegion?): String =
        value?.let { "[" + it.x + "," + it.y + "," + it.width + "," + it.height + "]" } ?: "null"

    private fun stringList(values: List<String>): String =
        values.joinToString(",", prefix = "[", postfix = "]") { quoted(it) }

    private fun stringMap(values: Map<String, String>): String =
        values.toSortedMap().entries.joinToString(",", prefix = "{", postfix = "}") { (key, value) ->
            quoted(key) + ":" + quoted(value)
        }

    private fun regionsJson(values: Map<String, ActiveRegion>): String =
        values.toSortedMap().entries.joinToString(",", prefix = "{", postfix = "}") { (key, value) ->
            quoted(key) + ":" + region(value)
        }

    private fun escape(value: String): String = buildString(value.length + 2) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n', '\r', '\t' -> append(' ')
                else -> if (ch.code < 0x20) append(' ') else append(ch)
            }
        }
    }

    companion object {
        const val SCHEMA_VERSION: Int = 2
        private const val DISTANCE_EPSILON = 1.0e-6
        private val SHA256 = Regex("[0-9a-f]{64}")
        private val VOLATILE_CHAIN_KEYS = setOf(
            "timestamp", "time", "path", "url", "file", "mtime", "created_at", "updated_at",
        )

        /** Strict parser: unknown top-level/nested field, duplicate key or wrong type is an error. */
        fun parse(text: String): UhdReceipt {
            val root = try {
                Json.parse(text)
            } catch (t: IngestException) {
                throw IllegalArgumentException("invalid receipt JSON: " + t.message, t)
            }
            val obj = root as? JsonValue.Obj
                ?: throw IllegalArgumentException("receipt JSON must be an object")
            val fields = obj.fields
            val allowed = setOf(
                "schema_version", "state", "requested_state", "rejection_cause",
                "debug_build", "aot_state",
                "profile", "model", "version", "params", "presentation_path",
                "presented_size", "canvas", "canvas_limited", "canvas_limited_cause",
                "active_region", "tunnel_engaged", "hwc_composition_type", "pts_us", "drops",
                "cost_ms_p50", "cost_ms_p95", "cost_source", "chain_hash",
                "reconstruction_method", "artifact_width", "artifact_height", "artifact_hash",
                "capture", "capture_kind", "distance_required_m", "distance_measured_m",
                "apk_sha256", "apk_flavor", "apk_abi", "apk_signed", "session_duration_s",
                "zap_count", "thresholds_passed", "blocked_owner", "blocked_review_date",
                "regions", "missing_fields", "effective_state",
            )
            val unknown = fields.keys - allowed
            require(unknown.isEmpty()) { "unknown receipt field(s): " + unknown.sorted().joinToString(",") }

            val schema = int(fields, "schema_version")
            require(schema == SCHEMA_VERSION) { "schema_version must be $SCHEMA_VERSION, got $schema" }
            // `requested_state` preserves the declared run when `state` is the computed effective
            // value (e.g. a PASS downgraded to TESTED/TUNNEL_NOT_ENGAGED). Without it the receipt
            // would lose the reason it was reviewed.
            val declared = fields["requested_state"]?.let { raw ->
                val value = (raw as? JsonValue.Str)?.value
                    ?: throw IllegalArgumentException("requested_state must be a string")
                UhdReceiptState.entries.firstOrNull { it.name == value }
                    ?: throw IllegalArgumentException("unknown requested_state " + value)
            } ?: state(fields, "state")
            val profile = profile(fields)
            val cost = cost(fields)
            val apk = apk(fields)
            val receipt = UhdReceipt(
                state = declared,
                debugBuild = boolOrNull(fields, "debug_build"),
                aotState = aotState(fields),
                profile = profile,
                presentationPath = presentationPath(fields),
                presented = size(fields, "presented_size"),
                canvas = size(fields, "canvas"),
                canvasLimited = boolOrNull(fields, "canvas_limited"),
                canvasLimitedCause = stringOrNull(fields, "canvas_limited_cause"),
                activeRegion = region(fields, "active_region"),
                tunnelEngaged = boolOrNull(fields, "tunnel_engaged"),
                hwcCompositionType = hwc(fields),
                ptsUs = longOrNull(fields, "pts_us"),
                drops = longOrNull(fields, "drops"),
                cost = cost,
                chainHash = stringOrNull(fields, "chain_hash"),
                reconstructionMethod = reconstruction(fields),
                artifactWidth = intOrNull(fields, "artifact_width"),
                artifactHeight = intOrNull(fields, "artifact_height"),
                artifactHash = stringOrNull(fields, "artifact_hash"),
                capture = stringOrNull(fields, "capture"),
                captureKind = stringOrNull(fields, "capture_kind"),
                viewingDistanceMeasuredM = doubleOrNull(fields, "distance_measured_m"),
                apk = apk,
                sessionDurationS = longOrNull(fields, "session_duration_s"),
                zapCount = intOrNull(fields, "zap_count"),
                thresholdsPassed = boolOrNull(fields, "thresholds_passed"),
                blockedOwner = stringOrNull(fields, "blocked_owner"),
                blockedReviewDate = stringOrNull(fields, "blocked_review_date"),
                regions = regions(fields),
            )
            // If the document carries a claimed required distance or missing list, it must match
            // the derived facts. This prevents a parser caller from accepting a forged receipt.
            fields["distance_required_m"]?.takeUnless { it is JsonValue.Null }?.let { raw ->
                val value = double(raw, "distance_required_m")
                require(receipt.distanceRequiredM != null && value == receipt.distanceRequiredM) {
                    "distance_required_m does not match presented_size"
                }
            }
            fields["missing_fields"]?.let { raw ->
                val list = stringArray(raw, "missing_fields")
                require(list == receipt.missingFields) {
                    "missing_fields does not match computed evidence"
                }
            }
            fields["effective_state"]?.let { raw ->
                val claimed = when (raw) {
                    is JsonValue.Str -> UhdReceiptState.entries.firstOrNull { it.name == raw.value }
                        ?: throw IllegalArgumentException("unknown effective_state")
                    else -> throw IllegalArgumentException("effective_state must be a string")
                }
                require(claimed == receipt.effectiveState) {
                    "effective_state does not match computed state"
                }
            }
            return receipt
        }

        // ---- strict field helpers ----
        private fun state(fields: Map<String, JsonValue>, name: String): UhdReceiptState {
            val value = fields[name] as? JsonValue.Str
                ?: throw IllegalArgumentException(name + " must be a string")
            return UhdReceiptState.entries.firstOrNull { it.name == value.value }
                ?: throw IllegalArgumentException("unknown state " + value.value)
        }

        private fun int(fields: Map<String, JsonValue>, name: String): Int =
            intValue(fields[name] ?: throw IllegalArgumentException("missing " + name), name)

        private fun intOrNull(fields: Map<String, JsonValue>, name: String): Int? {
            val value = fields[name] ?: return null
            if (value is JsonValue.Null) return null
            return intValue(value, name)
        }

        private fun longOrNull(fields: Map<String, JsonValue>, name: String): Long? {
            val value = fields[name] ?: return null
            if (value is JsonValue.Null) return null
            val num = value as? JsonValue.Num ?: throw IllegalArgumentException(name + " must be a number")
            return num.raw.toLongOrNull() ?: throw IllegalArgumentException(name + " must be an integer")
        }

        private fun doubleOrNull(fields: Map<String, JsonValue>, name: String): Double? {
            val value = fields[name] ?: return null
            if (value is JsonValue.Null) return null
            return double(value, name)
        }

        private fun double(value: JsonValue, name: String): Double {
            val num = value as? JsonValue.Num ?: throw IllegalArgumentException(name + " must be a number")
            return num.raw.toDoubleOrNull() ?: throw IllegalArgumentException(name + " is not a number")
        }

        private fun intValue(value: JsonValue, name: String): Int {
            val num = value as? JsonValue.Num ?: throw IllegalArgumentException(name + " must be a number")
            return num.raw.toIntOrNull() ?: throw IllegalArgumentException(name + " must be an integer")
        }

        private fun boolOrNull(fields: Map<String, JsonValue>, name: String): Boolean? {
            val value = fields[name] ?: return null
            if (value is JsonValue.Null) return null
            return (value as? JsonValue.Bool)?.value
                ?: throw IllegalArgumentException(name + " must be a boolean")
        }

        private fun stringOrNull(fields: Map<String, JsonValue>, name: String): String? {
            val value = fields[name] ?: return null
            if (value is JsonValue.Null) return null
            return (value as? JsonValue.Str)?.value
                ?: throw IllegalArgumentException(name + " must be a string")
        }

        private fun size(fields: Map<String, JsonValue>, name: String): UhdPresented? {
            val value = fields[name] ?: return null
            if (value is JsonValue.Null) return null
            val arr = value as? JsonValue.Arr ?: throw IllegalArgumentException(name + " must be an array")
            require(arr.items.size == 2) { name + " must have two integers" }
            return UhdPresented(intValue(arr.items[0], name), intValue(arr.items[1], name))
        }

        private fun region(fields: Map<String, JsonValue>, name: String): ActiveRegion? {
            val value = fields[name] ?: return null
            if (value is JsonValue.Null) return null
            val arr = value as? JsonValue.Arr ?: throw IllegalArgumentException(name + " must be an array")
            require(arr.items.size == 4) { name + " must have four integers" }
            return ActiveRegion(
                intValue(arr.items[0], name),
                intValue(arr.items[1], name),
                intValue(arr.items[2], name),
                intValue(arr.items[3], name),
            )
        }

        private fun presentationPath(fields: Map<String, JsonValue>): UhdPresentationPath? {
            val value = stringOrNull(fields, "presentation_path") ?: return null
            return UhdPresentationPath.entries.firstOrNull { it.name == value }
                ?: throw IllegalArgumentException("unknown presentation_path " + value)
        }

        private fun hwc(fields: Map<String, JsonValue>): UhdHwcCompositionType? {
            val value = stringOrNull(fields, "hwc_composition_type") ?: return null
            return UhdHwcCompositionType.entries.firstOrNull { it.name == value }
                ?: throw IllegalArgumentException("unknown hwc_composition_type " + value)
        }

        private fun reconstruction(fields: Map<String, JsonValue>): UhdReconstructionMethod? {
            val value = stringOrNull(fields, "reconstruction_method") ?: return null
            return UhdReconstructionMethod.entries.firstOrNull { it.name == value }
                ?: throw IllegalArgumentException("unknown reconstruction_method " + value)
        }

        private fun aotState(fields: Map<String, JsonValue>): UhdAotState? {
            val value = stringOrNull(fields, "aot_state") ?: return null
            return UhdAotState.entries.firstOrNull { it.name == value }
                ?: throw IllegalArgumentException("unknown aot_state " + value)
        }

        private fun profile(fields: Map<String, JsonValue>): UhdReceiptProfile? {
            val profile = stringOrNull(fields, "profile")
            val model = stringOrNull(fields, "model")
            val version = stringOrNull(fields, "version")
            val params = fields["params"]?.let { raw ->
                if (raw is JsonValue.Null) emptyMap()
                else {
                    val obj = raw as? JsonValue.Obj ?: throw IllegalArgumentException("params must be an object")
                    obj.fields.mapValues { (key, value) ->
                        (value as? JsonValue.Str)?.value
                            ?: throw IllegalArgumentException("params." + key + " must be a string")
                    }
                }
            } ?: emptyMap()
            if (profile == null && model == null && version == null && params.isEmpty()) return null
            require(!profile.isNullOrBlank() && !model.isNullOrBlank() && !version.isNullOrBlank()) {
                "profile/model/version must all be present together"
            }
            return UhdReceiptProfile(profile!!, model!!, version!!, params)
        }

        private fun cost(fields: Map<String, JsonValue>): UhdCostStats? {
            val p50 = doubleOrNull(fields, "cost_ms_p50")
            val p95 = doubleOrNull(fields, "cost_ms_p95")
            val source = stringOrNull(fields, "cost_source")
            if (p50 == null && p95 == null && source == null) return null
            require(p50 != null || p95 != null) { "cost has no p50/p95" }
            require(!source.isNullOrBlank()) { "cost_source is mandatory when cost is present" }
            return UhdCostStats(p50, p95, source!!)
        }

        private fun apk(fields: Map<String, JsonValue>): UhdApkIdentity? {
            val sha = stringOrNull(fields, "apk_sha256")
            val flavor = stringOrNull(fields, "apk_flavor")
            val abi = stringOrNull(fields, "apk_abi")
            val signed = boolOrNull(fields, "apk_signed")
            if (sha == null && flavor == null && abi == null && signed == null) return null
            require(!sha.isNullOrBlank() && !flavor.isNullOrBlank() && !abi.isNullOrBlank() && signed != null) {
                "apk_sha256/apk_flavor/apk_abi/apk_signed must all be present together"
            }
            return UhdApkIdentity(sha!!, flavor!!, abi!!, signed!!)
        }

        private fun regions(fields: Map<String, JsonValue>): Map<String, ActiveRegion> {
            val raw = fields["regions"] ?: return emptyMap()
            if (raw is JsonValue.Null) return emptyMap()
            val obj = raw as? JsonValue.Obj ?: throw IllegalArgumentException("regions must be an object")
            return obj.fields.mapValues { (key, value) ->
                val arr = value as? JsonValue.Arr ?: throw IllegalArgumentException("regions." + key + " must be an array")
                require(arr.items.size == 4) { "regions." + key + " must have four integers" }
                ActiveRegion(
                    intValue(arr.items[0], "regions." + key),
                    intValue(arr.items[1], "regions." + key),
                    intValue(arr.items[2], "regions." + key),
                    intValue(arr.items[3], "regions." + key),
                )
            }
        }

        private fun stringArray(value: JsonValue, name: String): List<String> {
            val arr = value as? JsonValue.Arr ?: throw IllegalArgumentException(name + " must be an array")
            return arr.items.map { item ->
                (item as? JsonValue.Str)?.value ?: throw IllegalArgumentException(name + " items must be strings")
            }
        }
    }
}

/**
 * Canonical chain hash input. Keys are sorted, floats use `Locale.ROOT` + `%.6f`, and volatile
 * keys (timestamps, paths, URLs, files) are excluded so the same chain always hashes identically.
 */
object UhdChainHash {
    private val volatileKeys = setOf(
        "timestamp", "time", "path", "url", "file", "mtime", "created_at", "updated_at",
    )

    fun canonicalize(fields: Map<String, Any?>): String {
        val out = StringBuilder()
        appendMap(out, fields)
        return out.toString()
    }

    fun sha256(fields: Map<String, Any?>): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(canonicalize(fields).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    private fun appendMap(out: StringBuilder, fields: Map<String, Any?>) {
        out.append('{')
        val entries = fields.entries
            .filterNot { volatileKeys.contains(it.key.lowercase(Locale.ROOT)) }
            .sortedBy { it.key }
        entries.forEachIndexed { index, entry ->
            if (index > 0) out.append(',')
            out.append(quote(entry.key)).append(':')
            appendValue(out, entry.value)
        }
        out.append('}')
    }

    private fun appendValue(out: StringBuilder, value: Any?) {
        when (value) {
            null -> out.append("null")
            is String -> out.append(quote(value))
            is Boolean -> out.append(value)
            is Int, is Long, is Short, is Byte -> out.append(value.toString())
            is Float -> out.append(String.format(Locale.ROOT, "%.6f", value))
            is Double -> out.append(String.format(Locale.ROOT, "%.6f", value))
            is Map<*, *> -> {
                val map = LinkedHashMap<String, Any?>()
                for ((key, item) in value) {
                    require(key is String) { "chain map keys must be strings" }
                    map[key] = item
                }
                appendMap(out, map)
            }
            is List<*> -> {
                out.append('[')
                value.forEachIndexed { index, item ->
                    if (index > 0) out.append(',')
                    appendValue(out, item)
                }
                out.append(']')
            }
            else -> throw IllegalArgumentException("unsupported chain value type: " + value.javaClass.name)
        }
    }

    private fun quote(value: String): String = buildString(value.length + 2) {
        append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) append(' ') else append(ch)
            }
        }
        append('"')
    }
}
