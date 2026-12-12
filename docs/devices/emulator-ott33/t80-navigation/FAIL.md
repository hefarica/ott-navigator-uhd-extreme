# t80 — Home candidate 511F verification: FAIL (only BACK-at-Home focus)

Date: 2026-12-12 02:10–02:20 America/Bogota · `emulator-5568` (ott33, 1280x900) · authorized
511F under `DS-06-LEAD-AUTHORIZATION-511F.md`. No provider/stream; original APK and
`studio.scillarium` untouched.

## Verdict

**FAIL — one remaining defect.** Geometry is now **GEOMETRY_PASS** (38 elements, issues=[],
icons 72×72/38×38), cold focus/first DOWN work, the six accesses and rail 1–7 traverse
correctly, and BACK from Guide/Library restores focus. But **the first BACK at Home leaves
NO_FOCUS**; only a second BACK restores `uhd_home_live`. This violates the documented
“BACK en Home con foco” policy.

## Verification chain

- APK `uhd-extreme-home-t79-511F…9DCA30.apk`: **2,535,635 B**, SHA-256
  **511F7D3C3103A01CF353DB15FA82B421C220B515816666A917C431D58D9DCA30**; apksigner
  **Verifies**, v1/v2 true, 1 signer; authorized for emulator-5568 only.
- Installed on `emulator-5568`; device base.apk sha256 =
  `511f7d3c3103a01cf353db15fa82b421c220b515816666a917c431d58d9dca30`.
- Fresh Home: `uhd-home.xml` SHA-256
  **5322BE910268AF796FDD6A6E635274F4E4157B6C1E71177CE4B11C0413963E58**; `uhd-home.png`
  SHA-256 **88E9DEAFF3AF47059980ED8211BB2A70ED95756B0E6BDF584589EDACA01B070D**.
- Verifier + contract: **exit 0, GEOMETRY_PASS, element_count=38, issues=[]**.
- Build gates: `:app:testBaseDebugUnitTest` + `:app:assembleBaseRelease` exit 0; release
  apksigner exit 0 (v1/v2 true).
- No provider/stream/credentials; `studio.scillarium` untouched.

## DPAD / BACK (observed; all XML/PNG in `t80-navigation/`)

| step | observed | result |
|---|---|---|
| cold launch | `uhd_home_live` | PASS |
| first DOWN | `uhd_home_search` | PASS |
| Search RIGHT → Radio → Settings | `radio`, `settings` | PASS |
| Settings DOWN → Library | `library` | PASS |
| Library LEFT → Guide | `guide` | PASS |
| Guide UP → rail3 | `rail_slot_3` | PASS |
| rail3 LEFT (edge) | stays rail3 | PASS no-op |
| six accesses | live/guide/library/search/radio/settings all visited | PASS |
| rail 1–7 | `rail_slot_1..7` traversed; rail7 UP rail6, DOWN no-op, RIGHT live | PASS |
| Search LEFT / Settings RIGHT edges | stay search/settings | PASS |
| Radio DOWN | `guide` | PASS |
| Guide OK → BACK | Guide opens, BACK restores `uhd_home_guide` | PASS |
| Library OK → BACK | Library opens, BACK restores `uhd_home_library` | PASS |
| BACK at Home | **NO_FOCUS** after 1 s and 2 s; second BACK → `uhd_home_live` | **FAIL** |

## Finding for app-engineer

- **BACK-at-Home focus is one key event late.** After closing Library (focus library), the first
  BACK consumes the event and leaves the window focused but with no accessibility-focused node;
  a second BACK restores `uhd_home_live`. The `restoreHomeId`/`focusEpoch` request is not applied
  on the first BACK. Ensure the focus request happens for that same BACK (e.g. request after
  consuming BACK with the panel state already HOME, or request in the BACK handler synchronously
  after clearing) and verify a focused node at 1 s and 2 s.

## Required fix

New repair + new APK/hash; verify BACK at Home restores `uhd_home_live` on the **first** press
(with visible focus) while preserving geometry/DPAD/BACK-section behavior. Do not reuse 511F for
a PASS.

## Evidence

`docs/devices/emulator-ott33/t80-retry/` (Home XML/PNG, verifier outputs, manifest) and
`docs/devices/emulator-ott33/t80-navigation/` (cold, DOWN, six accesses, rail 1–7, edges,
Guide/Library OK+BACK, BACK-at-Home; `pages.csv`, `edges.csv`, `gradle.log`).
