# t33 final integration — static acceptance (attempt 2; original red record retained)

> **FINAL ADDENDUM — 2026-12-10T12:46-05:00: NOW ACCEPTED (static/build), 0 device/real PASS.**
> t41 fixed the test-only blocker (skip `app/src/test|androidTest`, match only
> `com.conviva.` type references). One locked 18-task full matrix exit **0**
> (`t33-final-matrix-20261210T124456.log`); `:qoe:conviva:testDebugUnitTest` and
> `:qoe:conviva:testReleaseUnitTest` are both **30/0**. No-GMS audit exit 0; size gate PASS
> (3 release splits at 2,067,468 B = 1.97 MiB); SelfCheck printed `SELFCHECK PASS (60)`.
> FINAL hashes: base debug 12,226,789 B `C840DAEC…F52111`; full debug 16,342,291 B
> `5119DA04…CA73692`; base release 2,067,468 B `17602121…B65E`. All device/real rows remain
> BLOCKED. The original NOT ACCEPTED record below is kept as history; the signed final matrix is
> in `ACCEPTANCE.md` §0.

Generated 2026-12-10 ~12:40 America/Bogota from
`C:\Users\HFRC\Documents\Craft Anything\ott-navigator-1-6-9-4-1`.

**Verdict: NOT ACCEPTED.** The full final matrix has **one failing static test suite**:
`:qoe:conviva:testDebugUnitTest` and `:qoe:conviva:testReleaseUnitTest` each run 30 tests and
**1 failure** — `ConvivaIsolationTest > the app has no Conviva type and wires the module only in
the full flavor`, `AssertionError: app sources reference Conviva: [QoeAppIsolationTest.kt]`
(`ConvivaIsolationTest.kt:92`). Everything else in the matrix passes; all device and real-fixture
rows remain BLOCKED. The tree was quiet; the failure is repeatable (debug forced rerun and
release both fail).

## 1. Full matrix

Requested command (all 15 tasks) through the serialized wrapper:

```
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":core:mechanics:test :core:compat:test :core:modules:test :qoe:api:test :qoe:otel:test :qoe:conviva:test :module:shaders:test :module:ll:test :module:vvc:test :module:lua:test :player:mpv:assembleDebug :app:assembleBaseDebug :app:assembleBaseRelease :app:assembleFullDebug :app:testBaseDebugUnitTest"
```

- exit **1** at `:qoe:conviva:testReleaseUnitTest` (`30 tests completed, 1 failed`)
- log: `docs/devices/evidence/logs/t33-full-matrix-20261210T071907.log`

Because one task failed, the remaining tasks were run separately (excluding only
`:qoe:conviva:test`), exit **0**:

```
... :core:mechanics:test :core:compat:test :core:player:test :core:modules:test
:core:net:testDebugUnitTest :qoe:api:test :qoe:otel:testDebugUnitTest
:module:shaders:testDebugUnitTest :module:ll:testDebugUnitTest :module:vvc:testDebugUnitTest
:module:lua:testDebugUnitTest :player:mpv:assembleDebug :app:assembleBaseDebug
:app:assembleBaseRelease :app:assembleFullDebug :app:testBaseDebugUnitTest :app:testFullDebugUnitTest
```

- exit 0, BUILD SUCCESSFUL, log `docs/devices/evidence/logs/t33-remaining-matrix-20261210T072331.log`

The failing module rerun alone (forced):

```
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":qoe:conviva:testDebugUnitTest" -ExtraArguments "--console=plain --rerun-tasks"
```

- exit 1, `30 tests completed, 1 failed`, log
  `docs/devices/evidence/logs/t33-conviva-debug-20261210T073141.log`

Test totals from XML (all green unless stated):

| suite | tests | failures | errors | skipped |
|---|---|---|---|---|
| core:mechanics | 203 | 0 | 0 | 26 (designed) |
| core:compat | 75 | 0 | 0 | 0 |
| core:player | 19 | 0 | 0 | 0 |
| core:modules | 32 | 0 | 0 | 0 |
| core:net | 44 | 0 | 0 | 0 |
| qoe:api | 34 | 0 | 0 | 0 |
| qoe:otel | 33 | 0 | 0 | 0 |
| **qoe:conviva** | **30** | **1** | 0 | 0 |
| module:shaders | 43 | 0 | 0 | 0 |
| module:ll | 33 | 0 | 0 | 0 |
| module:vvc | 18 | 0 | 0 | 0 |
| module:lua | 38 | 0 | 0 | 0 |
| app base | 53 | 0 | 0 | 0 |
| app full | 53 | 0 | 0 | 0 |

## 2. Exact defect and required fix

`ConvivaIsolationTest.kt:82-92` walks **all** files under `app/` (only `build/.gradle/.kotlin`
directories are skipped) and fails if any `.kt`/`.java` contains `conviva`
(case-insensitive). Since t23 added the app test
`app/src/test/.../qoe/QoeAppIsolationTest.kt`, which itself contains the word "Conviva" in its
test name/doc/assertion, the guard now flags its own companion test. This is a **test-scanner
defect**, not a production Conviva leak: the app's production sources contain no
`com.conviva.` type reference (the only production hits outside `:qoe:conviva` are the
`ModuleId.QOE_CONVIVA` registry enum and a "no Conviva" comment in `core:modules`, both
module-identity/no-SDK references).

Required fix (source, owner of t23/t29 — not this docs-only task): exclude
`app/src/test` (and `app/src/androidTest`) from the `appDir.walkTopDown()` scan, or only treat a
`com.conviva.` package reference as a violation. Then rerun:

