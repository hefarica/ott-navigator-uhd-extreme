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

/** How the presented pixels were reconstructed for evidence. */
enum class UhdReconstructionMethod {
    GL_READBACK,
    PANEL_CAPTURE,
    HDMI_CAPTURE,
}

/** Source of a drops counter; a drops value is only accredited with its source. */
enum class UhdDropsSource {
    RENDERER,
    HWC,
}

/** Observed display mode from the compositor: mActiveModeId plus its refresh rate. */
data class UhdDisplayMode(
    val activeModeId: String,
    val refreshHz: Double,
) {
    init {
        require(activeModeId.isNotBlank()) { "mActiveModeId must not be blank" }
        require(refreshHz > 0.0) { "refresh_hz must be positive" }
    }
}

/** APK ART/AOT state observed for this receipt; legacy receipts leave it null. */
enum class UhdAotState {
    VERIFY,
    SPEED_PROFILE,
    SPEED,
    AOT_UNAVAILABLE,
}

/** Observed AOT status in a `dumpsys package dexopt` block for one ABI. */
enum class UhdAotStatusObserved(val wire: String) {
    VERIFY("verify"),
    SPEED_PROFILE("speed-profile"),
    SPEED("speed"),
    ;

    companion object {
        fun fromWire(value: String): UhdAotStatusObserved? = entries.firstOrNull { it.wire == value }
    }
}

/** Why an AOT_UNAVAILABLE declaration is legitimate despite an observed verify status. */
enum class UhdAotUnavailableCause {
    DEBUGGABLE,
    ROM_FORCED,
}

