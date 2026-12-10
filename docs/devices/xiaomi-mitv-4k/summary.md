# Xiaomi Mi TV Stick 4K — on-device acceptance: BLOCKED

- Target: `xiaomi-mitv-4k` — Xiaomi Mi TV Stick 4K, expected model `MiTV_AFMU1`,
  expected Android 11 / API 30, Amlogic S905Y4, 2 GB RAM.
- Expected LAN address: `192.168.1.2:5555` (host PC `192.168.1.3/24`).
- Run started: `2026-12-10T04:25:40-05:00` (America/Bogota).
- **Verdict: BLOCKED. No acceptance criterion was executed. No PASS is claimed.**
  The stick answers ICMP but exposes no ADB endpoint; `adb connect 192.168.1.2:5555`
  produced no output and was killed at 20 s. No emulator, phone or other device was
  substituted. No getprop/dumpsys/meminfo value was invented — none could be read.

## Evidence captured (raw)

| file | captured | content |
|---|---|---|
| `adb-reachability-20261210T042540.txt` | 2026-12-10T04:25:40-05:00 | adb version, `adb devices -l` before/after, `ping`, bounded `adb connect` (timeout, empty output, client killed), `adb -s ... get-state` error, TCP checks |
| `preflight-20261210T042540.txt` | 2026-12-10T04:26:24-05:00 | full `preflight.ps1 -Require xiaomi-mitv-4k -ScanLan` console output |
| `preflight-20261210T042624.json` | 2026-12-10T04:26:24-05:00 | preflight JSON: xiaomi-mitv-4k OFFLINE, firetv-aftka OFFLINE, generic OFFLINE, exit 2 |
| `summary.md` | this run | PASS/BLOCKED per criterion, exact commands, physical resume steps |

Raw commands and outputs are in the first file; key excerpts:

```
$ adb devices -l
List of devices attached

$ ping -n 4 -w 1000 192.168.1.2
4/4 replies, 32–67 ms, TTL 64

$ adb connect 192.168.1.2:5555      # bounded 20 s
TIMED OUT after 20s -> adb client process killed
stdout: (empty)   stderr: (empty)

$ adb -s 192.168.1.2:5555 get-state
error: device '192.168.1.2:5555' not found

TCP 192.168.1.2:5555  -> TIMEOUT (>3000 ms)
TCP 192.168.1.2:43201 -> TIMEOUT (>3000 ms)   (old wireless-debugging port)
TCP 192.168.1.254:443 -> CONNECTED (49 ms)    (control: PC can open LAN TCP)
$ preflight ... -ScanLan
open 5555: NONE
[OFFLINE] xiaomi-mitv-4k  192.168.1.2:5555
RESULT: NOT READY (exit 2)
```

Interpretation, limited to this evidence: the stick is powered and on the LAN, but
`adbd` is not listening/reachable on 5555; no SYN-ACK and no RST were observed. The
control connection to the gateway proves the PC's LAN TCP path works.

## Acceptance criteria — status

