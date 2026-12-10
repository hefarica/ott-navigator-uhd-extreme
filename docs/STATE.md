# STATE — estado real de las puertas G0–G7

Fecha: **2026-12-10 (America/Bogota)**. Ámbito: rama `fix/playback` del repositorio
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
| **G2** acceso a dispositivo real (ADB) | **INDETERMINADA** | G2 startup gate intento 1 ([G2_STARTUP.md](G2_STARTUP.md), commit `d32ffdc`): un runtime Xiaomi respondió en `192.168.1.2:5555`, pero **no es el target esperado**: `MiTV-AFMU1` (guion), **Android 14 / API 34**, SoC `AMLS905X5M`, producto `adastra`/`twilight`, ABI `armeabi-v7a`; preflight lo clasifica **MISMATCH** frente a `MiTV_AFMU1`/API 30/S905Y4. En ese runtime alternativo el objetivo de cold start **no se cumplió** (1 de 5 arranques <2,5 s; mediana 2650 ms; sin crash/ANR/diálogo). Fire TV y genérico siguen OFFLINE. **0 PASS para los targets previstos.** Evidencia: `docs/G2_STARTUP.md`, `docs/devices/evidence/g2-*`, `docs/devices/xiaomi-mitv-4k/install-20261210T141344/`. |
| **G3** login real contra panel | **PENDIENTE / INDETERMINADA** | `docs/G3_LOGIN_HOST.md` (commit `2c200b6`) documenta una sonda host HTTP/HTTPS, pero la autenticación **en la app** está marcada INDETERMINADA en ese mismo documento porque depende de G2/dispositivo; el panel de referencia es sintético (`demo`/`demo`) y no hay credenciales reales (`OTT_XTREAM_*`) ni captura [AUDIT.md](AUDIT.md) §5. |
| **G4** primer frame en dispositivo | **PENDIENTE** | Código presente (`PlaybackService`, `PlaybackController`, extras `uhdextreme.test.url`, `UHDSTATS`), pero no hay ejecución en stick/emulador: 0 PASS de dispositivo (AUDIT §5, [ACCEPTANCE.md](ACCEPTANCE.md) §0.4). |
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
- Login real contra panel, captura/equivalencia PHP y credenciales reales (G3).
- Conviva real, libmpv, decodificación VVC software y shaders/LL cableados (G6).
- CI/publicación de la release firmada (G7 total) y la instalación/verificación de los APK firmados
  en dispositivo (G7-a solo produjo y verificó los artefactos en host).
- La afirmación de G3_LOGIN_HOST sobre el host: es un documento de sonda, no un PASS de app.
