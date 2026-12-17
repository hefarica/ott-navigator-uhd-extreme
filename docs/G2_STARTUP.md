# G2 — identity and cold start (attempt 1; historical mismatch)

> **SCOPE RULING ADDENDUM (2026-12-10, Lead).** This runtime `MiTV-AFMU1` (Xiaomi, Android 14 /
> API 34, `AMLS905X5M`, `armeabi-v7a`, 2 GB) is now the **real corrected Xiaomi target**; the
> brief's API30/S905Y4 identity is historical. The earlier `MISMATCH` record below is kept as
> history. Re-measured cold starts on the corrected target (G2-bis, same methodology) were
> **4162 / 3760 / 4003 / 3840 / 3828 ms → 0/5 < 2.5 s**. **G2 = FAIL objetivo** (t50 optimizes);
> no PASS is claimed. Evidence: `docs/devices/xiaomi-real/g2bis-coldstart-20261210T142636.txt`.

Date: 2026-12-10T14:12–14:14 America/Bogota · branch `fix/playback` · no app code changed.

## Verdict

| target | verdict |
|---|---|
| `xiaomi-mitv-4k` (expected `MiTV_AFMU1`, Android 11/API 30, Amlogic S905Y4, 2 GB) | **INDETERMINADA — expected runtime not present.** A Xiaomi device answered at `192.168.1.2:5555`, but it is **not** the expected target: `MiTV-AFMU1` (hyphen spelling), **Android 14 / API 34**, SoC **AMLS905X5M**, product `adastra`/`twilight`, ABI `armeabi-v7a`. Preflight classifies the target **MISMATCH** (`model MiTV-AFMU1 != expected MiTV_AFMU1`); API/SoC also differ. The measurements below are from that alternate runtime and are **not** a t8 target result. |
| `firetv-aftka` | **INDETERMINADA — OFFLINE**, no AFT* device on adb/LAN. |
| `generic` | **INDETERMINADA — OFFLINE**, no phone/tablet/emulator attached. |

**G2 = INDETERMINADA** for the three intended targets. On the alternate Xiaomi runtime, the
cold-start objective was **not met**: 1 of 5 cold starts was under 2.5 s (median 2650 ms). No
crash, no ANR, no permission dialog and no GMS prompt were observed on that runtime.

## ADB / LAN evidence

- `adb devices -l` before and after `kill-server`/`start-server`: empty until the preflight
  connected.
- TCP `192.168.1.2:5555` → **CONNECTED (89 ms)**; `:43201` → CONNECTED (6 ms).
- `preflight.ps1 -ScanLan -EvidenceDir app/port/docs/devices/evidence` (no `-Require`) →
  `open 5555: 192.168.1.2`; device line:
  `192.168.1.2:5555  device product:adastra model:MiTV_AFMU1 device:twilight transport_id:1`.
  - xiaomi-mitv-4k: **MISMATCH** — model `MiTV-AFMU1` != expected `MiTV_AFMU1`;
    manufacturer Xiaomi; `ro.build.version.release=14`; `ro.build.version.sdk=34`;
    `ro.product.cpu.abi=armeabi-v7a`; fingerprint
    `Xiaomi/adastra/twilight:14/UKG3.250107.001/V816.0.25.6.13.1.UZFAATK:user/release-keys`.
  - firetv-aftka: OFFLINE (no AFT* model); generic: OFFLINE.
  - preflight exit 2 (`NOT_READY`), timestamp 2026-12-10T14:12:53.784-05:00.
- Raw: `docs/devices/evidence/g2-preflight-20261210T141252.txt`,
  `docs/devices/evidence/preflight-20261210T141253.json`.

Identity raw (`adb shell getprop`):

| property | value |
|---|---|
| ro.product.model | `MiTV-AFMU1` (brief expects `MiTV_AFMU1`) |
| ro.product.manufacturer | `Xiaomi` |
| ro.build.version.sdk / release | `34` / `14` (brief expects 30 / 11) |
| ro.soc.model / hardware | `AMLS905X5M` / `amlogic` (brief expects S905Y4) |
| ro.product.cpu.abi / abilist | `armeabi-v7a` / `armeabi-v7a,armeabi` |
| ro.product.device / name | `twilight` / `adastra` |
| ro.build.fingerprint | `Xiaomi/adastra/twilight:14/UKG3.250107.001/V816.0.25.6.13.1.UZFAATK:user/release-keys` |
| ro.build.version.name | `<absent>` |