```
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":qoe:conviva:test"
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks "-Tasks ... full matrix ..."
```

## 3. Static gates that passed

- **APK sizes / 45 MiB gate** — `app/port/tools/check_apk_size.ps1 -SkipBuild`: 3 base-release
  APKs at 2,067,468 B (1.97 MiB) each, PASS (log
  `docs/devices/evidence/logs/t33-apk-size-20261210T123723.log`).
- **APKs (current tree)**:
  - base debug (all 3 ABI splits): 12,226,789 B, sha256
    `C840DAEC44FB4FC2F1ED5566BC9C7ED2732067EE78DE8CBD405ED4E7B8F52111`
  - full debug (all 3): 16,342,291 B, sha256
    `5119DA042CC1F950BB7673C8C427E957DCF07D5AFC057D17B651BD862CA73692`
  - base release (all 3): 2,067,468 B, sha256
    `176021215AD75CD1963A6F0E85DB20404A2CC7B4869E59F94010E4F88246B65E`
  - aapt2 from t39: package, minSdk 21, targetSdk 36, debuggable, LAUNCHER +
    LEANBACK_LAUNCHER, 320x180 banner.
- **No-GMS audit** — `audit_no_gms.ps1` exit 0: dependency graph PASS, 13 dex entries per APK
  PASS, 183 source files PASS with the single allowlisted detection literal
  (`AndroidCapabilityProbe.kt:463`); evidence in `t33-final-evidence-*.txt` and
  `t12-audit-no-gms-20261210T052315.log`.
- **SelfCheck** — the documented §6 command prints **`SELFCHECK PASS (60)`**; the printed count
  includes 50 `check()` sites plus section lines. Earlier "50" was the `check()` count, not the
  printed total; this run is authoritative.
- **No NDK/AAR in base** — `app/build.gradle.kts` documents "NO NDK / externalNativeBuild";
  base flavor wiring has no `.aar`/NDK block; base release APKs contain no native libs.
- **No committed secrets** — no tracked `keystore.properties`, `*.jks`, `*.keystore`; Conviva key
  comes from gitignored properties; AAR from gitignored `libs/`.
- **Model/tunnel/6K rules** — same audited code as t12/t39: model ids only in
  `QuirkPolicy` matchers gated by `gmsPresent`/`thermal.statusSupported`; `tunnel_default_enabled`
  and `fallback_tunneled_playback` false; `sixKAllowed` requires 4 GB class + 4096 MB + 6K
  decoder. Tests green.

## 4. Blocked workstreams (never PASS)

| row | verdict | evidence / resume |
|---|---|---|
| t8 Xiaomi device acceptance | **BLOCKED** | [summary](devices/xiaomi-mitv-4k/summary.md); ICMP 4/4 but ADB 5555 timeout, TCP 5555/43201 timeout, preflight `props:null` (04:25:40). Resume: wireless/network debugging on stick. |
| t9 Fire TV device acceptance | **BLOCKED** | [summary](devices/firetv-aftka/summary.md); not on LAN, 5555 NONE, no AFT identity (04:37:13). Resume: Developer options → ADB debugging. |
| t10 generic device acceptance | **BLOCKED** | [summary](devices/generic-android/summary.md); no USB phone, no AVD/system image, disk 4.61 GB (04:32:20). Resume: USB phone or free ~12 GB + API-34 AVD. |
| t21 libmpv engine | **UNAVAILABLE** | [NATIVE_ENGINE.md](NATIVE_ENGINE.md): no `libmpv.so`, nothing shipped; resume recipe with GL-enabled libplacebo. |
| t27 software VVC | **BLOCKED** | [VVC.md](VVC.md): software rung needs mpv/FFmpeg native VVC; `nativeSoftwarePathPresent=false`, reports UNAVAILABLE. |
| t28 real host (Lua/mpv) | **BLOCKED** | same reason: Lua embedded in mpv, no host engine. |
| t30 real-panel equivalence | **BLOCKED** | [PHP.md](PHP.md): `capture_fixtures.php` needs `OTT_XTREAM_*` env + real panel; `run_equivalence.php` exits 3 without a capture. |
| t29 real Conviva SDK | **BLOCKED** | [CONVIVA.md](CONVIVA.md): proprietary sensor AAR in `qoe/conviva/libs/` + `CONVIVA_CUSTOMER_KEY`; module static suite additionally has the isolation-test defect above. |

## 5. Docs cross-check

All required docs exist: `DEVICE_QUIRKS.md`, `MODULES.md`, `QOE_EVENTS.md`, `VVC.md`, `LUA.md`,
`LL_PROFILES.md`, `CONVIVA.md`, `PHP.md`, `INGESTION.md`, `NATIVE_ENGINE.md`, `REA_*.md`,
`REA_DECISION.md`, `devices/README.md`. Quirks/modules/licence rows carry test ids or explicit
BLOCKED reasons. Known static limitation remains the ML-upscaling description/policy divergence
documented in `COMPATIBILITY.md`; no other contradiction found except the Conviva
test-vs-test conflict above (which is a code/test defect, not a docs contradiction).

## 6. Commands for the repair round

```
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":qoe:conviva:test"
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks "-Tasks ... all 15 tasks ..."
pwsh -NoProfile -File app/port/scripts/audit_no_gms.ps1
pwsh -NoProfile -File app/port/tools/check_apk_size.ps1 -SkipBuild
```

No source file was edited by t33; this report and a status note in `ACCEPTANCE.md` are the only
changes. The final ACCEPTANCE matrix cannot be signed PASS until `:qoe:conviva:test` is green.
