# :core:compat - probe-driven compatibility policy

Pure Kotlin/JVM (no Android classes on the compile classpath). It turns what the capability
probe measured into the profile the app is allowed to run: ceilings, buffer budget, corrective
quirks and the settings the UI must disable.

The Android side lives elsewhere: `:app` owns `MediaCodecList`/`AudioManager`/`PowerManager`
reads for [DeviceFacts](src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/compat/DeviceFacts.kt),
the Keystore-backed implementation of `EncryptedProfileStore`, and Media3 configuration. This
module never touches a device.

## The law, encoded

- **Probe first, never a model-name ceiling.** Resolution, frame-rate, HDR, codec and 6K
  capability come from measured facts. `model`/`manufacturer` are read only by
  `QuirkPolicy`, and a quirk can only lower a capability (`CompatibilityPolicy.and`/`lower`).
- **Quirks only correct what the probe confirms.** A quirk needs the model identifier *and* the
  confirmation fact from the mechanics contract (`Mechanics.Conformance.quirk_*_confirms`).
- **2 GB never 6K.** `BudgetPolicy.sixKAllowed` requires the 4 GB class, `sixk_min_ram_mb` and a
  declared 6K width.
- **No tunnel default.** `allowTunneled` is `tunnel_default_enabled || probe proved it`, and the
  Fire TV / Xiaomi quirks correct it off.
- **No number outside the contract.** Every threshold is a `Mechanics.*` constant. A grep of
  `src/main` for digits returns only structural `0` comparisons and prose; no cap, budget or
  duration is written here.

## Files

| File | What it holds |
|---|---|
| `DeviceFacts.kt` | the immutable probe record: per-MIME `VideoCodecFacts` (with `KEY_MAX_SUPPORTED_INSTANCES`), audio sink announces, RAM total + memory class, thermal source/status/proxy, API/manufacturer/model/ABI/device, `probeVersion`, `probeFailures` and the coherent-facts rule |
| `BudgetPolicy.kt` | RAM class, cache budget, 1080p60 2 GB ceiling, 6K gate, native-4K-vs-upscale rule, `min(cap, cacheBytes * bitsPerByte / bitrate)` buffer plan, explicit `targetBufferBytes` |
| `QuirkPolicy.kt` | the quirk table (Fire TV, Xiaomi, any 2 GB) with confirmation requirement, correct-only corrections, evidence text and test id |
| `CompatibilityPolicy.kt` | orchestration: facts -> profile, quirk application, degradation list, conservative fallback |
| `ProfilePolicy.kt` | the `ProfilePolicy` seam `:app` consumes (`ProbeDrivenProfilePolicy`, `ConservativeProfilePolicy`) |
| `DeviceProfile.kt` | resolved capabilities/ML/thermal + `Degradation`s + the `EncryptedProfileStore` contract and `ProfileCache` probe-version rule |
| `SettingsGate.kt` | capability-dependent settings -> supported, or disabled with a visible reason |

## Budget rules

| Measured RAM | Class | Cache budget | Panels |
|---|---|---|---|
| `<= 2048 MB` | `TWO_GB` | 32 MiB | 2 |
| `2049 .. 4095 MB` | `MID` | 48 MiB | 4 |
| `>= 4096 MB` | `FOUR_GB_PLUS` | 64 MiB | 4 |

`targetBufferSeconds = min(90, cacheBudgetBytes * 8 / targetBitrateBps)`, floored at 30 s, with a
15 s panic refill. `targetBufferBytes` is always explicit (`= cacheBudgetBytes`), never `-1`.

On the 2 GB class the decode ceiling is `1080p60` and 4K output is an SR upscale; native 4K is
allowed only when the decoder declares it *and* the thermal facts sustain it (platform status
`NONE`/`LIGHT`, or headroom `>= thermal_margin`). 6K is refused regardless.

## Quirk table

| Quirk id | Match | Confirmation | Corrections |
|---|---|---|---|
| `firetv/aftka` | model/device `AFTKA` | `gms_available=false` | tunnel off, AV1 off, Dolby Vision off, SurfaceView path required, no GMS MediaSession |
| `xiaomi/mitv-afmu1` | model/device `MiTV-AFMU1` | `thermal_status_supported=true` | tunnel off, `KEY_OPERATING_RATE` forbidden, decoder instances 1, 90 s SEVERE step-down by 1 rung |
| `any-2gb` | measured RAM `<= 2048 MB` | the same measured RAM fact | ML x4 chain off, sharpen chains `CAS` + `RCAS` only, `real-esrgan-x4` forbidden |

Each `Quirk` carries `evidenceDescription` (for `DEVICE_QUIRKS.md`) and `testId` (the test that
pins its effect). A device with a failed probe gets **no** quirks: confirmation is required.

## Conservative fallback

`CompatibilityPolicy.profile` falls back to 1080p30 SDR / tunnel-off / ML-off when the API level
is outside `21..36`, a probe step failed, the probe wrote another `probe_version`, or the facts
contradict each other. The degradation list quotes the reason. The fallback still respects the
measured RAM class (a 2 GB box keeps its 32 MiB cache and never gets 6K). Nothing throws.

## Test map

| Acceptance | Tests |
|---|---|
| Facts model codec/audio/RAM/thermal/build data | `CapabilityPolicyTest#DeviceFacts models ...`, `#thermal facts declare ...` |
| Buffer formula boundaries, 2 GB vs 4 GB cache, explicit bytes | `BudgetPolicyTest` (formula, range, classes, `target buffer bytes are explicit`) |
| 2 GB vs 4 GB, 6K refusal, 4K/6K on 4 GB when declared | `BudgetPolicyTest#2 GB never gets 6K`, `#6K needs both 4 GB ...`, `#4K follows the declared decoder limits` |
| HDR/DV gating, passthrough only when announced | `CapabilityPolicyTest#HDR and DV ...`, `#HLG ...`, `#passthrough ...` |
| Quirk needs model + confirmation, each effect | `QuirkPolicyTest` |
| Quirks never raise a ceiling | `QuirkPolicyTest#a quirk never raises or invents a resolution ceiling` |
| Conservative fallback | `CapabilityPolicyTest#a probe failure ...`, `#incoherent facts ...`, `#stale probe version ...`, `#nothing throws ...` |
| Settings gate cannot enable unsupported | `SettingsGateTest#no unsupported option can be enabled` |
| Persistence contract + probe-version rule | `ProfilePersistenceTest` |

Run it with:

```
.\app\port\gradlew.bat -p app\port :core:compat:test
```
