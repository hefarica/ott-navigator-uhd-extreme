# Modules

Status: **skeleton** delivered by t17. The API, the registry, the contract-test template and the
flag-persistence contract are real and tested today; every row marked **PLACEHOLDER** below is
filled by the task that owns that module. No APK size is claimed here: sizes are measured by the
owning task and the release size gate, never estimated.

## What a module is

- `ModuleId` (`app/port/core/modules`) is the stable identity: `wire`, owning `gradlePath`,
  `displayName`, `heavy`, `fullFlavorOnly`. `wire` matches the `MODULE_ID` the Gradle module
  already declares, so a stored flag and the compiled module agree on one name.
- `Module` is the contract: `id`, `running`, `availability(context)`, `start(context)`, `stop()`.
  `start`/`stop` are idempotent. A module never decides to start itself.
- `ModuleAvailability(available, reason)` is the module's own answer; an unavailable answer must
  carry a human-readable `reason` (enforced by `require`).
- `ModuleState(available, enabled, reason)` is the registry's resolved answer. Invariants enforced
  in the constructor: an unavailable module is never enabled, and every disabled/unavailable
  module carries a reason.
- `ModuleContext(profile, flavor)` is what the registry hands a module: the resolved
  `DeviceProfile` plus the build flavor (`BASE` / `FULL`).
- `ModuleRegistry` is built explicitly, never by reflection:
  `ModuleRegistry.builder(profile, flavor[, flags]).register(module).build()`. `states()` returns
  one state per planned `ModuleId` in declaration order, including modules this build does not
  contain (they report unavailable, they are not hidden).

## How a module state is resolved

In this order; the first refusal wins and supplies the reason:

1. the module is not compiled into this build (`not compiled into this build`), or it is
   `fullFlavorOnly` and this is the base flavor (`only compiled into the full flavor`);
2. the probe verdict in `DeviceProfile.moduleStates[wire]` says unavailable - its reason is shown
   verbatim. The probe always wins over a module that claims to be available;
3. the module's own `availability(context)` says unavailable;
4. the persisted flag in `DeviceProfile.moduleFlags[wire]`, or the module default. `heavy` modules
   default to disabled (`heavy module: disabled by default`); an explicit `false` reports
   `disabled in settings`.

`ModuleRegistry.start(id)` returns `Started`, `Refused(id, reason)` or `Failed(id, cause)`; it can
never start a module whose state is unavailable or disabled. `startEnabled()` starts exactly the
enabled modules in `ModuleId` order; `stopAll()` stops every running module, newest registration
first.

## Flag persistence

The serialized form is a plain `Map<String, Boolean>` keyed by `ModuleId.wire`. That map is the
`DeviceProfile.moduleFlags` field, so module opt-in travels in the same encrypted profile blob as
the rest of the device profile. `ModuleFlags` owns the contract:

- `defaults()` - one entry per planned module, heavy modules off;
- `resolve(stored)` - fill absent ids with the default, drop ids this build does not know;
- `encode(flags)` / `decode(text)` - canonical `wire=true;wire=false` form in `ModuleId` order;
- `ModuleFlagStore` - the storage seam (`InMemoryModuleFlagStore` for tests and first run).

## Contract test every module must pass

`ModuleContract.verify(module, context)` (plain Kotlin, no test-framework dependency) drives
availability, start, start-again, stop, stop-again and returns the violations; an empty list is a
pass. A deliberately broken module fails it, and t17 proves both directions. Every module's test
suite must call it with a real `ModuleContext` before the module ships.

## Planned modules

Flavor column: `base + full` means compiled into both flavors; `full only` means the base build
must not contain it (`fullFlavorOnly = true`). "Activation condition" is the runtime gate on top
of the flag; "size" stays PLACEHOLDER until the owning task measures the built APK.

