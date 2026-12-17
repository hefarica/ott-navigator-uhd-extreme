# AUDIT — inventario real del port (G0)

Fecha: 2026-12-10 (America/Bogota). Base: commit `c201102aeb12dca461905f0478b30a0b0b69f954`
(`phase3-compat-modules-qoe-php-rea-acceptance`), rama de trabajo `fix/playback`.

Alcance de G0: **solo lectura de ficheros + documentación**. No se ha modificado código de
producción. El build completo de G1 **no se ha ejecutado en esta ronda**; la columna «compila»
cita la última matriz conocida del commit base (`c201102`: t33 final, ver
[ACCEPTANCE.md](ACCEPTANCE.md) §0) y, cuando no hay evidencia, dice explícitamente
«no re-verificado en G0». Lo que no existe se marca **FALTA**: no se rellena a ojo.

Regla de honestidad: **ninguna fila de dispositivo es PASS**. Las tres targets siguen BLOCKED
([devices/xiaomi-mitv-4k/summary.md](devices/xiaomi-mitv-4k/summary.md),
[devices/firetv-aftka/summary.md](devices/firetv-aftka/summary.md),
[devices/generic-android/summary.md](devices/generic-android/summary.md)); `ACCEPTANCE.md` §0.4
cuenta **0 PASS de dispositivo**.

## 1. Cómo se ha levantado este inventario

- Árbol real: `git ls-files` (483 ficheros) y lectura directa de los ficheros citados.
- Versiones: `build.gradle.kts` raíz, `gradle.properties`, `gradle/wrapper/gradle-wrapper.properties`,
  `app/build.gradle.kts`, y el resto de `*/build.gradle.kts`.
- Evidencia de build/test: `docs/ACCEPTANCE.md` §0 (matriz final t33 sobre `c201102`) y
  `docs/VERIFICATION_T39.md`; logs en `docs/devices/evidence/logs/t33-*`, `t39-*`, `t12-*`.
- Stubs/TODOs: búsqueda en todo el árbol (`TODO|FIXME|NotImplemented|UnsupportedOperationException|
  PLACEHOLDER|no-op|not wired`) y lectura de los ficheros del camino de reproducción.
- No se ha ejecutado Gradle ni PHP en G0 (por directiva); los conteos de test se citan de la
  matriz, no se han re-medido.

## 2. Módulos y toolchain

15 módulos incluidos en `settings.gradle.kts` (`:app` + 14): `:core:mechanics`, `:core:compat`,
`:core:player`, `:core:modules`, `:core:net`, `:player:media3`, `:player:mpv`, `:qoe:api`,
`:qoe:otel`, `:qoe:conviva`, `:module:shaders`, `:module:vvc`, `:module:lua`, `:module:ll`.

| elemento | valor |
|---|---|
| Gradle wrapper | 8.11.1 |
| AGP | 8.9.2 |
| Kotlin | 2.1.20 (JVM + Android + plugin Compose 2.1.20) |
| compileSdk / targetSdk / minSdk | 36 / 36 / 21 |
| buildTools | 36.0.0 |
| flavours | `base` (sin mpv/Conviva/NDK) y `full` (añade `:player:mpv`, `:qoe:conviva`) |
| ABI splits | arm64-v8a, armeabi-v7a, x86_64; `universalApk=false` |
| release | R8 minify + shrinkResources; **sin firma** (no `signingConfig`) |

Suites de test de la matriz `c201102` (todas 0 fallos; 26 skipped diseñados en mechanics):
mechanics 203 · compat 75 · player 19 · modules 32 · net 44 · qoe:api 34 · qoe:otel 33 ·
conviva 30+30 · shaders 43 · ll 33 · vvc 18 · lua 38 · app 53 base + 53 full →
**738 ejecuciones de test, 0 fallos**. Comando y log en `ACCEPTANCE.md` §0 (t33 final).

Artefactos de la matriz `c201102` (`ACCEPTANCE.md` §0.2): base debug arm64 12.226.789 B
`C840DAEC…F52111`; full debug arm64 16.342.291 B `5119DA04…CA73692`; base release arm64 2.067.468 B
`17602121…88246B65E` (≤45 MiB). Hash temporal: cualquier cambio de fuente posterior lo invalida.

## 3. Tabla por componente