The team's t37 normalization makes `MiTV-AFMU1` and `MiTV_AFMU1` equivalent **for quirk
matching only**; it does not turn this Android 14 / S905X5M device into the API 30 / S905Y4
target. Per the no-substitution law, this runtime is documented separately and does not PASS t8.

## Install (alternate runtime only)

`pwsh -NoProfile -File app/port/scripts/device/install.ps1 -Target xiaomi-mitv-4k` → exit 0.
It resolved the device ABI `armeabi-v7a` and installed
`app/port/app/build/outputs/apk/base/debug/app-base-armeabi-v7a-debug.apk`
(size 11,883,928 B, sha256 `1C2AF10E5E73F9800B7724AB024CEE9396B4029D7AE92FC08B5A2B5D59F5743C`)
with `adb install -r -g` → **Success**; `pm list packages` shows
`com.hfrc.ottnavigator.uhdextreme`; path
`/data/app/~~pN42rQCp4d3FzL68cccdyQ==/com.hfrc.ottnavigator.uhdextreme-9F9PjNHsixgclW5s4k_Mbw==/base.apk`.
Raw: `docs/devices/xiaomi-mitv-4k/install-20261210T141344/` (`install.txt`, `summary.json`).

## Cold start `am start -W` (alternate runtime)

`adb shell am force-stop <pkg>` then `adb shell am start -W -n
com.hfrc.ottnavigator.uhdextreme/.MainActivity`, 2 s between runs:

| run | LaunchState | TotalTime | WaitTime |
|---|---|---|---|
| 1 | COLD | 4461 ms | 4481 ms |
| 2 | COLD | 3111 ms | 3122 ms |
| 3 | COLD | 2650 ms | 2662 ms |
| 4 | COLD | 2552 ms | 2569 ms |
| 5 | COLD | **2342 ms** | 2353 ms |

**Objective `<2.5 s`: 1/5 under threshold; median 2650 ms; first launch 4461 ms.** Status ok,
activity resumed, pid 15892. Raw:
`docs/devices/xiaomi-mitv-4k/g2-startup-20261210T141354.txt`.

## Crash / ANR / permissions / GMS

- `adb logcat -b crash -d` → **empty**.
- `dumpsys activity lastanr` → **`<no ANR has occurred since boot>`**.
- No crash/ANR lines in the filtered main log; top resumed activity is
  `com.hfrc.ottnavigator.uhdextreme/.MainActivity`.
- Screenshot `docs/devices/xiaomi-mitv-4k/g2-launch-20261210T141354.png` (1920x1080,
  sha256 `D26551FF8F5FC7169F137C53E1A923265C175E4E831ED330149BE6C68D7B1CC9`): app UI
  (`NO PLAYBACK`, Player/Live/Settings/Device profile tabs), **no permission dialog, no GMS
  prompt**. The profile header shows the probe result on this runtime:
  `MiTV-AFMU1 · TWO_GB · ceiling 1920x1080@30 · SDR · 2 panels · sdk 34`, with 54 degradations
  including `facts_incoherent: codec video/3gpp declares HDR on a display that is not wide
  colour` — a probe finding, not a crash.
- `com.google.android.gms` **is installed** on this Xiaomi runtime; the app starts and shows no
  GMS prompt/exception, but a no-GMS runtime is not available here, so "works without GMS" is
  **not proven**. Fire TV (the no-GMS target) remains OFFLINE.

## Resume commands (expected target or others)

```
# Mi TV target — only when the expected MiTV_AFMU1 / API 30 device answers
adb connect 192.168.1.2:5555
pwsh -NoProfile -File app/port/scripts/device/preflight.ps1 -ScanLan -EvidenceDir app/port/docs/devices/evidence
pwsh -NoProfile -File app/port/scripts/device/install.ps1 -Target xiaomi-mitv-4k
adb -s 192.168.1.2:5555 shell am start -W -n com.hfrc.ottnavigator.uhdextreme/.MainActivity
adb -s 192.168.1.2:5555 logcat -b crash -d
adb -s 192.168.1.2:5555 shell dumpsys activity lastanr

# Fire TV and generic targets are separately blocked; see docs/devices/{firetv-aftka,generic-android}/summary.md
```

Even on the correct target, the cold-start gate must be re-measured and must average below
2.5 s; the alternate runtime above does not meet it (4/5 runs over budget).

## Changed files

Docs/evidence only, no app source: this file, the preflight raw/JSON, install evidence,
cold-start log and screenshot. `git` commit `g2: startup gate evidence` pushed to
`origin/fix/playback`.
