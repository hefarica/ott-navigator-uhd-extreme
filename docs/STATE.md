> **Actualización del 13 de diciembre de 2026 en `ui/cristal-rea`.** La [ficha de la APK](SSOT-APK.md), el [procedimiento](SOP-APK.md) y la [evidencia de directo](evidence/sky-4441-2026-12-13.json) documentan el trabajo posterior. REA-0 sigue abierto, con 0 de 3 equipos certificados. Las puertas que figuran debajo conservan su fecha y alcance originales.

[Inventario de la 31](INVENTARIO-31.md) y [resguardo verificado de la APK](../scripts/Guardar-ApkValidada.ps1). El retorno de Xiaomi conserva el binario original. Las pruebas de continuidad y portada se mantienen en ramas independientes.

# STATE — estado real de las puertas G0–G7

Fecha: **2026-12-10 (America/Bogota); actualizado 2026-12-11 con G3-retry (t51)**. Ámbito: rama `fix/playback` del repositorio
`hefarica/ott-navigator-uhd-extreme`, checkout local
`C:\Users\HFRC\Documents\Craft Anything\ott-navigator-1-6-9-4-1\app\port`.

Regla de este documento: solo se presenta como hecho lo comprobado con un comando de esta
sesión o citado con su evidencia. Lo demás se marca **sin verificar en esta sesión** o
**PENDIENTE/INDETERMINADA**. **No se reclama ningún PASS de dispositivo.**

## 1. Repositorio, rama y commits

| dato | valor | evidencia |
|---|---|---|
| remoto | `origin` → `https://github.com/hefarica/ott-navigator-uhd-extreme.git` | `git remote -v` (esta sesión) |
| rama de trabajo | `fix/playback` | `git rev-parse --abbrev-ref HEAD` (esta sesión) |
| HEAD al empezar G1-b | `3e1e17b0fed82946b4bba912892d48a03a7395c1` (`g1: clean flavor/abi build evidence`) | `git log` / `git rev-parse HEAD` (esta sesión) |
| `origin/fix/playback` al empezar G1-b | mismo `3e1e17b` (sin ahead/behind) | `git status -sb` + `git ls-remote --heads origin fix/playback` (esta sesión) |
| base estable | `master` = `c201102aeb12dca461905f0478b30a0b0b69f954` | [ACCESS.md](ACCESS.md) §1 y `docs/AUDIT.md` |
| G0 (acceso + auditoría) | `5f008bee421fe58b59b4b952447491db363848a1` | [ACCESS.md](ACCESS.md) §4, [AUDIT.md](AUDIT.md) §8 |
| G3 host login probe (documento) | `2c200b6` (`g3: host login probe http/https`) | `git log --oneline` (esta sesión) |
| G3 retry post-cooldown (t51) | `g3: post-cooldown host retry` (hash en el reporte de t51) | `git log --oneline` + [G3_LOGIN_HOST.md](G3_LOGIN_HOST.md) apéndice 2026-12-11 |
| G1 build limpio (t43) | `3e1e17b` (`g1: clean flavor/abi build evidence`) | `git log` (esta sesión) + [BUILD.md](BUILD.md) append t43 |
| G2 startup gate (intento 1) | `d32ffdc` (`g2: startup gate evidence`) | `git log` (esta sesión) + [G2_STARTUP.md](G2_STARTUP.md) |
| G7-a firma y distribución (t48) | `g7a: signed release and adb install script` (hash en el reporte de t48) | `docs/SIGNING.md`, `docs/devices/evidence/logs/g7a-*` |
| commit de esta entrega (G1-b) | `g1: truthful README, STATE and secret ignores` (hash en el reporte de t45) | commit de docs sobre `d32ffdc` |

Comprobado en esta sesión: `git diff --name-only c201102..HEAD` **no contiene ningún fichero
`.kt`/`.kts`/`.gradle`/`.xml`**; el diff es solo documentación y logs de evidencia. El código
fuente del APK es, por tanto, el mismo `c201102` sobre el que se midió la matriz de tests de t33
(no re-ejecutada en G1-b; ver §4).

## 2. Tabla de puertas

