#!/usr/bin/env python3
"""Offline UI geometry comparator for the original-home Visual SSOT.

It reads two Android uiautomator XML dumps (original and UHD Extreme), normalizes the label
text, computes the center of each target element as a percentage of the usable surface and
compares it with HOME-LAYOUT-CONTRACT.json. Exit code 1 means at least one measured delta is
above the configured tolerance. Missing labels are reported as UNKNOWN, never as PASS.

No device, no ADB, no network.
"""
from __future__ import annotations

import argparse
import json
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

BOUNDS_RE = re.compile(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]")


def norm(text: str) -> str:
    return " ".join(text.replace("\n", " ").split())


def nodes(path: Path) -> list[dict]:
    root = ET.parse(path).getroot()
    out = []
    for node in root.iter("node"):
        text = node.attrib.get("text", "")
        bounds = node.attrib.get("bounds", "")
        m = BOUNDS_RE.fullmatch(bounds)
        if text and m:
            x1, y1, x2, y2 = map(int, m.groups())
            out.append({"text": norm(text), "bounds": (x1, y1, x2, y2)})
    return out


def find(items: list[dict], label: str) -> dict | None:
    target = norm(label)
    for item in items:
        if item["text"] == target:
            return item
    return None


def center_percent(bounds: tuple[int, int, int, int], w: int, h: int) -> tuple[float, float]:
    x1, y1, x2, y2 = bounds
    return ((x1 + x2) / 2 / w * 100.0, (y1 + y2) / 2 / h * 100.0)


def main() -> int:
    p = argparse.ArgumentParser()
    p.add_argument("--original", required=True)
    p.add_argument("--replica", required=True)
    p.add_argument("--contract", required=True)
    p.add_argument("--width", type=int, default=1280)
    p.add_argument("--height", type=int, default=900)
    p.add_argument("--out", required=True)
    args = p.parse_args()

    contract = json.loads(Path(args.contract).read_text(encoding="utf-8"))
    tolerance = float(contract["reference"]["tolerancePercent"])
    original = nodes(Path(args.original))
    replica = nodes(Path(args.replica))

    checks = []
    for group in ("primary", "secondary"):
        for element in contract["elements"][group]:
            label = element["label"]
            expected_x = float(element["centerHorizontalPercent"])
            y_range = element["verticalPercent"]
            expected_y = (float(y_range[0]) + float(y_range[1])) / 2.0
            o = find(original, label)
            r = find(replica, label)
            entry = {
                "id": element["id"],
                "label": label,
                "expectedCenterXPercent": expected_x,
                "expectedCenterYPercent": expected_y,
                "status": "UNKNOWN",
            }
            if o and r:
                ox, oy = center_percent(o["bounds"], args.width, args.height)
                rx, ry = center_percent(r["bounds"], args.width, args.height)
                dx, dy = rx - ox, ry - oy
                ok = abs(dx) <= tolerance and abs(dy) <= tolerance
                entry.update({
                    "originalCenter": [round(ox, 3), round(oy, 3)],
                    "replicaCenter": [round(rx, 3), round(ry, 3)],
                    "deltaXPercent": round(dx, 3),
                    "deltaYPercent": round(dy, 3),
                    "status": "PASS" if ok else "FAIL",
                })
            else:
                entry["reason"] = "label missing in one or both dumps"
            checks.append(entry)

    # The clock is measured by its right edge and top, not by a fixed center.
    clock = next((n for n in original if re.fullmatch(r"\d{2}:\d{2}", n["text"])), None)
    rclock = next((n for n in replica if re.fullmatch(r"\d{2}:\d{2}", n["text"])), None)
    if clock and rclock:
        expected_right = float(contract["elements"]["clock"]["rightPercent"])
        right_pct = rclock["bounds"][2] / args.width * 100.0
        top_pct = rclock["bounds"][1] / args.height * 100.0
        checks.append({
            "id": "clock",
            "label": "HH:mm",
            "expectedRightPercent": expected_right,
            "replicaRightPercent": round(right_pct, 3),
            "replicaTopPercent": round(top_pct, 3),
            "status": "PASS" if abs(right_pct - expected_right) <= tolerance else "FAIL",
        })
    else:
        checks.append({"id": "clock", "label": "HH:mm", "status": "UNKNOWN", "reason": "clock missing"})

    failures = [c for c in checks if c["status"] == "FAIL"]
    unknowns = [c for c in checks if c["status"] == "UNKNOWN"]
    receipt = {
        "tool": "ui_layout_compare.py",
        "original": str(args.original),
        "replica": str(args.replica),
        "surface": [args.width, args.height],
        "tolerancePercent": tolerance,
        "checks": checks,
        "summary": {
            "total": len(checks),
            "pass": len(checks) - len(failures) - len(unknowns),
            "fail": len(failures),
            "unknown": len(unknowns),
            "status": "PASS" if not failures and not unknowns else ("FAIL" if failures else "UNKNOWN"),
        },
    }
    out = Path(args.out)
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(receipt, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    print(f"surface={args.width}x{args.height} tolerance={tolerance}%")
    for c in checks:
        print(f"{c['id']:10} {c['status']:7} {c.get('deltaXPercent', '')} {c.get('deltaYPercent', '')}")
    print("status=" + receipt["summary"]["status"])
    return 0 if receipt["summary"]["status"] == "PASS" else 1


if __name__ == "__main__":
    sys.exit(main())
