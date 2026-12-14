"""Read an already playing R3 surface. No input, stream, screenshot, log clearing or installation."""
import argparse
import datetime
import json
import math
import re
import statistics
import subprocess
import time

PACKAGE = "com.hfrc.ottnavigator.uhdextreme"


def installed_hash(shell):
    paths = shell("pm path " + PACKAGE).splitlines()
    if len(paths) != 1 or not re.fullmatch(r"package:/data/app/[A-Za-z0-9._=/+~-]+/base\.apk", paths[0]):
        raise ValueError("single APK required")
    raw = shell("sha256sum " + paths[0][len("package:"):]).split()
    if not raw or not re.fullmatch("[0-9a-f]{64}", raw[0]):
        raise ValueError("APK digest unavailable")
    return raw[0]


def refresh_record(shell, pid):
    # Use the app's own input rate declaration. The HWC layer rate is a separate measure.
    # Multiple refresh records are ambiguous across tuning events in the same process.
    rows = shell("logcat -d -v monotonic --pid=" + pid + " -s UHDREFRESH:I | tail -10")
    rates = re.findall(r"\bsourceFps=(\d+(?:\.\d+)?)\b", rows)
    return (rows, float(rates[0]) if len(rates) == 1 and 0 < float(rates[0]) <= 240 else None)


def bound_measurement(shell, windows, detail=False, batch=None):
    previous = installed_hash(shell)
    pid = shell("pidof " + PACKAGE).strip()
    if not pid.isdecimal():
        raise ValueError("single active process required")
    record, rate = refresh_record(shell, pid)
    result = measure(shell, windows, detail=detail, batch=batch) if batch else measure(shell, windows, detail=detail)
    if installed_hash(shell) != previous or shell("pidof " + PACKAGE).strip() != pid:
        raise ValueError("APK or PID changed")
    bridge_rate = result.get("sourceFps")
    if record != refresh_record(shell, pid)[0] or (
            rate is not None and bridge_rate is not None and rate != bridge_rate):
        # A retune or conflicting declarations cannot establish this trial's input rate.
        rate = None
    elif bridge_rate is not None:
        rate = bridge_rate
    result.update(apkSha256=previous, sourceFps=rate)
    return result


def summary(values):
    if not values:
        return None
    v = sorted(values)
    return dict(min=v[0], p50=statistics.median(v), p95=v[math.ceil(.95 * len(v))-1], max=v[-1])


def vpp_evidence(raw, pid, windows):
    """Bind only this process's contiguous bridge samples to the measured frame boundaries."""
    if len(windows) != 3 or any("startNs" not in w or "endNs" not in w for w in windows):
        return None
    edges = [w["startNs"] for w in windows] + [windows[-1]["endNs"]]
    if any(w["endNs"] != edges[i+1] or edges[i] >= edges[i+1] for i, w in enumerate(windows)):
        return None
    previous, first, last, identity = edges[0], None, None, None
    gained, draws, failures, counts = [0, 0, 0], 0, 0, [0, 0, 0]
    for line in raw.splitlines():
        m = re.fullmatch(r"\s*(\d+)\.(\d{1,9})\s+(?:(\d+)\s+\d+\s+)?[A-Z]\s+UHDVPP\s*:\s*(.*)", line)
        if not m or m[3] not in (None, pid):
            continue
        stamp = int(m[1])*10**9 + int(m[2].ljust(9, "0"))
        if not edges[0] <= stamp < edges[-1] or m[4] == "capabilities=N_D":
            continue
        try:
            row = json.loads(m[4])
        except (ValueError, RecursionError):
            return None
        if not isinstance(row, dict):
            return None
        if set(row) == {"mqf", "keys", "profiles", "amvecm"}:
            continue  # Separate capability probe, never playback evidence.
        if any(type(row.get(k)) is not int or row[k] < 0 for k in
               ("sequence", "run", "drawsWithGain", "bindFailures")):
            return None
        seq = row["sequence"]
        if not seq or stamp - previous > 1_500_000_000 or (
                last is not None and (seq != last+1 or stamp <= previous)):
            return None
        rate, origin, color = row.get("sourceFps"), row.get("rateOrigin"), row.get("color")
        if (type(rate) not in (int, float) or not 0 < rate <= 240 or
                origin not in ("FORMAT", "PTS") or color not in ("SDR", "HDR", "DV")):
            return None
        current = (row["run"], rate, origin, color)
        if identity is not None and identity != current:
            return None
        i = next(i for i in range(3) if stamp < edges[i+1])
        if any(windows[i].get(k) != [row.get(field)] for k, field in
               (("source", "source_size"), ("surface", "presented_size"), ("codec", "mime"))):
            return None
        identity, previous, last = current, stamp, seq
        if first is None:
            first = seq
        counts[i] += 1
        gained[i] += int(row["drawsWithGain"] > 0)
        draws += row["drawsWithGain"]
        failures += row["bindFailures"]
    if not all(counts) or edges[-1] - previous > 1_500_000_000:
        return None
    run, rate, origin, color = identity
    return dict(sourceFps=rate, hdr=color != "SDR", vpp=dict(
        run=run, rateOrigin=origin, firstSequence=first, lastSequence=last, samples=sum(counts),
        samplesWithGain=sum(gained), windowSamplesWithGain=gained, drawsWithGain=draws,
        bindFailures=failures))


