# t64 — Home post-repair (DC9C) verification: BLOCKED

Date: 2026-12-12 00:56 America/Bogota · `emulator-5568` (AVD `ott33`) · candidate t63
**reviewed read-only, not installed**.

## Verdict

**BLOCKED — no DS-06 authorization for the t63 hash.** The frozen candidate is valid but
DS-06 still pins ECA34. `DS-06-CANDIDATE-QUEUE.md` lists DC9C as **“congelado; espera
enmienda”** and asks explicitly: *“¿Se autoriza DC9C para t64 (foco/DPAD/BACK)?”* — no written
Lead authorization naming the SHA-256 exists. The Lead's standing instruction is: do not
install DC9C/9674 without a written amendment.

No install, no launch, no XML/PNG capture, no DPAD/OK/BACK traversal was performed. ECA34
remains installed; `studio.scillarium.ottnavigator` and its data are untouched; no provider,
panel or stream was opened.

## Candidate artifact facts (read-only)

| field | value |
|---|---|
| path | `app/port/tools/rea0/frozen/uhd-extreme-home-nav-DC9CDA28DDAA28F26808590DA08D8A28CF8546B54847382F50B29801515DDFB1.apk` |
| size | **2,533,976 B** (expected 2,533,976) |
| SHA-256 | **DC9CDA28DDAA28F26808590DA08D8A28CF8546B54847382F50B29801515DDFB1** (exact match) |
| signature | apksigner **Verifies**; **v1 true, v2 true**, 1 signer; DN `CN=OTT Navigator UHD Extreme, OU=Release, O=HFRC, L=Bogota, ST=Cundinamarca, C=CO`; cert SHA-256 `e1885ea2…d4029` |

Evidence: `candidate-evidence.txt` (also includes the DS-06 candidate queue).

## Unblock

1. Lead issues a written **DS-06 amendment** naming **DC9C** (2,533,976 B,
   `DC9CDA28…15DDFB1`) for t64.
2. Then, only on `emulator-5568`: install DC9C, cold launch, verify initial focus and first
   DOWN movement; traverse six accesses + rail 1–7 with LEFT/RIGHT/UP/DOWN, OK, BACK; capture
   fresh XML/PNG with timestamp/SHA-256; verify BACK from Guide/Library restores focus and
   BACK at Home matches `BACK_AT_HOME_EXITS=false`; compare with `tools/rea0/HOME-NAV-FIX.md`.
3. Return PASS only with captured evidence; otherwise concrete findings.

## Findings

- **BLOCKER-AUTH:** DC9C is frozen and signed but DS-06 has not authorized its hash; no runtime
  verification is permitted. No candidate PASS is claimed.
- No XML/PNG/DPAD evidence exists for t64; t59 ECA34 files are not reused.

## Evidence

`docs/devices/emulator-ott33/t64-candidate/candidate-evidence.txt`.
