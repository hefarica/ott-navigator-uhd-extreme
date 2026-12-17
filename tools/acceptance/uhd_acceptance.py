#!/usr/bin/env python3
"""UHD acceptance harness for SPEC-INAPP-4K T11.

It converts a UhdReceipt plus one player capture into PASS / FAIL / N/D.
No player, UI, provider or network access. The harness never fabricates a
measurement: missing presented_size, capture, active_region or viewing distance
produces N/D (or an invalid-receipt result), never PASS.

Metrics
-------
* overshoot luma/chroma: percent of the local high-contrast step that exceeds
  the outer plateau of a 9-pixel edge profile (95th percentile over edges).
* contour RMS: gradient-weighted RMS of the edge transition in pixels
  (95th percentile over edges).
* threshold/distance: presented height >= 2160 -> 2.5 m; >= 1080 -> 2.0 m.
  A receipt must include a measured viewing_distance_m >= the selected distance.

The method is deliberately explicit so the result is reproducible and so a
synthetic fixture (capture_kind=fixture) can never be mistaken for a panel
capture.
"""
from __future__ import annotations

import argparse
import json
import math
import sys
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any

import numpy as np
from PIL import Image

PASS = "PASS"
FAIL = "FAIL"
N_D = "N_D"
INVALID = "INVALID_RECEIPT"

OVERSHOOT_LIMIT_PCT = 2.0
CONTOUR_RMS_LIMIT_PX = 0.5
SUPPORTED_PATHS = {"TUNNEL", "GL_CHAIN", "FALLBACK_GL"}
CAPTURE_KINDS = {"player", "device", "emulator"}
MAX_EDGES = 4096
PROFILE_RADIUS = 4


@dataclass
class Receipt:
    presentation_path: str
    presented_width: int
    presented_height: int
    canvas: Any
    canvas_limited: Any
    active_region: tuple[int, int, int, int]
    capture: Path
    capture_kind: str
    viewing_distance_m: float
    regions: dict[str, tuple[int, int, int, int]] = field(default_factory=dict)


@dataclass
class Metrics:
    luma_overshoot_pct: float | None
    chroma_overshoot_pct: float | None
    contour_rms_px: float | None
    edge_count: int
    regions: dict[str, dict[str, float | None]]


class ReceiptError(ValueError):
    pass


def _size(value: Any) -> tuple[int, int]:
    if isinstance(value, str):
        parts = value.lower().replace(",", "x").split("x")
        if len(parts) != 2:
            raise ReceiptError(f"presented_size is not WxH: {value!r}")
        value = parts
    if isinstance(value, dict):
        value = [value.get("width"), value.get("height")]
    if not isinstance(value, (list, tuple)) or len(value) != 2:
        raise ReceiptError(f"presented_size is not [w,h]: {value!r}")
    try:
        w, h = int(value[0]), int(value[1])
    except (TypeError, ValueError):
        raise ReceiptError(f"presented_size is not integer: {value!r}") from None
    if w <= 0 or h <= 0:
        raise ReceiptError(f"presented_size must be positive: {value!r}")
    return w, h


def _region(value: Any) -> tuple[int, int, int, int]:
    if isinstance(value, dict):
        value = [value.get("x"), value.get("y"), value.get("w"), value.get("h")]
    if not isinstance(value, (list, tuple)) or len(value) != 4:
        raise ReceiptError(f"region is not [x,y,w,h]: {value!r}")
    try:
        x, y, w, h = (int(v) for v in value)
    except (TypeError, ValueError):
        raise ReceiptError(f"region is not integer: {value!r}") from None
    if x < 0 or y < 0 or w <= 0 or h <= 0:
        raise ReceiptError(f"region must have x,y>=0 and w,h>0: {value!r}")
    return x, y, w, h


