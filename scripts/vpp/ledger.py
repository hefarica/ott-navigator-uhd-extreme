"""Offline SPORT SDR non-regression ledger. Local evidence only. Never installs a profile."""
import argparse
import hashlib
import json
import math
import os
import re
import statistics
import time
from pathlib import Path


class Regression(Exception):
    pass


def require(condition, reason):
    if not condition:
        raise ValueError(reason)


def gate(condition, reason):
    if not condition:
        raise Regression(reason)


def number(value, name, integer=False):
    require(type(value) in ((int,) if integer else (int, float))
            and math.isfinite(value) and value >= 0, name)
    return value


def label(value, name):
    require(isinstance(value, str) and re.fullmatch(r"[\w./ -]{1,96}", value)
            and value.strip().upper() not in ("", "UNKNOWN", "N_D", "N/D", "NULL"), name)
    return value


def sha(value):
    require(isinstance(value, str) and re.fullmatch("[0-9a-f]{64}", value), "sha256")
    return value


def encode(obj):
    return json.dumps(obj, allow_nan=False, sort_keys=True, separators=(",", ":"))


def digest(obj):
    return hashlib.sha256(encode(obj).encode()).hexdigest()


def bars(black, white, measured=None):
    """BT.1886, limited-range 8-bit neutral patches. Luminance is in cd/m²."""
    require(0 <= number(black, "black") < number(white, "white"), "black < white")
    lo, hi = black ** (1 / 2.4), white ** (1 / 2.4)
    levels = {str(code): round((lo + (hi - lo) * (code - 16) / 219) ** 2.4, 7)
              for code in (16, 17, 18, 27, 38, 60, 82, 104, 126, 147, 169, 191, 213, 234, 235)}
    result = {"D65": [0.3127, 0.3290], "Cb": 128, "Cr": 128, "Y": levels}
    if measured is not None:
        tol = number(measured["maxCdError"], "luminance tolerance")
        xy = number(measured["maxXyError"], "chromaticity tolerance")
        checks = {}
        previous = -1
        for code, target in levels.items():
            patch = measured["patches"][code]
            lum = number(patch["Y"], "luminance")
            ok = abs(lum - target) <= tol and lum > previous
            if code != "16":
                ok &= abs(number(patch["x"], "x") - 0.3127) <= xy
                ok &= abs(number(patch["y"], "y") - 0.3290) <= xy
            checks[code] = ok
            previous = lum
        result.update(checks=checks, withinTolerance=all(checks.values()))
    return result


def context(row):
    t = row["telemetry"]
    env = {k: label(row[k], k) for k in
           ("session", "device", "firmware", "panel", "decoder", "captureDevice", "captureKind")}
    env.update({k: sha(row[k]) for k in ("apkSha256", "clipSha256", "protocolSha256")})
    env.update({k: label(t[k], k) for k in
                ("mime", "source_size", "presented_size", "presentation_path", "color", "thermal")})
    require(type(t["overlay"]) is bool, "overlay")
    env.update(overlay=t["overlay"], refreshHz=number(t["refreshHz"], "refreshHz"),
               fps=number(row["fps"], "fps"), clockErrorNs=number(row["clockErrorNs"], "clockErrorNs"))
    require(env["fps"] in (50, 59.94, 60, 60000 / 1001) and
            abs(env["refreshHz"] - env["fps"]) < 0.1, "SPORT clock")
    require(abs(number(t["sourceFps"], "source FPS") - env["fps"]) < 0.01, "source cadence changed")
    require(env["thermal"] in ("0", "1"), "unsafe thermal status")
    require(0 < env["clockErrorNs"] <= 500_000, "clock uncertainty")
    require(env["source_size"] in ("1920x1080", "3840x2160") and env["color"] == "SDR"
            and env["mime"].startswith("video/") and env["presentation_path"] in
            ("GL_CHAIN", "FALLBACK_GL"), "unsupported source")
    require(env["captureKind"] in ("PANEL_CAPTURE", "HDMI_CAPTURE"), "capture method")
    gate(env["presented_size"] == "3840x2160", "lost UHD surface")
    return env


