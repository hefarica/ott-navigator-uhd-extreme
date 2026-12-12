# t70 — Home candidate DC9C verification: FAIL (GEOMETRY_FAIL)

Date: 2026-12-12 01:04–01:07 America/Bogota · `emulator-5568` (AVD `ott33`, 1280x900) ·
authorized DC9C under `DS-06-LEAD-AUTHORIZATION-DC9C.md`. No provider/stream; original APK and
`studio.scillarium` untouched.

## Verdict

**FAIL.** The candidate contains the expected **38 elements** (13 icons, 6 actions, 7 rail
slots), but `verify-home-layout.py --mode candidate` exits **1** with **GEOMETRY_FAIL** and
**19 issues**. Therefore no PASS is claimed.

## Verification chain

- APK: `app/port/tools/rea0/frozen/uhd-extreme-home-nav-DC9C…DDFB1.apk`
  - bytes **2,533,976**; SHA-256 **DC9CDA28DDAA28F26808590DA08D8A28CF8546B54847382F50B29801515DDFB1** (exact)
  - apksigner: **Verifies; v1 true, v2 true**, 1 signer, cert `e1885ea2…c4029`.
- Installed only on `emulator-5568`; device `pm path` base.apk `sha256sum` =
  `dc9cda28…15ddfb1` (matches). No other APK installed.
- New capture: `uhd-home.xml` (28,772 B, SHA-256
  `4C4BCD1BB0D75E3B4FC1BF0C14BBB7096AC4EC28822A4913B2056242D023757B`), `uhd-home.png`
  (69,556 B, SHA-256 `3EF2D48E3465F2EEC5DD974BEE0F61909F0F81F8566A6B9234E4E356B6F2BE88`),
  `wm-size.txt` 1280x900, `wm-density.txt`.
- Verifier: `app/port/tools/rea0/visual-ssot/tools/verify-home-layout.py` (sha
  `2FD1F424…0207`) with contract `.../docs/HOME-LAYOUT-CONTRACT.json` (sha
  `E47B7C77…2625`) → `status=GEOMETRY_FAIL`, `element_count=38`, `issues=19`, exit **1**.
- Required build commands: `:app:testBaseDebugUnitTest` + `:app:assembleBaseRelease` through
  the locked wrapper exit **0**; release x86_64 apksigner exits **0** (v1/v2 true).
- No provider/panel/stream/credentials opened; `studio.scillarium.ottnavigator` untouched.

## Concrete findings (19 issues)

1. **7 rail actions lack an accessible name** — `uhd_home_rail_slot_1..7` have
   `content-desc=""`; their child icon only has `content-desc="icono"`. The action node itself
   must carry the accessible action label.
2. **6 actions have an accessible label mismatch** — `live`, `guide`, `library`, `search`,
   `radio`, `settings` action nodes have `content-desc=""` while their visible label is a child
   `TextView` (`Emisión en directo`, `Guía de TV`, `Biblioteca multimedia`, `Buscar`,
   `Emisoras de radio`, `Ajustes`). The action's accessible label must match the contract.
3. **6 icons are not square:**
   - main: `uhd_home_live_icon` = [508,366][580,430] → **72x64**; same for guide/library.
   - secondary: `uhd_home_search_icon` = [557,732][595,768] → **38x36**; same for radio/settings.
   - rail icons are 36x36 square and pass.
   The contract requires square icon boxes (main 72x72, secondary 38x38) while preserving the
   outer tile geometry.

## Required fixes for app-engineer

- Put the accessible name on each **action/slot** node (`contentDescription` equal to the
  contract label), not only on the icon.
- Make main icon boxes 72x72 and secondary 38x38 (same visual placement allowed), preserving
  tile bounds 120x148 / 88x78 and the 38-tag set.
- Rerun `verify-home-layout.py --mode candidate` until `status=GEOMETRY_PASS` and
  `issues=[]`, then re-freeze a new APK/hash (do not reuse DC9C) for t71/t72.

## Evidence

`docs/devices/emulator-ott33/t70-retry/`: `uhd-home.xml`, `uhd-home.png`, `verify-candidate.json`,
`verify-candidate-independent.txt` (exit 1), `manifest.json`, `wm-size.txt`, `wm-density.txt`,
`gradle-verification.log`.
