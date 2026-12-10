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
    @Ignore("verify: no APK evidence yet - prototype value")
    @Test
    fun `multi_rung_1 is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("720p25 3500kbps", Mechanics.Ladder.multi_rung_1)
    }
    @Ignore("verify: no APK evidence yet - prototype value")
    @Test
    fun `multi_rung_2 is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("1080p25 6500kbps", Mechanics.Ladder.multi_rung_2)
    }
    @Ignore("verify: no APK evidence yet - prototype value")
    @Test
    fun `multi_rung_3 is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("1080p50 HDR10 9000kbps", Mechanics.Ladder.multi_rung_3)
    }
    @Ignore("verify: no APK evidence yet - prototype value")
    @Test
    fun `multi_rung_4 is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("2160p25 HDR10 14000kbps", Mechanics.Ladder.multi_rung_4)
    }
    @Ignore("verify: no APK evidence yet - prototype value")
    @Test
    fun `multi_rung_5 is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("2160p50 HDR10 5.1 20000kbps", Mechanics.Ladder.multi_rung_5)
    }
    @Ignore("verify: no APK evidence yet - prototype value")
    @Test
    fun `chain_1080 is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("x2 SR + CAS + RCAS", Mechanics.Ladder.chain_1080)
    }
    @Ignore("verify: no APK evidence yet - prototype value")
    @Test
    fun `chain_1440 is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("x2.7 SR + deband + tone-map PQ to HLG", Mechanics.Ladder.chain_1440)
    }
    @Ignore("verify: no APK evidence yet - prototype value")
    @Test
    fun `chain_2160 is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("x4 SR + deband + tone-map PQ to HDR10 + dither", Mechanics.Ladder.chain_2160)
    }
    @Ignore("verify: no APK evidence yet - prototype value")
    @Test
    fun `chain_6k is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("x1.5 SR + detail synthesis + dither", Mechanics.Ladder.chain_6k)
    }
    @Ignore("verify: no APK evidence yet - prototype value")
    @Test
    fun `bitrate_600p is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals(1800, Mechanics.Ladder.bitrate_600p)
    }
    @Ignore("verify: no APK evidence yet - prototype value")
    @Test
    fun `bitrate_800p is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals(3500, Mechanics.Ladder.bitrate_800p)
    }
    @Ignore("verify: no APK evidence yet - prototype value")
    @Test
    fun `bitrate_1100p is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals(6500, Mechanics.Ladder.bitrate_1100p)
    }
    @Ignore("verify: no APK evidence yet - prototype value")
    @Test
    fun `bitrate_1500p is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals(9000, Mechanics.Ladder.bitrate_1500p)
    }
    @Ignore("verify: no APK evidence yet - prototype value")
    @Test
    fun `bitrate_1800p is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals(11000, Mechanics.Ladder.bitrate_1800p)
    }
    @Ignore("verify: no APK evidence yet - prototype value")
    @Test
    fun `bitrate_2200p is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals(18000, Mechanics.Ladder.bitrate_2200p)
    }
    @Ignore("verify: no APK evidence yet - prototype value")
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
    @Ignore("verify: no APK evidence yet - prototype value")
    @Test
    fun `device_profile_0 is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("Desktop 3840x2160@60 120Mbps HDR10 5.1 16GB 85C 6K yes", Mechanics.Devices.device_profile_0)
    }
    @Ignore("verify: no APK evidence yet - prototype value")
    @Test
    fun `device_profile_1 is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("Amlogic S905X4 3840x2160@60 80Mbps HDR10 stereo 4GB 95C no", Mechanics.Devices.device_profile_1)
    }
    @Ignore("verify: no APK evidence yet - prototype value")
    @Test
    fun `device_profile_2 is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("Rockchip RK3588 3840x2160@60 120Mbps DV 5.1 8GB 85C 6K yes", Mechanics.Devices.device_profile_2)
    }
    @Ignore("verify: no APK evidence yet - prototype value")
    @Test
    fun `device_profile_3 is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals("4K stick 3840x2160@30 40Mbps HDR10 stereo 2GB 80C no", Mechanics.Devices.device_profile_3)
    }
    @Ignore("verify: no APK evidence yet - prototype value")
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

    // ---- guide
    @Ignore("verify: no APK evidence yet - prototype value")
    @Test
    fun `guide_hours is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals(3.0, Mechanics.Guide.guide_hours, 0.0)
    }
    @Ignore("verify: no APK evidence yet - prototype value")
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
    @Ignore("verify: no APK evidence yet - prototype value")
    @Test
    fun `channels_rendered is the recorded value`() {
        // TODO: confirm against the original before trusting this
        assertEquals(24, Mechanics.Library.channels_rendered)
    }
    @Ignore("verify: no APK evidence yet - prototype value")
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
    fun `the contract holds every value and marks the sourced ones`() {
        assertEquals("value count", 83, Mechanics.VALUE_COUNT)
        assertEquals("sourced count", 58, Mechanics.SOURCED_COUNT)
    }

    @Test
    fun `the cache menu splits into five numbers in the original order`() {
        assertArrayEquals(longArrayOf(5000L, 20000L, 40000L, 60000L, 1000L),
            Mechanics.Buffering.CACHE_OPTIONS_MS)
        assertEquals(Mechanics.Buffering.cache_option_count,
            Mechanics.Buffering.CACHE_OPTIONS_MS.size)
    }
}
