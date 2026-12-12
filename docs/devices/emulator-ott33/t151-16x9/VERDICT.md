# t151 — Home 6843 vs 16:9 contract at 1080p/1440p/2160p: PASS

Date: 2026-12-12 15:00–15:05 America/Bogota · `emulator-5568` · authorized Home APK **6843**
(2,554,078 B, SHA-256 `684335B70F85385ECB0D8B84C1C48F747F097A9C8E80334A7CCE6F239BC5D7B6`).
No provider/network/VPS; studio/Canary/APE untouched.

## Contract cited

`docs/coordination/deepseek/HOME-LAYOUT-CONTRACT-16x9.json` — **38.305 B**, SHA-256
**b45ed40e421a71bcc39ec620fd3bfc2d3e1863368cbe99b7d58d49acbdb3b6d8**, derived **only** from the
original t86 1280×720 reference (`xml_sha256 48f14791…`, `png_sha256 e51182e1…`), 38/38
MEASURED; tolerances edge 0.01 / center 0.005 / size 0.01; dynamic clock/date compared by right
edge + vertical only.

Contract self-validation (`HOME-LAYOUT-CONTRACT-16x9.validate.py`) exits **0**:
`problems: none`, `shared ids 38`, `geometry diffs 0`, `xml bounds unique: 52`
(`contract-validate.txt`).

## Verification method

The stock `verify-home-layout.py` rejects this 16:9 schema with `GEOMETRY_FAIL reason='target'`
(it expects the 1280×900 contract schema). For t151 the explicit auditable comparator
`verify_16x9.py` (in this evidence directory) implements the 16:9 contract:
- 38 expected tags vs 38 observed (missing/unexpected = none);
- normalized bounds vs `bounds_normalized`, edge/center/size tolerances;
- dynamic-text rule for clock/date;
- clipping check against each viewport.

## Per-resolution result

| target | XML | PNG | tags | comparator | issues | focus (initial/DOWN/BACK) | clipping |
|---|---|---|---:|---|---:|---|---|
| **1920×1080** | `77939BDA…A3D9` | 1920×1080 | 38 | **PASS** | 0 | live → search → live | 0 |
| **2560×1440** | `936599E5…7712` | 2560×1440 | 38 | **PASS** | 0 | live → search → live | 0 |
| **3840×2160** | `881C749C…E502` | 3840×2160 | 38 | **PASS** | 0 | live → search → live | 0 |

Comparator outputs: `verify-1080p.json`, `verify-1440p.json`, `verify-2160p.json` — each has
`status=PASS`, `expected_tags=38`, `observed_tags=38`, `missing=[]`, `unexpected=[]`,
`issue_count=0`. Focus summary: `focus-summary.json`. Captures are the t149 fresh XML/PNG set
(1080 focus recaptured with the same 6843 APK); no capture reuse from another candidate.

Clock/date text is empty in this build at every size; the contract deliberately compares only
their geometry (right edge/vertical), so this is not a geometry failure and no text/default claim
is made.

## Verdict

**PASS at 1920×1080, 2560×1440 and 3840×2160** against the derived 16:9 contract. No UNKNOWN
remains for these resolutions. This is a geometry/38-tag/focus/clipping PASS, not a visual-quality
or effect PASS.

**Tooling note:** the stock verifier's schema error is documented; the 16:9 comparator is the
explicit verifier used here and is included as evidence so the result is reproducible.

## Cleanup

Emulator restored to 1280×900@160 and shut down; no provider/network/VPS actions; `studio.scillarium`
untouched; Canary/APE untouched. No commit.