/** Stable hash of the exact dexopt evidence block a receipt cites. */
object UhdAotEvidence {
    fun sha256(block: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(block.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }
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
 * UhdReceipt v4: observed facts, not intent.
 *
 * v4 makes a SIDEBAND tunnel reconstructible without a false GL readback:
 * - ReconstructionMethod is GL_READBACK, PANEL_CAPTURE or HDMI_CAPTURE;
 * - TUNNEL requires PANEL_CAPTURE/HDMI_CAPTURE (GL_READBACK is invalid), capture device,
 *   distance, resolution and file hash, plane bounds and display mode; chain_hash may be null;
 * - GL_CHAIN/FALLBACK_GL require GL_READBACK and a non-null chain_hash;
 * - drops are only accredited with a RENDERER/HWC source; hwc_missed_frames is optional N/D.
 *
 * v3 rules retained: observed AOT status/evidence, AOT_UNAVAILABLE cause, release-only PASS,
 * debug_build mandatory for schema >= 3. v2 rules retained: tunnel/HWC, nullable metrics without
 * -1, derived distance, artifact identity for GL, canonical chain hash, APK identity, HOMOLOGATED
 * thresholds and BLOCKED owner/review-date.
 */
data class UhdReceipt(
    val state: UhdReceiptState = UhdReceiptState.UNTESTED,
    /** True for a debuggable APK, false for a release/non-debuggable build; null = legacy. */
    val debugBuild: Boolean? = null,
    /** Observed ART/AOT mode; null = legacy receipt. */
    val aotState: UhdAotState? = null,
    /** Status read from `dumpsys package dexopt` for this ABI (lowercase wire values). */
    val aotStatusObserved: UhdAotStatusObserved? = null,
    /** SHA-256 of the exact dexopt block the observed status came from. */
    val aotEvidenceSha256: String? = null,
    /** Only for a legitimate AOT_UNAVAILABLE declaration. */
    val aotUnavailableCause: UhdAotUnavailableCause? = null,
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
    /** Panel/HDMI capture provenance: device, distance, resolution and file hash. */
    val captureDevice: String? = null,
    val captureDistanceM: Double? = null,
    val captureResolution: UhdPresented? = null,
    val captureFileSha256: String? = null,
    /** SurfaceFlinger plane bounds observed for the tunnel layer. */
    val planeBounds: ActiveRegion? = null,
    /** Observed display mode. */
    val displayMode: UhdDisplayMode? = null,
    /** Source of the drops counter; required whenever drops is present. */
    val dropsSource: UhdDropsSource? = null,
    /** Optional HWC missed-frame counter; absent is N/D, not failure. */
    val hwcMissedFrames: Long? = null,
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
        require(captureDistanceM == null || captureDistanceM >= 0.0) {
            "capture distance must not be negative"
        }
        require(captureDevice == null || captureDevice.isNotBlank()) {
            "capture_device must not be blank"
        }
        require(captureFileSha256 == null || SHA256.matches(captureFileSha256)) {
            "capture_file_sha256 must be 64 lowercase hex chars"
        }
        require(hwcMissedFrames == null || hwcMissedFrames >= 0L) {
            "hwc_missed_frames must not be negative"
        }
        require(aotEvidenceSha256 == null || SHA256.matches(aotEvidenceSha256)) {
            "aot_evidence_sha256 must be 64 lowercase hex chars"
        }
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

    /** Canvas pixels, derived from the rendered canvas. */
    val canvasPixels: Long? = canvas?.let { it.width.toLong() * it.height.toLong() }

    /** Surface pixels, derived from the presented surface. */
    val surfacePixels: Long? = presented?.let { it.width.toLong() * it.height.toLong() }

    /** Linear supersampling factor from surface to canvas. */
    val supersampleFactor: Double? = run {
        val surface = surfacePixels ?: return@run null
        val canvas = canvasPixels ?: return@run null
        if (surface <= 0L) null else kotlin.math.sqrt(canvas.toDouble() / surface.toDouble())
    }

    /**
     * `canvas_limited` semantics: a GL canvas below 3840x2160 is limited; a tunnel canvas is the
     * presented surface and is not a limited reconstruction. A caller label that disagrees is N_D.
     */
    val semanticCanvasLimited: Boolean? = when {
        canvas == null -> null
        isTunnelPath -> false
        isGlPath -> canvas.width < 3840 || canvas.height < 2160
        else -> canvasLimited
    }

    private val canvasLimitedMismatch: Boolean
        get() {
            val expected = semanticCanvasLimited ?: return false
            val declared = canvasLimited ?: return false
            return expected != declared
        }

    private val isTunnelPath: Boolean
        get() = presentationPath == UhdPresentationPath.TUNNEL

    private val isGlPath: Boolean
        get() = presentationPath == UhdPresentationPath.GL_CHAIN ||
            presentationPath == UhdPresentationPath.FALLBACK_GL

    private val reconstructionRouteMismatch: Boolean
        get() = when {
            isTunnelPath -> reconstructionMethod != UhdReconstructionMethod.PANEL_CAPTURE &&
                reconstructionMethod != UhdReconstructionMethod.HDMI_CAPTURE
            isGlPath -> reconstructionMethod != UhdReconstructionMethod.GL_READBACK
            else -> false
        }

    private val captureDistanceMismatch: Boolean
        get() {
            val required = distanceRequiredM ?: return false
            val capture = captureDistanceM ?: return false
            return kotlin.math.abs(required - capture) > DISTANCE_EPSILON
        }

    private val captureResolutionMismatch: Boolean
        get() {
            val capture = captureResolution ?: return false
            val shown = presented ?: return false
            return capture.width != shown.width || capture.height != shown.height
        }

    /** True when a declared non-AOT_UNAVAILABLE state disagrees with the observed dexopt status. */
    private val aotStatusMismatch: Boolean
        get() {
            val declared = aotState ?: return false
            val observed = aotStatusObserved ?: return false
            if (declared == UhdAotState.AOT_UNAVAILABLE) return false
            return !declared.matches(observed)
        }

    /** AOT_UNAVAILABLE requires an observed verify status and an explicit cause (any build). */
    private val aotUnavailableInvalid: Boolean
        get() = aotState == UhdAotState.AOT_UNAVAILABLE &&
            !(aotStatusObserved == UhdAotStatusObserved.VERIFY &&
                aotUnavailableCause != null)

    private fun UhdAotState.matches(observed: UhdAotStatusObserved): Boolean = when (this) {
        UhdAotState.VERIFY -> observed == UhdAotStatusObserved.VERIFY
        UhdAotState.SPEED_PROFILE -> observed == UhdAotStatusObserved.SPEED_PROFILE
        UhdAotState.SPEED -> observed == UhdAotStatusObserved.SPEED
        UhdAotState.AOT_UNAVAILABLE -> false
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
        if (aotStatusObserved == null) add("aot_status_observed")
        if (aotEvidenceSha256.isNullOrBlank()) add("aot_evidence_sha256")
        if (aotState == UhdAotState.AOT_UNAVAILABLE) {
            if (aotStatusObserved != UhdAotStatusObserved.VERIFY) add("aot_status_observed")
            if (aotUnavailableCause == null) add("aot_unavailable_cause")
        }
        if (profile == null) add("profile")
        if (presentationPath == null) add("presentation_path")
        if (presented == null) add("presented_size")
        if (canvas == null) add("canvas")
        if (canvasLimited == null) add("canvas_limited")
        if (canvasLimitedMismatch) add("canvas_limited_mismatch")
        if (activeRegion == null) add("active_region")
        if (chainHash.isNullOrBlank() && isGlPath) add("chain_hash")
        when {
            isTunnelPath -> {
                if (reconstructionRouteMismatch) add("reconstruction_method")
                if (captureDevice.isNullOrBlank()) add("capture_device")
                if (captureDistanceM == null) add("capture_distance_m")
                if (captureDistanceMismatch) add("capture_distance_mismatch")
                if (captureResolution == null) add("capture_resolution")
                if (captureResolutionMismatch) add("capture_resolution_mismatch")
                if (captureFileSha256.isNullOrBlank()) add("capture_file_sha256")
                if (planeBounds == null) add("plane_bounds")
                if (displayMode == null) add("display_mode")
            }
            isGlPath -> if (reconstructionRouteMismatch) add("reconstruction_method")
        }
        if (drops != null && dropsSource == null) add("drops_source")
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
                aotUnavailableInvalid -> UhdReceiptState.N_D
                aotStatusMismatch -> UhdReceiptState.TESTED
                // Missing evidence is N_D even for a debug build; the debug ceiling only applies
                // once the receipt is otherwise complete.
                missingFields.isNotEmpty() -> UhdReceiptState.N_D
                debugBuild == true -> UhdReceiptState.TESTED
                tunnelPassRejected -> UhdReceiptState.TESTED
                else -> state
            }
            UhdReceiptState.N_D -> UhdReceiptState.N_D
        }
    }