def cadence(row, env):
    """One fixed 10 s source window. Count distinct PTS slots, never UI callbacks."""
    fps, error = env["fps"], env["clockErrorNs"]
    period = 1e9 / fps
    expected = math.ceil(10 * fps)
    start = number(row["startPtsUs"], "start PTS", True)
    frames = row["frames"]
    require(isinstance(frames, list) and 2 <= len(frames) <= 1200, "frame count")
    times, seen = [], set()
    previous_ns = previous_pts = last_slot = -1
    for pts, ns in frames:
        number(pts, "PTS", True)
        number(ns, "presentation", True)
        slot = round((pts - start) * fps / 1e6)
        require(previous_pts <= pts and previous_ns < ns and 0 <= slot < expected and
                abs((pts - start) * 1000 - slot * period) <= error, "unordered or off-grid trace")
        if pts != previous_pts:
            require(slot > last_slot, "ambiguous PTS")
            times.append(ns)
            seen.add(pts)
            last_slot = slot
        previous_pts, previous_ns = pts, ns
    gate(previous_ns - times[0] <= 10_000_000_000 + error, "presentation outside window")
    require(number(row["capturePtsUs"], "capture PTS", True) in seen, "capture outside trace")
    missing = expected - len(times)
    gate(missing <= 2, "missing PTS")
    intervals = sorted(b - a for a, b in zip(times, times[1:]))
    p50, p95 = statistics.median(intervals), intervals[math.ceil(len(intervals) * 0.95) - 1]
    gate(abs(p50 - period) <= error and p95 <= 2 * period, "presentation cadence")
    gate(intervals[-1] <= 3 * period + error and
         abs(times[-1] - times[0] - (max(seen) - min(seen)) * 1000) <= period + error, "freeze or drift")
    return {"missing": missing, "p50Ns": p50, "p95Ns": p95}


def visual(native, candidate):
    """External, co-registered masks from the same native frame, not unrelated ROI scores."""
    require(sha(native["maskSha256"]) == sha(candidate["maskSha256"]), "unmatched masks")
    require(number(native["quietPixels"], "quiet ROI", True) >= 5000 and
            number(native["detailPixels"], "detail ROI", True) >= 5000, "insufficient ROI")
    require(number(native["quietMaxVariance"], "quiet variance") < number(native["p35"], "p35")
            <= number(native["p85"], "p85") < number(native["detailMinVariance"], "detail variance"),
            "wrong ROI selection")
    for row in (native, candidate):
        require(number(row["lumaStd8"], "luma") > 1, "blank or flat capture")
    a = number(native["temporalMad"], "native MAD") / 0.6745
    b = number(candidate["temporalMad"], "candidate MAD") / 0.6745
    require(0.0015 <= a <= 0.05 and b <= 1, "noise outside measurable range")
    energy = number(native["laplacianEnergy"], "native detail")
    require(energy > 0, "no detail")
    loss = 100 * (1 - number(candidate["laplacianEnergy"], "candidate detail") / energy)
    gain = 100 * (1 - b / a)
    uncertainty = number(candidate["noiseErrorPct"], "measurement error")
    require(uncertainty > 0 and math.isfinite(loss), "invalid uncertainty or energy")
    gate(gain > uncertainty + 1e-10, "noise improvement below uncertainty")
    gate(loss <= 3.5 + 1e-10, "texture loss")
    efficiency = gain / loss if loss > 0.01 + 1e-10 else None
    gate(efficiency is None or efficiency >= 4 - 1e-10, "efficiency")
    for flag in ("halos", "ghosting", "blackCrush", "ballRegression"):
        require(type(candidate[flag]) is bool, flag)
        gate(not candidate[flag], flag)
    return {"noiseReductionPct": gain, "textureLossPct": loss,
            "efficiency": efficiency, "detailRetained": efficiency is None}


