# ACCEPTANCE — final integration acceptance (t33 attempt 2)

> **G2-bis / G4 addendum (2026-12-10T14:51-05:00).** The Lead accepted the online
> `MiTV-AFMU1` (Xiaomi, Android 14/API 34, AMLS905X5M, armeabi-v7a, 2 GB) as the **real
> corrected Xiaomi target**; the brief's API30/S905Y4 row is historical. Measured on it:
> G2 cold start **FAIL** (5 runs 4162/3760/4003/3840/3828 ms, 0/5 < 2.5 s), TS first
> `PLAYING` at ~21.5 s with `video/avc`, RSS 98–112 MB, dropped 0, no crash/ANR; the 10-min
> baseline/HLS/zap are **INDETERMINADOS** because the device's ADB went offline
> (`ping` OK, 5555/43201 timeout, `adb devices` offline). No 2 h/30 min/2 h-HLS PASS is
> claimed. See [G4_DEVICE_BASELINE.md](G4_DEVICE_BASELINE.md) and
> [G2_STARTUP.md](G2_STARTUP.md). The final t33 static verdict below is unchanged; its
> device/real rows remain BLOCKED except for this explicitly partial G2/G4 evidence.

> **FINAL: STATIC/BUILD GATES PASS; every device, real-panel and real-SDK criterion is
> BLOCKED. 0 device/real PASS.** Signed 2026-12-10T12:46-05:00 after t41 fixed the Conviva
> isolation test (test-only change: skip `app/src/test|androidTest` and match only
> `com.conviva.` type references). The full locked matrix, no-GMS audit, size gate and
> SelfCheck are green; see the final matrix below and
> [VERIFICATION_T33.md](VERIFICATION_T33.md). The t12 interim matrix is kept further down for
> history and must not be read as the final verdict.

> **Nota G1 (posterior, t43):** este documento es la matriz de `c201102`. El build limpio de G1
> (`fix/playback` en `3e1e17b`) reconstruyó `assembleBaseDebug`/`assembleFullDebug` y el release
> base: base debug **11.883.928 B** `1C2AF10E…`, full debug **11.893.303 B** `C8BE73C0…`, release
> base **2.067.468 B** `9CFD645B…` (unsigned). Los hashes de §0.2 son históricos y **no deben
> reutilizarse como lock**; el lock vigente está en el append t43 de [BUILD.md](BUILD.md) y en
> [STATE.md](STATE.md) §3. La matriz de tests de §0.1 se midió sobre el mismo código fuente: el
> diff `c201102..HEAD` no contiene ficheros de producción. Los criterios de dispositivo siguen
> **BLOCKED** (0 PASS).

> **G3-retry addendum (2026-12-11T00:43-05:00 / 05:43Z, t51).** Reintento host post-cooldown,
> 4 peticiones HTTP seriales + 1 TCP: login **200** `auth=1`, `max_connections` String `"1"`,
> formatos `m3u8/ts/rtmp`; **737** categorías; **26 525** canales → **HOST HTTP = PASS**.
> HTTPS :25463 sigue cerrado (TCP `CONNECT_FAILED` ~6,0 s) → **HTTPS = INDETERMINADA**.
> Una petición de credenciales inválidas devolvió HTTP **513** `application/json` con cuerpo 0 B,
> **no** `{"user_info":{"auth":0}}` (desviación del proveedor/CDN; sin 401/500).
> **APP login y persistencia de sesión tras reinicio = INDETERMINADAS** (dispositivo pendiente).
> No se commitean credenciales. Evidencia: [G3_LOGIN_HOST.md](G3_LOGIN_HOST.md) apéndice
> 2026-12-11. El veredicto final de esta matriz no cambia: **0 device/real PASS**.

Generated 2026-12-10 ~05:40 America/Bogota from the workspace tree
`C:\Users\HFRC\Documents\Craft Anything\ott-navigator-1-6-9-4-1`.

## 0. Final signed matrix (t33 attempt 2)

Command (serialized wrapper, final tree, one pass):

```
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":core:mechanics:test :core:compat:test :core:player:test :core:modules:test :core:net:testDebugUnitTest :qoe:api:test :qoe:otel:testDebugUnitTest :qoe:conviva:testDebugUnitTest :qoe:conviva:testReleaseUnitTest :module:shaders:testDebugUnitTest :module:ll:testDebugUnitTest :module:vvc:testDebugUnitTest :module:lua:testDebugUnitTest :app:assembleBaseDebug :app:assembleFullDebug :app:testBaseDebugUnitTest :app:testFullDebugUnitTest :app:assembleBaseRelease" -ExtraArguments "--console=plain"
```

