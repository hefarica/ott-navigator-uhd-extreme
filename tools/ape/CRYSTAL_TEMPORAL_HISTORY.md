# Crystal: clean-room temporal-history prototype — measurement report

Status: **prototype measured → FAIL / BLOCKED for integration.** No improvement over a cheap
spatial baseline in the synthetic benchmark, and the cost is infeasible on the target class of
hardware. Nothing was integrated into APK/Crystal/Canary/player/APE/studio.

- Task: t134 (Crystal temporal-history clean-room prototype); independent verification: t135.
- Tree: `app/port` @ `fix/playback` (prototype files are new, under `tools/ape/`; no commit made
  and no production file touched).
- Script: `tools/ape/crystal_temporal_history_prototype.py` (MIT, clean-room).
- Metrics: `tools/ape/crystal_temporal_history_metrics.json`.
- Reproducibility digest of the current run: `fecfe6c669620c0033888a8f1552f0bec8d1affcc46fa8224d42bce1776cf9fa`
  (see §6; two independent runs produced byte-identical JSON).

## 1. Clean-room and licence statement

This prototype is **not** a port, copy or derivative of Upscale-A-Video. It does not contain or
execute S-Lab code, weights, checkpoints or models; the S-Lab repository was not run. Only the
public *concept* named in the task is re-derived from scratch:

> temporal history → own block matching → own warp → confidence-weighted blend → scene-cut reset.

Implementation facts:

- Imports: Python standard library + `numpy` only (`reproducibility.config`/`clean_room` in the
  JSON declare this; `third_party_imports: ["numpy", "python-stdlib"]`).
- No network access, no downloads, no video files, no codec/decoder, no GPU, no model payloads.
- The script is MIT (`SPDX-License-Identifier: MIT`); the algorithm is implemented in this file.
- S-Lab License 1.0 allows non-commercial use with attribution; this prototype uses neither its
  code nor its weights, so no S-Lab obligation is triggered. The owner's non-commercial decision
  is recorded in `docs/coordination/deepseek/UPSCALE-A-VIDEO-CRYSTAL-REVIEW.md`.

## 2. Benchmark (reproducible, synthetic, causal)

Synthetic sequence generated deterministically from `numpy.random.default_rng(seed)`:

| Parameter | Value |
|---|---|
| Frames / resolution | 48 frames, 96×96 px, grayscale |
| Scene | textured canvas (sinusoids + rectangles/disc), **two independent canvases** |
| Motion | integer global camera translation, `dx = round(6·sin(2πt/24))`, `dy = round(4·cos(2πt/18))` |
| Noise | additive Gaussian, σ = 0.04, clipped to [0,1] |
| Scene cut | frame 32 (independent canvas afterwards) |
| Seed | 20261212 |
| Block size / search | 8×8 px blocks, integer search radius 6 px |
| Matching | own SAD over box-blurred frames (noise suppression) |
| Warp | own nearest-neighbour dense warp from the block field |
| Confidence | `w = 0.70 · exp(−SAD_norm / 0.02)` (own SAD), clamped to [0,1] |
| Scene-cut reset | if `mean|current − aligned_history| > 0.08`, reset history to the current frame |

All methods are **causal** (frame t uses only frames ≤ t), so this is not a two-pass benchmark.
Methods compared:

1. `baseline_raw` — the noisy frame (no temporal history).
2. `baseline_spatial_3x3` — per-frame 3×3 box blur (cheap spatial control; **this became the fair
   baseline** because it is stronger than raw).
3. `history_no_motion` — recursive 0.5 blend, no motion compensation.
4. `history_motion_no_confidence` — motion-compensated history, fixed 0.5 blend.
5. `history_mc_confidence` — full method (motion + confidence + reset).
6. `history_mc_confidence_no_reset` — full method with the scene-cut reset disabled (control).

Metrics: PSNR (dB) vs clean ground truth, per frame and aggregated; temporal stability via
(a) `temporal_diff_mean` = mean |out_t − out_{t−1}| (flicker/instability), (b) the same on the
clean ground truth as reference, and (c) `error_temporal_variance` = mean over pixels of the
variance across time of (output − truth) — isolates noise flicker from intrinsic motion.

