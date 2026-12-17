# Device quirks — predicates, corrections, evidence and status

Every quirk here is **corrective**: it can lower a capability, forbid a chain or require a
rendering path, but it can never raise a resolution, frame-rate, HDR, codec or memory ceiling.
Each one needs **two independent facts**: a model/identifier match **and** a probe-confirmed
capability (`QuirkPolicy.kt:5-25`, `QuirkPolicy.kt:148-156`). The identifiers and confirmation
strings come from the mechanics contract, so code and this document cannot drift
(`Mechanics.Conformance.quirk_*`, `core/compat/.../QuirkPolicy.kt:90-120`).

Status values used below:

- **VERIFIED** — device evidence exists in `docs/devices/<target>/`.
- **STATIC-ONLY** — unit/build evidence only.
- **BLOCKED** — device evidence unavailable; the exact missing command is listed.

**Device verdict (2026-12-10): all three device targets are BLOCKED.** No quirk is
device-verified. Raw evidence:
[Mi TV summary](devices/xiaomi-mitv-4k/summary.md),
[Fire TV summary](devices/firetv-aftka/summary.md),
[generic summary](devices/generic-android/summary.md). No `getprop`/`dumpsys` value was
captured for any target, so no device row below quotes one.

## Summary table

| quirk id | applies when (model/identifier AND probe fact) | corrections | static evidence | device status |
|---|---|---|---|---|
| `firetv/aftka` | normalized model or device = `aftka` **and** `gmsPresent == false` | tunnel off, AV1 off, DV off, SurfaceView required, no GMS MediaSession | `QuirkPolicyTest`, `SettingsGateTest` | **BLOCKED** (t9) |
| `xiaomi/mitv-afmu1` | normalized model or device = `mitvafmu1` **and** `thermal.statusSupported == true` | tunnel off, `KEY_OPERATING_RATE` disallowed, 1 decoder instance, 90 s SEVERE → one-rung step-down | `QuirkPolicyTest`, `SettingsGateTest` | **BLOCKED** (t8) |
| `any-2gb` | measured `totalRamMb <= 2048` (RAM is both identifier and confirmation) | x4 chain off, sharpen set = {CAS, RCAS}, `real-esrgan-x4` forbidden | `QuirkPolicyTest`, `SettingsGateTest` | **BLOCKED** (t8/t9/t10) |
| rule: 2 GB ceiling | `ramClass == TWO_GB` and native 4K not thermally sustained | max 1920x1080@60; 4K only as SR upscale | `BudgetPolicyTest` | **STATIC-ONLY** (device blocked) |
| rule: no 6K | 6K allowed only if `FOUR_GB_PLUS` **and** RAM >= 4096 **and** decoder declares 6K | 6K never offered on 2 GB | `BudgetPolicyTest` | **STATIC-ONLY** (device blocked) |

Static test command (all rows):

```
.\app\port\gradlew.bat -p app\port :core:compat:test --tests "com.hfrc.ottnavigator.uhdextreme.compat.*"
```

`QuirkPolicyTest.kt` and `BudgetPolicyTest.kt` are pure JVM tests; they need no device and no
emulator. They do **not** substitute for the blocked device runs.

---

## 1. `firetv/aftka` — Fire TV Stick 4K (Fire OS 7, no GMS)

- **Applies when** (both required, `QuirkPolicy.kt:159-168`):
  1. the probe's `model` **or** `device` normalizes to `aftka` — normalisation trims,
     lowercases and strips non-alphanumerics, so `AFTKA`, `aftka` and padded spellings match
     (`QuirkPolicy.kt:194-213`; t37 tests `QuirkPolicyTest.kt:252-263`); and
  2. the probe confirmed `gmsPresent == false` (`DeviceFacts.gmsPresent`, read by
     `probe/AndroidCapabilityProbe.kt:84-85`). A missing/true GMS reading applies no quirk.
