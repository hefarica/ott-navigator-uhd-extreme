package com.ape.crystalagent.quality

/** Closed, local subset consumed by the guard. No transport or remote authority. */
data class QualityDirective(
    val state: String,
    val guardEnabled: Boolean?,
    val zapMaxAttempts: Int?,
    val zapWindowS: Int?,
) {
    companion object { const val STATE_FRESH = "LOCAL" }
}
