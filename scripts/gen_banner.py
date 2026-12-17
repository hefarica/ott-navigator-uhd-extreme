#!/usr/bin/env python3
"""Generate the 320x180 Android TV / Fire TV launcher banner.

The banner is a real, non-blank PNG with legible "UHD EXTREME" text; it is referenced from
AndroidManifest.xml by android:banner on MainActivity. Run:

    python app/port/scripts/gen_banner.py

Output: app/port/app/src/main/res/drawable-xhdpi/tv_banner.png (320x180 px, RGB).

Requires Pillow (present in this environment: PIL 13.0.0). The checks that must pass on the
generated file live in verify_banner.py and are run by the build task.
"""

from __future__ import annotations

import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

WIDTH, HEIGHT = 320, 180  # Android TV banner contract, xhdpi
OUT = (
    Path(__file__).resolve().parents[1]
    / "app"
    / "src"
    / "main"
    / "res"
    / "drawable-xhdpi"
    / "tv_banner.png"
)

FONT_CANDIDATES = (
    "C:/Windows/Fonts/arialbd.ttf",
    "C:/Windows/Fonts/segoeuib.ttf",
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
)

ACCENT = (56, 232, 255)
INK = (232, 240, 248)
MUTED = (176, 192, 210)


def load_font(size: int) -> ImageFont.FreeTypeFont | ImageFont.ImageFont:
    for candidate in FONT_CANDIDATES:
        try:
            return ImageFont.truetype(candidate, size)
        except OSError:
            continue
    return ImageFont.load_default()


def text_width(draw: ImageDraw.ImageDraw, text: str, font) -> float:
    return draw.textlength(text, font=font)


def main() -> int:
    OUT.parent.mkdir(parents=True, exist_ok=True)

    image = Image.new("RGB", (WIDTH, HEIGHT), (11, 18, 32))
    draw = ImageDraw.Draw(image)

    # Vertical gradient so the banner is visibly non-blank even without the text.
    for y in range(HEIGHT):
        t = y / (HEIGHT - 1)
        draw.line(
            [(0, y), (WIDTH, y)],
            fill=(
                int(11 + (19 - 11) * t),
                int(18 + (35 - 18) * t),
                int(32 + (58 - 32) * t),
            ),
        )

    # Accent rule along the bottom edge.
    draw.rectangle([0, HEIGHT - 6, WIDTH, HEIGHT - 1], fill=ACCENT)

    kicker_font = load_font(15)
    kicker = "OTT NAVIGATOR"
    kicker_x = (WIDTH - text_width(draw, kicker, kicker_font)) / 2
    draw.text((kicker_x, 42), kicker, font=kicker_font, fill=MUTED)

    # Auto-fit "UHD EXTREME" inside 300 px so the text can never clip.
    main_text = "UHD EXTREME"
    size = 42
    font = load_font(size)
    while size > 20 and text_width(draw, main_text, font) > 300:
        size -= 1
        font = load_font(size)

    main_w = text_width(draw, main_text, font)
    main_x = (WIDTH - main_w) / 2
    main_y = 86 - size / 2
    draw.text((main_x + 2, main_y + 2), main_text, font=font, fill=(4, 8, 14))  # shadow
    draw.text((main_x, main_y), main_text, font=font, fill=INK)

    subtitle_font = load_font(14)
    subtitle = "4K  HDR  Media3"
    subtitle_x = (WIDTH - text_width(draw, subtitle, subtitle_font)) / 2
    draw.text((subtitle_x, 132), subtitle, font=subtitle_font, fill=ACCENT)

    image.save(OUT, format="PNG", optimize=True)
    print(f"wrote {OUT} ({image.width}x{image.height}, {OUT.stat().st_size} bytes)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
