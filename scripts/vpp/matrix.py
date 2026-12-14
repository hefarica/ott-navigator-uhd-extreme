"""Paired 2×2 experiment over UHDVPP windows and external video-layer observations."""
import argparse
import hashlib
import json
import math
import re
import sys
from collections import defaultdict
from pathlib import Path
from statistics import median

CELLS = ("1080_GL", "1080_DIRECT", "2160_GL", "2160_DIRECT")


def check(valid, reason):
    if not valid:
        raise ValueError(reason)


def label(obj, key):
    value = obj.get(key)
    check(isinstance(value, str) and value.strip() and
          value.strip().upper() not in {"UNKNOWN", "N_D", "N/D"}, key)
    return value


def digest(obj, key):
    value = label(obj, key)
    check(re.fullmatch("[a-f0-9]{64}", value), key)
    return value


def number(obj, key, *, integer=False, required=False):
    value = obj.get(key)
    if value is None and not required:
        return None
    check(type(value) in ((int,) if integer else (int, float)) and
          math.isfinite(value) and value >= 0, key)
    return value


def video_layer(row, receipt, used):
    # A receipt alone can neither establish composition nor verify the raw trace.
    trace = row.get("trace")
    if trace is None:
        return None
    check(isinstance(trace, dict), "trace")
    key = (digest(trace, "sha256"), label(trace, "layerId"),
           number(trace, "startNs", integer=True, required=True))
    check(key not in used, "repeated video layer window")
    used.add(key)
    counts = {kind: number(trace, kind, integer=True, required=True)
              for kind in ("CLIENT", "DEVICE", "SIDEBAND")}
    check(counts["SIDEBAND"] == 0, "sideband confounds GL experiment")
    total = sum(counts.values())
    check(total > 0, "empty trace")
    hwc = receipt.get("hwc_composition_type")
    if hwc is not None:
        check(isinstance(hwc, str) and counts.get(hwc, 0) > 0, "receipt composition mismatch")
    return 100.0 * counts["CLIENT"] / total


def window(row, traces):
    check(isinstance(row, dict) and isinstance(row.get("telemetry"), dict), "telemetry")
    t = row["telemetry"]
    check(t.get("playing") is True, "playback inactive")
    check(t.get("lab") is True and t.get("returnUnconfirmed") is False and
          t.get("frameworkActive") is not True, "not a controlled reference")
    mode = t.get("mode")
    check(mode in ("DIRECT", "GL") and type(t.get("overlay")) is bool, "lab axes")
    effects = number(t, "effects", integer=True, required=True)
    check((mode == "GL") == (effects > 0), "effects not submitted as requested")
    check(t.get("stopReason") is None, "interrupted measurement")
    check(t.get("videoSlot") == ("EDGE" if mode == "GL" else "DIRECT"), "renderer mismatch")
    if mode == "GL":
        check(number(t, "filterDraws", integer=True, required=True) > 0, "unconfirmed shader")
    else:
        check(t.get("filterDraws") is None, "unexpected shader")
    check(t.get("presentation_path") in ("GL_CHAIN", "FALLBACK_GL"), "tunnel or missing path")
    check(t.get("color") == "SDR" and t.get("thermal") in ("0", "1"), "ineligible color or thermal status")
    source_fps = number(t, "sourceFps", required=True)
    check(source_fps > 0, "invalid source FPS")
    hz = number(t, "refreshHz", required=True)
    duration = number(t, "durationMs", integer=True, required=True)
    check(0 < hz <= 1000 and 0 < duration <= 3000, "invalid refresh or cadence window")
    check(t.get("source_size") in ("1920x1080", "3840x2160"), "source resolution")
    check(t.get("presented_size") == "3840x2160", "4K surface required")
    apk = digest(row, "apkSha256")
    cohort = (label(row, "device"), label(row, "decoder"), digest(row, "masterSha256"),
              digest(row, "configSha256"), apk, label(t, "mime"), t["overlay"],
              label(t, "thermal"), t["color"], hz, source_fps, t["presentation_path"])
    receipt = row.get("receipt", {})
    if "receipt" in row:
        check(isinstance(receipt, dict) and receipt.get("schema_version") == 4, "receipt v4")
        check(receipt.get("presentation_path") == t["presentation_path"] and
              receipt.get("presented_size") == [3840, 2160] and
              (receipt.get("tunnel_engaged") is None or receipt["tunnel_engaged"] is False) and
              receipt.get("apk_sha256") in (None, apk), "receipt mismatch")
        if receipt.get("display_mode") is not None:
            display = receipt["display_mode"]
            check(isinstance(display, dict) and
                  abs(number(display, "refresh", required=True) - hz) < 0.001, "receipt refresh")
    rendered = number(t, "videoRendered", integer=True)
    dropped = number(t, "videoDropped", integer=True)
    fps = number(t, "videoFps")
    if fps is not None:
        check(rendered is not None and abs(fps - 1000.0 * rendered / duration) <= 0.01,
              "inconsistent video fps")
    missed = number(t, "uiMissed", integer=True)
    drop_pct = None
    if rendered is not None and dropped is not None and rendered + dropped > 0:
        drop_pct = 100.0 * dropped / (rendered + dropped)
    metrics = {
        "externalClientPct": video_layer(row, receipt, traces),
        "videoDropPct": drop_pct,
        "videoFps": fps,
        "uiP95Ms": number(t, "uiP95Ms"),
        "uiMissedPerSec": None if missed is None else 1000.0 * missed / duration,
    }
    return cohort, t["source_size"].split("x")[1] + "_" + mode, metrics