def progress_deltas(progress, start, end):
    """Keep whole pairs overlapping [start,end). Deduplicate shared pairs by their two timestamps."""
    pairs = []
    for (a, left), (b, right) in zip(progress, progress[1:]):
        if a >= end or b <= start:
            continue
        source = left.get("source", "")
        same = source == right.get("source") and re.fullmatch(r"[1-9]\d*x[1-9]\d*", source)
        valid = same and 0 < b-a < 2_500_000_000
        pair = dict(startNs=a, endNs=b, durationMs=(b-a)/1e6, source=source if same else None)
        for key in ("decoderDrops", "frames", "positionMs"):
            x, y = left.get(key, ""), right.get(key, "")
            pair[key] = (int(y)-int(x) if valid and x.isdecimal() and y.isdecimal()
                         and int(y) >= int(x) else None)
        pairs.append(pair)
    return pairs or None


def measure(shell, windows, detail=False, batch=None):
    started = datetime.datetime.now(datetime.timezone.utc).isoformat(timespec="seconds")
    pid = shell("pidof " + PACKAGE).strip()
    if not pid.isdecimal():
        raise ValueError("single active process required")
    layers = shell("dumpsys SurfaceFlinger --list").splitlines()
    layer, = [s for s in layers if re.fullmatch(re.escape(
        "SurfaceView[" + PACKAGE + "/" + PACKAGE + ".MainActivity](BLAST)#") + r"[0-9]+", s)]
    tag = layer.split("#")[-1]
    frames, samples, previous = set(), [], set()
    t0 = time.monotonic()
    anchor = None
    continuous = True
    history = iter(batch(layer)) if batch is not None else None
    while history is not None or time.monotonic() - t0 < windows * 10 + 10:
        if history is not None:
            pair = next(history, None)
            if pair is None:
                raise ValueError("short surface capture")
            lines, hwc = pair
        else:
            lines = shell("dumpsys SurfaceFlinger --latency '" + layer + "'").splitlines()
        points = {int(row[1]) for line in lines if len(row := line.split()) == 3
                  and row[1].isdigit() and 0 < int(row[1]) < 2**63-1}
        if not points:
            raise ValueError("no surface timestamps")
        if previous and not previous.intersection(points):
            continuous = False
        previous = points
        frames.update(points)
        if anchor is None:
            anchor = max(points)
        if history is None:
            hwc = shell("dumpsys SurfaceFlinger | grep -A1 -E '[(]BLAST[)]#" + tag + "([^0-9]|$)'")
        rows = [s for s in hwc.splitlines() if re.search(r"\|\s*(CLIENT|DEVICE|SIDEBAND)\s*\|", s)]
        row = rows[0] if len(rows) == 1 else ""
        fields = [x.strip() for x in row.split("|")]
        samples.append(dict(atNs=max(points), hwc=fields[2] if len(fields) >= 7 else None,
                            dst=fields[4].split() if len(fields) >= 7 else None,
                            src=fields[5].split() if len(fields) >= 7 else None,
                            hz=fields[6].split()[0] if len(fields) >= 7 and fields[6] else None))
        # Detailed captures also need the next progress sample after the last boundary.
        if max(points) - anchor >= windows * 10**10 + (2_500_000_000 if detail else 300_000_000):
            break
        if history is None:
            time.sleep(.8)
    if shell("pidof " + PACKAGE).strip() != pid or layer not in shell("dumpsys SurfaceFlinger --list").splitlines():
        raise ValueError("layer or process changed")
    raw = shell("logcat -d -v monotonic --pid=" + pid + " -s UHDPROGRESS:I UHDSTATS:I | tail -240")
    stats, progress = [], []
    for line in raw.splitlines():
        m = re.match(r"\s*(\d+\.\d+)\s+.*? (UHDPROGRESS|UHDSTATS):\s*(.*)", line)
        if not m:
            continue
        seconds, fraction = m[1].split(".")
        stamp = int(seconds)*10**9 + int(fraction[:9].ljust(9, "0"))
        if m[2] == "UHDSTATS":
            try:
                stats.append((stamp, json.loads(m[3])))
            except ValueError:
                continue
        else:
            progress.append((stamp, dict(re.findall(r"(\w+)=([\w./-]+)", m[3]))))
    result = dict(utc=started, overlapping=continuous, observations=samples, windows=[], hdr=None, vpp=None,
                  method="SurfaceFlinger actualPresentTime, not unique content PTS")
    for i in range(windows):
        begin = anchor + i * 10**10
        end = begin + 10**10
        # Adjacent windows share exactly one boundary timestamp even at refresh rates > 50 Hz.
        start_frame = min(frames, key=lambda n: (abs(n - begin), n))
        end_frame = min(frames, key=lambda n: (abs(n - end), n))
        pts = sorted(n for n in frames if start_frame <= n <= end_frame)
        if len(pts) < 2 or pts[-1] - pts[0] < 9.9e9 or not continuous:
            result["windows"].append(dict(state="N_D"))
            continue
        diffs = [round((b-a)/1e6, 6) for a, b in zip(pts, pts[1:])]
        stat = [s for t, s in stats if begin <= t < end]
        before = [s for t, s in progress if begin-2e9 <= t <= begin]
        after = [s for t, s in progress if end <= t <= end+2e9]
        prog = before[-1:] + [s for t, s in progress if begin < t < end] + after[:1]
        inside = [s["hwc"] for s in samples if begin <= s["atNs"] < end]
        delta = {}
        for key in ("frames", "decoderDrops", "audioFrames", "positionMs"):
            ns = [int(row[key]) for row in prog if row.get(key, "").isdecimal()]
            delta[key] = ns[-1]-ns[0] if before and after and len(ns) == len(prog) and ns == sorted(ns) else None
        result["windows"].append(dict(startNs=pts[0], endNs=pts[-1], intervals=len(diffs),
            hz=round(1e9*len(diffs)/(pts[-1]-pts[0]), 5), intervalMs=summary(diffs),
            over30ms=sum(x>30 for x in diffs), hwc=inside, countersBracketing=delta,
            states=sorted({s.get("playerState") for s in stat if s.get("playerState")}),
            codec=sorted({s.get("codecMime") for s in stat if s.get("codecMime")}),
            thermal=sorted({s.get("thermalStatus") for s in stat if s.get("thermalStatus")}),
            bufferMs=summary([s["bufferMs"] for s in stat if type(s.get("bufferMs")) is int]),
            rssMb=summary([s["rssMb"] for s in stat if type(s.get("rssMb")) is int]),
            **{k: sorted({s[k] for s in prog if k in s}) for k in
               ("source", "surface", "route", "action", "audio", "pcm", "trimMs")}))
        if detail:
            w = result["windows"][-1]
            w["intervalsNs"] = [b-a for a, b in zip(pts, pts[1:])]
            w["intervalMs"]["p99"] = sorted(diffs)[(99*len(diffs)-1)//100]
            w["progressDeltas"] = progress_deltas(progress, pts[0], pts[-1])
    if windows == 3:
        raw = shell("logcat -d -v monotonic --pid=" + pid + " -s UHDVPP:I | tail -240")
        evidence = vpp_evidence(raw, pid, result["windows"])
        if evidence:
            result.update(evidence)
            for w in result["windows"]:
                w["run"] = result["vpp"]["run"]
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--adb", default="adb")
    parser.add_argument("--serial", required=True)
    parser.add_argument("--windows", type=int, choices=(1, 2, 3), default=3)
    parser.add_argument("--detail", action="store_true", help="Include raw interval ns, P99 and progress deltas")
    args = parser.parse_args()

    def shell(command):
        run = subprocess.run([args.adb, "-s", args.serial, "shell", command], capture_output=True, timeout=8)
        if run.returncode:
            raise ValueError("telemetry unavailable")
        return run.stdout.decode("utf-8", "replace")

    try:
        print(json.dumps(bound_measurement(shell, args.windows, detail=args.detail), allow_nan=False))
    except (ValueError, OSError, subprocess.SubprocessError):
        print(json.dumps({"state": "N_D", "reason": "no stable measurement"}))
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