- exit **0**, `BUILD SUCCESSFUL in 19s`, `GRADLE-LOCK released; exit=0`
- log: `docs/devices/evidence/logs/t33-final-matrix-20261210T124456.log`
- evidence: `docs/devices/evidence/logs/t33-attempt2-evidence-20261210T124526.txt`

### 0.1 Test suites (final)

| suite | tests | failures | errors | skipped |
|---|---|---|---|---|
| core:mechanics | 203 | 0 | 0 | 26 (designed) |
| core:compat | 75 | 0 | 0 | 0 |
| core:player | 19 | 0 | 0 | 0 |
| core:modules | 32 | 0 | 0 | 0 |
| core:net | 44 | 0 | 0 | 0 |
| qoe:api | 34 | 0 | 0 | 0 |
| qoe:otel | 33 | 0 | 0 | 0 |
| qoe:conviva debug | **30** | **0** | 0 | 0 |
| qoe:conviva release | **30** | **0** | 0 | 0 |
| module:shaders | 43 | 0 | 0 | 0 |
| module:ll | 33 | 0 | 0 | 0 |
| module:vvc | 18 | 0 | 0 | 0 |
| module:lua | 38 | 0 | 0 | 0 |
| app base / full | 53 / 53 | 0 / 0 | 0 / 0 | 0 / 0 |

### 0.2 APK sizes and FINAL hashes (after the last build)

| artifact | bytes | sha256 | gate |
|---|---|---|---|
| base debug arm64-v8a | 12,226,789 | `C840DAEC44FB4FC2F1ED5566BC9C7ED2732067EE78DE8CBD405ED4E7B8F52111` | <45 MiB debug |
| full debug arm64-v8a | 16,342,291 | `5119DA042CC1F950BB7673C8C427E957DCF07D5AFC057D17B651BD862CA73692` | — |
| base release arm64-v8a | 2,067,468 | `176021215AD75CD1963A6F0E85DB20404A2CC7B4869E59F94010E4F88246B65E` | 1.97 MiB ≤45 |
| base release armeabi-v7a | 2,067,468 | same | 1.97 MiB |
| base release x86_64 | 2,067,468 | same | 1.97 MiB |

`check_apk_size.ps1 -SkipBuild` → `SIZE GATE PASS: 3 base-release APK(s), all <= 45 MiB`
(log `t33-apk-size-20261210T123723.log`). aapt2 on the base debug APK: package
`com.hfrc.ottnavigator.uhdextreme`, minSdk 21, targetSdk 36, `application-debuggable`,
LAUNCHER + LEANBACK_LAUNCHER `MainActivity`, banner `res/drawable-xhdpi-v4/tv_banner.png`.

### 0.3 Other final gates

- **No-GMS audit** (`audit_no_gms.ps1`, no skip flags): exit **0** — dependency graph PASS,
  13 dex entries per APK PASS, 183 source files PASS with the single allowlisted detection
  literal `AndroidCapabilityProbe.kt:463`.
- **SelfCheck** (documented command): printed **`SELFCHECK PASS (60)`** (50 `check()` sites +
  section lines; the printed total is the authoritative one).
- **Prohibited practices**: model identifiers only in probe-gated quirk matchers; tunnel default
  false; no 6K on 2 GB; no real-esrgan-x4 on <4 GB; no committed keys; base has no NDK/AAR.
- **t38/t39**: t38 failed only because its auto-contract required device execution; its static
  repair is real and t39 confirmed it (53/0 locked gate). This final matrix is the independent
  whole-program confirmation.

### 0.4 Four workstreams — final verdict

