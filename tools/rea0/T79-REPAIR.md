# T79 — DPAD t78 + bounds de icono + BACK (Home)

Fecha: 2026-12-12. Base: t77 (0755). No se instaló; t80 verifica. **Sin PASS.**

## t78 confirmó

- DPAD seguía inerte: `focusTarget()` en el root no bastó para que `onPreviewKeyEvent`
  recibiera/ejecutara el grafo.
- Iconos main/secondary seguían 72x64 / 38x36 pese a `requiredSize`/Canvas; el nodo semántico
  del icono se reporta con la altura de la línea Mdi.
- BACK en Home dejaba `NO_FOCUS` tras salir de Library.

## Cambios

1. **DPAD en el nodo enfocado:** `homeActionNode` recibe `onDirection` y maneja
   `Key.DirectionUp/Down/Left/Right` directamente en el nodo focusable (además del root
   `onPreviewKeyEvent` y `focusTarget`). `moveHomeFocus(tag, direction)` aplica
   `HomeFocusPolicy.next()`, actualiza `focusedHomeId` y solicita el `FocusRequester`.
   Se pasa por Rail/HomeCenter/HomeBottom/tiles. El root ya no consume cuando
   `focusedHomeId == null`: deja que el nodo enfocado resuelva.
2. **Iconos:** `IconNode` usa `requiredSize`, `zIndex(1f)`, fondo casi negro y Canvas de tamaño
   completo; `IconGlyph` también dibuja un fondo de tamaño completo, oculto de semántica. El
   objetivo es que el nodo accesible no herede la línea de texto (72x72/38x38), sin mover tiles
   ni labels.
3. **BACK en Home:** `focusEpoch` fuerza un `LaunchedEffect` tras BACK; `restoreHomeId` se fija
   explícitamente a `uhd_home_live` y se solicita tras el frame. Se conserva la restauración por
   id lógico al volver de secciones.

## Build

- `:app:testBaseDebugUnitTest` exit 0: **127/0**.
- `:app:assembleBaseRelease` exit 0.
- APK x86_64: **2.535.635 B**, SHA-256
  **511F7D3C3103A01CF353DB15FA82B421C220B515816666A917C431D58D9DCA30**.
- apksigner --verbose: v1/v2 true, 1 signer, exit 0.
- Freeze: `tools/rea0/frozen/uhd-extreme-home-t79-511F7D3C...9DCA30.apk` + SHA256SUMS.
- 0755/5CC5/DC9C/ECA34 intactos; no reutilizados.

## Pendiente t80

Instalar 511F solo con autorización DS-06, emulator-5568; verificar primer DOWN, seis accesos,
rail 1–7, BACK Guide/Library/Home con foco, y capturar XML/PNG para verifier
`GEOMETRY_PASS/issues=[]`. No se declara PASS.
