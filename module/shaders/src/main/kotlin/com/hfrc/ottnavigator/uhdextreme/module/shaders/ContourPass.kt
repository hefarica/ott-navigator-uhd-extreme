package com.hfrc.ottnavigator.uhdextreme.module.shaders

import java.util.concurrent.atomic.AtomicLong

/** One immutable setting per session/profile. A retired draw cannot increment its successor. */
class ContourPass(val amount: Float, val detail: Float) {
    val draws = AtomicLong()
    init { require(amount in 0f..0.45f && detail in 0f..0.25f) }
    companion object {
        // null keeps the previous catalog. Zero is a guarded identity draw.
        @Volatile var current: ContourPass? = null
    }
}
