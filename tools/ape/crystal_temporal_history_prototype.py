#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
#
# Crystal temporal-history clean-room prototype (t134).
#
# WHAT THIS IS
#   A self-contained, deterministic benchmark that measures whether a *temporal history with
#   its own motion compensation and confidence* improves PSNR / temporal stability over a
#   per-frame baseline on a synthetic moving+noisy sequence.
#
# WHAT THIS IS NOT
#   It is NOT a port of Upscale-A-Video and it does NOT use S-Lab code, weights, checkpoints,
#   models, or the S-Lab repository. Only the public *concept* named in the task is re-derived
#   here: own block matching -> own warp -> confidence-weighted blend -> scene-cut reset.
#   No network access, no downloads, no video decoder, no APK/Crystal integration.
#
#   Third-party imports: numpy + Python standard library only.
#
# USAGE
#   python tools/ape/crystal_temporal_history_prototype.py \
#       --out tools/ape/crystal_temporal_history_metrics.json
#
#   Deterministic: same seed + same config => identical metrics (timing fields are measured,
#   not deterministic; they are isolated under "measured_cost").
"""Clean-room temporal-history prototype and synthetic benchmark."""

from __future__ import annotations

import argparse
import hashlib
import json
import math
import platform
import sys
import time
from dataclasses import dataclass, asdict

import numpy as np

VERSION = "1.0.0"
SCRIPT_PATH = __file__


# --------------------------------------------------------------------------------------
# Configuration
# --------------------------------------------------------------------------------------
@dataclass
class Config:
    """All parameters of the benchmark. Every value is explicit in the JSON output."""

    seed: int = 20261212
    frames: int = 48
    height: int = 96
    width: int = 96

    # Motion of the synthetic camera (integer pixels, so block matching is exact in the
    # textured interior; the benchmark does not pretend to test sub-pixel flow).
    motion_x_amp: int = 6
    motion_y_amp: int = 4
    motion_x_period: int = 24
    motion_y_period: int = 18
    canvas_margin: int = 12

    # Noise added to the observed sequence (the clean sequence is the ground truth).
    noise_sigma: float = 0.04

    # One hard scene cut, so history reset can be measured (frame index counted from 0).
    scene_cut_frame: int = 32

    # Own block matching.
    block_size: int = 8
    search_radius: int = 6
    match_blur_size: int = 3

    # Confidence / blending.
    blend_max: float = 0.70
    confidence_tau: float = 0.020
    cut_threshold: float = 0.080  # mean |current - aligned_history| that forces a reset

    # Verdict thresholds are pre-registered HERE, before seeing results.
    significant_delta_psnr_db: float = 1.0
    significant_temporal_reduction_pct: float = 10.0

    # Cost extrapolation reference frame intervals (ms); used only for the feasibility note.
    realtime_frame_budget_ms_30fps: float = 33.3
    realtime_frame_budget_ms_60fps: float = 16.7

    # Optional wall-clock measurement (off by default: it is machine/load dependent and would
    # break byte-reproducibility of the JSON). The deterministic cost verdict uses the analytic
    # work model below, not the wall clock.
    include_timing: bool = False

    # Analytic lower-bound work model for the own block matching (deterministic).
    # One block SAD = bs*bs subtractions + bs*bs abs + bs*bs additions ~= 3*bs*bs scalar ops.
    # The assumed CPU throughput is deliberately conservative (1e9 scalar ops/s); numpy is
    # faster per op in this prototype, but a 2 GB TV box CPU has no such headroom for 4K.
    assumed_ops_per_second: float = 1.0e9


