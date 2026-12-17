// GENERATED FILE - do not edit by hand.
package com.hfrc.ottnavigator.uhdextreme.mechanics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertArrayEquals
import org.junit.Ignore
import org.junit.Test

/**
 * One test per value in app/mechanics.json. A value read from the original APK
 * is an assertion that must hold; an unconfirmed one is ignored with the reason,
 * so the suite never quietly passes on a guess.
 */
class MechanicsGoldenTest {

    // ---- ladder
    @Test
    fun `rung_order is the recorded value`() {
        assertEquals("pixels,hdr,fps,kbps,audio,node_stability", Mechanics.Ladder.rung_order)
    }
    @Test
    fun `resolution_6k_min_px is the recorded value`() {
        assertEquals(5000, Mechanics.Ladder.resolution_6k_min_px)
    }
    @Test
    fun `resolution_4k_min_px is the recorded value`() {
        assertEquals(3400, Mechanics.Ladder.resolution_4k_min_px)
    }
    @Test
    fun `resolution_1440p_min_px is the recorded value`() {
        assertEquals(2400, Mechanics.Ladder.resolution_1440p_min_px)
    }
    @Test
    fun `resolution_1080p_min_px is the recorded value`() {
        assertEquals(1700, Mechanics.Ladder.resolution_1080p_min_px)
    }
    @Test
    fun `resolution_720p_min_px is the recorded value`() {
        assertEquals(1200, Mechanics.Ladder.resolution_720p_min_px)
    }
    @Ignore("design choice: no counterpart in the original APK")
    @Test
    fun `multi_rung_1 is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("720p25 3500kbps", Mechanics.Ladder.multi_rung_1)
    }
    @Ignore("design choice: no counterpart in the original APK")
    @Test
    fun `multi_rung_2 is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("1080p25 6500kbps", Mechanics.Ladder.multi_rung_2)
    }
    @Ignore("design choice: no counterpart in the original APK")
    @Test
    fun `multi_rung_3 is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("1080p50 HDR10 9000kbps", Mechanics.Ladder.multi_rung_3)
    }
    @Ignore("design choice: no counterpart in the original APK")
    @Test
    fun `multi_rung_4 is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("2160p25 HDR10 14000kbps", Mechanics.Ladder.multi_rung_4)
    }
    @Ignore("design choice: no counterpart in the original APK")
    @Test
    fun `multi_rung_5 is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("2160p50 HDR10 5.1 20000kbps", Mechanics.Ladder.multi_rung_5)
    }
    @Ignore("design choice: no counterpart in the original APK")
    @Test
    fun `chain_1080 is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("x2 SR + CAS + RCAS", Mechanics.Ladder.chain_1080)
    }
    @Ignore("design choice: no counterpart in the original APK")
    @Test
    fun `chain_1440 is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("x2.7 SR + deband + tone-map PQ to HLG", Mechanics.Ladder.chain_1440)
    }
    @Ignore("design choice: no counterpart in the original APK")
    @Test
    fun `chain_2160 is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("x4 SR + deband + tone-map PQ to HDR10 + dither", Mechanics.Ladder.chain_2160)
    }
    @Ignore("design choice: no counterpart in the original APK")
    @Test
    fun `chain_6k is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("x1.5 SR + detail synthesis + dither", Mechanics.Ladder.chain_6k)
    }
    @Ignore("design choice: no counterpart in the original APK")
    @Test
    fun `bitrate_600p is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals(1800, Mechanics.Ladder.bitrate_600p)
    }
    @Ignore("design choice: no counterpart in the original APK")
    @Test
    fun `bitrate_800p is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals(3500, Mechanics.Ladder.bitrate_800p)
    }
    @Ignore("design choice: no counterpart in the original APK")
    @Test
    fun `bitrate_1100p is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals(6500, Mechanics.Ladder.bitrate_1100p)
    }
    @Ignore("design choice: no counterpart in the original APK")
    @Test
    fun `bitrate_1500p is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals(9000, Mechanics.Ladder.bitrate_1500p)
    }
    @Ignore("design choice: no counterpart in the original APK")
    @Test
    fun `bitrate_1800p is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals(11000, Mechanics.Ladder.bitrate_1800p)
    }
    @Ignore("design choice: no counterpart in the original APK")
    @Test
    fun `bitrate_2200p is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals(18000, Mechanics.Ladder.bitrate_2200p)
    }
    @Ignore("design choice: no counterpart in the original APK")
    @Test
    fun `bitrate_max is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals(24000, Mechanics.Ladder.bitrate_max)
    }
    @Test
    fun `start_rung is the recorded value`() {
        assertEquals("ceiling of the device", Mechanics.Ladder.start_rung)
    }

    // ---- buffering
    @Test
    fun `buffer_target is the recorded value`() {
        assertEquals(60, Mechanics.Buffering.buffer_target)
    }
    @Test
    fun `preroll_max is the recorded value`() {
        assertEquals(12, Mechanics.Buffering.preroll_max)
    }
    @Test
    fun `preroll_segments is the recorded value`() {
        assertEquals(3, Mechanics.Buffering.preroll_segments)
    }
    @Test
    fun `preroll_seconds_per_segment is the recorded value`() {
        assertEquals(6, Mechanics.Buffering.preroll_seconds_per_segment)
    }
    @Test
    fun `emergency_drop_buffer is the recorded value`() {
        assertEquals(4, Mechanics.Buffering.emergency_drop_buffer)
    }
    @Test
    fun `retry_times is the recorded value`() {
        assertEquals(3, Mechanics.Buffering.retry_times)
    }
    @Test
    fun `quick_switch is the recorded value`() {
        assertEquals(800, Mechanics.Buffering.quick_switch)
    }
    @Test
    fun `cache_options_ms is the recorded value`() {
        assertEquals("5000,20000,40000,60000,1000", Mechanics.Buffering.cache_options_ms)
    }
    @Test
    fun `cache_option_count is the recorded value`() {
        assertEquals(5, Mechanics.Buffering.cache_option_count)
    }
    @Test
    fun `cache_setting is the recorded value`() {
        assertEquals("cg.k4->f3604e0", Mechanics.Buffering.cache_setting)
    }
    @Test
    fun `engine_variant_setting is the recorded value`() {
        assertEquals("cg.k4->B0", Mechanics.Buffering.engine_variant_setting)
    }
    @Test
    fun `vlc_args_per_variant is the recorded value`() {
        assertEquals("4 base; +5 for variant 1, +7 for variant 2, +5 for variant 3, +4 otherwise", Mechanics.Buffering.vlc_args_per_variant)
    }

    // ---- director
    @Test
    fun `usable_throughput_factor is the recorded value`() {
        assertEquals(0.85, Mechanics.Director.usable_throughput_factor, 0.0)
    }
    @Test
    fun `degraded_bitrate_factor is the recorded value`() {
        assertEquals(1.4, Mechanics.Director.degraded_bitrate_factor, 0.0)
    }
    @Test
    fun `degraded_dropped_pct is the recorded value`() {
        assertEquals(1.0, Mechanics.Director.degraded_dropped_pct, 0.0)
    }
    @Test
    fun `degraded_buffer is the recorded value`() {
        assertEquals(20, Mechanics.Director.degraded_buffer)
    }
    @Test
    fun `thermal_curve_start is the recorded value`() {
        assertEquals(78, Mechanics.Director.thermal_curve_start)
    }
    @Test
    fun `thermal_factor_min is the recorded value`() {
        assertEquals(0.55, Mechanics.Director.thermal_factor_min, 0.0)
    }
    @Test
    fun `thermal_margin is the recorded value`() {
        assertEquals(6, Mechanics.Director.thermal_margin)
    }
    @Test
    fun `dropped_factor is the recorded value`() {
        assertEquals(0.9, Mechanics.Director.dropped_factor, 0.0)
    }
    @Test
    fun `switch_floor is the recorded value`() {
        assertEquals(40, Mechanics.Director.switch_floor)
    }
    @Test
    fun `hysteresis is the recorded value`() {
        assertEquals(20, Mechanics.Director.hysteresis)
    }
    @Test
    fun `max_switches is the recorded value`() {
        assertEquals(4, Mechanics.Director.max_switches)
    }
    @Test
    fun `canary_factor is the recorded value`() {
        assertEquals(1.5, Mechanics.Director.canary_factor, 0.0)
    }
    @Test
    fun `canary_buffer_floor is the recorded value`() {
        assertEquals(0.6, Mechanics.Director.canary_buffer_floor, 0.0)
    }
    @Test
    fun `recovery_clean is the recorded value`() {
        assertEquals(30, Mechanics.Director.recovery_clean)
    }
    @Test
    fun `watchdog_fps_ratio is the recorded value`() {
        assertEquals(0.85, Mechanics.Director.watchdog_fps_ratio, 0.0)
    }
    @Test
    fun `watchdog_window is the recorded value`() {
        assertEquals(2, Mechanics.Director.watchdog_window)
    }
    @Test
    fun `director_interval is the recorded value`() {
        assertEquals(500, Mechanics.Director.director_interval)
    }
    @Test
    fun `director_mode is the recorded value`() {
        assertEquals("Rules (offline)", Mechanics.Director.director_mode)
    }

    // ---- devices
    @Ignore("design choice: no counterpart in the original APK")
    @Test
    fun `device_profile_0 is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("Desktop 3840x2160@60 120Mbps HDR10 5.1 16GB 85C 6K yes", Mechanics.Devices.device_profile_0)
    }
    @Ignore("design choice: no counterpart in the original APK")
    @Test
    fun `device_profile_1 is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("Amlogic S905X4 3840x2160@60 80Mbps HDR10 stereo 4GB 95C no", Mechanics.Devices.device_profile_1)
    }
    @Ignore("design choice: no counterpart in the original APK")
    @Test
    fun `device_profile_2 is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("Rockchip RK3588 3840x2160@60 120Mbps DV 5.1 8GB 85C 6K yes", Mechanics.Devices.device_profile_2)
    }
    @Ignore("design choice: no counterpart in the original APK")
    @Test
    fun `device_profile_3 is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("4K stick 3840x2160@30 40Mbps HDR10 stereo 2GB 80C no", Mechanics.Devices.device_profile_3)
    }
    @Ignore("design choice: no counterpart in the original APK")
    @Test
    fun `device_profile_4 is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("1GB box 1920x1080@30 14Mbps SDR mono 1GB 70C no", Mechanics.Devices.device_profile_4)
    }

    // ---- settings
    @Test
    fun `hud_style is the recorded value`() {
        assertEquals("Style 2", Mechanics.Settings.hud_style)
    }
    @Test
    fun `menu_hide_seconds is the recorded value`() {
        assertEquals(5, Mechanics.Settings.menu_hide_seconds)
    }
    @Test
    fun `show_numbers is the recorded value`() {
        assertEquals(true, Mechanics.Settings.show_numbers)
    }
    @Test
    fun `show_quality is the recorded value`() {
        assertEquals(true, Mechanics.Settings.show_quality)
    }
    @Test
    fun `stream_tech_chip is the recorded value`() {
        assertEquals(true, Mechanics.Settings.stream_tech_chip)
    }
    @Test
    fun `remove_sd is the recorded value`() {
        assertEquals(true, Mechanics.Settings.remove_sd)
    }
    @Test
    fun `merge_categories is the recorded value`() {
        assertEquals(false, Mechanics.Settings.merge_categories)
    }
    @Test
    fun `audio_delay_step is the recorded value`() {
        assertEquals(50, Mechanics.Settings.audio_delay_step)
    }
    @Test
    fun `audio_delay_units is the recorded value`() {
        assertEquals("ms in, microseconds inside VLC", Mechanics.Settings.audio_delay_units)
    }
    @Test
    fun `hud_style_count is the recorded value`() {
        assertEquals(8, Mechanics.Settings.hud_style_count)
    }
    @Test
    fun `hud_layout_ids is the recorded value`() {
        assertEquals("2131624232..2131624237", Mechanics.Settings.hud_layout_ids)
    }
    @Test
    fun `settings_count is the recorded value`() {
        assertEquals(275, Mechanics.Settings.settings_count)
    }
    @Test
    fun `preference_key_encryption is the recorded value`() {
        assertEquals("jc.a->a(long) decrypts every key and label at runtime", Mechanics.Settings.preference_key_encryption)
    }
    @Test
    fun `volume_default is the recorded value`() {
        assertEquals(100, Mechanics.Settings.volume_default)
    }
    @Ignore("design choice: no counterpart in the original APK")
    @Test
    fun `secret_mask_length is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals(8, Mechanics.Settings.secret_mask_length)
    }

    // ---- guide
    @Ignore("design choice: no counterpart in the original APK")
    @Test
    fun `guide_hours is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals(3.0, Mechanics.Guide.guide_hours, 0.0)
    }
    @Ignore("design choice: no counterpart in the original APK")
    @Test
    fun `guide_transparency is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals(0.35, Mechanics.Guide.guide_transparency, 0.0)
    }

    // ---- look
    @Test
    fun `supersample is the recorded value`() {
        assertEquals(2, Mechanics.Look.supersample)
    }
    @Test
    fun `screenshot_frames is the recorded value`() {
        assertEquals(120, Mechanics.Look.screenshot_frames)
    }
    @Test
    fun `window_default is the recorded value`() {
        assertEquals("1440x900", Mechanics.Look.window_default)
    }
    @Test
    fun `backdrop is the recorded value`() {
        assertEquals("#090C14", Mechanics.Look.backdrop)
    }
    @Test
    fun `accent_mint is the recorded value`() {
        assertEquals("#5BE9C8", Mechanics.Look.accent_mint)
    }
    @Test
    fun `accent_blue is the recorded value`() {
        assertEquals("#7AA2FF", Mechanics.Look.accent_blue)
    }

    // ---- library
    @Ignore("design choice: no counterpart in the original APK")
    @Test
    fun `channels_rendered is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals(24, Mechanics.Library.channels_rendered)
    }
    @Ignore("design choice: no counterpart in the original APK")
    @Test
    fun `epg_span is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("-1d..+2d", Mechanics.Library.epg_span)
    }

    // ---- player
    @Test
    fun `hud_refresh_throttle_ms is the recorded value`() {
        assertEquals(1000, Mechanics.Player.hud_refresh_throttle_ms)
    }
    @Test
    fun `mute_volume is the recorded value`() {
        assertEquals("100/0", Mechanics.Player.mute_volume)
    }
    @Test
    fun `bitrate_source is the recorded value`() {
        assertEquals("IMedia\$VideoTrack->bitrate (decoder-reported)", Mechanics.Player.bitrate_source)
    }
    @Test
    fun `mute_rule is the recorded value`() {
        assertEquals("volume 0 -> 100, otherwise -> 0", Mechanics.Player.mute_rule)
    }
    @Test
    fun `audio_delay_vlc_factor is the recorded value`() {
        assertEquals(1000, Mechanics.Player.audio_delay_vlc_factor)
    }
    @Test
    fun `framerate_rule is the recorded value`() {
        assertEquals("frameRateNum / frameRateDen", Mechanics.Player.framerate_rule)
    }
    @Test
    fun `framerate_invalid is the recorded value`() {
        assertEquals(-1.0, Mechanics.Player.framerate_invalid, 0.0)
    }
    @Test
    fun `track_kind_codes is the recorded value`() {
        assertEquals("1=audio, 2=video, 3=spu", Mechanics.Player.track_kind_codes)
    }
    @Test
    fun `track_list_unknown_code is the recorded value`() {
        assertEquals("12", Mechanics.Player.track_list_unknown_code)
    }
    @Test
    fun `quality_style_setting is the recorded value`() {
        assertEquals("cg.k4->C3", Mechanics.Player.quality_style_setting)
    }
    @Test
    fun `quality_style_values is the recorded value`() {
        assertEquals("hd,num", Mechanics.Player.quality_style_values)
    }
    @Test
    fun `res_class_hd_min_h is the recorded value`() {
        assertEquals(720, Mechanics.Player.res_class_hd_min_h)
    }
    @Test
    fun `res_class_fhd_min_h is the recorded value`() {
        assertEquals(1080, Mechanics.Player.res_class_fhd_min_h)
    }
    @Test
    fun `res_class_2k_min_h is the recorded value`() {
        assertEquals(1440, Mechanics.Player.res_class_2k_min_h)
    }
    @Test
    fun `res_class_4k_min_h is the recorded value`() {
        assertEquals(2160, Mechanics.Player.res_class_4k_min_h)
    }
    @Test
    fun `res_class_8k_min_h is the recorded value`() {
        assertEquals(4320, Mechanics.Player.res_class_8k_min_h)
    }
    @Test
    fun `res_pair_720p is the recorded value`() {
        assertEquals("1280x720", Mechanics.Player.res_pair_720p)
    }
    @Test
    fun `res_pair_1080p is the recorded value`() {
        assertEquals("1920x1080", Mechanics.Player.res_pair_1080p)
    }
    @Test
    fun `res_pair_1440p is the recorded value`() {
        assertEquals("2560x1440", Mechanics.Player.res_pair_1440p)
    }
    @Test
    fun `res_pair_2160p is the recorded value`() {
        assertEquals("3840x2160", Mechanics.Player.res_pair_2160p)
    }
    @Test
    fun `res_pair_4320p is the recorded value`() {
        assertEquals("7680x4320", Mechanics.Player.res_pair_4320p)
    }
    @Test
    fun `res_pair_separator is the recorded value`() {
        assertEquals(215, Mechanics.Player.res_pair_separator)
    }
    @Test
    fun `bitrate_divisor is the recorded value`() {
        assertEquals(1048576, Mechanics.Player.bitrate_divisor)
    }
    @Test
    fun `bitrate_min_shown_bps is the recorded value`() {
        assertEquals(1024, Mechanics.Player.bitrate_min_shown_bps)
    }
    @Test
    fun `bitrate_round_factor is the recorded value`() {
        assertEquals(10, Mechanics.Player.bitrate_round_factor)
    }
    @Test
    fun `fps_min_shown is the recorded value`() {
        assertEquals(1.0, Mechanics.Player.fps_min_shown, 0.0)
    }
    @Test
    fun `mono_max_channels is the recorded value`() {
        assertEquals(1, Mechanics.Player.mono_max_channels)
    }
    @Test
    fun `surround_5_1_max_channels is the recorded value`() {
        assertEquals(5, Mechanics.Player.surround_5_1_max_channels)
    }
    @Test
    fun `surround_7_1_channels is the recorded value`() {
        assertEquals(8, Mechanics.Player.surround_7_1_channels)
    }
    @Test
    fun `vlc_data_path is the recorded value`() {
        assertEquals("/system/usr/share", Mechanics.Player.vlc_data_path)
    }
    @Test
    fun `jni_volume_failure is the recorded value`() {
        assertEquals(-1, Mechanics.Player.jni_volume_failure)
    }
    @Test
    fun `jni_video_track_failure is the recorded value`() {
        assertEquals(-2, Mechanics.Player.jni_video_track_failure)
    }
    @Test
    fun `media_track_type_audio is the recorded value`() {
        assertEquals(0, Mechanics.Player.media_track_type_audio)
    }
    @Test
    fun `media_track_type_video is the recorded value`() {
        assertEquals(1, Mechanics.Player.media_track_type_video)
    }
    @Test
    fun `media_track_type_text is the recorded value`() {
        assertEquals(2, Mechanics.Player.media_track_type_text)
    }
    @Test
    fun `media_track_type_unknown is the recorded value`() {
        assertEquals(-1, Mechanics.Player.media_track_type_unknown)
    }
    @Test
    fun `media_track_bitrate_word is the recorded value`() {
        assertEquals(8, Mechanics.Player.media_track_bitrate_word)
    }
    @Test
    fun `audio_delay_native_passthrough is the recorded value`() {
        assertEquals(1, Mechanics.Player.audio_delay_native_passthrough)
    }
    @Test
    fun `engine_fallback_failures is the recorded value`() {
        assertEquals(3, Mechanics.Player.engine_fallback_failures)
    }

    // ---- probe
    @Test
    fun `probe_version is the recorded value`() {
        assertEquals(1, Mechanics.Probe.probe_version)
    }
    @Test
    fun `fallback_max_width_px is the recorded value`() {
        assertEquals(1920, Mechanics.Probe.fallback_max_width_px)
    }
    @Test
    fun `fallback_max_height_px is the recorded value`() {
        assertEquals(1080, Mechanics.Probe.fallback_max_height_px)
    }
    @Test
    fun `fallback_max_fps is the recorded value`() {
        assertEquals(30, Mechanics.Probe.fallback_max_fps)
    }
    @Test
    fun `fallback_dynamic_range is the recorded value`() {
        assertEquals("SDR", Mechanics.Probe.fallback_dynamic_range)
    }
    @Test
    fun `fallback_tunneled_playback is the recorded value`() {
        assertEquals(false, Mechanics.Probe.fallback_tunneled_playback)
    }
    @Test
    fun `fallback_ml_upscaling is the recorded value`() {
        assertEquals(false, Mechanics.Probe.fallback_ml_upscaling)
    }
    @Test
    fun `tunnel_default_enabled is the recorded value`() {
        assertEquals(false, Mechanics.Probe.tunnel_default_enabled)
    }
    @Test
    fun `coherent_facts_required is the recorded value`() {
        assertEquals(true, Mechanics.Probe.coherent_facts_required)
    }
    @Test
    fun `coherent_facts_rule is the recorded value`() {
        assertEquals("width, height and fps must be positive; maxWidth <= displayWidth; HDR only with a wide-color display", Mechanics.Probe.coherent_facts_rule)
    }
    @Test
    fun `quirks_require_probe_confirmation is the recorded value`() {
        assertEquals(true, Mechanics.Probe.quirks_require_probe_confirmation)
    }
    @Test
    fun `model_name_resolution_ceiling is the recorded value`() {
        assertEquals(false, Mechanics.Probe.model_name_resolution_ceiling)
    }
    @Test
    fun `model_name_codec_ceiling is the recorded value`() {
        assertEquals(false, Mechanics.Probe.model_name_codec_ceiling)
    }

    // ---- budget
    @Test
    fun `ram_class_2gb_max_mb is the recorded value`() {
        assertEquals(2048, Mechanics.Budget.ram_class_2gb_max_mb)
    }
    @Test
    fun `ram_class_4gb_min_mb is the recorded value`() {
        assertEquals(4096, Mechanics.Budget.ram_class_4gb_min_mb)
    }
    @Test
    fun `cache_budget_2gb_mb is the recorded value`() {
        assertEquals(32, Mechanics.Budget.cache_budget_2gb_mb)
    }
    @Test
    fun `cache_budget_mid_mb is the recorded value`() {
        assertEquals(48, Mechanics.Budget.cache_budget_mid_mb)
    }
    @Test
    fun `cache_budget_4gb_mb is the recorded value`() {
        assertEquals(64, Mechanics.Budget.cache_budget_4gb_mb)
    }
    @Test
    fun `target_buffer_seconds_cap is the recorded value`() {
        assertEquals(90, Mechanics.Budget.target_buffer_seconds_cap)
    }
    @Test
    fun `target_buffer_seconds_floor is the recorded value`() {
        assertEquals(30, Mechanics.Budget.target_buffer_seconds_floor)
    }
    @Test
    fun `target_buffer_seconds_panic is the recorded value`() {
        assertEquals(15, Mechanics.Budget.target_buffer_seconds_panic)
    }
    @Test
    fun `target_buffer_bytes_never_negative is the recorded value`() {
        assertEquals(true, Mechanics.Budget.target_buffer_bytes_never_negative)
    }
    @Test
    fun `target_buffer_bytes_rule is the recorded value`() {
        assertEquals("always set an explicit positive byte count; -1 (unbounded) is forbidden on <=2GB", Mechanics.Budget.target_buffer_bytes_rule)
    }
    @Test
    fun `sixk_min_ram_mb is the recorded value`() {
        assertEquals(4096, Mechanics.Budget.sixk_min_ram_mb)
    }
    @Test
    fun `bits_per_byte is the recorded value`() {
        assertEquals(8, Mechanics.Budget.bits_per_byte)
    }
    @Test
    fun `bytes_per_megabyte is the recorded value`() {
        assertEquals(1048576, Mechanics.Budget.bytes_per_megabyte)
    }

    // ---- thermal
    @Test
    fun `severe_stepdown_seconds is the recorded value`() {
        assertEquals(90, Mechanics.Thermal.severe_stepdown_seconds)
    }
    @Test
    fun `severe_stepdown_rungs is the recorded value`() {
        assertEquals(1, Mechanics.Thermal.severe_stepdown_rungs)
    }
    @Test
    fun `watchdog_interval_ms is the recorded value`() {
        assertEquals(15000, Mechanics.Thermal.watchdog_interval_ms)
    }
    @Test
    fun `proxy_api_min is the recorded value`() {
        assertEquals(21, Mechanics.Thermal.proxy_api_min)
    }
    @Test
    fun `proxy_api_max is the recorded value`() {
        assertEquals(28, Mechanics.Thermal.proxy_api_max)
    }
    @Test
    fun `proxy_source is the recorded value`() {
        assertEquals("BatteryManager ACTION_BATTERY_CHANGED EXTRA_TEMPERATURE, tenths of a degree Celsius", Mechanics.Thermal.proxy_source)
    }

    // ---- decoder
    @Test
    fun `max_instances_quirk_box is the recorded value`() {
        assertEquals(1, Mechanics.Decoder.max_instances_quirk_box)
    }
    @Test
    fun `multiview_max_panels_2gb is the recorded value`() {
        assertEquals(2, Mechanics.Decoder.multiview_max_panels_2gb)
    }
    @Test
    fun `multiview_max_panels_default is the recorded value`() {
        assertEquals(4, Mechanics.Decoder.multiview_max_panels_default)
    }
    @Test
    fun `two_gb_max_width_px is the recorded value`() {
        assertEquals(1920, Mechanics.Decoder.two_gb_max_width_px)
    }
    @Test
    fun `two_gb_max_height_px is the recorded value`() {
        assertEquals(1080, Mechanics.Decoder.two_gb_max_height_px)
    }
    @Test
    fun `two_gb_max_fps is the recorded value`() {
        assertEquals(60, Mechanics.Decoder.two_gb_max_fps)
    }
    @Test
    fun `pip_enabled is the recorded value`() {
        assertEquals(true, Mechanics.Decoder.pip_enabled)
    }

    // ---- conformance
    @Test
    fun `soak_seconds is the recorded value`() {
        assertEquals(7200, Mechanics.Conformance.soak_seconds)
    }
    @Test
    fun `sample_interval_seconds is the recorded value`() {
        assertEquals(60, Mechanics.Conformance.sample_interval_seconds)
    }
    @Test
    fun `zap_count is the recorded value`() {
        assertEquals(30, Mechanics.Conformance.zap_count)
    }
    @Test
    fun `crash_buffer_empty is the recorded value`() {
        assertEquals(true, Mechanics.Conformance.crash_buffer_empty)
    }
    @Test
    fun `crash_buffer is the recorded value`() {
        assertEquals("crash", Mechanics.Conformance.crash_buffer)
    }
    @Test
    fun `api_min is the recorded value`() {
        assertEquals(21, Mechanics.Conformance.api_min)
    }
    @Test
    fun `api_max is the recorded value`() {
        assertEquals(36, Mechanics.Conformance.api_max)
    }
    @Test
    fun `quirk_firetv_aftka_id is the recorded value`() {
        assertEquals("firetv/aftka", Mechanics.Conformance.quirk_firetv_aftka_id)
    }
    @Test
    fun `quirk_firetv_aftka_confirms is the recorded value`() {
        assertEquals("gms_available=false", Mechanics.Conformance.quirk_firetv_aftka_confirms)
    }
    @Test
    fun `quirk_xiaomi_mitv_id is the recorded value`() {
        assertEquals("xiaomi/mitv-afmu1", Mechanics.Conformance.quirk_xiaomi_mitv_id)
    }
    @Test
    fun `quirk_xiaomi_mitv_confirms is the recorded value`() {
        assertEquals("thermal_status_supported=true", Mechanics.Conformance.quirk_xiaomi_mitv_confirms)
    }
    @Test
    fun `quirk_any_2gb_id is the recorded value`() {
        assertEquals("any-2gb", Mechanics.Conformance.quirk_any_2gb_id)
    }
    @Test
    fun `quirk_any_2gb_confirms is the recorded value`() {
        assertEquals("ram_total_mb<=2048", Mechanics.Conformance.quirk_any_2gb_confirms)
    }

    // ---- shader
    @Test
    fun `frame_window_frames is the recorded value`() {
        assertEquals(120, Mechanics.Shader.frame_window_frames)
    }
    @Test
    fun `frame_p95_quantile is the recorded value`() {
        assertEquals(0.95, Mechanics.Shader.frame_p95_quantile, 0.0)
    }
    @Test
    fun `frame_budget_ratio is the recorded value`() {
        assertEquals(0.9, Mechanics.Shader.frame_budget_ratio, 0.0)
    }

    // ---- ll
    @Test
    fun `target_offset_ll_ms is the recorded value`() {
        assertEquals(2500, Mechanics.Ll.target_offset_ll_ms)
    }
    @Test
    fun `target_offset_stable_ms is the recorded value`() {
        assertEquals(9000, Mechanics.Ll.target_offset_stable_ms)
    }
    @Test
    fun `min_playback_speed is the recorded value`() {
        assertEquals(0.97, Mechanics.Ll.min_playback_speed, 0.0)
    }
    @Test
    fun `max_playback_speed is the recorded value`() {
        assertEquals(1.03, Mechanics.Ll.max_playback_speed, 0.0)
    }
    @Test
    fun `target_latency_ms is the recorded value`() {
        assertEquals(6000, Mechanics.Ll.target_latency_ms)
    }

    // ---- lua
    @Test
    fun `callback_budget_ms is the recorded value`() {
        assertEquals(250, Mechanics.Lua.callback_budget_ms)
    }

    @Test
    fun `the contract holds every value and marks the sourced ones`() {
        assertEquals("value count", 183, Mechanics.VALUE_COUNT)
        assertEquals("sourced count", 157, Mechanics.SOURCED_COUNT)
    }

    @Test
    fun `the cache menu splits into five numbers in the original order`() {
        assertArrayEquals(longArrayOf(5000L, 20000L, 40000L, 60000L, 1000L),
            Mechanics.Buffering.CACHE_OPTIONS_MS)
        assertEquals(Mechanics.Buffering.cache_option_count,
            Mechanics.Buffering.CACHE_OPTIONS_MS.size)
    }
}
