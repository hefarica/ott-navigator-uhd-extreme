# REPORT t87 — Home 16:9: contrato medido y verificación de 2777

Fecha: 2026-12-12 (America/Bogota) · Dispositivo: `emulator-5568` (AVD ott33, API 33, x86_64) ·
APK: **2777** (2.536.801 B, SHA-256 `27778DB9EE4D844D77B9FFCF0914B0F72543E652C67E04199BAB0A390418E6DF`) ·
Referencia: Home original `studio.scillarium.ottnavigator` 1.7.6.1 a **1280×720@160** (t86).

## Resultado: **FAIL — GEOMETRY_FAIL en las cuatro superficies 16:9**

El contrato 16:9 sí queda construido y validado contra la referencia medida (reference-mode
`GEOMETRY_PASS`, 38 elementos, 0 issues). El **candidato 2777 no coincide** con esa referencia en
ninguna de las cuatro superficies 16:9: fallan **33 de 38** elementos y el verificador devuelve
**79–86 issues** (exit 1). No se declara PASS ni se extrapola la referencia 1280×900.

| superficie | wm size / density | viewport | PNG | tags | verificador | issues | veredicto |
|---|---|---|---|---|---|---|---|
| 720p | 1280×720 @160 | 1280×720 | 1280×720 | 38/38 | GEOMETRY_FAIL | 79 | **FAIL_16X9** |
| 1080p | 1920×1080 @240 | 1920×1080 | 1920×1080 | 38/38 | GEOMETRY_FAIL | 86 | **FAIL_16X9** |
| 1440p | 2560×1440 @320 | 2560×1440 | 2560×1440 | 38/38 | GEOMETRY_FAIL | 79 | **FAIL_16X9** |
| 2160p | 3840×2160 @480 | 3840×2160 | 3840×2160 | 38/38 | GEOMETRY_FAIL | 86 | **FAIL_16X9** |

Control de restauración: 1280×900@160 → `GEOMETRY_PASS`, 38 elementos, 0 issues (`RESTORED_PASS`).

## Contrato 16:9 (medido, no extrapolado)

`tools/HOME-LAYOUT-CONTRACT-16x9.json` — SHA-256 **`491f8688f971e226fa1e8c1b64262e8cfc5f16bc63f3852d656747220122ae54`**.

- `source.viewport_px=[1280,720]`; `source.xml_sha256=48F14791…B0754` y
  `source.png_sha256=E51182E1…33F06` (los de t86).
- Los 38 `bounds_px` y los invariantes se extrajeron del XML de t86 con la misma función
  `reference_nodes()` del verificador; **no se escaló nada desde 1280×900**.
- Validación reference-mode con el propio XML de t86: `GEOMETRY_PASS`, 38 elementos, 0 issues
  (`reference-verify-final.json`, exit 0). El verificador **no necesitó cambios de código**:
  ya deriva viewport, aspecto y tolerancias del contrato; la extensión es de datos medidos.
- Invariantes medidos: `rail_fraction=0.0375`, `content_center_x_px=664`,
  `main_group_center_y_px=329.5`, `secondary_group_center_y_px=593`,
  `primary_to_secondary_icon_ratio=1.894736842105263`, `clock_right_margin_px=44`.

## Hallazgos (comparación normalizada contra la referencia 16:9)

Fallos por categoría (idénticos en las 4 superficies): **rail 14, main 7, secondary 10, other 2
(clock/date) = 33/38 elementos**. Los 79/86 issues incluyen además tamaño/aristas fuera de las
tolerancias 0,01.

Desviaciones medidas a 1280×720 (px candidato vs referencia):

| elemento | candidato 2777 | referencia t86 | diferencia |
|---|---|---|---|
| `rail_slot_1` | `[0,0,48,39]` | `[5,5,43,53]` | pitch 40 px vs 50 px; alto 39 vs 48 |
| `rail_slot_2` | `[0,39,48,79]` | `[5,55,43,103]` | pitch 40 vs 50 |
| `rail_slot_7` | `[0,239,48,287]` | `[5,305,43,353]` | 66 px más arriba (Δ normalizado 0,0917) |
| `rail_icon_1` | `[10,9,39,38]` | `[6,11,42,47]` | icono 29×29 vs 36×36 |
| `rail_icon_7` | `[10,249,39,278]` | `[6,311,42,347]` | Δ normalizado 0,0958 (peor caso) |
| `main_group` | `[484,277,844,395]` | `[484,260,844,399]` | borde superior +17 px (0,0236) |
| `secondary_group` | `[532,584,796,646]` | `[532,558,796,628]` | +26 px abajo (0,0361) |
| `clock` | `[1177,26,1236,56]` | `[1173,32,1236,64]` | −6 px arriba |
| `date` | `[1094,56,1236,86]` | `[1063,64,1236,96]` | −8 px arriba y más estrecho |