def load_receipt(path: str | Path, capture_override: str | Path | None = None) -> Receipt:
    source = Path(path)
    try:
        raw = json.loads(source.read_text(encoding="utf-8"))
    except Exception as exc:
        raise ReceiptError(f"cannot read receipt {source}: {exc}") from exc
    if not isinstance(raw, dict):
        raise ReceiptError("receipt must be a JSON object")
    for field_name in ("presented_size", "presentation_path", "canvas", "canvas_limited", "active_region", "capture", "viewing_distance_m"):
        if field_name not in raw:
            raise ReceiptError(f"receipt missing mandatory field: {field_name}")
    psize = _size(raw["presented_size"])
    ppath = raw["presentation_path"]
    if ppath not in SUPPORTED_PATHS:
        raise ReceiptError(f"presentation_path must be one of {sorted(SUPPORTED_PATHS)}, got {ppath!r}")
    canvas = raw["canvas"]
    limited = raw["canvas_limited"]
    active = _region(raw["active_region"])
    capture = Path(capture_override) if capture_override else Path(raw["capture"])
    capture_kind = str(raw.get("capture_kind", "unknown")).lower()
    try:
        distance = float(raw["viewing_distance_m"])
    except (TypeError, ValueError):
        raise ReceiptError("viewing_distance_m must be numeric") from None
    regions = {}
    for name, value in (raw.get("regions") or {}).items():
        if name in ("text", "face", "grid"):
            regions[name] = _region(value)
    return Receipt(ppath, psize[0], psize[1], canvas, limited, active, capture, capture_kind, distance, regions)


def required_distance_m(presented_height: int) -> float | None:
    """SP6bis: 1080 -> 2.0 m; 2160 -> 2.5 m. 1440 uses the 1080 rule; below 1080 is N/D."""
    if presented_height >= 2160:
        return 2.5
    if presented_height >= 1080:
        return 2.0
    return None


def _profile_metrics(profile: np.ndarray) -> tuple[float, float]:
    """Return (overshoot_pct, edge_rms_px) for a 1-D edge profile."""
    p = np.asarray(profile, dtype=float)
    if p.size < 5 or not np.all(np.isfinite(p)):
        return 0.0, 99.0
    left = float(np.mean(p[:2]))
    right = float(np.mean(p[-2:]))
    step = abs(right - left)
    if step < 4.0:
        return 0.0, 99.0
    inner = p[2:-2]
    max_allowed = max(left, right)
    min_allowed = min(left, right)
    excursion = max(0.0, float(np.max(inner)) - max_allowed, min_allowed - float(np.min(inner)))
    overshoot = 100.0 * excursion / step
    g = np.abs(np.diff(p))
    total = float(np.sum(g))
    if total <= 0:
        return overshoot, 99.0
    idx = np.arange(g.size, dtype=float) + 0.5
    centroid = float(np.sum(idx * g) / total)
    rms = math.sqrt(float(np.sum(g * (idx - centroid) ** 2) / total))
    return overshoot, rms