# --------------------------------------------------------------------------------------
# Deterministic synthetic sequence: clean ground truth, observed frames, motion, scene cut
# --------------------------------------------------------------------------------------
def make_texture(rng: np.random.Generator, height: int, width: int) -> np.ndarray:
    """A deterministic texture with smooth gradients and sharp structures (block-matchable)."""
    yy, xx = np.mgrid[0:height, 0:width].astype(np.float64)
    texture = np.zeros((height, width), dtype=np.float64)
    for _ in range(6):
        fx = rng.uniform(0.015, 0.09)
        fy = rng.uniform(0.015, 0.09)
        phase = rng.uniform(0.0, 2.0 * math.pi)
        texture += rng.uniform(0.15, 0.4) * np.sin(2.0 * math.pi * (fx * xx + fy * yy) + phase)
    # Sharp structures: a couple of rectangles and a disc, with deterministic placement.
    for _ in range(4):
        x0 = int(rng.integers(0, max(1, width - 12)))
        y0 = int(rng.integers(0, max(1, height - 12)))
        w = int(rng.integers(6, 20))
        h = int(rng.integers(6, 20))
        value = float(rng.uniform(0.35, 0.9))
        texture[y0:y0 + h, x0:x0 + w] = value
    cy = float(rng.uniform(0.25, 0.75) * height)
    cx = float(rng.uniform(0.25, 0.75) * width)
    radius = float(rng.uniform(5.0, 10.0))
    disc = (yy - cy) ** 2 + (xx - cx) ** 2 <= radius ** 2
    texture[disc] = float(rng.uniform(0.05, 0.3))
    # Normalise into [0.05, 0.95] so clipping never hides method differences.
    texture = (texture - texture.min()) / (texture.max() - texture.min() + 1e-12)
    return 0.05 + 0.9 * texture


def make_sequence(cfg: Config) -> tuple[np.ndarray, np.ndarray, np.ndarray, np.ndarray]:
    """Return (clean, observed, gt_motion_x, gt_motion_y) arrays, shapes (T,H,W) / (T,)."""
    rng = np.random.default_rng(cfg.seed)
    margin = cfg.canvas_margin
    ch = cfg.height + 2 * margin
    cw = cfg.width + 2 * margin

    canvas_a = make_texture(rng, ch, cw)
    canvas_b = make_texture(rng, ch, cw)  # independent scene for the cut

    clean = np.zeros((cfg.frames, cfg.height, cfg.width), dtype=np.float64)
    motion_x = np.zeros(cfg.frames, dtype=np.int32)
    motion_y = np.zeros(cfg.frames, dtype=np.int32)

    for t in range(cfg.frames):
        dx = int(round(cfg.motion_x_amp * math.sin(2.0 * math.pi * t / cfg.motion_x_period)))
        dy = int(round(cfg.motion_y_amp * math.cos(2.0 * math.pi * t / cfg.motion_y_period)))
        motion_x[t], motion_y[t] = dx, dy
        canvas = canvas_a if t < cfg.scene_cut_frame else canvas_b
        clean[t] = canvas[margin + dy:margin + dy + cfg.height,
                          margin + dx:margin + dx + cfg.width]

    noise = rng.normal(0.0, cfg.noise_sigma, size=clean.shape)
    observed = np.clip(clean + noise, 0.0, 1.0)
    return clean, observed, motion_x, motion_y


# --------------------------------------------------------------------------------------
# Small image helpers (own implementations; no cv2/scipy)
# --------------------------------------------------------------------------------------
def box_blur(image: np.ndarray, size: int) -> np.ndarray:
    """Separable box blur with edge padding; own implementation."""
    if size <= 1:
        return image.copy()
    radius = size // 2
    padded = np.pad(image, radius, mode="edge")
    kernel = np.ones(size, dtype=np.float64) / size
    # Separable convolution implemented with cumulative sums would be faster, but this is
    # explicit and small enough for the synthetic benchmark.
    rows = np.apply_along_axis(lambda r: np.convolve(r, kernel, mode="valid"), 1, padded)
    cols = np.apply_along_axis(lambda c: np.convolve(c, kernel, mode="valid"), 0, rows)
    return cols


def sample_nearest(padded: np.ndarray, ys: np.ndarray, xs: np.ndarray) -> np.ndarray:
    """Nearest-neighbour sampling from an edge-padded image (own warp sampler)."""
    h = padded.shape[0]
    w = padded.shape[1]
    yi = np.clip(ys.astype(np.int64), 0, h - 1)
    xi = np.clip(xs.astype(np.int64), 0, w - 1)
    return padded[yi, xi]


def psnr_db(reference: np.ndarray, candidate: np.ndarray) -> float:
    """PSNR in dB for data in [0,1]."""
    mse = float(np.mean((reference.astype(np.float64) - candidate.astype(np.float64)) ** 2))
    if mse <= 0.0:
        return 99.0
    return 10.0 * math.log10(1.0 / mse)