def contrasts(trials, metric):
    # Match within repetitions first. A difference of cohort medians need not
    # equal the median of paired differences. Never fill missing values with 0.
    estimates = defaultdict(list)
    for trial in trials.values():
        values = [trial[cell][metric] for cell in CELLS]
        if None in values:
            return None
        gl_hd, direct_hd, gl_uhd, direct_uhd = values
        effects = {
            "glAt1080": gl_hd - direct_hd,
            "glAt2160": gl_uhd - direct_uhd,
            "resolutionGl": gl_uhd - gl_hd,
            "resolutionDirect": direct_uhd - direct_hd,
            "interaction": (gl_uhd - direct_uhd) - (gl_hd - direct_hd),
        }
        for key, value in effects.items():
            estimates[key].append(value)
    return {key: round(median(values), 6) for key, values in estimates.items()}


def analyze(rows):
    check(isinstance(rows, list) and rows, "no windows")
    trials, traces, samples = defaultdict(dict), set(), set()
    reference, clips, effects = None, {}, {}
    for row in rows:
        cohort, cell, metrics = window(row, traces)
        t = row["telemetry"]
        sample = (label(t, "runId"), number(t, "sample", integer=True, required=True))
        check(sample not in samples, "repeated sample")
        samples.add(sample)
        check(reference is None or reference == cohort, "mixed experiment conditions")
        reference = cohort
        encoded = digest(row, "clipSha256")
        size = t["source_size"]
        check(clips.setdefault(size, encoded) == encoded, "changed clip within resolution")
        check(len(set(clips.values())) == len(clips), "identical files for different resolutions")
        check(effects.setdefault(cell, t["effects"]) == t["effects"], "changed GL effect count")
        trial = number(row, "trial", integer=True, required=True)
        check(cell not in trials[trial], "repeated cell")
        trials[trial][cell] = metrics
    if any(len(trial) != 4 for trial in trials.values()):
        return {"state": "N_D", "reason": "incomplete trial", "windows": len(rows)}
    keys = next(iter(trials.values()))[CELLS[0]]
    deltas = {key: contrasts(trials, key) for key in keys}
    cells = {}
    for cell in CELLS:
        cells[cell] = {}
        for key in keys:
            values = [trial[cell][key] for trial in trials.values()]
            cells[cell][key] = None if None in values else round(median(values), 6)
    return {"state": "TESTED" if deltas["externalClientPct"] is not None else "N_D",
            "overlay": rows[0]["telemetry"]["overlay"], "trials": len(trials),
            "cellMedians": cells, "pairedDeltas": deltas}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("input", type=Path)
    try:
        raw = parser.parse_args().input.read_bytes()
        result = analyze(json.loads(raw))
        result["inputSha256"] = hashlib.sha256(raw).hexdigest()
        print(json.dumps(result, allow_nan=False, indent=2))
        return 0 if result["state"] == "TESTED" else 1
    except (OSError, ValueError, OverflowError) as error:
        print(json.dumps({"state": "N_D", "reason": str(error)}))
        return 2


if __name__ == "__main__":
    sys.exit(main())