| Module | ModuleId (`wire`) | Gradle project | License | Flavor | Activation condition | APK size | Contract test |
|---|---|---|---|---|---|---|---|
| module-registry | - (the registry itself) | `:core:modules` | Project code (no third-party component) | base + full | Always: the app builds the registry at start from the encrypted `DeviceProfile` | PLACEHOLDER (not measured; registry is Kotlin/JVM only) | `:core:modules:test` (exists today) |
| shaders (SR / filters) | `SHADERS` (`module-shaders`) | `:module:shaders` | Anime4K MIT; AMD FidelityFX FSR MIT (EASU+RCAS reference + GLSL pass); AMD CAS MIT; NVIDIA NIS MIT; in-house MIT RCAS mpv adaptation (see the asset table below) | base + full | Probe allows a GPU chain, the profile's ML cap permits it, and the user flag is on (heavy - off by default). Chain + frame-budget policy implemented in t20; device frame-time measurement is BLOCKED until a target is attached | Vendored payload: 13 files / 236,589 B (231 KiB) + 3,341 B manifest, packaged under `assets/shaders/` (239,930 B). Base debug APK 11,744,758 B / 11.201 MiB (t20 delta vs the t17 base: +526,708 B / +0.502 MiB, which also carries the media3-effect code); base release 1,939,060 B / 1.849 MiB; both far below the 45 MiB gate | `:module:shaders:testDebugUnitTest` (exists today: 43 tests / 0 failures) |
| vvc | `VVC` (`module-vvc`) | `:module:vvc` | vvdec BSD-3-Clause-Clear; FFmpeg LGPL-2.1-or-later (build-flag dependent) | base + full (wired in base) | Probe-driven detection only; software decode is capped at 1080p30 with visible degradation. Lands with t27 | PLACEHOLDER (measured by t27) | `:module:vvc:testDebugUnitTest` (planned with t27) |
| lua | `LUA` (`module-lua`) | `:module:lua` | Lua 5.4 MIT | base + full | A whitelisted, hash-verified script is installed and the flag is on (heavy - off by default). 250 ms watchdog, sandbox and permission wall land with t28 | PLACEHOLDER (measured by t28) | `:module:lua:testDebugUnitTest` (planned with t28) |
| ll (low latency) | `LL` (`module-ll`) | `:module:ll` | Project code (no third-party component) | base + full | CMAF/fMP4 low-latency profiles requested and the probe confirms the path (heavy - off by default). Fixtures and LiveConfiguration land with t26 | PLACEHOLDER (measured by t26) | `:module:ll:testDebugUnitTest` (planned with t26) |
| qoe-api | `QOE_API` (`qoe-api`) | `:qoe:api` | Project code (no third-party component) | base + full | Always: the QoE sink registry every backend implements; non-blocking dispatcher lands with t18 | PLACEHOLDER (measured by t18) | `:qoe:api:test` (planned with t18) |
| qoe-otel | `QOE_OTEL` (`qoe-otel`) | `:qoe:otel` | OpenTelemetry Apache-2.0 | base + full | An OTLP endpoint is configured and the flag is on; spans/sampling/failure isolation land with t22 | PLACEHOLDER (measured by t22) | `:qoe:otel:testDebugUnitTest` (planned with t22) |
| qoe-conviva | `QOE_CONVIVA` (`qoe-conviva`) | `:qoe:conviva` | Conviva proprietary (commercial licence; AAR is never committed) | full only | Full flavor, Conviva credentials configured, flag on (heavy - off by default). Stub/AAR isolation and auto-disable land with t29 | PLACEHOLDER (measured by t29) | `:qoe:conviva:testDebugUnitTest` (planned with t29) |
| mpv engine | `MPV_ENGINE` (`player-mpv`) | `:player:mpv` | libmpv **GPLv2-or-later if ever shipped** — nothing is shipped today | full only | Full flavor, flag off: **unavailable on this host (see `NATIVE_ENGINE.md`)**; `:player:mpv` holds only the placeholder and Media3 remains the sole engine |
| ingestion | `INGESTION` (`core-net`) | `:core:net` (+ `:app` UI) | Project code (no third-party component) | base + full | Always: Xtream/M3U/XMLTV client, list/EPG/catch-up and base-URL switch land with t32 | PLACEHOLDER (measured by t32) | `:core:net:testDebugUnitTest` (planned with t32) |