# --------------------------------------------------------------------------------------
# Own block matching + dense warp + confidence
# --------------------------------------------------------------------------------------
def block_motion(previous: np.ndarray, current: np.ndarray, cfg: Config) -> tuple[np.ndarray, np.ndarray]:
    """Own integer block matching.

    Returns (motion, sad_norm):
      motion: (rows, cols, 2) int vectors, motion[by,bx] = (dy, dx) such that
              previous[y+dy, x+dx] ~= current[y, x] for the block.
      sad_norm: (rows, cols) mean absolute residual of the best match, in [0,1].
    Matching is done on box-blurred copies (noise suppression); vectors are the argmin of
    SAD over the search window. No external optical-flow library is used.
    """
    prev = box_blur(previous, cfg.match_blur_size)
    cur = box_blur(current, cfg.match_blur_size)
    h, w = cur.shape
    bs = cfg.block_size
    rows, cols = h // bs, w // bs
    r = cfg.search_radius
    prev_pad = np.pad(prev, r, mode="edge")

    best_sad = np.full((rows, cols), np.inf, dtype=np.float64)
    best_dy = np.zeros((rows, cols), dtype=np.int32)
    best_dx = np.zeros((rows, cols), dtype=np.int32)

    for dy in range(-r, r + 1):
        for dx in range(-r, r + 1):
            shifted = prev_pad[r + dy:r + dy + h, r + dx:r + dx + w]
            diff = np.abs(cur - shifted)
            blocks = diff.reshape(rows, bs, cols, bs).mean(axis=(1, 3))
            better = blocks < best_sad
            best_sad = np.where(better, blocks, best_sad)
            best_dy = np.where(better, dy, best_dy).astype(np.int32)
            best_dx = np.where(better, dx, best_dx).astype(np.int32)

    motion = np.stack([best_dy, best_dx], axis=-1)
    sad_norm = np.clip(best_sad, 0.0, 1.0)
    return motion, sad_norm


def warp_with_motion(previous: np.ndarray, motion: np.ndarray, cfg: Config) -> np.ndarray:
    """Warp the previous image with the block motion field (nearest-neighbour, own code)."""
    bs = cfg.block_size
    h, w = previous.shape
    rows = h // bs
    cols = w // bs
    # Dense field: every pixel of a block inherits the block vector.
    dy_dense = np.repeat(np.repeat(motion[..., 0], bs, axis=0), bs, axis=1)
    dx_dense = np.repeat(np.repeat(motion[..., 1], bs, axis=0), bs, axis=1)
    dy_dense = dy_dense[:h, :w]
    dx_dense = dx_dense[:h, :w]
    yy, xx = np.mgrid[0:h, 0:w]
    padded = np.pad(previous, cfg.search_radius + cfg.block_size, mode="edge")
    return sample_nearest(padded, yy + dy_dense + cfg.search_radius + cfg.block_size,
                          xx + dx_dense + cfg.search_radius + cfg.block_size)


def block_confidence(sad_norm: np.ndarray, cfg: Config) -> np.ndarray:
    """Own confidence: exponential in the normalised best-match residual."""
    return np.exp(-np.clip(sad_norm, 0.0, 1.0) / cfg.confidence_tau)


# --------------------------------------------------------------------------------------
# Methods (all causal, deterministic)
# --------------------------------------------------------------------------------------
@dataclass
class RunResult:
    name: str
    psnr_per_frame: list[float]
    resets: list[int]
    runtime_ms_per_frame: list[float]

    @property
    def psnr_mean(self) -> float:
        return float(np.mean(self.psnr_per_frame))


def run_baseline_raw(clean: np.ndarray, observed: np.ndarray, cfg: Config) -> RunResult:
    times = []
    psnrs = []
    for t in range(observed.shape[0]):
        start = time.perf_counter()
        out = observed[t]
        times.append((time.perf_counter() - start) * 1000.0)
        psnrs.append(psnr_db(clean[t], out))
    return RunResult("baseline_raw", psnrs, [], times)