Leyenda de estado: **FUNCIONAL** = implementado y compilado, con test/evidencia estática;
**(estático)** = solo evidencia de build/test JVM, sin PASS de dispositivo; **STUB** = existe la
cáscara/el contrato pero no hace la función; **ROTO** = no compila o falla; **FALTA** = no existe.
«compila: t33» = compiló en la matriz final del commit base `c201102`; no re-verificado en G0.

### 3.1 Build, gates y tests

| componente | ruta | ¿existe? | compila | probado | estado | notas |
|---|---|---|---|---|---|---|
| Settings Gradle (15 módulos) | `settings.gradle.kts` | SÍ | t33 | build t33 exit 0 | FUNCIONAL | los 14 submódulos + `:app` |
| Versiones Gradle/AGP/Kotlin/SDK | `build.gradle.kts`, `gradle.properties`, `gradle/wrapper/gradle-wrapper.properties` | SÍ | t33 | build t33 | FUNCIONAL | ver §2 |
| Flavours base/full + ABI splits | `app/build.gradle.kts` | SÍ | t33 | 3 APK por variante | FUNCIONAL | `full` añade mpv+Conviva |
| R8 release + reglas | `app/build.gradle.kts`, `app/proguard-rules.pro` | SÍ | t33 | release 1,97 MiB ≤45 | FUNCIONAL | release sin firma |
| Wrapper Gradle serializado | `scripts/gradle_locked.ps1` | SÍ | N/A | t33/t39 exit 0 | FUNCIONAL | lock cross-proceso |
| Gate de tamaño APK | `tools/check_apk_size.ps1` | SÍ | N/A | t33 SIZE GATE PASS | FUNCIONAL | 45 MiB/ABI |
| Auditoría no-GMS + self-test | `scripts/audit_no_gms.ps1`, `scripts/selftest_audit_no_gms.ps1` | SÍ | N/A | t33 exit 0; self-test PASS | FUNCIONAL | allowlist 1 literal de detección |
| Suites JUnit por módulo | `*/src/test`, `app/src/test` | SÍ | t33 | 738 ejecuciones, 0 fallos | FUNCIONAL | ver §2 |
| Tests instrumentados (`androidTest`) | — | **FALTA** | — | — | FALTA | no existe `app/src/androidTest` |

### 3.2 Shell Android (manifest, UI, servicio)

| componente | ruta | ¿existe? | compila | probado | estado | notas |
|---|---|---|---|---|---|---|
| Manifiesto (componentes, permisos, uses-feature, banner, Leanback) | `app/src/main/AndroidManifest.xml` | SÍ | t33 | aapt2 t33/t39: LAUNCHER + LEANBACK_LAUNCHER + banner `res/drawable-xhdpi-v4/tv_banner.png` | FUNCIONAL (estático) | 2 intent-filters; FGS `mediaPlayback`; leanback/touchscreen/PiP/wifi `required=false` |
| Banner 320×180 | `app/src/main/res/drawable-xhdpi/tv_banner.png` | SÍ | t33 | `verify_banner.py` + aapt2 | FUNCIONAL | sha256 `8E46558D…0183EC`; visible en launcher = BLOCKED sin dispositivo |
| Network security config (main + debug) | `app/src/main/res/xml/network_security_config.xml`, `app/src/debug/res/xml/network_security_config.xml` | SÍ | t33 | merge/build | FUNCIONAL (estático) | cleartext solo loopback/`10.0.2.2`; debug añade `192.168.1.3` |
| MainActivity (extras, teclas, PiP, binding) | `app/src/main/kotlin/.../MainActivity.kt` | SÍ | t33 | `KeyMapAndHooksTest` 5/0 | FUNCIONAL (estático) | cold start/harness |
| UI Compose (player + settings + perfil) | `app/src/main/kotlin/.../ui/UhdApp.kt` | SÍ | t33 | `SettingsModelGatingTest` 6/0, `SelfCheckInvariantsTest` 1/0 | FUNCIONAL (estático) | `DISABLED — <motivo>` en `UhdApp.kt:400`; sin captura de dispositivo |
| UI ingest (login/listas/EPG) | `app/src/main/kotlin/.../ui/IngestScreen.kt` | SÍ | t33 | sin test directo del composable | FUNCIONAL (estático) | formulario + listas + catch-up |
| Servicio de reproducción FGS | `app/src/main/kotlin/.../PlaybackService.kt` | SÍ | t33 | build | FUNCIONAL (estático) | `START_STICKY`, notificación, binder al controller |
| Receptor de comandos debug | `app/src/debug/kotlin/.../debug/DebugCommandReceiver.kt` (+ manifest debug) | SÍ | t33 | contrato `TEST_HOOKS.md` §4 | FUNCIONAL (debug) | no se fusiona en release |
| Almacén de ajustes + snapshot | `app/src/main/kotlin/.../settings/SettingsStore.kt` | SÍ | t33 | harness `settings-integrity.ps1` (scripts) | FUNCIONAL (estático) | `files/test-settings.json` |