| puerta | estado | evidencia / motivo |
|---|---|---|
| **G0** acceso + inventario | **HECHA** | Acceso HTTPS verificado y rama publicada; [ACCESS.md](ACCESS.md); auditoría real de 63 filas en [AUDIT.md](AUDIT.md) (51 FUNCIONAL, 6 STUB, 0 ROTO, 6 FALTA). Commit `5f008be`; aceptada por el Lead (AUDIT §8). |
| **G1** build limpio base+full × 3 ABI | **HECHA** (t43) | Build desde limpio real con `clean :app:assembleBaseDebug :app:assembleFullDebug`: exit 0, 4m51s, 257 tareas ejecutadas; 6 APK; `assembleBaseRelease` exit 0 y `check_apk_size` PASS; auditoría no-GMS exit 0. Evidencia: [BUILD.md](BUILD.md) append t43 + `docs/devices/evidence/logs/g1-*`. Artefactos y hashes re-verificados en esta sesión (§3). |
| **G2** acceso a dispositivo real (ADB) | **FAIL objetivo (target real corregido)** | **Ruling del Lead (2026-12-10):** el runtime `MiTV-AFMU1` (Xiaomi, Android 14 / API 34, `AMLS905X5M`, `armeabi-v7a`, 2 GB, `192.168.1.2:5555`) es el **target Xiaomi real corregido**; el brief API30/S905Y4 queda como dato histórico erróneo. Contrato de identidad actualizado en `scripts/device` (modelo normalizado). Cold start G2-bis en el target corregido: **4162 / 3760 / 4003 / 3840 / 3828 ms → 0/5 < 2,5 s**, sin crash/ANR; **G2 no es PASS** y t50 (app-engineer) lo optimiza. El antiguo MISMATCH de `docs/G2_STARTUP.md` se conserva como histórico. Evidencia: `docs/devices/xiaomi-real/g2bis-coldstart-20261210T142636.txt`, `docs/devices/evidence/preflight-20261210T142033.json`. |
| **G3** login real contra panel | **HOST HTTP PASS / HTTPS INDETERMINADA / APP INDETERMINADA** | Reintento post-cooldown 2026-12-11 (t51), 4 peticiones seriales + 1 TCP: login HTTP **200** `auth=1`, `max_connections` String `"1"`, formatos `m3u8/ts/rtmp`; **737** categorías; **26 525** canales; HTTPS :25463 sigue cerrado (TCP `CONNECT_FAILED` ~6,0 s) → INDETERMINADA; credenciales inválidas: HTTP **513** `application/json` cuerpo 0 B, NO `{"user_info":{"auth":0}}` (desviación del proveedor/CDN, sin 401/500). Autenticación en APP y persistencia de sesión tras reinicio: INDETERMINADAS (G2/dispositivo). Evidencia: [G3_LOGIN_HOST.md](G3_LOGIN_HOST.md) apéndice 2026-12-11 + commit `g3: post-cooldown host retry`. |
| **G4** primer frame en dispositivo | **INDETERMINADA / PARCIAL** | Target real corregido: primer `PLAYING` TS a ~21,5 s (buffer 15,1 s, `video/avc`, RSS 98–112 MB, dropped 0), sin crash/ANR; el soak de 10 min/HLS/zap **no se completó** porque el ADB del equipo se cayó (ping OK, 5555/43201 TIMEOUT, `adb devices` offline; 3 reintentos). Evidencia: [G4_DEVICE_BASELINE.md](G4_DEVICE_BASELINE.md), `docs/devices/xiaomi-real/`. 30 min/2 h/HLS sostenido siguen INDETERMINADOS. |
| **G5** zapping real (30 cambios) | **PENDIENTE** | `ZapModel` + `fixture-30` + `KeyMapping` tienen tests estáticos, pero los 30 cambios reales no se ejecutaron; además el zapping contra el panel real depende de G3 (AUDIT §5). |
| **G6** agresión de calidad / motores | **PENDIENTE / INDETERMINADA** | Existen shaders (43/0), LL (33/0), VVC probe (18/0), Lua (38/0) y selector de motores (19/0), pero: `:player:mpv` es placeholder y libmpv es UNAVAILABLE; shaders/LL/Lua no están cableados al player; VVC solo tiene probe/política (decode BLOCKED); Conviva real BLOCKED; no hay `.so` empaquetadas; no hay medición en dispositivo (RSS/térmica/dropped). Cualquier afirmación de “agresión” hoy sería teórica (AUDIT §4–§5). |
| **G7** release firmada / distribución | **PARCIAL (G7-a HECHA; G7 total PENDIENTE)** | `signingConfig.release` lee `app/port/keystore.properties` (git-ignored) y firma el release; keystore PKCS12/RSA-4096 **fuera del repo** (`%USERPROFILE%\.uhd\release.keystore`); 6 APK release firmados (base/full × 3 ABI) verificados con `apksigner verify --print-certs` (v1+v2, v3 no presente) y copiados a `app/port/dist/` (git-ignored); certificado SHA-256 `e1885ea2…c9d4029`. Instalador `scripts/install_adb.sh` + wrapper `.ps1`. Pendiente para cerrar G7: CI, QA_REPORT, instalación/verificación en dispositivo y publicación; **no hay PASS de dispositivo**. Evidencia: [SIGNING.md](SIGNING.md), `docs/devices/evidence/logs/g7a-*`. |