def _measure_region(rgb: np.ndarray) -> tuple[float | None, float | None, float | None, int]:
    """Measure a region. Returns luma overshoot, chroma overshoot, contour RMS, edges."""
    if rgb.ndim != 3 or rgb.shape[0] < 9 or rgb.shape[1] < 9:
        return None, None, None, 0
    r = rgb[:, :, 0].astype(float); g = rgb[:, :, 1].astype(float); b = rgb[:, :, 2].astype(float)
    y = 0.2126 * r + 0.7152 * g + 0.0722 * b
    cb = 128.0 - 0.114572 * r - 0.385428 * g + 0.5 * b
    cr = 128.0 + 0.5 * r - 0.454153 * g - 0.045847 * b
    gy, gx = np.gradient(y)
    mag = np.sqrt(gx * gx + gy * gy)
    interior = mag[2:-2, 2:-2]
    if interior.size == 0 or float(np.max(interior)) <= 0:
        return None, None, None, 0
    cutoff = max(float(np.percentile(interior, 99.0)), 2.0)
    ys, xs = np.where(mag >= cutoff)
    candidates = [(int(yy), int(xx)) for yy, xx in zip(ys, xs) if PROFILE_RADIUS < yy < y.shape[0] - PROFILE_RADIUS - 1 and PROFILE_RADIUS < xx < y.shape[1] - PROFILE_RADIUS - 1]
    if not candidates:
        return None, None, None, 0
    if len(candidates) > MAX_EDGES:
        step = len(candidates) / MAX_EDGES
        candidates = [candidates[int(i * step)] for i in range(MAX_EDGES)]
    luma_over: list[float] = []
    chroma_over: list[float] = []
    rmses: list[float] = []
    for yy, xx in candidates:
        horizontal = abs(gx[yy, xx]) >= abs(gy[yy, xx])
        if horizontal:
            yp = y[yy, xx - PROFILE_RADIUS:xx + PROFILE_RADIUS + 1]
            cbp = cb[yy, xx - PROFILE_RADIUS:xx + PROFILE_RADIUS + 1]
            crp = cr[yy, xx - PROFILE_RADIUS:xx + PROFILE_RADIUS + 1]
        else:
            yp = y[yy - PROFILE_RADIUS:yy + PROFILE_RADIUS + 1, xx]
            cbp = cb[yy - PROFILE_RADIUS:yy + PROFILE_RADIUS + 1, xx]
            crp = cr[yy - PROFILE_RADIUS:yy + PROFILE_RADIUS + 1, xx]
        over, rms = _profile_metrics(yp)
        if rms < 90:
            rmses.append(rms)
            luma_over.append(over)
        # chroma: take the worse of Cb/Cr, only if its step is meaningful
        for cp in (cbp, crp):
            co, crms = _profile_metrics(cp)
            if crms < 90:
                chroma_over.append(co)
    def p95(values: list[float]) -> float | None:
        return float(np.percentile(values, 95)) if values else None
    return p95(luma_over), p95(chroma_over), p95(rmses), len(candidates)


def measure_capture(receipt: Receipt) -> Metrics:
    if not receipt.capture.exists():
        raise ReceiptError(f"capture not found: {receipt.capture}")
    try:
        image = Image.open(receipt.capture).convert("RGB")
    except Exception as exc:
        raise ReceiptError(f"cannot decode capture {receipt.capture}: {exc}") from exc
    arr = np.asarray(image)
    x, y, w, h = receipt.active_region
    if x + w > arr.shape[1] or y + h > arr.shape[0]:
        raise ReceiptError(f"active_region outside capture: {receipt.active_region} vs {arr.shape[1]}x{arr.shape[0]}")
    crop = arr[y:y + h, x:x + w]
    lo, co, rms, edges = _measure_region(crop)
    region_metrics: dict[str, dict[str, float | None]] = {}
    for name, box in receipt.regions.items():
        rx, ry, rw, rh = box
        if rx + rw > arr.shape[1] or ry + rh > arr.shape[0]:
            region_metrics[name] = {"luma_overshoot_pct": None, "chroma_overshoot_pct": None, "contour_rms_px": None, "error": "outside capture"}
            continue
        rlo, rco, rrms, _ = _measure_region(arr[ry:ry + rh, rx:rx + rw])
        region_metrics[name] = {"luma_overshoot_pct": rlo, "chroma_overshoot_pct": rco, "contour_rms_px": rrms}
    return Metrics(lo, co, rms, edges, region_metrics)


