# Device harness — one command per acceptance target

Reusable Windows host scripts and LAN fixtures for the three device-run tasks. Written
2026-12-10; the fixtures are verified end to end on this PC, the device scripts are verified
to fail honestly while the sticks are offline. **No device-run result exists yet** — see
"What is verified and what is blocked" at the end.

```
app/port/scripts/device/
  preflight.ps1              readiness: ONLINE/OFFLINE per target, identity props, evidence JSON
  common.ps1                 shared helpers (dot-sourced) incl. the APK resolver
  resolve-apk.ps1            resolve/list the base-debug APK for a device ABI (t13 layout)
  install.ps1                adb install -r -g + package verification + identity print
  probe.ps1                  cold start + getprop/media.codec/audio_flinger/meminfo/thermalservice
  soak.ps1                   N-minute soak, CSV rows, UHDSTATS, RSS/ANR/death gates
  zap30.ps1                  30 keyevent switches, before/after screenshots, luma + log gates
  crashcheck.ps1             crash buffer empty, lastanr does not name the app
  settings-integrity.ps1     settings hash snapshot -> force-stop -> relaunch -> identical
  gms-check.ps1              Fire TV: no GMS package, no GMS log reference, banner screenshot
  acceptance.ps1             the one command per target: the whole sequence with a summary
  fixtures.ps1               start/stop/status/verify the LAN fixture server
  fixtures/server.py         endless TS + rolling live HLS (Python standard library only)
  fixtures/generate-media.ps1  ffmpeg: base.ts + HLS segments + meta.json
  fixtures/media/            generated media (gitignored)
  fixtures/.state/           PID/logs/verify JSON (gitignored)
```

## 1. Requirements

| need | how it is found | notes |
|---|---|---|
| PowerShell 7 | `pwsh` on PATH | scripts are PS 5.1-compatible syntax; `pwsh` is what was tested |
| adb | `-Adb`, `$env:ADB`, `C:\Android\platform-tools\adb.exe`, PATH | this PC: 36.0.2 |
| Python 3 | `-Python`, `$env:PYTHON`, `python`, `py` | fixtures only; 3.12.10 on this PC |
| ffmpeg + ffprobe | `-Ffmpeg`, `$env:FFMPEG`, PATH, WinGet package folder | fixtures + screenshot luma; 8.0.1 on this PC |
| aapt2 (optional) | `-Aapt2`, `$env:ANDROID_HOME\build-tools\*\aapt2.exe` | only gms-check's manifest banner read |

Target ids and identity rules (the model is identity evidence, never a capability ceiling):

| target id | expected identity |
|---|---|
| `xiaomi-mitv-4k` | `ro.product.model` normalized to `MiTV-AFMU1`/`MiTV_AFMU1`; real unit is Xiaomi Android 14 / API 34, SoC `AMLS905X5M`, `armeabi-v7a`, default address `192.168.1.2:5555`. Historical note: the original brief's `MiTV_AFMU1` / API 30 / S905Y4 identity is obsolete for this unit and is kept only as history. |
| `firetv-aftka` | `ro.product.model = AFTKA` (or another `AFT*` / manufacturer Amazon) |
| `generic` | any online adb device that is not one of the two sticks (phone, tablet, emulator) |

Every script resolves the target **before** it does anything else. If the target is not
online, it prints the raw `adb devices -l` output and the raw adb error, and exits **2**.

## 2. Contract the `:app` debug build must honour

The harness never invents app behavior; these are the hooks it drives. They are debug-only
(the release build ignores the extras).

| hook | value | used by |
|---|---|---|
| launch extra | `-e uhdextreme.test.channels fixture-30` — seeds the deterministic 30-channel list | zap30 |
| launch extra | `-e uhdextreme.test.url <url>` — plays that URL | soak |
| stats log line | tag `UHDSTATS`, at least once per second: `UHDSTATS {"droppedFrames":0,"thermalStatus":"none","bufferMs":1200,"playerState":"READY"}` | soak |
| key map | `166` KEYCODE_CHANNEL_UP = next channel in `fixture-30` (wraps 30→1); `167` DOWN = previous; `186` PROG_BLUE = cycle the fixed quality presets; digits `8..16` (1..9,0) + `23` DPAD_CENTER = direct channel entry | zap30 |
| settings storage | `shared_prefs/*`, `files/datastore/*`, and the debug snapshot `files/test-settings.json` | settings-integrity |
| debuggable | debug APK has `android:debuggable="true"` (needed for `run-as` settings hashes) | settings-integrity |
| banner | `android:banner` on `<application>` and `<activity>`, 320x180 PNG (already in the shell APK) | gms-check |
| cleartext | debug build's `network_security_config.xml` allows `192.168.1.3` (already there) | soak/zap |

