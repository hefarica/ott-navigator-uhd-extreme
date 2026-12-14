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


def summary(values):
    if not values:
        return None
    v = sorted(values)
    return dict(min=v[0], p50=statistics.median(v), p95=v[math.ceil(.95 * len(v))-1], max=v[-1])


def measure(shell, windows):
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
    while time.monotonic() - t0 < windows * 10 + 10:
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
        hwc = shell("dumpsys SurfaceFlinger | grep -A1 -E '[(]BLAST[)]#" + tag + "([^0-9]|$)'")
        rows = [s for s in hwc.splitlines() if re.search(r"\|\s*(CLIENT|DEVICE|SIDEBAND)\s*\|", s)]
        row = rows[0] if len(rows) == 1 else ""
        fields = [x.strip() for x in row.split("|")]
        samples.append(dict(atNs=max(points), hwc=fields[2] if len(fields) >= 7 else None,
                            dst=fields[4].split() if len(fields) >= 7 else None,
                            src=fields[5].split() if len(fields) >= 7 else None,
                            hz=fields[6].split()[0] if len(fields) >= 7 and fields[6] else None))
        if max(points) - anchor >= windows * 10**10 + 300_000_000:
            break
        time.sleep(.8)
    if shell("pidof " + PACKAGE).strip() != pid or layer not in shell("dumpsys SurfaceFlinger --list").splitlines():
        raise ValueError("layer or process changed")
    raw = shell("logcat -d -v monotonic --pid=" + pid + " -s UHDPROGRESS:I UHDSTATS:I | tail -240")
    stats, progress = [], []
    for line in raw.splitlines():
        m = re.match(r"\s*(\d+\.\d+)\s+.*? (UHDPROGRESS|UHDSTATS):\s*(.*)", line)
        if not m:
            continue
        stamp = round(float(m[1])*1e9)
        if m[2] == "UHDSTATS":
            try:
                stats.append((stamp, json.loads(m[3])))
            except ValueError:
                continue
        else:
            progress.append((stamp, dict(re.findall(r"(\w+)=([\w./-]+)", m[3]))))
    result = dict(utc=started, overlapping=continuous, observations=samples, windows=[],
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
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--adb", default="adb")
    parser.add_argument("--serial", required=True)
    parser.add_argument("--windows", type=int, choices=(1, 2, 3), default=3)
    args = parser.parse_args()

    def shell(command):
        run = subprocess.run([args.adb, "-s", args.serial, "shell", command], capture_output=True, timeout=8)
        if run.returncode:
            raise ValueError("telemetry unavailable")
        return run.stdout.decode("utf-8", "replace")

    try:
        print(json.dumps(measure(shell, args.windows), allow_nan=False))
    except (ValueError, OSError, subprocess.SubprocessError):
        print(json.dumps({"state": "N_D", "reason": "no stable measurement"}))
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
