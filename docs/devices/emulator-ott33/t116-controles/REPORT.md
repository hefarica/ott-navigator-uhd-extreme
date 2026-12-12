# REPORT t116 — Controles (t115/APK ADCD): **PASS**

Fecha: 2026-12-12 (America/Bogota) · `emulator-5568` (AVD ott33, API 33, x86_64) ·
APK verificado: **ADCD** (2.549.723 B, SHA-256 `ADCDA362C320C2A3853E149FE9CBC1F075B0CA99C26E08CD10CBD1EB223D50F8`).

## Resultado: **PASS**

El resumen táctil ya coincide literalmente con t67 con comas; mando y táctil siguen exactos, las
filas de datos son display-only y no hay keycodes/acciones/valores/gates inventados. Home
1280×900/720p sin regresión.

| criterio | resultado | evidencia |
|---|---|---|
| Labels/orden t67; UNKNOWN no enfocable | **PASS** | `labels-order-compare.json` (summary_present=true, remote_exact=true, touch_exact=true); `focusability.txt` (solo las 2 filas índice con ancestro focusable) |
| 0 controles/valores/gates inventados; sin settings/player/APE/studio | **PASS** | `no-keycodes-actions.txt`: `ControlRow` sin keycode/action; 8 observados/17 UNKNOWN/1 header; sin settingId/gateId; `changed-files.txt` solo UI/catálogo/tests/docs; studio intacto |
| Tests/build y geometría Home | **PASS** | 149/0 (`ControlsCatalogTest` 4/0); assemble exit 0; Home 1280×900 y 720p `GEOMETRY_PASS/38/[]` |
| PASS/FAIL con evidencia | **PASS** | XML/PNG/JSON + `REPORT.md` + `summary-final.json` + `EVIDENCE-SHA256.txt` (24 ficheros) |

## Detalle

- Índice: `Configurar el mando a distancia` / `🆗 ← ↑ → ↓` y `Configuración de zonas táctiles` /
  `Doble toque, deslizamiento horizontal, deslizamiento vertical` (literal t67 con comas). Solo
  estas 2 filas son focusables/navegan.
- Mando (13 filas): `🆗 OK/Abrir menú`, `←/canal anterior`, `→/canal siguiente`, `↑/lista de
  canales`, `↓/archivo→programación`, 4 botones de color + VOL-/VOL+ + Retroceso UNKNOWN con nota
  premium, `🔎 Buscar/Búsqueda por voz`.
- Táctil (13 filas): 7 zonas + `DOBLE TOQUE` + 5 filas de doble toque; `Centro/Abrir menú`,
  `Centro/Información sobre la emisión actual`.
- 8 valores observados, 17 UNKNOWN, 1 encabezado; filas de datos sin ancestro
  clickable/focusable; `ControlRow` no tiene campo de keycode/acción.

## Integridad / dispositivo

- Host sha256 = device sha256 = `adcda362…50f8`; `apksigner` exit 0 (Verifies, v1/v2, 1 firmante,
  cert `e1885ea2…c9d4029`); `install -r -g` exit 0.
- `DS-06-LEAD-AUTHORIZATION-ADCD.md` nombra el hash y `emulator-5568`.
- `studio.scillarium.ottnavigator`: misma ruta antes/después, nunca lanzado.
- Sin proveedor/streams; 0 marcadores `UHDSWITCH result=requested`/`UHDSTATS`.
- `wm size/density` restaurados a Physical 1280×900/160; Home 1280×900 y 1280×720@160 →
  `GEOMETRY_PASS/38/[]`.

## Evidencia

`app/port/docs/devices/emulator-ott33/t116-controles/`:
`labels-order-compare.json`, `focusability.txt`, `no-keycodes-actions.txt`, `changed-files.txt`,
`controls-index.xml/png`, `controls-remote.xml/png`, `controls-touch.xml/png`, `settings.xml`,
`home-geometry-1280x900/720` + verifies, `apksigner.txt`, `authorization.txt`, `install.txt`,
`gradle.log`, `EVIDENCE-SHA256.txt`, este informe.

## Límites

- Solo `emulator-5568` (API 33 x86_64); 0 PASS de Mi TV/Fire TV/genérico.
- Comparación t67 XML/semántica; apariencia PNG no comparada.
- Sin proveedor/streams; sin commits (AGENTS.md).
