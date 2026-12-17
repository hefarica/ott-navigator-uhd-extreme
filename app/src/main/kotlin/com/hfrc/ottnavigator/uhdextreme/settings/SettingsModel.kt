package com.hfrc.ottnavigator.uhdextreme.settings

import com.hfrc.ottnavigator.uhdextreme.compat.DeviceProfile
import com.hfrc.ottnavigator.uhdextreme.compat.SettingState
import com.hfrc.ottnavigator.uhdextreme.compat.SettingsGate

/** The result of one attempted mutation. A refused mutation never changes the value. */
data class SettingMutation(
    val accepted: Boolean,
    val value: String?,
    val reason: String?,
)

/**
 * The mutable settings state plus the only code path that may change it.
 *
 * LAW (probe-gated options): for a row with a [SettingSpec.gateId], [setValue] asks
 * [SettingsGate] first. When the profile refuses the capability, the mutation is refused with the
 * gate's human-readable reason and the stored value stays as it was. There is no second setter and
 * no "force" path, so the UI cannot switch on something the profile disabled.
 *
 * The class is pure Kotlin/JVM: Compose state and SharedPreferences live in the Android files.
 */
class SettingsModel(val specs: List<SettingSpec> = SettingsCatalog.rows) {

    private val values = LinkedHashMap<String, String>()

    init {
        for (spec in specs) values[spec.id] = spec.defaultValue
    }

    /** The spec for [id], or null when this catalogue does not carry it. */
    fun spec(id: String): SettingSpec? = specs.firstOrNull { it.id == id }

    /** The stored text value of [id]. */
    fun value(id: String): String? = values[id]

    /** Whether [id] is currently switched on (toggles only). */
    fun isOn(id: String): Boolean = values[id] == "true"

    /**
     * Apply persisted values read from SharedPreferences. Unknown ids, wrong kinds and values
     * outside a CHOICE's permitted list are ignored rather than trusted.
     */
    fun load(persisted: Map<String, String>): Int {
        var accepted = 0
        for ((id, raw) in persisted) {
            val spec = spec(id) ?: continue
            val normalized = normalize(spec, raw) ?: continue
            values[id] = normalized
            accepted++
        }
        return accepted
    }

    /**
     * Attempt to change [id] to [requested]. A gate refusal wins over every other validation,
     * so an unsupported capability is reported with its reason instead of being stored.
     */
    fun setValue(id: String, requested: String, profile: DeviceProfile): SettingMutation {
        val spec = spec(id) ?: return SettingMutation(false, null, "unknown setting " + id)
        if (spec.kind == SettingKind.INFO) {
            return SettingMutation(false, values[id], "read-only setting")
        }
        val gate = gateState(spec, profile)
        if (gate != null && !gate.enabled) {
            return SettingMutation(
                false,
                values[id],
                gate.reason ?: "this capability is not supported by the device profile",
            )
        }
        val normalized = normalize(spec, requested)
            ?: return SettingMutation(
                false,
                values[id],
                "value '" + requested + "' is not allowed for " + spec.id,
            )
        values[id] = normalized
        return SettingMutation(true, normalized, null)
    }

    /** Attempt to switch a toggle on/off through the same gate path. */
    fun setToggle(id: String, enabled: Boolean, profile: DeviceProfile): SettingMutation =
        setValue(id, if (enabled) "true" else "false", profile)

    /** Flip a toggle using the current value; returns the mutation result. */
    fun flip(id: String, profile: DeviceProfile): SettingMutation {
        val spec = spec(id) ?: return SettingMutation(false, null, "unknown setting " + id)
        if (spec.kind != SettingKind.TOGGLE) {
            return SettingMutation(false, values[id], "not a toggle")
        }
        return setToggle(id, !isOn(id), profile)
    }

    /** Whether a toggle would be shown as on: stored on AND supported by the profile. */
    fun effectiveOn(id: String, profile: DeviceProfile): Boolean {
        val spec = spec(id) ?: return false
        val gate = gateState(spec, profile) ?: return isOn(id)
        return gate.enabled && isOn(id)
    }

    /**
     * Force every gated toggle the profile refuses back off. This is what keeps a stale persisted
     * `true` from surviving a profile change (for example a 2 GB probe after a 4 GB cache).
     * Returns only the ids that actually changed, so the caller persists the minimum.
     */
    fun sanitize(profile: DeviceProfile): Map<String, String> {
        val changed = LinkedHashMap<String, String>()
        for (spec in specs) {
            if (spec.kind != SettingKind.TOGGLE) continue
            if (spec.gateId == null) continue
            if (!effectiveOn(spec.id, profile) && isOn(spec.id)) {
                values[spec.id] = "false"
                changed[spec.id] = "false"
            }
        }
        return changed
    }

    /** The gate verdict for one row, or null when the row is not capability-dependent. */
    fun gateState(spec: SettingSpec, profile: DeviceProfile): SettingState? {
        val gateId = spec.gateId ?: return null
        return SettingsGate.states(profile).firstOrNull { it.id == gateId }
    }

    /** Every capability-dependent row with the profile's verdict, in catalogue order. */
    fun gateStates(profile: DeviceProfile): List<Pair<SettingSpec, SettingState>> {
        val states = SettingsGate.states(profile).associateBy { it.id }
        return specs.mapNotNull { spec ->
            val gateId = spec.gateId ?: return@mapNotNull null
            val state = states[gateId] ?: return@mapNotNull null
            spec to state
        }
    }

    /** The persistable values, sorted for a stable file/image. */
    fun snapshotValues(): Map<String, String> = values.entries
        .sortedBy { it.key }
        .associate { it.key to it.value }

    /**
     * The deterministic debug snapshot the harness hashes (`files/test-settings.json`).
     *
     * It contains only the persisted values and the probe contract version. No timestamp, no
     * counter, no volatile thermal reading and no per-launch capability verdict is added: the
     * capability verdicts can legitimately move with the thermal sample (native-4K support), and
     * the settings-integrity check requires byte-identical content after force-stop and relaunch.
     * The effective support is still shown in the UI and enforced by [setValue].
     */
    fun snapshotJson(profile: DeviceProfile): String {
        return buildString {
            append('{')
            append("\"probeVersion\":").append(profile.probeVersion)
            append(",\"values\":{")
            val sortedValues = snapshotValues()
            var first = true
            for ((key, value) in sortedValues) {
                if (!first) append(',')
                first = false
                append('"').append(escape(key)).append("\":\"").append(escape(value)).append('"')
            }
            append("}}\n")
        }
    }

    private fun normalize(spec: SettingSpec, raw: String): String? {
        val trimmed = raw.trim()
        return when (spec.kind) {
            SettingKind.TOGGLE -> when (trimmed.lowercase()) {
                "true" -> "true"
                "false" -> "false"
                else -> null
            }
            SettingKind.CHOICE -> when {
                spec.values.isEmpty() -> trimmed.takeIf { it.isNotEmpty() }
                trimmed in spec.values -> trimmed
                else -> null
            }
            SettingKind.INFO -> null
        }
    }

    private fun escape(value: String): String = value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", " ")
        .replace("\r", " ")
}
