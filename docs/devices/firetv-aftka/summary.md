# Fire TV Stick 4K (AFTKA) — on-device acceptance: BLOCKED

- Target: `firetv-aftka` — Amazon Fire TV Stick 4K, expected `ro.product.model=AFTKA`,
  manufacturer Amazon, Fire OS 7 / Android 9 / API 28, 2 GB, no GMS/no AV1.
- Expected LAN: same Wi-Fi as host `192.168.1.3/24`; **no known ADB address**.
- Run started: `2026-12-10T04:37:13-05:00` (America/Bogota), preflight
  `2026-12-10T04:38:44-05:00`.
- **Verdict: BLOCKED. The device was not discovered on the LAN, so no acceptance
  criterion was executed. No PASS is claimed and no device value was invented.**
  No other device was substituted.

## Discovery evidence (raw)

| check | raw result |
|---|---|
| `adb devices -l` | `List of devices attached` — empty |
| ICMP sweep `192.168.1.1–254` | alive: `.2` (Mi TV), `.3` (this PC), `.7`, `.8`, `.10`, `.252`, `.254` (gateway); nothing identifiable as a Fire TV |
| TCP 5555 sweep `/24` | `open_5555: NONE` |
| `adb connect <live-host>:5555` (8 s each) | `.2` TIMEOUT; `.3/.7/.8/.10/.252/.254` refused `10061`; `adb devices` still empty |
| TV-relevant ports on live hosts (5555, 8009, 1900, 6466, 6467, 55000, 9080) | none open on any host |
| ARP | `.2 80-9d-65-e0-1e-54`; `.7 86-4d-86-f8-d1-a3`; `.8 9e-e0-f3-d6-e3-dc`; `.10 5a-9a-75-49-cf-6c`; `.252 00-00-ca-01-02-03`; `.254 90-93-5a-0d-de-72`; `.1 c4-e5-32-91-63-06` — no Amazon-identifiable OUI and no ADB endpoint |
| `preflight.ps1 -Require firetv-aftka -SkipConnect -ScanLan` | firetv-aftka `OFFLINE` ("no adb device answers with model AFTKA"), LAN scan open 5555 NONE, exit 2, JSON `props:null` |

Evidence files in this folder:

- `discovery-20261210T043713.txt` — every command above with its raw output.
- `preflight-20261210T043713.txt` — preflight console output.
- `preflight-20261210T043844.json` — preflight record: firetv-aftka OFFLINE, `props:null`.
- `summary.md` — this BLOCKED report.

Host-side only (not device evidence): the built base APK `app-base-arm64-v8a-debug.apk`
has LAUNCHER + LEANBACK_LAUNCHER and `android:banner` → `res/drawable-xhdpi-v4/tv_banner.png`
(t34 aapt2 evidence in `docs/devices/evidence/logs/apk-resolver-*.txt`). That does **not**
satisfy the launcher-screenshot criterion; it is only static build evidence.

## Acceptance criteria — status

| # | criterion (from the task) | status | evidence / note |
|---|---|---|---|
| 1 | Fire TV identity captured from adb (AFTKA, Amazon, SDK 28, Fire OS name) into `app/port/docs/devices/firetv-aftka/`; if absent, preflight + raw adb errors saved and every criterion BLOCKED | **BLOCKED** as identity; discovery/error branch satisfied | No AFTKA device was discovered. Raw discovery, adb refusals/timeouts, ARP and preflight JSON are saved. No identity value fabricated. |
| 2 | Clean install on Fire OS 7 without GMS, cold start `am start -W` Status: ok, no GMS exception/prompt/dependency | **BLOCKED** | Not executed: no device. No install, am start or logcat exists. |
| 3 | Leanback contract: aapt2 badging of installed APK shows LEANBACK_LAUNCHER + LAUNCHER and 320x180 banner; launcher screenshot proves banner visible on Fire TV home row | **BLOCKED** | Not executed on device. The built APK's manifest/banner is host-side verified (above) but there is no installed APK and no launcher screenshot. |
| 4 | Two continuous 2 h runs (TS then HLS) with 60 s RSS/dropped/thermal sampling: RSS < 350 MB, 0 crash/0 ANR; CSV + logcat saved | **BLOCKED** | Not executed: no device; no CSV/logcat; thresholds not evaluated. |
| 5 | Zap 30 switches without crash/ANR/black screen/session eviction; `logcat -b crash -d` empty; force-stop + relaunch settings byte-identical | **BLOCKED** | Not executed: no device. |
| 6 | `summary.md` states PASS/BLOCKED per criterion with timestamps and commands; no fabricated values | **PASS (documentation only)** | This file; timestamps/commands from the run; device criteria BLOCKED, never PASS. |

Device execution criteria: **0 PASS, 5 BLOCKED**; criterion 6 is the documentation-only PASS.

## Why it is blocked

The Fire TV Stick 4K is not on this LAN in any form we can verify: no ARP entry can be
identified as a Fire TV, no host accepts TCP 5555, and `adb` sees no device. It cannot
be woken from this PC; ADB debugging must be enabled with the remote.

## Exact physical steps to re-enable ADB (Fire TV Stick 4K, Fire OS 7)

1. Put the Fire TV on the **same Wi-Fi/LAN** as this PC (`192.168.1.0/24`); guest network
   and AP/client isolation off.
2. With the remote: **Settings → My Fire TV → About → tap `Fire TV Stick` 7 times**
   ("Developer options" appears). Then **Settings → My Fire TV → Developer options** and
   enable **ADB debugging**. Enable **Apps from Unknown Sources** as well for sideloading.
3. Find the Fire TV IP: **Settings → My Fire TV → About → Network**, or the router's DHCP
   client list. Fire OS restarts `adbd` on port 5555 as soon as ADB debugging is on; there
   is no pairing code on Fire OS 7.
4. From this PC:
   ```
   adb connect <fire-tv-ip>:5555
   adb devices -l        # expect <ip>:5555  device  ... model:AFTKA
   adb shell getprop ro.product.model          # AFTKA
   adb shell getprop ro.product.manufacturer   # Amazon
   adb shell getprop ro.build.version.sdk      # 28
   adb shell getprop ro.build.version.name     # Fire OS build name
   ```
   Keep the Fire TV awake during testing; reconnect after a reboot.

## One-command resume (after ADB is enabled)

```
pwsh -NoProfile -File app/port/scripts/device/preflight.ps1 -Require firetv-aftka -ScanLan -EvidenceDir app/port/docs/devices/firetv-aftka -FireTvAddress <fire-tv-ip>:5555
pwsh -NoProfile -File app/port/scripts/device/acceptance.ps1 -Target firetv-aftka -FireTvAddress <fire-tv-ip>:5555 -Minutes 120 -Interval 60 -TsUrl http://192.168.1.3:18080/live.ts -HlsUrl http://192.168.1.3:18080/live.m3u8
```

`acceptance.ps1` runs preflight → fixtures → install (device ABI decides the base split;
AFTKA is expected to report `armeabi-v7a`) → probe → soak TS 120 min → soak HLS 120 min →
zap30 → crashcheck → settings-integrity → gms-check (Fire TV profile: no GMS package, no
GMS log reference, HOME launcher screenshot, aapt2 banner attribute), writing
`docs/devices/firetv-aftka/acceptance-<stamp>/summary.json` and per-step evidence.

No device execution happened in this task. This file is the BLOCKED report required by
the task; it must not be read as a PASS.