### 3.3 Compatibilidad: probe → perfil → políticas → settings

| componente | ruta | ¿existe? | compila | probado | estado | notas |
|---|---|---|---|---|---|---|
| Capability probe Android | `app/src/main/kotlin/.../probe/AndroidCapabilityProbe.kt` | SÍ | t33 | sin test JVM (API Android); evidencia real = dispositivo (BLOCKED) | FUNCIONAL (estático) | 434 líneas; detección GMS allowlisted |
| CompatibilityPolicy | `core/compat/src/main/kotlin/.../compat/CompatibilityPolicy.kt` | SÍ | t33 | compat 75/0 | FUNCIONAL | perfil conservador ante fallo |
| BudgetPolicy (RAM/térmico/buffer) | `core/compat/src/main/kotlin/.../compat/BudgetPolicy.kt` | SÍ | t33 | compat 75/0 | FUNCIONAL | 2 GB → 1080p; nunca 6K |
| QuirkPolicy | `core/compat/src/main/kotlin/.../compat/QuirkPolicy.kt` | SÍ | t33 | `QuirkPolicyTest` | FUNCIONAL (estático) | 3 quirks con confirmación de probe obligatoria |
| SettingsGate | `core/compat/src/main/kotlin/.../compat/SettingsGate.kt` | SÍ | t33 | `SettingsGateTest` 10/0 | FUNCIONAL | 21 ids con motivo al rechazar |
| DeviceFacts/DeviceProfile/ProfileCodec | `core/compat/...`, `app/src/main/kotlin/.../profile/ProfileCodec.kt` | SÍ | t33 | `ProfilePersistenceTest`, `ProfileCodecTest` 5/0 | FUNCIONAL | — |
| Perfil cifrado (repo + store) | `app/src/main/kotlin/.../profile/ProfileRepository.kt`, `.../EncryptedProfileStoreImpl.kt` | SÍ | t33 | `ProfilePersistenceTest` / `ProfileCodecTest` | FUNCIONAL (estático) | cifrado API 23+; fallback visible en API 21-22 |
| Contrato de constantes | `core/mechanics/src/main/kotlin/.../mechanics/Mechanics.kt` | SÍ | t33 | mechanics 203/0 (26 skipped) | FUNCIONAL | `VALUE_COUNT=184` (`SOURCED_COUNT=158`) |

### 3.4 Motor de reproducción y zapping

| componente | ruta | ¿existe? | compila | probado | estado | notas |
|---|---|---|---|---|---|---|
| Contrato de player + selector de fallback | `core/player/src/main/kotlin/.../player/*.kt` | SÍ | t33 | player 19/0 | FUNCIONAL | contrato sin Android |
| PlaybackController (Media3 ExoPlayer) | `app/src/main/kotlin/.../playback/PlaybackController.kt` | SÍ | t33 | `ZapContractTest` 7, `StatsJsonContractTest` 4, `ThermalGovernorTest` 5 | FUNCIONAL (estático) | UHDSTATS 1/s; retries; sin túnel; buffer ≥0 |
| Módulo `:player:media3` | `player/media3/` | SÍ | t33 | solo placeholder | **STUB** | el motor Media3 real vive en `:app`; el módulo no se usa |
| Módulo `:player:mpv` | `player/mpv/` | SÍ | t33 | solo placeholder | **STUB** | `libmpv.so` UNAVAILABLE ([NATIVE_ENGINE.md](NATIVE_ENGINE.md)) |
| Dependencias Media3 1.4.1 | `app/build.gradle.kts` | SÍ | t33 | grafo de dependencias | FUNCIONAL | exoplayer, hls, ui, datasource |
| ThermalGovernor | `app/src/main/kotlin/.../playback/ThermalGovernor.kt` | SÍ | t33 | 5/0 | FUNCIONAL | step-down por SEVERE |
| Zapping (modelo + fixture-30 + teclas) | `app/src/main/kotlin/.../playback/ChannelModel.kt`, `KeyMapping.kt` | SÍ | t33 | `ZapContractTest` 7, `KeyMapAndHooksTest` 5 | FUNCIONAL (modo test) | zapping real por panel depende de G3 |
| Adaptador `PlayerEngine` de ingest | `app/src/main/kotlin/.../ingest/IngestionPlayerEngine.kt` | SÍ | t33 | sin test directo | FUNCIONAL (parcial) | no-ops deliberados: `attachTo`, `seekTo`, `setShaderChain`, `release`; `codecMime=null` |
| UHDSTATS (JSON + RSS) | `app/src/main/kotlin/.../playback/StatsJson.kt`, `.../util/AndroidStats.kt` | SÍ | t33 | `StatsJsonContractTest` 4/0 | FUNCIONAL | contrato `TEST_HOOKS.md` §2 |

