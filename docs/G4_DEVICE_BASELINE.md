# G4 — real Xiaomi target identity and playback baseline (partial, device went offline)

Date: 2026-12-10T14:20–14:51 America/Bogota · branch `fix/playback` · no app code changed.
**Target correction accepted by the Lead:** `MiTV-AFMU1` (Xiaomi, Android 14 / API 34,
`AMLS905X5M`, `armeabi-v7a`, 2 GB, `192.168.1.2:5555`) is the real Xiaomi target. The old
brief identity `MiTV_AFMU1` / API 30 / S905Y4 is **historical and obsolete**; the old MISMATCH
record in [G2_STARTUP.md](G2_STARTUP.md) is kept as history.

## Verdict

| gate | result |
|---|---|
| Identity / target contract | **CORRECTED** — `scripts/device` accepts normalized `MiTV-AFMU1`/`MiTV_AFMU1`; preflight reports **ONLINE** (exit 0) with API 34/S905X5M facts. |
| G2 cold start | **FAIL objetivo** — 5 cold starts: 4162, 3760, 4003, 3840, 3828 ms → **0/5 < 2.5 s**; median 3840 ms. No crash/ANR. t50 owns optimization. |
| G4 first frame (TS) | **OBSERVED** — first `UHDSTATS` BUFFERING at +5.7 s (buffer 0, RSS 98 MB, codec null); codec `video/avc` by sample 2; first `PLAYING` at +21.5 s with buffer 15,115 ms, RSS 110 MB, dropped 0. |
| G4 10-min baseline | **INDETERMINADA / INCOMPLETA** — `soak.ps1` stalled without CSV/summary; the manual 30 s loop was interrupted when the device's ADB endpoint went offline. No valid 10-min CSV exists. HLS was not exercised. |
| Zap | **NOT RUN** — device went offline before the zap step. |
| Crash / ANR | No crash and no ANR during the observed install/cold-start/TS session; crash buffer empty, lastanr “no ANR has occurred since boot” at the last check. |
| GMS | `com.google.android.gms` is installed; the app shows no GMS prompt. A no-GMS runtime is not available, so “works without GMS” remains **unproven**. |
| 2 h / 30 min / 2 h HLS | **NOT CLAIMED** — incomplete; no PASS. |

## Identity (raw `getprop`, corrected target)

| property | value |
|---|---|
| ro.product.model | `MiTV-AFMU1` (normalized `MiTV_AFMU1`) |
| ro.product.manufacturer | `Xiaomi` |
| ro.build.version.sdk / release | `34` / `14` |
| ro.soc.model / ro.board.platform | `AMLS905X5M` / `s7d` |
| ro.product.cpu.abi / abilist | `armeabi-v7a` / `armeabi-v7a,armeabi` |
| ro.product.device / name | `twilight` / `adastra` |
| ro.build.fingerprint | `Xiaomi/adastra/twilight:14/UKG3.250107.001/V816.0.25.6.13.1.UZFAATK:user/release-keys` |

Preflight at 14:20:33: `[ONLINE] xiaomi-mitv-4k model=MiTV-AFMU1 SDK 34`, exit 0
(`docs/devices/xiaomi-real/preflight-20261210T142033.json`).

## Install

`install.ps1 -Target xiaomi-mitv-4k` exit 0, APK
`app-base-armeabi-v7a-debug.apk` 11,883,928 B sha256
`1C2AF10E5E73F9800B7724AB024CEE9396B4029D7AE92FC08B5A2B5D59F5743C`; `adb install -r -g`
Success; `dumpsys package`: `versionName=0.1.0-phase1-base`, `versionCode=1`, `DEBUGGABLE`,
minSdk 21, targetSdk 36. Evidence: `docs/devices/xiaomi-real/install.txt`,
`summary.json`.

## Cold start (`force-stop` + `am start -W`, 2 s between runs)

| run | Status | LaunchState | TotalTime |
|---|---|---|---|
| 1 | ok | COLD | 4162 ms |
| 2 | ok | COLD | 3760 ms |
| 3 | ok | COLD | 4003 ms |
| 4 | ok | COLD | 3840 ms |
| 5 | ok | COLD | 3828 ms |

**0/5 under 2.5 s.** No crash, no ANR. Raw:
`docs/devices/xiaomi-real/g2bis-coldstart-20261210T142636.txt`; screenshot
`g2bis-launch-20261210T142636.png`.

## First frame / TS playback with LAN fixtures

Fixture server `http://192.168.1.3:18080` health OK; TS URL
`http://192.168.1.3:18080/live.ts` launched with
`-e uhdextreme.test.url`. The app was force-stopped first.

From `UHDSTATS` (`docs/devices/xiaomi-real/g2bis-ts-firstframe-20261210T143145.log`):

| time | state | bufferMs | RSS | codec |
|---|---|---|---|---|
| 14:31:51.259 | BUFFERING | 0 | 98 | null |
| 14:31:52.477 | BUFFERING | 1175 | 110 | video/avc |
| … | BUFFERING | rising | ~110 | video/avc |
| **14:32:06.779** | **PLAYING** | **15115** | **110** | **video/avc** |

So first PLAYING state was **~21.5 s after launch** (launcher `TotalTime 3904 ms`); the
decoder was `video/avc`, dropped frames stayed 0, RSS stayed ~98–112 MB. Screenshot:
`g2bis-ts-20261210T143145.png`. Health confirmed `tsClients: 1` and bytes sent. This is a
first-frame start, not a 10-min/2 h soak.

## Why the baseline is incomplete

The 10-minute sampling attempts failed for environment reasons, not code:

1. `soak.ps1 -Minutes 10 -Interval 30 -TsUrl ... -HlsUrl ...` started (`am-start-ts.txt` at
   14:32:45) but produced no CSV/summary for >15 min and was stopped; no valid samples.
2. A manual 30 s loop started at 14:37 but the device's ADB endpoint went offline mid-run.
3. At 14:51: `ping 192.168.1.2` 3/3 replies (12–38 ms), but TCP 5555 and 43201 **TIMEOUT**,
   `adb devices` = `192.168.1.2:5555 offline`, and three bounded `adb connect` retries timed
   out. Raw: `docs/devices/xiaomi-real/g4-offline-20261210T145124.txt`.

The TV answers ICMP but its `adbd` is not listening. Physical recovery: wake the TV with the
remote, check **Settings → Device Preferences → Developer options → USB debugging /
Network debugging** is still ON, then:

```
adb connect 192.168.1.2:5555
pwsh -NoProfile -File app/port/scripts/device/preflight.ps1 -Require xiaomi-mitv-4k -ScanLan -EvidenceDir app/port/docs/devices/evidence
pwsh -NoProfile -File app/port/scripts/device/soak.ps1 -Target xiaomi-mitv-4k -Minutes 10 -Interval 30 -TsUrl http://192.168.1.3:18080/live.ts -HlsUrl http://192.168.1.3:18080/live.m3u8
```

Then rerun the zap (`zap30.ps1` or 10 keyevents 166/167/186/digits), crash buffer and
lastanr. HLS, 10-min/30-min/2 h and the real login remain **INDETERMINADOS**.

## Changed files

Docs/evidence only: this file, `docs/G2_STARTUP.md` addendum, `docs/STATE.md` G2/G4 rows,
`docs/devices/README.md` target correction, `scripts/device/common.ps1` +
`scripts/device/preflight.ps1` + `scripts/device/README.md` identity correction, and
`docs/devices/xiaomi-real/` evidence. No app source changed.
