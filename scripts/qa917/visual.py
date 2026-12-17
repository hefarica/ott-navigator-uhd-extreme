"""Cristal 921. Numerical SDR controls for an already authorized visual pass.

Input order follows Scene and the profile table. Output order is denoise,
sharpen, vibrance, microcontrast. Local evidence always sets the envelope.
A recommendation can only trim a live control by at most eight percent.
"""

def visual(intensity, clean, detail, vibrance, micro, grain, edges, motion,
           chroma, text, mode, advice):
    # Scene reports variance in low-gradient patches and 8-bit color deltas.
    # Normalize gradually to avoid toggles at the classifier boundaries.
    intensity01 = max(0.0, min(1.0, intensity))
    noise = max(0.0, min(1.0, (grain - 1.0) * 0.055))
    texture = max(0.0, min(1.0, edges * 4.0))
    moving = max(0.0, min(1.0, motion * 0.025))
    saturated = max(0.0, min(1.0, (chroma - 32.0) * 0.015))
    lettering = max(0.0, min(1.0, text * 10.0))

    # Integer selectors. Zero means the existing Normal pipeline.
    hd = max(0.0, 1.0 - abs(mode - 1.0))
    sport = max(0.0, 1.0 - abs(mode - 2.0))
    edge = max(0.0, 1.0 - abs(mode - 3.0))
    full = max(0.0, 1.0 - abs(mode - 4.0))
    auto = max(0.0, 1.0 - abs(mode - 5.0))
    smoother = max(0.0, 1.0 - abs(advice - 1.0))
    crisper = max(0.0, 1.0 - abs(advice - 2.0))
    natural = max(0.0, 1.0 - abs(advice - 3.0))

    # Motion, dense fine texture and static lettering temper spatial filtering.
    flat = 1.0 - 0.14 * texture - 0.13 * moving - 0.18 * lettering
    amount = (0.77 + 0.15 * intensity01 + 0.31 * noise) * flat
    spatial = max(0.0, clean) * amount * (hd + 0.74 * sport + full + 0.78 * auto)

    # Avoid accentuating noisy shadows and re-sharpening text.
    protection = 1.0 - 0.23 * noise - 0.15 * lettering - 0.10 * moving
    structure = (0.81 + 0.12 * intensity01 + 0.12 * texture) * protection
    sharpen = max(0.0, detail) * structure * (sport + edge + full)
    neutral = (1.0 - 0.64 * saturated) * (1.0 - 0.21 * lettering)
    color = max(0.0, vibrance) * neutral * (0.77 * sport + 0.54 * edge + full)
    contrast = max(0.0, micro) * protection * (0.83 * sport + 0.70 * edge + full)

    # Independent bounded adjustments. Local (-1) and neutral (0) are identical.
    y = min(0.50, spatial * (1.0 + 0.08 * smoother - 0.04 * crisper - 0.04 * natural))
    s = min(0.60, sharpen * (1.0 - 0.06 * smoother + 0.08 * crisper - 0.08 * natural))
    v = min(0.15, color * (1.0 - 0.08 * natural))
    c = min(0.20, contrast * (1.0 - 0.04 * smoother + 0.04 * crisper - 0.08 * natural))
    return y, s, v, c