### 3.5 QoE

| componente | ruta | ¿existe? | compila | probado | estado | notas |
|---|---|---|---|---|---|---|
| API QoE (dispatcher, redactor, registro) | `qoe/api/src/main/kotlin/.../qoe/api/*.kt` | SÍ | t33 | 34/0 | FUNCIONAL | pure JVM, no bloquea player |
| Sink OpenTelemetry | `qoe/otel/src/main/kotlin/.../qoe/otel/*.kt` | SÍ | t33 | 33/0 | FUNCIONAL (estático) | export real requiere endpoint/colector |
| Sink Conviva | `qoe/conviva/` + `qoe/conviva/stubs/` | SÍ | t33 | 30 debug + 30 release /0 | **STUB** | SDK propietario ausente; `CONVIVA_CUSTOMER_KEY` BLOCKED ([CONVIVA.md](CONVIVA.md)) |
| Cableado QoE del player | `app/src/main/kotlin/.../qoe/*.kt` | SÍ | t33 | 20/0 (app) | FUNCIONAL (estático) | observador no bloqueante |

### 3.6 Módulos (`:module:*`, `:core:modules`)

| componente | ruta | ¿existe? | compila | probado | estado | notas |
|---|---|---|---|---|---|---|
| Registro de módulos | `core/modules/src/main/kotlin/.../modules/*.kt` | SÍ | t33 | 32/0 | FUNCIONAL (estático) | contrato + flags; **no cableado en `:app`** |
| Shaders (GLSL, cadenas, factory) | `module/shaders/` | SÍ | t33 | 43/0 | FUNCIONAL (estático) | assets GLSL + política; no conectado al player |
| Low latency (CMAF/LL) | `module/ll/` | SÍ | t33 | 33/0 | FUNCIONAL (estático) | perfiles/parsers/calculadora; no conectado ([LL_PROFILES.md](LL_PROFILES.md)) |
| VVC | `module/vvc/` | SÍ | t33 | 18/0 | **STUB** | probe/política VVC; decodificación software BLOCKED ([VVC.md](VVC.md)) |
| Lua | `module/lua/` | SÍ | t33 | 38/0 | FUNCIONAL (estático) | host Lua real/mpv UNAVAILABLE; puente falso en tests ([LUA.md](LUA.md)) |
| Cableado de módulos en `:app` | — | **FALTA** | — | grep sin uso de `ModuleRegistry`/`ModuleId`/`ModuleFlags` en `app/src/main` | **FALTA** | el registro existe pero la app no arranca módulos |
| `.so` nativas en el APK | — | **FALTA** | — | APK sin `lib/` | **FALTA** | `:app` no tiene `externalNativeBuild` |

### 3.7 Red / ingestión Xtream

| componente | ruta | ¿existe? | compila | probado | estado | notas |
|---|---|---|---|---|---|---|
| Cliente Xtream | `core/net/src/main/kotlin/.../net/XtreamClient.kt` | SÍ | t33 | net 44/0 | FUNCIONAL (estático) | login, categorías, streams, EPG, panel_api |
| Modelos + JSON + Base64 + parsers M3U/XMLTV | `core/net/src/main/kotlin/.../net/{Models,Json,Base64Codec,M3uParser,XmltvParser}.kt` | SÍ | t33 | net 44/0 | FUNCIONAL | estricto ante tipos/claves |
| Constructores de URL Xtream | `core/net/src/main/kotlin/.../net/XtreamUrls.kt` | SÍ | t33 | `XtreamUrlsTest` | FUNCIONAL | `rawurlencode` PHP |
| Transporte HTTP | `core/net/src/main/kotlin/.../net/HttpTransport.kt` | SÍ | t33 | tests con transporte falso | FUNCIONAL (estático) | HTTP real no verificado en G0 |
| Controlador de ingestión | `app/src/main/kotlin/.../ingest/IngestController.kt` | SÍ | t33 | sin test directo | FUNCIONAL (estático) | login/listas/EPG en hilo worker |
| Credenciales cifradas de panel | `app/src/main/kotlin/.../ingest/IngestSettingsStore.kt` | SÍ | t33 | sin test directo | FUNCIONAL (estático) | `EncryptedSharedPreferences` API 23+ |