- **Corrections** (`QuirkPolicy.kt:122-128`): `tunneledPlayback=false`, `av1=false`,
  `dolbyVision=false`, `surfaceViewRequired=true`, `gmsMediaSession=false`.
- **Why corrective, not a ceiling:** none of these fields can raise anything. HEVC Main10
  (`capabilities.hevcMain10`) and HDR10 (`capabilities.hdr10`) are **not** touched by the quirk;
  they stay exactly as the probe measured them (`CompatibilityPolicy.kt:83-109,128-164`).
  Resolution, fps and cache are derived only from `BudgetPolicy`. The quirk cannot add a
  decoder, raise AV1/DV or increase memory.
- **Required elements and their evidence:**

| element | what the code does | probe field | static test |
|---|---|---|---|
| tunnel off | `allowTunneled=false` (`CompatibilityPolicy.kt:147-149`) | `decode.tunneled` stays `null` unless proven (`AndroidCapabilityProbe.kt:262-264`; `Mechanics.Probe.tunnel_default_enabled=false`) | `BudgetPolicyTest#tunneled playback is off unless the probe proves it`; `SettingsGateTest#the Fire TV quirk switches its own settings off` |
| SurfaceView + direct MediaCodec | `surfaceViewRequired=true` (`QuirkCorrections`, `CompatibilityPolicy.kt:143-144`) | probe reports decoder facts only; no tunnel session is assumed | `QuirkPolicyTest#the Fire TV quirk needs the no-GMS confirmation and lowers AV1 and DV` |
| HEVC Main10 supported | preserved, not corrected | `decode.hevc` / usable `video/hevc` row (`CompatibilityPolicy.kt:87`; `DeviceFacts.kt:74-88`) | `CapabilityPolicyTest#measured decode limits are carried through unchanged` |
| AV1 absent | `av1=false` | `decode.av1` / `video/av01` row would have to prove it first (`CompatibilityPolicy.kt:88`) | `QuirkPolicyTest#the Fire TV quirk needs the no-GMS confirmation and lowers AV1 and DV` |
| HDR10 yes | preserved if a codec row proves it and the display is wide colour | `decode.anyCodecHdr10()` + `wideColorGamut` (`CompatibilityPolicy.kt:83-84`) | `CapabilityPolicyTest#HDR and DV are only enabled when a codec row and a wide-colour display prove them` |
| DV no | `dolbyVision=false` | `decode.anyCodecDolbyVision()` (`CompatibilityPolicy.kt:86`) | same quirk test as AV1 |
| no GMS MediaSession | `gmsMediaSession=false` | `gmsPresent=false` | `SettingsGateTest#the Fire TV quirk switches its own settings off` |

- **Implementation:** `app/port/core/compat/src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/compat/QuirkPolicy.kt:90-98,122-128,159-168`; applied in `CompatibilityPolicy.kt:123-164`.
- **Settings effect:** `cast_media_session`, `av1_decode`, `dolby_vision_output`,
  `tunneled_playback` disabled with reasons (`SettingsGate.kt:96-100,120-125,177-181`).
- **Device evidence status: BLOCKED.** The Fire TV was not discoverable on the LAN
  (`docs/devices/firetv-aftka/summary.md`, discovery `2026-12-10T04:37:13-05:00`). Missing
  command:
  ```
  pwsh -NoProfile -File app/port/scripts/device/preflight.ps1 -Require firetv-aftka -ScanLan -EvidenceDir app/port/docs/devices/firetv-aftka -FireTvAddress <fire-tv-ip>:5555
  pwsh -NoProfile -File app/port/scripts/device/acceptance.ps1 -Target firetv-aftka -FireTvAddress <fire-tv-ip>:5555 -Minutes 120 -Interval 60 -TsUrl http://192.168.1.3:18080/live.ts -HlsUrl http://192.168.1.3:18080/live.m3u8
  ```
  No `getprop`/`dumpsys` value exists for this target; none is quoted here.

## 2. `xiaomi/mitv-afmu1` — Xiaomi Mi TV Stick 4K (Android 11 / API 30)

