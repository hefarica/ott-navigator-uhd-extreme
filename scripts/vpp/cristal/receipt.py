"""Normalize a detailed Cristal measurement without inferring an unmeasured clock."""
import argparse
import json
import math
from pathlib import Path
import statistics

from verify import check


def unique(values):
    items = set(values)
    return items.pop() if len(items) == 1 else None


def receipt(report):
    check(report.get("sameRecent") is True and report.get("uidUnchanged") is True,
          "unbound selection or UID")
    check(report.get("overlapping") is True and len(report["windows"]) == 3, "missing timeline")
    output = []
    for i, w in enumerate(report["windows"], 1):
        left, right = w["startNs"], w["endNs"]
        intervals = w["intervalsNs"]
        check(9.9e9 <= right - left <= 10.1e9 and sum(intervals) == right-left and
              w["intervals"] == len(intervals) and min(intervals) > 0 and
              (i == 1 or report["windows"][i-2]["endNs"] == left), "missing frame boundary")
        samples = [s for s in report.get("samples", []) if left <= s["sampledNs"] < right]
        active = unique(s["hz"] for s in samples)
        layer = [r for r in report["observations"] if left <= r["atNs"] < right]
        hz = unique(float(r["hz"]) if r.get("hz") else None for r in layer)
        mode = unique(s["mode"] for s in samples)
        period = 1e9 / (active or hz) if (active or hz) else None
        # Shared decoder pairs may straddle two windows. Do not total these maxima.
        ds = w.get("progressDeltas") or []
        drops = [s["decoderDrops"] for s in ds if s.get("source") == unique(w["source"])
                 and 0 < s["endNs"] - s["startNs"] < 2500000000
                 and type(s.get("decoderDrops")) is int and s["decoderDrops"] >= 0]
        coverage = bool(ds and len(ds) == len(drops) and ds[0]["startNs"] <= left
                        and ds[-1]["endNs"] >= right and
                        all(a["endNs"] == b["startNs"] for a,b in zip(ds,ds[1:])))
        declared = unique(s["declared"] for s in samples if s["declared"] > 0)
        rates = [s["fps"] for s in samples if s["origin"] in ("FORMAT", "PTS") and s["fps"] > 0]
        effective = unique(rates) if samples else report.get("sourceFps")
        ms = sorted(t / 1e6 for t in intervals)
        # A log sample can describe an earlier frame. Assign targets by their own clock.
        timed = sorted((s for s in report.get("samples", [])
                        if left <= s["targetReleaseNs"] < right and s["metadataNs"] > 0),
                       key=lambda s: s["targetReleaseNs"])
        item = dict(ventana=i, startNs=left, endNs=right,
            signal=dict(size=unique(w["source"]), fpsDeclared=declared, fpsEffective=effective,
                        fpsReceipt=report.get("sourceFps"), validSamples=len(rates),
                        codec=unique(w["codec"]), hdr=report.get("hdr")),
            display=dict(modeId=mode, refreshHz=active, applied=bool(active and mode) if samples else None,
                         layerHz=hz, samples=len(samples)), surface=unique(w["surface"]),
            route=unique(w["route"]), composition=unique(r["hwc"] for r in layer),
            hwcSamples=len(layer), states=w["states"],
            stages=dict(tDecodeUs=None, tFilterInUs=None, tGpuEndUs=None, tReleaseNs=None,
                        targetReleaseSamples=len(timed), firstTargetNs=timed[0]["targetReleaseNs"] if timed else None,
                        tPresentNs=left, firstPresentNs=left, lastPresentNs=right),
            gpuNs=None, budgetMs=0.8*period/1e6 if period else None, overBudgetFrames=None,
            intervals=dict(count=len(intervals), hz=w["hz"], p50=statistics.median(ms),
                           p95=ms[math.ceil(0.95*len(ms))-1], p99=ms[math.ceil(0.99*len(ms))-1],
                           maximum=max(ms), over1p5=sum(t > 1.5*period for t in intervals) if period else None,
                           burstsGe3=sum(t >= 3*period for t in intervals) if period else None),
            drops=dict(source="decoderDrops", perInterval=ds, validPairs=len(drops), fullCoverage=coverage,
                       deltaMax=max(drops,default=None), overTwo=sum(t > 2 for t in drops) if drops else None,
                       cause=None), av=dict(offsetMs=None, drift=None), buffer=w["bufferMs"],
            thermal=dict(status=unique(w["thermal"]),headroom=None),
            vpp=dict(sourceFps=None,drawsWithGain=None,trialState="NOT_INCLUDED"),
            fallback=dict(cause=None, fromPass=None, toPass=None))
        output.append(item)
    return dict(apkSha256=report["apkSha256"], sessionId=report["sessionId"], startUtc=report["utc"],
                uidUnchanged=True, sameLastSelection=True, trace=report.get("trace"), windows=output,
                opticalQuality=None, fluencyCertified=False,
                unavailable="null means unavailable. Media3 targetReleaseNs is a target, not actual release.")


def f1_complete(data):
    trace = data.get("trace") or {}
    check(trace.get("exit") == 0 and trace.get("packetHeader") is True and
          trace.get("containsMetadata") is True and trace.get("bytes",0) > 0, "no app trace")
    check(len(data["windows"]) == 3, "missing F1 window")
    clock = trace.get("clock") or {}
    check(clock.get("spanNs", 0) >= data["windows"][-1]["endNs"] - data["windows"][0]["startNs"]
          and 0 <= clock.get("maxAlignmentErrorNs", -1) <= 1_000_000
          and len(clock.get("windows", [])) == 3
          and all(w.get("markers", 0) > 0 for w in clock["windows"]), "missing clock alignment")
    for row in data["windows"]:
        check(row["states"] == ["PLAYING"] and row["hwcSamples"] > 0 and row["composition"]
              and row["signal"]["codec"] and row["display"]["applied"]
              and row["stages"]["targetReleaseSamples"] and row["drops"]["validPairs"],
              "incomplete instrumentation")
    return True


def direct_complete(data):
    check(len(data["windows"]) == 3, "missing F2 window")
    for w in data["windows"]:
        check(w["states"] == ["PLAYING"] and w["route"] == "NATIVE_DIRECT" and
              w["composition"] == "DEVICE" and w["hwcSamples"] >= 7 and
              w["drops"]["fullCoverage"] and w["drops"]["deltaMax"] <= 2,
              "F2 route or decoder limit failed")
    return True


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("input", type=Path)
    args = parser.parse_args()
    print(json.dumps(receipt(json.loads(args.input.read_bytes())), indent=2, allow_nan=False))