def run_baseline_spatial(clean: np.ndarray, observed: np.ndarray, cfg: Config) -> RunResult:
    times, psnrs = [], []
    for t in range(observed.shape[0]):
        start = time.perf_counter()
        out = box_blur(observed[t], 3)
        times.append((time.perf_counter() - start) * 1000.0)
        psnrs.append(psnr_db(clean[t], out))
    return RunResult("baseline_spatial_3x3", psnrs, [], times)


def run_history(
    name: str,
    clean: np.ndarray,
    observed: np.ndarray,
    cfg: Config,
    motion_compensated: bool,
    confidence_weighted: bool,
    reset_on_cut: bool,
) -> RunResult:
    """Recursive temporal history; the only differences between variants are the flags."""
    frames = observed.shape[0]
    history = observed[0].copy()
    psnrs = [psnr_db(clean[0], history)]
    resets: list[int] = []
    times: list[float] = []

    for t in range(1, frames):
        start = time.perf_counter()
        current = observed[t]
        if motion_compensated:
            motion, sad = block_motion(observed[t - 1], current, cfg)
            aligned = warp_with_motion(history, motion, cfg)
            if confidence_weighted:
                conf = block_confidence(sad, cfg)
                conf_dense = np.repeat(np.repeat(conf, cfg.block_size, axis=0),
                                       cfg.block_size, axis=1)[:current.shape[0], :current.shape[1]]
                weight = cfg.blend_max * conf_dense
            else:
                weight = np.full_like(current, 0.5)
        else:
            aligned = history
            weight = np.full_like(current, 0.5)

        # Scene-cut detection on the *aligned* history: a hard cut makes the residual jump.
        residual = float(np.mean(np.abs(current - aligned)))
        if reset_on_cut and residual > cfg.cut_threshold:
            history = current.copy()
            resets.append(t)
        else:
            history = np.clip(weight * aligned + (1.0 - weight) * current, 0.0, 1.0)
        times.append((time.perf_counter() - start) * 1000.0)
        psnrs.append(psnr_db(clean[t], history))

    return RunResult(name, psnrs, resets, times)


# --------------------------------------------------------------------------------------
# Metrics
# --------------------------------------------------------------------------------------
def temporal_metrics(gt: np.ndarray, outputs: np.ndarray) -> dict:
    """Temporal stability metrics.

    - temporal_diff_mean: mean |out_t - out_{t-1}| (absolute flicker/instability; lower is
      more stable, but moving content contributes for every method).
    - gt_temporal_diff_mean: the same metric on the clean ground truth; reference so a reader
      can see how much of the motion-induced change is intrinsic.
    - error_temporal_variance: mean over pixels of the variance across time of (out - gt);
      isolates the temporal fluctuation of the *error* (noise flicker), lower is better.
    """
    diffs = [float(np.mean(np.abs(outputs[t] - outputs[t - 1]))) for t in range(1, outputs.shape[0])]
    gt_diffs = [float(np.mean(np.abs(gt[t] - gt[t - 1]))) for t in range(1, gt.shape[0])]
    error = outputs - gt
    error_var = float(np.mean(np.var(error, axis=0)))
    return {
        "temporal_diff_mean": float(np.mean(diffs)),
        "temporal_diff_per_frame": diffs,
        "gt_temporal_diff_mean": float(np.mean(gt_diffs)),
        "error_temporal_variance": error_var,
    }


def summarise(name: str, result: RunResult, clean: np.ndarray, outputs: np.ndarray,
              cfg: Config) -> dict:
    cut = cfg.scene_cut_frame
    pre = result.psnr_per_frame[1:cut]
    post = result.psnr_per_frame[cut + 1:]
    temporal = temporal_metrics(clean, outputs)
    entry = {
        "name": name,
        "psnr_db": {
            "mean": result.psnr_mean,
            "min": float(np.min(result.psnr_per_frame)),
            "max": float(np.max(result.psnr_per_frame)),
            "per_frame": [round(value, 6) for value in result.psnr_per_frame],
            "pre_cut_mean": float(np.mean(pre)) if pre else None,
            "post_cut_mean": float(np.mean(post)) if post else None,
            "transition_frame": cfg.scene_cut_frame,
            "transition_psnr": result.psnr_per_frame[cut],
        },
        "temporal": {key: (round(value, 9) if isinstance(value, float) else value)
                     for key, value in temporal.items()},
        "scene_resets": result.resets,
        "scene_reset_count": len(result.resets),
    }
    if cfg.include_timing:
        entry["measured_cost"] = {
            "runtime_ms_per_frame_mean": float(np.mean(result.runtime_ms_per_frame[1:])),
            "runtime_ms_total": float(np.sum(result.runtime_ms_per_frame)),
        }
    return entry


