#!/usr/bin/env python3
"""Verify the Android TV / Fire TV launcher banner contract.

Checks, all of which must pass:
  1. the file exists and is a decodable PNG;
  2. exactly 320x180 pixels (the Android TV banner contract);
  3. non-blank: more than one colour, real luminance spread, and enough non-background pixels;
  4. the "UHD EXTREME" text is actually rendered: a meaningful number of very bright pixels
     inside the middle band where the generator draws it.

Run:  python app/port/scripts/verify_banner.py [path/to/tv_banner.png]
Exit: 0 = all checks pass, 1 = at least one check failed (the failure is printed).
"""

from __future__ import annotations

import sys
from pathlib import Path

from PIL import Image

DEFAULT = (
    Path(__file__).resolve().parents[1]
    / "app"
    / "src"
    / "main"
    / "res"
    / "drawable-xhdpi"
    / "tv_banner.png"
)

WIDTH, HEIGHT = 320, 180
MIN_UNIQUE_COLOURS = 50
MIN_LUMINANCE_STDDEV = 8.0
MIN_NON_BACKGROUND_FRACTION = 0.05
MIN_BRIGHT_PIXELS_MID_BAND = 150


def luminance(pixel: tuple[int, ...]) -> float:
    r, g, b = pixel[:3]
    return 0.2126 * r + 0.7152 * g + 0.0722 * b


def main(argv: list[str]) -> int:
    path = Path(argv[1]) if len(argv) > 1 else DEFAULT
    failures: list[str] = []

    if not path.is_file():
        print(f"FAIL missing banner file: {path}")
        return 1

    with Image.open(path) as image:
        image.load()
        width, height = image.size
        rgb = image.convert("RGB")

    print(f"banner: {path}")
    print(f"format: {image.format}, size: {width}x{height}, mode: {image.mode}")

    if (width, height) != (WIDTH, HEIGHT):
        failures.append(f"dimensions {width}x{height} != {WIDTH}x{HEIGHT}")

    raw = rgb.tobytes()
    pixels = [tuple(raw[i : i + 3]) for i in range(0, len(raw), 3)]
    colours = set(pixels)
    luminances = [luminance(p) for p in pixels]
    mean = sum(luminances) / len(luminances)
    stddev = (sum((value - mean) ** 2 for value in luminances) / len(luminances)) ** 0.5

    # Background is the top-left pixel; count pixels that differ from it visibly.
    background = pixels[0]
    non_background = sum(1 for p in pixels if max(abs(p[i] - background[i]) for i in range(3)) > 24)
    non_background_fraction = non_background / len(pixels)

    mid_band = [
        luminance(p)
        for y in range(HEIGHT // 3, 2 * HEIGHT // 3)
        for p in pixels[y * width : (y + 1) * width]
    ]
    bright_pixels = sum(1 for value in mid_band if value > 200)

    print(f"unique colours: {len(colours)}")
    print(f"mean luminance: {mean:.2f}, stddev: {stddev:.2f}")
    print(f"non-background pixels: {non_background} ({non_background_fraction:.1%})")
    print(f"bright pixels in middle band: {bright_pixels}")

    if len(colours) < MIN_UNIQUE_COLOURS:
        failures.append(f"only {len(colours)} unique colours (< {MIN_UNIQUE_COLOURS})")
    if stddev < MIN_LUMINANCE_STDDEV:
        failures.append(f"luminance stddev {stddev:.2f} (< {MIN_LUMINANCE_STDDEV})")
    if non_background_fraction < MIN_NON_BACKGROUND_FRACTION:
        failures.append(
            f"non-background fraction {non_background_fraction:.1%} (< {MIN_NON_BACKGROUND_FRACTION:.0%})"
        )
    if bright_pixels < MIN_BRIGHT_PIXELS_MID_BAND:
        failures.append(
            f"bright pixels in middle band {bright_pixels} (< {MIN_BRIGHT_PIXELS_MID_BAND})"
        )

    if failures:
        for failure in failures:
            print(f"FAIL {failure}")
        return 1

    print("PASS banner is exactly 320x180, non-blank and carries legible bright text")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
