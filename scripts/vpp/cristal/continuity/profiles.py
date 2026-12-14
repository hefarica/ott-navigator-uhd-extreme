"""Typed projection of existing Android LAB maps. No addresses, names, headers, or tokens in the report."""
from pathlib import Path
import sys
import json
import zipfile
from collections import Counter

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
import arrays
from verify import check


def align(data, lab):
    obj = arrays.parse(data)
    changed = Counter()
    rows = []
    profiles = obj["profiles"]
    check(set(profiles) == {"P" + str(i / 2).removesuffix(".0") for i in range(12)}, "expected 12 unique profiles")

    def assign(owner, key, value, prefix):
        check(type(owner[key]) is int and type(value) is int, prefix + key)
        if owner[key] != value:
            changed[prefix + key] += 1
        owner[key] = value

    for name, profile in sorted(profiles.items()):
        b, s, p = profile["buffer_policy"], profile["settings"], profile["prefetch_config"]
        e, rule = b["effective"], b["policy"]
        seconds, count = e["target_s"], e["prefetch_segments"]
        check(seconds == min(b["declared"]["target_s"], rule["cap_s"]) and
              seconds * 1000 == e["target_ms"] and e["min_ms"] <= e["target_ms"] <= e["max_ms"]
              and e["exo_min_ms"] <= e["exo_max_ms"], "inconsistent envelope " + name)
        check(count == min(6, max(2, round(seconds / rule["segment_duration_s"]))) and
              0 < rule["startup_ms"] <= rule["resume_ms"] <= e["target_ms"], "invalid timing " + name)
        rows.append(dict(lab=lab, id=name, requestedSec=s["bufferTargetSec"], genericSec=s["bufferSeconds"],
                         targetMs=e["target_ms"], startupMs=rule["startup_ms"], resumeMs=rule["resume_ms"],
                         previous=s["prefetchSegments"], prefetch=count, parallel=1))
        assign(s, "bufferEffectiveSec", seconds, "settings.")
        assign(s, "prefetchSegments", count, "settings.")
        assign(e, "parallel_downloads", 1, "effective.")
        assign(p, "buffer_target_seconds", seconds, "prefetch_config.")
        for key in ("prefetch_segments", "segments_ahead"):
            if key in p:
                assign(p, key, count, "prefetch_config.")
        for key in ("parallel_workers", "parallel_downloads"):
            if key in p:
                assign(p, key, 1, "prefetch_config.")
    if lab == 1:
        meta = obj["_meta"]["buffer_policy"]
        check(meta["measured_on_device"] is False, "not a measurement")
        assign(meta, "parallel_downloads", 1, "metadata.")
    # Retain the historical source notes, alternative HLS.js engine and requested values.
    raw = json.dumps(obj, ensure_ascii=False, separators=(",", ":"), allow_nan=False).encode()
    return raw, rows, changed


def project(apk):
    saved = arrays.parse(arrays.CONFIG.read_bytes())
    arrays.validate(saved)
    actual = arrays.extract(apk)
    for key in actual:
        check(actual[key] == saved[key], "unexpected input " + key)
    patches, records, counts = {}, [], Counter()
    with zipfile.ZipFile(apk) as z:
        for i in range(3):
            name = f"assets/lab-{i}.json"
            patches[name], rows, diff = align(z.read(name), i)
            again, _, remaining = align(patches[name], i)
            check(not remaining and again == patches[name], "normalization not idempotent")
            records.extend(rows)
            counts.update(diff)
    check(len(records) == 36 and counts["settings.prefetchSegments"] == 24, "unexpected profile drift")
    return patches, dict(profiles=records, changes=[dict(key=k, count=v) for k, v in sorted(counts.items())])


if __name__ == "__main__":
    print(json.dumps(project(Path(sys.argv[1]))[1], indent=2))
