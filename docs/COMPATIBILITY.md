# Compatibility matrix — capability gates, probe source and UI behaviour

This document maps every capability-dependent setting to the profile field that decides it,
where that field comes from in the probe, and what the TV UI does when the profile refuses it.
It is the settings-side counterpart of [DEVICE_QUIRKS.md](DEVICE_QUIRKS.md).

**No device verification is claimed anywhere in this file.** The three device targets are
BLOCKED (2026-12-10); evidence links live in
[docs/devices/README.md](devices/README.md) and the per-target `summary.md`. Every "status"
below is therefore STATIC-ONLY (unit/build evidence) or BLOCKED for device confirmation. A row
may only be called device-verified when a `docs/devices/<target>/` artifact proves it.

## How a refusal reaches the UI (static path)

1. `CompatibilityPolicy.profile(facts)` resolves `DeviceProfile`
   (`app/port/core/compat/src/main/kotlin/.../CompatibilityPolicy.kt:29-71`).
2. `SettingsGate.states(profile)` returns one `SettingState` for each of the 21 known ids,
   with `enabled=true/false` and a human-readable `reason` when refused
   (`app/port/core/compat/.../SettingsGate.kt:88-183`). `resolve()` can only return enabled
   ids drawn from those states (`SettingsGate.kt:185-200`).
3. The UI renders the catalogue and looks up the gate by row id
   (`app/port/app/.../ui/UhdApp.kt:287-330`); a refused row is drawn dimmed, a gated toggle
   shows `OFF`, and the reason is printed literally as
   `DISABLED — <reason>` (`UhdApp.kt:385-398`).
4. `SettingsModel.setValue` asks the gate first and returns a refused `SettingMutation` with
   the gate reason, so a refused capability cannot be switched on; `sanitize()` forces a stale
   persisted `true` back off (`app/port/app/.../settings/SettingsModel.kt:56-81,96-119`).
5. Persistence is `SharedPreferences` plus the deterministic `files/test-settings.json` /
   `files/datastore/test-settings.json` snapshot (`SettingsStore.kt`), which is what
   settings-integrity hashes after force-stop.

Static evidence: `SettingsGateTest.kt` (21 ids supported-or-disabled with a reason; no
unsupported option can be enabled; unknown ids are reported, not enabled; 2 GB / 4 GB / HDR /
passthrough / Fire TV / Xiaomi / 2 GB-quirk cases) and `SelfCheck.kt` (self-check covers the
refusal path). Command:
`.\app\port\gradlew.bat -p app\port :core:compat:test --tests "com.hfrc.ottnavigator.uhdextreme.compat.*"`

## Settings matrix (21 gate ids)

Probe field names below are from `DeviceFacts.kt`; the reading code is
`app/port/app/src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/probe/AndroidCapabilityProbe.kt`.
"Profile field" is the resolved `DeviceProfile` member (`DeviceProfile.kt:83-96`).