- **Applies when** (both required, `QuirkPolicy.kt:171-180`):
  1. the probe's `model` **or** `device` normalizes to `mitvafmu1` — `MiTV-AFMU1`,
     `MiTV_AFMU1`, `MiTV AFMU1`, `mitv-afmu1` and `mitvafmu1` all match
     (`QuirkPolicy.kt:194-213`; t37 tests `QuirkPolicyTest.kt:219-249,349`); and
  2. the probe read **platform thermal status** (`thermal.statusSupported`, i.e.
     `source == PLATFORM_STATUS`; `DeviceFacts.kt:157-166`, probe
     `AndroidCapabilityProbe.kt:403`). If the platform status was unavailable, no quirk.
- **Corrections** (`QuirkPolicy.kt:130-136`): `tunneledPlayback=false`,
  `operatingRateAllowed=false`, `maxDecoderInstances=1`
  (`Mechanics.Decoder.max_instances_quirk_box`), `thermalStepDownSeconds=90`
  (`Mechanics.Thermal.severe_stepdown_seconds`), `thermalStepDownRungs=1`.
- **Why corrective, not a ceiling:** these are all lowerings or requirements. They cannot
  raise resolution, fps, HDR or codec support; they only forbid tunnel/operating-rate, cap
  concurrent decoders and add a thermal step-down.
- **Implementation:** `QuirkPolicy.kt:100-109,130-136,171-180`; applied
  `CompatibilityPolicy.kt:128-164`.
- **Settings/thermal effect:** `operating_rate` and `tunneled_playback` disabled
  (`SettingsGate.kt:96-100,172-176`); thermal policy carries
  `stepDownSeconds=90`, `stepDownRungs=1` (`CompatibilityPolicy.kt:160-163`).
- **Static tests:** `QuirkPolicyTest#the Xiaomi quirk needs thermal status and applies the step-down`,
  `QuirkPolicyTest#the Xiaomi quirk stays out when no platform thermal status was read`,
  `QuirkPolicyTest#every vendor spelling of the Mi TV Stick 4K applies the Xiaomi quirk`,
  `SettingsGateTest#the Xiaomi quirk disables the operating rate`.
- **Device evidence status: BLOCKED.** The Mi TV answered ICMP but had no ADB endpoint
  (`docs/devices/xiaomi-mitv-4k/summary.md`, `2026-12-10T04:25:40-05:00`). Missing command:
  ```
  pwsh -NoProfile -File app/port/scripts/device/preflight.ps1 -Require xiaomi-mitv-4k -ScanLan -EvidenceDir app/port/docs/devices/xiaomi-mitv-4k
  pwsh -NoProfile -File app/port/scripts/device/acceptance.ps1 -Target xiaomi-mitv-4k -Minutes 120 -Interval 60 -TsUrl http://192.168.1.3:18080/live.ts -HlsUrl http://192.168.1.3:18080/live.m3u8
  ```
  No `getprop`/`dumpsys` value was read; none is quoted.

## 3. `any-2gb` — any box measuring 2 GB or less

- **Applies when** the measured `totalRamMb <= Mechanics.Budget.ram_class_2gb_max_mb` (2048)
  (`QuirkPolicy.kt:183-192`). For this quirk the identifier and the confirmation are the same
  measured fact (RAM total); no model string is consulted.
- **Corrections** (`QuirkPolicy.kt:138-142`): `mlX4Chain=false`, `sharpenChains={CAS, RCAS}`,
  `forbiddenMlModels={real-esrgan-x4}`.
- **Why corrective, not a ceiling:** it only removes the x4 chain and one model; CAS/RCAS remain,
  and the profile's resolution/fps/cache still come from `BudgetPolicy`, not from the model.
- **Static tests:** `QuirkPolicyTest#the 2 GB quirk forbids the x4 chain and real-esrgan-x4`,
  `QuirkPolicyTest#a 4 GB box keeps the ML x4 chain`,
  `QuirkPolicyTest#the 2 GB quirk applies whatever the model string is`,
  `SettingsGateTest#the 2 GB quirk leaves CAS and RCAS and removes the x4 chain`.
