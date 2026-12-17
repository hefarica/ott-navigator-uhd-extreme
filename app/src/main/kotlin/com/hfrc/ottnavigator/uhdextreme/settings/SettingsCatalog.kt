package com.hfrc.ottnavigator.uhdextreme.settings

import com.hfrc.ottnavigator.uhdextreme.compat.SettingsGate
import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics

/** The kind of control a settings row renders. */
enum class SettingKind {
    /** A persisted boolean the user can flip. */
    TOGGLE,

    /** A persisted choice from [SettingSpec.values]. */
    CHOICE,

    /** A value the user can read but not edit (the player/settings catalogue entry). */
    INFO,
}

/**
 * One settings row.
 *
 * @property id stable id; for a capability-dependent row this is the [SettingsGate] id.
 * @property label what the TV shows.
 * @property section the group heading.
 * @property kind control kind.
 * @property defaultValue the compiled default, stored as text so persistence stays uniform.
 * @property values permitted values for [SettingKind.CHOICE].
 * @property gateId when non-null, the row is enabled only when [SettingsGate] says so.
 * @property description one line of help the UI shows under the label.
 */
data class SettingSpec(
    val id: String,
    val label: String,
    val section: String,
    val kind: SettingKind,
    val defaultValue: String,
    val values: List<String> = emptyList(),
    val gateId: String? = null,
    val description: String = "",
)

/**
 * The application-side settings catalogue.
 *
 * It carries two families:
 *
 * 1. the player rows the prototype `app/data/settings.json` + `docs/SETTINGS_TREE.md` describe
 *    (read-only here; editing them arrives with the settings-persistence task), and
 * 2. every capability-dependent row `:core:compat` can gate, whose id is exactly
 *    [SettingsGate]'s id so the profile verdict is the only thing that can enable it.
 *
 * No number here is a policy value: the only arithmetic reads [Mechanics].
 */
object SettingsCatalog {

    private const val PLAYER_SECTION: String = "Player"
    private const val CAPABILITY_SECTION: String = "Capability gates"
    private const val DEVICE_SECTION: String = "Device"

    private val bufferChoices: List<String> = listOf(
        Mechanics.Budget.target_buffer_seconds_floor.toString(),
        Mechanics.Buffering.buffer_target.toString(),
        Mechanics.Budget.target_buffer_seconds_cap.toString(),
    )