| # | setting id / label | profile field | how the probe reads it | when unsupported: UI behaviour and exact reason | static test |
|---|---|---|---|---|---|
| 1 | `tunneled_playback` — Tunneled playback | `budget.allowTunneled` | `decode.tunneled`, left `null` unless a tunneled session is proven (`AndroidCapabilityProbe.kt:262-264`; default off) | dimmed + `DISABLED — tunneled playback was not proven by the probe, or a quirk corrected it off` (`SettingsGate.kt:96-100`) | `BudgetPolicyTest#tunneled playback is off unless the probe proves it`; `SettingsGateTest#a 2 GB profile disables 6K, native 4K and tunnel` |
| 2 | `ml_upscaling` — ML upscaling | `ml.upscaling` | no direct probe field: baseline capability (`CompatibilityPolicy.kt:110-115`), off in the conservative fallback | dimmed + `DISABLED — ML upscaling is off for this profile` (`SettingsGate.kt:101`) | `CapabilityPolicyTest#a probe failure yields 1080p30 SDR with no tunnel and no ML` |
| 3 | `ml_chain_x4` — Neural x4 chain | `ml.x4Chain` | no probe field: baseline true, lowered by the `any-2gb` quirk (`QuirkPolicy.kt:138-142`) | dimmed + `DISABLED — the neural x4 chain does not fit this profile` (`SettingsGate.kt:102`) | `QuirkPolicyTest#the 2 GB quirk forbids the x4 chain and real-esrgan-x4` |
| 4 | `ml_model_real_esrgan_x4` — Neural x4 model | `ml.forbiddenModels` | no probe field: baseline empty, `any-2gb` adds `real-esrgan-x4` | dimmed + `DISABLED — real-esrgan-x4 is forbidden on this device` (`SettingsGate.kt:103-107`) | same quirk test |
| 5 | `sharpen_chain_cas` — CAS sharpen | `ml.sharpenChains` | no probe field: baseline {CAS, RCAS}; `any-2gb` intersects to the same set | dimmed + `DISABLED — CAS is not in this profile's sharpen chain set` (`SettingsGate.kt:108-112`) | `SettingsGateTest#the 2 GB quirk leaves CAS and RCAS and removes the x4 chain` |
| 6 | `sharpen_chain_rcas` — RCAS sharpen | `ml.sharpenChains` | same as CAS | dimmed + `DISABLED — RCAS is not in this profile's sharpen chain set` (`SettingsGate.kt:113-117`) | same |
| 7 | `hdr10_output` — HDR10 output | `capabilities.hdr10` | usable codec row with `hdr10=true` **and** `wideColorGamut=true` (`CompatibilityPolicy.kt:83-84`; probe `AndroidCapabilityProbe.kt:170-182,220-245`) | dimmed + `DISABLED — no codec row proved HDR10 on this display` (`SettingsGate.kt:118`) | `CapabilityPolicyTest#HDR and DV are only enabled when a codec row and a wide-colour display prove them` |
| 8 | `hlg_output` — HLG output | `capabilities.hlg` | `wideColorGamut` + a codec row with `hlg=true`; HLG has no public `CodecProfileLevel` constant, so the probe leaves it unproven and this row is normally disabled | dimmed + `DISABLED — no codec row proved HLG on this display` (`SettingsGate.kt:119`) | `CapabilityPolicyTest#HLG is gated the same way as HDR10` |
| 9 | `dolby_vision_output` — Dolby Vision output | `capabilities.dolbyVision` | `wideColorGamut` + codec row with `dolbyVision=true`; Fire TV quirk lowers to false | dimmed + `DISABLED — Dolby Vision was not proven, or a quirk corrected it off` (`SettingsGate.kt:120-124`) | `CapabilityPolicyTest#HDR and DV are only enabled when...`; `QuirkPolicyTest#the Fire TV quirk...` |
| 10 | `hevc_main10` — HEVC Main10 | `capabilities.hevcMain10` | `decode.hevc == true` or a usable `video/hevc` row (`CompatibilityPolicy.kt:87`) | dimmed + `DISABLED — no HEVC Main10 decoder was confirmed` (`SettingsGate.kt:125`) | `CapabilityPolicyTest#measured decode limits are carried through unchanged` |
| 11 | `av1_decode` — AV1 decode | `capabilities.av1` | `decode.av1 == true` or a usable `video/av01` row; Fire TV quirk lowers to false | dimmed + `DISABLED — no AV1 decoder may be used for playback on this device` (`SettingsGate.kt:126-130`) | `QuirkPolicyTest#the Fire TV quirk needs the no-GMS confirmation and lowers AV1 and DV` |
| 12 | `audio_passthrough_ac3` — AC3 passthrough | `capabilities.audioPassthrough` | `AudioManager.getDevices(GET_DEVICES_OUTPUTS)` encodings, only when the sink announced them (`AndroidCapabilityProbe.kt:351-...`; `DeviceFacts.kt:104-117`) | dimmed + `DISABLED — the audio sink did not announce AC3 passthrough` (`SettingsGate.kt:131-135`) | `CapabilityPolicyTest#passthrough is enabled only when the sink announces it`; `SettingsGateTest#passthrough settings follow the sink announcement` |
| 13 | `audio_passthrough_eac3` — E-AC3 passthrough | same | same, E-AC3 encoding | dimmed + `DISABLED — the audio sink did not announce E-AC3 passthrough` (`SettingsGate.kt:136-140`) | same |
| 14 | `audio_passthrough_atmos` — Atmos passthrough | same | same, JOC/Atmos encoding | dimmed + `DISABLED — the audio sink did not announce Atmos passthrough` (`SettingsGate.kt:141-145`) | same |
| 15 | `multiview` — Multiview | `budget.maxPanels` | derived from the RAM class (2 GB → 2 panels, other → 4) (`BudgetPolicy.kt:102-106`) | dimmed + `DISABLED — this device offers fewer panels than the 2-panel base` (`SettingsGate.kt:146-151`) | `SettingsGateTest#every capability-dependent setting is supported or disabled with a reason` |
| 16 | `picture_in_picture` — Picture-in-picture gate | `budget.allowPip` | policy constant `Mechanics.Decoder.pip_enabled` (true), not a probe field | dimmed + `DISABLED — picture-in-picture is not allowed on this profile` (`SettingsGate.kt:152-156`) | same gate test |
| 17 | `resolution_4k` — Native 4K | `capabilities.native4k` | declared `decode.maxWidth/Height` classify 4K; on 2 GB it must also be thermally sustained (`CompatibilityPolicy.kt:90-102`; `BudgetPolicy.kt:116-121,194-204`) | dimmed + `DISABLED — native 4K is not sustained by the codec and thermal facts` (`SettingsGate.kt:157-161`) | `BudgetPolicyTest#the 2 GB ceiling is 1080p60 and 4K is only an upscale when thermal facts miss`; `SettingsGateTest#a 2 GB profile disables 6K, native 4K and tunnel` |
| 18 | `upscale_to_4k` — SR upscale to 4K | `capabilities.upscaleTo4k` | `!native4k` (`CompatibilityPolicy.kt:102`); on a 2 GB profile that is normally true | dimmed + `DISABLED — 4K output is native on this device, so no SR upscale is offered` (`SettingsGate.kt:162-166`) | `CapabilityPolicyTest#a 2 GB profile records the RAM ceiling and the 6K refusal` |
| 19 | `resolution_6k` — 6K | `budget.allowSixK` | `FOUR_GB_PLUS` **and** `totalRamMb >= 4096` **and** declared width >= 5000 px (`BudgetPolicy.kt:175-185`) | dimmed + `DISABLED — 6K needs at least 4096 MB of RAM and a 6K decoder` (`SettingsGate.kt:167-171`) | `BudgetPolicyTest#2 GB never gets 6K, even when the decoder declares it`; `#6K needs both 4 GB of RAM and a 6K decoder row` |
| 20 | `operating_rate` — `KEY_OPERATING_RATE` | `capabilities.operatingRateAllowed` | no probe reads `KEY_OPERATING_RATE`; baseline true, Xiaomi quirk forces false, conservative fallback false | dimmed + `DISABLED — KEY_OPERATING_RATE must never be set on this device` (`SettingsGate.kt:172-176`) | `SettingsGateTest#the Xiaomi quirk disables the operating rate` |
| 21 | `cast_media_session` — GMS MediaSession | `capabilities.gmsMediaSession` | `DeviceFacts.gmsPresent` (probe `AndroidCapabilityProbe.kt:84-85`); Fire TV quirk forces false, conservative fallback false | dimmed + `DISABLED — no GMS MediaSession is created on this device` (`SettingsGate.kt:177-181`) | `SettingsGateTest#the Fire TV quirk switches its own settings off` |

