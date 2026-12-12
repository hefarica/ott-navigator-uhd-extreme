# t74 — Home candidate 5CC5 verification: FAIL (GEOMETRY_FAIL, 6 issues)

Date: 2026-12-12 01:19–01:22 America/Bogota · `emulator-5568` (AVD ott33, 1280x900) ·
authorized 5CC5 under `DS-06-LEAD-AUTHORIZATION-5CC5.md`. No provider/stream; original APK and
`studio.scillarium` untouched.

## Verdict

**FAIL.** The candidate has **38 elements**, the **7 rail slots and 6 actions now pass**
accessible-name/label checks, but `verify-home-layout.py --mode candidate` exits **1** with
**GEOMETRY_FAIL** and **6 remaining issues**: all six main/secondary icons are still non-square.

## Verification chain

- APK: `app/port/tools/rea0/frozen/uhd-extreme-home-t73-5CC5767776AD18B721599C3AFFBF3E458E69F083C31012D6955875309551AB7B.apk`
  - bytes **2,534,874**; SHA-256 **5CC5767776AD18B721599C3AFFBF3E458E69F083C31012D6955875309551AB7B** (exact)
  - apksigner **Verifies; v1 true, v2 true**, 1 signer, cert `e1885ea2…c9d4029`.
- Installed only on `emulator-5568`; device base.apk `sha256sum` =
  `5cc5767776ad18b721599c3affbf3e458e69f083c31012d6955875309551ab7b` (match).
- New capture: `uhd-home.xml` **20,189 B**, SHA-256
  **70A1355883802E2C373003188EA320350C2DA2AB3C7FED898D84FE6A9615D19C**; `uhd-home.png`
  **70,271 B**, SHA-256 **5C16E5EE7ABA2DDB43B267E484A5603CC3496BC0C3510A8B05E9E410CA5B8137**; viewport 1280x900; cold launch TotalTime
  12,559 ms.
- Verifier (sha `2FD1F424…0207`) + contract (sha `E47B7C77…2625`): exit **1**,
  `element_count=38`, `issues=6`.
- Required commands: `:app:testBaseDebugUnitTest` + `:app:assembleBaseRelease` exit **0**;
  release x86_64 apksigner exit **0** (v1/v2 true).
- No provider/panel/stream/credentials; `studio.scillarium.ottnavigator` untouched.

## Remaining issues (6)

| element | measured bounds | size | issue |
|---|---|---|---|
| `live_icon` | [508,366][580,430] | **72x64** | icon is not square |
| `guide_icon` | [628,366][700,430] | 72x64 | icon is not square |
| `library_icon` | [748,366][820,430] | 72x64 | icon is not square |
| `search_icon` | [557,732][595,768] | **38x36** | icon is not square |
| `radio_icon` | [645,732][683,768] | 38x36 | icon is not square |
| `settings_icon` | [733,732][771,768] | 38x36 | icon is not square |

Rails/actions: all 7 `rail_slot_*` and 6 action nodes now pass (accessible names/labels fixed);
tiles/bounds/38-tag set are intact. The semantic icon bounds still inherit 64/36 px height instead
of 72/38 square.

## Required fix

- Make the icon semantic node square in the runtime hierarchy: enforce 72x72 for main icons and
  38x38 for secondary icons (e.g., constrain the semantics box independently of the label line
  height; the t73 source change did not change the observed accessibility bounds).
- Keep tile bounds (120x148 main, 88x78 secondary), rail bounds, 38 tags and labels unchanged.
- Rerun verifier to `GEOMETRY_PASS` + `issues=[]`; freeze a new APK/hash for the next round.
  Do not reuse 5CC5 for a PASS.

## Evidence

`docs/devices/emulator-ott33/t74-retry/`: `uhd-home.xml`, `uhd-home.png`,
`verify-candidate.json`, `verify-candidate-independent.txt` (exit 1), `manifest.json`,
`wm-size.txt`, `wm-density.txt`, `gradle-verification.log`.