The app must keep those names. If a hook is missing, the matching script fails with a
precise message (for example: "app never emitted a `UHDSTATS` line"), never with invented
data.

## 3. LAN fixtures

The fixtures serve synthetic H.264/AAC video from this PC over plain HTTP. Exact URLs on
this LAN:

```
http://192.168.1.3:18080/live.ts        endless MPEG-TS (60 s base file looped at source bitrate)
http://192.168.1.3:18080/live.m3u8      rolling live HLS playlist (window 4, target 2 s)
http://192.168.1.3:18080/seg/<n>.ts     HLS segments (media-sequence addressed)
http://192.168.1.3:18080/health         JSON health
http://192.168.1.3:18080/stats          JSON counters
```

Media generation (only needed once; `start` does it automatically when `base.ts` is missing):

```
pwsh -NoProfile -File app/port/scripts/device/fixtures/generate-media.ps1
```

Expected output (real run):

```
== fixtures: generate-media ==
ffmpeg    : C:\Users\HFRC\AppData\Local\Microsoft\WinGet\Packages\Gyan.FFmpeg_...\ffmpeg.exe
outDir    : ...\app\port\scripts\device\fixtures\media
-- encode base.ts --
-- split HLS segments --
base.ts   : 15,72 MB, packet-aligned (16481396 bytes)
segments  : 30 file(s), targetDuration=2s
  seg000.ts  481.092 bytes  (30 segments, ~2 s each)
  ...
meta      : ...\fixtures\media\meta.json
RESULT: FIXTURE MEDIA OK
```

Start / inspect / stop:

```
pwsh -NoProfile -File app/port/scripts/device/fixtures.ps1 -Action start -LanAddress 192.168.1.3
pwsh -NoProfile -File app/port/scripts/device/fixtures.ps1 -Action status
pwsh -NoProfile -File app/port/scripts/device/fixtures.ps1 -Action stop
```

`-Action start` prints the LAN URLs, runs the `start` command block for soak, and checks
that `http://192.168.1.3:18080/health` is reachable **from this host**. If Windows Firewall
blocks inbound TCP, it prints the one-time rule to add:

```
netsh advfirewall firewall add rule name="UHD fixture 18080" dir=in action=allow protocol=TCP localport=18080
```

`start` leaves the server running and returns; run it in its own terminal (or as a
background job) when you will also be watching the device. `-Action verify` starts a
temporary instance when needed and stops it again.

Fixture verify (this is the acceptance evidence for the fixtures):

```
pwsh -NoProfile -File app/port/scripts/device/fixtures.ps1 -Action verify
```

Expected output (real run, 2026-12-10):

```
  [PASS] health: status=ok segments=30
  [PASS] live.ts endless stream (>=512 KiB, 0x47 sync, video/mp2t): status=200 type=video/mp2t bytes=1048576 firstByte=0x47 in 3,4s
  [PASS] live.m3u8 advances and segments are TS: window first-seq 0 -> 1; last-seq 3 -> 4; segment /seg/1.ts bytes=627920 firstByte=0x47
  [PASS] ffprobe live.ts (h264 video + width): {... "codec_name": "h264", "width": 1280, "height": 720 ...}
  [PASS] ffprobe live.m3u8 (format contains hls): format_name=hls
verify    : ...\fixtures\.state\verify-20261210T030431.json
stopped fixture pid=12892
RESULT: FIXTURES VERIFY PASS
```

Fixture limits that must be repeated in any report: `live.ts` loops every 60 s (PCR/PTS
restart at the loop point); `live.m3u8` declares `#EXT-X-DISCONTINUITY` at that same wrap
(every 60 s). Those loop points are fixture artifacts, not app behavior.

## 4. Device scripts

### 4.1 preflight.ps1 (readiness)

```
pwsh -NoProfile -File app/port/scripts/device/preflight.ps1 -ScanLan -EvidenceDir app/port/docs/devices/evidence
```

