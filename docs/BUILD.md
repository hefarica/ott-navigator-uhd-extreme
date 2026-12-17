# Build: Android toolchain, modules and the first APK

> **Historical, append-only build log.** Sections are added in task order and the early ones
> describe the phase-1 skeleton; they are not the current state. Current status/commands:
> [STATE.md](STATE.md) and [README.md](../README.md). The authoritative clean-build record is the
> t43 append at the end.

Snapshot of the machine this was run on. Every result below was produced on 2026-12-10 on this
host; nothing here is projected or inferred. Device install and on-device runs are **not**
covered by this document (no ADB device was online) - see `docs/QA_REPORT.md` and the device
evidence tasks for that.

## Versions in use

| Piece | Version | Evidence |
|---|---|---|
| JDK | Microsoft OpenJDK 17.0.10 (`JAVA_HOME=C:\Users\HFRC\AppData\Local\Programs\Microsoft\jdk-17.0.10.7-hotspot`) | `gradlew --version` -> `Launcher JVM: 17.0.10 (Microsoft 17.0.10+7-LTS)` |
| Gradle wrapper | **8.11.1** (`distributionUrl=.../gradle-8.11.1-bin.zip`, `networkTimeout=120000`) | `gradlew --version` -> `Gradle 8.11.1` |
| Android Gradle Plugin | **8.9.2** | `build.gradle.kts` root `plugins { id("com.android.application") version "8.9.2" }` |
| Kotlin | **2.1.20** (JVM + Android + `org.jetbrains.kotlin.plugin.compose`) | root `build.gradle.kts`; `:core:mechanics` already used 2.1.20 |
| Android platform | **android-36** (`Platform.Version=16`, `AndroidVersion.ApiLevel=36`, `Pkg.Revision=2`) | `sdkmanager` install below; `platforms/android-36/source.properties` |
| Build tools | **36.0.0** (`Pkg.Revision=36.0.0`), pinned with `buildToolsVersion = "36.0.0"` | `build-tools/36.0.0/source.properties` |
| Compose for TV | `androidx.tv:tv-material:1.0.0` (minSdk 21) | runtime graph + APK manifest |
| Compose | 1.6.8 (`ui`, `foundation`, `runtime`), the train `tv-material:1.0.0` declares | `:app:dependencies` |
| Media3 | 1.4.1 (`exoplayer`, `exoplayer-hls`, `ui`, `datasource`) | `:app:dependencies` |
| Profile store | `androidx.security:security-crypto:1.1.0-alpha06` (AAR minSdk 21) | runtime graph + AAR manifest |
| GMS | **none** - no `com.google.android.gms`, `play-services`, `firebase`, `cast` or `billing` coordinate | `:app:dependencies` + dex scan below |

`local.properties` (git-ignored) points AGP at `sdk.dir=C\:\\Users\\HFRC\\AppData\\Local\\Android\\Sdk`;
`ANDROID_HOME`/`ANDROID_SDK_ROOT` point at the same folder.

## Modules

| Module | Plugin | Purpose in this phase |
|---|---|---|
| `:core:mechanics` | `kotlin("jvm")` | **Historical phase-1 row.** The contract is generated and today holds **184 values** (`VALUE_COUNT = 184`, `SOURCED_COUNT = 158`, verified in G1-b by reading `Mechanics.kt`), not 169. Sources, golden test and `PORT_MAP.md` are generated and must not be hand-edited. |
| `:core:compat` | `kotlin("jvm")`, no Android classes | Policy core skeleton for the compatibility work: `DeviceFacts` / `DecodeFacts` / `ThermalFacts` / `ThermalStatus`, `PlaybackBudget` / `ProfilePolicy` / `ConservativeProfilePolicy`. Depends on `:core:mechanics` so it reads `Mechanics.Probe.fallback_*` and `Mechanics.Conformance.api_min/api_max` symbolically. 5 unit tests. |
| `:app` | `com.android.application` + `kotlin("android")` + compose plugin | **Historical t1 row (superseded).** `:app` exists and is no longer a `BasicText` shell: it contains the capability probe, encrypted profile, gated Compose-for-TV UI, Media3 playback controller/service and the Live/EPG ingestion path. Current map: [STATE.md](STATE.md) and [README.md](../README.md). `minSdk 21`, `compileSdk/targetSdk 36`, flavors `base`/`full`. |

`:core:compat` skeleton laws, pinned by `ProfilePolicyTest`: an unmeasured decoder limit falls
back to the mechanics contract's 1080p30 profile (never an invented 4K/6K ceiling), tunneled
playback is off unless the probe proves it (`Mechanics.Probe.tunnel_default_enabled` is false),
and the API range comes from `Mechanics.Conformance`. The real probe, encrypted profile, RAM /
thermal budget and probe-gated quirks are implemented in `:core:compat` by the compatibility
task; this skeleton only has to be honest and compile.

## Exact commands and results

All commands were run from the workspace root
`C:\Users\HFRC\Documents\Craft Anything\ott-navigator-1-6-9-4-1`.

### 1. SDK 36 install (no deviation)

```
& "C:\Users\HFRC\AppData\Local\Android\Sdk\cmdline-tools\latest\bin\sdkmanager.bat" `
    --sdk_root="C:\Users\HFRC\AppData\Local\Android\Sdk" `
    "platforms;android-36" "build-tools;36.0.0"
```

`EXIT=0`. The log ends with `Installing Android SDK Platform 36` ... `[100%] Unzipping... android-36/uiautomator`
and the SDK now has `platforms/android-34, android-36` and `build-tools/34.0.0, 35.0.0, 36.0.0`.
No fallback to API 34 was needed.

### 2. Wrapper on Gradle 8.11.1

`app/port/gradle/wrapper/gradle-wrapper.properties` was changed from `gradle-8.7-bin.zip` to
`gradle-8.11.1-bin.zip` (and `networkTimeout` raised to 120000 for the distribution download).

```
.\app\port\gradlew.bat -p app\port --version
```

