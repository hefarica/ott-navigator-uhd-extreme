# README histórico conservado antes del cierre documental REA-0

Este texto pertenece a cortes anteriores. Para estado vigente consultar [STATE.md](STATE.md) y el README de la raíz. Las expresiones «this session», «today» y «current» no describen la ejecución REA final.

# OTT Navigator UHD Extreme — Android port

Native Kotlin port of the OTT Navigator UHD Extreme prototype: a TV-capable Android app
(`:app`) with a probe-driven compatibility layer, Media3 playback and the Xtream/M3U/XMLTV
ingestion path, plus 14 supporting library modules.

**Current status: build is green; every device criterion is BLOCKED; the release APK is
unsigned.** The gate-by-gate truth table with dates, commits and evidence is
**[docs/STATE.md](docs/STATE.md)**. This README was rewritten in G1-b because the previous
phase-1 text claimed that `:app` did not exist and that no APK could be built; both statements
were false.

## Status at a glance

| item | status | evidence |
|---|---|---|
| G0 access + real inventory audit | **DONE** | [docs/ACCESS.md](docs/ACCESS.md), [docs/AUDIT.md](docs/AUDIT.md) (51 FUNCIONAL / 6 STUB / 0 ROTO / 6 FALTA), commit `5f008be` |
| G1 clean build, base + full × 3 ABI | **DONE** (t43) | [docs/BUILD.md](docs/BUILD.md) append t43; 6 APKs; `assembleBaseRelease` exit 0 + size gate PASS |
| G2 device access (ADB) | **INDETERMINATE** | a Xiaomi runtime answers ADB but is a **MISMATCH** (`MiTV-AFMU1`, API 34/S905X5M ≠ expected `MiTV_AFMU1`/API 30); Fire TV and generic offline. 0 target PASS ([docs/G2_STARTUP.md](docs/G2_STARTUP.md)) |
| G3 real panel login | **PENDING / INDETERMINATE** | host probe only ([docs/G3_LOGIN_HOST.md](docs/G3_LOGIN_HOST.md)); app auth depends on G2; no real credentials |
| G4 first frame on a device | **PENDING** | code exists; no device execution |
| G5 30× zapping on a device | **PENDING** | static zap tests only; real zapping needs G2/G3 |
| G6 quality aggression / engines | **PENDING / INDETERMINATE** | shaders/LL/Lua not wired, libmpv unavailable, VVC decode blocked, Conviva blocked, no `.so` |
| G7 signed release / distribution | **PENDING** | release compiles but is unsigned; no keystore/signingConfig/CI |

Static test evidence: the t33 matrix recorded **738 test executions, 0 failures** (26 designed
skips) on commit `c201102`. That matrix was **not re-executed in G1-b**, so it is cited evidence,
not a fresh result; the source diff from `c201102` to `fix/playback` contains no production code
change (docs/evidence only), verified with `git diff --name-only`.

## What exists

`settings.gradle.kts` includes **15 modules** (`:app` + 14 libraries):

```
:app                 Compose-for-TV UI, probe, encrypted profile, budget/quirks, settings gate,
                     Media3 playback controller, foreground playback service, Live/EPG ingestion
:core:mechanics      generated numeric contract (VALUE_COUNT = 184, SOURCED_COUNT = 158)
:core:compat         DeviceFacts -> DeviceProfile, budget, quirks, SettingsGate
:core:player         EngineId/PlayerEngine contract + deterministic fallback selector
:core:modules        module registry / flag contract
:core:net            strict Xtream client, M3U/M3U8 + XMLTV parsers, URL builders, tests
:player:media3       placeholder (real Media3 engine currently lives in :app/PlaybackController)
:player:mpv          placeholder (libmpv is UNAVAILABLE on this host)
:qoe:api, :qoe:otel  QoE sink API/registry/dispatcher and OpenTelemetry mapping
:qoe:conviva         compiles against stubs (real SDK + customer key BLOCKED)
:module:shaders      shader assets + chains + frame-budget policy (not wired into the player)
:module:vvc          VVC probe/policy only (software decode BLOCKED)
:module:lua          Lua module contract/sandbox (real Lua lives in the absent mpv)
:module:ll           low-latency module contract (not wired)
```