## 3. Build, flavours y artefactos (G1 / t43)

Comando real de t43 (wrapper serializado; `clean` limpia todos los subproyectos):

```
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks "clean :app:assembleBaseDebug :app:assembleFullDebug" -ExtraArguments "--console=plain"
-> exit 0, BUILD SUCCESSFUL in 4m 51s, 257 actionable tasks: 257 executed
```

- Flavours: `base` (sin `:player:mpv`, sin `:qoe:conviva`, sin NDK) y `full` (añade ambos).
- ABI splits: `arm64-v8a`, `armeabi-v7a`, `x86_64`; `universalApk=false` → 3 APK por variante.
- `minSdk 21`, `compileSdk/targetSdk 36`, `buildTools 36.0.0`; Gradle 8.11.1 / AGP 8.9.2 /
  Kotlin 2.1.20. `compileSdk = 36` está fijado en `app/build.gradle.kts:9` (verificado en esta
  sesión).
- `:app` EXISTE: `settings.gradle.kts:52` contiene `include(":app")` (verificado en esta sesión)
  y se compila en el build de G1.
- Las tres ABI de un flavour son byte-idénticas **hoy** porque el APK aún no empaqueta `.so`.

APK de t43 (hashes **recalculados en esta sesión** sobre los ficheros existentes; coinciden con
t43):

| flavour | ABI | bytes | sha256 |
|---|---|---|---|
| base debug | arm64-v8a (idéntico en las 3) | 11.883.928 | `1C2AF10E5E73F9800B7724AB024CEE9396B4029D7AE92FC08B5A2B5D59F5743C` |
| full debug | arm64-v8a (idéntico en las 3) | 11.893.303 | `C8BE73C05D8E706660B0967249C65C92A5ACAE6DA715CA69EED6204A6443E675` |
| base release | arm64-v8a (idéntico en las 3) | 2.067.468 | `9CFD645B7141D840E87909F0B5B3043BC59C044C1345AACBE7E50BC23558ED64` |

Rutas: `app/port/app/build/outputs/apk/{base,full}/debug/app-<flavour>-<abi>-debug.apk` y
`.../base/release/app-base-<abi>-release-unsigned.apk`.

Los hashes de la matriz `c201102` (12.226.789 B `C840DAEC…`; full 16.342.291 B `5119DA04…`;
release `17602121…`) son **históricos**: el build limpio de G1 produjo otros bytes y el lock
válido es el de la tabla anterior ([BUILD.md](BUILD.md) append t43 §5). No reutilizar `c201102`.

## 4. Tests

- Matriz final t33 sobre `c201102`: **738 ejecuciones, 0 fallos**, 26 skipped diseñados
  (mechanics 203, compat 75, player 19, modules 32, net 44, qoe:api 34, qoe:otel 33,
  conviva 30+30, shaders 43, ll 33, vvc 18, lua 38, app 53 base + 53 full). Evidencia:
  [ACCEPTANCE.md](ACCEPTANCE.md) §0.1 y `docs/devices/evidence/logs/t33-final-matrix-*.log`.
- **Esta matriz NO se ha re-ejecutado en G1-b** → estado honesto: **sin verificar en esta
  sesión**. Se cita como evidencia de t33, no como resultado nuevo.
