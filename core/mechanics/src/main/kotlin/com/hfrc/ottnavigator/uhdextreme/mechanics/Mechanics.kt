// GENERATED FILE - do not edit by hand.
// Source of truth: app/mechanics.json (version 1).
// Regenerate: python tools/gen_port_mechanics.py
package com.hfrc.ottnavigator.uhdextreme.mechanics

/**
 * Every number this port relies on, in one place. Values read from the original
 * APK are marked with the evidence id of the disassembly that showed them;
 * the rest were carried over from the desktop prototype and still need
 * confirming. Nothing else in the code base may repeat these literals.
 */
object Mechanics {
    /** How many values the contract holds. */
    const val VALUE_COUNT: Int = 120

    /** How many of them are backed by a recorded source. */
    const val SOURCED_COUNT: Int = 95

    object Ladder {
        /** designed (core.Variant.key) (field order) */
        const val rung_order: String = "pixels,hdr,fps,kbps,audio,node_stability"
        /** designed (px wide) */
        const val resolution_6k_min_px: Int = 5000
        /** designed (px wide) */
        const val resolution_4k_min_px: Int = 3400
        /** designed (px wide) */
        const val resolution_1440p_min_px: Int = 2400
        /** designed (px wide) */
        const val resolution_1080p_min_px: Int = 1700
        /** designed (px wide) */
        const val resolution_720p_min_px: Int = 1200
        /** prototype value - not yet confirmed (rung) */
        const val multi_rung_1: String = "720p25 3500kbps"
        /** prototype value - not yet confirmed (rung) */
        const val multi_rung_2: String = "1080p25 6500kbps"
        /** prototype value - not yet confirmed (rung) */
        const val multi_rung_3: String = "1080p50 HDR10 9000kbps"
        /** prototype value - not yet confirmed (rung) */
        const val multi_rung_4: String = "2160p25 HDR10 14000kbps"
        /** prototype value - not yet confirmed (rung) */
        const val multi_rung_5: String = "2160p50 HDR10 5.1 20000kbps"
        /** prototype value - not yet confirmed (text) */
        const val chain_1080: String = "x2 SR + CAS + RCAS"
        /** prototype value - not yet confirmed (text) */
        const val chain_1440: String = "x2.7 SR + deband + tone-map PQ to HLG"
        /** prototype value - not yet confirmed (text) */
        const val chain_2160: String = "x4 SR + deband + tone-map PQ to HDR10 + dither"
        /** prototype value - not yet confirmed (text) */
        const val chain_6k: String = "x1.5 SR + detail synthesis + dither"
        /** prototype value - not yet confirmed (kbps) */
        const val bitrate_600p: Int = 1800
        /** prototype value - not yet confirmed (kbps) */
        const val bitrate_800p: Int = 3500
        /** prototype value - not yet confirmed (kbps) */
        const val bitrate_1100p: Int = 6500
        /** prototype value - not yet confirmed (kbps) */
        const val bitrate_1500p: Int = 9000
        /** prototype value - not yet confirmed (kbps) */
        const val bitrate_1800p: Int = 11000
        /** prototype value - not yet confirmed (kbps) */
        const val bitrate_2200p: Int = 18000
        /** prototype value - not yet confirmed (kbps) */
        const val bitrate_max: Int = 24000
        /** brief §2 (rule) */
        const val start_rung: String = "ceiling of the device"
    }

    object Buffering {
        /** brief §4 (s) */
        const val buffer_target: Int = 60
        /** brief §5 (s) */
        const val preroll_max: Int = 12
        /** brief §5 (segments) */
        const val preroll_segments: Int = 3
        /** brief §5 (s) */
        const val preroll_seconds_per_segment: Int = 6
        /** brief §6 (s) */
        const val emergency_drop_buffer: Int = 4
        /** brief §7 (attempts) */
        const val retry_times: Int = 3
        /** brief §7 (ms) */
        const val quick_switch: Int = 800
        /** APK dex ag.a->f235b:[I (ms) */
        const val cache_options_ms: String = "5000,20000,40000,60000,1000"
        /** APK dex ag.a->f235b:[I (options) */
        const val cache_option_count: Int = 5
        /** APK dex ng.a-><init>: ag.a.b(ctx, i(k4.B0), i(k4.f3604e0), ...) (preference) */
        const val cache_setting: String = "cg.k4->f3604e0"
        /** APK dex ng.a-><init> (preference) */
        const val engine_variant_setting: String = "cg.k4->B0"
        /** APK dex ag.a->b(...) offsets 0x0078..0x01d1 (options) */
        const val vlc_args_per_variant: String = "4 base; +5 for variant 1, +7 for variant 2, +5 for variant 3, +4 otherwise"