| workstream | static evidence | device/real verdict |
|---|---|---|
| **Compat** (probe/profile/budget/quirks/settings) | PASS — compat 75/0, mechanics 203/0, app 53/0, gated settings tests, no-GMS, size gate | **BLOCKED**: t8 Mi TV, t9 Fire TV, t10 generic — no ADB runtime; see the three `docs/devices/*/summary.md` and §5 resume |
| **Modules** (registry, player, shaders, ll, vvc, lua, net) | PASS — modules 32/0, player 19/0, shaders 43/0, ll 33/0, vvc 18/0, lua 38/0, net 44/0 | **BLOCKED**: t21 libmpv **UNAVAILABLE** (`NATIVE_ENGINE.md`); t27 SOFTWARE VVC **BLOCKED** and t28 real host **BLOCKED** (`VVC.md`) |
| **QoE** (api, otel, conviva) | PASS — qoe:api 34/0, qoe:otel 33/0, qoe:conviva **30/0 debug + 30/0 release** after t41 | **BLOCKED**: t29 real Conviva SDK — proprietary AAR + `CONVIVA_CUSTOMER_KEY` (`CONVIVA.md`) |
| **PHP/REA** | PASS (static/docs) — `PHP.md`, synthetic fixtures, `REA_*.md`/`REA_DECISION.md`, GPL decision in REA_DECISION §2.3 | **BLOCKED**: t30 real-panel equivalence — `capture_fixtures.php` needs `OTT_XTREAM_*` env + real panel; `run_equivalence.php` exits 3 without a capture |

**Device/real PASS count: 0.** All rows above marked BLOCKED stay BLOCKED; none is inferred
from unit tests or expectation.

### 0.5 Docs completeness and cross-check

All required docs present: `DEVICE_QUIRKS.md`, `MODULES.md`, `QOE_EVENTS.md`, `VVC.md`,
`LUA.md`, `LL_PROFILES.md`, `CONVIVA.md`, `PHP.md`, `INGESTION.md`, `NATIVE_ENGINE.md`,
`REA_*.md`, `REA_DECISION.md`, `docs/devices/README.md`. Every quirk/module/licence row has a
test id or an explicit BLOCKED reason. Known static limitation: the ML-upscaling description in
`SettingsCatalog.kt:222` says "never on a 2 GB class box", while the policy lowers only the x4
chain/model (`COMPATIBILITY.md` §"Known static divergence"). No other contradiction found; the
former Conviva test conflict was fixed by t41 (test-only).

### 0.6 Resume commands

Device/real rows remain BLOCKED with the same commands as the per-target sections and
`DEVICE_QUIRKS.md`: preflight/acceptance for xiaomi-mitv-4k, firetv-aftka (with
`-FireTvAddress`) and generic; `capture_fixtures.php` + `run_equivalence.php` for t30 with
`OTT_XTREAM_*`; Conviva AAR in `qoe/conviva/libs/` + `CONVIVA_CUSTOMER_KEY` for t29. The libmpv
resume recipe is `NATIVE_ENGINE.md` §3.

---

*The sections below are the t12 interim record (kept for history).*


**Verdict: static/build gates PASS; every device-execution criterion is BLOCKED.**
No device criterion is PASS. No value here is copied from expectation, from a unit test
alone, or from another target. Device evidence consists only of captured absence output
(adb errors, TCP probes, preflight JSON with `props: null`).

## 1. Clean verification run (from the final tree)

### 1.1 The requested command and its one resolution

The task's literal command

```
.\app\port\gradlew.bat -p app\port :core:mechanics:test :core:compat:test :app:assembleDebug :app:testDebugUnitTest
```

exits **1** before running anything: after the `base`/`full` flavors, `:app:testDebugUnitTest`
is ambiguous. Captured verbatim in
`docs/devices/evidence/logs/t12-verification-20261210T050451.log`:

```
Cannot locate tasks that match ':app:testDebugUnitTest' as task 'testDebugUnitTest' is ambiguous in project ':app'.
Candidates are: 'testBaseDebugUnitTest', 'testFullDebugUnitTest'.
EXIT_CODE=1
```

The unambiguous equivalent was run through the team's serialized wrapper, exit **0**:

```
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":core:mechanics:test :core:compat:test :app:assembleDebug :app:testBaseDebugUnitTest :app:testFullDebugUnitTest" -ExtraArguments "--console=plain"
```

- log: `docs/devices/evidence/logs/t12-locked-verification-20261210T053338.log`
- result: `BUILD SUCCESSFUL in 4m 20s`, `258 actionable tasks: 30 executed, 228 up-to-date`,
  `GRADLE-LOCK released; exit=0`, `EXIT_CODE=0`
- an earlier direct (unlocked) run of the same resolved tasks also exited 0:
  `docs/devices/evidence/logs/t12-verification-resolved-20261210T050721.log`

The tree was **not quiescent** during this window: other teammates were writing files
(`core/net` sources and mechanics tests have mtimes 05:31–05:38), and the locked build compiled
`core:net` and `core:mechanics` tests as part of it. That is recorded here as a limitation, not
hidden: the artifacts below are what this tree produced at 05:37:53.

### 1.2 Tests (all executed on the final tree)