def evaluate(receipt: Receipt) -> dict[str, Any]:
    """Return a result dict. Never returns PASS without a real capture and metrics."""
    required = required_distance_m(receipt.presented_height)
    base: dict[str, Any] = {
        "presentation_path": receipt.presentation_path,
        "presented_size": [receipt.presented_width, receipt.presented_height],
        "required_distance_m": required,
        "viewing_distance_m": receipt.viewing_distance_m,
        "capture": str(receipt.capture),
        "capture_kind": receipt.capture_kind,
        "thresholds": {"luma_chroma_overshoot_pct": OVERSHOOT_LIMIT_PCT, "contour_rms_px": CONTOUR_RMS_LIMIT_PX},
        "reasons": [],
    }
    if required is None:
        base.update(status=N_D, reasons=["presented_size below 1080; no SPEC 6bis acceptance threshold"])
        return base
    if receipt.capture_kind not in CAPTURE_KINDS:
        base.update(status=N_D, reasons=[f"capture_kind {receipt.capture_kind!r} is not a player/device measurement"])
        return base
    if receipt.viewing_distance_m < required:
        base.update(status=FAIL, reasons=[f"viewing_distance_m {receipt.viewing_distance_m} < required {required} m"])
        return base
    try:
        metrics = measure_capture(receipt)
    except ReceiptError as exc:
        base.update(status=N_D, reasons=[str(exc)])
        return base
    base["metrics"] = {
        "luma_overshoot_pct": metrics.luma_overshoot_pct,
        "chroma_overshoot_pct": metrics.chroma_overshoot_pct,
        "contour_rms_px": metrics.contour_rms_px,
        "edge_count": metrics.edge_count,
        "regions": metrics.regions,
    }
    # When the receipt declares text/face/grid regions, take the worst measured
    # region as well as the full active region; this is what makes the harness
    # pattern/text/face-aware without inventing boxes.
    def worst(overall: float | None, key: str) -> float | None:
        values = [overall] + [r[key] for r in metrics.regions.values() if r.get(key) is not None]
        values = [v for v in values if v is not None]
        return max(values) if values else None
    luma_metric = worst(metrics.luma_overshoot_pct, "luma_overshoot_pct")
    chroma_metric = worst(metrics.chroma_overshoot_pct, "chroma_overshoot_pct")
    rms_metric = worst(metrics.contour_rms_px, "contour_rms_px")
    base["metrics"].update({
        "luma_overshoot_pct": luma_metric,
        "chroma_overshoot_pct": chroma_metric,
        "contour_rms_px": rms_metric,
    })
    failures = []
    if luma_metric is None:
        failures.append("luma overshoot not measurable")
    elif luma_metric > OVERSHOOT_LIMIT_PCT:
        failures.append(f"luma overshoot {luma_metric:.3f}% > {OVERSHOOT_LIMIT_PCT}%")
    if chroma_metric is None:
        failures.append("chroma overshoot not measurable")
    elif chroma_metric > OVERSHOOT_LIMIT_PCT:
        failures.append(f"chroma overshoot {chroma_metric:.3f}% > {OVERSHOOT_LIMIT_PCT}%")
    if rms_metric is None:
        failures.append("contour RMS not measurable")
    elif rms_metric > CONTOUR_RMS_LIMIT_PX:
        failures.append(f"contour RMS {rms_metric:.3f} px > {CONTOUR_RMS_LIMIT_PX} px")
    if metrics.edge_count == 0:
        failures.append("no edge measured")
    base["status"] = PASS if not failures else FAIL
    base["reasons"] = failures if failures else ["all measured metrics within threshold at required distance"]
    return base


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="UHD acceptance harness (SPEC-INAPP-4K T11)")
    parser.add_argument("--receipt", required=True, help="UhdReceipt JSON")
    parser.add_argument("--capture", help="override capture path (testing only; receipt still decides capture_kind)")
    parser.add_argument("--json", action="store_true", help="emit JSON only")
    args = parser.parse_args(argv)
    try:
        receipt = load_receipt(args.receipt, args.capture)
        result = evaluate(receipt)
    except ReceiptError as exc:
        result = {"status": INVALID, "reasons": [str(exc)]}
    print(json.dumps(result, indent=2, ensure_ascii=False))
    return 0 if result["status"] == PASS else (1 if result["status"] == FAIL else 2)


if __name__ == "__main__":
    raise SystemExit(main())