### 3.8 Servidor PHP y herramientas

| componente | ruta | ¿existe? | compila | probado | estado | notas |
|---|---|---|---|---|---|---|
| Panel Xtream de referencia | `server/public/*.php`, `server/src/*.php` | SÍ | N/A (PHP) | `tests/contract.php` documentado; **no re-verificado en G0** | FUNCIONAL (estático/documentado) | siempre HTTP 200; fixtures sintéticas |
| Suite de contrato PHP | `server/tests/contract.php`, `server/scripts/test.ps1` | SÍ | N/A | no re-verificado en G0 | FUNCIONAL (documentado) | 25 aserciones según `docs/PHP.md` |
| Captura + equivalencia panel real | `server/tools/capture_fixtures.php`, `server/tests/equivalence.php` | SÍ | N/A | BLOCKED sin `OTT_XTREAM_*` | **STUB** (bloqueado) | exit 3 documentado sin captura |
| EPG proxy + caché + lock por usuario | `server/src/EpgProxy.php`, `HttpCache.php`, `UserLock.php` | SÍ | N/A | no re-verificado en G0 | FUNCIONAL (estático) | [PHP.md](PHP.md) t31 |

### 3.9 Nativo

| componente | ruta | ¿existe? | compila | probado | estado | notas |
|---|---|---|---|---|---|---|
| FFmpeg 7.1.6 arm64 + enlace VVC | `native/evidence/*` | SÍ (evidencia) | N/A | evidencia de build host | FUNCIONAL (host) | no empaquetado en el APK |
| libmpv | — | **FALTA** | — | — | **FALTA** | UNAVAILABLE en este host |
| vvdec 3.3.0 | `native/evidence/` (símbolos) | SÍ (evidencia) | N/A | evidencia host | **STUB** | sin integración en el player; decode real BLOCKED. El log de build `logs/vvdec-3.3.0.log` (solo cabecera) se retiró del índice en G1-b; ver [STATE.md](STATE.md) §6 |
| Toolchain NDK/CMake/Ninja + hello-world | `native/`, `tools/native/check_env.ps1` | SÍ | N/A | evidencia t14 | FUNCIONAL (host) | base para G6 |

### 3.10 Release y operaciones

| componente | ruta | ¿existe? | compila | probado | estado | notas |
|---|---|---|---|---|---|---|
| Firma de release (keystore + signingConfig) | — | **FALTA** | — | release unsigned | **FALTA** | no hay `.jks`/`keystore.properties` trackeados |
| CI/CD | — (`.github` ausente) | **FALTA** | — | — | **FALTA** | todo el gate es local |
| Harness de dispositivo | `scripts/device/*` | SÍ | t33 (scripts) | preflight OFFLINE; 0 PASS dispositivo | FUNCIONAL (estático) | instalar/soak/zap/crash/settings/gms/acceptance |

## 4. Stubs, TODOs y huecos en el camino de reproducción

Búsqueda sobre todo el árbol: no hay `TODO`/`FIXME`/`NotImplemented` en producción del camino de
reproducción. Los huecos reales son estructurales, no comentarios:

1. **`:player:media3` es un placeholder** — `player/media3/src/main/kotlin/.../Media3PlayerModule.kt:6`
   dice «PLACEHOLDER ONLY». El motor Media3 real está implementado directamente en
   `app/.../playback/PlaybackController.kt`, no detrás del módulo. El módulo `:player:media3` se
   compila y se enlaza pero no aporta código.
