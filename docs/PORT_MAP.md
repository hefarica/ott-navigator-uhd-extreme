# Port map: value to Kotlin to test

Generated from `app/mechanics.json` by `tools/gen_port_mechanics.py`. 
Every row is one value of the contract, the constant that holds it, the test that
pins it, and where the value came from. Rows with an `ev_` id were read out of the
original APK's code; rows marked **unconfirmed** are prototype values that still
need checking against the original.

| Value | Kotlin constant | Golden test | Origin |
|---|---|---|---|
| `rung_order` | `Mechanics.Ladder.rung_order` | `rung_order is the recorded value` | designed (core.Variant.key) |
| `resolution_6k_min_px` | `Mechanics.Ladder.resolution_6k_min_px` | `resolution_6k_min_px is the recorded value` | designed |
| `resolution_4k_min_px` | `Mechanics.Ladder.resolution_4k_min_px` | `resolution_4k_min_px is the recorded value` | designed |
| `resolution_1440p_min_px` | `Mechanics.Ladder.resolution_1440p_min_px` | `resolution_1440p_min_px is the recorded value` | designed |
| `resolution_1080p_min_px` | `Mechanics.Ladder.resolution_1080p_min_px` | `resolution_1080p_min_px is the recorded value` | designed |
| `resolution_720p_min_px` | `Mechanics.Ladder.resolution_720p_min_px` | `resolution_720p_min_px is the recorded value` | designed |
| `multi_rung_1` | `Mechanics.Ladder.multi_rung_1` | `multi_rung_1 is the recorded value` | **unconfirmed** (prototype) |
| `multi_rung_2` | `Mechanics.Ladder.multi_rung_2` | `multi_rung_2 is the recorded value` | **unconfirmed** (prototype) |
| `multi_rung_3` | `Mechanics.Ladder.multi_rung_3` | `multi_rung_3 is the recorded value` | **unconfirmed** (prototype) |
| `multi_rung_4` | `Mechanics.Ladder.multi_rung_4` | `multi_rung_4 is the recorded value` | **unconfirmed** (prototype) |
| `multi_rung_5` | `Mechanics.Ladder.multi_rung_5` | `multi_rung_5 is the recorded value` | **unconfirmed** (prototype) |
| `chain_1080` | `Mechanics.Ladder.chain_1080` | `chain_1080 is the recorded value` | **unconfirmed** (prototype) |
| `chain_1440` | `Mechanics.Ladder.chain_1440` | `chain_1440 is the recorded value` | **unconfirmed** (prototype) |
| `chain_2160` | `Mechanics.Ladder.chain_2160` | `chain_2160 is the recorded value` | **unconfirmed** (prototype) |
| `chain_6k` | `Mechanics.Ladder.chain_6k` | `chain_6k is the recorded value` | **unconfirmed** (prototype) |
| `bitrate_600p` | `Mechanics.Ladder.bitrate_600p` | `bitrate_600p is the recorded value` | **unconfirmed** (prototype) |
| `bitrate_800p` | `Mechanics.Ladder.bitrate_800p` | `bitrate_800p is the recorded value` | **unconfirmed** (prototype) |
| `bitrate_1100p` | `Mechanics.Ladder.bitrate_1100p` | `bitrate_1100p is the recorded value` | **unconfirmed** (prototype) |
| `bitrate_1500p` | `Mechanics.Ladder.bitrate_1500p` | `bitrate_1500p is the recorded value` | **unconfirmed** (prototype) |
| `bitrate_1800p` | `Mechanics.Ladder.bitrate_1800p` | `bitrate_1800p is the recorded value` | **unconfirmed** (prototype) |
| `bitrate_2200p` | `Mechanics.Ladder.bitrate_2200p` | `bitrate_2200p is the recorded value` | **unconfirmed** (prototype) |
| `bitrate_max` | `Mechanics.Ladder.bitrate_max` | `bitrate_max is the recorded value` | **unconfirmed** (prototype) |
| `start_rung` | `Mechanics.Ladder.start_rung` | `start_rung is the recorded value` | brief §2 |
| `buffer_target` | `Mechanics.Buffering.buffer_target` | `buffer_target is the recorded value` | brief §4 |
| `preroll_max` | `Mechanics.Buffering.preroll_max` | `preroll_max is the recorded value` | brief §5 |
| `preroll_segments` | `Mechanics.Buffering.preroll_segments` | `preroll_segments is the recorded value` | brief §5 |
| `preroll_seconds_per_segment` | `Mechanics.Buffering.preroll_seconds_per_segment` | `preroll_seconds_per_segment is the recorded value` | brief §5 |
| `emergency_drop_buffer` | `Mechanics.Buffering.emergency_drop_buffer` | `emergency_drop_buffer is the recorded value` | brief §6 |
| `retry_times` | `Mechanics.Buffering.retry_times` | `retry_times is the recorded value` | brief §7 |
| `quick_switch` | `Mechanics.Buffering.quick_switch` | `quick_switch is the recorded value` | brief §7 |
| `usable_throughput_factor` | `Mechanics.Director.usable_throughput_factor` | `usable_throughput_factor is the recorded value` | brief §6 |
| `degraded_bitrate_factor` | `Mechanics.Director.degraded_bitrate_factor` | `degraded_bitrate_factor is the recorded value` | brief §6 |
| `degraded_dropped_pct` | `Mechanics.Director.degraded_dropped_pct` | `degraded_dropped_pct is the recorded value` | brief §6 |
| `degraded_buffer` | `Mechanics.Director.degraded_buffer` | `degraded_buffer is the recorded value` | brief §6 |
| `thermal_curve_start` | `Mechanics.Director.thermal_curve_start` | `thermal_curve_start is the recorded value` | brief §6 |
| `thermal_factor_min` | `Mechanics.Director.thermal_factor_min` | `thermal_factor_min is the recorded value` | brief §6 |
| `thermal_margin` | `Mechanics.Director.thermal_margin` | `thermal_margin is the recorded value` | brief §6 |
| `dropped_factor` | `Mechanics.Director.dropped_factor` | `dropped_factor is the recorded value` | brief §6 |
| `switch_floor` | `Mechanics.Director.switch_floor` | `switch_floor is the recorded value` | brief §6 |
| `hysteresis` | `Mechanics.Director.hysteresis` | `hysteresis is the recorded value` | brief §6 |
| `max_switches` | `Mechanics.Director.max_switches` | `max_switches is the recorded value` | brief §6 |
| `canary_factor` | `Mechanics.Director.canary_factor` | `canary_factor is the recorded value` | brief §6 |
| `canary_buffer_floor` | `Mechanics.Director.canary_buffer_floor` | `canary_buffer_floor is the recorded value` | brief §6 |
| `recovery_clean` | `Mechanics.Director.recovery_clean` | `recovery_clean is the recorded value` | brief §6 |
| `watchdog_fps_ratio` | `Mechanics.Director.watchdog_fps_ratio` | `watchdog_fps_ratio is the recorded value` | brief §6 |
| `watchdog_window` | `Mechanics.Director.watchdog_window` | `watchdog_window is the recorded value` | brief §6 |
| `director_interval` | `Mechanics.Director.director_interval` | `director_interval is the recorded value` | brief §8 |
| `director_mode` | `Mechanics.Director.director_mode` | `director_mode is the recorded value` | brief §8 |
| `device_profile_0` | `Mechanics.Devices.device_profile_0` | `device_profile_0 is the recorded value` | **unconfirmed** (prototype) |
| `device_profile_1` | `Mechanics.Devices.device_profile_1` | `device_profile_1 is the recorded value` | **unconfirmed** (prototype) |
| `device_profile_2` | `Mechanics.Devices.device_profile_2` | `device_profile_2 is the recorded value` | **unconfirmed** (prototype) |
| `device_profile_3` | `Mechanics.Devices.device_profile_3` | `device_profile_3 is the recorded value` | **unconfirmed** (prototype) |
| `device_profile_4` | `Mechanics.Devices.device_profile_4` | `device_profile_4 is the recorded value` | **unconfirmed** (prototype) |
| `hud_style` | `Mechanics.Settings.hud_style` | `hud_style is the recorded value` | `ev_60e7ccbc` |
| `menu_hide_seconds` | `Mechanics.Settings.menu_hide_seconds` | `menu_hide_seconds is the recorded value` | `ev_f987c7c9` |
| `show_numbers` | `Mechanics.Settings.show_numbers` | `show_numbers is the recorded value` | `ev_f987c7c9` |
| `show_quality` | `Mechanics.Settings.show_quality` | `show_quality is the recorded value` | `ev_f987c7c9` |
| `stream_tech_chip` | `Mechanics.Settings.stream_tech_chip` | `stream_tech_chip is the recorded value` | `ev_f987c7c9` |
| `remove_sd` | `Mechanics.Settings.remove_sd` | `remove_sd is the recorded value` | `ev_f987c7c9` |
| `merge_categories` | `Mechanics.Settings.merge_categories` | `merge_categories is the recorded value` | `ev_f987c7c9` |
| `guide_hours` | `Mechanics.Guide.guide_hours` | `guide_hours is the recorded value` | **unconfirmed** (prototype) |
| `guide_transparency` | `Mechanics.Guide.guide_transparency` | `guide_transparency is the recorded value` | **unconfirmed** (prototype) |
| `audio_delay_step` | `Mechanics.Settings.audio_delay_step` | `audio_delay_step is the recorded value` | `ev_2f4b5998` |
| `supersample` | `Mechanics.Look.supersample` | `supersample is the recorded value` | designed (render.S) |
| `screenshot_frames` | `Mechanics.Look.screenshot_frames` | `screenshot_frames is the recorded value` | task requirement |
| `window_default` | `Mechanics.Look.window_default` | `window_default is the recorded value` | designed |
| `backdrop` | `Mechanics.Look.backdrop` | `backdrop is the recorded value` | designed |
| `accent_mint` | `Mechanics.Look.accent_mint` | `accent_mint is the recorded value` | designed |
| `accent_blue` | `Mechanics.Look.accent_blue` | `accent_blue is the recorded value` | designed |
| `channels_rendered` | `Mechanics.Library.channels_rendered` | `channels_rendered is the recorded value` | **unconfirmed** (prototype) |
| `epg_span` | `Mechanics.Library.epg_span` | `epg_span is the recorded value` | **unconfirmed** (prototype) |
| `cache_options_ms` | `Mechanics.Buffering.cache_options_ms` | `cache_options_ms is the recorded value` | `ev_7c4aeaeb` |
| `cache_option_count` | `Mechanics.Buffering.cache_option_count` | `cache_option_count is the recorded value` | `ev_7c4aeaeb` |
| `cache_setting` | `Mechanics.Buffering.cache_setting` | `cache_setting is the recorded value` | `ev_2f4b5998` |
| `engine_variant_setting` | `Mechanics.Buffering.engine_variant_setting` | `engine_variant_setting is the recorded value` | `ev_2f4b5998` |
| `audio_delay_units` | `Mechanics.Settings.audio_delay_units` | `audio_delay_units is the recorded value` | `ev_2f4b5998` |
| `hud_style_count` | `Mechanics.Settings.hud_style_count` | `hud_style_count is the recorded value` | `ev_60e7ccbc` |
| `hud_layout_ids` | `Mechanics.Settings.hud_layout_ids` | `hud_layout_ids is the recorded value` | `ev_60e7ccbc` |
| `hud_refresh_throttle_ms` | `Mechanics.Player.hud_refresh_throttle_ms` | `hud_refresh_throttle_ms is the recorded value` | `ev_20f929a9` |
| `mute_volume` | `Mechanics.Player.mute_volume` | `mute_volume is the recorded value` | `ev_2f4b5998` |
| `bitrate_source` | `Mechanics.Player.bitrate_source` | `bitrate_source is the recorded value` | `ev_2f4b5998` |
| `settings_count` | `Mechanics.Settings.settings_count` | `settings_count is the recorded value` | `ev_656ca790` |
| `preference_key_encryption` | `Mechanics.Settings.preference_key_encryption` | `preference_key_encryption is the recorded value` | `ev_a730ba18` |
| `volume_default` | `Mechanics.Settings.volume_default` | `volume_default is the recorded value` | `ev_e316ad24` |
| `mute_rule` | `Mechanics.Player.mute_rule` | `mute_rule is the recorded value` | `ev_2f4b5998` |
| `audio_delay_vlc_factor` | `Mechanics.Player.audio_delay_vlc_factor` | `audio_delay_vlc_factor is the recorded value` | `ev_2f4b5998` |
| `framerate_rule` | `Mechanics.Player.framerate_rule` | `framerate_rule is the recorded value` | `ev_2f4b5998` |
| `framerate_invalid` | `Mechanics.Player.framerate_invalid` | `framerate_invalid is the recorded value` | `ev_2f4b5998` |
| `vlc_args_per_variant` | `Mechanics.Buffering.vlc_args_per_variant` | `vlc_args_per_variant is the recorded value` | `ev_139d1d65` |
| `track_kind_codes` | `Mechanics.Player.track_kind_codes` | `track_kind_codes is the recorded value` | `ev_2f4b5998` |
| `track_list_unknown_code` | `Mechanics.Player.track_list_unknown_code` | `track_list_unknown_code is the recorded value` | `ev_2f4b5998` |
| `quality_style_setting` | `Mechanics.Player.quality_style_setting` | `quality_style_setting is the recorded value` | `ev_461f63a3` |
| `quality_style_values` | `Mechanics.Player.quality_style_values` | `quality_style_values is the recorded value` | `ev_461f63a3` |
| `res_class_hd_min_h` | `Mechanics.Player.res_class_hd_min_h` | `res_class_hd_min_h is the recorded value` | `ev_461f63a3` |
| `res_class_fhd_min_h` | `Mechanics.Player.res_class_fhd_min_h` | `res_class_fhd_min_h is the recorded value` | `ev_461f63a3` |
| `res_class_2k_min_h` | `Mechanics.Player.res_class_2k_min_h` | `res_class_2k_min_h is the recorded value` | `ev_461f63a3` |
| `res_class_4k_min_h` | `Mechanics.Player.res_class_4k_min_h` | `res_class_4k_min_h is the recorded value` | `ev_461f63a3` |
| `res_class_8k_min_h` | `Mechanics.Player.res_class_8k_min_h` | `res_class_8k_min_h is the recorded value` | `ev_461f63a3` |
| `res_pair_720p` | `Mechanics.Player.res_pair_720p` | `res_pair_720p is the recorded value` | `ev_461f63a3` |
| `res_pair_1080p` | `Mechanics.Player.res_pair_1080p` | `res_pair_1080p is the recorded value` | `ev_461f63a3` |
| `res_pair_1440p` | `Mechanics.Player.res_pair_1440p` | `res_pair_1440p is the recorded value` | `ev_461f63a3` |
| `res_pair_2160p` | `Mechanics.Player.res_pair_2160p` | `res_pair_2160p is the recorded value` | `ev_461f63a3` |
| `res_pair_4320p` | `Mechanics.Player.res_pair_4320p` | `res_pair_4320p is the recorded value` | `ev_461f63a3` |
| `res_pair_separator` | `Mechanics.Player.res_pair_separator` | `res_pair_separator is the recorded value` | `ev_461f63a3` |
| `bitrate_divisor` | `Mechanics.Player.bitrate_divisor` | `bitrate_divisor is the recorded value` | `ev_461f63a3` |
| `bitrate_min_shown_bps` | `Mechanics.Player.bitrate_min_shown_bps` | `bitrate_min_shown_bps is the recorded value` | `ev_461f63a3` |
| `bitrate_round_factor` | `Mechanics.Player.bitrate_round_factor` | `bitrate_round_factor is the recorded value` | `ev_461f63a3` |
| `fps_min_shown` | `Mechanics.Player.fps_min_shown` | `fps_min_shown is the recorded value` | `ev_461f63a3` |
| `mono_max_channels` | `Mechanics.Player.mono_max_channels` | `mono_max_channels is the recorded value` | `ev_461f63a3` |
| `surround_5_1_max_channels` | `Mechanics.Player.surround_5_1_max_channels` | `surround_5_1_max_channels is the recorded value` | `ev_461f63a3` |
| `surround_7_1_channels` | `Mechanics.Player.surround_7_1_channels` | `surround_7_1_channels is the recorded value` | `ev_461f63a3` |
| `vlc_data_path` | `Mechanics.Player.vlc_data_path` | `vlc_data_path is the recorded value` | `ev_306e819d` |
| `jni_volume_failure` | `Mechanics.Player.jni_volume_failure` | `jni_volume_failure is the recorded value` | `ev_1e4e796a` |
| `jni_video_track_failure` | `Mechanics.Player.jni_video_track_failure` | `jni_video_track_failure is the recorded value` | `ev_e64f481b` |
| `media_track_type_audio` | `Mechanics.Player.media_track_type_audio` | `media_track_type_audio is the recorded value` | `ev_23d87068` |
| `media_track_type_video` | `Mechanics.Player.media_track_type_video` | `media_track_type_video is the recorded value` | `ev_23d87068` |
| `media_track_type_text` | `Mechanics.Player.media_track_type_text` | `media_track_type_text is the recorded value` | `ev_23d87068` |
| `media_track_type_unknown` | `Mechanics.Player.media_track_type_unknown` | `media_track_type_unknown is the recorded value` | `ev_23d87068` |
| `media_track_bitrate_word` | `Mechanics.Player.media_track_bitrate_word` | `media_track_bitrate_word is the recorded value` | `ev_23d87068` |
| `audio_delay_native_passthrough` | `Mechanics.Player.audio_delay_native_passthrough` | `audio_delay_native_passthrough is the recorded value` | `ev_21c067a1` |

Totals: 120 values, 95 sourced, 25 unconfirmed.