## Player engine contract (today)

`app/port/core/player` carries the pure-JVM engine contract the player tasks implement:
`EngineId`, `MediaSpec(url, StreamFormat, ContentMeta)`, `PlayerStats(droppedFrames, bufferMs,
rung, codecMime, thermalStatus, playerState)`, `VideoSurface` (the SurfaceView-compatible
abstraction `:app` implements), `ShaderChain`, `PlayerEngine` (`attachTo`, `prepare`, `play`,
`pause`, `seekTo`, `setRung`, `setShaderChain`, `stats`, `release`) and `PlayerEngineSelector`.

The selector is deterministic: the first candidate is the primary engine, and after
`Mechanics.Player.engine_fallback_failures` consecutive failures on the engine in use it moves to
the next candidate. A success resets the counter but does not move back; `reset()` returns to the
primary. With no candidates it reports no engine instead of guessing.

## Shader path (t20)

`app/port/module/shaders` resolves the four mechanics ladder chains into ordered passes, guards
the GPU frame budget, and emits the Media3 effect list and the mpv/libplacebo descriptor from the
same chain. Nothing here is device-verified: frame times are measurements, so the whole
frame-budget policy is unit-tested on the JVM and **device frame-time measurement is BLOCKED**
until a target is attached.

### Chain mapping (one pass per mechanics token)

| Mechanics chain | Tier | Ordered passes |
|---|---|---|
| `x2 SR + CAS + RCAS` | `tier-1080p` | SR upscale x2 (Anime4K upscale) -> CAS -> RCAS |
| `x2.7 SR + deband + tone-map PQ to HLG` | `tier-1440p` | SR upscale x2.7 (Anime4K upscale) -> deband -> PQ->HLG |
| `x4 SR + deband + tone-map PQ to HDR10 + dither` | `tier-2160p` | SR upscale x4 (Anime4K upscale) -> deband -> PQ->HDR10 -> dither |
| `x1.5 SR + detail synthesis + dither` | `tier-6k` | SR upscale x1.5 (Anime4K upscale) -> detail synthesis (Anime4K restore) -> dither |

The chain texts are the mechanics constants (`Mechanics.Ladder.chain_*`); an unknown text or an
unmapped token returns `ShaderChainOutcome.Unknown` with a reason and never runs. The same chain
converts to the `:core:player` `ShaderChain` (id = tier wire) for `PlayerEngine.setShaderChain`.

### Frame budget (policy from `Mechanics.Shader`)

- rolling window `Mechanics.Shader.frame_window_frames` (120 frames);
- the p95 of a full window (`frame_p95_quantile` = 0.95) is compared with
  `frame_budget_ratio` (0.9) x the nominal frame interval;
- on a breach the **last appended pass** is disabled, a `FrameBudgetEvent.Reverted` is emitted
  and logged; while reverted no second pass is dropped (hysteresis);
- recovery needs a **full clean window** (every frame of a whole window within budget), then the
  pass is restored with `FrameBudgetEvent.Recovered` and logged; an empty chain is left alone;
- `recordFrame` never throws: a pathological duration can only produce an event.

### Media3 path (`GlesEffectFactory` + `Media3EffectSwitcher`)

One ordered `Effect` per pass: SR = `LanczosResample`, CAS/RCAS/detail = separable sharpening
convolution, deband = `GaussianBlur`, tone map = `RgbMatrix` colour matrix. The switch is guarded
by API 21 + GLES 2.0; when the guard fails the sink receives an **empty effect list** (a no-op,
playback never breaks), and `switchTo` never throws. The sink is the app's
`ExoPlayer.setVideoEffects` adapter.