2. **`:player:mpv` es un placeholder** — `player/mpv/.../MpvPlayerModule.kt:6`. Además `libmpv.so`
   no existe en este host ([NATIVE_ENGINE.md](NATIVE_ENGINE.md)): no hay motor mpv ni selección
   efectiva de motor (`FallbackEngineSelector` tiene contrato y tests, pero ningún motor real
   alternativo que elegir).
3. **No-ops deliberados del adaptador de reproducción** —
   `app/.../ingest/IngestionPlayerEngine.kt:25-28,40-42,58-60,66-68,82-84`: `attachTo`, `seekTo`,
   `setShaderChain` y `release` son no-ops justificados; `stats()` devuelve `codecMime = null`
   (línea 76). Consecuencia: sin seek, sin shaders y sin mime de códec por esa vía.
4. **Shaders no conectados al player** — `module/shaders` está implementado y testeado (43/0) pero
   `IngestionPlayerEngine.kt:67` confirma «the shader module is not wired into :app in this slice».
   No hay cadena GLSL aplicada en reproducción.
5. **Módulos LL/VVC/Lua no conectados al player** — `module/ll/.../LlModule.kt:13` lo dice
   explícitamente; `module/vvc` solo aporta probe/política; `module/lua` tiene host falso porque el
   Lua real está embebido en mpv (ausente).
6. **Registro de módulos sin cablear en `:app`** — `core:modules` (32/0) no se usa desde
   `app/src/main` (grep de `ModuleRegistry`/`ModuleId`/`ModuleFlags` sin resultados). La app no
   arranca módulos.
7. **Conviva sin SDK real** — `qoe/conviva/stubs/*.java` son stubs de compilación;
   `CONVIVA.md` marca la verificación real como BLOCKED (AAR propietario + customer key).
8. **Nada nativo empaquetado** — no hay `externalNativeBuild` en ningún `build.gradle.kts`; el APK
   no contiene `lib/*.so`. FFmpeg/vvdec se construyeron en host (evidencia) pero no se enlazan.
9. **Sin tests instrumentados** — no existe `app/src/androidTest`; nada de UI/navegación se prueba
   en dispositivo/emulador.
10. **HUECOS documentales (no funcionales)**: `core/net/.../NetModule.kt:6` conserva el texto
    «PLACEHOLDER ONLY» aunque el módulo ya tiene cliente/modelos/parsers;
    `app/src/main/AndroidManifest.xml:72-76` dice «PlaybackService currently binds to nothing»
    cuando el servicio ya instancia el controller; `docs/QOE_EVENTS.md:5-6` dice que el cableado
    con el player «es una tarea posterior» y ya existe (`app/.../qoe/*`).
11. **TODOs de datos (no de reproducción)**: `core/mechanics/.../MechanicsGoldenTest.kt` tiene 26
    comentarios `TODO: confirm against the original before trusting this` y 26 tests skipped
    diseñados (uno por valor pendiente de confirmar contra el APK original); son valores sin
    confirmar, no stubs de player.

## 5. Qué falta para G3…G7

### G3 — login real
- **Código**: `XtreamClient` + `IngestController` + `IngestScreen` existen y compilan; 44 tests de
  `:core:net` en verde; contrato PHP equivalente (`server/tests/contract.php`).
- **Falta**: un panel real (`OTT_XTREAM_URL/USER/PASS`) y una ejecución **en dispositivo**; el
  panel de referencia es sintético (`demo`/`demo`). La captura/equivalencia real sigue BLOCKED
  (sin credenciales). Sin ADB no hay login real demostrado.
- **Ruta**: mismo APK debug; host claro permitido solo en debug (`192.168.1.3`) o `adb reverse`
  (`127.0.0.1`).

### G4 — primer frame
- **Código**: `PlaybackService` + `PlaybackController` (Media3, UHDSTATS, reintentos, sin túnel,
  buffer con bytes positivos) y extras de test (`uhdextreme.test.url`).
- **Falta**: ejecución en los sticks/emulador; **0 PASS de dispositivo** (Mi TV ADB 5555 cerrado,
  Fire TV ausente del LAN, sin emulador). `:player:media3` es placeholder; el motor real está en
  `:app`, así que el seam `PlayerEngine` no se ejerce para Media3.
- **Ruta**: fixtures LAN (`http://192.168.1.3:18080/live.ts`, `live.m3u8`) o `adb reverse`;
  comandos en `ACCEPTANCE.md` §5.

### G5 — zapping
- **Código**: `ZapModel` + `FixtureChannels.fixture-30` + `KeyMapping` + `zap30.ps1`; contrato
  `ZapContractTest` (7) y `KeyMapAndHooksTest` (5).
