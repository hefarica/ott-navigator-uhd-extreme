# T90 — BACK desde Buscar estabiliza un único uhd_home_live

Fecha: 2026-12-12. Base: t89/7CB5 (1280x900 + 16:9). No se instaló; t91 verifica. **Sin PASS.**

## Borde t89

Con foco en `uhd_home_search`, BACK no estabilizaba `uhd_home_live`: a 1 s inestable, a 2 s
live+search, a 5 s search. Desde live, BACK→live sí funcionaba.

## Corrección

- `BackHandler` en HOME ya solicitaba live en el mismo evento; ahora además activa
  `backStabilizing=true`.
- `LaunchedEffect(panel,focusEpoch,backStabilizing)`:
  - petición inmediata + tras `withFrameNanos`;
  - si `backStabilizing`, **fuerza `uhd_home_live` cada 100 ms durante 5.1 s** para vencer la
    restauración tardía de search del sistema/accessibility; luego apaga el flag;
  - si no, conserva los reintentos de sección 600/1200/2000 ms con `retryHomeFocus` (no roba
    foco si el usuario movió).
- `moveHomeFocus`, `openPanel`, `closeHome` y el handler DPAD ponen `backStabilizing=false`,
  de modo que la primera interacción del usuario cancela el watchdog.
- `onFocusChanged` del root, si `backStabilizing`, restaura live y no search.
- BACK desde Guide/Library sigue usando `closeHome()` y restaura el id lógico de la sección.
- No se toca DPAD/HomeFocusPolicy/38 tags/geometría 1280x900/16:9.

## Verificación

- `:app:testBaseDebugUnitTest` exit 0: **131/0**.
- `:app:assembleBaseRelease` exit 0.
- APK nuevo x86_64: **2.537.846 B**, SHA-256
  **48585F1D1AD6C023E93238F2C91DC8AFF3E65362BDABD9E631C97D6BBE32DA96**.
- apksigner --verbose: v1/v2 true, 1 signer, exit 0.
- Freeze: `tools/rea0/frozen/uhd-extreme-home-t90-48585F1D...DA96.apk` + SHA256SUMS.
- 7CB5 `7CB565C0...29AB`, 2777 `27778DB9...E6DF`, FF13/511F/ECA34 intactos.
- No player/APE/proveedor/studio.

## Pendiente t91

Autorizar 4858, install solo emulator-5568; foco en search → BACK y XML a 0/1/2 s con un único
`uhd_home_live`; BACK live/Guide/Library; geometría 1280x900 + 720/1080/1440/2160
`GEOMETRY_PASS/38/[]`. No se declara PASS.
