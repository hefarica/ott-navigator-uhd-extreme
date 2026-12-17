package com.hfrc.ottnavigator.uhdextreme.compat

/**
 * The seam `:app` talks to: give it measured facts, get a [PlaybackBudget] back.
 *
 * Two implementations exist on purpose:
 * - [ProbeDrivenProfilePolicy] is the real policy. It resolves the facts through
 *   [CompatibilityPolicy], applies the RAM class, the thermal rule and the probe-confirmed
 *   quirks, and is what the app should use once a probe has run.
 * - [ConservativeProfilePolicy] is the fallback. It ignores whatever the facts claim and returns
 *   the conservative 1080p30 SDR / tunnel-off / ML-off profile from the mechanics contract. It is
 *   also the object `:app` already references, so it keeps that job.
 *
 * LAW: never a model-name ceiling. Both implementations derive every limit from measurements
 * and the mechanics contract; the model name only reaches [QuirkPolicy], gated on a probe
 * confirmation, and a quirk can only lower a capability.
 */
fun interface ProfilePolicy {
    fun budget(facts: DeviceFacts): PlaybackBudget
}

/** The probe-driven policy: RAM class, thermal rule and probe-confirmed quirks. */
object ProbeDrivenProfilePolicy : ProfilePolicy {
    override fun budget(facts: DeviceFacts): PlaybackBudget =
        CompatibilityPolicy.profile(facts).budget
}

/** The conservative fallback: 1080p30 SDR, tunnel off, ML off, whatever the facts say. */
object ConservativeProfilePolicy : ProfilePolicy {
    override fun budget(facts: DeviceFacts): PlaybackBudget =
        CompatibilityPolicy.conservativeProfile(facts).budget
}