| suite | tests | failures | errors | skipped | evidence |
|---|---|---|---|---|---|
| `:core:mechanics:test` | **202** | 0 | 0 | 26 (designed) | `t12-locked-verification-20261210T053338.log`; XML under `core/mechanics/build/test-results` |
| `:core:compat:test` | **75** | 0 | 0 | 0 | same log / XML; includes `QuirkPolicyTest` 20 and `SettingsGateTest` 10 |
| `:app:testBaseDebugUnitTest` | **53** | 0 | 0 | 0 | same log / XML |
| `:app:testFullDebugUnitTest` | **53** | 0 | 0 | 0 | same log / XML |

A clean `cleanTest`+`test` pass for mechanics/compat was also executed, exit 0:
`docs/devices/evidence/logs/t12-clean-tests-20261210T051844.log`
(`10 actionable tasks: 4 executed`).

### 1.3 APK artifacts (current tree, measured)

From `docs/devices/evidence/logs/t12-final-artifacts-20261210T054011.txt`:

| APK | bytes | sha256 | 45 MiB gate |
|---|---|---|---|
| `app-base-arm64-v8a-debug.apk` | 11,927,059 | `0F44A9705CFD49AF28E7FA49000DBD41B229F604E9974B004E0D252CDB4CF21D` | PASS (11.4 MiB) |
| `app-base-armeabi-v7a-debug.apk` | 11,927,059 | same dex payload, ABI split | PASS |
| `app-base-x86_64-debug.apk` | 11,927,059 | same | PASS |
| `app-full-arm64-v8a-debug.apk` | 16,342,232 | `9EC306CE13E042DF19483E41E4616C732CE58FD6AA8AB43EE270F7099BF6A11F` | PASS (15.6 MiB) |
| `app-base-arm64-v8a-release-unsigned.apk` | 1,939,060 | `F4BA685BEF5F8FCD78AFE2D8716C6F6CC26884619400329FEA6D83607F367CA5` | PASS |

**Temporal delta, recorded explicitly:** t38's report quoted the base debug APK as
11,744,758 B / sha256 `D409F675…A04729`. That artifact was superseded by the current tree's
build (concurrent `core/net` work landed at 05:31–05:34, and the locked build recompiled it).
The current measurement above is the authoritative one for this run; **t39 must re-lock the
hash after the tree stops changing**. This is a tree-movement delta, not a fabricated value.

### 1.4 Manifest/banner (aapt2, host-side)

From `t12-final-artifacts-20261210T054011.txt` (aapt2 36.0.0 on the current base APK):

- package `com.hfrc.ottnavigator.uhdextreme`
- `minSdkVersion:'21'`, `targetSdkVersion:'36'`
- `application-debuggable`
- `launchable-activity` and `leanback-launchable-activity`:
  `com.hfrc.ottnavigator.uhdextreme.MainActivity`
- banner: `res/drawable-xhdpi-v4/tv_banner.png` (also on the leanback activity)

This proves the **built APK** carries the Leanback contract; it does **not** prove the banner
is visible on a Fire TV home row (that needs the device screenshot; row §3-11).

### 1.5 No-GMS artifact audit (authoritative levels)

`app/port/scripts/audit_no_gms.ps1` (exit 0), log
`docs/devices/evidence/logs/t12-audit-no-gms-20261210T052315.log`:

- Gradle dependency graph: `PASS` for `baseDebugRuntimeClasspath` and
  `fullDebugRuntimeClasspath` (0 GMS-family coordinates).
- Built APK dex: `PASS` for `app-base-arm64-v8a-debug.apk` (12 dex entries) and
  `app-full-arm64-v8a-debug.apk` (12 dex entries): no GMS/Play/Firebase/Cast/Billing string.
- Source tree: `PASS` for 183 files; the **single** allowlisted detection site is
  `AndroidCapabilityProbe.kt:463 const val GMS_PACKAGE = "com.google.android.gms"`, used by
  `PackageManager` to produce the Fire TV quirk's `gms_available=false` confirmation.
- Raw dependency logs: `t12-dependencies-20261210T051844.log` (base 481 lines, full 486 lines,
  0 hits each), with unfiltered copies under `%TEMP%` at run time.

### 1.6 Settings-gate evidence

- `:app:SettingsModelGatingTest` 6/0 and `:app:SelfCheckInvariantsTest` 1/0 (the latter runs
  `SelfCheck.run()` and asserts ≥50 invariant lines, none failed). `SelfCheck.kt` currently has
  **50** `check()` call sites; the code does not claim 60.