Prints one `[ONLINE]`/`[OFFLINE]` line per target; when online it dumps model, manufacturer,
`ro.build.version.name`, `ro.build.version.sdk`, `ro.product.cpu.abi`, abilist, release,
device and fingerprint and writes a JSON record. Exit 0 only if every target in `-Require`
(all three by default) is ONLINE. The full target/readiness story is
`app/port/docs/devices/README.md`.

### 4.2 install.ps1

```
pwsh -NoProfile -File app/port/scripts/device/install.ps1 -Target xiaomi-mitv-4k
```

**APK resolution (t13 layout; there is no `app-debug.apk`).** `install.ps1` resolves the
BASE debug APK for the connected device, in this order:

1. `-ApkPath <file>` — explicit override; must exist;
2. a universal APK under `app/port/app/build/outputs/apk/base/debug/`, if the build made one
   (t13 sets `universalApk=false`, so today there is none);
3. the ABI split matching `adb shell getprop ro.product.cpu.abilist` (fallback
   `ro.product.cpu.abi`), in device order — e.g. `app-base-arm64-v8a-debug.apk`.

The base-debug artifacts are three splits (t13 reported 11,122,532 B each; the current build is 11,218,050 B after a concurrent rebuild — the resolver keys on files, not sizes):
`app-base-arm64-v8a-debug.apk`, `app-base-armeabi-v7a-debug.apk`,
`app-base-x86_64-debug.apk` under `app/port/app/build/outputs/apk/base/debug/`. Mi TV
Stick 4K → `arm64-v8a`; Fire TV Stick 4K AFTKA → whatever its abilist reports (likely
`armeabi-v7a`); the emulator → `x86_64`. No script carries a hardcoded APK path.

If the directory is empty, or the device ABI has no split, or more than one candidate
matches, the script fails with the candidate list and tells you to pass `-ApkPath`; it never
falls back to the removed pre-flavor path. A missing build is fixed with:

```
.\app\port\gradlew.bat -p app\port :app:assembleBaseDebug
```

Resolve/list without a device (this is what the offline verification runs):

```
pwsh -NoProfile -File app/port/scripts/device/resolve-apk.ps1 -ListCandidates
pwsh -NoProfile -File app/port/scripts/device/resolve-apk.ps1 -Abi arm64-v8a
pwsh -NoProfile -File app/port/scripts/device/resolve-apk.ps1 -Target firetv-aftka   # needs the device
```

Prints the connected model/manufacturer/sdk and the resolved path, runs
`adb install -r -g`, then verifies with `adb shell pm list packages` (host-side findstr on
`uhdextreme`) and `adb shell pm path`. Exit 0 only when both verifications show the package.
Evidence: `docs/devices/<target>/install-<stamp>/install.txt` + `summary.json`.

### 4.3 probe.ps1

```
pwsh -NoProfile -File app/port/scripts/device/probe.ps1 -Target xiaomi-mitv-4k
```

Force-stops, runs `am start -W -n com.hfrc.ottnavigator.uhdextreme/.MainActivity`, then saves
real dumps into `docs/devices/<target>/probe-<stamp>/`:

`am-start.txt`, `getprop.txt`, `getprop-filtered.txt` (host-side model/manufacturer filter),
`getprop-keys.txt` (`<absent>` when the device does not expose a key), `media.codec.txt`,
`media.audio_flinger.txt`, `meminfo.txt`, `thermalservice.txt`, `lastanr.txt`, `summary.json`.
Exit 0 only when `am start` reports `Status: ok`.

### 4.4 soak.ps1

One phase:

```
pwsh -NoProfile -File app/port/scripts/device/soak.ps1 -Target xiaomi-mitv-4k `
  -Minutes 120 -Interval 60 -TsUrl http://192.168.1.3:18080/live.ts
```

Both protocols in one run (TS first half, HLS second half):

```
pwsh -NoProfile -File app/port/scripts/device/soak.ps1 -Target xiaomi-mitv-4k `
  -Minutes 120 -Interval 60 `
  -TsUrl http://192.168.1.3:18080/live.ts -HlsUrl http://192.168.1.3:18080/live.m3u8