Lectura: el Home candidato **escala proporcionalmente el diseño de 1280×900** (a 720p el rail
pasa a pitch 40 px y el contenido baja), mientras el original a 16:9 **mantiene el rail con pitch
fijo de 50 px** y recoloca los grupos main/secondary/clock/date con otra regla. A 1080p/1440p/2160p
se reproduce el mismo patrón normalizado (33 elementos, mismas categorías); los 86 issues de
1080p/2160p son los mismos fallos con algunas aristas más justo fuera de tolerancia por el
escalado de densidad.

## Estado del dispositivo / integridad

- APK en dispositivo al inicio y al final: `27778db9…18e6df`; no se instaló nada en t87.
- `studio.scillarium.ottnavigator`: misma ruta antes/después; **nunca lanzado** en t87.
- Sin proveedor/stream: 0 marcadores `UHDSWITCH result=requested`/`UHDSTATS` en `logcat.txt`.
- `wm size`/`wm density` restaurados: Physical 1280×900 / 160; control 1280×900 con
  `GEOMETRY_PASS`/38/[] (`restore-1280x900/`).
- Las cuatro resoluciones fueron soportadas por el AVD (incluida 3840×2160@480).

## Reparación necesaria (siguiente ronda)

El layout del Home debe reproducir la geometría medida a 16:9 (no escalar el diseño 900p):

1. Rail: pitch/iconos/anchura según referencia (slot1 `[5,5,43,53]`, pitch 50 px, icono 36×36 a
   720p; equivalentes normalizados a 1080p/1440p/2160p).
2. `main_group`, `secondary_group`, `clock` y `date` en las posiciones medidas de t86 (a 720p:
   main `[484,260,844,399]`, secondary `[532,558,796,628]`, clock `[1173,32,1236,64]`,
   date `[1063,64,1236,96]`).
3. Mantener intacto el PASS de 1280×900 (t84/t85) y los 38 tags/semántica.

Tras la reparación, re-ejecutar la matriz t87 contra `HOME-LAYOUT-CONTRACT-16x9.json` y exigir
`GEOMETRY_PASS`/issues=[] en las cuatro superficies, más el control 1280×900.

## Evidencia y hashes

Directorio: `app/port/docs/devices/emulator-ott33/t87-16x9/`:
`<superficie>/home.xml`, `home.png`, `verify.json`, `meta.json`, `wm-size.txt`, `wm-density.txt`;
`reference-verify-final.json`, `analysis.json`, `summary.json`, `logcat.txt`, `restore-1280x900/`,
`EVIDENCE-SHA256.txt`.

| fichero | sha256 |
|---|---|
| `tools/HOME-LAYOUT-CONTRACT-16x9.json` | `491F8688F971E226FA1E8C1B64262E8CFC5F16BC63F3852D656747220122AE54` |
| `reference-verify-final.json` | (ver `EVIDENCE-SHA256.txt`) |
| `h720-1280x720/home.xml` | (ver `EVIDENCE-SHA256.txt`) |
| `h720-1280x720/home.png` | (ver `EVIDENCE-SHA256.txt`) |
| `h1080-1920x1080/home.xml` | (ver `EVIDENCE-SHA256.txt`) |
| `h2160-3840x2160/home.xml` | (ver `EVIDENCE-SHA256.txt`) |
| `restore-1280x900/verify-1280x900.json` | (ver `EVIDENCE-SHA256.txt`) |

## Límites

- Solo `emulator-5568` (API 33 x86_64); no es evidencia de Mi TV, Fire TV ni genérico.
- Una sola captura de referencia (t86); la apariencia PNG no se compara, solo geometría XML.
- 2160p se capturó en el AVD; no acredita GPU/códec real.
- REA-0 sigue OPEN; este informe no certifica dispositivo ni cierra el gate.
- Sin commits (según `AGENTS.md`); contrato y evidencia quedan en el árbol para revisión.