# --------------------------------------------------------------------------------------
# Main
# --------------------------------------------------------------------------------------
def script_sha256() -> str:
    with open(SCRIPT_PATH, "rb") as handle:
        return hashlib.sha256(handle.read()).hexdigest()


def work_model(cfg: Config) -> dict:
    """Deterministic lower-bound cost of the own block matching at several frame sizes.

    The model is intentionally simple and conservative: every block does (2R+1)^2 SAD
    evaluations per frame, each SAD costs ~3*bs*bs scalar operations, and the assumed CPU
    throughput is 1e9 scalar ops/s. It is a LOWER bound for real 4K motion (a real search needs
    more than R=6 pixels and more work per candidate), so it cannot overstate feasibility.
    """
    bs = cfg.block_size
    blocks = (cfg.height // bs) * (cfg.width // bs)
    shifts = (2 * cfg.search_radius + 1) ** 2
    sads_at_reference = blocks * shifts
    ops_per_sad = 3 * bs * bs

    def row(label: str, h: int, w: int) -> dict:
        scale = (h * w) / (cfg.height * cfg.width)
        sads = sads_at_reference * scale
        ops = sads * ops_per_sad
        ms = ops / cfg.assumed_ops_per_second * 1000.0
        return {
            "size": label,
            "block_sads_per_frame": round(sads, 3),
            "lower_bound_ops_per_frame": round(ops, 3),
            "estimated_ms_per_frame_lower_bound": round(ms, 3),
            "estimated_fps_upper_bound": round(1000.0 / ms, 4) if ms > 0 else None,
            "fits_30fps_budget": ms <= cfg.realtime_frame_budget_ms_30fps,
            "fits_60fps_budget": ms <= cfg.realtime_frame_budget_ms_60fps,
        }

    return {
        "assumption": "SAD candidates per frame = (H/bs)*(W/bs)*(2R+1)^2; 3*bs*bs ops per SAD;"
                      " 1e9 scalar ops/s; lower bound for real 4K (larger search needed).",
        "ops_per_block_sad": ops_per_sad,
        "block_sads_per_frame_reference_96": sads_at_reference,
        "targets": {
            "96x96_reference": row("96x96", cfg.height, cfg.width),
            "720p_1280x720": row("720p", 720, 1280),
            "1080p_1920x1080": row("1080p", 1080, 1920),
            "2160p_3840x2160": row("2160p", 2160, 3840),
        },
    }


def deterministic_digest(payload: dict) -> str:
    """SHA-256 over the reproducible subset of the payload (timings and the digest removed)."""
    clone = json.loads(json.dumps(payload))
    for method in clone.get("methods", []):
        method.pop("measured_cost", None)
    clone.get("cost", {}).pop("measured", None)
    clone.get("reproducibility", {}).pop("deterministic_digest", None)
    config = clone.get("reproducibility", {}).get("config")
    if isinstance(config, dict):
        # The wall-clock switch does not change any metric, so it must not change the digest.
        config.pop("include_timing", None)
    canonical = json.dumps(clone, sort_keys=True, separators=(",", ":"))
    return hashlib.sha256(canonical.encode("utf-8")).hexdigest()


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="Clean-room temporal-history benchmark")
    parser.add_argument("--out", default="tools/ape/crystal_temporal_history_metrics.json")
    parser.add_argument("--seed", type=int, default=Config.seed)
    parser.add_argument("--frames", type=int, default=Config.frames)
    parser.add_argument("--height", type=int, default=Config.height)
    parser.add_argument("--width", type=int, default=Config.width)
    parser.add_argument("--noise-sigma", type=float, default=Config.noise_sigma)
    parser.add_argument("--scene-cut-frame", type=int, default=Config.scene_cut_frame)
    parser.add_argument("--block-size", type=int, default=Config.block_size)
    parser.add_argument("--search-radius", type=int, default=Config.search_radius)
    parser.add_argument("--include-timing", action="store_true",
                        help="also record wall-clock timings (machine dependent; off by default)")
    args = parser.parse_args(argv)

    cfg = Config(
        seed=args.seed, frames=args.frames, height=args.height, width=args.width,
        noise_sigma=args.noise_sigma, scene_cut_frame=args.scene_cut_frame,
        block_size=args.block_size, search_radius=args.search_radius,
        include_timing=args.include_timing,
    )
    if cfg.height % cfg.block_size or cfg.width % cfg.block_size:
        raise SystemExit("height/width must be divisible by block_size")
    if not 0 < cfg.scene_cut_frame < cfg.frames - 1:
        raise SystemExit("scene_cut_frame must be inside the sequence with frames on both sides")

    clean, observed, gt_dx, gt_dy = make_sequence(cfg)
    outputs: dict[str, np.ndarray] = {}

    # Baseline: per frame, no history.
    res = run_baseline_raw(clean, observed, cfg)
    outputs[res.name] = observed.copy()
    summaries = [summarise(res.name, res, clean, outputs[res.name], cfg)]

    res = run_baseline_spatial(clean, observed, cfg)
    outputs[res.name] = np.stack([box_blur(observed[t], 3) for t in range(cfg.frames)])
    summaries.append(summarise(res.name, res, clean, outputs[res.name], cfg))

    # Ablations: history without motion compensation and without confidence.
    res = run_history("history_no_motion", clean, observed, cfg,
                      motion_compensated=False, confidence_weighted=False, reset_on_cut=True)
    outputs[res.name] = _replay_history(clean, observed, cfg, False, False, True)
    summaries.append(summarise(res.name, res, clean, outputs[res.name], cfg))

    res = run_history("history_motion_no_confidence", clean, observed, cfg,
                      motion_compensated=True, confidence_weighted=False, reset_on_cut=True)
    outputs[res.name] = _replay_history(clean, observed, cfg, True, False, True)
    summaries.append(summarise(res.name, res, clean, outputs[res.name], cfg))

    # Full method.
    res = run_history("history_mc_confidence", clean, observed, cfg,
                      motion_compensated=True, confidence_weighted=True, reset_on_cut=True)
    outputs[res.name] = _replay_history(clean, observed, cfg, True, True, True)
    summaries.append(summarise(res.name, res, clean, outputs[res.name], cfg))

    # Scene-cut control: same full method but no reset, to quantify cut contamination.
    res = run_history("history_mc_confidence_no_reset", clean, observed, cfg,
                      motion_compensated=True, confidence_weighted=True, reset_on_cut=False)
    outputs[res.name] = _replay_history(clean, observed, cfg, True, True, False)
    summaries.append(summarise(res.name, res, clean, outputs[res.name], cfg))

    by_name = {entry["name"]: entry for entry in summaries}
    raw = by_name["baseline_raw"]
    spatial = by_name["baseline_spatial_3x3"]
    full = by_name["history_mc_confidence"]
    no_reset = by_name["history_mc_confidence_no_reset"]
    best_history_ablation = max(
        (by_name["history_no_motion"], by_name["history_motion_no_confidence"]),
        key=lambda entry: entry["psnr_db"]["mean"],
    )

    # The decision rule uses the *fair* baseline: the better of the two no-history controls.
    # Improving only over the noisy raw frame while a 3x3 box blur does better is not an
    # improvement worth integrating; that is why the fair baseline exists.
    fair_baseline = spatial if spatial["psnr_db"]["mean"] >= raw["psnr_db"]["mean"] else raw
    fair_name = fair_baseline["name"]

    def reduction_pct(baseline: dict, candidate: dict) -> float:
        base = baseline["temporal"]["error_temporal_variance"]
        cand = candidate["temporal"]["error_temporal_variance"]
        return 100.0 * (base - cand) / base if base > 0 else 0.0

    raw_delta = full["psnr_db"]["mean"] - raw["psnr_db"]["mean"]
    raw_temporal_reduction = reduction_pct(raw, full)
    raw_post_cut_delta = (full["psnr_db"]["post_cut_mean"] or 0.0) - (
        raw["psnr_db"]["post_cut_mean"] or 0.0
    )
    fair_delta = full["psnr_db"]["mean"] - fair_baseline["psnr_db"]["mean"]
    fair_temporal_reduction = reduction_pct(fair_baseline, full)
    fair_post_cut_delta = (full["psnr_db"]["post_cut_mean"] or 0.0) - (
        fair_baseline["psnr_db"]["post_cut_mean"] or 0.0
    )

    beats_fair = (
        fair_delta >= cfg.significant_delta_psnr_db
        and fair_temporal_reduction >= cfg.significant_temporal_reduction_pct
    )

    work = work_model(cfg)
    target_4k = work["targets"]["2160p_3840x2160"]
    realtime_4k = bool(target_4k["fits_30fps_budget"])
    cost = {
        "work_model": work,
        "realtime_frame_budget_ms_30fps": cfg.realtime_frame_budget_ms_30fps,
        "measured": None,
    }
    if cfg.include_timing:
        cost["measured"] = {
            "runtime_ms_per_frame_mean": full["measured_cost"]["runtime_ms_per_frame_mean"],
            "runtime_ms_total": full["measured_cost"]["runtime_ms_total"],
            "note": "wall clock on this host; machine dependent and excluded from the"
                    " deterministic digest",
        }

    verdict = {
        "synthetic_quality": "SIGNIFICANT" if beats_fair else "FAIL",
        "fair_baseline": fair_name,
        "fair_baseline_rule": {
            "minimum_delta_psnr_db": cfg.significant_delta_psnr_db,
            "minimum_error_temporal_variance_reduction_pct":
                cfg.significant_temporal_reduction_pct,
            "note": "the fair baseline is the better of the noisy raw frame and the 3x3 spatial"
                    " control; beating only the raw frame is not enough",
        },
        "fair_delta_psnr_db": round(fair_delta, 4),
        "fair_error_temporal_variance_reduction_pct": round(fair_temporal_reduction, 4),
        "fair_post_cut_delta_psnr_db": round(fair_post_cut_delta, 4),
        "vs_raw_reference": {
            "delta_psnr_db": round(raw_delta, 4),
            "error_temporal_variance_reduction_pct": round(raw_temporal_reduction, 4),
            "post_cut_delta_psnr_db": round(raw_post_cut_delta, 4),
            "note": "reported for transparency; the fair-baseline rule is the decision rule",
        },
        "best_history_ablation": {
            "name": best_history_ablation["name"],
            "psnr_db_mean": round(best_history_ablation["psnr_db"]["mean"], 4),
            "delta_vs_fair_baseline_db": round(
                best_history_ablation["psnr_db"]["mean"] - fair_baseline["psnr_db"]["mean"], 4
            ),
        },
        "on_device_realtime_2160p": "PLAUSIBLE" if realtime_4k else "BLOCKED",
        "on_device_4k_lower_bound_ms_per_frame": target_4k["estimated_ms_per_frame_lower_bound"],
        "overall": "PASS" if (beats_fair and realtime_4k) else "FAIL/BLOCKED",
        "notes": [
            "Synthetic benchmark only: synthetic camera motion + Gaussian noise, no real codec.",
            "Quality thresholds are pre-registered in the script, including the fair-baseline"
            " rule; they were not tuned on the result.",
            "The 4K work model assumes the same search radius and block size; real 4K motion needs"
            " a larger search, so the prototype cost is a lower bound.",
            "No integration into APK/Crystal/Canary/player/APE/studio is made or implied.",
        ],
    }

    payload = {
        "tool": "crystal_temporal_history_prototype",
        "version": VERSION,
        "license": "MIT (clean-room prototype; no S-Lab code/weights)",
        "clean_room": {
            "s_lab_code_or_weights_used": False,
            "s_lab_repository_executed": False,
            "third_party_imports": ["numpy", "python-stdlib"],
            "concept_only": "temporal history + own block matching + warp + confidence + scene-cut reset",
        },
        "reproducibility": {
            "deterministic_metrics": True,
            "exclude_from_equality_check": ["measured_cost", "cost.measured"],
            "seed": cfg.seed,
            "script_sha256": script_sha256(),
            "python": platform.python_version(),
            "numpy": np.__version__,
            "config": asdict(cfg),
        },
        "sequence": {
            "frames": cfg.frames,
            "height": cfg.height,
            "width": cfg.width,
            "noise_sigma": cfg.noise_sigma,
            "scene_cut_frame": cfg.scene_cut_frame,
            "motion_gt_x": gt_dx.tolist(),
            "motion_gt_y": gt_dy.tolist(),
            "motion_note": "integer global camera translation of a textured canvas; independent"
                           " canvas after the scene cut",
        },
        "methods": summaries,
        "comparison": {
            "history_mc_confidence_vs_fair_baseline": {
                "fair_baseline": fair_name,
                "delta_psnr_db": round(fair_delta, 6),
                "error_temporal_variance_reduction_pct": round(fair_temporal_reduction, 6),
                "post_cut_delta_psnr_db": round(fair_post_cut_delta, 6),
            },
            "history_mc_confidence_vs_baseline_raw": {
                "delta_psnr_db": round(raw_delta, 6),
                "error_temporal_variance_reduction_pct": round(raw_temporal_reduction, 6),
                "post_cut_delta_psnr_db": round(raw_post_cut_delta, 6),
            },
            "history_mc_confidence_vs_history_mc_no_reset": {
                "post_cut_delta_psnr_db": round(
                    (full["psnr_db"]["post_cut_mean"] or 0.0)
                    - (no_reset["psnr_db"]["post_cut_mean"] or 0.0),
                    6,
                ),
            },
        },
        "cost": cost,
        "verdict": verdict,
    }
    payload["reproducibility"]["deterministic_digest"] = deterministic_digest(payload)

    with open(args.out, "w", encoding="utf-8") as handle:
        json.dump(payload, handle, indent=2, sort_keys=False)
        handle.write("\n")

    print(json.dumps({
        "out": args.out,
        "fair_baseline": fair_name,
        "fair_baseline_psnr_db": round(fair_baseline["psnr_db"]["mean"], 4),
        "history_mc_confidence_psnr_db": round(full["psnr_db"]["mean"], 4),
        "fair_delta_psnr_db": round(fair_delta, 4),
        "fair_error_temporal_variance_reduction_pct": round(fair_temporal_reduction, 4),
        "vs_raw_delta_psnr_db": round(raw_delta, 4),
        "post_cut_delta_psnr_db": round(fair_post_cut_delta, 4),
        "best_history_ablation": best_history_ablation["name"],
        "synthetic_quality": verdict["synthetic_quality"],
        "overall": verdict["overall"],
        "on_device_realtime_2160p": verdict["on_device_realtime_2160p"],
        "on_device_4k_lower_bound_ms_per_frame": target_4k["estimated_ms_per_frame_lower_bound"],
        "scene_resets": full["scene_resets"],
        "deterministic_digest": payload["reproducibility"]["deterministic_digest"],
    }, indent=2))
    return 0


