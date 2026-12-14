"""Offline 50 fps comparison. The caller binds both captures to one channel and the AFR
records to the candidate capture. elapsedRealtime includes sleep, unlike SurfaceFlinger.
"""
from pathlib import Path
import re
import runpy

BASE_SHA256 = "a6d71b184e3d5e003e24694ca433730e550ac0791ca7650a1342a9363dc986d0"
summary = runpy.run_path(str(Path(__file__).resolve().parents[1] / "compare-live.py"))["summary"]


def check(condition, reason):
    if not condition:
        raise ValueError(reason)


def stable_tail(records):
    """Only a contiguous suffix counts. A preceding warm-up cannot hide a known drop."""
    check(isinstance(records, list) and len(records) >= 25, "insufficient AFR records")
    check(all(type(r["drops"]) is int and r["drops"] in (-1, 0) for r in records),
          "AFR drops or invalid counter")
    tail = records[-25:]
    first = tail[0]
    check(type(first["run"]) is int and first["run"] >= 0, "invalid AFR run")
    check(first["origin"] in ("PTS", "FORMAT"), "unknown input rate")
    check((first["match"], first["hz"]) in (("EXACT", 50), ("EXACT", 100)), "display mismatch")
    previous = None
    for r in tail:
        check(all(type(r[k]) is int for k in ("seq", "run", "elapsed")) and
              r["seq"] > 0 and r["elapsed"] > 0 and r["run"] == first["run"], "invalid AFR identity")
        if previous is not None:
            check(r["seq"] == previous["seq"] + 1 and 750 <= r["elapsed"]-previous["elapsed"] <= 1500,
                  "noncontiguous AFR records")
        check(r["origin"] == first["origin"] and r["fps"] == 50 and r["hz"] == first["hz"]
              and r["match"] == first["match"], "unstable input or display rate")
        check(type(r["issued"]) in (int, float) and r["issued"] in (0, 50) and r["drops"] == 0,
              "invalid decision or missing AFR drops")
        previous = r
    return dict(run=first["run"], origin=first["origin"], hz=first["hz"], match=first["match"],
                firstSequence=first["seq"], lastSequence=tail[-1]["seq"], checkedSamples=len(tail),
                selectorInputs=sum(r["issued"] == 50 for r in tail))


def compare(before, after, records, candidate_sha):
    """Return interval and drop evidence only. Incomplete or unimproved trials raise ValueError."""
    try:
        check(re.fullmatch("[0-9a-f]{64}", candidate_sha) and candidate_sha != BASE_SHA256 and
              before["apkSha256"] == BASE_SHA256 and after["apkSha256"] == candidate_sha,
              "unexpected APK")
        check(len(before["windows"]) == len(after["windows"]) == 3, "three windows required")
        check(before["sourceFps"] == 50 and after.get("sourceFps") in (None, 50),
              "unmatched or uncalibrated input rate")
        afr = stable_tail(records)
        # A refresh correction may change display Hz. Hold all other conditions fixed.
        a, b = summary(before), summary(after)
        for key in ("source", "surface", "codec", "route", "destination", "thermal"):
            check(a[key] == b[key], "unmatched " + key)
        check(b["layerHz"] == afr["hz"], "unconfirmed output refresh rate")
        drops = a["decoderDropsBracketingByWindow"]
        check(None not in drops and b["decoderDropsBracketingByWindow"] == [0, 0, 0],
              "decoder drops or missing evidence")
        check(b["over30ms"] == 0 and all(499 <= w["intervals"] <= 501 for w in after["windows"]),
              "missed 50 fps presentation target")
        check(a["over30ms"] > 0 or any(drops), "no measured improvement")
        return dict(state="IMPROVED", scope="presentation_intervals_and_decoder_drops",
                    before=a, after=b, afr=afr, sourceFps=50, opticalQuality=None)
    except (KeyError, IndexError, TypeError, OverflowError, AttributeError) as error:
        raise ValueError("invalid or incomplete AFR evidence") from error
