package com.hfrc.ottnavigator.uhdextreme.uhd.receipt

import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.ActiveRegion
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresentationPath
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresented

/**
 * Receipt state. A 4K canvas alone is never PASS: PASS/HOMOLOGATED require a reconstructed buffer,
 * PTS, drops, cost and a chain hash, plus observed presentation. Missing mandatory evidence becomes
 * N_D. BLOCKED is a declaration, not a measurement, so it cannot carry invented numeric values.
 */
enum class UhdReceiptState {
    UNTESTED,
    TESTED,
    PASS,
    HOMOLOGATED,
    N_D,
    BLOCKED,
}

data class UhdReceiptProfile(
    val profile: String,
    val model: String,
    val version: String,
    val params: Map<String, String> = emptyMap(),
)

/**
 * Stable UhdReceipt contract from SPEC-INAPP-4K §3bis/§4.
 *
 * JSON is emitted by [toJson] with fixed key order and no timestamps, so two receipts with equal
 * values serialize byte-for-byte identically. [effectiveState] is computed, not claimed: a receipt
 * whose measurements are missing is N_D even when its requested state says PASS.
 */
data class UhdReceipt(
    val state: UhdReceiptState,
    val profile: UhdReceiptProfile? = null,
    val presentationPath: UhdPresentationPath? = null,
    val presented: UhdPresented? = null,
    val canvas: UhdPresented? = null,
    val canvasLimited: Boolean? = null,
    val canvasLimitedCause: String? = null,
    val activeRegion: ActiveRegion? = null,
    val ptsUs: Long? = null,
    val drops: Long? = null,
    val costMs: Double? = null,
    val chainHash: String? = null,
    val bufferReconstructed: Boolean? = null,
    val presentationObserved: Boolean? = null,
    val capture: String? = null,
    val captureKind: String? = null,
    val viewingDistanceM: Double? = null,
    val regions: Map<String, ActiveRegion> = emptyMap(),
) {
    init {
        require(ptsUs == null || ptsUs >= 0L) { "PTS must not be negative" }
        require(drops == null || drops >= 0L) { "drops must not be negative" }
        require(costMs == null || costMs >= 0.0) { "cost must not be negative" }
        if (state == UhdReceiptState.BLOCKED) {
            require(ptsUs == null && drops == null && costMs == null && viewingDistanceM == null) {
                "BLOCKED must not carry invented PTS/drops/cost/distance"
            }
        }
        require(canvasLimited != true || !canvasLimitedCause.isNullOrBlank()) {
            "canvas_limited=true requires a cause"
        }
    }

    /** Mandatory evidence; a missing item is N/D, never zero. */
    val missingFields: List<String> = buildList {
        if (profile == null) add("profile")
        if (presentationPath == null) add("presentation_path")
        if (presented == null) add("presented_size")
        if (canvas == null) add("canvas")
        if (canvasLimited == null) add("canvas_limited")
        if (activeRegion == null) add("active_region")
        if (ptsUs == null) add("pts_us")
        if (drops == null) add("drops")
        if (costMs == null) add("cost_ms")
        if (chainHash.isNullOrBlank()) add("chain_hash")
        if (bufferReconstructed == null) add("buffer_reconstructed")
        if (presentationObserved == null) add("presentation_observed")
    }

    /**
     * The state the evidence supports. BLOCKED remains BLOCKED (with no numbers); every other
     * state falls to N_D when a mandatory field is absent. PASS/HOMOLOGATED additionally require
     * reconstructed buffer + observed presentation; a 4K canvas is not enough.
     */
    val effectiveState: UhdReceiptState by lazy {
        when {
            state == UhdReceiptState.BLOCKED -> UhdReceiptState.BLOCKED
            missingFields.isNotEmpty() -> UhdReceiptState.N_D
            (state == UhdReceiptState.PASS || state == UhdReceiptState.HOMOLOGATED) &&
                (bufferReconstructed != true || presentationObserved != true) -> UhdReceiptState.N_D
            else -> state
        }
    }

    /** True only for a complete, observed receipt; never inferred from the canvas. */
    val accreditsPresentation: Boolean
        get() = effectiveState == UhdReceiptState.PASS ||
            effectiveState == UhdReceiptState.HOMOLOGATED

    fun toJson(): String = buildString(1024) {
        append('{')
        append("\"schema\":\"uhd-receipt-1\"")
        append(",\"state\":\"").append(effectiveState.name).append('"')
        append(",\"requested_state\":\"").append(state.name).append('"')
        append(",\"profile\":")
        appendString(profile?.profile)
        append(",\"model\":")
        appendString(profile?.model)
        append(",\"version\":")
        appendString(profile?.version)
        append(",\"params\":")
        appendStringMap(profile?.params.orEmpty())
        append(",\"presentation_path\":")
        appendString(presentationPath?.name)
        append(",\"presented_size\":")
        appendSize(presented)
        append(",\"canvas\":")
        appendSize(canvas)
        append(",\"canvas_limited\":")
        appendBoolean(canvasLimited)
        append(",\"canvas_limited_cause\":")
        appendString(canvasLimitedCause)
        append(",\"active_region\":")
        appendRegion(activeRegion)
        append(",\"pts_us\":")
        appendNumber(ptsUs)
        append(",\"drops\":")
        appendNumber(drops)
        append(",\"cost_ms\":")
        appendNumber(costMs)
        append(",\"chain_hash\":")
        appendString(chainHash)
        append(",\"buffer_reconstructed\":")
        appendBoolean(bufferReconstructed)
        append(",\"presentation_observed\":")
        appendBoolean(presentationObserved)
        append(",\"capture\":")
        appendString(capture)
        append(",\"capture_kind\":")
        appendString(captureKind)
        append(",\"viewing_distance_m\":")
        appendNumber(viewingDistanceM)
        append(",\"regions\":")
        appendRegions(regions)
        append(",\"missing_fields\":")
        appendStringList(missingFields)
        append('}')
    }

    private fun StringBuilder.appendString(value: String?) {
        if (value == null) {
            append("null")
        } else {
            append('"').append(escape(value)).append('"')
        }
    }

    private fun StringBuilder.appendBoolean(value: Boolean?) {
        append(value?.toString() ?: "null")
    }

    private fun StringBuilder.appendNumber(value: Long?) {
        append(value?.toString() ?: "null")
    }

    private fun StringBuilder.appendNumber(value: Double?) {
        if (value == null) {
            append("null")
        } else {
            // Stable decimal form; no locale-dependent formatting.
            append(java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString())
        }
    }

    private fun StringBuilder.appendSize(value: UhdPresented?) {
        if (value == null) {
            append("null")
        } else {
            append('[').append(value.width).append(',').append(value.height).append(']')
        }
    }

    private fun StringBuilder.appendRegion(value: ActiveRegion?) {
        if (value == null) {
            append("null")
        } else {
            append('[')
                .append(value.x).append(',')
                .append(value.y).append(',')
                .append(value.width).append(',')
                .append(value.height).append(']')
        }
    }

    private fun StringBuilder.appendStringList(values: List<String>) {
        append('[')
        values.forEachIndexed { index, value ->
            if (index > 0) append(',')
            appendString(value)
        }
        append(']')
    }

    private fun StringBuilder.appendStringMap(values: Map<String, String>) {
        append('{')
        values.toSortedMap().entries.forEachIndexed { index, entry ->
            if (index > 0) append(',')
            appendString(entry.key)
            append(':')
            appendString(entry.value)
        }
        append('}')
    }

    private fun StringBuilder.appendRegions(values: Map<String, ActiveRegion>) {
        append('{')
        values.toSortedMap().entries.forEachIndexed { index, entry ->
            if (index > 0) append(',')
            appendString(entry.key)
            append(':')
            appendRegion(entry.value)
        }
        append('}')
    }

    private fun escape(value: String): String {
        val out = StringBuilder(value.length + 2)
        for (ch in value) {
            when (ch) {
                '\\' -> out.append("\\\\")
                '"' -> out.append("\\\"")
                '\n' -> out.append(' ')
                '\r' -> out.append(' ')
                '\t' -> out.append(' ')
                else -> if (ch.code < 0x20) out.append(' ') else out.append(ch)
            }
        }
        return out.toString()
    }
}