- Lo que sí se comprobó en esta sesión es que el código fuente no cambió desde `c201102`
  (`git diff --name-only c201102..HEAD` sin `.kt/.kts/.gradle/.xml`), por lo que la matriz
  describe el mismo código, no un árbol distinto.

## 5. Resumen del AUDIT (G0) y stubs que afectan a reproducción

AUDIT de 63 filas: **51 FUNCIONAL (incluye «estático»), 6 STUB, 0 ROTO, 6 FALTA**
([AUDIT.md](AUDIT.md) §7). No hay ninguna fila de dispositivo PASS: 0 PASS, 3 targets BLOCKED.

Stubs/huecos que afectan al camino de reproducción (§4 de AUDIT):

1. `:player:media3` es placeholder; el motor Media3 real vive en `:app/PlaybackController`, no
   detrás del módulo.
2. `:player:mpv` es placeholder y `libmpv.so` no existe en este host: no hay motor mpv real.
3. `:qoe:conviva` compila contra stubs; SDK propietario + customer key BLOCKED.
4. `:module:vvc` solo aporta probe/política; la decodificación VVC real está BLOCKED.
5. Captura/equivalencia del panel PHP BLOCKED sin credenciales reales.
6. vvdec se construyó en host (evidencia en `native/evidence/`) pero no está integrado ni
   empaquetado en el APK.

Huecos estructurales adicionales: sin `.so` en el APK; shaders/LL/Lua no cableados al player;
registro de módulos (`:core:modules`) no usado por `:app`; sin `androidTest`; sin firma de
release; sin CI.

## 6. Política de logs

Inventario comprobado en esta sesión con `git ls-files`:

- `logs/` (raíz del checkout) tenía **1** fichero trackeado: `logs/vvdec-3.3.0.log` (65 B; solo
  una cabecera `===== build_vvdec.ps1 … =====`, sin contenido de evidencia).
  **Decisión:** se retira del índice (`git rm --cached`), se ignora `/logs/` y no se commitea
  ningún log de build de la raíz. La evidencia real de vvdec está en
  `native/evidence/vvdec-3.3.0-symbols.txt` (citada en AUDIT §3.9 tras esta corrección).
- `docs/devices/evidence/logs/` tiene **34** ficheros trackeados. **Se conservan**: son
  evidencia de aceptación/dispositivo citada por ACCEPTANCE/BUILD/STATE (preflight y errores
  ADB de t2/t8/t9/t10, verificación offline del harness, fixtures, matriz t12/t33/t39, build
  limpio G1, auditoría no-GMS y size gate). No son logs de build genéricos: cada uno está
  referenciado por un documento o una puerta.
- `.gitignore` añade: `keystore.properties`, `*.jks`, `*.keystore`, `.env`, `.env.*` (con
  excepción `!server/.env.example`), `*.log` y `/logs/`, re-incluyendo la evidencia:
  `!docs/devices/evidence/logs/*.log`. Los directorios `build/` y `.gradle/` ya estaban
  ignorados, así que los logs de build dentro de ellos no entran al repo.

## 7. Política de secretos

- No hay `keystore.properties`, `.env`, `.jks` ni `.keystore` trackeados (comprobado con
  `git ls-files`; el `.env.example` sintético de `server/.env.example` sí se mantiene y no
  contiene secretos).
- El token de GitHub nunca se imprime ni se commitea; el acceso usa `gh` + credential helper
  ([ACCESS.md](ACCESS.md) §5).
- Las credenciales del panel se guardan en la app con `EncryptedSharedPreferences` (API 23+) y
  solo se persisten tras login correcto; el panel de referencia usa `demo`/`demo` sintético.
- El release ya está firmado localmente (G7-a): el keystore vive **fuera del repositorio**
  (`%USERPROFILE%\.uhd\release.keystore`) y `app/port/keystore.properties` (contraseñas incluidas)
  está cubierto por el `.gitignore` de §6 (`git check-ignore -v` verificado). `dist/` también está
  gitignored. No hay ningún secreto trackeado.

## 8. Comprobaciones ejecutadas para escribir este documento

