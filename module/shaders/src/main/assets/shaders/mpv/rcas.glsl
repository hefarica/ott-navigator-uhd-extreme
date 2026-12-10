//!DESC UHD-Extreme-RCAS (adapted from AMD FidelityFX FSR1 RCAS, MIT)
//!HOOK MAIN
//!BIND HOOKED
//!SAVE RCAS
//
// MIT License
// Copyright (c) 2026 OTT Navigator UHD Extreme port
//
// This file is an in-house adaptation of the RCAS (Robust Contrast Adaptive Sharpening)
// reference shipped in AMD FidelityFX FSR1 (see fsr/ffx_fsr1.h and
// LICENSES/FSR-LICENSE.txt, MIT). It is NOT byte-identical to the HLSL reference: it is a
// five-tap cross sharpener with the contrast-adaptive clamp in the same shape, written in
// mpv user-shader form so the mpv engine can load it with --glsl-shaders.
// It has been reviewed statically only; device GLSL compilation is BLOCKED until a device
// is attached (see docs/MODULES.md).

vec4 hook() {
    vec4 center = HOOKED_texOff(vec2(0.0, 0.0));
    vec4 north = HOOKED_texOff(vec2(0.0, -1.0));
    vec4 south = HOOKED_texOff(vec2(0.0, 1.0));
    vec4 west = HOOKED_texOff(vec2(-1.0, 0.0));
    vec4 east = HOOKED_texOff(vec2(1.0, 0.0));

    vec3 minimum = min(min(north.rgb, south.rgb), min(min(west.rgb, east.rgb), center.rgb));
    vec3 maximum = max(max(north.rgb, south.rgb), max(max(west.rgb, east.rgb), center.rgb));
    vec3 crossBlur = (north.rgb + south.rgb + west.rgb + east.rgb) * 0.25;
    vec3 sharpened = center.rgb + (center.rgb - crossBlur) * 0.5;

    return vec4(clamp(sharpened, minimum, maximum), center.a);
}
