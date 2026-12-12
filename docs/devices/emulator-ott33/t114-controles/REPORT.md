# REPORT t114 — Controles (t113/APK 4373): **FAIL (1 defecto de texto)**

Fecha: 2026-12-12 (America/Bogota) · `emulator-5568` (AVD ott33, API 33, x86_64) ·
APK verificado: **4373** (2.549.721 B, SHA-256 `43736B537258C1BE9FA14AD3A26444405A2CB755F56C2FBCA33E07CB648070F9`).

## Resultado: **FAIL**

Controles abre con las subpáginas y el orden de t67, los 8 valores observados, los 17 UNKNOWN y el
encabezado DOBLE TOQUE; las filas de datos son display-only y no hay keycodes/acciones/gates
inventados. Pero **el resumen del índice no es el texto t67**: runtime
`Doble toque; deslizamiento horizontal; deslizamiento vertical` frente a t67
`Doble toque, deslizamiento horizontal, deslizamiento vertical` (comas → puntos y coma). Es el
único defecto; no se declara PASS.

| criterio | resultado | evidencia |
|---|---|---|
| Labels/orden t67 | **FAIL (parcial)** | mando y táctil exactos (`labels-order-compare.json`: remote/touch exact=true); índice: resumen con `;` en vez de `,` |
| UNKNOWN no enfocable | **PASS** | `focusability.txt`: filas de datos `focusable_ancestor=False`; solo las 2 filas índice navegan |
| 0 keycodes/acciones/valores/gates inventados | **PASS** | `no-keycodes-actions.txt`: `ControlRow` sin keycode/action; 8 observados/17 UNKNOWN/1 header; sin settingId/gateId |
| Sin settings/player/APE/studio | **PASS** | `changed-files.txt`: solo UI/ControlsCatalog/tests/docs; studio intacto |
| Tests/build y geometría Home | **PASS** | 149/0 (`ControlsCatalogTest` 4/0); assemble exit 0; Home 1280×900 y 720p `GEOMETRY_PASS/38/[]` |

## Defecto

`ControlsCatalog.pages[1].summary` (mostrado bajo `Configuración de zonas táctiles`):

- t67 `01b_controles_retry.xml`: `"Doble toque, deslizamiento horizontal, deslizamiento vertical"`.
- Runtime: `"Doble toque; deslizamiento horizontal; deslizamiento vertical"`.

Es una alteración del texto observado (puntuación). El resto del índice
(`Configurar el mando a distancia` / `🆗 ← ↑ → ↓`) y las dos subpáginas coinciden exactamente con
t67: 13 filas de mando y 13 de táctil (incl. `DOBLE TOQUE`), valores observados y notas premium.

## Verificación de fondo (PASS)

- Mando: `🆗 OK/Abrir menú`, `← Izquierda/Cambiar al canal anterior`, `→ Derecha/Cambiar al canal
  siguiente`, `↑ Arriba/Abrir lista de canales`, `↓ Abajo/Muestra el archivo → Abrir
  programación`, `🔎 Buscar/Búsqueda por voz`; 4 botones de color + VOL-/VOL+ + Retroceso
  UNKNOWN con nota premium (Retroceso sin valor observado).
- Táctil: 7 zonas, `DOBLE TOQUE`, 5 filas de doble toque; `Centro/Abrir menú` y
  `Centro/Información sobre la emisión actual`; resto UNKNOWN premium.
- `ControlRow` no tiene campo de keycode/acción; todas las filas de datos son display-only.
- Sin red/proveedor; `studio.scillarium` intacto; 0 marcadores de playback; wm restaurado
  1280×900/160.

## Reparación necesaria

Cambiar el resumen a la cadena t67 exacta (comas) y re-verificar; no requiere tocar el resto.
`t115` puede ser un cambio de una línea + rebuild/freeze + t116.

## Evidencia

`app/port/docs/devices/emulator-ott33/t114-controles/`:
`labels-order-compare.json`, `focusability.txt`, `no-keycodes-actions.txt`, `changed-files.txt`,
`controls-index.xml/png`, `controls-remote.xml/png`, `controls-touch.xml/png`, `settings.xml`,
`home-geometry-1280x900/720` + verifies, `apksigner.txt`, `authorization.txt`, `install.txt`,
`gradle.log`, `EVIDENCE-SHA256.txt`, este informe.

## Límites

- Solo `emulator-5568` (API 33 x86_64); 0 PASS de Mi TV/Fire TV/genérico.
- Comparación t67 XML/semántica; no se comparó apariencia PNG.
- Sin proveedor/streams; sin commits (AGENTS.md).
