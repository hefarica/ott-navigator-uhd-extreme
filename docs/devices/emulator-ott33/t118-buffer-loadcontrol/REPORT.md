# REPORT t118 — buffer_seconds en LoadControl (t117/FCD8): **PASS**

Fecha: 2026-12-12 (America/Bogota) · `emulator-5568` (AVD ott33, API 33, x86_64) ·
APK verificado: **FCD8** (2.550.682 B, SHA-256 `FCD8BDB4ED13B8B8650A225967A5EEC3632CD467FF30AAFD83E195BAEFE83678`).

## Resultado: **PASS**

`buffer_seconds` persistido (30/60/90) llega al `maxBufferMs` que se pasa a
`DefaultLoadControl.Builder.setBufferDurationsMs`; null/UNKNOWN conserva el plan por defecto;
clamp 30..90 s; `targetBufferBytes` positivo; el contrato Media3 (tunnel/passthrough) no cambia.
La suite y el build pasan.

| criterio | resultado | evidencia |
|---|---|---|
| 30/60/90 → maxBufferMs; invalid/UNKNOWN default | **PASS** | `mapping-evidence.txt`; `PlaybackBufferPlanTest` 6/0 con asserts exactos |
| Clamp floor/cap y bytes positivos; tests verdes | **PASS** | 10→30k, 120→90k; minBuffer=30k, pre-roll=15k, `targetBufferBytes>0` y ≤Int.MAX; 152/0 |
| Sin settings/app original/proveedor/studio | **PASS** | `diff-scope.txt`: solo PlaybackBufferPlan, PlaybackController, test, auth/doc y SHA256SUMS |
| Suite/build + PASS/FAIL | **PASS** | 152 tests/0; `assembleBaseRelease` exit 0; `GRADLE-LOCK released` |

## Cadena verificada

1. `PlaybackController` default `persistedBufferSeconds` lee **solo**
   `AppGraph.settingsStore.readAll()["buffer_seconds"]`; `parsePersistedSeconds` devuelve null para
   null/""/UNKNOWN/abc.
2. `PlaybackBufferPlan.forProfile(budget, bitrate, requestedSeconds)`:
   - `requestedSeconds` 30/60/90 → `maxBufferMs` 30 000/60 000/90 000;
   - fuera de rango → clamp `coerceIn(30,90)` (10→30k, 120→90k);
   - null → plan previo (`BudgetPolicy`), 2 GB = 30 000 ms;
   - `minBufferMs=30 000`, `bufferForPlayback*`=15 000, `targetBufferBytes` positivo.
3. `buildLoadControl()` llama `setBufferDurationsMs(plan.minBufferMs, plan.maxBufferMs,
   plan.bufferForPlaybackMs, plan.bufferForPlaybackAfterRebufferMs)` y
   `setTargetBufferBytes(plan.targetBufferBytes)`.
4. Diff de `PlaybackController`: solo import `AppGraph`, lambda de persistencia y la llamada a
   `forProfile`; tunnel/passthrough/contrato Media3 sin cambios.

## Tests/build

- `:app:testBaseDebugUnitTest` exit 0: **152 tests / 0 fallos** (`PlaybackBufferPlanTest` 6/0).
- `:app:assembleBaseRelease` exit 0.
- APK FCD8 2.550.682 B; apksigner v1/v2 1 firmante; auth FCD8; host sha = device sha.
- Tests existentes conservados: la suite pasa de 149 a 152 con los 3 nuevos casos de buffer.

## Device (complementario, sin proveedor/streams)

- Instalación solo en `emulator-5568`; `studio.scillarium` intacto.
- `buffer_seconds` ciclado y persistido 90 → relanzar → 90; 30 → relanzar → 30; 60 → relanzar → 60
  (`buffer-persistence.txt`): la entrada persistida que leerá el controller antes del arranque del
  servicio es la correcta.
- Home 1280×900 y 1280×720@160 → `GEOMETRY_PASS/38/[]`; wm restaurado; 0 marcadores de playback.

## Límite declarado

`UHDSTATS` expone `bufferMs` actual, no `DefaultLoadControl.maxBufferMs`; sin proveedor/streams ni
instrumentación no se puede leer el `maxBufferMs` efectivo en runtime. Por eso el mapeo 30/60/90 y
el fallback se acreditan con el código y la suite JVM, y el dispositivo acredita la ruta de entrada
persistida y Home. **No se declara PASS de reproducción real.**

## Evidencia

`app/port/docs/devices/emulator-ott33/t118-buffer-loadcontrol/`:
`mapping-evidence.txt`, `contract-check.txt`, `diff-scope.txt`, `diff-numstat.txt`,
`runtime-limit.txt`, `buffer-persistence.txt`, XML de Reproductor/Home, verifies 900/720,
`apksigner.txt`, `authorization.txt`, `install.txt`, `gradle.log`, `EVIDENCE-SHA256.txt`, este
informe.

## Límites

- Sin provider/streams/player real: 0 PASS de reproducción o de 2 h/RSS.
- Solo emulador API 33 x86_64; 0 PASS de Mi TV/Fire TV/genérico.
- Sin commits (AGENTS.md).