`EXIT=0`: `Gradle 8.11.1`, `Launcher JVM: 17.0.10`.

### 3. Mechanics golden suite (still green)

```
.\app\port\gradlew.bat -p app\port :core:mechanics:cleanTest :core:mechanics:test
```

`EXIT=0`, `BUILD SUCCESSFUL in 18s`, tests executed (not up-to-date):
`MechanicsGoldenTest 171 tests / 0 failures / 26 skipped`, `FeatureInventoryTest 14 / 0`,
`ArchitectureTest 3 / 0` -> **188 tests, 0 failures**.

### 4. Compat policy tests

```
.\app\port\gradlew.bat -p app\port :core:compat:test
```

`EXIT=0`, `BUILD SUCCESSFUL in 9s`, `ProfilePolicyTest 5 tests / 0 failures / 0 skipped`.

### 5. The APK

```
.\app\port\gradlew.bat -p app\port :app:assembleDebug
```

`EXIT=0`, `BUILD SUCCESSFUL in 4m 29s`, 37 actionable tasks (27 executed).

APK: `app/port/app/build/outputs/apk/debug/app-debug.apk`
size `11072013` bytes, `sha256 = 4C3A3377F5269EB5521C1213D3F7214E238D97171E09CBE9C55B483BAC40CDB6`.

`aapt2 dump badging` (build-tools 36.0.0) of that APK:

```
package: name='com.hfrc.ottnavigator.uhdextreme' versionCode='1' versionName='0.1.0-phase1'
         compileSdkVersion='36' compileSdkVersionCodename='16'
minSdkVersion:'21'
targetSdkVersion:'36'
application-label:'OTT Navigator UHD Extreme'
launchable-activity: name='com.hfrc.ottnavigator.uhdextreme.MainActivity'
leanback-launchable-activity: name='com.hfrc.ottnavigator.uhdextreme.MainActivity' banner=''
  uses-feature-not-required: name='android.hardware.touchscreen'
  uses-feature-not-required: name='android.software.leanback'
  uses-feature: name='android.hardware.screen.landscape'
```

### 6. No-GMS audit (artifact level, not just Gradle level)

```
.\app\port\gradlew.bat -p app\port :app:dependencies --configuration debugRuntimeClasspath
```

`EXIT=0`; top-level coordinates are exactly `project :core:compat`, `androidx.tv:tv-material:1.0.0`,
`androidx.activity:activity-compose:1.9.3`, Compose 1.6.8 (`ui`/`foundation`/`runtime`), Media3
1.4.1 (four artifacts), `androidx.security:security-crypto:1.1.0-alpha06` and `kotlin-stdlib:2.1.20` -
and no GMS-family coordinate.

The APK itself was also unzipped and every `classes*.dex` searched for the strings
`com/google/android/gms`, `com/google/firebase`, `com/google/android/cast`, `com/android/billingclient`:
**all four absent** (`classes.dex`, `classes2.dex` ... `classes6.dex` scanned).

## Deviation: `androidx.tv:tv-foundation:1.0.0` dropped (minSdk 23)

The spec for this task listed `tv-material` **and** `tv-foundation` 1.0.0. The first
`:app:assembleDebug` attempt failed in `:app:processDebugMainManifest`:

```
uses-sdk:minSdkVersion 21 cannot be smaller than version 23 declared in library
[androidx.tv:tv-foundation:1.0.0] ...\transformed\tv-foundation-1.0.0\AndroidManifest.xml
as the library might be using APIs not available in 21
Manifest merger failed : uses-sdk:minSdkVersion 21 cannot be smaller than version 23 ...
BUILD FAILED in 3m 51s
```

Checked against the cached metadata (and re-verified independently):

- `androidx.tv:tv-material:1.0.0` AAR manifest `minSdkVersion=21`, and its `.module` does **not**
  depend on tv-foundation (only Compose 1.6.8 artifacts, annotation, profileinstaller,
  kotlin-stdlib). So dropping tv-foundation leaves no transitive landmine.
- `androidx.tv:tv-foundation:1.0.0` AAR manifest `minSdkVersion=23` - the only offending artifact.
- `androidx.security:security-crypto:1.1.0-alpha06` AAR manifest `minSdkVersion=21`.

Decision: `:app` uses **tv-material 1.0.0 only**. `minSdk` stays **21** (the product supports
generic Android API 21-36); `tools:overrideLibrary` was **not** used because forcing a minSdk-23
library onto API 21/22 would trade a build error for a runtime crash. Consequence: tv-foundation-only
helpers (e.g. its TV lazy-list / focus helpers) are not used; D-pad focus comes from Compose
foundation primitives plus tv-material components. If tv-foundation ever ships a minSdk-21
release, it can be added back with one line.

The other version choice is deliberate and was watched: tv-material 1.0.0 pins Compose 1.6.8 while
the Compose compiler plugin is 2.1.20. `:app:compileDebugKotlin` and `:app:assembleDebug` both
succeeded, so no Compose runtime-version bump was needed.

## Host issue: stale Gradle/Kotlin daemon locked the mechanics build

Symptom (reproduced by the Lead, then here): `:core:mechanics:test` failed with
`Could not delete .../core/mechanics/build/kotlin/compileKotlin/cacheable/last-build.bin` while two
Gradle/Kotlin daemons from an earlier run (PIDs started 01:29 and 01:31) were still alive.

Fix applied (no sources or tracked files touched; `build/` is git-ignored):

```
# targeted: the 01:29/01:31 daemon pair was idle, a live build from another agent was left alone
Stop-Process -Id 32120,34940 -Force
Remove-Item app\port\core\mechanics\build\kotlin -Recurse -Force
```

`gradlew --stop` is the equivalent when no other build is running: it stops every daemon for that
Gradle version, including a teammate's in-flight build, so a targeted stop was preferred here.
After the cleanup `:core:mechanics:test` ran green (section 3). `--no-daemon` is the fallback if the
deletion ever fails again.

## Shell / manifest verification (t4)

