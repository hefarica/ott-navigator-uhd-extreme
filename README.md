# OTT Navigator UHD Extreme — Android port

**Corte DS-04/DS-05:** REA-0 OPEN; 37 pares PNG/XML, 16 rutas, 147/147 pruebas de presencia, 285 claves, 1713 etiquetas; 2/12 secciones principales visitadas parcialmente. Propuesta Home DS-05 reportada sin aceptación visual. 0/3 dispositivos certificados. Véase [STATE](docs/STATE.md) y [revisión DS-04/DS-05](docs/coordination/DS04-DS05-PUBLICATION.md). Los PASS anteriores son históricos.

Port Android en Kotlin con Media3, capa de compatibilidad, ingestión Xtream/M3U/XMLTV y módulos de calidad. Esta rama contiene el **checkpoint de auditoría REA-0**, sobre el padre solicitado 8d68e098.

**Estado al 2026-12-11: REA-0 OPEN; 0/3 dispositivos certificados.** El estado verificable y sus límites están en [docs/STATE.md](docs/STATE.md). Las optimizaciones estáticas, los tests de contrato y la firma de un build histórico no certifican reproducción ni una APK del HEAD final.

## Resultado del checkpoint

| Área | Evidencia y alcance |
|---|---|
| Congelación y push | Tag audit-2026-12-11 sobre 35093d42; rama rea0-audit-20261211 y [PR #1](https://github.com/hefarica/ott-navigator-uhd-extreme/pull/1) en borrador. Un commit de fase 0. |
| APK oficial de referencia | OTT 1.7.6.1 / 26110708, standalone del editor, firma verificada. 24.261.161 bytes; SHA-256 407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570. APK fuera de Git. |
| ABI / laboratorio | arm64-v8a, armeabi-v7a y x86_64; 15 bibliotecas / 5 basenames. Instalado en ott33, API33, x86_64. |
| Páginas y controles | 2 páginas observadas; 20 nodos XML con flags interactivos; 17 elementos catalogados, de los cuales 7 son controles/acciones y 10 menús/navegación. Cobertura incompleta de las 12 secciones. |
| Claves y textos | 285 claves únicas; 1713 recursos de texto. Son conjuntos distintos de los controles visibles. |
| Ampliación estática y fixtures | 95 definiciones vinculadas a 94 claves; 4 canales y una biblioteca VOD sintéticos, 47 comprobaciones HTTP locales. No añade controles runtime ni acredita efectos. |
| Tests de esta sesión | FeatureInventoryTest 14/14 sin modificaciones; herramientas 33/33; 17/17 pruebas de presencia. Se añaden 8/8 pruebas del capturador; las suites anteriores conservan sus recibos y no se presentan como reejecutadas. No acreditan efectos. |
| Delta 1.6.9.4 → 1.7.6.1 | 7 grupos con indicios estáticos y 2 no concluyentes; ninguna verificación funcional de esos grupos. |
| Credenciales autorizadas | Host HTTP 200/auth=1, una petición, 0 streams. Login/persistencia dentro de la app y HTTPS: UNKNOWN. |
| Runtime pendiente | El usuario concedió ott33 a ChatGPT/root mediante USER_DIRECT («ya está todo listo, adelante»). El recorrido está autorizado; quedan por acreditar su ejecución y los resultados por PNG/XML. La concesión no es un ACK de DeepSeek ni un PASS runtime. |

El AVD se reinició a las 02:49:56 de Bogotá antes de conocer la concurrencia; cualquier ensayo continuo que atravesó ese instante quedó interrumpido. Las incidencias se conservan con PNG/XML y no suman controles del original.

## Evidencia principal

- [STATE](docs/STATE.md): resultado de cada paso, procedencia de APK, push y pendientes.
- [Continuación REA-0](docs/REA-0-CONTINUATION-20261211.md): vínculos v2, capturador, fixtures y límites de las nuevas comprobaciones.
- [REA_SOURCE](docs/REA_SOURCE.md): origen, tamaño, hashes, certificado y compatibilidad.
- [PAGES_1761](docs/PAGES_1761.md): conteos derivados de XML y cobertura real.
- [FEATURE_INVENTORY](docs/FEATURE_INVENTORY.md) y [SETTINGS_TREE_1761](docs/SETTINGS_TREE_1761.md): una fila por elemento observado, ev_id, procedencia, captura y XML.
- [KEYS_METHOD_1761](docs/KEYS_METHOD_1761.md), [KEYS_1761.tsv](docs/KEYS_1761.tsv) y [LABELS_ES_EN.tsv](docs/LABELS_ES_EN.tsv): extracción determinista y textos.
- [DELTA](docs/DELTA_1694_1761.md): nueve grupos y límites de la evidencia estática.
- [QA reconciliation](docs/QA_RECONCILIATION_20261211.md): G0–G7, builds históricos y alcance real del CI.
- [Reanudación](docs/REA_RESUME.md): pasos pendientes y comandos sin depender del catálogo real.

## Verificación reproducible sin emulador

Desde la raíz del repositorio, con Python 3.10 o posterior:

~~~bash
python -m unittest discover -s tools -p 'test_audit_pages.py' -v
python -m unittest discover -s tools -p 'test_reconcile_inventory.py' -v
python -m unittest discover -s tools -p 'test_capture_io.py' -v
python tools/audit_pages.py docs/pages/1761/manifest.json --out docs
python tools/reconcile_inventory.py --metrics docs/pages-metrics.json --labels docs/LABELS_ES_EN.tsv --keys docs/KEYS_1761.tsv --review docs/rea-review.json --out docs
python tools/audit_pages.py docs/pages/1761/manifest.json --out docs --inventory docs/rea-runtime-inventory.json
~~~

El último comando ejecuta una prueba de **presencia de evidencia** por fila. Cambiar una etiqueta, perder un XML o invalidar un hash hace fallar el contrato; no sustituye una prueba del efecto de la función.

El test Kotlin existente permanece intacto:

~~~text
:core:mechanics:test --tests com.hfrc.ottnavigator.uhdextreme.mechanics.FeatureInventoryTest --offline --console=plain --no-daemon
~~~

Compilación y sabores: [BUILD.md](docs/BUILD.md). Usar las tareas con sabor base/full y el wrapper de serialización de Gradle del proyecto. No lanzar otro build o recorrido sobre un entorno ocupado por otra prueba.

## Builds, CI y dispositivos

La release firmada b7f9d54 es un antecedente; no certifica el HEAD auditado. Las fichas posteriores t55 apuntan a fuente fd7b24b y commit documental aaeef90; sus binarios no se revalidaron en este checkpoint. El CI 48736116655 está confirmado en success sobre 7db47bdd, con tests enumerados/base debug y sin artefactos publicados; no demuestra una release firmada ni pruebas de dispositivo.

El Xiaomi real corregido documentado es MiTV-AFMU1, API34, AMLS905X5M, armeabi-v7a y 2 GB. El resultado histórico de cold start fue 0/5 bajo 2,5 s; no se reejecutó aquí. Primer PLAYING histórico de 21,5 s no cumple el objetivo y no es una medida de primer frame. Térmica, HTTPS, autenticación/persistencia de app y certificación de Xiaomi/Fire TV/genérico permanecen pendientes según STATE.

El README anterior se conserva como [archivo histórico](docs/README_HISTORY_20261211.md). Sus afirmaciones sobre firma, CI, MISMATCH y ausencia de cambios desde master corresponden a cortes antiguos.

## Secretos y límites

Las credenciales, URLs autenticadas, keystores, tokens y APK permanecen fuera de Git. El recibo host contiene únicamente campos permitidos. Un HTTP 513 con cuerpo vacío se clasifica NO CONCLUYENTE y no demuestra credencial inválida.

Fase 0 no modifica producción, tests Kotlin existentes ni los pins APE 689/692. La evidencia runtime incompleta mantiene abierto el gate y bloquea el avance de este plan a nuevos módulos.

---

## Coordinación con DeepSeek

Por instrucción del usuario, ChatGPT/root coordina REA-0 y DeepSeek recibe las tareas DS-01 a DS-03. Leer [AGENTS.md](AGENTS.md) y [la asignación](docs/coordination/DEEPSEEK-REQUEST.md). El estado inicial HANDOFF_REQUESTED y la ausencia de ACK se conservan como antecedentes. En esta reanudación el usuario concedió ott33 a ChatGPT/root mediante USER_DIRECT; el recorrido no depende de fabricar ni esperar un ACK de DeepSeek. La concesión no acredita ejecución runtime ni cierre de conexiones del proveedor. Gate REA-0 OPEN; 0/3 dispositivos certificados.

## Registro de desarrollo concurrente — alcance separado

**Todo el contenido que sigue es el README heredado de `fix/playback` al corte `c74a93d3e3dd2b4212530f517d196a9cc44ed7ba`. Los datos de soak se conservan como declaraciones de ese árbol; no constituyen certificación de continuidad, ANR, porcentaje de frames descartados ni térmica en este checkpoint.** Se conserva con su redacción y sus resultados históricos para no borrar el trabajo concurrente. Sus referencias a «current», «today» o «this session» pertenecen a ese trabajo; no describen este checkpoint ni cierran REA-0. Para el estado verificable de la auditoría prevalece [docs/STATE.md](docs/STATE.md).

La explicación de la fila G4 sobre input externo se conserva como afirmación del árbol concurrente. La [revisión de sus límites](docs/coordination/SOAK-LIMITS-E0-C74.md) no la adopta: las acciones de una repetición posterior no explican causalmente los descartes anteriores; continúan pendientes la correlación de contadores y el denominador de frames.

# OTT Navigator UHD Extreme — Android port

Native Kotlin port of the OTT Navigator UHD Extreme prototype: a TV-capable Android app
(`:app`) with a probe-driven compatibility layer, Media3 playback and the Xtream/M3U/XMLTV
ingestion path, plus 14 supporting library modules.

**Current status: build green; release APK signed and verified; CI added; every device
execution remains INDETERMINATE (Xiaomi ADB offline, Fire TV/generic offline).** The
gate-by-gate truth table with dates, commits and evidence is
**[docs/STATE.md](docs/STATE.md)**, the acceptance matrix with current hashes is
**[docs/ACCEPTANCE.md](docs/ACCEPTANCE.md)** and the seven-gate report is
**[docs/QA_REPORT.md](docs/QA_REPORT.md)**. This README was rewritten in G1-b because the
previous phase-1 text claimed that `:app` did not exist and that no APK could be built;
both statements were false.

## Status at a glance

| item | status | evidence |
|---|---|---|
| G0 access + real inventory audit | **DONE** | [docs/ACCESS.md](docs/ACCESS.md), [docs/AUDIT.md](docs/AUDIT.md) (51 FUNCIONAL / 6 STUB / 0 ROTO / 6 FALTA), commit `5f008be` |
| G1 clean build, base + full × 3 ABI | **DONE** (t43) | [docs/BUILD.md](docs/BUILD.md) append t43; 6 APKs; `assembleBaseRelease` exit 0 + size gate PASS |
| G2 device access (ADB) | **INDETERMINATE** | a Xiaomi runtime is real and was corrected (`MiTV-AFMU1`, API 34/S905X5M, 2 GB); cold start measured **0/5 <2.5 s**; now ADB offline; Fire TV/generic offline. 0 target PASS ([docs/G2_STARTUP.md](docs/G2_STARTUP.md), [docs/G2_STARTUP_FIX.md](docs/G2_STARTUP_FIX.md)) |
| G3 real panel login | **HOST + APP HTTP PASS (emulator); HTTPS INDETERMINATE** | host/app: login 200 `auth=1`, 737 categorías, 26 525 canales; app auto-resumes the encrypted session after restart (fix `13275e9`); HTTPS :25463 has no listener; invalid credentials return 513 (provider deviation) ([docs/G3_LOGIN_HOST.md](docs/G3_LOGIN_HOST.md)) |
| G4 first frame on a device | **TS/HLS executed; long-run dropped INDETERMINATE (external input); first frame FAIL** | Real panel: clean TS >30 min; 3h49 session buffer 24–31 s, RSS 146–156 MB, 0 crashes; the clean repetition received 5 external `channel_up` in 5 s and stalled, so the 12,819 dropped of the long session is **INDETERMINATE, not app FAIL**. HLS 10 min after redirect fix (buffer 22–35 s, RSS 133–155 MB, dropped 0); first PLAYING ~6,2 s (not <4 s); sticks/2 h INDETERMINATE ([docs/PLAYBACK_TEST.md](docs/PLAYBACK_TEST.md)) |
| G5 30× zapping on a device | **PARTIAL (50 real zaps + 20 quality changes OK; visual/audio and sticks pending)** | 50 real stream IDs via debug receiver with `max_connections=1`: 50/50 switches, 0 403/404/timeout, 0 crashes, session intact; 20 quality changes via debug `quality`: 20/20, stream PLAYING, RSS 137 MB, dropped 0; per-change visual/audio capture and sticks not executed |
| G6 quality aggression / engines | **PARTIAL (network cut OK; 403/404/timeout + 2 h pending)** | 10 s network cut during real HLS stayed PLAYING (buffer ~30→27→34 s, no error/crash); loopback retry tests green; real forced 403/404/timeout and 2 h per stick not executed. libmpv/VVC software/shaders-wired remain BLOCKED ([docs/NATIVE_ENGINE.md](docs/NATIVE_ENGINE.md)) |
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
