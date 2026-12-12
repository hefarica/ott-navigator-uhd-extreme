# REPORT t120 — PiP persistido (t119/APK 3AE0): **PASS**

Fecha: 2026-12-12 (America/Bogota) · `emulator-5568` (AVD ott33, API 33, x86_64) ·
APK verificado: **3AE0** (2.551.284 B, SHA-256 `3AE097A7F3B15B2FF5374E6949D8041A891F44B6E2D8A9B36D13F3F1EC93A7AC`).

## Resultado: **PASS**

La política PiP exige los tres gates (setting, `budget.allowPip`, playback activo), el setting
`false` gana siempre, `togglePip` y `onUserLeaveHint` pasan por la misma decisión, y las razones de
bloqueo son distintas. En dispositivo: pip=false no entra; pip=true sin playback no entra; pip=true
con playback activo (fixture HLS local) **sí entra en PiP** (`mode=pinned`,
`rootPinnedTask=Task=186`). Suite/build verdes y sin cambios fuera de PiP.

| criterio | resultado | evidencia |
|---|---|---|
| pip=false bloquea ambos caminos; pip=true solo con perfil+playback | **PASS** | `pip-false-home.txt` (no PiP); `pip-active-evidence.txt`/`pip-active.png` (PiP con playback); `PipPolicyTest` 4/0; wiring de `togglePip`/`onUserLeaveHint` |
| Política testeada; suite/build verdes | **PASS** | 156 tests/0; `PipPolicyTest` 4/0; `assembleBaseRelease` exit 0 |
| Sin settings/app original/proveedor/studio | **PASS** | `diff-scope.txt`: solo AppGraph/MainActivity/PipPolicy/test/docs; studio intacto |
| PASS/FAIL con evidencia | **PASS** | XML/PNG/JSON/txt + `REPORT.md` + `EVIDENCE-SHA256.txt` |

## Política y wiring

- `PipPolicy.decide(settingEnabled, profileAllowsPip, playbackActive)`:
  `false` → `SETTING_OFF`; perfil sin PiP → `PROFILE_DISALLOWS`; sin playback → `NO_PLAYBACK`;
  solo los tres `true` → `allowed=true`.
- `AppGraph.pipDecision()`: setting `!= "false"`, `budget.allowPip`, `ui.playback.active`.
- `MainActivity.togglePip()` → `enterPipIfPossible()` → decisión antes de
  `enterPictureInPictureMode`; mensajes exactos por razón.
- `onUserLeaveHint()`: `if (pipEnabled() && active) enterPipIfPossible()`.
- Razones distintas cubiertas por `PipPolicyTest` (SETTING_OFF / PROFILE_DISALLOWS /
  NO_PLAYBACK / allowed).

## Dispositivo

1. **pip=false**: prefs con `<string name="pip">false</string>`, HOME → launcher enfocado, app
   fullscreen `visible=false`, sin tarea PiP.
2. **pip=true, playback inactivo**: HOME → mismo resultado (NO_PLAYBACK).
3. **pip=true, playback activo**: fixture HLS local
   (`scripts/device/fixtures/media`, servido en host:8765; sin proveedor/credenciales) vía
   `PlaybackService` DEBUG_PLAY (`UHDSWITCH result=requested format=HLS`, `UHDSTATS` con vídeo/audio
   activos). HOME → `Task{23835d2 #186 ... mode=pinned visible=true}`,
   `mLastReportedPictureInPictureMode=true`, `bounds=[792,513][1264,778]`,
   `rootPinnedTask=Task=186`; captura `pip-active.png` con la ventana PiP ("Reproduciendo").
4. **perfil sin PiP**: cubierto por `PipPolicyTest` (el perfil del emulador tiene allowPip=true y no
   se mutó).
5. **toggle manual**: `togglePip` comparte `enterPipIfPossible`/`pipDecision` con el camino
   `onUserLeaveHint` ejecutado; pip=false devuelve SETTING_OFF antes de entrar.

Home 1280×900 y 1280×720@160 → `GEOMETRY_PASS/38/[]`; wm restaurado; `studio.scillarium` intacto;
0 dependencia de proveedor/APE.

## Límite declarado

- La rama `PROFILE_DISALLOWS` no se ejecutó en dispositivo (requeriría mutar el perfil; se acredita
  con el test puro).
- El toggle manual no se pulsó por separado; comparte el mismo call site ya ejecutado por
  `onUserLeaveHint` y está cubierto por la política/test.
- Sin reproducción de 2 h/RSS ni proveedor; solo el fixture local para el gate de playback.

## Evidencia

`app/port/docs/devices/emulator-ott33/t120-pip/`:
`pip-policy-evidence.txt`, `device-checks.txt`, `diff-scope.txt`, `diff-names.txt`,
`pip-false-home.txt`, `pip-true-inactive-home.txt`, `pip-true-active-home.txt`,
`pip-active-evidence.txt`, `pip-active.png`, `playback-stats.txt`, `prefs-*.xml`,
`home-geometry-1280x900/720` + verifies, `apksigner.txt`, `authorization.txt`, `install.txt`,
`gradle.log`, `EVIDENCE-SHA256.txt`, este informe.

## Límites

- Solo `emulator-5568` (API 33 x86_64); 0 PASS de Mi TV/Fire TV/genérico.
- Sin proveedor/streams reales; fixture HLS local para el gate de playback.
- Sin commits (AGENTS.md).