| comprobación | comando (resumen) | resultado |
|---|---|---|
| rama/HEAD/sincronía | `git -C app/port status -sb`, `git log`, `ls-remote --heads origin fix/playback` | `fix/playback` partió de `3e1e17b`; durante la ronda aterrizó `d32ffdc` (G2 startup) y el commit G1-b va encima, sin ahead/behind tras el push |
| `:app` existe | `Select-String settings.gradle.kts -Pattern ':app'` | `include(":app")` en línea 52 |
| `compileSdk` fijado | lectura de `app/build.gradle.kts` | `compileSdk = 36`, `targetSdk = 36`, `minSdk = 21` |
| flavours/ABI | lectura de `app/build.gradle.kts` | `base`/`full`; `arm64-v8a, armeabi-v7a, x86_64`; `universalApk=false` |
| release sin firma | `apksigner verify app-base-arm64-v8a-release-unsigned.apk` | exit 1, `DOES NOT VERIFY — Missing META-INF/MANIFEST.MF`; sin `signingConfig` |
| hashes de artefactos | `Get-FileHash` sobre 6 debug + 3 release | coinciden con t43 (§3) |
| código sin cambios desde `c201102` | `git diff --name-only c201102..HEAD -- '*.kt' '*.kts' '*.gradle' '*.xml'` | vacío |
| logs trackeados | `git ls-files logs docs/devices/evidence/logs` | 1 log de build (retirado) + 34 de evidencia (conservados) |
| contrato de mecánicas | lectura de `Mechanics.kt` | `VALUE_COUNT = 184`, `SOURCED_COUNT = 158` |
| tests | — | **no re-ejecutados en G1-b** (evidencia t33, §4) |
| firma release | `apksigner verify --print-certs` sobre los 6 APK release | exit 0, 1 firmante, `Verifies`; v1=true, v2=true, v3=false; cert SHA-256 `e1885ea2…c9d4029` |
| keystore fuera del repo | `git check-ignore -v keystore.properties` y `dist/...` | ambos ignorados; keystore en `%USERPROFILE%\.uhd\release.keystore` |

## 9. Lo que queda explícitamente sin verificar

- La matriz completa de 738 tests sobre este árbol limpio (solo citada de t33).
- Cualquier ejecución en dispositivo (G2–G6): 0 PASS para los targets previstos; G2 está
  INDETERMINADA (runtime Xiaomi alternativo, MISMATCH) y G4–G6 sin ejecución.
- Login real contra panel: parte **host HTTP verificada** en el reintento 2026-12-11 (login/listas, ver G3); HTTPS :25463 y autenticación en la APP siguen **INDETERMINADAS**; captura/equivalencia PHP real sin credenciales de captura.
- Conviva real, libmpv, decodificación VVC software y shaders/LL cableados (G6).
- CI/publicación de la release firmada (G7 total) y la instalación/verificación de los APK firmados
  en dispositivo (G7-a solo produjo y verificó los artefactos en host).
- La afirmación de G3_LOGIN_HOST sobre el host: es un documento de sonda, no un PASS de app; el reintento 2026-12-11 da **HTTP PASS** en host, pero HTTPS y la autenticación en la APP siguen INDETERMINADAS.

## 10. Actualización G4 (t47) — Media3 y camino de reproducción

Esta sección registra el cambio de runtime de reproducción de t47. No reclama PASS de dispositivo:
el primer frame/soak siguen siendo evidencia de la puerta de dispositivo correspondiente.

### Media3 1.4.1 → 1.8.1

| elemento | valor |
|---|---|
| versión anterior | **1.4.1** (exoplayer, exoplayer-hls, ui, datasource) |
| versión nueva | **1.8.1** (`app/build.gradle.kts:160-163`) |
| motivo | La última estable de Media3 **1.11.1** se intentó de verdad y falló en `:app:processBaseDebugMainManifest`: `uses-sdk:minSdkVersion 21 cannot be smaller than version 23 declared in library androidx.media3:media3-exoplayer-hls:1.11.1`. Las notas oficiales de Media3 indican que **1.9.0** subió `minSdk` a 23; **1.8.1** es la última estable compatible con el `minSdk 21` del producto. |
| compatibilidad | El código existente compila sin cambios de API con 1.8.1; `:core:net`, `:app:testBaseDebugUnitTest`, `:app:assembleBaseDebug` y `:app:assembleFullDebug` en verde. |
| APK debug (base/full, arm64) | base 15.788.171 B sha256 `30DBE7BC…FB3182`; full 15.797.546 B sha256 `555A9CCB…B8F0D`. El tamaño sube por las clases nuevas de Media3; el gate de 45 MiB es de release (G1/G7). |

