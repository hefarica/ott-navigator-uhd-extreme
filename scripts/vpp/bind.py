"""Join Android JSONL samples and external evidence by run and window, without editing originals."""
import argparse
import hashlib
import json
import sys
from pathlib import Path


def samples(raw):
    windows, receipts = {}, {}
    for line in raw.splitlines():
        obj = json.loads(line)
        if "keys" in obj:  # Capability record, never a measurement.
            continue
        receipt = obj.get("schema_version") == 4
        ids = obj["params"] if receipt else obj
        key = ids["runId"], int(ids["sample"])
        dest = receipts if receipt else windows
        if key in dest:
            raise ValueError("duplicate window")
        dest[key] = obj
    return windows, receipts


def bind(raw, manifest):
    windows, receipts = samples(raw)
    sha = hashlib.sha256(raw).hexdigest()
    matrix = isinstance(manifest, list)
    rows = manifest if matrix else [
        pair[name] for pair in manifest["pairs"] for name in ("native", "candidate")
    ]
    seen = set()
    for row in rows:
        key = row.pop("runId"), row.pop("sample")
        if key in seen or "telemetry" in row or "receipt" in row:
            raise ValueError("ambiguous sample")
        seen.add(key)
        record = windows[key]
        if record.get("lab") is not True or record["durationMs"] < 750 or not record["playing"]:
            raise ValueError("not a stable lab sample")
        row["exportSha256"] = sha
        row["telemetry"] = record
        if key in receipts:
            receipt = receipts[key]
            if (receipt["profile"] != record["mode"] or
                    receipt["presentation_path"] != record["presentation_path"] or
                    "x".join(map(str, receipt["presented_size"])) != record["presented_size"] or
                    receipt["drops"] != record["videoDropped"]):
                raise ValueError("mismatched receipt")
            row["receipt"] = receipt
    return manifest


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("export", type=Path)
    parser.add_argument("manifest", type=Path, nargs="?")
    args = parser.parse_args()
    try:
        raw = args.export.read_bytes()
        if args.manifest:
            result = bind(raw, json.loads(args.manifest.read_bytes()))
        else:
            windows, _ = samples(raw)
            fields = ("runId", "sample", "elapsedMs", "mode", "source_size", "presented_size",
                      "videoFps", "videoDropped", "frameworkActive", "stopReason")
            result = [{key: w.get(key) for key in fields} for w in windows.values() if w.get("lab") is True]
        print(json.dumps(result, allow_nan=False, indent=2))
        return 0
    except (OSError, KeyError, ValueError, TypeError, OverflowError, AttributeError):
        print("N_D: invalid export, manifest or sample reference", file=sys.stderr)
        return 2


if __name__ == "__main__":
    sys.exit(main())