Verified in this session: `include(":app")` is at `settings.gradle.kts:52`, and
`app/build.gradle.kts` pins `compileSdk = 36`, `targetSdk = 36`, `minSdk = 21`, flavours
`base`/`full` and ABI splits `arm64-v8a`, `armeabi-v7a`, `x86_64` (`universalApk=false`).

The app is not a shell: it contains the capability probe (MediaCodecList/CodecCapabilities,
audio sink encodings, thermal API/proxy, Fire OS detection), the encrypted `DeviceProfile`
store, the RAM/thermal budget and probe-gated quirks, the Compose-for-TV settings list that
visibly disables unsupported options with a reason, the Media3 TS/HLS player with 1 Hz
`UHDSTATS`, the foreground playback service, and the Live/EPG ingestion tab (Xtream base-URL
switch with encrypted credentials, lists/EPG/catch-up). See
[docs/INGESTION.md](docs/INGESTION.md) and [docs/COMPATIBILITY.md](docs/COMPATIBILITY.md).

## Toolchain (verified / cited)

| piece | value | source |
|---|---|---|
| Gradle wrapper | 8.11.1 | `gradle/wrapper/gradle-wrapper.properties` (AUDIT §2) |
| AGP / Kotlin | 8.9.2 / 2.1.20 | root `build.gradle.kts` (AUDIT §2) |
| compileSdk / targetSdk / minSdk | 36 / 36 / 21 | `app/build.gradle.kts` (verified this session) |
| build-tools | 36.0.0 | t43 `aapt2` badging |
| JDK | 17 | CI-free local builds (BUILD.md) |

## Build and test

The shared AgentTeams workspace must serialize Gradle, otherwise concurrent builds corrupt the
Kotlin incremental caches:

```
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks "clean :app:assembleBaseDebug :app:assembleFullDebug" -ExtraArguments "--console=plain"
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":app:assembleBaseRelease"
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":core:net:testDebugUnitTest :app:testBaseDebugUnitTest :app:testFullDebugUnitTest"
```

**Flavored task names only.** `:app:assembleDebug` / `:app:testDebugUnitTest` do **not** exist
after the `base`/`full` flavors (Gradle reports the task as ambiguous). Use
`:app:assembleBaseDebug`, `:app:assembleFullDebug`, `:app:testBaseDebugUnitTest`,
`:app:testFullDebugUnitTest`.

`assembleRelease` **compiles** (t43 built `:app:assembleBaseRelease`, exit 0, size gate PASS) but
the APK is **unsigned** until a later gate adds signing. Verified in this session: the outputs
are named `app-base-<abi>-release-unsigned.apk`, `app/build.gradle.kts` declares no
`signingConfig`, and `apksigner verify` answers
`DOES NOT VERIFY — ERROR: Missing META-INF/MANIFEST.MF`. Distribution/signing is gate **G7** in
AUDIT §5; the t45 brief mentioned G3 — that discrepancy is unresolved and no signing should be
assumed today.

## Artifacts of record (G1 / t43)

Hashes recomputed in this session on the existing files and matching t43:

| artifact | bytes | sha256 |
|---|---|---|
| `app-base-<abi>-debug.apk` (all 3 ABI) | 11,883,928 | `1C2AF10E5E73F9800B7724AB024CEE9396B4029D7AE92FC08B5A2B5D59F5743C` |
| `app-full-<abi>-debug.apk` (all 3 ABI) | 11,893,303 | `C8BE73C05D8E706660B0967249C65C92A5ACAE6DA715CA69EED6204A6443E675` |
| `app-base-<abi>-release-unsigned.apk` (all 3 ABI) | 2,067,468 | `9CFD645B7141D840E87909F0B5B3043BC59C044C1345AACBE7E50BC23558ED64` |

Paths: `app/port/app/build/outputs/apk/{base,full}/debug/` and
`app/port/app/build/outputs/apk/base/release/`. The three ABI files of one flavor are
byte-identical today because the APK packages no `.so` yet.

The earlier `c201102` hashes (base debug `C840DAEC…`, full debug `5119DA04…`, release
`17602121…`) are **historical and superseded** by the clean-build hashes above; a clean build
produced different debug bytes ([docs/BUILD.md](docs/BUILD.md) t43 §5). Do not reuse them as a
lock.