- `:core:compat:SettingsGateTest` 10/0, including
  `no unsupported option can be enabled`, `every capability-dependent setting is supported or
  disabled with a reason`, `a 2 GB profile disables 6K, native 4K and tunnel`, and
  `the Fire TV quirk switches its own settings off`.
- Evidence: the locked log and test XML under
  `app/port/app/build/test-results/testBaseDebugUnitTest/` and
  `app/port/core/compat/build/test-results/test/`.

## 2. Prohibited-practice audit

| # | practice | finding | evidence |
|---|---|---|---|
| a | Model identifier may only select a quirk gated by a probe confirmation, never a codec/resolution ceiling | **PASS** — see table 2.1 | source greps in `t12-audit-20261210T051309.txt`; `QuirkPolicy.kt:159-180` |
| b | Tunneled playback must not be enabled by default on the sticks | **PASS (static)** — defaults false; probe leaves it null; quirks force off; player never enables it | `Mechanics.kt:305-310`, `BudgetPolicy.kt:127`, `AndroidCapabilityProbe.kt:262-264`, `PlaybackController.kt:51-53`, tests |
| c | No 6K path on a 2 GB profile | **PASS (static)** — requires 4 GB class **and** RAM ≥4096 **and** declared 6K width | `BudgetPolicy.kt:175-185`, `CompatibilityPolicy.kt:188-197`, `SettingsGate.kt:167-171`, `BudgetPolicyTest` |
| d | Zero GMS/Play/Firebase/Cast/Billing artifacts in the dependency tree | **PASS** — 0 hits in both runtime configurations and in both APK dex sets | §1.5 audit log |
| e | A SettingsGate test proves no unsupported option can be enabled | **PASS** — `SettingsGateTest#no unsupported option can be enabled` and `SettingsModelGatingTest` | test XML / locked log |

### 2.1 Model-identifier occurrences (production source)

Search pattern: `AFTKA|AFTK|AFTDCT|MiTV|mitv|AFT|Build.MODEL|Build.DEVICE|ro.product.model`
(case-insensitive), production sources only (tests/docs excluded; model spellings inside tests
are fixtures and cannot steer production).

| location | what it is | gate / ceiling? |
|---|---|---|
| `probe/AndroidCapabilityProbe.kt:65-66` | copies `Build.MODEL`/`Build.DEVICE` into the evidence line and `DeviceFacts` | identity/facts only; no capability branch |
| `probe/AndroidCapabilityProbe.kt:73-75` | `amazon` identity boolean from manufacturer or `AFT*`, printed to evidence only | no branch; no ceiling; `amazon` is not used elsewhere |
| `profile/ProfileRepository.kt:124,127` | copies `Build.MODEL`/`DEVICE` into facts for the profile fingerprint | facts only; no branch |
| `core/compat/.../QuirkPolicy.kt:74-78` | the two model identifiers `aftka`, `mitv-afmu1` | used only by matchers |
| `core/compat/.../QuirkPolicy.kt:159-180` | `matchedFireTv` requires `gmsPresent == false`; `matchedXiaomi` requires platform `thermal.statusSupported` | **both confirmations mandatory**; a spelling match cannot apply a quirk without the probe fact (`QuirkPolicyTest`) |
| `core/mechanics/.../Mechanics.kt:402-408` | quirk ids and confirmation strings from the contract | constants, no branch |
| `SelfCheck.kt:341,375` | self-check fixture strings for the Xiaomi profile (`MiTV-AFMU1`/`mitv-afmu1`) | diagnostic self-check only; not a capability decision |

No occurrence in `BudgetPolicy.kt`, `CompatibilityPolicy.kt`, `SettingsGate.kt` or the player
uses a model name to raise/lower resolution, fps, HDR or cache. The only decision sites are the
two quirk matchers, and both are probe-confirmed (`DEVICE_QUIRKS.md`). **PASS.**

## 3. §8 acceptance matrix (row by row)

The brief's §8 criteria, with the honesty rule: a row is **PASS only with a
`docs/devices/` artifact containing raw captured output and a timestamp**; otherwise it is
**BLOCKED** with the exact failing command and the physical action.

Target reports (all blocked):
[xiaomi-mitv-4k](devices/xiaomi-mitv-4k/summary.md),
[firetv-aftka](devices/firetv-aftka/summary.md),
[generic-android](devices/generic-android/summary.md).

