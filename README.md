# OTT Navigator UHD Extreme · Cristal

**Continuidad del directo · 13 dic 2026.** La 45 incorpora una ventana de lectura móvil y se instaló como piloto en el Xiaomi. La continuidad sin microcortes sigue pendiente de certificación. La 31 se conserva como respaldo. Ver el [plan preventivo](docs/PLAN-PREVENTIVO.md), los [perfiles LAB](docs/MAPA-BUFER.md), el [registro de las pruebas](docs/evidence/reserva-45.json) y el [simulador para abrir localmente](docs/Reserva-en-directo.html).

**Piloto 39 en Xiaomi.** La base de retorno sigue siendo la 31. Ver [recuperación y pruebas en TNT 4K](docs/CONTINUIDAD-EN-DIRECTO.md) y [huella y tiempos de la 39](docs/evidence/directo-39.json). La medición del corte controlado y la del corte espontáneo corresponden a condiciones distintas.

**Punto de retorno de Xiaomi 31** · [Código etiquetado](https://github.com/hefarica/ott-navigator-uhd-extreme/tree/xiaomi-retorno-31-20261213) · [Huella de la copia instalada](docs/SSOT-APK.md) · [Cómo restaurarla](docs/SOP-APK.md) · [Mediciones del directo](docs/evidence/live-edge-31-2026-12-13.json)

El 13 de diciembre se recuperó la reproducción en el Xiaomi con Cristal 31. La señal observada fue 720p sobre superficie UHD, con salida PCM y descartes de vídeo pendientes de optimizar. Las ramas `respaldo/continuidad-33-20261213` y `respaldo/guia-36-20261213` conservan las pruebas posteriores.

[Inventario de la 31](docs/INVENTARIO-31.md) y [resguardo verificado de la APK](scripts/Guardar-ApkValidada.ps1). El retorno de Xiaomi conserva el binario original. Las pruebas de continuidad y portada se mantienen en ramas independientes.

**Corte del 13 de diciembre de 2026** · Android TV · Kotlin, Compose y Media3 1.8.1 · Rama de integración `ui/cristal-rea`

UHD Extreme busca que una señal IPTV se pueda ver de principio a fin en un reproductor compacto conectado a un televisor 4K. El reto práctico es decidir cuándo dedicar recursos a mejorar el detalle y cuándo reservarlos para que avancen el sonido y la imagen.

**Hito en el Xiaomi MiTV-AFMU1.** En Sky Sports Main Events 4K, canal 4441 del catálogo de prueba, recuperamos una pista AAC identificada por el transporte como Dolby. En el piloto anterior de la versión 29 se observaron vídeo HEVC de 3840 × 2160, presentación a 50 fps en una ventana corta y salida PCM estéreo a 48 kHz. La apertura requirió un reintento. La sincronía labial sigue pendiente de verificación en el televisor.

| Para qué | Documento |
|---|---|
| Saber qué incluye esta APK y qué queda abierto | [SSOT de la APK](docs/SSOT-APK.md) |
| Compilar, actualizar, ajustar el audio y volver a la versión anterior | [SOP de operación y pruebas](docs/SOP-APK.md) |
| Entender las decisiones de diseño, los resultados y el futuro del proyecto | [White Paper](docs/WHITE-PAPER-UHD.md) |
| Contrastar los números del canal con las observaciones | [Registro técnico del 4441](docs/evidence/sky-4441-2026-12-13.json) |

### En el televisor

1. Con la cuenta configurada, abre **Directo**. Usa izquierda y derecha para navegar entre grupos, canales y programación. El número de canal depende de tu lista.
2. Pulsa **OK** para abrir el panel de reproducción. **A/V** ajusta el sonido en canales con PCM. Si se oye antes, pulsa derecha. Si llega después, pulsa izquierda. **OK** guarda y **Atrás** cancela.
3. En **LAB** empieza en Automático. Usa Estabilidad para proteger la reserva o Detalle cuando el dispositivo tenga margen. La app funciona sin claves de un modelo de lenguaje ni de Telegram.

Esta rama contiene una compilación de prueba. La homologación sigue abierta en los tres equipos objetivo. Los requisitos vigentes se encuentran en [SPEC-INAPP-4K](SPEC-INAPP-4K.md) y [ADR-0001](docs/adr/ADR-0001-SUCCESSION.md).

---

## Referencia técnica anterior a Cristal

Se conserva a continuación la documentación previa para reproducir los ensayos históricos. Para interpretar resultados de esta rama, consulta primero el SSOT del corte.

# OTT Navigator UHD Extreme — Android port

Native Kotlin port of the OTT Navigator UHD Extreme prototype: a TV-capable Android app
(`:app`) with a probe-driven compatibility layer, Media3 playback and the Xtream/M3U/XMLTV
ingestion path, plus 14 supporting library modules.

**UI replica (2026-12-11):** the product surface is now a measured replica of the original
`studio.scillarium.ottnavigator` 1.7.6.1 home: 56 dp rail, original wallpaper, Fira Sans
Condensed + Material Design Icons, three central tiles, bottom row and side panels. Evidence
and scope: **[docs/UI_REPLICA.md](docs/UI_REPLICA.md)**; reference screenshots in
`docs/devices/evidence/original-*.png` and `replica-*.png`. Submenus and premium modules are
still being wired, so this is not declared an exact complete clone.

**Reference branch:** `fix/playback`. `master` is behind and is **not** the product
reference until it is explicitly updated; a clean read of `master` may show older phase-1 text.

**Gate status:** build green; release APK signed and verified; **cold start is FAIL**
(0/5 runs under 2.5 s on the corrected Xiaomi target); device rows below are FAIL/BLOCKED
where measured, never PASS by absence of evidence.

The gate-by-gate truth table with dates, commits and evidence is
**[docs/STATE.md](docs/STATE.md)**, the acceptance matrix with current hashes is
**[docs/ACCEPTANCE.md](docs/ACCEPTANCE.md)** and the seven-gate report is
**[docs/QA_REPORT.md](docs/QA_REPORT.md)**.

**License / replica scope:** root **[LICENSE](LICENSE)** is proprietary
(“All rights reserved”); third-party texts are in **[THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md)**
and `LICENSES/`. Read **[docs/REPLICA-SCOPE.md](docs/REPLICA-SCOPE.md)** before distributing:
the extracted wallpaper is private-parity only, and Fira/Material icons carry their own notices.

## Status at a glance

| item | status | evidence |
|---|---|---|
| G0 access + real inventory audit | **DONE** | [docs/ACCESS.md](docs/ACCESS.md), [docs/AUDIT.md](docs/AUDIT.md) (51 FUNCIONAL / 6 STUB / 0 ROTO / 6 FALTA), commit `5f008be` |
| G1 clean build, base + full × 3 ABI | **DONE** (t43) | [docs/BUILD.md](docs/BUILD.md) append t43; 6 APKs; `assembleBaseRelease` exit 0 + size gate PASS |
| G2 device access (ADB) | **FAIL cold start; device access BLOCKED** | corrected Xiaomi runtime `MiTV-AFMU1` (API 34/S905X5M, 2 GB): cold start **4162/3760/4003/3840/3828 ms → 0/5 <2.5 s**, median 3840 ms; no crash/ANR. The older alternate-runtime 1/5 is historical, not the corrected target. Fire TV/generic offline. **0 target PASS** ([docs/G2_STARTUP_FIX.md](docs/G2_STARTUP_FIX.md), [docs/G2_STARTUP.md](docs/G2_STARTUP.md)) |
| G3 real panel login | **HOST + APP HTTP PASS (emulator); HTTPS INDETERMINATE** | host/app: login 200 `auth=1`, 737 categorías, 26 525 canales; app auto-resumes the encrypted session after restart (fix `13275e9`); HTTPS :25463 has no listener; invalid credentials return 513 (provider deviation) ([docs/G3_LOGIN_HOST.md](docs/G3_LOGIN_HOST.md)) |
| G4 first frame on a device | **TS/HLS executed; long-run dropped INDETERMINATE (external input); first frame FAIL** | Real panel: clean TS >30 min; 3h49 session buffer 24–31 s, RSS 146–156 MB, 0 crashes; the clean repetition received 5 external `channel_up` in 5 s and stalled, so the 12,819 dropped of the long session is **INDETERMINATE, not app FAIL**. HLS 10 min after redirect fix (buffer 22–35 s, RSS 133–155 MB, dropped 0); first PLAYING ~6,2 s (not <4 s); sticks/2 h INDETERMINATE ([docs/PLAYBACK_TEST.md](docs/PLAYBACK_TEST.md)) |
| G5 30× zapping on a device | **PARTIAL (50 real zaps + 20 quality changes OK; visual/audio and sticks pending)** | 50 real stream IDs via debug receiver with `max_connections=1`: 50/50 switches, 0 403/404/timeout, 0 crashes, session intact; 20 quality changes via debug `quality`: 20/20, stream PLAYING, RSS 137 MB, dropped 0; per-change visual/audio capture and sticks not executed |
| G6 quality aggression / engines | **PARTIAL (network cut OK; 403/404/timeout + 2 h pending)** | 10 s network cut during real HLS stayed PLAYING (buffer ~30→27→34 s, no error/crash); loopback retry tests green; real forced 403/404/timeout and 2 h per stick not executed. libmpv/VVC software remain BLOCKED; **GPU GLES shader chain is wired to the player** (t147/t148: CAS/RCAS tier-1080p, 0 dropped, 25 FPS), but SR/HDR/4K are not demonstrated ([docs/NATIVE_ENGINE.md](docs/NATIVE_ENGINE.md)) |
| G7 signed release / distribution / CI | **PARTIAL (signed release + CI + local crash reporting done)** | signed release in `dist/`, `apksigner` exit 0, `audit_no_gms` PASS, CI workflow green with transient-429 retry; local **crash reporting executed** (`UHDCRASH`, redacted file under `files/crashes/`, test 3/3) per [docs/CRASH_REPORTING.md](docs/CRASH_REPORTING.md); 26 `@Ignore` documented as ESTIMADO in [docs/UNRESOLVED.md](docs/UNRESOLVED.md); 2 h on sticks still pending |

Static test evidence: the cited t33 matrix (commit `c201102`) recorded **738 test executions,
0 failures** (26 designed skips). It is historical, not re-executed in G1-b. On the current
`fix/playback` tree the latest focused runs are `:core:net` **77/0**, `:app` **103/0**,
`:core:mechanics` 203/0, plus the server suites (contract 25/25, metadata 12/12, EPG 15/15);
the full matrix must be re-run after the tree stops changing. Signed APK hashes are in
[ACCEPTANCE.md](docs/ACCEPTANCE.md) §7.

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
:player:media3       placeholder contract; the real Media3 engine and shader wiring live in :app/PlaybackController + PlaybackShaderController
:player:mpv          placeholder (libmpv is UNAVAILABLE on this host)
:qoe:api, :qoe:otel  QoE sink API/registry/dispatcher and OpenTelemetry mapping
:qoe:conviva         compiles against stubs (real SDK + customer key BLOCKED)
:module:shaders      shader assets + chains + frame-budget policy; GPU GLES chain wired via :app/PlaybackShaderController (t147/t148), default CAS/RCAS tier-1080p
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
| compileSdk / targetSdk / minSdk | 36 / 36 / 23 | `app/build.gradle.kts` (verified this session) |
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

`assembleRelease` **compiles** (t43 built `:app:assembleBaseRelease`, exit 0, size gate PASS).
The **historical t43 release was unsigned** (`app-base-<abi>-release-unsigned.apk`); that is
not the current distribution artifact. G7 produced a signed release in `dist/` with
`apksigner` exit 0; the signed hash and acceptance record are in
[docs/ACCEPTANCE.md](docs/ACCEPTANCE.md) §7 and [docs/STATE.md](docs/STATE.md). Do not use the
unsigned t43 artifact as the product APK.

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
| Xiaomi Mi TV Stick 4K (`MiTV_AFMU1`) | **FAIL cold start; device access BLOCKED** — corrected runtime `MiTV-AFMU1` (API 34, S905X5M, 2 GB): **0/5** cold starts <2,5 s (4162/3760/4003/3840/3828 ms). The older alternate-runtime **1/5** is historical and not the corrected target. No target PASS. | [docs/G2_STARTUP_FIX.md](docs/G2_STARTUP_FIX.md), [docs/devices/xiaomi-mitv-4k/summary.md](docs/devices/xiaomi-mitv-4k/summary.md) |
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

## Install (three targets)

Signed release APKs are in `dist/` (git-ignored) and verified with `apksigner`:

| target | APK | notes |
|---|---|---|
| Xiaomi `MiTV-AFMU1` (real, API34/S905X5M) | `dist/app-base-armeabi-v7a-release-signed.apk` | enable ADB; `adb connect <ip>:5555`; `adb install -r -g <apk>` |
| Fire TV Stick 4K (AFTKA, no GMS) | `dist/app-base-arm64-v8a-release-signed.apk` (or `armeabi-v7a` if `getprop ro.product.cpu.abilist` says so) | enable ADB debugging in Fire OS; `adb connect <ip>:5555`; install with `-g`; verify with `adb shell pm list packages` |
| Generic Android (phone/tablet/emulator, API 21–36) | `dist/app-base-arm64-v8a-release-signed.apk`, `x86_64` for emulator | `adb install -r -g <apk>` |

```powershell
adb connect <ip>:5555
adb install -r -g app/port/dist/app-base-armeabi-v7a-release-signed.apk
adb shell am start -n com.hfrc.ottnavigator.uhdextreme/.MainActivity
```

The debug variants (`app-base-*-debug.apk`) are for `adb logcat -s UHDSTARTUP UHDABR UHDSTATS`
and the self-check; the release APK is the signed deliverable. If the Xiaomi ADB is closed,
install is INDETERMINATE (see `docs/QA_REPORT.md`).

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

The 738-test matrix (cited from t33) is historical; the post-G4 runs are cited in QA_REPORT.
Every **device execution**, the real-panel login/equivalence, 30 min/2 h playback, 50 zappings,
ABR/JWT on-device behavior, Conviva SDK, libmpv, VVC software decode and wired shaders/LL are
**not verified** here (0 device PASS). The signed release and CI workflow **are** present;
CI run [`48736116655`](https://github.com/hefarica/ott-navigator-uhd-extreme/actions/runs/48736116655)
succeeded for both the Android build/tests and the PHP suites. See [docs/STATE.md](docs/STATE.md) §9,
[docs/QA_REPORT.md](docs/QA_REPORT.md) and [docs/UNRESOLVED.md](docs/UNRESOLVED.md).