### Cambios de camino de reproducción (t47)

- **Datasource resiliente** (`app/src/main/kotlin/.../playback/net/`): clasificación de
  403/404/4xx/5xx/timeout, backoff exponencial con jitter/techo derivado de
  `Mechanics.Buffering.retry_times`+`quick_switch`, hooks inyectables de rotación 403 y
  re-resolución 404 (sin credenciales en código), `Range` y cancelación cooperativa.
- **Buffer** (`PlaybackBufferPlan.kt`): `minBufferMs`=suelo 30 s, `maxBufferMs`=`BudgetPolicy`
  acotado al cap 90 s (30 s en el perfil 2 GB), pre-roll 15 s (pánico), `targetBufferBytes`
  explícito positivo (nunca -1).
- **Conexión única** (`SingleConnectionLimiter.kt`): `max_connections` leído de `user_info` en
  ingest; permiso uno-a-uno desde `open` hasta `close`; el controller hace `stop()` de la fuente
  anterior antes de abrir la siguiente.
- **Cola de cambios** (`SerialSwitchQueue.kt`): un cambio en vuelo, coalescing al último; prueba
  de 20 cambios rápidos sin solape y con una sola conexión; placeholder hasta primer frame.
- **Forma real del panel** (`:core:net`): tolera `category_ids` array, `is_adult` int y
  `custom_sid: null` observados en G3, manteniendo fixtures y rechazos de tipo/extra.
- **IDR:** Media3 1.8.1 no expone API pública de IDR/keyframe (verificado con `javap` sobre
  `ExoPlayer`/`DefaultTrackSelector`); el cambio se aplica en la siguiente frontera de
  chunk/segmento con placeholder; no se promete alineación IDR exacta.
- Documento completo con `archivo:línea`: [G4_PLAYBACK_PATH.md](G4_PLAYBACK_PATH.md).

### Verificación y límites

- `:core:net:testDebugUnitTest`: **47/0** (3 tests nuevos de forma real).
- `:app:testBaseDebugUnitTest`: **78/0** (25 tests nuevos de resiliencia/buffer/cola).
- `:app:assembleBaseDebug` y `:app:assembleFullDebug`: BUILD SUCCESSFUL.
- Commits de t47: `3aa055e`, `46a2cfe`, `7676f74` y este commit de Media3/docs.
- **INDETERMINADO:** primer frame/soak de 30 min con este código en el dispositivo (la evidencia
  G4-bis de la puerta de dispositivo es de otro workstream y no se reclama aquí); token/re-resolve
  reales no cableados (hooks null); retry de mitad de cuerpo no implementado (solo apertura/
  cabeceras); HLS serializado puede bajar throughput con `max_connections=1`.

## 11. Actualización G3-retry (t51, 2026-12-11)

Reintento corto post-cooldown con presupuesto **4 peticiones HTTP + 1 TCP**, seriales
(≥1,6 s entre ellas), `Connection: close`, UA `okhttp/4.12.0`:

- login `player_api.php`: HTTP **200**, `application/json`, 524 B, `auth=1`,
  `max_connections` String `"1"`, formatos `m3u8/ts/rtmp`;
- `get_live_categories`: **737** categorías (200, JSON, 58 350 B);
- `get_live_streams`: **26 525** canales (200, JSON, 9 307 849 B);
- credenciales inválidas (una sola petición): HTTP **513**, `application/json`,
  cuerpo 0 B — **no** `{"user_info":{"auth":0}}`, sin 401/500 → desviación del
  proveedor/CDN;
- HTTPS :25463: comprobación TCP única → **CONNECT_FAILED** (~6,0 s); sin
  handshake TLS, certificado no validado → **INDETERMINADA**.