| # | §8 criterion | verdict | evidence / exact blocker |
|---|---|---|---|
| 1 | Three installs/open without GMS (Mi TV, Fire TV, generic) | **BLOCKED** (0/3 executed) | No runtime answered. Mi TV: ICMP 4/4 but `adb connect 192.168.1.2:5555` timed out 20 s (`xiaomi-mitv-4k/adb-reachability-20261210T042540.txt`, 2026-12-10T04:25:40). Fire TV: `adb devices` empty, 5555 NONE, bounded connects refused (`firetv-aftka/discovery-20261210T043713.txt`, 04:37:13). Generic: no USB device, no AVD/system image, disk 4.61 GB (`generic-android/runtime-probe-20261210T043220.txt`, 04:32:20). Failing command: `pwsh -NoProfile -File app/port/scripts/device/preflight.ps1 -Require xiaomi-mitv-4k -ScanLan -EvidenceDir app/port/docs/devices/xiaomi-mitv-4k` → exit 2 OFFLINE; same for `-Require firetv-aftka` / `-Require generic`. Physical: §5. |
| 2 | Mi TV clean install `adb install -r -g` + cold start `am start -W` Status: ok; dumpsys probe captured | **BLOCKED** | t8 summary; no ADB endpoint. Failing command: `pwsh -NoProfile -File app/port/scripts/device/acceptance.ps1 -Target xiaomi-mitv-4k -Minutes 120 -Interval 60 -TsUrl http://192.168.1.3:18080/live.ts -HlsUrl http://192.168.1.3:18080/live.m3u8` stops at preflight (exit 2). Physical: enable wireless debugging on the Mi TV (§5.1). |
| 3 | Fire TV clean install + cold start on Fire OS 7 with **no GMS exception/prompt/dependency** | **BLOCKED** | t9 summary; device not on LAN. No `logcat`/`getprop` exists. Failing command: acceptance with `-Target firetv-aftka -FireTvAddress <ip>:5555 …` (stops at preflight). Physical: ADB debugging on the Fire TV (§5.2). |
| 4 | Generic install + cold start | **BLOCKED** | t10 summary; no phone/tablet/AVD. Failing command: acceptance `-Target generic …`. Physical: USB phone with debugging, or free ~12 GB + create the AVD (§5.3). |
| 5 | 2 h continuous playback on Mi TV (TS then HLS), **0 crash / 0 ANR** | **BLOCKED** | No soak ran; no CSV/logcat. t8 summary. Command: acceptance above. Physical: §5.1. |
| 6 | 2 h continuous playback on Fire TV (TS then HLS), **0 crash / 0 ANR** | **BLOCKED** | No soak ran; t9 summary. Command: acceptance with `-FireTvAddress`. Physical: §5.2. |
| 7 | Every 60 s sample stays within the **device-derived memory budget** (`memory-budget.ps1`: min(heapgrowthlimit, MemAvailable); no 350 MB fallback) on both sticks | **BLOCKED** | No sample exists; no `dumpsys meminfo` was read. Same summaries/commands. |
| 8 | 30x zap with no crash/ANR, **no black screen**, no session/provider eviction | **BLOCKED** | No device; no screenshot/luminance/logcat. Command: `zap30.ps1` inside acceptance. Physical: §5.1/§5.2. |
| 9 | `adb logcat -b crash -d` empty at the end | **BLOCKED** | No device; no crash buffer was read. Same target commands. |
| 10 | Force-stop + cold relaunch leaves settings/profile **byte-identical** | **BLOCKED** | No device; `settings-integrity.ps1` never ran. Same target commands. |
| 11 | Settings screen visibly disables unsupported options **with a reason** on device | **BLOCKED** (device); static gate proof PASS | The refusal path is proven by `SettingsGateTest` (10/0), `SettingsModelGatingTest` (6/0) and `SelfCheckInvariantsTest` (1/0), and the UI renders `DISABLED — <reason>` (`UhdApp.kt:385-398`). No device screenshot/UI dump exists → device row BLOCKED. |
| 12 | Fire TV: runs with **no GMS**, and the 320x180 banner is visible in the launcher | **BLOCKED** (device); static APK proof PASS | aapt2 on the built APK shows `LEANBACK_LAUNCHER` + `LAUNCHER` + `banner` (§1.4) and the no-GMS audit passes (§1.5). There is **no Fire TV launcher screenshot** and no runtime no-GMS log → device row BLOCKED. Physical: §5.2; then `gms-check.ps1` within the target run. |
| 13 | `DEVICE_QUIRKS.md` complete with evidence + test for every quirk | **PASS (documentation/static only)** | [DEVICE_QUIRKS.md](DEVICE_QUIRKS.md) covers firetv/aftka, xiaomi/mitv-afmu1, any-2gb, 2 GB 1080p60/SR rule and no-6K rule, each with predicate, corrections, probe source, implementation file:line, unit test id and BLOCKED device verdict. Tests: compat 75/0 (raw totals in `docs/devices/evidence/logs/t12-locked-verification-20261210T053338.log` and `t12-final-artifacts-20261210T054011.txt`); the document itself is not a device acceptance, so this row does not make any device criterion PASS. |