def evaluate(data):
    result = {"version": 1, "state": "N_D", "pairs": [], "runs": []}
    try:
        result["inputSha256"] = digest(data)
        pairs = data["pairs"]
        require(isinstance(pairs, list) and len(pairs) >= 2, "repeat the matched pair")
        ids, evidence = set(), set()
        for pair in pairs:
            base, trial = pair["native"], pair["candidate"]
            env = context(base)
            require(env == context(trial) == result.setdefault("environment", env), "environment mismatch")
            profile = {k: label(trial[k], k) for k in ("profile", "profileVersion")}
            profile.update(mode=trial["telemetry"]["mode"], effectiveParamsSha256=sha(trial["effectiveParamsSha256"]))
            if profile["mode"] == "MQF":
                profile["profileIdSha256"] = sha(trial["telemetry"]["profileIdSha256"])
            require(profile["mode"] in ("MQF", "GL") and profile == result.setdefault("profile", profile),
                    "candidate changed")
            result["scopeSha256"] = digest([env, profile])
            require(base["startPtsUs"] == trial["startPtsUs"] and
                    base["capturePtsUs"] == trial["capturePtsUs"], "different scene")
            stats = {}
            for kind, row in (("native", base), ("candidate", trial)):
                t = row["telemetry"]
                run = label(t["runId"], "runId")
                require(run not in ids, "repeated run")
                ids.add(run)
                trace, capture = sha(row["traceSha256"]), sha(row["captureSha256"])
                require(trace != capture and not evidence.intersection((trace, capture)), "reused evidence")
                evidence.update((trace, capture))
                result["runs"].append(dict(runId=run, traceSha256=trace, captureSha256=capture))
                require(row["authorized"] is True and t["playing"] is True and t["lab"] is True, "unauthorized or inactive")
                require(t["mode"] == ("DIRECT" if kind == "native" else profile["mode"]), "mode mismatch")
                require(t["returnUnconfirmed"] is False and t["stopReason"] is None, "unstable trial")
                require((number(t["effects"], "effects", True) > 0) == (t["mode"] == "GL"), "effect count")
                require(t.get("videoSlot") == ("EDGE" if t["mode"] == "GL" else "DIRECT"), "renderer mismatch")
                if t["mode"] == "GL":
                    require(number(t["filterDraws"], "GL draws", True) > 0, "unconfirmed shader")
                else:
                    require(t.get("filterDraws") is None, "unexpected shader")
                if t["mode"] == "MQF":
                    require(t["mqf"] == "AVAILABLE" and t["frameworkActive"] is True
                            and t["codecState"] == "CONFIGURED", "unconfirmed MQF")
                else:
                    require(t.get("frameworkActive") is not True, "unexpected active profile")
                check = row["hwc"]
                require(check in ("DEVICE", "CLIENT", "SIDEBAND"), "HWC unavailable")
                gate(check == "DEVICE", "lost DEVICE")
                gate(number(row["rendererDrops"], "renderer drops", True) == 0, "renderer drops")
                gate(number(row["freezes"], "freezes", True) == 0, "freeze")
                if t.get("videoDropped") is not None:
                    gate(number(t["videoDropped"], "telemetry drops", True) == 0, "observed drops")
                require(row["audioOk"] is True, "audio unverified")
                stats[kind] = dict(cadence(row, env), runId=run)
            require(trial["effectVerified"] is True and trial["restoreVerified"] is True, "effect or rollback")
            gate(stats["candidate"]["missing"] <= stats["native"]["missing"] and
                 stats["candidate"]["p95Ns"] <= stats["native"]["p95Ns"] + env["clockErrorNs"],
                 "cadence regression")
            stats["quality"] = visual(base, trial)
            result["pairs"].append(stats)
        result["state"] = "ELIGIBLE"
    except Regression as exc:
        result.update(state="REJECTED", reason=str(exc))
    except (TypeError, ValueError, KeyError, OverflowError) as exc:
        # Never copy input values, exception messages or credentials from an invalid file.
        safe = str(exc) if isinstance(exc, (ValueError, KeyError)) and re.fullmatch(
            r"[a-zA-Z0-9' ]{1,64}", str(exc)) else "malformed evidence"
        result.update(reason=safe)
    return result


def journal(path, result, lookup=False):
    """Single writer. A broken hash chain stops both append and lookup."""
    previous = None
    last = None
    if path.exists():
        with path.open(encoding="ascii") as handle:
            for line in handle:
                entry = json.loads(line)
                require(isinstance(entry, dict), "invalid journal record")
                fingerprint = entry.pop("sha256")
                require(line.endswith("\n") and entry["previous"] == previous and
                        digest(entry) == fingerprint, "invalid journal chain")
                previous = fingerprint
                last = entry
    if lookup:
        require(last and result.get("inputSha256") and
                last == dict(result, previous=last["previous"], timestampNs=last["timestampNs"]),
                "stale evidence")
        return dict(last, sha256=previous)
    record = dict(result, timestampNs=time.time_ns(), previous=previous)
    record["sha256"] = digest(record)
    with path.open("a", encoding="ascii") as handle:
        handle.write(encode(record) + "\n")
        handle.flush()
        os.fsync(handle.fileno())
    return record


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="action", required=True)
    levels = sub.add_parser("bars")
    levels.add_argument("--black", type=float, required=True)
    levels.add_argument("--white", type=float, required=True)
    levels.add_argument("--readings", type=Path)
    for command in ("record", "status"):
        cmd = sub.add_parser(command)
        cmd.add_argument("evidence", type=Path)
        cmd.add_argument("ledger", type=Path)
    args = parser.parse_args()
    try:
        if args.action == "bars":
            measured = json.loads(args.readings.read_text(encoding="utf-8")) if args.readings else None
            require(not args.readings or isinstance(measured, dict), "readings")
            reference = bars(args.black, args.white, measured)
            print(encode(reference))
            return 0 if reference.get("withinTolerance", True) else 1
        result = evaluate(json.loads(args.evidence.read_text(encoding="utf-8")))
        record = journal(args.ledger, result, args.action == "status")
        print(encode(record))
        return 0 if record["state"] == "ELIGIBLE" else 1
    except (OSError, ValueError, TypeError, KeyError, OverflowError):
        print(encode({"state": "N_D", "reason": "invalid file, stale scope or broken journal"}))
        return 2


if __name__ == "__main__":
    raise SystemExit(main())
