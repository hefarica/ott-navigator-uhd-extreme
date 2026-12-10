# Generic Android runtime — on-device acceptance: BLOCKED

- Target: `generic` — a physical Android phone/tablet over USB, or a working emulator
  (AVD `uhdextreme-api34` or nearest) covering the product range API 21–36.
- Host: `192.168.1.3` (Windows 10.0.26200), adb 36.0.2, Android SDK at
  `C:\Users\HFRC\AppData\Local\Android\Sdk`.
- Run started: `2026-12-10T04:32:20-05:00` (America/Bogota).
- **Verdict: BLOCKED. No runtime was available, so no acceptance criterion was
  executed. No PASS is claimed and no device value was invented.**

## What was tried (raw)

| check | raw result |
|---|---|
| `adb devices -l` (and after `adb kill-server`/`start-server`) | `List of devices attached` — empty both times |
| Windows USB/PnP scan (`Get-PnpDevice` matched against Android/ADB/MTP) | no Android/ADB/MTP device; only two `Apple iPhone` WPD entries with Status `Unknown` (not an Android runtime, not used) |
| `emulator.exe -version` | Android emulator 37.3.10.0 (build_id 16970787), installed |
| `emulator.exe -accel-check` | `WHPX(10.0.26200) is installed and usable.` (exit 0) — virtualization is not the blocker |
| `avdmanager list avd` | `Available Android Virtual Devices:` — none |
| `%USERPROFILE%\.android\avd` | empty |
| SDK packages | `emulator` present; `system-images` empty; platforms android-34/android-36; build-tools 34/35/36 |
| `emulator.exe -avd uhdextreme-api34 -no-window -no-audio` | exit 1: `ERROR | Unknown AVD name [uhdextreme-api34]`, `no file uhdextreme-api34.ini in $HOME\.android\avd` |
| disk C: free | **4.61 GB** |
| hypervisor | `HypervisorPresent=True`, `hvhost`/`vmcompute` Running, `WinHvPlatform.dll`/`WinHvEmulation.dll` present |
| `preflight.ps1 -Require generic -SkipConnect -ScanLan` | generic OFFLINE, LAN scan open 5555 NONE, exit 2, JSON `props:null` |

Evidence files in this folder:

- `runtime-probe-20261210T043220.txt` — every command above with its raw output.
- `preflight-20261210T043312.json` — preflight record: generic OFFLINE, `props:null`.
- `summary.md` — this BLOCKED report.

## Why it is blocked

- **No physical Android device:** adb sees nothing over USB or TCP; no Android USB
  interface exists on the host.
- **No emulator runtime:** the emulator binary and WHPX acceleration are present and
  usable, but there is no AVD and no system image (`system-images` is empty); booting
  `uhdextreme-api34` fails with `Unknown AVD name`.
- **Disk prevents standing one up:** C: has **4.61 GB free**. The last measured
  API 34 `aosp_atd` image unpacked an 8,203 MB `system.img` and drove free space from
  7.35 GB to 0.85 GB (see `app/port/docs/devices/README.md` §3.5); the team's rule is
  not to retry an emulator image while free space is under ~12 GB. No image was
  installed and no AVD was created for this run.

## Acceptance criteria — status