    /** Why a requested PASS/HOMOLOGATED was downgraded, or null when it was not. */
    val rejectionCause: String? by lazy {
        when {
            state != UhdReceiptState.PASS && state != UhdReceiptState.HOMOLOGATED -> null
            aotUnavailableInvalid -> "AOT_UNAVAILABLE_INVALID"
            aotStatusMismatch -> "AOT_STATE_MISMATCH"
            missingFields.isNotEmpty() -> "INCOMPLETE: " + missingFields.joinToString(",")
            debugBuild == true -> "DEBUG_BUILD"
            tunnelPassRejected -> "TUNNEL_NOT_ENGAGED"
            else -> null
        }
    }

    val accreditsPresentation: Boolean
        get() = effectiveState == UhdReceiptState.PASS ||
            effectiveState == UhdReceiptState.HOMOLOGATED

    /** Stable canonical JSON: schema_version first, then a fixed key order, sorted nested maps. */
    fun toJson(): String = buildString(2048) {
        append('{')
        appendField("schema_version", "4", first = true)
        appendField("state", quoted(effectiveState.name))
        appendField("requested_state", quoted(state.name))
        appendField("rejection_cause", stringOrNull(rejectionCause))
        appendField("debug_build", boolean(debugBuild))
        appendField("aot_state", quoted(aotState?.name))
        appendField("aot_status_observed", quoted(aotStatusObserved?.wire))
        appendField("aot_evidence_sha256", stringOrNull(aotEvidenceSha256))
        appendField("aot_unavailable_cause", quoted(aotUnavailableCause?.name))
        appendField("profile", quoted(profile?.profile))
        appendField("model", quoted(profile?.model))
        appendField("version", quoted(profile?.version))
        appendField("params", stringMap(profile?.params.orEmpty()))
        appendField("presentation_path", quoted(presentationPath?.name))
        appendField("presented_size", size(presented))
        appendField("canvas", size(canvas))
        appendField("canvas_limited", boolean(canvasLimited))
        appendField("canvas_limited_cause", stringOrNull(canvasLimitedCause))
        appendField("canvas_pixels", number(canvasPixels))
        appendField("surface_pixels", number(surfacePixels))
        appendField("supersample_factor", decimal(supersampleFactor))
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
        appendField("capture_device", stringOrNull(captureDevice))
        appendField("capture_distance_m", decimal(captureDistanceM))
        appendField("capture_resolution", size(captureResolution))
        appendField("capture_file_sha256", stringOrNull(captureFileSha256))
        appendField("plane_bounds", region(planeBounds))
        appendField("display_mode", displayModeJson(displayMode))
        appendField("drops_source", quoted(dropsSource?.name))
        appendField("hwc_missed_frames", number(hwcMissedFrames))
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

    private fun displayModeJson(value: UhdDisplayMode?): String =
        value?.let {
            "{\"mActiveModeId\":" + quoted(it.activeModeId) + ",\"refresh\":" + decimal(it.refreshHz) + "}"
        } ?: "null"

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
        const val SCHEMA_VERSION: Int = 4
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
                "debug_build", "aot_state", "aot_status_observed", "aot_evidence_sha256",
                "aot_unavailable_cause",
                "profile", "model", "version", "params", "presentation_path",
                "presented_size", "canvas", "canvas_limited", "canvas_limited_cause",
                "canvas_pixels", "surface_pixels", "supersample_factor",
                "active_region", "tunnel_engaged", "hwc_composition_type", "pts_us", "drops",
                "cost_ms_p50", "cost_ms_p95", "cost_source", "chain_hash",
                "reconstruction_method", "artifact_width", "artifact_height", "artifact_hash",
                "capture", "capture_kind", "capture_device", "capture_distance_m",
                "capture_resolution", "capture_file_sha256", "plane_bounds", "display_mode",
                "drops_source", "hwc_missed_frames",
                "distance_required_m", "distance_measured_m",
                "apk_sha256", "apk_flavor", "apk_abi", "apk_signed", "session_duration_s",
                "zap_count", "thresholds_passed", "blocked_owner", "blocked_review_date",
                "regions", "missing_fields", "effective_state",
            )
            val unknown = fields.keys - allowed
            require(unknown.isEmpty()) { "unknown receipt field(s): " + unknown.sorted().joinToString(",") }

