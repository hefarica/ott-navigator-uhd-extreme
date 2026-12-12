# t64 — Home focus / DPAD / BACK on 5CC5: FAIL

Date: 2026-12-12 01:25–01:30 America/Bogota · `emulator-5568` (AVD ott33, 1280x900) ·
authorized candidate 5CC5 under `DS-06-LEAD-AUTHORIZATION-5CC5.md`. Navigation evidence only;
**not a visual PASS** (t74 still fails 6 icon-square issues).

## Verdict

**FAIL.** Cold launch focus is deterministic (`uhd_home_live`, 3/3), and BACK from Guide/Library
restores focus correctly, but **all DPAD directions are no-ops from the initial focus**: the
first DOWN does not move, and LEFT/RIGHT/UP/DOWN never leave `uhd_home_live`. The six accesses
and rail 1–7 therefore cannot be traversed with DPAD.

## Verification chain

- Frozen APK `uhd-extreme-home-t73-5CC576…AB7B.apk`: bytes **2,534,874**, SHA-256
  **5CC5767776AD18B721599C3AFFBF3E458E69F083C31012D6955875309551AB7B**; apksigner
  **Verifies**, v1/v2 true, 1 signer.
- Installed only on `emulator-5568`; device base.apk `sha256sum` =
  `5cc5767776ad18b721599c3affbf3e458e69f083c31012d6955875309551ab7b`.
- Cold launch: `am start -W` Status ok/COLD; after 5 s the focused node is
  `uhd_home_live` (`content-desc=Emisión en directo`), repeated 3/3.
- Input delivery control: `input keyevent HOME` moved the system to the launcher, so keyevents
  are delivered; DPAD keys are consumed by the app without focus movement.
- No provider/panel/stream/credentials; `studio.scillarium.ottnavigator` data untouched.

## Edge results (observed)

| from | key | expected (policy HOME-NAV-FIX) | observed | focus after | result |
|---|---|---|---|---|---|
| `uhd_home_live` | DOWN | `uhd_home_search` | no movement | `uhd_home_live` | **FAIL** |
| `uhd_home_live` | RIGHT | `uhd_home_guide` | no movement | `uhd_home_live` | **FAIL** |
| `uhd_home_live` | LEFT | `rail_slot_7` | no movement | `uhd_home_live` | **FAIL** |
| `uhd_home_live` | UP | `rail_slot_2` | no movement | `uhd_home_live` | **FAIL** |
| `uhd_home_guide` | BACK | restore `uhd_home_guide` | Guide closed, focus restored | `uhd_home_guide` | **PASS** |
| `uhd_home_library` | BACK | restore `uhd_home_library` | Library closed, focus restored | `uhd_home_library` | **PASS** |
| Home (after library) | BACK | stay in app; maintain/restore focus | stayed in app, focus became `uhd_home_live` | `uhd_home_live` | **PASS no-exit / focus reset** |

Because DPAD cannot move, the six-access/rail-1–7 traversal required by acceptance could not be
executed; Guide/Library were opened by tapping their tiles only to test BACK restoration, and
their screens showed the no-content hints (no streams/providers). No PASS is claimed.

## Findings for app-engineer

1. **BLOCKER — DPAD graph inert:** after the correct initial focus, `KEYCODE_DPAD_DOWN` (and
   LEFT/RIGHT/UP) produces no focus change. Keys are delivered (HOME works) and the app appears
   to consume them, so the explicit graph (`HomeFocusPolicy` + `onPreviewKeyEvent`) is not
   moving focus at runtime. Check that the key handler is attached to the focused node/root,
   that `currentFocus` state is updated by `onFocusChanged`, and that keycodes map to the policy
   table.
2. Cold focus (live), BACK from Guide/Library (restore), and BACK-at-Home no-exit are correct.
3. The 6 icon-square geometry issues from t74 are independent and still open.

## Required fix

Repair the DPAD handler so the documented graph moves focus; rerun this traversal with a new
APK/hash (do not reuse 5CC5 for PASS). Keep initial focus, BACK restore and BACK-at-Home
behavior. t74 icon-square repair must also land before any visual/geometry PASS.

## Evidence

`docs/devices/emulator-ott33/t64-navigation/`: XML/PNG for cold launch, first DOWN, four
directions, Guide/Library open+BACK, BACK at Home and two cold repeats; `pages.csv` (step,
observed focus, result, XML+PNG SHA-256), `edges.csv` (from/key/expected/observed).