| # | criterion (from the task) | status | evidence / note |
|---|---|---|---|
| 1 | Device identity captured from adb (`ro.product.model`, `ro.product.manufacturer`, `ro.build.version.sdk`, `ro.build.version.name`) into `app/port/docs/devices/xiaomi-mitv-4k/`; if unreachable, preflight output and raw adb errors saved | **BLOCKED** as identity; the blocked-evidence branch is satisfied | No identity values exist because no device answered. `adb-reachability-*.txt` + `preflight-*.txt` + `preflight-*.json` contain the raw errors. Nothing was filled in from expectation. |
| 2 | Clean install `adb install -r -g …` + `pm list packages` shows `com.hfrc.ottnavigator.uhdextreme`; cold start `am start -W -n …/.MainActivity` reports `Status: ok` with TotalTime; dumpsys media.codec/audio/meminfo/thermalservice captured | **BLOCKED** | Not executed: `adb devices` is empty. Note the task's literal path `app/port/app/build/outputs/apk/debug/app-debug.apk` no longer exists after t13's flavors; the t34 resolver selects the BASE debug split for this device (`app/port/app/build/outputs/apk/base/debug/app-base-arm64-v8a-debug.apk`) when a device is available. |
| 3 | Two continuous 2 h runs (TS then HLS) with 60 s RSS/dropped/thermal/buffer sampling, every sample RSS < 350 MB, 0 crash, 0 ANR, CSV + full logcat saved | **BLOCKED** | Not executed: no device. No CSV/logcat exists, so no RSS/dropped/thermal value is claimed. Thresholds were not evaluated. |
| 4 | Zap: 30 rapid channel/quality switches via the app debug hook, no crash/ANR, no black screen (luminance + placeholder), no session/provider eviction | **BLOCKED** | Not executed: no device. No screenshot, luminance or logcat slice exists. |
| 5 | `adb logcat -b crash -d` empty; `am force-stop` + cold relaunch leaves settings/profile byte-identical (settings-integrity diff empty) | **BLOCKED** | Not executed: no device. No crash buffer or settings hash was read. |
| 6 | `summary.md` in the evidence folder states PASS/BLOCKED per criterion with timestamps and exact commands; no value copied from expectation or another device | **PASS (documentation only)** | This file; all timestamps and commands above come from the run. No device value is fabricated; every device criterion is BLOCKED, never PASS. |

Device execution criteria: **0 PASS, 5 BLOCKED** (criteria 1-5); criterion 6 is the documentation-only PASS.

## Why it is blocked, and what is needed

The stick cannot be woken by software from this PC: ADB must be enabled on the TV
with the remote. The exact physical steps:

1. Put the Mi TV Stick 4K on the **same Wi-Fi/LAN** as this PC (`192.168.1.0/24`);
   guest network and AP/client isolation must be off.
2. With the remote: **Settings (gear) → Device Preferences → About → tap `Build` 7
   times** until "You are now a developer".
3. **Settings → Device Preferences → Developer options**:
   - enable **USB debugging**;
   - if the build shows **Network debugging** / **ADB over network**, enable it —
     that starts `adbd` on TCP 5555;
   - if it shows **Wireless debugging** instead, enable it and pair from this PC:
     `adb pair 192.168.1.2:<pair-port>` (code shown on the TV), then
     `adb connect 192.168.1.2:<connect-port>` and pass that address as
     `-MiTvAddress <ip>:<port>` to the harness.
   - USB fallback: data-capable connection to the stick's port + `adb tcpip 5555`
     (not every TV stick carries data on its power port).
4. Verify from this PC:
   ```
   adb connect 192.168.1.2:5555
   adb devices -l          # expect 192.168.1.2:5555  device  model:MiTV_AFMU1
   ```
   Accept the "Allow USB debugging" dialog on the TV if it appears.
5. If DHCP changed the address, use the address shown on the TV/router and pass
   `-MiTvAddress <ip>:5555`.

## One-command resume (after ADB is enabled)

```
pwsh -NoProfile -File app/port/scripts/device/preflight.ps1 -Require xiaomi-mitv-4k -ScanLan -EvidenceDir app/port/docs/devices/xiaomi-mitv-4k
pwsh -NoProfile -File app/port/scripts/device/acceptance.ps1 -Target xiaomi-mitv-4k -Minutes 120 -Interval 60 -TsUrl http://192.168.1.3:18080/live.ts -HlsUrl http://192.168.1.3:18080/live.m3u8
```

`acceptance.ps1` runs preflight → fixtures → install (resolved base-debug APK for the
device ABI) → probe (cold start + getprop/dumpsys) → soak TS 120 min → soak HLS 120 min
→ zap30 → crashcheck → settings-integrity, writing `docs/devices/xiaomi-mitv-4k/acceptance-<stamp>/summary.json`
and per-step evidence. Individual steps are documented in `app/port/scripts/device/README.md`
§4.2–4.9.

No device execution happened in this task. This file is the BLOCKED report required by
the task; it must not be read as a PASS.