Resultado: **HOST HTTP = PASS**; **HTTPS = INDETERMINADA**; **APP login y
persistencia de sesión tras reinicio = INDETERMINADAS** (dispositivo pendiente).
Evidencia: [G3_LOGIN_HOST.md](G3_LOGIN_HOST.md) apéndice 2026-12-11; commit
`g3: post-cooldown host retry`. No se commitean credenciales.

## 12. Rebuild de APK (2026-12-11, HEAD e2f2166 + réplica UI original)

Build completo de las 4 variantes sobre el árbol actual (playback probado + **home réplica
de OTT Navigator 1.7.6.1**, fondos/fuentes/iconos originales), con el wrapper serializado:

`pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":app:assembleBaseDebug :app:assembleFullDebug :app:assembleBaseRelease :app:assembleFullRelease"`

Resultado: **BUILD SUCCESSFUL in 14m 23s, exit 0**, 636 tareas. APK (las 3 ABI de un
flavour son byte-idénticas hoy porque aún no hay `.so` empaquetadas):

| flavour | variante | bytes | sha256 |
|---|---|---:|---|
| base | debug | 13.164.972 | `1750A10E02335102D7C17138BBE3BB4DE0AF2AD8D507FF78CD81C7AB8B2BCF97` |
| full | debug | 13.010.364 | `89944B7981B2599D75445DD04602B079F61564BF97E9A12E2B1E81B58B4A5746` |
| base | release **firmada** | 2.971.791 | `C02C841BCEFD47473647122F97864CCB40623E4D695A5C9ECF454C4ECA407057` |
| full | release **firmada** | 2.971.801 | `D8BD13023DDBAC2946F295762711B775CFBA4094BB459CC0D8E0FB2B2A9689AA` |

- `dist/`: `app-{base,full}-<abi>-release-signed.apk` (3 ABI cada uno).
- `apksigner verify` → **exit 0** en los 6 release; certificado `e1885ea2…c9d4029` (mismo keystore de G7-a).
- `audit_no_gms.ps1` → **AUDIT PASS** (6 debug APK, 2 escaneados, 13 dex/APK; 254 fuentes, 1 allowlist).
- `check_apk_size.ps1 -SkipBuild` → **SIZE GATE PASS**: 3 release base de 2.971.791 B = **2,83 MiB** ≤ 45 MiB.
- **UI réplica**: home/rail/tiles/paneles medidos del original 1.7.6.1; fuentes, iconos y fondo
  extraídos; ver [UI_REPLICA.md](UI_REPLICA.md). Captura final `replica-home-final2-20261211.png`.
- **Panel real en emulador**: login 737/26.525 persistente; TS >30 min con ENDED recuperado;
  HLS 10 min tras redirect; **50 zaps + 20 cambios de calidad** sin error/crash; corte de red
  10 s superado. Primer `PLAYING` ~6,2 s (no <4 s). **Xiaomi/Fire TV físico**: INDETERMINADOS;
  2 h y visual/audio por zap sin ejecutar.

## 11. ABR dual-EWMA (t52)

- `PlaybackController` ya no usa el `DefaultBandwidthMeter` implícito: recibe
  `DualEwmaBandwidthMeter` (hls.js `EwmaBandWidthEstimator`: fast 3 s, slow 9 s, default
  500 000 bps, `min(fast,slow)`, filtro de muestras <50 ms) mediante
  `ExoPlayer.Builder.setBandwidthMeter`.
- `AdaptiveTrackSelection.Factory` configurado con `bandwidthFraction=0.95`,
  `minDurationForQualityIncreaseMs=10 000`, `maxDurationForQualityDecreaseMs=25 000`.
  `abrBandWidthUpFactor=0.7` **no existe 1:1** en Media3: el helper
  `AbrCalibration.upgradeVetoed` documenta la regla hls.js, pero no se cablea al selector; el
  mapeo es parcial (ver [ABR_CALIBRATION.md](ABR_CALIBRATION.md)).
- La implementación es local y testeada (**96 tests/0 fallos**, 18 nuevos) y el APK base compila;
  el comportamiento ABR en dispositivo sigue **INDETERMINADO** (Xiaomi ADB offline). No se reclama
  PASS. Logs `UHDABR meter=…` / `UHDABR estimate_bps=…` quedan para la validación real.
