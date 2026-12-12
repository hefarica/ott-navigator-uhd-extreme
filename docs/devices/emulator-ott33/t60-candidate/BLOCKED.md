# t60 — Home candidate verification: BLOCKED

Date: 2026-12-12 00:46 America/Bogota · requested device `emulator-5568` (AVD `ott33`) ·
candidate t57 APK reviewed **read-only**, **not installed**.

## Verdict

**BLOCKED.** Two independent blockers prevent the candidate capture/verification:

1. **No DS-06 authorization for hash `9674…`.** The Lead's latest instruction is explicit:
   *“t57 produjo APK 9674 … pero DS-06 sigue autorizando ECA34; NO instales 9674 ni inicies t60
   hasta que el lead confirme enmienda.”* The DS-06 amendment for 9674 is still **“esperando
   autorización DS-06”**; the existing ACK is `PREFLIGHT_BLOCKED` with `APK_HASH_MISMATCH`.
   Installing 9674 now would violate DS-06.
2. **The required verifier is absent.** `verify-home-layout.py` does not exist in the repo,
   `app/port/tools`, `app/port/scripts`, or `C:\Users\HFRC\Downloads\UhdExtreme-Coordinacion`.
   Nearest tools are `app/port/tools/rea0/ui_layout_compare.py` and
   `app/port/tools/rea0/capture_candidate.ps1`; neither is the documented
   `verify-home-layout.py --mode candidate` command. Running a substitute without
   authorization would not satisfy the contract.

No candidate XML/PNG was produced, because producing it requires installing 9674 (blocked).
No app was launched; `studio.scillarium.ottnavigator` and its data were untouched; no provider,
panel or stream was opened. ECA34 remains the installed frozen build.

## Candidate artifact facts (read-only)

- Path:
  `app/port/tools/rea0/frozen/uhd-extreme-home-icons-9674052D29DE4039E4027C221EE78F067E8B82DA55AFE1EB06461F3567469A02.apk`
- Size: **2,531,201 B** — matches the expected size.
- SHA-256: **9674052D29DE4039E4027C221EE78F067E8B82DA55AFE1EB06461F3567469A02** — exact match.
- `apksigner verify --print-certs --verbose`: **Verifies**;
  **v1 true, v2 true**, v3/v3.1/v4 false; 1 signer;
  DN `CN=OTT Navigator UHD Extreme, OU=Release, O=HFRC, L=Bogota, ST=Cundinamarca, C=CO`;
  cert SHA-256 `e1885ea23dad500fa0fc0960d7e43d16a38ab776d2eff28e390ec23bfc9d4029`;
  RSA 4096. Evidence: `candidate-evidence.txt`.

These facts satisfy the “hash/signature before install” check, but they do **not** authorize
installation under DS-06.

## What unblocks t60

1. Lead issues a written **DS-06 amendment** pinning `9674…` (2,531,201 B) for the t60 capture,
   and confirms 9674 is the authorized candidate.
2. Provide `verify-home-layout.py` at the documented path (or explicitly authorize
   `ui_layout_compare.py`/`capture_candidate.ps1` as the equivalent check with the Visual SSOT
   contract and expected 38 tags/six actions/bounds/icon ratio).
3. Then, and only then: install 9674 **only** on `emulator-5568`, launch MainActivity, capture
   fresh XML/PNG with timestamp/SHA-256, run
   `python verify-home-layout.py --mode candidate --contract <SSOT> --xml <new.xml>`, require
   exit 0 with 38 tags/no issues, and return PASS or concrete findings.

## Findings for the Lead / app-engineer

- **BLOCKER-AUTH:** candidate 9674 hash/size/signature are valid, but DS-06 still pins ECA34;
  no install is permitted until an explicit amendment names 9674.
- **BLOCKER-TOOL:** `verify-home-layout.py` is missing from the worktree/Downloads; the
  acceptance command cannot be reproduced. Restore the script or authorize a named equivalent
  before t60 is retried.
- No candidate PASS is claimed; no visual/semantic verdict is inferred from the APK alone.

## Evidence

`docs/devices/emulator-ott33/t60-candidate/candidate-evidence.txt` — hash/size,
apksigner v1/v2 output, DS-06 amendment text, verifier lookup (not found).
