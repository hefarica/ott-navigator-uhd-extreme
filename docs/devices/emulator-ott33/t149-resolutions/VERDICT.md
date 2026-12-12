# t149 — Home geometry at 1080p/1440p/2160p: evidence and UNKNOWN verdicts

Date: 2026-12-12 14:45–14:55 America/Bogota · `emulator-5568` (AVD `ott33`, SDK 33, density 160)
plus a Xiaomi 4K cross-check attempt. **No geometry PASS at the 16:9 sizes: the contract has no
16:9 reference (`BLOCKED_NEEDS_NEW_REFERENCE`).** No provider/network/VPS; studio/Canary/APE
untouched.

## Authorized artifact

`app/port/tools/rea0/frozen/uhd-extreme-home-t132-6843…D7B6.apk` — **2,554,078 B**, SHA-256
**684335B70F85385ECB0D8B84C1C48F747F097A9C8E80334A7CCE6F239BC5D7B6**, v1/v2 true, 1 signer
(`CN=OTT Navigator UHD Extreme…`). Authorization `DS-06-LEAD-AUTHORIZATION-6843.md` (t133,
emulator-5568). Installed only on the emulator; on-device base.apk hash matched.

## Per-resolution evidence (emulator-5568)

All captures are fresh XML/PNG; every one has **38 `uhd_home_*` tags**, no out-of-viewport nodes,
`HomeFocus` initial `uhd_home_live`, DOWN → `uhd_home_search`, BACK → `uhd_home_live`.

| target | PNG | tags | clock/date nodes (bounds) | OOB | focus DOWN/BACK | verifier |
|---|---:|---:|---|---:|---|---|
| **1920×1080** | 1920×1080 | 38 | clock `[1779,48][1854,86]`; date `[1603,86][1854,134]` | 0 | live → search → live | **BLOCKED**, exit 2, “different aspect ratio: new runtime reference needed” → **UNKNOWN** |
| **2560×1440** | 2560×1440 | 38 | clock `[2372,64][2472,114]`; date `[2138,114][2472,178]` | 0 | live → search → live | **BLOCKED**, exit 2, same reason → **UNKNOWN** |
| **3840×2160** | 3840×2160 | 38 | clock `[3558,96][3708,171]`; date `[3207,171][3708,267]` | 0 | live → search → live | **BLOCKED**, exit 2, same reason → **UNKNOWN** |

`clock`/`date` text is empty in this build at **all** sizes, including the 1280×900 baseline; the
contract compares their geometry/bounds, not the changing time text. This is reported as observed,
not as a text/default claim.

### Baseline (contract reference, not a 16:9 PASS)

At **1280×900@160** the same APK is `GEOMETRY_PASS`, `element_count=38`, `issues=[]`
(`verify-1280x900.txt`, exit 0), confirming the verifier and 38-tag/Home contract are healthy in
the only aspect the contract covers. `home-1280x900` captures are included as the reference check.

## Xiaomi 4K cross-check

A 1920×1080 Home capture was obtained on MiTV-AFMU1, but `wm size 2560x1440` and
`wm size 3840x2160` were **ignored** by the TV (override stayed 1920×1080; all three PNGs are
1920×1080). Therefore **Xiaomi 1440p/2160p are NOT captured**; those Xiaomi files are not used as
valid evidence. Emulator captures are authoritative for the three requested resolutions.

## Verdict

| resolution | geometry verdict |
|---|---|
| 1920×1080 | **UNKNOWN / BLOCKED_NEEDS_NEW_REFERENCE** — no PASS |
| 2560×1440 | **UNKNOWN / BLOCKED_NEEDS_NEW_REFERENCE** — no PASS |
| 3840×2160 | **UNKNOWN / BLOCKED_NEEDS_NEW_REFERENCE** — no PASS |
| 1280×900 baseline | GEOMETRY_PASS (contract reference only) |

The capture proves 38 tags, focus/DPAD/BACK and no out-of-bounds/clipping at all three 16:9 sizes,
but **geometry cannot be declared PASS without a 16:9 reference**. No visual-quality claim.

## Evidence

`docs/devices/emulator-ott33/t149-resolutions/`:
- `home-1920x1080.xml` `77939BDA…A3D9`, `.png` `CEAC0E9C…0600`
- `home-2560x1440.xml` `936599E5…7712`, `.png` `7002A04C…F21D`
- `home-3840x2160.xml` `881C749C…E502`, `.png` `5CE48470…0C86`
- `home-1280x900.xml` `3A7F7C6D…0FB7`, `.png` `848CC711…DFEC`
- `verify-1080p/1440p/2160p.txt` (BLOCKED, exit 2), `verify-1280x900.txt` (PASS, exit 0),
  `focus-*.xml`, `display-*.txt`, `install.txt`, `restore.txt`.

No provider/network/VPS; `studio.scillarium` untouched; Canary/APE untouched; emulator restored
to 1280×900@160 and shut down; Xiaomi restored to 1920×1080@320. No commit.
