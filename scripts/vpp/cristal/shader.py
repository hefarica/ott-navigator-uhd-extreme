"""Integrate the live SDR guard into the existing 9.5.6 pass, with no extra texture fetch."""
import hashlib
import sys
from pathlib import Path

EXPECTED = "978fb05a93d92a5c309bc2dc4e67473eb17ba7f99cd76e9fecea3afed207a980"


def adapt(raw):
    if hashlib.sha256(raw).hexdigest() != EXPECTED:
        raise ValueError("unrecognized EasuProgram fragment")
    text = raw.decode("utf-8")
    # Each correction runs before the existing local and gamut clamps. Suppress
    # only low-amplitude residuals. Preserve motion compensation and FIT bypass.
    for anchor, addition in (
        ("uniform float uSpatial;", "uniform float uModel;"),
        ("mediump float delta=diff*amount*mix(-0.20,uSharp*1.45,g);",
         "delta-=uModel*amount*0.19*diff*(1.0-smoothstep(0.024,0.040,hi-lo));"),
        ("// Guard the local envelope and the RGB gamut without changing hue.",
         "delta-=uModel*0.18*diff*(1.0-smoothstep(0.024,0.040,rangeY));"),
    ):
        if text.count(anchor) != 1:
            raise ValueError("ambiguous fragment")
        text = text.replace(anchor, anchor + "\n                " + addition)
    return text.encode("utf-8")


if __name__ == "__main__":
    Path(sys.argv[2]).write_bytes(adapt(Path(sys.argv[1]).read_bytes()))
