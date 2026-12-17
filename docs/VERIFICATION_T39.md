# t39 verification round 2 — app-side static closure

Generated 2026-12-10 ~05:50 America/Bogota from
`C:\Users\HFRC\Documents\Craft Anything\ott-navigator-1-6-9-4-1`.

**Verdict: the app-side static gate PASSES. All three device criteria remain BLOCKED.**
No device criterion is PASS; no device value is invented. This report independently confirms the
static repair after t38's honest failed record.

## 1. Serialized Gradle gate — PASS

Exact command (the task's verify command):

```
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":app:assembleBaseDebug :app:testBaseDebugUnitTest"
```

- exit **0**, `BUILD SUCCESSFUL in 9s`, `GRADLE-LOCK released; exit=0`
- log: `app/port/docs/devices/evidence/logs/t39-locked-gate-20261210T054516.log`
- `:app:assembleBaseDebug` was `UP-TO-DATE` in this invocation (no source change detected at
  05:45:16); the artifact measured below was rebuilt by the concurrent app work at 05:47:05.
- `:app:testBaseDebugUnitTest` executed.

## 2. JUnit XML — 53 tests, all green

`app/port/app/build/test-results/testBaseDebugUnitTest/TEST-*.xml`, aggregated from the files
written by that run:

| test class | tests | failures | errors | skipped |
|---|---|---|---|---|
| KeyMapAndHooksTest | 5 | 0 | 0 | 0 |
| ProfileCodecTest | 5 | 0 | 0 | 0 |
| QoeAppIsolationTest | 5 | 0 | 0 | 0 |
| QoeFormatAndErrorMappingTest | 4 | 0 | 0 | 0 |
| QoePlayerObserverTest | 11 | 0 | 0 | 0 |
| SelfCheckInvariantsTest | 1 | 0 | 0 | 0 |
| SettingsModelGatingTest | 6 | 0 | 0 | 0 |
| StatsJsonContractTest | 4 | 0 | 0 | 0 |
| ThermalGovernorTest | 5 | 0 | 0 | 0 |
| ZapContractTest | 7 | 0 | 0 | 0 |
| **total** | **53** | **0** | **0** | **0** |

QoE alone is 5 + 4 + 11 = **20** tests; the other app tests are **33**. This is exactly the
53 = t38's 33 app tests + t23's 20 QoE tests split the captain described. Machine evidence:
`docs/devices/evidence/logs/t39-evidence-20261210T055036.txt`.

## 3. Rebuilt base debug APK + manifest — PASS, hash explicitly temporal

Measured from the artifact after the gate:

| field | value |
|---|---|
| path | `app/port/app/build/outputs/apk/base/debug/app-base-arm64-v8a-debug.apk` |
| size | **11,998,851 bytes** |
| SHA-256 | `9C65ED68BAF6B845EB9BBBDB9634127471367D1D57D0E2684FE7EF1E8B570C31` |
| mtime | `2026-12-10T05:47:05-05:00` |
| aapt2 package | `com.hfrc.ottnavigator.uhdextreme` |
| min / target SDK | 21 / 36 |
| debuggable | `application-debuggable` present |
| activities | `launchable-activity` + `leanback-launchable-activity` = `com.hfrc.ottnavigator.uhdextreme.MainActivity` |
| banner | `res/drawable-xhdpi-v4/tv_banner.png`, decoded **320x180** |

**TEMPORAL HASH — not the final lock.** t26 (`:module:ll`), t27 (`:module:vvc`),
t28 (`:module:lua`) and t32 (app ingestion) were still in flight and are compiled into the base
flavor; the APK changed three times during this verification window
(11,744,758 → 11,927,059 → 11,998,851 bytes). This hash is valid only for the artifact at
`2026-12-10T05:47:05-05:00` and is **superseded by t33's final lock** after those tasks land.
t33 depends on t39, t26, t27, t28 and t32, so t33 is the right place to freeze the final hash.

aapt2/banner evidence: `docs/devices/evidence/logs/t39-evidence-20261210T055036.txt`.

## 4. TEST_HOOKS.md §6/§7 — present and correct

Read from `app/port/docs/TEST_HOOKS.md`:

- **§6 "Executed tests: JUnit gate + runtime self-check"** (line 86) documents the
  `testImplementation("junit:junit:4.13.2")` suite, the `SelfCheckInvariantsTest` inclusion, and
  the serialized command
  `pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":app:testBaseDebugUnitTest"`.
- **§7 "Build verification commands"** (line 117) documents the combined command
  `pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":app:assembleBaseDebug :app:testBaseDebugUnitTest"`,
  the plain Gradle equivalents, aapt2 badging, and the base dependency audit.

No source file outside the app module was modified by this verification: this task only created
`app/port/docs/VERIFICATION_T39.md` (and a link on the docs index). The build reused the already
present app/core sources; it did not edit them.

## 5. t38 record — why it is failed, and why that is not a missing repair

t38 is **failed because its auto-generated contract required device execution** (nine
on-device items) and no ADB target exists. It did **not** fail because the static repair is
missing: t38 delivered the app-side repair, and this independent gate confirms it —
53/53 app tests (33 app + 20 QoE) via the serialized wrapper, exit 0, and a
debuggable/Leanback/banner APK. The t38 terminal verdict is left untouched (immutable); this
report does not relabel it. Device claims remain blocked for both t38 and this task.

## 6. Device criteria — all three BLOCKED

| target | verdict | evidence (raw capture + timestamp) | physical resume |
|---|---|---|---|
| Xiaomi Mi TV Stick 4K | **BLOCKED** | [summary](../devices/xiaomi-mitv-4k/summary.md); `adb-reachability-20261210T042540.txt` (ICMP 4/4, `adb connect 192.168.1.2:5555` timed out 20 s, 5555/43201 TCP timeout); `preflight-20261210T042624.json` (OFFLINE, `props:null`) | enable wireless/network debugging on the stick (§ACCEPTANCE 5.1) |
| Fire TV Stick 4K | **BLOCKED** | [summary](../devices/firetv-aftka/summary.md); `discovery-20261210T043713.txt` (no AFT device; 5555 scan NONE; bounded connects refused); `preflight-20261210T043844.json` (OFFLINE) | Settings → My Fire TV → About → tap Fire TV Stick 7× → Developer options → ADB debugging; same Wi-Fi; `adb connect <ip>:5555` (§ACCEPTANCE 5.2) |
| Generic Android | **BLOCKED** | [summary](../devices/generic-android/summary.md); `runtime-probe-20261210T043220.txt` (no USB device, no AVD/system image, disk 4.61 GB, `emulator -avd uhdextreme-api34` unknown AVD); `preflight-20261210T043312.json` (OFFLINE) | attach a USB phone/tablet with USB debugging, or free ~12 GB and create the API-34 AVD (§ACCEPTANCE 5.3) |

No device criterion is claimed PASS. The three device-run tasks (t8/t9/t10) remain BLOCKED and
their summaries are the only evidence for those rows.

## 7. Exact commands / artifacts used

```
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":app:assembleBaseDebug :app:testBaseDebugUnitTest"
# exit 0; log: app/port/docs/devices/evidence/logs/t39-locked-gate-20261210T054516.log

Get-ChildItem app/port/app/build/test-results/testBaseDebugUnitTest -Filter TEST-*.xml
# 10 files, 53 tests, 0 failures/errors/skips

Get-FileHash app/port/app/build/outputs/apk/base/debug/app-base-arm64-v8a-debug.apk -Algorithm SHA256
# 9C65ED68BAF6B845EB9BBBDB9634127471367D1D57D0E2684FE7EF1E8B570C31 (temporal; t33 final lock)

aapt2 dump badging app/port/app/build/outputs/apk/base/debug/app-base-arm64-v8a-debug.apk
# debuggable + LAUNCHER + LEANBACK_LAUNCHER + banner res/drawable-xhdpi-v4/tv_banner.png (320x180)
```

Evidence log: `docs/devices/evidence/logs/t39-evidence-20261210T055036.txt`.
No code changes; no device PASS.
