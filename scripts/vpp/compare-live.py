"""Compare reference.py video-layer intervals offline. No content PTS or visual evaluation."""
import argparse
from collections import Counter
import json
import math
from pathlib import Path
import re


def require(condition, reason):
    if not condition:
        raise ValueError(reason)


def one(values, name):
    values = set(values)
    require(len(values) == 1, "missing or changing " + name)
    return values.pop()


def summary(report):
    windows = report["windows"]
    require(report.get("overlapping") is True and 1 <= len(windows) <= 3, "missing timestamp history")
    require(all(w.get("states") == ["PLAYING"] for w in windows), "not continuously PLAYING")
    info = {}
    for key in ("source", "surface", "codec", "thermal", "route"):
        values = [w[key] for w in windows]
        require(all(isinstance(v, list) and len(v) == 1 and isinstance(v[0], str)
                    and v[0].strip().upper() not in ("", "N_D", "UNKNOWN", "N/D") for v in values), key)
        info[key] = one((v[0] for v in values), key)
    for key in ("source", "surface"):
        require(re.fullmatch(r"[1-9]\d*x[1-9]\d*", info[key]), "invalid dimensions")
    require(info["codec"].startswith("video/"), "invalid codec")

    rows = report["observations"]
    hz = one((float(r["hz"]) for r in rows), "layer Hz")
    require(0 < hz <= 1000 and math.isfinite(hz), "invalid layer Hz")
    dst = one((tuple(map(float, r["dst"])) for r in rows), "layer destination")
    require(len(dst) == 4 and all(map(math.isfinite, dst)) and dst[2] > dst[0] and dst[3] > dst[1],
            "invalid destination")
    times = [r["atNs"] for r in rows]
    require(all(type(t) is int and t > 0 for t in times) and times == sorted(times), "observation clock")
    info.update(layerHz=hz, destination=dst)
    limit = 1500 / hz
    p95, brackets, counts = [], [], []
    total = long_count = 0
    end = None
    for w in windows:
        start, stop, n, over = (w[k] for k in ("startNs", "endNs", "intervals", "over30ms"))
        require(all(type(x) is int for x in (start, stop, n, over)) and n > 0 and 0 <= over <= n,
                "invalid interval counts")
        require(start > 0 and (end is None or start == end) and 9.9e9 <= stop-start <= 10.1e9,
                "incomplete or noncontiguous windows")
        require(any(start <= t < stop for t in times), "missing layer observation")
        end = stop
        total += n
        long_count += over
        lo, mid, high, hi = (w["intervalMs"][k] for k in ("min", "p50", "p95", "max"))
        require(all(type(x) in (int, float) for x in (lo, mid, high, hi)) and
                0 < lo <= mid <= high <= hi and math.isfinite(hi), "invalid interval distribution")
        # R3 nearest rank, ceil(0.95*n). Exactly n-over intervals are <= 30 ms.
        p95_rank = (95*n + 99) // 100
        require((over > 0) == (hi > 30) and (over == n) == (lo > 30) and
                (p95_rank > n-over) == (high > 30), "inconsistent long interval count")
        p95.append(high)
        # R3 only exports the 30 ms count. For other thresholds leave ambiguous counts unknown.
        counts.append(over if hz == 50 else 0 if hi <= limit else n if lo > limit else None)
        dropped = (w.get("countersBracketing") or {}).get("decoderDrops")
        require(dropped is None or type(dropped) is int and dropped >= 0, "invalid decoder delta")
        brackets.append(dropped)
    seconds = (end - windows[0]["startNs"]) / 1e9
    return dict(info, seconds=seconds, intervals=total, intervalHz=total/seconds,
                windowP95Ms=p95, worstWindowP95Ms=max(p95), over30ms=long_count,
                over30Percent=100*long_count/total, oneAndHalfPeriodsMs=limit,
                overOneAndHalfPeriods=sum(counts) if None not in counts else None,
                p95OverOneAndHalfPeriods=[x > limit for x in p95],
                decoderDropsBracketingByWindow=brackets,
                sampledHwc=dict(Counter(r.get("hwc") or "N_D" for r in rows)))


def compare(before, after, *, allow_surface_change=False):
    a, b = summary(before), summary(after)
    for key in ("source", "codec", "thermal", "layerHz", "destination"):
        require(a[key] == b[key], "unmatched " + key)
    changed = a["surface"] != b["surface"]
    require(not changed or allow_surface_change is True, "unmatched surface")
    change = {k: b[k]-a[k] for k in ("intervalHz", "worstWindowP95Ms", "over30Percent")}
    return dict(state="MEASURED", scope="video_layer_intervals_only",
                allowSurfaceChange=allow_surface_change, surfaceChanged=changed,
                before=a, after=b, afterMinusBefore=change,
                sameContent=None, uniqueFramePts=None, opticalQuality=None)


def main():
    parser = argparse.ArgumentParser(description=__doc__, allow_abbrev=False)
    parser.add_argument("before", type=Path)
    parser.add_argument("after", type=Path)
    parser.add_argument("--allow-surface-change", action="store_true",
                        help="Allow different surface dimensions between runs with the same destination")
    args = parser.parse_args()
    try:
        result = compare(json.loads(args.before.read_bytes()), json.loads(args.after.read_bytes()),
                         allow_surface_change=args.allow_surface_change)
        print(json.dumps(result, allow_nan=False, indent=2))
    except (OSError, ValueError, KeyError, TypeError, OverflowError, AttributeError) as error:
        reason = str(error) if type(error) is ValueError and re.fullmatch("[a-zA-Z0-9 ]+", str(error)) else "invalid report"
        print(json.dumps(dict(state="N_D", reason=reason)))
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