        /** The cache menu as numbers, split from [cache_options_ms]. */
        val CACHE_OPTIONS_MS: LongArray =
            cache_options_ms.split(',').map { it.trim().toLong() }.toLongArray()
    }

    object Director {
        /** brief §6 (ratio) */
        const val usable_throughput_factor: Double = 0.85
        /** brief §6 (ratio) */
        const val degraded_bitrate_factor: Double = 1.4
        /** brief §6 (%) */
        const val degraded_dropped_pct: Double = 1.0
        /** brief §6 (s) */
        const val degraded_buffer: Int = 20
        /** brief §6 (degC) */
        const val thermal_curve_start: Int = 78
        /** brief §6 (ratio) */
        const val thermal_factor_min: Double = 0.55
        /** brief §6 (degC) */
        const val thermal_margin: Int = 6
        /** brief §6 (ratio) */
        const val dropped_factor: Double = 0.9
        /** brief §6 (s) */
        const val switch_floor: Int = 40
        /** brief §6 (s) */
        const val hysteresis: Int = 20
        /** brief §6 (per 60 s) */
        const val max_switches: Int = 4
        /** brief §6 (ratio) */
        const val canary_factor: Double = 1.5
        /** brief §6 (x buffer floor) */
        const val canary_buffer_floor: Double = 0.6
        /** brief §6 (s) */
        const val recovery_clean: Int = 30
        /** brief §6 (ratio) */
        const val watchdog_fps_ratio: Double = 0.85
        /** brief §6 (s) */
        const val watchdog_window: Int = 2
        /** brief §8 (ms) */
        const val director_interval: Int = 500
        /** brief §8 (mode) */
        const val director_mode: String = "Rules (offline)"
    }

    object Devices {
        /** prototype value - not yet confirmed (profile) */
        const val device_profile_0: String = "Desktop 3840x2160@60 120Mbps HDR10 5.1 16GB 85C 6K yes"
        /** prototype value - not yet confirmed (profile) */
        const val device_profile_1: String = "Amlogic S905X4 3840x2160@60 80Mbps HDR10 stereo 4GB 95C no"
        /** prototype value - not yet confirmed (profile) */
        const val device_profile_2: String = "Rockchip RK3588 3840x2160@60 120Mbps DV 5.1 8GB 85C 6K yes"
        /** prototype value - not yet confirmed (profile) */
        const val device_profile_3: String = "4K stick 3840x2160@30 40Mbps HDR10 stereo 2GB 80C no"
        /** prototype value - not yet confirmed (profile) */
        const val device_profile_4: String = "1GB box 1920x1080@30 14Mbps SDR mono 1GB 70C no"
    }

    object Settings {
        /** APK dex PlayerHud#c: cg.k4->n1 selects one of 8 layouts (label) */
        const val hud_style: String = "Style 2"
        /** APK string res cfg_player_hide_menu (s) */
        const val menu_hide_seconds: Int = 5
        /** APK string res cfg_show_ch_numbers (flag) */
        const val show_numbers: Boolean = true
        /** APK string res cfg_stream_q (flag) */
        const val show_quality: Boolean = true
        /** APK string res cfg_stream_tech (flag) */
        const val stream_tech_chip: Boolean = true
        /** APK string res cfg_prov_remove_sd_hd (flag) */
        const val remove_sd: Boolean = true
        /** APK string res cfg_prov_categories_merge (flag) */
        const val merge_categories: Boolean = false
        /** APK dex ng.a.<init>: setAudioDelay(ms * 1000) (ms) */
        const val audio_delay_step: Int = 50
        /** APK dex ng.a->C(J)V: setAudioDelay(ms*1000); ng.a->d()J: getAudioDelay()/1000 (units) */
        const val audio_delay_units: String = "ms in, microseconds inside VLC"
        /** APK dex PlayerHud->c: cases 1,2,3,4,5|6,7|8 (styles) */
        const val hud_style_count: Int = 8
        /** APK dex PlayerHud->c (resource ids) */
        const val hud_layout_ids: String = "2131624232..2131624237"
        /** APK dex cg.k4 fields (settings) */
        const val settings_count: Int = 275
        /** APK dex cg.k4-><clinit> (method) */
        const val preference_key_encryption: String = "jc.a->a(long) decrypts every key and label at runtime"
        /** APK dex og.e1->h()I: const/16 0x64 at offset 0x0007, returned when nothing is stored (volume) */
        const val volume_default: Int = 100
    }