Rows 1–12: **0 PASS, 12 BLOCKED.** Row 13 is documentation/static only.

## 4. Cross-check against DEVICE_QUIRKS.md and docs/devices/README.md

| claim | ACCEPTANCE | DEVICE_QUIRKS.md | docs/devices/README.md | verdict |
|---|---|---|---|---|
| Mi TV status | BLOCKED | BLOCKED (t8) | BLOCKED (§1.1/§7) | consistent |
| Fire TV status | BLOCKED | BLOCKED (t9) | BLOCKED (§1.1/§7) | consistent |
| Generic status | BLOCKED | BLOCKED | BLOCKED (§1.1/§7, folder `generic-android`) | consistent |
| Device timestamps | t8 04:25:40/04:26:24; t9 04:37:13/04:38:44; t10 04:32:20/04:33:12 | same summaries cited | same | consistent |
| No device PASS | 0 device PASS | all model quirks BLOCKED | all targets BLOCKED | consistent |
| Resume commands | acceptance/preflight per target | exact commands per quirk section | §10 reproduce commands | consistent |
| Tunnel default / 2 GB no 6K | static PASS, device BLOCKED | rules STATIC-ONLY | — | consistent |
| APK hash | current 11,927,059 / `0F44…`; t38 historical 11,744,758 / `D409…` | — | §8.1 cites t34 resolver log, not a size | **temporal delta**, explained in §1.3; no unresolved contradiction |

`COMPATIBILITY.md` additionally records a static divergence between the ML-upscaling
description and the implemented policy; it is documented there and does not affect this matrix.
No other contradiction was found.

## 5. Resume actions (physical + one command)

### 5.1 Xiaomi Mi TV Stick 4K
Remote: Settings → Device Preferences → About → tap `Build` 7× → Developer options →
**USB debugging** and **Network debugging / ADB over network** (or Wireless debugging + pair).
Same Wi-Fi as this PC. Then:
```
adb connect 192.168.1.2:5555
pwsh -NoProfile -File app/port/scripts/device/preflight.ps1 -Require xiaomi-mitv-4k -ScanLan -EvidenceDir app/port/docs/devices/xiaomi-mitv-4k
pwsh -NoProfile -File app/port/scripts/device/acceptance.ps1 -Target xiaomi-mitv-4k -Minutes 120 -Interval 60 -TsUrl http://192.168.1.3:18080/live.ts -HlsUrl http://192.168.1.3:18080/live.m3u8
```

### 5.2 Amazon Fire TV Stick 4K (AFTKA)
Remote: Settings → My Fire TV → About → tap `Fire TV Stick` 7× → Developer options →
**ADB debugging** ON; same Wi-Fi; IP from Settings → My Fire TV → About → Network. Then:
```
adb connect <fire-tv-ip>:5555
pwsh -NoProfile -File app/port/scripts/device/preflight.ps1 -Require firetv-aftka -ScanLan -EvidenceDir app/port/docs/devices/firetv-aftka -FireTvAddress <fire-tv-ip>:5555
pwsh -NoProfile -File app/port/scripts/device/acceptance.ps1 -Target firetv-aftka -FireTvAddress <fire-tv-ip>:5555 -Minutes 120 -Interval 60 -TsUrl http://192.168.1.3:18080/live.ts -HlsUrl http://192.168.1.3:18080/live.m3u8
```
The run includes `gms-check.ps1` (no GMS package/exception/prompt, HOME launcher screenshot,
aapt2 banner attribute), which is the only path that can turn row 12 into PASS.

### 5.3 Generic Android
Either attach a phone/tablet over USB with USB debugging enabled (authorize the PC), or free
~12 GB and create the AVD:
```
& "$env:LOCALAPPDATA\Android\Sdk\cmdline-tools\latest\bin\sdkmanager.bat" "system-images;android-34;aosp_atd;x86_64"
& "$env:LOCALAPPDATA\Android\Sdk\cmdline-tools\latest\bin\avdmanager.bat" create avd -n uhdextreme-api34 -k "system-images;android-34;aosp_atd;x86_64" -d pixel_2 --force
```
Then the generic preflight + `acceptance.ps1 -Target generic …` as above (x86_64 split).

