# T77 — DPAD t64 + iconos t74 (Home)

Fecha: 2026-12-12 (America/Bogota). Base UI: t57/t63/t73. No se instaló; verificación t78.

## Defectos reales confirmados

### t64-navigation: DPAD inerte

`docs/devices/emulator-ott33/t64-navigation/FAIL.md`: cold focus `uhd_home_live` 3/3, BACK de
Guide/Library restaura, pero DOWN/LEFT/RIGHT/UP no mueven el foco. `HOME` sí llega al launcher,
por lo que los keyevents se entregan; el `onPreviewKeyEvent` del root no estaba en el focus path
porque el `BoxWithConstraints` solo era un layout ancestor, no un `focusTarget`.

**Fix:** root `.focusTarget()` (no `.focusable()`, para no robar el foco inicial). Así el root
participa en el key path del nodo enfocado y `handleHomeKey()` aplica `HomeFocusPolicy.next()`.
Se conserva el `onFocusChanged` que actualiza `focusedHomeId` y el mapeo Key.Direction*.

### t74-retry: seis iconos no cuadrados

`docs/devices/emulator-ott33/t74-retry/FAIL.md`: rail/actions pasan, pero main 72x64 y secondary
38x36. El Box semántico vacío de t73 seguía siendo reportado con la altura de la línea de texto.

**Fix:** `IconNode` usa `requiredSize(72/38/36 dp)` (no `size`), fondo casi transparente y un
`Canvas` que dibuja el rectángulo completo; el glifo Mdi sigue en `IconGlyph` hermano con
`clearAndSetSemantics`. El nodo semántico queda independiente del texto. Los tiles 120x148 /
88x78, offsets 24/20 y 25/2, labels y 38 tags no cambian. `HomeFocusPolicy` no cambia.

### BACK en Home

t64 observó: BACK permanece en la app y el foco vuelve a `uhd_home_live` (reset). Se adopta como
política explícita: `BackHandler` en HOME re-ancla `restoreHomeId = HomeFocusPolicy.INITIAL` y
solicita foco; nunca termina la actividad. El BACK de sección conserva la restauración por id
lógico (`closeHome`/`restoreTarget`). Documentado en `HOME-NAV-FIX.md`.

## Verificación estática/build

- `:app:testBaseDebugUnitTest` exit 0: **127 tests / 0 fallos**.
- `:app:assembleBaseRelease` exit 0.
- APK x86_64: **2.535.028 B**, SHA-256
  **0755B4DCE89E9319545277A1E724B49B1291E041C56DB9487E744A5350410E57**.
- `apksigner verify --verbose`: v1 true, v2 true, 1 signer, exit 0.
- Freeze: `app/port/tools/rea0/frozen/uhd-extreme-home-t77-0755B4DC...0E57.apk`
  + `SHA256SUMS.txt`.
- ECA34 `ECA34B2F…6895`, DC9C `DC9CDA28…DDFB1` y 5CC5 `5CC576…AB7B` intactos; no instalados.
- No player/core/APE/proveedor/studio.scillarium.

## Pendiente t78

Instalar solo con autorización DS-06 del hash `0755B4DC…0E57` en `emulator-5568`, repetir
cold launch/primer DOWN/LEFT/RIGHT/UP, seis accesos + rail 1–7, BACK Guide/Library/Home y captura
XML/PNG; ejecutar el verifier para GEOMETRY_PASS/issues=[] (iconos 72x72/38x38). **No se declara
PASS ni GEOMETRY_PASS.**
