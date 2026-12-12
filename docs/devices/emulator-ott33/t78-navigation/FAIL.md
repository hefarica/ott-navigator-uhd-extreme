# t78 — Home candidate 0755 verification: FAIL

Date: 2026-12-12 01:43–01:48 America/Bogota · `emulator-5568` (AVD ott33, 1280x900) ·
authorized 0755 under `DS-06-LEAD-AUTHORIZATION-0755.md`. No provider/stream; original APK and
`studio.scillarium` untouched.

## Verdict

**FAIL.** The candidate has **38 elements**, but:

1. `verify-home-layout.py --mode candidate` exits **1** with **GEOMETRY_FAIL** and the **same six
   icon-square issues** (main 72x64, secondary 38x36).
2. **DPAD is still inert**: cold focus is correct (`uhd_home_live`), but the first DOWN does not
   move, and LEFT/RIGHT/UP/DOWN never leave `uhd_home_live`; six accesses and rail 1–7 cannot be
   traversed.
3. BACK from Guide/Library restores focus correctly, but **BACK at Home leaves NO_FOCUS**,
   contrary to the documented maintain/restore policy.

No PASS is claimed.

## Verification chain

- Frozen `uhd-extreme-home-t77-0755B4DC…0E57.apk`: bytes **2,535,028**, SHA-256
  **0755B4DCE89E9319545277A1E724B49B1291E041C56DB9487E744A5350410E57**; apksigner
  **Verifies**, v1/v2 true, 1 signer.
- Installed only on `emulator-5568`; device base.apk `sha256sum` =
  `0755b4dce89e9319545277a1e724b49b1291e041c56db9487e744a5350410e57`.
- Fresh Home capture: `uhd-home.xml` 20,189 B, SHA-256
  **E044E19485C342721899EDF57944DDC85ABEB299F817E30170B2542CD0A49EFC**; `uhd-home.png`
  69,828 B, SHA-256 **89BC42E96D57FB484581DA1D66AAE9E6CECAB86E89CB251FE8BC726843A93806**.
- Verifier + contract: exit **1**, `element_count=38`, `issues=6`.
- Build gates: `:app:testBaseDebugUnitTest` + `:app:assembleBaseRelease` exit 0; release
  apksigner exit 0 (v1/v2 true).
- Input delivery control: `input keyevent HOME` moved to the launcher, so keyevents are
  delivered; DPAD is consumed/no-op in-app.
- No provider/panel/stream/credentials; `studio.scillarium.ottnavigator` untouched.

## Geometry (6 issues, unchanged)

| icon | bounds | size |
|---|---|---|
| live_icon | [508,366][580,430] | **72x64** |
| guide_icon | [628,366][700,430] | 72x64 |
| library_icon | [748,366][820,430] | 72x64 |
| search_icon | [557,732][595,768] | **38x36** |
| radio_icon | [645,732][683,768] | 38x36 |
| settings_icon | [733,732][771,768] | 38x36 |

Rails/actions/labels and 38-tag count pass. The t77 `requiredSize`/Canvas change did not change
the observed accessibility bounds.

## DPAD / BACK (observed)

| from | key | expected | observed | result |
|---|---|---|---|---|
| `uhd_home_live` | DOWN | `uhd_home_search` | stays live | **FAIL** |
| `uhd_home_live` | RIGHT | `uhd_home_guide` | stays live | **FAIL** |
| `uhd_home_live` | LEFT | `rail_slot_7` | stays live | **FAIL** |
| `uhd_home_live` | UP | `rail_slot_2` | stays live | **FAIL** |
| Guide open (tap) | BACK | restore `uhd_home_guide` | restored | PASS |
| Library open (tap) | BACK | restore `uhd_home_library` | restored | PASS |
| Home after library | BACK | stay in app + focus | stays in app but **NO_FOCUS** | **FAIL focus** |

Guide/Library were opened by tapping their tiles only to test BACK; their no-content hints were
shown (no streams/providers).

## Findings for app-engineer

1. **DPAD graph still not reached at runtime.** The `focusTarget()` addition did not make
   `onPreviewKeyEvent` receive/act on DPAD; focus remains live for every direction. Check the
   key-event modifier placement relative to the focused child, keycode mapping, and whether
   `focusedHomeId` is updated before `next()`.
2. **Icon semantic bounds unchanged.** `requiredSize` + Canvas did not survive into the
   accessibility node bounds (still 72x64 / 38x36). Enforce square bounds in the semantics tree
   itself and verify with UI Automator, not only source/tests.
3. **BACK at Home focus regression:** no focused node after BACK; restore `uhd_home_live` (or
   prior logical id) explicitly and verify.

## Required fix

New repair + new APK/hash; rerun verifier to `GEOMETRY_PASS`/`issues=[]` and rerun the DPAD
traversal (first DOWN, six accesses, rail 1–7, OK/BACK/restore, BACK at Home focused). Do not
reuse 0755 for a PASS.

## Evidence

`docs/devices/emulator-ott33/t78-retry/`: `uhd-home.xml/png`, verifier outputs, manifest,
wm-size/density. `docs/devices/emulator-ott33/t78-navigation/`: XML/PNG for cold, first DOWN,
directions, Guide/Library open+BACK, BACK at Home; `pages.csv`, `edges.csv`, `gradle.log`.