## 3. Results (seed 20261212, default config)

| Method | PSNR mean (dB) | pre-cut | post-cut | min | temporal diff | error temporal var | scene resets |
|---|---|---|---|---|---|---|---|
| `baseline_raw` | 27.9539 | 27.9373 | 27.9741 | 27.7941 | 0.06752 | 1.568e-3 | 0 |
| `baseline_spatial_3x3` | **32.1098** | 32.0956 | 32.1417 | 31.7738 | **0.04478** | **5.89e-4** | 0 |
| `history_no_motion` | 28.2683 | 28.3352 | 28.1581 | 26.0798 | 0.04909 | 1.492e-3 | 13 |
| `history_motion_no_confidence` | 32.0166 | 32.2031 | 32.1592 | 27.9833 | 0.05479 | 6.29e-4 | 1 (frame 32) |
| `history_mc_confidence` | 30.6348 | 30.7472 | 30.7460 | 27.9833 | 0.05851 | 8.53e-4 | 1 (frame 32) |
| `history_mc_confidence_no_reset` | 30.6424 | 30.7472 | 30.7496 | 27.9833 | 0.05846 | 8.51e-4 | 0 |

### 3.1 Quality verdict: FAIL (fair baseline)

- Full method vs **raw** (the weak control): **+2.6809 dB**, error-variance reduction 45.6%,
  post-cut +2.7719 dB. This is what makes the concept look attractive in isolation.
- Full method vs the **fair baseline** (`baseline_spatial_3x3`, the better no-history control):
  **−1.4751 dB** and **−44.7%** error-temporal-variance reduction (i.e. worse), post-cut
  −1.3957 dB. The trivial spatial filter beats the temporal prototype on every metric.
- Best history ablation (`history_motion_no_confidence`, 32.0166 dB) still loses to the spatial
  baseline by 0.0932 dB. The confidence weighting as calibrated costs **1.38 dB** versus the
  fixed-blend motion-compensated variant, so the confidence term is currently counterproductive.
- The decision rule was pre-registered in the script: ≥ +1.0 dB and ≥ 10% variance reduction
  **against the fair baseline**. It is not met → `synthetic_quality: FAIL`.

### 3.2 Scene cut and confidence (observed behaviour)

- The full method detected the cut at frame 32 and reset once (`scene_resets: [32]`), as intended.
- The no-reset control differs by only **−0.0035 dB** post-cut: at the cut, block-matching SAD is
  high, so confidence collapses and propagation is already suppressed. In this synthetic case
  the explicit reset is a safety net rather than the thing that prevents ghosting.
- The no-motion variant triggered **13 false resets** (motion changes the residual enough to look
  like cuts): a reset detector must be motion-aware, which is another argument for requiring a
  real motion estimator before this concept is trusted.

### 3.3 Cost: BLOCKED

Deterministic lower-bound work model (own block matching; `(2R+1)²` SAD candidates per block,
~3·bs² ops per SAD, conservative 1e9 scalar ops/s — see `cost.work_model` in the JSON):

| Size | block SADs/frame | lower-bound ms/frame | fits 30 fps? |
|---|---|---|---|
| 96×96 (benchmark) | 24,336 | 4.67 | yes |
| 1280×720 | 2,433,600 | 467.25 | no |
| 1920×1080 | 5,475,600 | 1,051.3 | no |
| 3840×2160 | 21,902,400 | **4,205.3** | **no** (≈0.24 fps upper bound) |

The same model is a **lower bound**: real 4K motion needs a larger search radius and more
per-pixel work. A wall-clock run on this host measured **7.824 ms/frame at 96×96** for the full
method (numpy, no GPU; recorded only with `--include-timing`, excluded from the deterministic
digest); scaled by pixel count that is ~7 s/frame at 4K. On the target 2 GB TV sticks there is no
GPU/compute headroom for this CPU search, and the server path would require a different
architecture and licence decision. Therefore `on_device_realtime_2160p: BLOCKED` and the overall
verdict is **FAIL/BLOCKED**.

## 4. Overall verdict