The `:app` shell was extended from the t1 minimum to the Fire OS / Leanback contract, and the
built APK is checked against that contract by `scripts/verify_manifest.ps1`, which writes
`docs/manifest-verify.txt` (regenerated 2026-12-10T02:42:30-05:00: **27/27 checks PASS**, exit 0).
Verifier entry points: package `com.hfrc.ottnavigator.uhdextreme`, activity
`com.hfrc.ottnavigator.uhdextreme/.MainActivity`, service
`com.hfrc.ottnavigator.uhdextreme/.PlaybackService`.

| Contract item | Implemented as | Built-APK evidence (`aapt2`) |
|---|---|---|
| Both entry points | two separate intent filters: `MAIN`+`LAUNCHER` and `MAIN`+`LEANBACK_LAUNCHER` | `launchable-activity` and `leanback-launchable-activity` both present; `MAIN` x2, `LAUNCHER` x1, `LEANBACK_LAUNCHER` x1 in `xmltree` |
| 320x180 banner | `android:banner="@drawable/tv_banner"` on application and activity; source `res/drawable-xhdpi/tv_banner.png` (8,290 bytes, sha256 `8E46558D465BFDB5872A78CD81D3AEF103B172A0E8E9AE62EF7395BC6D0183EC`) | packaged as `res/drawable-xhdpi-v4/tv_banner.png`, byte-identical; `verify_banner.py` PASS: exactly 320x180, 869 colours, 14.2% non-background pixels, 3,967 bright pixels in the text band, legible "UHD EXTREME" |
| TV not required | `uses-feature leanback/hardware.touchscreen/software.picture_in_picture required=false`, `android.hardware.wifi required=false` | `uses-feature-not-required` for all four; implied `android.hardware.screen.landscape` |
| Landscape, config-stable | `screenOrientation="landscape"`, `configChanges="orientation|screenSize|keyboardHidden|uiMode"`, `resizeableActivity="true"`, `supportsPictureInPicture="true"` | `screenOrientation=0`, `configChanges=0x000006a0`, `resizeableActivity=true`, `supportsPictureInPicture=true` |
| Playback foreground service | `PlaybackService` (shell class, Media3 body is the application task's) with `foregroundServiceType="mediaPlayback"`; permissions `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS`, plus `INTERNET` | service declared, `foregroundServiceType=0x00000002` (mediaPlayback); all four `uses-permission` entries present |
| Cleartext only for fixtures | `android:networkSecurityConfig="@xml/network_security_config"`; main config `cleartextTrafficPermitted=false` except loopback/`10.0.2.2`; `src/debug` overlay adds only the documented harness host `192.168.1.3` (from `docs/devices/evidence/logs/lan-probes-20261210T021726.txt`) | manifest carries the config; debug/resource merge verified by build; release config has no LAN exception, so this is not general cleartext |
| No GMS family | no GMS/Play/Firebase/Cast/Billing coordinates | `audit_no_gms.ps1` PASS on three levels: resolved `debugRuntimeClasspath`, 34-35 source files, and all 6 `classes*.dex` in the APK |

Commands and results (cwd = workspace root):

```
python app\port\scripts\gen_banner.py                 -> exit 0 (banner written, 320x180)
python app\port\scripts\verify_banner.py              -> exit 0 (PASS, 320x180 non-blank, text legible)
.\app\port\gradlew.bat -p app\port :app:assembleDebug -> exit 0 (BUILD SUCCESSFUL in 33s after the manifest change)
pwsh -File app\port\scripts\verify_manifest.ps1       -> exit 0 (27/27 PASS, writes docs/manifest-verify.txt)
pwsh -File app\port\scripts\audit_no_gms.ps1          -> exit 0 (AUDIT PASS)
```

Artifact note: the APK was subsequently rebuilt by concurrent application/compat work, so the
current artifact is **11,504,212 bytes, sha256
`8AD6997DC31BC0C0D07D3EEA5FD5D4750A7E19ADBA6350A8D972BFC3A51B36F9`** (see `manifest-verify.txt`).
The size/sha256 in the t1 section above are the t1 build's, kept as history.

## Notes for the next tasks

- `t4` is done: the manifest, banner, cleartext policy and playback service declaration are in
  place and verified against the built APK (`docs/manifest-verify.txt`). `ACCESS_WIFI_STATE` is
  paired with `android.hardware.wifi required=false`, so the feature is no longer implied required.
  The debug fixture allowlist pins `192.168.1.3`; if the harness host changes, add one `<domain>`
  line to `app/src/debug/res/xml/network_security_config.xml` (or use `adb reverse`, which maps to
  the always-allowed `127.0.0.1`).
- `t5`/`t8`-`t10` (device evidence) install the base debug APK at
  `app/port/app/build/outputs/apk/base/debug/app-base-arm64-v8a-debug.apk` (build with
  `:app:assembleBaseDebug`; the `full` flavor builds to `apk/full/debug/`) and launch
  `com.hfrc.ottnavigator.uhdextreme/.MainActivity`; the leanback launcher entry carries the
  banner. Since the t13 flavors the pre-flavor `apk/debug/app-debug.apk` path no longer exists -
  see the t13 append for the full list. No device was online while this was verified, so nothing
  here is an on-device claim.
- `t6` owns the real `:core:compat` policy. The skeleton's `ConservativeProfilePolicy`,
  `PlaybackBudget` and `DeviceFacts` are the seam it fills; its test file states the laws it must
  keep.
- Device install / cold start / playback evidence was **not** produced here: no ADB device was
  online during this build. That is the device-verifier's gate, not a build result.
- `docs/QA_REPORT.md` remains a phase-1 historical snapshot and is not current status.
  `README.md` was corrected by G1-b and now points to `docs/STATE.md`; `BUILD.md` is an
  append-only build log whose authoritative clean-build record is the t43 append.

---

# Append 2026-12-10 (t14): native toolchain - NDK r27d, CMake 3.31.6, Ninja 1.13.2, MSYS2

Everything below was executed on this host on 2026-12-10. No app or Kotlin source was
touched: `:app` still has no `externalNativeBuild`, and FFmpeg/mpv were **not** built
(that is t19). Full detail, traps and per-file description: `app/port/native/README.md`.

## Installed

| Piece | Version | Path |
|---|---|---|
| Android NDK | **27.3.13750724** = release **r27d** | `%LOCALAPPDATA%\Android\Sdk\ndk\27.3.13750724` |
| NDK clang / LLD | **18.0.4** (`Android (13691557, based on r522817d)`) / `LLD 18.0.4` | `<NDK>\toolchains\llvm\prebuilt\windows-x86_64\bin` |
| CMake | **3.31.6** (SDK package `cmake;3.31.6`) | `%LOCALAPPDATA%\Android\Sdk\cmake\3.31.6\bin\cmake.exe` |
| Ninja | **1.13.2** (winget `Ninja-build.Ninja`) | `%LOCALAPPDATA%\Microsoft\WinGet\Links\ninja.exe` |
| MSYS2 | **20260927**, bash **5.3.20(1)-release (x86_64-pc-cygwin)** | `C:\msys64` |
| Python | 3.12.10 | `%LOCALAPPDATA%\Programs\Python\Python312\python.exe` |

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\cmdline-tools\latest\bin\sdkmanager.bat" --install "ndk;27.3.13750724" "cmake;3.31.6"   # EXIT=0
winget install --id Ninja-build.Ninja --exact --accept-package-agreements --accept-source-agreements --disable-interactivity --silent   # EXIT=0
winget install --id MSYS2.MSYS2       --exact --accept-package-agreements --accept-source-agreements --disable-interactivity --silent   # EXIT=0
```

Two host traps, both hit and fixed here: winget's Ninja alias was announced but
`...\WinGet\Links\ninja.exe` did not exist (the package binary was copied into `Links`
so `ninja` resolves in fresh shells), and the `bash` already on `PATH` is
`C:\Windows\System32\bash.exe` - the **WSL** launcher, not MSYS2. `check_env.ps1`
therefore resolves `C:\msys64\usr\bin\bash.exe` explicitly and never takes System32 bash.

## Disk (C:, 475 GB total)

| Measured | Free |
|---|---|
| Before t14 | **8.73 GB** |
| Right after NDK + CMake + MSYS2 + Ninja | **5.96 GB** |
| After the verification builds (02:52 local) | **5.20 GB** |
| Last observed while writing this (02:56 local) | **5.41 GB** |

Free space is shared with the rest of the team's Gradle/APK builds, so the last two
numbers move both ways; only the first two are attributable to t14.

t14's own footprint is **2.77 GB**: NDK **2251.7 MB**, SDK cmake **46.4 MB**, MSYS2
**269.7 MB**, ninja **0.6 MB**. The further `-0.76 GB` between the install finishing and
the verification builds is concurrent work on the shared host (Gradle/APK builds), not
this task. The `android-ndk-r27d-windows.zip` download (~700 MB) is deleted by `sdkmanager`
when it finishes - confirmed gone. **No emulator and no system image were installed.**

## Gate: `app/port/tools/native/check_env.ps1`

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File app/port/tools/native/check_env.ps1 -Json app/port/native/logs/check_env.json
# EXIT=0  -> "RESULT: OK - all 10 required tool(s) present and versioned."
```

It prints the resolved path and the **real** version of NDK clang, `llvm-readelf`,
`llvm-nm`, `llvm-strip`, `ld.lld`, cmake, ninja, MSYS2 bash, python, plus a live
`msys2->ndk bridge` row (`aarch64 -> AArch64`), the SDK/NDK/MSYS2 roots and free disk,
and exits `1` if any required row is missing. `-Strict` also requires the optional rows
(`make`, `pkg-config`, `nasm`, `yasm`, `perl`, `git`) - currently `make`, `pkg-config`,
`nasm`, `yasm` and `perl` are **missing on purpose** (see below).

The gate is known to fail correctly, not just to pass: before the NDK finished
installing the same script exited `1` with five missing required rows (`clang`,
`llvm-readelf`, `llvm-nm`, `llvm-strip`, `ld.lld`); `-Strict` exits `1` today (the
optional build tools below); `-Quiet` exits `0` silently; and it also runs under
PowerShell 7 (`pwsh -NoProfile -File ...` -> exit 0), not just Windows PowerShell 5.1.

## Hello-world .so, per ABI and per build path (all EXIT=0)

| Mode | ABI | `llvm-readelf -h` Machine | Bytes | sha256 |
|---|---|---|---|---|
| direct NDK clang | arm64-v8a | **AArch64** | 5584 | `A354442E343C543A4D0A3902AE9A6DF81DDBB6E70B7B79A885A43ED337CFC495` |
| direct NDK clang | x86_64 | **Advanced Micro Devices X86-64** | 5224 | `EE4C11C64E32697FF2ED20B2B540BC721173B7B82AD71CADCF9323B79C35C6FD` |
| NDK CMake toolchain + Ninja | arm64-v8a | **AArch64** | 7512 | `D0006B915ACAF706E91B8332143897D89562C257BE781382927EF240B3728B79` |
| NDK CMake toolchain + Ninja | x86_64 | **Advanced Micro Devices X86-64** | 6784 | `6517A9D6085AD729419790BB546B77B7F44683EDAB9878C012408D1DCFE0BA93` |
| MSYS2 -> NDK (bash) | arm64-v8a | **AArch64** | 5584 | `A354442E...7CFC495` (byte-identical to direct clang) |
| MSYS2 -> NDK (bash) | x86_64 | **Advanced Micro Devices X86-64** | 5224 | `EE4C11C6...C35C6FD` (byte-identical to direct clang) |

```
powershell -NoProfile -ExecutionPolicy Bypass -File app/port/native/build-helloworld.ps1            # EXIT=0
powershell -NoProfile -ExecutionPolicy Bypass -File app/port/native/build-helloworld.ps1 -UseCMake  # EXIT=0
C:\msys64\usr\bin\bash.exe -lc "bash app/port/native/build-helloworld.sh arm64-v8a 21"              # EXIT=0
C:\msys64\usr\bin\bash.exe -lc "bash app/port/native/build-helloworld.sh x86_64 21"                 # EXIT=0
```

The arm64 artifact is a real Android shared object, not a Windows DLL that slipped
through: magic `7f 45 4c 46` (**ELF**, not `MZ`), `e_machine = 0x00b7` (183,
`EM_AARCH64`), `Type: DYN`, `NEEDED libdl.so` + `NEEDED libc.so` (bionic), undefined
symbols only `__cxa_atexit@LIBC` / `__cxa_finalize@LIBC`, exports
`hello_world_add`/`hello_world_abi`/`hello_world_marker`. CMake reports `Clang 18.0.4`,
`ANDROID_ABI=arm64-v8a`, `ANDROID_PLATFORM=android-21`, `CMAKE_GENERATOR=Ninja`.

## MSYS2 import of the NDK environment

`app/port/native/ndk-env.sh` is the import: `source app/port/native/ndk-env.sh arm64-v8a 21`
exports `NDK`, `TOOLCHAIN`, `TARGET=aarch64-linux-android21`, `CC/CXX`, the LLVM
binutils (`AR`, `RANLIB`, `STRIP`, `NM`, `READELF`, `OBJCOPY`), `CFLAGS`/`CXXFLAGS`
starting with `-target <TARGET> -D__ANDROID_API__=21`, `LDFLAGS=-fuse-ld=lld
-Wl,--build-id=sha1`, and prepends `<NDK>/toolchains/llvm/prebuilt/windows-x86_64/bin`
to `PATH`. Without the explicit `-target`, NDK `clang.exe` defaults to the host
`x86_64-w64-windows-gnu` and would emit a Windows DLL.

**Trap for t19:** never export `MSYS2_ARG_CONV_EXCL='*'`/`MSYS_NO_PATHCONV=1` in the
FFmpeg build shell. With argument conversion disabled, native `clang.exe` receives
`/c/Users/.../hello.c` verbatim and fails with `clang: error: no such file or
directory: ...` / `clang: error: no input files` - reproduced here before the bridge
was proven green.

## Left for t19 (blocking, stated instead of hidden)

MSYS2 base has no `make`, `nasm`, `yasm` or `pkg-config`, and this task's acceptance
did not require them, so they were not downloaded (disk is the scarce resource here).
t19 must run first:

```bash
pacman -Syu --noconfirm
pacman -S --noconfirm --needed make nasm yasm pkg-config diffutils
```

then `check_env.ps1 -Strict` must be green before FFmpeg's `configure` is attempted.
For the arm64-v8a target, `nasm`/`yasm` are not needed (FFmpeg's x86 assembly is
skipped); they matter only if an x86/x86_64 build is attempted.

## Changed paths (this append)

`app/port/native/` (new: `README.md`, `.gitignore`, `ndk-env.sh`,
`build-helloworld.sh`, `build-helloworld.ps1`, `helloworld/jni/hello.c`,
`helloworld/CMakeLists.txt`, plus git-ignored `build/` and `logs/`) and
`app/port/tools/native/check_env.ps1` (new), plus this section of `docs/BUILD.md`.
No app/Kotlin source, no Gradle file and no `.gitignore` outside `native/` was touched.

---

# Append 2026-12-10 (t13): build wiring - 12 modules, base/full flavors, ABI splits, R8, size gate

Executed on this host. Placeholder modules only: no module logic, no `externalNativeBuild`, no GMS
artifact. `:core:mechanics` sources untouched and still green (188 tests, 0 failures). The t14
append below/above is unaffected: no Kotlin source and no module internals were changed.

## Modules wired in `settings.gradle.kts`

| Module | Plugin | Package | Placeholder file |
|---|---|---|---|
| `:core:player` | `kotlin("jvm")` | `com.hfrc.ottnavigator.uhdextreme.player` | `PlayerContracts.kt` |
| `:core:modules` | `kotlin("jvm")` | `...uhdextreme.modules` | `ModuleRegistry.kt` |
| `:qoe:api` | `kotlin("jvm")` | `...uhdextreme.qoe.api` | `QoeApi.kt` |
| `:core:net` | `com.android.library` | `...uhdextreme.net` | `NetModule.kt` |
| `:player:media3` | `com.android.library` | `...player.media3` | `Media3PlayerModule.kt` |
| `:player:mpv` | `com.android.library` | `...player.mpv` | `MpvPlayerModule.kt` |
| `:qoe:otel` | `com.android.library` | `...qoe.otel` | `OtelQoeSink.kt` |
| `:qoe:conviva` | `com.android.library` | `...qoe.conviva` | `ConvivaQoeSink.kt` |
| `:module:shaders` | `com.android.library` | `...module.shaders` | `ShadersModule.kt` |
| `:module:vvc` | `com.android.library` | `...module.vvc` | `VvcModule.kt` |
| `:module:lua` | `com.android.library` | `...module.lua` | `LuaModule.kt` |
| `:module:ll` | `com.android.library` | `...module.ll` | `LlModule.kt` |

JVM modules: `kotlin("jvm")` + `jvmToolchain(17)`. Android libraries: `com.android.library`,
`namespace` = package, `compileSdk 36`, `minSdk 21`, Java/Kotlin target 17, one-line `<manifest />`.
No module has dependencies yet (placeholders). `:app` links every common module, and the `full`
flavor adds `:player:mpv` + `:qoe:conviva`.

## Flavors, ABI splits and R8

- `flavorDimensions += "modules"`; `base` and `full`; same `applicationId`, versionName suffixes
  `-base` / `-full`.
- `splits.abi`: `arm64-v8a`, `armeabi-v7a`, `x86_64`, `isUniversalApk = false`. AGP emits **three
  APKs per variant even with no native libraries yet** - names
  `app-<flavor>-<abi>-<buildType>.apk` in `app/build/outputs/apk/<flavor>/<buildType>/`.
- debug: `isMinifyEnabled = false`, `isShrinkResources = false` (stack traces stay readable for the
  device harness).
- release: `isMinifyEnabled = true` + `isShrinkResources = true`, `proguard-android-optimize.txt` +
  `app/proguard-rules.pro` (placeholder: zero keep rules, no GMS suppressions).
- Release APKs are **unsigned** (no `signingConfig` yet, that is a distribution task).
- R8 evidence: `app/build/outputs/mapping/baseRelease/mapping.txt` 10,024,605 B, `usage.txt`
  2,685,834 B, `seeds.txt` 84,194 B; release `classes.dex` 1,017,152 B against an 11.1 MB debug APK;
  the banner survived resource shrinking (packaged as `res/9n.png`, re-verified 320x180 non-blank,
  same pixel statistics).

## Commands and exit codes (cwd = workspace root)

```
.\app\port\gradlew.bat -p app\port :app:assembleBaseDebug :app:assembleFullDebug :app:assembleBaseRelease
  -> exit 0  BUILD SUCCESSFUL in 7m 28s, 519 actionable tasks: 350 executed, 169 up-to-date

.\app\port\gradlew.bat -p app\port :core:mechanics:test
  -> exit 0  188 tests, 0 failures (171 + 14 + 3, 26 skipped)

pwsh -File app\port\tools\check_apk_size.ps1 -SkipBuild
  -> exit 0  SIZE GATE PASS: 3 base-release APK(s), all <= 45 MiB

pwsh -File app\port\tools\check_apk_size.ps1
  -> exit 0  builds :app:assembleBaseRelease then gates (same PASS)

pwsh -File app\port\scripts\audit_no_gms.ps1
  -> exit 0  AUDIT PASS: both flavor graphs, 69 source files, base+full dex
```

Flavor isolation proof: `:app:dependencies --configuration baseDebugRuntimeClasspath` has **0**
matches for `player:mpv` / `qoe:conviva`; `fullDebugRuntimeClasspath` lists both.

## APK paths and sizes

| APK | bytes | MiB |
|---|---|---|
| `app/build/outputs/apk/base/debug/app-base-arm64-v8a-debug.apk` | 11,122,532 | 10.61 |
| `app/build/outputs/apk/base/debug/app-base-armeabi-v7a-debug.apk` | 11,122,532 | 10.61 |
| `app/build/outputs/apk/base/debug/app-base-x86_64-debug.apk` | 11,122,532 | 10.61 |
| `app/build/outputs/apk/full/debug/app-full-arm64-v8a-debug.apk` | 11,122,859 | 10.61 |
| `app/build/outputs/apk/full/debug/app-full-armeabi-v7a-debug.apk` | 11,122,859 | 10.61 |
| `app/build/outputs/apk/full/debug/app-full-x86_64-debug.apk` | 11,122,859 | 10.61 |
| `app/build/outputs/apk/base/release/app-base-arm64-v8a-release-unsigned.apk` | 606,739 | 0.58 |
| `app/build/outputs/apk/base/release/app-base-armeabi-v7a-release-unsigned.apk` | 606,739 | 0.58 |
| `app/build/outputs/apk/base/release/app-base-x86_64-release-unsigned.apk` | 606,739 | 0.58 |

The base-release gate is 45 MiB per ABI; the measured 0.58 MiB leaves a large budget for the real
Media3/native payload. The pre-flavor `app/build/outputs/apk/debug/` directory was removed (stale
artifact); the device harness must use the flavor paths above.

Post-flavor re-verification: `pwsh -File app\port\scripts\verify_manifest.ps1` -> exit 0,
**27/27 shell checks PASS** against `app-base-arm64-v8a-debug.apk` (11,122,532 bytes, sha256
`C20F03FBDC125EC0BF55E7A3A7C09B6E3E16272DDF9A4495AACD8E85625DDCE9`), regenerating
`docs/manifest-verify.txt`. The t4 manifest/banner/cleartext contract survives the flavor and ABI
wiring unchanged.

## Placeholder gaps later tasks must fill

- **Native**: `:player:mpv`, `:module:vvc`, `:module:ll` have no `externalNativeBuild` and no
  `.so`; AGP therefore splits APKs with an empty native payload today. NDK r27d/CMake/Ninja exist
  (t14), but wiring them into these modules (and packaging per-ABI libs) is a later task. Do not
  add `externalNativeBuild` to `:app` - it stays NDK-free by design.
- **Binary artifacts**: ffmpeg/libmpv binaries and the Conviva SDK are not added; `:qoe:conviva`
  and `:player:mpv` are dependency-free placeholders.
- **Signing**: release APKs are unsigned; add a `signingConfig` before any distribution gate.
- **Device harness path**: `scripts/device/common.ps1` still defaults to
  `app/build/outputs/apk/debug/app-debug.apk` and `install.ps1` still documents
  `:app:assembleDebug`. Its owner (t5) must switch to
  `app/build/outputs/apk/base/debug/app-base-arm64-v8a-debug.apk` + `:app:assembleBaseDebug`
  (or pass `-ApkPath`). The command `:app:assembleDebug` no longer exists.
- **Contracts**: `:core:player`, `:core:modules`, `:qoe:api` are identity-only placeholders; the
  real APIs belong to their owning tasks.

## Changed paths (this append)

`app/port/settings.gradle.kts`, `app/port/build.gradle.kts`, `app/port/app/build.gradle.kts`,
`app/port/app/proguard-rules.pro`, the 12 new module directories (`build.gradle.kts`,
`src/main/kotlin/...` placeholder, plus `<manifest />` for the 9 Android libraries),
`app/port/tools/check_apk_size.ps1`, `app/port/scripts/audit_no_gms.ps1`,
`app/port/scripts/verify_manifest.ps1`, and this section of `docs/BUILD.md`.
No `:core:mechanics` source, no `:core:compat` source and no manifest/banner file was changed.

---

# Append 2026-12-10 (t36): GMS audit - artifact ban kept, one capability-detection literal allowlisted

Ruling applied (t7 finding #1): the GMS prohibition is about **artifacts and dependencies**, not
about the app's own capability-detection string. `AndroidCapabilityProbe.detectGms()` must query
PackageManager with `com.google.android.gms` to produce the Fire TV quirk's confirmation
`gms_available=false`; a blanket source-text ban made that impossible and would be gamed by
obfuscation anyway.

`app/port/scripts/audit_no_gms.ps1` now has three levels, in order of authority:

| level | what is scanned | detection allowlist applies? |
|---|---|---|
| 1. Gradle dependency graph | `baseDebugRuntimeClasspath` + `fullDebugRuntimeClasspath`; any GMS/Play/Firebase/Cast/Billing coordinate fails | **no** |
| 2. Built APK `classes*.dex` | one debug APK per flavor (ABI splits share dex); any GMS-family package string fails | **no** |
| 3. Source tree (best-effort guard) | imports, class references, Gradle coordinates, manifest components fail; exactly one detection line is reported as allowlist | only the entry below |

Detection allowlist (exactly one entry, file + anchored line pattern):

```
app/src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/probe/AndroidCapabilityProbe.kt:463
  const val GMS_PACKAGE: String = "com.google.android.gms"
  reason: PackageManager presence probe (GMS_PACKAGE -> getPackageInfo) behind the Fire TV quirk
          confirmation gms_available=false
```

The allowlist is anchored to the `const val GMS_PACKAGE` declaration line in that exact file, so a
second literal in the same file, an import, a class reference, a Gradle coordinate, or a manifest
component still fails. The source pattern now also names the GMS/Play class names
(`GoogleApiAvailability`, `GoogleApiClient`, `GoogleSignInClient`), Play Core
(`com.google.android.play`), Firebase (`FirebaseApp`/`FirebaseAnalytics`/`FirebaseMessaging`) and
`BillingClient`, so an import/call is caught even without the package literal.

Self-test: `app/port/scripts/selftest_audit_no_gms.ps1` creates two negative fixtures (a Kotlin
file importing `com.google.android.gms.common.GoogleApiAvailability`, and a Gradle file with a fake
`com.google.android.gms:play-services-base` coordinate), runs the audit in a child process, asserts
exit 1 with both fixtures named, removes them in a `finally` block, then asserts exit 0 and the
allowlist site. Recorded runs (2026-12-10):

```
pwsh -File app\port\scripts\audit_no_gms.ps1 -SkipGradle -SkipApk  -> exit 0 (current tree, source level)
  detection allowlist: 1 site
    ALLOW app/src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/probe/AndroidCapabilityProbe.kt:463
          [const val GMS_PACKAGE: String = "com.google.android.gms"]

pwsh -File app\port\scripts\selftest_audit_no_gms.ps1             -> exit 0 (SELF-TEST PASS)
  negative run (with fixtures): exit 1, 3 findings
    __gms_audit_selftest__.gradle.kts:3: implementation("com.google.android.gms:play-services-base:18.5.0")
    ...\__gms_audit_selftest__.kt:4: import com.google.android.gms.common.GoogleApiAvailability
    ...\__gms_audit_selftest__.kt:6: GoogleApiAvailability::class.java.name
  fixtures removed: 2 created, 0 left
  clean run (fixtures removed): exit 0, allowlist site reported

pwsh -File app\port\scripts\audit_no_gms.ps1                      -> exit 0 (full audit)
  both flavor graphs: PASS; source: PASS, 166 files, 1 allowlisted site;
  APK dex: PASS for app-base-arm64-v8a-debug.apk and app-full-arm64-v8a-debug.apk (12 dex entries each)
```

No GMS dependency, artifact, manifest component or dex class was added; the only change is the
audit rule (plus this announcement). Changed paths: `app/port/scripts/audit_no_gms.ps1`,
`app/port/scripts/selftest_audit_no_gms.ps1`, and this section of `docs/BUILD.md`.

---

# Append 2026-12-10 (t43): G1 clean build

## G1 clean build

Rama `fix/playback`, HEAD `d7d15c6a3b5e4e901861da781a96f589ee229c69` (= `origin/fix/playback`),
árbol limpio al empezar. Build **desde limpio real**: la tarea `clean` del invocador agregado limpió
**todos** los subproyectos; el log muestra `:app:clean`, `:core:*:clean`, `:player:*:clean`,
`:qoe:*:clean` y `:module:*:clean`.

### 1. Comando prescrito (wrapper serializado)

```
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks "clean :app:assembleBaseDebug :app:assembleFullDebug" -ExtraArguments "--console=plain"
-> exit 0, BUILD SUCCESSFUL in 4m 51s (293.5 s), 257 actionable tasks: 257 executed (ninguna UP-TO-DATE)
log: app/port/docs/devices/evidence/logs/g1-prescribed-clean-build-20261210T135203.log
```

### 2. APKs (6 = base|full × 3 ABI)

| flavor | ABI | bytes | sha256 |
|---|---|---|---|
| base | arm64-v8a | 11.883.928 | `1C2AF10E5E73F9800B7724AB024CEE9396B4029D7AE92FC08B5A2B5D59F5743C` |
| base | armeabi-v7a | 11.883.928 | same |
| base | x86_64 | 11.883.928 | same |
| full | arm64-v8a | 11.893.303 | `C8BE73C05D8E706660B0967249C65C92A5ACAE6DA715CA69EED6204A6443E675` |
| full | armeabi-v7a | 11.893.303 | same |
| full | x86_64 | 11.893.303 | same |

Rutas: `app/port/app/build/outputs/apk/{base,full}/debug/app-<flavor>-<abi>-debug.apk`.
Las tres ABI de un flavor son byte-idénticas hoy porque todavía no hay `.so` empaquetadas.

`aapt2 dump badging` (build-tools 36.0.0) de **base arm64** y **full arm64**:

- package `com.hfrc.ottnavigator.uhdextreme`, versionName `0.1.0-phase1-base` / `-full`
- `minSdkVersion:'21'`, `targetSdkVersion:'36'`, `compileSdkVersion='36'`
- `application-debuggable` presente
- `launchable-activity` **y** `leanback-launchable-activity` = `com.hfrc.ottnavigator.uhdextreme.MainActivity`
- banner `res/drawable-xhdpi-v4/tv_banner.png` en aplicación y actividad leanback

Banner extraído del APK: `res/drawable-xhdpi-v4/tv_banner.png`, 8.290 B, sha256
`8E46558D465BFDB5872A78CD81D3AEF103B172A0E8E9AE62EF7395BC6D0183EC`, **320x180** y no vacío
(`verify_banner.py` PASS: 869 colores, 14,2 % de píxeles no-fondo, 3.967 píxeles brillantes en la
banda de texto). Evidencia completa: `docs/devices/evidence/logs/g1-apk-verify-20261210T135707.txt`.

### 3. Auditoría no-GMS (sin cambios en el código)

```
pwsh -NoProfile -File app/port/scripts/audit_no_gms.ps1
-> exit 0 (213,2 s)
```
PASS en `baseDebugRuntimeClasspath` y `fullDebugRuntimeClasspath`; PASS en árbol de fuentes
(237 ficheros, 1 site allowlisted: `AndroidCapabilityProbe.kt:463`); PASS en dex de
`app-base-arm64-v8a-debug.apk` y `app-full-arm64-v8a-debug.apk` (13 entradas dex cada uno, 0
cadenas GMS/Play/Firebase/Cast/Billing). Log:
`docs/devices/evidence/logs/g1-audit-20261210T135848.log`.

### 4. Size gate

Con el árbol realmente limpio no existe ningún APK release, así que
`pwsh -NoProfile -File app/port/tools/check_apk_size.ps1 -SkipBuild` devuelve **exit 1** con el
mensaje explícito `no base-release APK found under .../apk/base/release` (estado limpio, no fallo
de código; log `g1-sizegate-pre-20261210T135855.log`). Para tener un gate real se construyó el
release base con el mismo wrapper:

```
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":app:assembleBaseRelease" -ExtraArguments "--console=plain"
-> exit 0, BUILD SUCCESSFUL in 7m 44s (466,5 s), 291 actionable tasks
log: app/port/docs/devices/evidence/logs/g1-base-release-build-20261210T140226.log
```

`pwsh -NoProfile -File app/port/tools/check_apk_size.ps1 -SkipBuild` -> **exit 0**, `SIZE GATE PASS`:
3 APK base-release unsigned (`app-base-{arm64-v8a,armeabi-v7a,x86_64}-release-unsigned.apk`),
2.067.468 B = 1,97 MiB cada uno (≤45 MiB), sha256
`9CFD645B7141D840E87909F0B5B3043BC59C044C1345AACBE7E50BC23558ED64` (idéntico en las 3 ABI, sin
`.so`). Log: `docs/devices/evidence/logs/g1-sizegate-20261210T141021.log`.

### 5. Delta contra la matriz c201102 (hallazgo y lock nuevo)

`git diff --stat c201102..HEAD` = **solo docs** (`docs/ACCESS.md`, `docs/AUDIT.md`): el código del
APK no cambió. Aun así, el build limpio produce otros bytes:

| artefacto | c201102 (matriz previa) | G1 limpio | delta |
|---|---|---|---|
| base debug arm64 | 12.226.789 B `C840DAEC…` | 11.883.928 B `1C2AF10E…` | −342.861 B |
| full debug arm64 | 16.342.291 B `5119DA04…` | 11.893.303 B `C8BE73C0…` | −4.448.988 B |
| base release arm64 | 2.067.468 B `17602121…` | 2.067.468 B `9CFD645B…` | 0 B, otro hash |

Interpretación honesta: los APK **debug** de la matriz `c201102` no eran reproducibles desde un
árbol limpio (contenido incremental obsoleto; R8 lo eliminaba en release, por eso el tamaño release
coincide exactamente). Los hashes de `c201102` quedan como históricos: **el lock válido es el de
esta sección**, y solo para el artefacto exacto. Los bytes de release no son reproducibles bit a
bit entre ejecuciones (timestamps de zip/build), así que un hash lock debe fijarse por artefacto,
no por fuente.

### 6. Warnings y desviaciones

- 3 warnings de deprecación (no errores): `PlaybackService.kt:178`
  `Notification.Builder.addAction`; `PlaybackController.kt:591` constructor `AudioCapabilities` y
  `:596` `setAudioCapabilities`. No se tocó código para silenciarlos.
- **No hubo fixes**: base y full compilan limpio; no hay flavor ROTO que documentar.
- Nombres de task por flavors (no existe `:app:assembleDebug`): `:app:assembleBaseDebug`,
  `:app:assembleFullDebug`; el gate de tamaño usa `:app:assembleBaseRelease`.
- `compileSdk` no se ha tocado (36); no aplica `docs/TOOLCHAIN.md`.
- El release sigue **sin firma** (G7); el gate de tamaño no depende de la firma.

### 7. Recomendación para G2

Ejecutar la matriz de tests (738 ejecuciones) sobre este árbol limpio con
`scripts/gradle_locked.ps1`, y usar `app-base-arm64-v8a-debug.apk` (11.883.928 B, sha256
`1C2AF10E…`) como APK de referencia. `full` compila y no queda ROTO: solo difiere en los stubs de
mpv/Conviva. No reutilizar hashes de `c201102`.

Evidencia G1 (logs): `g1-prescribed-clean-build-20261210T135203.log`,
`g1-apk-verify-20261210T135707.txt`, `g1-audit-20261210T135848.log`,
`g1-sizegate-pre-20261210T135855.log`, `g1-base-release-build-20261210T140226.log`,
`g1-sizegate-20261210T141021.log` (todos bajo `app/port/docs/devices/evidence/logs/`).