## Rules that shape the matrix

- **2 GB ceiling:** RAM class is measured from `ActivityManager.MemoryInfo.totalMem`; the
  2 GB class caps at 1920x1080@60 unless native 4K is thermally sustained
  (`BudgetPolicy.kt:109-137`). `resolution_4k`/`upscale_to_4k` reflect that. Status:
  STATIC-ONLY; device confirmation BLOCKED.
- **6K never on 2 GB:** gate 19 above; two independent gates (RAM and decoder). Status:
  STATIC-ONLY; device confirmation BLOCKED.
- **Tunnel off by default:** gate 1; only a proven tunneled session could enable it, and the
  Fire TV / Xiaomi quirks force it off. Status: STATIC-ONLY; device BLOCKED.
- **ML on a 2 GB box:** the `any-2gb` quirk removes the neural x4 chain and `real-esrgan-x4`,
  and keeps CAS/RCAS (gates 3-6). Generic ML upscaling (gate 2) remains a profile-level
  capability; the conservative fallback turns it off. Status: STATIC-ONLY; device BLOCKED.

### Known static divergence (documented, not fixed here)

`SettingsCatalog.kt:222` describes the ML-upscaling row as "never on a 2 GB class box", while
the implemented policy keeps `ml.upscaling=true` on a 2 GB profile and lowers only the x4
chain/model (`QuirkPolicy.kt:138-142`, `CompatibilityPolicy.kt:110-115`). This table documents
the implemented behaviour; changing either the description or the policy is a code change owned
by the `:app`/`:core:compat` tasks, not by this documentation task.

## Device verification status

No row in this file is device-verified. The three targets are BLOCKED:
[Mi TV](devices/xiaomi-mitv-4k/summary.md),
[Fire TV](devices/firetv-aftka/summary.md),
[generic](devices/generic-android/summary.md). Turning a row into a verified one requires a
captured device run with the gated settings screen visible (disabled row + reason) and the
probe/dumpsys evidence, saved under `docs/devices/<target>/`. Until then this matrix is a
static contract, not a device claim.