- **Falta**: los 30 cambios reales (no hay ejecución en dispositivo), y el zapping contra un panel
  real depende de G3 (hoy el zapping usa la lista fixture-30, no las categorías del panel).
- **Ruta**: `scripts/device/zap30.ps1` dentro de `acceptance.ps1`.

### G6 — agresión (calidad agresiva / motores)
- **Código**: shaders (43/0), LL (33/0), VVC probe (18/0), Lua (38/0), selector de motores (19/0).
- **Falta**: cablear shaders/LL en el player; motor mpv real (libmpv UNAVAILABLE); decode VVC
  software BLOCKED; Conviva real BLOCKED; y **medición en dispositivo** (RSS <350 MB, térmica,
  dropped frames) que hoy es estática/BLOCKED.
- **Riesgo**: sin `.so` empaquetadas no hay ganancia real de calidad; cualquier afirmación de
  “agresión” hoy sería teórica.

### G7 — release firmada
- **Falta**: `signingConfig` + keystore (no hay `.jks`/`keystore.properties`), política de
  `versionCode`/`versionName`, retención de `mapping.txt`/`usage.txt`, CI, y el lock final de hash
  del APK. El release actual está **unsigned** (1,97 MiB, R8) y el gate de tamaño solo cubre
  `base`.
- **Riesgo**: no se puede publicar ni verificar actualización firmada sin keystore.

## 6. Recomendación para G1

1. **Re-ejecutar la matriz bloqueada** sobre `fix/playback` (no hace falta reescribir código):
   `pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks "<lista de ACCEPTANCE §0>"`
   y comparar con la matriz de `c201102`; registrar hash/tamaño de los APK y repetir
   `audit_no_gms.ps1` y `check_apk_size.ps1`.
2. **Arreglar los dos huecos de documentación** que confunden la auditoría (no son código):
   `NetModule.kt` y el comentario del manifiesto sobre `PlaybackService` (§4.10).
3. **Decidir el destino de `:player:media3`**: o se mueve el motor real al módulo (para que el
   seam `PlayerEngine` tenga sentido y `full` pueda cambiar de motor) o se documenta que el
   módulo es solo identidad y se elimina del grafo. Es la decisión arquitectónica que más afecta
   a G6.
4. **Desbloquear G3/G4 en paralelo**: el techo real es físico (ADB en Mi TV/Fire TV o emulador),
   no de código. Sin eso, G4–G5 no pueden pasar de estático.
5. **No prometer G6/G7**: shaders/LL sin cablear, mpv/VVC sin binarios y release sin firma son
   FALTA/STUB por diseño actual, no por un bug.

## 7. Resumen de la tabla

| estado | nº de filas |
|---|---|
| FUNCIONAL (incluye «estático») | **51** |
| STUB | **6** (`:player:media3`, `:player:mpv`, `:qoe:conviva`, `:module:vvc`, captura/equivalencia PHP, vvdec sin integración) |
| ROTO | **0** |
| FALTA | **6** (androidTest, cableado de módulos en `:app`, `.so` en APK, libmpv, firma de release, CI) |
| **total de filas** | **63** |

Ninguna fila de dispositivo es PASS: 0 PASS de dispositivo, 3 targets BLOCKED (Mi TV, Fire TV,
genérico). Los conteos de test son los de la matriz `c201102`; G0 no ha re-ejecutado nada.

## 8. Verificación del Lead (G0 aceptada)

- Fecha: 2026-12-10 (America/Bogota).
- Rama de trabajo: `fix/playback`; commit de G0 `5f008bee421fe58b59b4b952447491db363848a1`
  (`docs(g0): access method and real inventory audit for fix/playback`).
- Remoto: `origin/fix/playback` apunta al mismo SHA; árbol de trabajo limpio; `master`
  permanece en `c201102aeb12dca461905f0478b30a0b0b69f954` (sin mezclar).
- Alcance respetado: G0 no modificó código de producción y no ejecutó el build de G1.
- Veredicto: **G0 aceptada como auditoría real** (51 FUNCIONAL, 6 STUB, 0 ROTO, 6 FALTA).
  La siguiente puerta es **G1: build limpio** (`assembleBaseDebug`/`assembleFullDebug` tras
  `clean`, documentando la desviación de nombres por flavors).