- Archivos: `playback/net/{Ewma,DualEwmaEstimator,DualEwmaBandwidthMeter}.kt`,
  `playback/AbrCalibration.kt`, tests de `playback/{AbrCalibrationTest,...}` y
  [ABR_CALIBRATION.md](ABR_CALIBRATION.md).

## 12. Content Brain opcional en ingestión (t54)

- `:core:net` añade `MetadataClient` + modelos tolerantes `MetadataDocument`/`MetadataChannel`/
  `MetadataProgram`/`MetadataStats` para `metadata.php` (t53). Timeout corto 2 s, sin retries y
  **fallback silencioso** (null) si el endpoint falta/está off/falla; no toca login, listas,
  EPG estricta ni reproducción.
- `IngestController` fetcha el sidecar en un worker separado tras el connect, con guard de
  generación; publica `IngestUiState.metadata` sin cambiar `error`/`status`/`loading` si falla.
- UI Live/EPG: con metadata muestra logo (imagen o slot `LOGO`), categoría, `NOW`/`NEXT` y un
  toggle **Hide duplicates** que filtra sólo la presentación por `duplicate_group`; sin metadata
  la pantalla queda exactamente como antes. La lista estricta `streams` nunca se filtra, por lo
  que el playback sigue por `streamId`.
- Tests: `:core:net` **66/0** (parser tolerante, fallback 404/timeout/disabled/malformed, merge y
  dedupe de presentación), `:app` **98/0** (estado de ingestión + 96 previos); build base OK.
- **INDETERMINADO**: validación visual en dispositivo (Xiaomi ADB offline); no se reclama PASS.
  Documento: [INGESTION.md](INGESTION.md) §7.

## 13. Playlist externo JWT y resiliencia (t55)

- Fuente externa opcional configurable en Live/EPG: playlist URL + cabeceras (`Authorization`,
  Referer, Cookie...), endpoint de token y user id, persistidos en el `EncryptedSharedPreferences`
  de ingest. Sin hosts/tokens en BuildConfig ni logs; `ExternalPlaylistConfig.toString()` y
  `redactedHeaders()` redactan secretos.
- `TokenProvider` (2 s) pide/refresca token con expiración cacheada; `ExternalPlaylistSession`
  mezcla cabeceras estáticas + `Bearer` actual. `ResilientHttpEngine` lee las cabeceras en **cada**
  intento (playlist y segmentos) y en **401/403** el hook `onForbidden` refresca y reintenta una vez;
  sin provider falla explícito. `SingleConnectionLimiter` sigue serializando `max_connections=1`.
- `LiveRecoveryPolicy`: 404 persistente en HLS tras agotar retries → una recarga de manifiesto
  (live edge aproximado), nunca segunda recarga. Media3 1.8.1 no tiene gap-jump público; un
  manifiesto corrupto se reintenta/recarga sin crash pero no se garantiza conservar el buffer.
- `M3uParser`: URLs relativas resueltas, directivas desconocidas (`#EXTVLCOPT`, `#EXT-X-APE-*`)
  ignoradas (no HDR/LCEVC), límite 32 MiB y prueba de 16,7 MB; el parseo de canales no corre en UI.
- Tests: `:core:net` **77/0** (11 nuevos), `:app` **103/0** (5 nuevos de engine 401 y recovery
  política); build base OK. **INDETERMINADO** el streaming real en Xiaomi (ADB offline); no PASS.
  Documento: [INGESTION.md](INGESTION.md) §8.
## 13. Réplica de UI original (2026-12-11, nueva solicitud)

- Se extrajo del APK original instalado la versión **1.7.6.1**, su fondo 1920x1080, Fira Sans Condensed y Material Design Icons.
- Nuevo home Compose medido: rail 56 dp, tiles 120 dp, fila inferior al 87 %, Ajustes a la derecha con contenido indentado, paneles Live/Guía/Biblioteca/Radio/Buscar/Acerca y player.
- Evidencia: [UI_REPLICA.md](UI_REPLICA.md), docs/devices/evidence/original-*.png y eplica-*.png. APK debug instalado en emulador; captura final eplica-home-final2-20261211.png.
- Pendiente: submenús de Ajustes, datos VOD/radio, selector de fondo, D-pad fino, módulo 'shopping' (término a aclarar), canales 4K/curación premium y rebuild release.

