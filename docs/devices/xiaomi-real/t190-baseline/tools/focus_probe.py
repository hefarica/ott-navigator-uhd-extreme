#!/usr/bin/env python3
"""
focus_probe.py — pixel-level visual-focus detector for the t190 baseline.

Colors are read from the shipped source (OriginalHome.kt):
  rail         = 0xE635363D  -> composited on screen as #32343A at column x=8
  railSelected = 0x33FFFFFF  -> 20% white over rail base  => #5C5D63  (the FROZEN fill)
  accent       = 0xFF807663  -> MiniPlaying 1dp permanent border (never focus-driven)
  accentBright = 0xFFD7C49A  -> 2dp focus ring  AND  glyph colour when selected||focused

Usage: focus_probe.py <dir-with-pngs>   -> prints one JSON object per line
Read-only: it never writes to the PNGs.
"""
import json
import os
import sys

import numpy as np
from PIL import Image

RAIL_FILL = (92, 93, 99)      # #5C5D63
GOLD = (215, 196, 154)        # #D7C49A
ACCENT = (128, 118, 99)       # #807663
TOL_FILL, TOL_GOLD, TOL_ACC = 9, 12, 10

RAIL_X_MAX = 90               # rail occupies x < 90 (railWidth 48dp -> 85px observed)


def box_of(mask):
    """Return [x0,y0,x1,y1] inclusive of True pixels, or None."""
    ys, xs = np.nonzero(mask)
    if xs.size == 0:
        return None
    return [int(xs.min()), int(ys.min()), int(xs.max()), int(ys.max())]


def scan(path):
    im = Image.open(path).convert("RGB")
    a = np.asarray(im).astype(np.int16)
    h, w, _ = a.shape
    r, g, b = a[:, :, 0], a[:, :, 1], a[:, :, 2]

    # ---- frozen selected fill in the rail: vertical band at column x=8 ----
    col = a[:, 8, :]
    fill_rows = (
        (np.abs(col[:, 0] - RAIL_FILL[0]) <= TOL_FILL)
        & (np.abs(col[:, 1] - RAIL_FILL[1]) <= TOL_FILL)
        & (np.abs(col[:, 2] - RAIL_FILL[2]) <= TOL_FILL)
    )
    idx = np.nonzero(fill_rows)[0]
    rail_fill = [int(idx.min()), int(idx.max())] if idx.size else None
    fill_hex = None
    if idx.size:
        mid = int((idx.min() + idx.max()) // 2)
        rr, gg, bb = a[mid, 8, :]
        fill_hex = "#%02X%02X%02X" % (rr, gg, bb)

    # ---- gold: focus ring (content) and focused/selected rail glyph ----
    gold = (
        (np.abs(r - GOLD[0]) <= TOL_GOLD)
        & (np.abs(g - GOLD[1]) <= TOL_GOLD)
        & (np.abs(b - GOLD[2]) <= TOL_GOLD)
    )
    rail_gold_px = int(gold[:, :RAIL_X_MAX].sum())
    content = gold.copy()
    content[:, :RAIL_X_MAX] = False
    content_box = box_of(content)
    content_px = int(content.sum())

    # ring thickness: horizontal run length of gold on the ring's top row
    ring_thickness = None
    if content_box:
        top = content_box[1]
        runs = np.nonzero(content[top, :])[0]
        if runs.size:
            # measure the left border run (first contiguous run)
            start = runs[0]
            length = 1
            while start + length < w and content[top, start + length]:
                length += 1
            ring_thickness = int(length)

    # ---- MiniPlaying permanent accent border ----
    reg = np.zeros((h, w), dtype=bool)
    reg[900:h, 100:470] = True
    accent = (
        (np.abs(r - ACCENT[0]) <= TOL_ACC)
        & (np.abs(g - ACCENT[1]) <= TOL_ACC)
        & (np.abs(b - ACCENT[2]) <= TOL_ACC)
        & reg
    )
    accent_box = box_of(accent)
    accent_px = int(accent.sum())

    return {
        "file": os.path.basename(path),
        "w": w,
        "h": h,
        "rail_fill": rail_fill,
        "rail_fill_hex": fill_hex,
        "rail_gold_px": rail_gold_px,
        "content_gold_box": content_box,
        "content_gold_px": content_px,
        "ring_thickness_px": ring_thickness,
        "miniplaying_accent_box": accent_box,
        "miniplaying_accent_px": accent_px,
    }


def main():
    d = sys.argv[1]
    files = sorted(
        f for f in os.listdir(d)
        if f.startswith("shot_") and f.lower().endswith(".png")
    )
    for f in files:
        print(json.dumps(scan(os.path.join(d, f)), ensure_ascii=False))


if __name__ == "__main__":
    main()