- **Device evidence status: BLOCKED** for all three targets; no runtime was available
  (see the three summaries). This quirk is policy on a measured fact, so its static coverage is
  `QuirkPolicyTest`; a device run must still confirm the measured RAM total on each stick.

## 4. Rule: 2 GB ceiling = 1080p60, 4K only as SR upscale unless sustained

- **Applies when** `BudgetPolicy.ramClassFor(totalRamMb) == TWO_GB` and native 4K is not
  thermally sustained: `native4kSustained = claims4k(declared) && thermalSustains4k(facts)`
  (`BudgetPolicy.kt:109-137`, especially `:116-121`). `thermalSustains4k` requires a NONE/LIGHT
  platform status, or headroom >= `Mechanics.Director.thermal_margin`; **silence is not a yes**
  (`BudgetPolicy.kt:194-204`).
- **Effect:** `maxWidth = min(declared, 1920)`, `maxHeight = min(declared, 1080)`,
  `maxFps = min(declared, 60)`; `capabilities.native4k=false` and `upscaleTo4k=true` when the
  ceiling applies (`CompatibilityPolicy.kt:90-102`). 4K on such a box is an SR upscale, not
  native decode.
- **Why not a model-name ceiling:** the trigger is the measured RAM class plus measured
  codec/thermal facts, never `Build.MODEL`.
- **Static tests:** `BudgetPolicyTest#the 2 GB ceiling is 1080p60 and 4K is only an upscale when thermal facts miss`,
  `BudgetPolicyTest#native 4K on 2 GB needs the thermal facts to sustain it`,
  `SettingsGateTest#a 2 GB profile disables 6K, native 4K and tunnel`.
- **Status: STATIC-ONLY**; device confirmation BLOCKED (same three summaries).

## 5. Rule: 6K is never offered on 2 GB (or without a 6K decoder)

- **Applies when** all three are true (`BudgetPolicy.kt:175-185`): `ramClass == FOUR_GB_PLUS`,
  `totalRamMb >= Mechanics.Budget.sixk_min_ram_mb` (4096), and the declared decoder width
  reaches `Mechanics.Ladder.resolution_6k_min_px` (5000). On a 2 GB box the first gate is
  already false, so `allowSixK=false` regardless of codec claims.
- **Effect:** `resolution_6k` disabled with the reason "6K needs at least 4096 MB of RAM and a
  6K decoder" (`SettingsGate.kt:167-171`); `DegradationCode.SIX_K_REFUSED` is recorded
  (`CompatibilityPolicy.kt:188-197`).
- **Static tests:** `BudgetPolicyTest#2 GB never gets 6K, even when the decoder declares it`,
  `BudgetPolicyTest#6K needs both 4 GB of RAM and a 6K decoder row`,
  `SettingsGateTest#a 2 GB profile disables 6K, native 4K and tunnel`.
- **Status: STATIC-ONLY**; device confirmation BLOCKED.

## Cross-cutting: no tunnel default on any target

`allowTunneled` is true only when `Mechanics.Probe.tunnel_default_enabled` (false) or the probe
proved `decode.tunneled == true` (`BudgetPolicy.kt:127`); the probe deliberately leaves
`tunneled` null unless a tunneled session is proven (`AndroidCapabilityProbe.kt:262-264`).
The Fire TV and Xiaomi quirks additionally force it off. Test:
`BudgetPolicyTest#tunneled playback is off unless the probe proves it`. Status: STATIC-ONLY;
device BLOCKED.

## What would change a status to VERIFIED

Only a captured device run: `preflight` identity + probe (`getprop`/`dumpsys`) + the quirk's
observable effect, stored under `docs/devices/<target>/` with timestamps and commands. Until
then every device-facing status above stays **BLOCKED**. No PASS is claimed.


