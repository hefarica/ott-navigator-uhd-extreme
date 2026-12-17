# t172 — UhdAcceptanceHarness (T11): PASS

Date: 2026-12-12 20:58–21:05 America/Bogota · local tooling only; **no player/UI/provider/VPS**.
No commit.

## Delivered

`app/port/tools/acceptance/`:
- **`uhd_acceptance.py`** — CLI + library:
  * reads a `UhdReceipt` and validates mandatory `presentation_path`, `presented_size`,
    `canvas`, `canvas_limited`, `active_region`, `capture`, `viewing_distance_m`;
  * selects the SPEC §6bis threshold by **presented height**: ≥2160 → **2.5 m**,
    ≥1080 → **2.0 m** (1440 uses 2.0; <1080 → N/D);
  * requires a real player/device/emulator capture (`capture_kind` fixture → N/D);
  * requires measured `viewing_distance_m >= required` (otherwise FAIL);
  * measures luma/Cb/Cr overshoot (edge plateau excursion, limit 2.0%) and gradient-weighted
    contour RMS (limit 0.5 px), including optional `regions.text/face/grid` worst case;
  * **never emits PASS without presented_size, capture, active_region and measured metrics**;
  * exits 0 PASS / 1 FAIL / 2 N/D|INVALID_RECEIPT.
- **`test_uhd_acceptance.py`** — 13 unit tests (thresholds, sharp PASS at 1080/2160, luma
  overshoot, blurred contour, missing capture N/D, fixture kind N/D, too-close distance,
  invalid receipts, t166 pattern fixture, CLI exit codes, text/face/grid regions).
- **`README.md`** — receipt schema, thresholds, metric definitions, CLI, limits.
- **`test-output.txt`**, `gradle-test.log`, `gradle-test-rerun.log`, `gradle-assemble.log`.

The t166 fixture is used as a **pattern source** (`tools/fixtures/spec-inapp-4k/evidence/
frame-1080p_sdr.png`); `capture_kind=fixture` is explicitly **N/D**, proving a chart cannot be
mistaken for a panel capture.

## Test/build results

| gate | result |
|---|---|
| `python tools/acceptance/test_uhd_acceptance.py` | **13/13 OK**, exit 0 |
| `:app:testBaseDebugUnitTest` (locked wrapper) | **exit 0**, forced `--rerun-tasks`: **285 tests, 0 failures/errors** |
| `:app:assembleBaseRelease` (locked wrapper) | **exit 0**, BUILD SUCCESSFUL |

The earlier geometry failures are no longer present; the forced rerun executed the full unit-test
suite and passed. t172 adds no Kotlin source and does not modify the geometry module.

## Acceptance status

- Threshold selection by presented_size: **PASS**.
- Overshoot luma/chroma + contour RMS, N/D without capture: **PASS** (13 tests).
- Rejects PASS without presented/receipt/measurement: **PASS** (invalid/N_D paths).
- No player/UI/provider: **PASS**.
- **Tests/build: PASS**.

No visual/quality/HDR claim; PASS in this harness means only that a supplied capture met the
documented metrics at the selected distance.

## Evidence

`app/port/tools/acceptance/README.md`, `uhd_acceptance.py`, `test_uhd_acceptance.py`,
`test-output.txt`, `gradle-test.log`, `gradle-test-rerun.log`, `gradle-assemble.log`; copies of
the three source/docs files in `Downloads/UhdExtreme-Coordinacion/deepseek/`.