    val rows: List<SettingSpec> = listOf(
        // ---------------------------------------------------------------- player rows
        SettingSpec(
            id = "buffer_seconds",
            label = "Buffer size (s)",
            section = PLAYER_SECTION,
            kind = SettingKind.CHOICE,
            defaultValue = Mechanics.Buffering.buffer_target.toString(),
            values = bufferChoices,
            description = "The media cache the player is allowed to fill before it must play.",
        ),
        SettingSpec(
            id = "resize_mode",
            label = "Resize mode",
            section = PLAYER_SECTION,
            kind = SettingKind.INFO,
            defaultValue = "Fit (letterbox)",
            description = "Display scaling applied to the video surface.",
        ),
        SettingSpec(
            id = "codec_mode",
            label = "Decoder",
            section = PLAYER_SECTION,
            kind = SettingKind.INFO,
            defaultValue = "Hardware, fall back to software",
            description = "Media3 picks the hardware decoder and falls back to software on failure.",
        ),
        SettingSpec(
            id = "auto_frame_rate",
            label = "Match frame rate",
            section = PLAYER_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "true",
            description = "Follow the stream frame rate where the display allows it.",
        ),
        SettingSpec(
            id = "retry_times",
            label = "Retries before error",
            section = PLAYER_SECTION,
            kind = SettingKind.INFO,
            defaultValue = Mechanics.Buffering.retry_times.toString(),
            description = "Failed opens retried before the player reports a playback error.",
        ),
        SettingSpec(
            id = "quick_switch_ms",
            label = "Quick switch (ms)",
            section = PLAYER_SECTION,
            kind = SettingKind.INFO,
            defaultValue = Mechanics.Buffering.quick_switch.toString(),
            description = "Backoff step between channel-switch retries.",
        ),
        SettingSpec(
            id = "hud_style",
            label = "HUD style",
            section = PLAYER_SECTION,
            kind = SettingKind.INFO,
            defaultValue = Mechanics.Settings.hud_style,
            description = "Overlay layout; the player HUD task reads this.",
        ),
        SettingSpec(
            id = "menu_hide_seconds",
            label = "Menu hides after (s)",
            section = PLAYER_SECTION,
            kind = SettingKind.INFO,
            defaultValue = Mechanics.Settings.menu_hide_seconds.toString(),
            description = "Seconds of no input before the overlay fades.",
        ),
        SettingSpec(
            id = "audio_delay_ms",
            label = "Audio delay (ms)",
            section = PLAYER_SECTION,
            kind = SettingKind.INFO,
            defaultValue = "0",
            description = "Audio clock offset; 0 is the source default.",
        ),
        SettingSpec(
            id = "pip",
            label = "Picture in picture",
            section = PLAYER_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "true",
            description = "Keep a small surface alive when the player is backgrounded.",
        ),
        SettingSpec(
            id = "recording",
            label = "Recording",
            section = PLAYER_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "true",
            description = "Show the record control; recordings stay in internal storage.",
        ),
        SettingSpec(
            id = "show_numbers",
            label = "Channel numbers",
            section = PLAYER_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "true",
            description = "Draw the channel number badge.",
        ),
        SettingSpec(
            id = "show_quality",
            label = "Quality badges",
            section = PLAYER_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "true",
            description = "Draw the height classification line.",
        ),
        SettingSpec(
            id = "remove_sd",
            label = "Hide SD twins",
            section = PLAYER_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "true",
            description = "Drop an SD duplicate when a better twin exists.",
        ),
        SettingSpec(
            id = "favorites_first",
            label = "Favourites first",
            section = PLAYER_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "true",
            description = "Favourites take the top of every list.",
        ),
        SettingSpec(
            id = "merge_categories",
            label = "Merge categories",
            section = PLAYER_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "false",
            description = "One merged heading instead of the provider's own.",
        ),
        SettingSpec(
            id = "guide_catchup",
            label = "Guide catch-up",
            section = PLAYER_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "true",
            description = "Open already-aired programmes in the guide.",
        ),

        // ------------------------------------------------- capability-dependent rows
        SettingSpec(
            id = SettingsGate.TUNNELED_PLAYBACK,
            label = "Tunneled playback",
            section = CAPABILITY_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "false",
            gateId = SettingsGate.TUNNELED_PLAYBACK,
            description = "Off unless the probe proves tunneled playback works.",
        ),
        SettingSpec(
            id = SettingsGate.ML_UPSCALING,
            label = "ML upscaling",
            section = CAPABILITY_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "true",
            gateId = SettingsGate.ML_UPSCALING,
            description = "Neural upscaling; never on a 2 GB class box.",
        ),
        SettingSpec(
            id = SettingsGate.ML_CHAIN_X4,
            label = "Neural x4 chain",
            section = CAPABILITY_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "true",
            gateId = SettingsGate.ML_CHAIN_X4,
            description = "The x4 chain does not fit the 2 GB RAM budget.",
        ),
        SettingSpec(
            id = SettingsGate.ML_MODEL_REAL_ESRGAN_X4,
            label = "Neural x4 model",
            section = CAPABILITY_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "true",
            gateId = SettingsGate.ML_MODEL_REAL_ESRGAN_X4,
            description = "The heavyweight neural x4 model is forbidden on a 2 GB class profile.",
        ),
        SettingSpec(
            id = SettingsGate.SHARPEN_CHAIN_CAS,
            label = "CAS sharpen",
            section = CAPABILITY_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "true",
            gateId = SettingsGate.SHARPEN_CHAIN_CAS,
            description = "Contrast-adaptive sharpening.",
        ),
        SettingSpec(
            id = SettingsGate.SHARPEN_CHAIN_RCAS,
            label = "RCAS sharpen",
            section = CAPABILITY_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "true",
            gateId = SettingsGate.SHARPEN_CHAIN_RCAS,
            description = "Robust contrast-adaptive sharpening.",
        ),
        SettingSpec(
            id = SettingsGate.HDR10_OUTPUT,
            label = "HDR10 output",
            section = CAPABILITY_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "true",
            gateId = SettingsGate.HDR10_OUTPUT,
            description = "Requires a codec row proving HDR10 on a wide-colour display.",
        ),
        SettingSpec(
            id = SettingsGate.HLG_OUTPUT,
            label = "HLG output",
            section = CAPABILITY_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "true",
            gateId = SettingsGate.HLG_OUTPUT,
            description = "Requires a codec row proving HLG.",
        ),
        SettingSpec(
            id = SettingsGate.DOLBY_VISION_OUTPUT,
            label = "Dolby Vision output",
            section = CAPABILITY_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "true",
            gateId = SettingsGate.DOLBY_VISION_OUTPUT,
            description = "Requires a codec row proving Dolby Vision; corrected off on Fire TV.",
        ),
        SettingSpec(
            id = SettingsGate.HEVC_MAIN10,
            label = "HEVC Main10",
            section = CAPABILITY_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "true",
            gateId = SettingsGate.HEVC_MAIN10,
            description = "Only when a HEVC Main10 decoder was confirmed.",
        ),
        SettingSpec(
            id = SettingsGate.AV1_DECODE,
            label = "AV1 decode",
            section = CAPABILITY_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "true",
            gateId = SettingsGate.AV1_DECODE,
            description = "Corrected off where no AV1 decoder may be used.",
        ),
        SettingSpec(
            id = SettingsGate.AUDIO_PASSTHROUGH_AC3,
            label = "AC3 passthrough",
            section = CAPABILITY_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "true",
            gateId = SettingsGate.AUDIO_PASSTHROUGH_AC3,
            description = "Only when the audio sink announced AC3.",
        ),
        SettingSpec(
            id = SettingsGate.AUDIO_PASSTHROUGH_EAC3,
            label = "E-AC3 passthrough",
            section = CAPABILITY_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "true",
            gateId = SettingsGate.AUDIO_PASSTHROUGH_EAC3,
            description = "Only when the audio sink announced E-AC3.",
        ),
        SettingSpec(
            id = SettingsGate.AUDIO_PASSTHROUGH_ATMOS,
            label = "Atmos passthrough",
            section = CAPABILITY_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "true",
            gateId = SettingsGate.AUDIO_PASSTHROUGH_ATMOS,
            description = "Only when the sink announced an Atmos-capable encoding.",
        ),
        SettingSpec(
            id = SettingsGate.MULTIVIEW,
            label = "Multiview",
            section = CAPABILITY_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "true",
            gateId = SettingsGate.MULTIVIEW,
            description = "Panel count is capped by the RAM class.",
        ),
        SettingSpec(
            id = SettingsGate.PICTURE_IN_PICTURE,
            label = "Picture-in-picture gate",
            section = CAPABILITY_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "true",
            gateId = SettingsGate.PICTURE_IN_PICTURE,
            description = "Only where the profile allows PiP.",
        ),
        SettingSpec(
            id = SettingsGate.RESOLUTION_4K,
            label = "Native 4K",
            section = CAPABILITY_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "true",
            gateId = SettingsGate.RESOLUTION_4K,
            description = "Only when the codec and thermal facts sustain native 4K.",
        ),
        SettingSpec(
            id = SettingsGate.UPSCALE_TO_4K,
            label = "SR upscale to 4K",
            section = CAPABILITY_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "false",
            gateId = SettingsGate.UPSCALE_TO_4K,
            description = "Only when 4K output is an upscale rather than native.",
        ),
        SettingSpec(
            id = SettingsGate.RESOLUTION_6K,
            label = "6K",
            section = CAPABILITY_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "false",
            gateId = SettingsGate.RESOLUTION_6K,
            description = "Needs a 4 GB class box and a declared 6K decoder.",
        ),
        SettingSpec(
            id = SettingsGate.OPERATING_RATE,
            label = "KEY_OPERATING_RATE",
            section = CAPABILITY_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "false",
            gateId = SettingsGate.OPERATING_RATE,
            description = "Never set on the Xiaomi Mi TV Stick 4K.",
        ),
        SettingSpec(
            id = SettingsGate.CAST_MEDIA_SESSION,
            label = "GMS MediaSession",
            section = CAPABILITY_SECTION,
            kind = SettingKind.TOGGLE,
            defaultValue = "false",
            gateId = SettingsGate.CAST_MEDIA_SESSION,
            description = "No GMS MediaSession is created on Fire TV.",
        ),

        // ---------------------------------------------------------------- device rows
        SettingSpec(
            id = "decoder_instances",
            label = "Decoder instances",
            section = DEVICE_SECTION,
            kind = SettingKind.INFO,
            defaultValue = Mechanics.Decoder.max_instances_quirk_box.toString(),
            description = "Concurrent decoder budget on a quirk box; one in this slice.",
        ),
    )

    /** Rows of one section, in catalogue order. */
    fun rowsIn(section: String): List<SettingSpec> = rows.filter { it.section == section }

    /** The section headings in catalogue order. */
    val sections: List<String> = rows.map { it.section }.distinct()
}