```

Every interval it appends one CSV row (values only from the device; a missing value is an
empty cell):

```
timestamp,elapsed_s,phase,pss_kb,pss_mb,rss_kb,rss_mb,dropped_frames,
thermal_status_app,thermal_status_dumpsys,buffer_ms,player_state,stats_seen,process_alive
```

`pss_mb` is `TOTAL PSS` from `dumpsys meminfo <pkg>` (the adb-side figure the brief names;
`TOTAL RSS` is recorded next to it). The app's `UHDSTATS` JSON supplies `droppedFrames`,
`thermalStatus`, `bufferMs`, `playerState`; `dumpsys thermalservice` supplies the
platform thermal string.

Gates — the run exits 2 and prints the reason if any fires:

- the app process disappears between samples (`pidof` empty),
- `dumpsys activity lastanr` names the package at the end,
- PSS exceeds the device-derived memory budget (or an explicit `-MaxPssMb`),
- the app never emits `UHDSTATS` (the contract above),
- a gated adb command times out.

The budget is **not 350 MB**. `soak.ps1` calls `memory-budget.ps1`, which reads
`dalvik.vm.heapgrowthlimit`, `/proc/meminfo` (`MemTotal`/`MemAvailable`/`MemFree`) and the
lowmemorykiller parameters when exposed; budget = `min(heapgrowthlimit, MemAvailable)` (or the
one readable source). If neither source is readable the run exits 2 as N/D instead of inventing a
threshold. Pass a positive `-MaxPssMb` only to override the derived budget explicitly; the source
is recorded in `summary.json` (`memoryBudgetMb`, `memoryBudgetSource`, heap/total/available/LMK).

Saves `soak-<stamp>.csv`, `soak-<stamp>.logcat.txt`, `lastanr.txt`,
`thermalservice-end.txt`, `summary.json` under `docs/devices/<target>/soak-<stamp>/`.
Exit 0 only when the gates are clean and at least one `UHDSTATS` line was seen.

### 4.5 zap30.ps1

```
pwsh -NoProfile -File app/port/scripts/device/zap30.ps1 -Target xiaomi-mitv-4k
pwsh -NoProfile -File app/port/scripts/device/zap30.ps1 -Target firetv-aftka -Mode quality
```

Cold-starts with `fixture-30`, screenshots before, sends 30 keyevents (default
`KEYCODE_CHANNEL_UP` 166, 300 ms apart; `-Mode quality` uses 186; `-KeyMap direct` uses
digits + DPAD_CENTER), screenshots after. The average luma of each PNG is measured with
ffmpeg `signalstats` (`YAVG`); below `-MinLuma` (default 8.0) is a black-screen failure.
The logcat slice from a `UHDHARNESS` marker is scanned for
`session...evict|evicted|PlaybackException|ERROR_CODE_` (case-insensitive); any match fails the run. Exit 0
only when both screenshots are lit, the process is alive, and no forbidden line appeared.
Evidence: `docs/devices/<target>/zap30-<stamp>/` (`before.png`, `after.png`,
`keyevents.txt`, `logcat-slice.txt`, `summary.json`).

### 4.6 crashcheck.ps1

```
pwsh -NoProfile -File app/port/scripts/device/crashcheck.ps1 -Target xiaomi-mitv-4k
```

`adb logcat -b crash -d` must contain nothing except the
`--------- beginning of crash` banner, and `dumpsys activity lastanr` must not name the app.
Also captures `dumpsys activity exit-info <pkg>` (best effort). Exit 0 only when both hold.
Evidence: `docs/devices/<target>/crashcheck-<stamp>/`.

### 4.7 settings-integrity.ps1

```
pwsh -NoProfile -File app/port/scripts/device/settings-integrity.ps1 -Target xiaomi-mitv-4k
```

Launches the app, discovers settings files `run-as <pkg> ls shared_prefs` /
`files/datastore` / `files/test-settings.json`, hashes each on the device
(`run-as <pkg> sha256sum`, fallback `md5sum`, fallback host hash of `cat`), force-stops,
relaunches, snapshots again, and requires the file set **and every hash** to be identical.
Exit 0 only when identical; differences are listed line by line. Evidence:
`docs/devices/<target>/settings-integrity-<stamp>/` (`settings-before.json`,
`settings-after.json`, `diff.txt`, `summary.json`). Debug builds only (needs `run-as`).

### 4.8 gms-check.ps1 (Fire TV)

```
pwsh -NoProfile -File app/port/scripts/device/gms-check.ps1 -Target firetv-aftka
```

Asserts the app cold-starts, that `com.google.android.gms` is absent
(`pm list packages` / `pm path` / `dumpsys package`), that the logcat slice since launch has
no `com.google.android.gms|GooglePlayServices|GoogleApiAvailability|GmsClient|Firebase`
line, captures `launcher-home.png` after `KEYCODE_HOME`, and reads `android:banner` from the
base-debug APK resolved for this device's ABI (§4.2) with aapt2 when available. `-ApkPath`
overrides the APK; `-SkipBannerAttrCheck` runs the on-device GMS gates without a local APK.
Exit 0 only when the app starts and both GMS checks are clean; the banner artwork itself is a
human review item (the PNG and the manifest attribute are saved). Evidence:
`docs/devices/<target>/gms-check-<stamp>/`.

### 4.9 acceptance.ps1 — one command per task

```
# t8 Xiaomi Mi TV Stick 4K
pwsh -NoProfile -File app/port/scripts/device/acceptance.ps1 -Target xiaomi-mitv-4k `
  -Minutes 120 -Interval 60 `
  -TsUrl http://192.168.1.3:18080/live.ts -HlsUrl http://192.168.1.3:18080/live.m3u8