            val schema = int(fields, "schema_version")
            require(schema in 2..SCHEMA_VERSION) {
                "schema_version must be 2 (legacy) or $SCHEMA_VERSION, got $schema"
            }
            if (schema >= 3) {
                require(fields.containsKey("debug_build") && fields["debug_build"] !is JsonValue.Null) {
                    "schema_version=$schema requires a non-null debug_build"
                }
            }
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
                aotStatusObserved = aotObserved(fields),
                aotEvidenceSha256 = stringOrNull(fields, "aot_evidence_sha256"),
                aotUnavailableCause = aotUnavailableCause(fields),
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
                captureDevice = stringOrNull(fields, "capture_device"),
                captureDistanceM = doubleOrNull(fields, "capture_distance_m"),
                captureResolution = size(fields, "capture_resolution"),
                captureFileSha256 = stringOrNull(fields, "capture_file_sha256"),
                planeBounds = region(fields, "plane_bounds"),
                displayMode = displayMode(fields),
                dropsSource = dropsSource(fields),
                hwcMissedFrames = longOrNull(fields, "hwc_missed_frames"),
                viewingDistanceMeasuredM = doubleOrNull(fields, "distance_measured_m"),
                apk = apk,
                sessionDurationS = longOrNull(fields, "session_duration_s"),
                zapCount = intOrNull(fields, "zap_count"),
                thresholdsPassed = boolOrNull(fields, "thresholds_passed"),
                blockedOwner = stringOrNull(fields, "blocked_owner"),
                blockedReviewDate = stringOrNull(fields, "blocked_review_date"),
                regions = regions(fields),
            )
            // Derived pixel metrics must agree with the canvas/surface facts. Legacy receipts may
            // omit them; when present they cannot be forged.
            fields["canvas_pixels"]?.takeUnless { it is JsonValue.Null }?.let { raw ->
                val value = long(raw, "canvas_pixels")
                require(value == receipt.canvasPixels) { "canvas_pixels does not match canvas" }
            }
            fields["surface_pixels"]?.takeUnless { it is JsonValue.Null }?.let { raw ->
                val value = long(raw, "surface_pixels")
                require(value == receipt.surfacePixels) {
                    "surface_pixels does not match presented_size"
                }
            }
            fields["supersample_factor"]?.takeUnless { it is JsonValue.Null }?.let { raw ->
                val value = double(raw, "supersample_factor")
                val expected = receipt.supersampleFactor
                require(expected != null && kotlin.math.abs(expected - value) <= 1.0e-6) {
                    "supersample_factor does not match canvas/surface pixels"
                }
            }
            // If the document carries a claimed required distance or missing list, it must match
            // the derived facts. This prevents a parser caller from accepting a forged receipt.
            fields["distance_required_m"]?.takeUnless { it is JsonValue.Null }?.let { raw ->
                val value = double(raw, "distance_required_m")
                require(receipt.distanceRequiredM != null && value == receipt.distanceRequiredM) {
                    "distance_required_m does not match presented_size"
                }
            }
            // Legacy (<3) receipts predate these computed fields; accept their historical
            // missing_fields/effective_state instead of rejecting the artifact.
            if (schema >= 3) {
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

        private fun long(value: JsonValue, name: String): Long {
            val num = value as? JsonValue.Num ?: throw IllegalArgumentException(name + " must be a number")
            return num.raw.toLongOrNull() ?: throw IllegalArgumentException(name + " must be an integer")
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

        private fun dropsSource(fields: Map<String, JsonValue>): UhdDropsSource? {
            val value = stringOrNull(fields, "drops_source") ?: return null
            return UhdDropsSource.entries.firstOrNull { it.name == value }
                ?: throw IllegalArgumentException("unknown drops_source " + value)
        }

        private fun displayMode(fields: Map<String, JsonValue>): UhdDisplayMode? {
            val raw = fields["display_mode"] ?: return null
            if (raw is JsonValue.Null) return null
            val obj = raw as? JsonValue.Obj
                ?: throw IllegalArgumentException("display_mode must be an object")
            val allowed = setOf("mActiveModeId", "refresh", "refresh_hz")
            val unknown = obj.fields.keys - allowed
            require(unknown.isEmpty()) {
                "unknown display_mode field(s): " + unknown.sorted().joinToString(",")
            }
            val mode = (obj.fields["mActiveModeId"] as? JsonValue.Str)?.value
                ?: throw IllegalArgumentException("display_mode.mActiveModeId must be a string")
            val refreshRaw = obj.fields["refresh"] ?: obj.fields["refresh_hz"]
                ?: throw IllegalArgumentException("display_mode.refresh is required")
            val refresh = double(refreshRaw, "display_mode.refresh")
            obj.fields["refresh_hz"]?.let { legacy ->
                require(double(legacy, "display_mode.refresh_hz") == refresh) {
                    "display_mode.refresh and refresh_hz disagree"
                }
            }
            return UhdDisplayMode(mode, refresh)
        }

        private fun aotState(fields: Map<String, JsonValue>): UhdAotState? {
            val value = stringOrNull(fields, "aot_state") ?: return null
            return UhdAotState.entries.firstOrNull { it.name == value }
                ?: throw IllegalArgumentException("unknown aot_state " + value)
        }

        private fun aotObserved(fields: Map<String, JsonValue>): UhdAotStatusObserved? {
            val value = stringOrNull(fields, "aot_status_observed") ?: return null
            return UhdAotStatusObserved.fromWire(value)
                ?: throw IllegalArgumentException("unknown aot_status_observed " + value)
        }

        private fun aotUnavailableCause(fields: Map<String, JsonValue>): UhdAotUnavailableCause? {
            val value = stringOrNull(fields, "aot_unavailable_cause") ?: return null
            return UhdAotUnavailableCause.entries.firstOrNull { it.name == value }
                ?: throw IllegalArgumentException("unknown aot_unavailable_cause " + value)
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
