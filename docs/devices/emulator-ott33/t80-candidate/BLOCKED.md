# t80 — Home candidate 511F verification: BLOCKED (no DS-06 authorization)

Date: 2026-12-12 02:11 America/Bogota · `emulator-5568` (AVD ott33) · candidate 511F reviewed
**read-only, not installed**.

## Verdict

**BLOCKED.** The t79 candidate is present and signed, but **no written DS-06 authorization names
its SHA-256**. `DS-06-LEAD-AUTHORIZATION-511F.md` does not exist; only the DC9C, 5CC5 and 0755
authorizations are present. t79's own output says: *“PENDING t80: authorize 511F…”*. Installing
without that authorization would violate DS-06.

No install, no launch, no XML/PNG, no DPAD/BACK test was performed. The emulator retains the
authorized 0755 from t78; `studio.scillarium.ottnavigator` and its data are untouched; no
provider/panel/stream was opened.

## Candidate facts (read-only)

| field | value |
|---|---|
| path | `app/port/tools/rea0/frozen/uhd-extreme-home-t79-511F7D3C3103A01CF353DB15FA82B421C220B515816666A917C431D58D9DCA30.apk` |
| size | **2,535,635 B** (matches t79) |
| SHA-256 | **511F7D3C3103A01CF353DB15FA82B421C220B515816666A917C431D58D9DCA30** |
| signature | apksigner **Verifies**; v1 true, v2 true; 1 signer; cert `e1885ea2…c9d4029` |

Evidence: `candidate-evidence.txt`.

## Unblock

1. Lead issues a written **DS-06 amendment/authorization naming 511F** (2,535,635 B,
   `511F7D3C…9DCA30`) for t80.
2. Then, only on `emulator-5568`: install 511F, cold launch + first DOWN, six accesses/rail 1–7,
   OK/BACK restore, fresh XML/PNG + SHA-256, verifier local contract → require
   `GEOMETRY_PASS`, `element_count=38`, `issues=[]`, icons 72×72/38×38.
3. Return PASS only with exit 0 and evidence; otherwise concrete findings.

## Evidence

`docs/devices/emulator-ott33/t80-candidate/candidate-evidence.txt` — hash/size, apksigner
output, authorization inventory (511F absent).