# t9 Fire TV Stick 4K
pwsh -NoProfile -File app/port/scripts/device/acceptance.ps1 -Target firetv-aftka `
  -Minutes 120 -Interval 60 `
  -TsUrl http://192.168.1.3:18080/live.ts -HlsUrl http://192.168.1.3:18080/live.m3u8

# t10 generic Android (physical device or a working emulator)
pwsh -NoProfile -File app/port/scripts/device/acceptance.ps1 -Target generic `
  -Minutes 120 -Interval 60 `
  -TsUrl http://192.168.1.3:18080/live.ts -HlsUrl http://192.168.1.3:18080/live.m3u8
```

The sequence is preflight (target must be ONLINE with the expected identity) → fixtures
start → install → probe → soak TS → soak HLS → zap30 → crashcheck → settings-integrity →
gms-check (fire-tv profile only) → fixtures stop. It stops at the first failed step, writes
`docs/devices/<target>/acceptance-<stamp>/summary.json` with each step's command/exit/output
tail, and exits 0 only when every executed step passed. Use `-SkipSoak` for a quick
install/probe/zap sequence, `-Minutes 2 -Interval 15` for a commissioning run.

`acceptance.ps1` carries no APK default: install resolves the base-debug split for the
target's ABI (§4.2) and gms-check resolves it again for the banner attribute. Pass
`-ApkPath` to acceptance only to force one specific APK into both steps.

## 5. Offline behavior (historical run: this PC, 2026-12-10 morning)

> Historical note (2026-12-10 14:20): the Xiaomi unit is now ONLINE and the target identity
> was corrected to `MiTV-AFMU1`/API 34/S905X5M (see §1 table). The block below preserves the
> earlier no-device run; it is not the current state.

No device was online at that time, so every device script was run against the empty adb list. All exited
**2** and printed the raw adb error; none created a device evidence directory:

```
$ pwsh -NoProfile -File app/port/scripts/device/install.ps1 -Target xiaomi-mitv-4k -SkipConnect
== install ==
...
ERROR: No usable ADB device: no online device reports ro.product.model=MiTV-AFMU1/MiTV_AFMU1 (expected address '192.168.1.2:5555')

raw `adb devices -l`:
  List of devices attached

raw `adb -s 192.168.1.2:5555 get-state`:
  error: device '192.168.1.2:5555' not found