### 5.4 Re-run the static gates (Lead)
```
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":core:mechanics:test :core:compat:test :app:assembleDebug :app:testBaseDebugUnitTest :app:testFullDebugUnitTest" -ExtraArguments "--console=plain"
pwsh -NoProfile -File app/port/scripts/audit_no_gms.ps1
```
After the tree stops changing, re-lock the APK hash (t39): `Get-FileHash app\port\app\build\outputs\apk\base\debug\app-base-arm64-v8a-debug.apk -Algorithm SHA256` and update §1.3/t39.

## 6. Deliverables and limits

- `app/port/docs/ACCEPTANCE.md` (this file)
- `app/port/docs/DEVICE_QUIRKS.md`, `app/port/docs/COMPATIBILITY.md`,
  `app/port/docs/devices/README.md`
- Evidence logs: `app/port/docs/devices/evidence/logs/t12-*` (verification, clean tests,
  dependency audit, aapt2, final artifacts)
- Per-target blocked reports: `docs/devices/{xiaomi-mitv-4k,firetv-aftka,generic-android}/summary.md`

Limits: no physical Android runtime was available for t8/t9/t10; the build/test tree was being
modified concurrently during the verification window; therefore the base APK hash differs from
t38's snapshot and t39 must re-lock it. **No device criterion is PASS; every device row above
is BLOCKED with the command and physical action required to unblock it.**

## 7. Rebuild 2026-12-11 (post-G4 + t50 + t52 + t54 + t55 + fixes panel/datasource/ENDED/redirect/crash/quality) — hashes vigentes

Build de las 4 variantes con `gradle_locked.ps1` sobre `fix/playback` (HEAD `e2f2166`,
crash reporting + comando debug `quality`; redirect 302 con headers; auto-recovery tras ENDED;
shapes reales del panel + HTTP + auto-login; ABR dual-EWMA + sidecar metadata + JWT):
**BUILD SUCCESSFUL, exit 0**, 7m26s. Los hashes de §0.2 y §1.3 quedan **históricos**; los
vigentes de este rebuild son:

| artifact | ABI | bytes | sha256 |
|---|---|---:|---|
| base debug | arm64/v7a/x86_64 (idénticos) | 13.164.972 | `1750A10E02335102D7C17138BBE3BB4DE0AF2AD8D507FF78CD81C7AB8B2BCF97` |
| full debug | arm64/v7a/x86_64 (idénticos) | 13.010.364 | `89944B7981B2599D75445DD04602B079F61564BF97E9A12E2B1E81B58B4A5746` |
| base release **firmada** | arm64/v7a/x86_64 (idénticos) | 2.971.791 | `C02C841BCEFD47473647122F97864CCB40623E4D695A5C9ECF454C4ECA407057` |
| full release **firmada** | arm64/v7a/x86_64 (idénticos) | 2.971.801 | `D8BD13023DDBAC2946F295762711B775CFBA4094BB459CC0D8E0FB2B2A9689AA` |

- `dist/app-{base,full}-<abi>-release-signed.apk`; `apksigner verify` exit 0 (cert `e1885ea2…`).
- `audit_no_gms.ps1` PASS; `check_apk_size.ps1` PASS (2,05 MiB/ABI).
- **Emulador, panel real**: login 737/26.525, auto-login persistente; TS **>30 min** con
  `ENDED` recuperado (`4b0a6f6`); **HLS real 10 min** tras el fix de redirect (`3197863`),
  buffer 22–35 s, RSS 133–155 MB, dropped 0; **corte de red 10 s superado**; **50 zaps reales
  + 20 cambios de calidad** sin error/crash; crash reporting local ejecutado. Primer PLAYING
  ~6,2 s (no <4 s). **Xiaomi/Fire TV físico**, 2 h y visual/audio por cambio siguen
  INDETERMINADOS. Ver `docs/PLAYBACK_TEST.md` y `docs/CRASH_REPORTING.md`.
- **t55 incluido**: playlist externo con headers/`Authorization`, token/refresh en 401/403 y
  recuperación de manifest. El endpoint real de 16,7 MB **no se contactó** (no hay host/token en
  el repo): descarga/refresh reales quedan INDETERMINADOS hasta validación en dispositivo.