def _replay_history(
    clean: np.ndarray,
    observed: np.ndarray,
    cfg: Config,
    motion_compensated: bool,
    confidence_weighted: bool,
    reset_on_cut: bool,
) -> np.ndarray:
    """Re-run the history variant while recording every output frame (for the metrics)."""
    frames = observed.shape[0]
    outputs = np.zeros_like(observed)
    history = observed[0].copy()
    outputs[0] = history
    for t in range(1, frames):
        current = observed[t]
        if motion_compensated:
            motion, sad = block_motion(observed[t - 1], current, cfg)
            aligned = warp_with_motion(history, motion, cfg)
            if confidence_weighted:
                conf = block_confidence(sad, cfg)
                conf_dense = np.repeat(np.repeat(conf, cfg.block_size, axis=0),
                                       cfg.block_size, axis=1)[:current.shape[0], :current.shape[1]]
                weight = cfg.blend_max * conf_dense
            else:
                weight = np.full_like(current, 0.5)
        else:
            aligned = history
            weight = np.full_like(current, 0.5)
        residual = float(np.mean(np.abs(current - aligned)))
        if reset_on_cut and residual > cfg.cut_threshold:
            history = current.copy()
        else:
            history = np.clip(weight * aligned + (1.0 - weight) * current, 0.0, 1.0)
        outputs[t] = history
    return outputs


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
