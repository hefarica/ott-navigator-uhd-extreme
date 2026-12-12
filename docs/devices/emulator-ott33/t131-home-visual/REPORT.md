# REPORT t131 — Home Visual tras t130 (APK 5F3C): **FAIL (geometría 1280×900)**

Fecha: 2026-12-12 (America/Bogota) · `emulator-5568` (API 33, x86_64) · APK 5F3C.
La corrección visual **mejora** glifos/reloj/tinta y el diff es reproducible, pero **no cumple**
la aceptación de geometría: el contrato 1280×900 falla 4 comprobaciones por los nuevos bounds de
reloj/fecha. No se declara PASS.

## Resultado: **FAIL**

| criterio | resultado | evidencia |
|---|---|---|
| Diff nuevo reproducible; mejora glifos/clock/tinta | **PASS (parcial)** | `new-diff.json` reproducible; rail fg 108→74, tinta 3.172→1.313, IoU 0,173→0,218; slots 2/3/7 34×30→19×17 / 34×28→21×17 / 28×28→15×16; clock-only 48×16; date-only 167×21; tinta primaria 224→146 (orig 154), secundaria 206→106 (orig 114) |
| 38 tags/bounds/HomeFocus y geometría PASS | **FAIL** | 1280×900: `GEOMETRY_FAIL`, 38 elementos, 4 issues: clock edge 3 + height; date edge 1 + edge 3. 1280×720 `GEOMETRY_PASS/38/[]`. HomeFocusTest 6/0, HomeTagsTest 4/0, HomeLayout* 9/0 |
| Tests/build; sin activos propietarios ni settings/player/APE/studio | **PASS** | 170/0 (`HomeVisualSpecTest` 4/0); assemble exit 0; solo `OriginalHome`, `HomeVisualSpec`, test, doc, SHA256SUMS; sin assets/fuentes/imágenes nuevas ni settings/player/APE/provider/studio |
| PASS/FAIL con métricas | **FAIL** | el fallo de geometría bloquea la aceptación; ver §Hallazgo |

## Hallazgo (blocker)

`t130` afirma “sin mover … las 38 tags”, pero los bounds de `uhd_home_clock` y `uhd_home_date`
cambiaron:

- clock: `[1164,32][1236,70]` → `[1186,32][1236,57]` (72×38 → 50×25)
- date: `[1049,70][1236,102]` → `[1069,57][1236,89]` (187×32 → 167×32)

`tools/verify-home-layout.py --contract HOME-LAYOUT-CONTRACT.json` (1280×900) devuelve
`GEOMETRY_FAIL` con 4 issues. Los otros 37 resource-id mantienen bounds; el set de tags es estable
(39 resource-id XML, 38 elementos de contrato) y HomeFocus/HomeTags/Layout verdes. El problema es
el contrato de geometría para clock/date, no el foco.

**Reparación requerida (t132):** preservar los bounds de contrato para clock/date (mover/ajustar
la caja del texto dentro de las posiciones contractuales) **o** versionar el contrato con
aprobación explícita y re-verificar; después repetir 1280×900 y 720. No declarar PASS hasta que
`verify-home-layout.py` dé `GEOMETRY_PASS` en ambos.

## Métricas del nuevo diff

- Global: MAE 28,24; RMSE 33,24 (antes 29,44/37,64); fondo autorizado sin cambios 87,4 %.
- Rail: fg_mae 74,31 (antes 108,1); ink 1.313 (antes 3.172; orig 1.355); IoU 0,218 (antes 0,173);
  gris tinta 144,9 (orig 153,7; antes 190,0).
- Slots 2/3/7: bbox cand 19×17 / 21×17 / 15×16 (antes 34×30 / 34×28 / 28×28); IoU
  0,141 / 0,156 / 0,103 (antes 0,037 / 0,025 / 0,061). La identidad sigue siendo **Material Icons**;
  no se copian glifos propietarios. Solo escala/tinta.
- Clock-only (y 30–56): **48×16**, gris 142,1 (orig 181,6; antes 201,3 en la región). Date-only:
  **167×21**, gris 138,3 (orig 166,0). El bbox “clock” completo del script se contamina con la
  fecha que ahora sube a y=57; por eso se reporta clock-only.
- Jerarquía: primary 146 (orig 154; antes 224), secondary 106 (orig 114; antes 206); clock/date
  quedan más oscuros que el original (#A2 nominal, medido 138–142).

## Geometría y tags

- 1280×720: `GEOMETRY_PASS`, 38 elementos, issues=[]; 16:9 contract.
- 1280×900: `GEOMETRY_FAIL`, 38 elementos, 4 issues (clock/date).
- `tags-bounds.json`: 39 resource-id en XML (38 de contrato), set sin missing/extra; solo
  clock/date cambiaron bounds. HomeFocusTest 6/0, HomeTagsTest 4/0, HomeLayoutTest 5/0,
  HomeLayout16x9Test 4/0.

## Evidencia

`app/port/docs/devices/emulator-ott33/t131-home-visual/`:
`home-1280x720.png/xml`, `home-1280x900.xml`, `new-diff.json/png/zoom`, `diff131.py/log`,
`visual-metrics-compare.json`, `tags-bounds.json`, `verify-1280x720.json`,
`verify-1280x900.json`, `geometry-900-fail.txt`, `claims.txt`, `scope.txt`, `apksigner.txt`,
`authorization.txt`, `install.txt`, `gradle.log`, `EVIDENCE-SHA256.txt`, este informe.

## Límites

- Solo `emulator-5568`; un frame 1280×720 y 900 de geometría; sin proveedor/streams.
- No PASS visual: glifos 2/3/7 siguen siendo Material Icons; reloj/fecha no son copia exacta.
- Sin commits; t130 sigue sin publicar.