    object Guide {
        /** prototype value - not yet confirmed (h) */
        const val guide_hours: Double = 3.0
        /** prototype value - not yet confirmed (alpha) */
        const val guide_transparency: Double = 0.35
    }

    object Look {
        /** designed (render.S) (x) */
        const val supersample: Int = 2
        /** task requirement (frames) */
        const val screenshot_frames: Int = 120
        /** designed (px) */
        const val window_default: String = "1440x900"
        /** designed (hex) */
        const val backdrop: String = "#090C14"
        /** designed (hex) */
        const val accent_mint: String = "#5BE9C8"
        /** designed (hex) */
        const val accent_blue: String = "#7AA2FF"
    }

    object Library {
        /** prototype value - not yet confirmed (channels) */
        const val channels_rendered: Int = 24
        /** prototype value - not yet confirmed (days) */
        const val epg_span: String = "-1d..+2d"
    }

    object Player {
        /** APK dex PlayerHud->d 0x0006 const-wide/16 0x3e8 (applies only while Log/z0->j is set) (ms) */
        const val hud_refresh_throttle_ms: Int = 1000
        /** APK dex ng.a->G()V offsets 0x0000..0x000b: volume==0 -> 100, otherwise -> 0 (volume) */
        const val mute_volume: String = "100/0"
        /** APK dex ng.a->F() (source) */
        const val bitrate_source: String = "IMedia\$VideoTrack->bitrate (decoder-reported)"
        /** APK dex ng.a->G()V offsets 0x0000..0x000b (rule) */
        const val mute_rule: String = "volume 0 -> 100, otherwise -> 0"
        /** APK dex ng.a->C(J)V: setAudioDelay(ms * 1000) (x) */
        const val audio_delay_vlc_factor: Int = 1000
        /** APK dex ng.a->g()D (rule) */
        const val framerate_rule: String = "frameRateNum / frameRateDen"
        /** APK dex ng.a->g()D: returns -1.0 when either frame-rate field is <= 0 (fps sentinel) */
        const val framerate_invalid: Double = -1.0
        /** APK dex ng.a->B(II)V offsets 0x0000..0x0017 (codes) */
        const val track_kind_codes: String = "1=audio, 2=video, 3=spu"
        /** APK dex ng.a->j(I): const/4 v11, 0xc (code) */
        const val track_list_unknown_code: String = "12"
        /** APK dex ig.a->a(Context) offsets 0x0004..0x0010: sget cg.k4->C3, q(true) compared with "hd" then "num" (preference) */
        const val quality_style_setting: String = "cg.k4->C3"
        /** APK dex ig.a->a(Context) offsets 0x000b..0x001f: const-string "hd", const-string "num"; any other value returns "" (values) */
        const val quality_style_values: String = "hd,num"
        /** APK dex ig.a->a(Context) offset 0x0053 const/16 0x2d0 -> "HD" (px height) */
        const val res_class_hd_min_h: Int = 720
        /** APK dex ig.a->a(Context) offset 0x004f const/16 0x438 -> "FHD" (px height) */
        const val res_class_fhd_min_h: Int = 1080
        /** APK dex ig.a->a(Context) offset 0x0051 const/16 0x5a0 -> "2K" (px height) */
        const val res_class_2k_min_h: Int = 1440
        /** APK dex ig.a->a(Context) offset 0x0055 const/16 0x870 -> "4K" (px height) */
        const val res_class_4k_min_h: Int = 2160
        /** APK dex ig.a->a(Context) offset 0x0057 const/16 0x10e0 -> "8K" (px height) */
        const val res_class_8k_min_h: Int = 4320
        /** APK dex ig.a->a(Context) offsets 0x00ac,0x00b6 const/16 0x500,0x2d0 -> "720p" (px) */
        const val res_pair_720p: String = "1280x720"
        /** APK dex ig.a->a(Context) offsets 0x00c4,0x00cf const/16 0x780,0x438 -> "1080p" (px) */
        const val res_pair_1080p: String = "1920x1080"
        /** APK dex ig.a->a(Context) offsets 0x00db,0x00e6 const/16 0xa00,0x5a0 -> "1440p" (px) */
        const val res_pair_1440p: String = "2560x1440"
        /** APK dex ig.a->a(Context) offsets 0x00f2,0x00fd const/16 0xf00,0x870 -> "2160p" (px) */
        const val res_pair_2160p: String = "3840x2160"
        /** APK dex ig.a->a(Context) offsets 0x0109,0x0114 const/16 0x1e00,0x10e0 -> "4320p" (px) */
        const val res_pair_4320p: String = "7680x4320"
        /** APK dex ig.a->a(Context) offset 0x0127 const/16 0xd7: width + (char)0xd7 + height for unlisted pairs (char code) */
        const val res_pair_separator: Int = 215
        /** APK dex ig.a->a(Context) offsets 0x0170..0x0184: int-to-double, div by 0x400 twice (1024*1024) (bps per Mbps) */
        const val bitrate_divisor: Int = 1048576
        /** APK dex ig.a->a(Context) offset 0x0170 const/16 0x400: if-le bitrate, 1024 -> skip (bps) */
        const val bitrate_min_shown_bps: Int = 1024
        /** APK dex ig.a->a(Context) offsets 0x0181..0x0189: multiply by 10, Math.rint, divide by 10 = one decimal (x) */
        const val bitrate_round_factor: Int = 10
        /** APK dex ig.a->a(Context) offset 0x0151 const-wide/high16 0x3ff0000000000000: shown only above 1.0 (fps) */
        const val fps_min_shown: Double = 1.0
        /** APK dex ig.a->a(Context) offset 0x01b0: channel count == 1 -> "mono" (channels) */
        const val mono_max_channels: Int = 1
        /** APK dex ig.a->a(Context) offset 0x01e0: count in 2..5 -> "5.1" (channels) */
        const val surround_5_1_max_channels: Int = 5
        /** APK dex ig.a->a(Context) offset 0x01ec: count == 8 -> "7.1" (channels) */
        const val surround_7_1_channels: Int = 8
        /** APK native libvlcjni.so Java_org_videolan_libvlc_LibVLC_nativeNew @ 0x9224: setenv("VLC_DATA_PATH", "/system/usr/share", 1) is hardcoded (path) */
        const val vlc_data_path: String = "/system/usr/share"
        /** APK native libvlcjni.so getVolume @ 0x9ea4 and setVolume @ 0x9ecc return 0xffffffff when the player instance is gone (sentinel) */
        const val jni_volume_failure: Int = -1
        /** APK native libvlcjni.so nativeGetVideoTrack @ 0xaa60 returns 0xfffffffe when the player instance is gone (sentinel) */
        const val jni_video_track_failure: Int = -2
        /** APK native libvlcjni.so Media_nativeGetTracks @ 0xc7fc: switch on the track's type word, case 0 -> audio class (track type) */
        const val media_track_type_audio: Int = 0
        /** APK native libvlcjni.so Media_nativeGetTracks @ 0xc7fc: case 1 -> video class, built with the bitrate word (track type) */
        const val media_track_type_video: Int = 1
        /** APK native libvlcjni.so Media_nativeGetTracks @ 0xc7fc: case 2 -> subtitle class, adding the encoding string (track type) */
        const val media_track_type_text: Int = 2
        /** APK native libvlcjni.so Media_nativeGetTracks @ 0xc7fc: case 0xffffffff -> unknown class (track type) */
        const val media_track_type_unknown: Int = -1
        /** APK native libvlcjni.so Media_nativeGetTracks @ 0xc7fc: puVar18[8] is passed to the video track constructor, i.e. i_bitrate at byte offset 32 (word index) */
        const val media_track_bitrate_word: Int = 8
        /** APK native libvlcjni.so nativeSetAudioDelay @ 0xaba8 passes the argument straight to libvlc_audio_set_delay; the x1000 scaling is Java-side in ng.a->C(J) (bool) */
        const val audio_delay_native_passthrough: Int = 1
    }
}