## Device status

**0 device PASS.** All three targets are BLOCKED:

| target | status | evidence |
|---|---|---|
| Xiaomi Mi TV Stick 4K (`MiTV_AFMU1`) | **INDETERMINATE** — a Xiaomi runtime (API 34, `MiTV-AFMU1`, S905X5M) answers ADB at 192.168.1.2:5555 but is a **MISMATCH**; the expected t8 target was not present, and cold start on the alternate runtime missed the target (1/5 under 2.5 s) | [docs/G2_STARTUP.md](docs/G2_STARTUP.md), [docs/devices/xiaomi-mitv-4k/summary.md](docs/devices/xiaomi-mitv-4k/summary.md) |
| Fire TV Stick 4K (`AFTKA`) | BLOCKED — not on the LAN | [docs/devices/firetv-aftka/summary.md](docs/devices/firetv-aftka/summary.md) |
| generic Android (phone/emulator) | BLOCKED — no runtime available | [docs/devices/generic-android/summary.md](docs/devices/generic-android/summary.md) |

Resume path after physically enabling ADB on a stick:

```
pwsh -NoProfile -File app/port/scripts/device/preflight.ps1 -Require xiaomi-mitv-4k -ScanLan -EvidenceDir app/port/docs/devices/xiaomi-mitv-4k
pwsh -NoProfile -File app/port/scripts/device/acceptance.ps1 -Target xiaomi-mitv-4k -Minutes 120 -Interval 60 -TsUrl http://192.168.1.3:18080/live.ts -HlsUrl http://192.168.1.3:18080/live.m3u8
```

## Documentation

- **[docs/STATE.md](docs/STATE.md)** — gate table G0–G7, commits, artifacts, logs/secrets policy
  and what remains unverified (start here).
- [docs/AUDIT.md](docs/AUDIT.md) — real inventory of 63 rows, stubs and gaps.
- [docs/BUILD.md](docs/BUILD.md) — append-only build history; t43 is the clean G1 build.
- [docs/ACCEPTANCE.md](docs/ACCEPTANCE.md) — t33 static/device matrix (device rows BLOCKED).
- [docs/ACCESS.md](docs/ACCESS.md), [docs/G3_LOGIN_HOST.md](docs/G3_LOGIN_HOST.md) — access method
  and host login probe (not an app-device PASS).
- [docs/G2_STARTUP.md](docs/G2_STARTUP.md) — G2 startup/identity attempt 1: the reachable Xiaomi
  runtime is a MISMATCH; cold start on it missed the target; no target PASS.
- [docs/INGESTION.md](docs/INGESTION.md), [docs/COMPATIBILITY.md](docs/COMPATIBILITY.md),
  [docs/DEVICE_QUIRKS.md](docs/DEVICE_QUIRKS.md), [docs/MODULES.md](docs/MODULES.md),
  [docs/TEST_HOOKS.md](docs/TEST_HOOKS.md).
- [docs/QA_REPORT.md](docs/QA_REPORT.md) is a **phase-1 historical** report (it predates the app
  and the APK); do not read it as current status.

## Secrets and logs

- No keystore, `.env`, `.jks` or `.keystore` is committed. `.gitignore` covers
  `keystore.properties`, `.env`, `.env.*` (keeping `server/.env.example`), `*.jks`,
  `*.keystore`, `*.log` and `/logs/`; device evidence logs under
  `docs/devices/evidence/logs/` are explicitly re-included because documents cite them.
- The panel credentials are entered at runtime and stored with `EncryptedSharedPreferences`
  (API 23+); the only committed account is the synthetic `demo`/`demo` fixture.
- Access to GitHub uses `gh` + git credential helper; no token is written to the repo
  ([docs/ACCESS.md](docs/ACCESS.md) §5).

## Not verified in this session (honest limits)

The 738-test matrix (cited from t33), every device execution, the real-panel login/equivalence,
Conviva SDK, libmpv, VVC software decode, wired shaders/LL, signed release and CI are **not**
verified here. See [docs/STATE.md](docs/STATE.md) §9.