| # | criterion (from the task) | status | evidence / note |
|---|---|---|---|
| 1 | Generic target identity captured (API level, manufacturer, model, RAM total, ABI) from a phone/tablet or `uhdextreme-api34`; if no runtime, setup attempt + raw errors saved and criteria BLOCKED | **BLOCKED** (identity unavailable); setup/error branch satisfied | No runtime answered. `runtime-probe-*.txt` has adb/USB/emulator/AVD/disk/hypervisor raw output; `preflight-*.json` has generic OFFLINE with `props:null`. No value fabricated. |
| 2 | Install + cold start (`am start -W` Status: ok); probe output visible in the app and persisted; dumpsys captures saved | **BLOCKED** | Not executed: no runtime. No install, `am start`, dumpsys or probe output exists. |
| 3 | At least one continuous 2 h playback soak (TS; HLS if fast enough) with 60 s samples: RSS < 350 MB, 0 crash, 0 ANR; CSV + logcat saved | **BLOCKED** | Not executed: no runtime. No CSV/logcat exists; thresholds not evaluated. |
| 4 | Zap 30 quality/channel switches without crash/ANR/black screen; crash buffer empty; force-stop + relaunch settings intact | **BLOCKED** | Not executed: no runtime. |
| 5 | Touch and D-pad focus both work in the single UI tree; settings visibly disables at least one unsupported option with reason; a >=4 GB runtime declaring 4K/6K enables them, while 6K stays disabled on a 2 GB profile | **BLOCKED** | Not executed: no runtime. The 4K/6K gate assertion is therefore untested and unclaimed; no codec list or RAM value was read. |
| 6 | `summary.md` states PASS/BLOCKED per criterion with timestamps and commands; no fabricated values | **PASS (documentation only)** | This file; timestamps/commands come from the run; every device criterion is BLOCKED, never PASS. |

Device execution criteria: **0 PASS, 5 BLOCKED**; criterion 6 is the documentation-only PASS.

## Resume path 1 — physical phone/tablet (preferred)

1. On the phone/tablet: Settings → About → tap Build number 7× → Developer options →
   enable **USB debugging**.
2. Connect it to this PC with a data-capable USB cable; accept the "Allow USB
   debugging" prompt (authorize this computer).
3. Verify:
   ```
   adb devices -l        # expect "<serial>  device  ... model:<model>"
   adb shell getprop ro.product.cpu.abilist
   ```
4. Run the acceptance (it resolves the base-debug APK for the device ABI; x86_64 for
   an x86 emulator, arm64-v8a/armeabi-v7a for phones):
   ```
   pwsh -NoProfile -File app/port/scripts/device/preflight.ps1 -Require generic -ScanLan -EvidenceDir app/port/docs/devices/generic-android
   pwsh -NoProfile -File app/port/scripts/device/acceptance.ps1 -Target generic -Minutes 120 -Interval 60 -TsUrl http://192.168.1.3:18080/live.ts -HlsUrl http://192.168.1.3:18080/live.m3u8
   ```

## Resume path 2 — emulator (needs ~12 GB free)

```
# 1. free at least ~12 GB on C: first (current: 4.61 GB)
& "$env:LOCALAPPDATA\Android\Sdk\cmdline-tools\latest\bin\sdkmanager.bat" "system-images;android-34;aosp_atd;x86_64"
& "$env:LOCALAPPDATA\Android\Sdk\cmdline-tools\latest\bin\avdmanager.bat" create avd -n uhdextreme-api34 `
    -k "system-images;android-34;aosp_atd;x86_64" -d pixel_2 --force
# 2. boot (WHPX is already usable)
& "$env:LOCALAPPDATA\Android\Sdk\emulator\emulator.exe" -avd uhdextreme-api34 -no-window -no-audio -no-boot-anim `
    -gpu swiftshader_indirect -no-snapshot
adb wait-for-device
adb shell getprop sys.boot_completed   # expect 1
# 3. same preflight + acceptance commands as above
```

The emulator is a **functional API 34 runtime**, not a physical phone: it cannot
prove thermal behavior or real hardware decode. Its ABI is x86_64, so the harness
will install `app-base-x86_64-debug.apk`.

## 4K/6K gate note (criterion 5, untested)

No runtime was available, so the probe never reported RAM or `MediaCodecList`
capabilities. Per the task: a >=4 GB runtime declaring 4K/6K should show those
options enabled; a 2 GB profile must keep 6K disabled. Neither assertion was made
because there is no runtime to probe; no value is copied from expectation.

No device execution happened in this task. This file is the BLOCKED report required
by the task; it must not be read as a PASS.
