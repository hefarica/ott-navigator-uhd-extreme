# T119 — Player: pip persistido gobierna Picture-in-Picture

Fecha: 2026-12-12. Base t118/FCD8. No se ejecutó PiP de dispositivo; t120 verifica. **Sin PASS.**

## Implementación

- Nueva política pura `PipPolicy.decide(pipSettingEnabled, profileAllowsPip, playbackActive)`:
  - `pip=false` → `SETTING_OFF` (bloquea toggle manual y onUserLeaveHint);
  - perfil sin `budget.allowPip` → `PROFILE_DISALLOWS`;
  - sin playback activo → `NO_PLAYBACK`;
  - solo los tres verdaderos → `allowed=true`.
- `AppGraph.pipDecision()` construye la política con:
  - `settings.value("pip") != "false"` (valor persistido cargado en SettingsModel),
  - `ui.profile.budget.allowPip`,
  - `ui.playback.active`.
  `pipEnabled()` ahora es el booleano de la decisión.
- `MainActivity.enterPipIfPossible()` evalúa la decisión antes de llamar a
  `enterPictureInPictureMode`; muestra el motivo exacto. `togglePip()` sigue llamando a ese punto,
  y `onUserLeaveHint()` solo entra si `pipEnabled()` (ya incluye setting+perfil+playback).
- No se tocó `settings/`, app original, proveedor ni studio.

## Tests / build

- `:app:testBaseDebugUnitTest` exit 0: **156 tests / 0 fallos**.
- Nuevo `PipPolicyTest` 4/0: pip=false, perfil sin PiP, playback inactivo, los tres activos.
- `:app:assembleBaseRelease` exit 0.
- APK x86_64: **2.551.284 B**, SHA-256
  **3AE097A7F3B15B2FF5374E6949D8041A891F44B6E2D8A9B36D13F3F1EC93A7AC**.
- apksigner --verbose: v1/v2 true, 1 signer, exit 0.
- Freeze: `tools/rea0/frozen/uhd-extreme-home-t119-3AE097A7...A7AC.apk` + SHA256SUMS.
- FCD8/ECA34 intactos.

## Pendiente t120

Instalar 3AE0 con autorización DS-06; verificar con pip=false que toggle y salir a Home no entran
a PiP; con pip=true + perfil allowPip + playback activo que sí entra; perfil sin PiP y playback
inactivo bloqueados; UI no debe declarar PASS sin esa evidencia.