Explicit Media3 1.4.1 limitations (documented, not hidden): there is no per-pixel dither effect,
so the dither pass is an explicit `PassthroughGlEffect` marker listed in
`GlesEffectPlan.passthroughPasses`; and a matrix cannot perform the PQ EOTF/OETF curve, so the
tone-map pass is a linear-light gain matrix while the platform colour pipeline handles the
transfer function.

### mpv / libplacebo path (`MpvShaderDescriptor`)

`describe(chain, existingVf)` emits `glsl-shaders` (Anime4K upscale/restore, in-house RCAS
adaptation), an ordered `vf` chain (`cas` for CAS, `deband`), and options (`tone-mapping`,
`target-trc`, `dither-depth`). Every caller `existingVf` entry is preserved first and never
duplicated; the native engine itself lands with its own task.

### Vendored assets (MIT only; manifest = `assets/shaders/SHA256SUMS`)

Provenance is pinned by commit in the manifest, which stores the full raw URL, byte size,
SHA-256 and license path for every row. `ShaderAssetTest` re-hashes every row and fails on a
mismatch, a missing file or a missing license. Regenerate with
`python app/port/module/shaders/tools/gen_shader_manifest.py`.

| Asset | Bytes | License | Provenance |
|---|---|---|---|
| `anime4k/Anime4K_Upscale_CNN_x2_M.glsl` | 37,685 | MIT (`LICENSES/Anime4K-LICENSE.txt`) | `bloc97/Anime4K` @ `7684e95` |
| `anime4k/Anime4K_Restore_CNN_M.glsl` | 35,916 | MIT (`Anime4K-LICENSE.txt`) | `bloc97/Anime4K` @ `7684e95` |
| `fsr/ffx_fsr1.h` (EASU + RCAS reference) | 60,310 | MIT (`LICENSES/FSR-LICENSE.txt`) | `GPUOpen-Effects/FidelityFX-FSR` @ `a21ffb8` |
| `fsr/FSR_Pass.glsl` (EASU/RCAS GLSL) | 4,453 | MIT (`FSR-LICENSE.txt`) | `GPUOpen-Effects/FidelityFX-FSR` @ `a21ffb8` |
| `cas/ffx_cas.h` (CAS reference) | 60,828 | MIT (`LICENSES/CAS-LICENSE.txt`) | `GPUOpen-Effects/FidelityFX-CAS` @ `9fabcc9` |
| `nis/NIS_Main.glsl` | 3,168 | MIT (`LICENSES/NVIDIA-NIS-LICENSE.txt`) | `NVIDIAGameWorks/NVIDIAImageScaling` @ `35e13ba` |
| `nis/NIS_Config.h` | 27,335 | MIT (`NVIDIA-NIS-LICENSE.txt`) | `NVIDIAGameWorks/NVIDIAImageScaling` @ `35e13ba` |
| `mpv/rcas.glsl` | 1,378 | MIT in-house adaptation (`LICENSES/UHD-Extreme-Shaders-LICENSE.txt`) | in-house, clearly labelled NOT byte-identical to the AMD HLSL |
| 5 x `LICENSES/*-LICENSE.txt` | 1,063 + 1,094 + 1,094 + 1,178 + 1,087 | MIT texts | upstream license files, pinned in the manifest |

No GPL text and no binary payload is vendored; the test checks both.

## Runtime integration points

- `:app` builds the profile (`:core:compat`), then
  `ModuleRegistry.builder(profile, Flavor.valueOf(buildFlavor), profile.moduleFlags)`.
- Module settings read `registry.states()`: a `reason` is what the settings screen shows next to a
  disabled row - unsupported options are visible, never hidden.
- Flag writes go through the app's `ModuleFlagStore` implementation backed by the encrypted
  profile store, then `DeviceProfile.moduleFlags` is updated and the registry rebuilt.
- Engine implementations live in `:player:media3` (base) and `:player:mpv` (full) and implement
  `PlayerEngine`; `FallbackEngineSelector` only counts failures.