**FAIL/BLOCKED — do not integrate.** The prototype answers the question honestly:

- It can be built clean-room (reproducible, no S-Lab code/weights), and the motion-compensated
  history does remove noise versus the raw frame;
- but it does **not** beat a 3×3 spatial blur on PSNR or temporal stability in this benchmark,
  and its confidence weighting is currently worse than the fixed blend;
- and the cost is orders of magnitude above the frame budget on the target hardware.

Any future attempt must first (a) beat the fair spatial baseline, (b) tune confidence/occlusion
handling, and (c) prove a hardware path (GPU/server-first, with a licence decision). None of that
is claimed or attempted here, and nothing was integrated into APK/Crystal/Canary/player/APE/studio.

## 5. Limits (explicit)

1. **Synthetic only**: integer global camera translation, additive Gaussian noise, one hard cut,
   one seed/config; no real codec, compression artifacts, sensor noise, rolling shutter, zoom,
   rotation, occlusion, disocclusion or content classes.
2. **Favourable to block matching**: integer, global motion over a textured canvas is the easy
   case for a block matcher; real video is harder. A negative result here is therefore a strong
   signal against integration, not a proof about all possible temporal methods.
3. **PSNR + temporal variance only**: no perceptual metric (SSIM/VMAF), no subjective test.
4. **Confidence implementation is one calibration** (τ = 0.02, blend 0.7); no sweep was run to
   pick it, and it measurably hurt. A different calibration is future work, not a result.
5. **Cost model assumptions** are stated in the JSON (`cost.work_model.assumption`); the measured
   96×96 timing is machine-dependent and excluded from the reproducibility digest.
6. **No device/GPU measurement**: the 2 GB TV sticks, a GPU, or a server path were not used.
7. **No S-Lab code/weights/repo execution**: only concepts were re-derived; no claim about
   Upscale-A-Video output quality is made, and its diffusion pipeline is out of scope here.

## 6. Reproducibility

From the repo root (`app/port`):

```bash
python tools/ape/crystal_temporal_history_prototype.py
# writes tools/ape/crystal_temporal_history_metrics.json
```

- Deterministic JSON: two runs with the default arguments produced byte-identical files; the
  current `crystal_temporal_history_metrics.json` has SHA-256
  `783d6cc0b91e5439a0c0dd6a8471dccddd75ce6a12f9e7acdecc049fe25fddeb`.
  `reproducibility.deterministic_digest` is recomputed per run.
- Digest: `reproducibility.deterministic_digest` covers config, sequence, per-method metrics,
  comparisons, work model and verdict; it excludes `measured_cost` / `cost.measured`. A run with
  `--include-timing` produces the same digest as a run without it.
- `reproducibility.script_sha256` pins the exact script bytes; seed/config are in the JSON.
- Optional wall clock: `--include-timing` (machine dependent; not part of the digest).

Clean-room verification (no S-Lab code/weights in the deliverables):

```bash
grep -RniE "s[-_ ]?lab|upscale[-_ ]a[-_ ]video|\.pth|\.pt\b|checkpoint" tools/ape/
# expected: only comments/JSON flags stating that none are used (0 code/weight files)
python -c "import ast,sys; t=ast.parse(open('tools/ape/crystal_temporal_history_prototype.py').read()); print(sorted({n.names[0].name for n in ast.walk(t) if isinstance(n,ast.Import)}))"
# expected: ['argparse','hashlib','json','math','platform','sys','time','dataclasses','numpy',...]
```

## 7. Deliverables (in `tools/ape/`)

| File | What it is |
|---|---|
| `crystal_temporal_history_prototype.py` | Clean-room prototype + benchmark, MIT, numpy-only, deterministic |
| `crystal_temporal_history_metrics.json` | Full metrics: per-frame PSNR, temporal variance, resets, comparisons, cost model, verdict, digest |
| `CRYSTAL_TEMPORAL_HISTORY.md` | This report: method, results, verdict, limits, reproducibility |

No APK/Crystal/Canary/player/APE/studio file was modified; `git status` shows only the new
`tools/ape/` directory (untracked, not committed), and no build/test task was touched.
