# t154 — Home clock/date auto-fit verification: PASS

Date: 2026-12-12 15:22–15:30 America/Bogota · `emulator-5568` · authorized Home APK **91AD**
(2,566,985 B, SHA-256 `91ADD8736D0AA22285CD7241F6700E701356B8CE74182DCA4635F865F81F413C`,
v1/v2, Android release signer). No provider/network/VPS; studio/Canary/APE untouched.

## Result

**PASS** for all requested resolutions: clock shows full **HH:mm**, date shows the full
**weekday, day month** (e.g. `sábado, 12 diciembre`) in the rendered PNG; 38 tags, HomeFocus /
DOWN / BACK and geometry remain intact; 720/900 are unchanged versus the previous 6843 baseline.

## Captures

| viewport | PNG | clock/date visual | tags | OOB | geometry check |
|---|---:|---|---:|---:|---|
| 1280×720 | 1280×720 | `15:23` / `sábado, 12 diciembre` | 38 | 0 | 16:9 contract **PASS** (`verify-720p.json`) |
| 1280×900 | 1280×900 | `15:24` / `sábado, 12 diciembre` | 38 | 0 | stock `GEOMETRY_PASS`, issues=[] (`verify-900p.json`) |
| 1920×1080 | 1920×1080 | `15:24` / `sábado, 12 diciembre` | 38 | 0 | 16:9 contract **PASS** (`verify-1080p.json`) |
| 2560×1440 | 2560×1440 | `15:24` / `sábado, 12 diciembre` | 38 | 0 | 16:9 contract **PASS** (`verify-1440p.json`) |
| 3840×2160 | 3840×2160 | `15:25` / `sábado, 12 diciembre` | 38 | 0 | 16:9 contract **PASS** (`verify-2160p.json`) |

- **Clock/date accessibility text is empty** in the uiautomator XML at every size (Compose text
  is drawn, not exposed as node text); verification used the actual **PNG** rendered output. The
  clock/date boxes are unchanged: 720 `[1186,32][1236,57]` / `[1069,57][1236,89]`, 900
  `[1164,32][1236,70]` / `[1049,70][1236,102]`, and the 16:9 boxes scale per contract.
- **720/900 no regression:** 1280×900 XML is byte-identical to the previous 6843 baseline
  (`3A7F7C6D…0FB7`) and the stock verifier passes with issues=[]. 1280×720 passes the derived
  16:9 contract.
- **1080/1440/2160:** 16:9 comparator returns PASS, 38/38 tags, `missing=[]`,
  `unexpected=[]`, `issue_count=0`, no clipping.
- **HomeFocus/DPAD/BACK:** at every resolution initial `uhd_home_live`, DOWN
  `uhd_home_search`, BACK `uhd_home_live`.
- **Tests/build:** `:app:testBaseDebugUnitTest` exit 0; `:app:assembleBaseRelease` exit 0.

This is a geometry/clock-fit PASS; no glyph-quality, visual-quality or effect claim.

## Evidence

`docs/devices/emulator-ott33/t154-clock/`:
- `home-1280x720.xml/png` (`48FD5F7B…FCDC` / `0AC66135…D38D9E`)
- `home-1280x900.xml/png` (`3A7F7C6D…0FB7` / `B59F6528…C60D`)
- `home-1920x1080.xml/png` (`EC370630…8181` / `170DD684…AF6D`)
- `home-2560x1440.xml/png` (`ECA2DE0E…353A` / `0E88FD34…D5B5`)
- `home-3840x2160.xml/png` (`92985E45…8FF2` / `7F7C436C…260C`)
- `focus-down-*`, `focus-back-*`, `verify-*.json`, `gradle.txt`, `capture-*.txt`.

Emulator restored to 1280×900@160 and shut down; no commit.