(exit 2)
```

Same shape for `probe.ps1`, `soak.ps1`, `zap30.ps1`, `crashcheck.ps1`,
`settings-integrity.ps1` and `gms-check.ps1`; `soak.ps1` additionally refuses to run without
a URL (`ERROR: Nothing to play: pass -TsUrl and/or -HlsUrl`), and `acceptance.ps1` stops at
step 1 with `RESULT: ACCEPTANCE FAIL` and `aborted: preflight failed ...` while still writing
its summary. `fixtures.ps1 -Action verify` was the only end-to-end PASS (see §3); all other
fixture actions were exercised and their exit codes are 0/2 as documented.

## 6. What is verified and what is blocked

Verified on this PC today:

- fixture media generation (ffmpeg 8.0.1, 60 s base, 30 segments, packet-aligned);
- fixture server end to end: health, endless TS bytes with `0x47` sync at 1 MiB read, HLS
  playlist advancing and segment fetch, ffprobe of both TS and HLS → **FIXTURES VERIFY PASS**;
- start/stop/status actions, including orphan cleanup and port checks;
- every device script parsed and its offline failure mode proven (exit 2, raw adb error, no
  fabricated evidence);
- APK resolver exercised offline against the real t13 base-debug splits: arm64-v8a,
  armeabi-v7a and x86_64 resolve to `app-base-<abi>-debug.apk`, each aapt2-badging-checked
  for package `com.hfrc.ottnavigator.uhdextreme` and `application-debuggable`, with the
  no-candidate and unsupported-ABI failure paths producing the candidate list (see
  `docs/devices/evidence/logs/apk-resolver-*.txt`).

Blocked (unchanged from readiness):

- `t8` Xiaomi Mi TV Stick 4K — `adb connect 192.168.1.2:5555` times out; no ADB endpoint.
- `t9` Fire TV Stick 4K — no AFTK* device on the LAN; no host accepts 5555.
- `t10` generic Android — no physical device attached. Do **not** retry the emulator image on
  this disk: the API 34 aosp_atd image unpacked to an 8,203 MB `system.img` and left
  0.85 GB free (see `app/port/docs/devices/README.md` §3.5/§6). The generic target resumes
  when either a phone/tablet is attached or free disk is ≥ 12 GB before installing the image.

No PASS is claimed for any device criterion. The exact commands in §4.9 are the resume path
once a target is online.

## 7. Evidence layout produced by a real run

```
app/port/docs/devices/<target>/
  preflight-<stamp>.json
  install-<stamp>/install.txt, summary.json
  probe-<stamp>/am-start.txt, getprop*.txt, media.codec.txt, media.audio_flinger.txt,
                meminfo.txt, thermalservice.txt, lastanr.txt, summary.json
  soak-<stamp>/soak-<stamp>.csv, soak-<stamp>.logcat.txt, lastanr.txt,
                thermalservice-end.txt, summary.json
  zap30-<stamp>/before.png, after.png, keyevents.txt, logcat-slice.txt, summary.json
  crashcheck-<stamp>/crash-buffer.txt, lastanr.txt, exit-info.txt, summary.json
  settings-integrity-<stamp>/settings-before.json, settings-after.json, diff.txt, summary.json
  gms-check-<stamp>/pm-list-gms.txt, pm-path-gms.txt, dumpsys-package-gms.txt,
                logcat-slice.txt, launcher-home.png, manifest-xmltree.txt, summary.json
  acceptance-<stamp>/summary.json
```

All values in those files come from adb/ffmpeg output. Nothing is seeded by the harness.

## 8. Troubleshooting

| symptom | meaning / action |
|---|---|
| `No usable ADB device ...` | target offline; enable ADB on the stick (`docs/devices/README.md` §5), same Wi-Fi, then rerun preflight |
| `adb: device unauthorized` | accept the debugging dialog on the TV with the remote |
| `package ... not installed` | run `install.ps1` first; check the resolved APK path |
| `No base debug APK found` / `No ... split matches the device ABI list` | the resolver lists candidates; build `:app:assembleBaseDebug` or pass `-ApkPath`; run `resolve-apk.ps1 -ListCandidates` to inspect |
| soak gate `no UHDSTATS line` | the app did not emit the stats hook — implement it (contract §2), do not silence the gate |
| soak gate `PSS ... > budget MB` | real memory result; the budget comes from the device (`memory-budget.ps1`), report it, do not raise it to pass |
| zap `before screenshot is black` | the app is not rendering (or the screen is asleep); wake the device and rerun |
| zap `forbidden session/error line` | the logcat slice matched `evict`/`PlaybackException`/`ERROR_CODE_`; inspect `logcat-slice.txt` |
| settings `run-as: package not debuggable` | settings-integrity needs the debug APK |
| fixtures `LAN check FAILED` | Windows Firewall inbound; add the `netsh` rule printed by `start` |
| fixtures `Port 18080 is in use` | another process owns the port; `-Port 18081` or free it |
| `ffmpeg not found` | pass `-Ffmpeg <path>`; the WinGet build is discovered automatically |




