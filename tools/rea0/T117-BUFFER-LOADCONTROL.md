# T117 — Player: buffer_seconds persistido gobierna DefaultLoadControl

Fecha: 2026-12-12. Base t116/ADCD. No se ejecutó reproducción de dispositivo; t118 verifica.
**Sin PASS de dispositivo.**

## Implementación

- `PlaybackBufferPlan.forProfile(budget, bitrate, requestedSeconds)`:
  - `30/60/90` → `maxBufferMs = 30_000/60_000/90_000`;
  - valor numérico fuera de rango → clamp a floor 30 s / cap 90 s;
  - `null`/UNKNOWN → plan por defecto previo (`BudgetPolicy` + RAM/cache);
  - `minBufferMs` floor 30 s, pre-roll 15 s, `targetBufferBytes` positivo (nunca -1).
- `PlaybackBufferPlan.parsePersistedSeconds(raw)` solo acepta entero decimal; `null`, `""`,
  `UNKNOWN`, `abc` → null (fallback).
- `PlaybackController` recibe `persistedBufferSeconds` (inyectable, por defecto lee SOLO
  `AppGraph.settingsStore.readAll()["buffer_seconds"]`; no el default del modelo). `buildLoadControl`
  pasa el valor a `PlaybackBufferPlan.forProfile` y `DefaultLoadControl.Builder`
  `.setBufferDurationsMs(... plan.maxBufferMs ...)`. Sin valor persistido se conserva el plan actual.
- No se modificó `settings/` ni el store; solo se lee. Player contract (tunnel off, passthrough
  probado, positive bytes, maxConnections) intacto. Proveedor/APE/studio no tocados.

## Evidencia de que el valor llega al LoadControl

1. `PlaybackController.buildLoadControl()` llama `PlaybackBufferPlan.forProfile(profile.budget,
   TARGET_BITRATE_BPS, persistedBufferSeconds())`.
2. `PlaybackBufferPlan.forProfile` devuelve `LoadControlPlan(maxBufferMs = requestedSeconds*1000)`
   (clamp).
3. `DefaultLoadControl.Builder.setBufferDurationsMs(plan.minBufferMs, plan.maxBufferMs, ...)`.
4. `PlaybackBufferPlanTest` prueba 30/60/90, clamp 10/120, null/UNKNOWN y bytes positivos.

## Tests / build

- `:app:testBaseDebugUnitTest` exit 0: **152 tests / 0 fallos** (3 nuevos de buffer plan).
- `:app:assembleBaseRelease` exit 0.
- APK x86_64: **2.550.682 B**, SHA-256
  **FCD8BDB4ED13B8B8650A225967A5EEC3632CD467FF30AAFD83E195BAEFE83678**.
- apksigner --verbose: v1/v2 true, 1 signer, exit 0.
- Freeze: `tools/rea0/frozen/uhd-extreme-home-t117-FCD8BDB4...3678.apk` + SHA256SUMS.
- ADCD/ECA34 intactos.

## Límite / pendiente t118

El valor se lee al construir el `PlaybackController` (arranque del servicio); cambiarlo con el
servicio ya creado no reconstruye el `ExoPlayer` vivo. t118 debe verificar con buffer 30/60/90
persistido antes del arranque que el `DefaultLoadControl` efectivo usa el `maxBufferMs` esperado
(evidencia runtime/log) y que UNKNOWN conserva el default. No se declara PASS.
