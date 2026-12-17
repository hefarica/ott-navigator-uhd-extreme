# UHD acceptance harness (SPEC-INAPP-4K T11)

`uhd_acceptance.py` turns a **UhdReceipt** plus a real player/device capture into
**PASS / FAIL / N/D** using the SPEC §6bis presentation-size threshold. It never
runs a player, UI, provider or network, and it never fabricates a measurement.

## Receipt schema (all fields mandatory unless noted)

```json
{
  "presentation_path": "GL_CHAIN",          // TUNNEL | GL_CHAIN | FALLBACK_GL
  "presented_size": [1920, 1080],           // real size delivered to the compositor
  "canvas": [3840, 2160],                   // effective render canvas
  "canvas_limited": false,
  "active_region": [0, 0, 2880, 2160],      // [x,y,w,h], sharpness is measured here
  "capture": "C:/evidence/panel-1080.png",  // player/device screenshot, required
  "capture_kind": "player",                  // player | device | emulator; fixture is N/D
  "viewing_distance_m": 2.0,                // measured distance, not requested distance
  "regions": {                               // optional; worst region is also evaluated
    "text": [0, 0, 1200, 300],
    "face": [0, 300, 1200, 900],
    "grid": [0, 0, 1920, 1080]
  }
}
```

A receipt without `presented_size` is **INVALID_RECEIPT** (exit 2). A receipt with
no capture, no `active_region`, an unsupported capture kind, or no measurable
edges is **N/D** (exit 2), never PASS. A measured distance shorter than the
selected distance is **FAIL** (exit 1).

## Threshold selection (§6bis)

| presented height | required distance |
|---:|---:|
| **≥2160** | **2.5 m** |
| **≥1080** | **2.0 m** |
| <1080 | N/D (no threshold in the spec) |

1440 follows the 1080 rule. The selected `required_distance_m` is emitted in the
result. The harness does not measure distance itself; it validates the receipt's
measured `viewing_distance_m`.

## Measurements

- **Overshoot luma/chroma**: for high-contrast edges, the percent of the local
  step that exceeds the outer plateau of a 9-pixel profile; 95th percentile over
  edges. Limit **≤2.0%**. Chroma uses the worse of Cb/Cr.
- **Contour RMS**: gradient-weighted RMS of the edge transition in pixels;
  95th percentile over edges. Limit **≤0.5 px**.
- `active_region` is mandatory. Optional `regions.text/face/grid` are measured
  too, and the worst region is aggregated into the verdict (pattern/text/face
  aware without inventing boxes).
- The algorithm is deterministic and documented here; it is an engineering
  acceptance method, not a factory sharpness constant.

## CLI

```bash
python app/port/tools/acceptance/uhd_acceptance.py --receipt receipt.json
python app/port/tools/acceptance/uhd_acceptance.py --receipt receipt.json --json
```

Exit codes: **0** PASS, **1** FAIL, **2** N/D or INVALID_RECEIPT. The result is
JSON with `status`, `presented_size`, `required_distance_m`, `viewing_distance_m`,
`thresholds`, `metrics` (including per-region values) and `reasons`.

`--capture <path>` is a testing override only; it does not change the receipt's
`capture_kind`, so a fixture cannot become a player capture.

## Tests

```bash
python app/port/tools/acceptance/test_uhd_acceptance.py
```

13 tests cover threshold selection, sharp PASS at 1080/2160, luma overshoot,
blurred contour, missing capture (N/D), fixture capture kind (N/D), too-close
distance, invalid receipts, t166 pattern fixture as non-player source, CLI exit
codes and text/face/grid region aggregation.

The t166 fixtures under `tools/fixtures/spec-inapp-4k/` are pattern sources:
their frames can be used to define regions, but `capture_kind=fixture` is
explicitly N/D and can never yield PASS.

## Limits

- No player, UI, provider, VPS or network.
- No claim of visual quality, HDR rendering or device certification; PASS only
  means the supplied capture passed the documented metrics at the selected
  distance.
- The 2.0/2.5 m values are the SPEC §6bis acceptance thresholds, not measured
  panel distances; the receipt must carry the actual `viewing_distance_m`.
