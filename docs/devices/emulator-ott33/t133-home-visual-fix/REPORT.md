# REPORT t133 — Home Visual fix (t132/APK 6843): **PASS (geometría/evidencia)**

Fecha: 2026-12-12 (America/Bogota) · `emulator-5568` (API 33, x86_64) · APK 6843.
La reparación de t132 restaura los bounds contractuales de clock/date y mantiene las mejoras
visuales. **PASS** de geometría/evidencia; **no** se declara PASS de fidelidad visual: los glifos
2/3/7 siguen siendo Material Icons.

## Resultado: **PASS**

| criterio | resultado | evidencia |
|---|---|---|
| Diff nuevo reproducible; mejora glifos/clock/tinta | **PASS** | `new-diff.json/png` reproducidos; rail fg 108,1→74,3, tinta 3.172→1.313, IoU 0,173→0,218; clock-only 48×16; date-only 167×21; primary/secondary 224/206→146/106 (orig 154/114) |
| 38 tags/bounds/HomeFocus y geometría PASS | **PASS** | 1280×900 `GEOMETRY_PASS/38/[]`, clock `[1164,32][1236,70]`, date `[1049,70][1236,102]`; 1280×720 `GEOMETRY_PASS/38/[]`, clock `[1186,32][1236,57]`, date `[1069,57][1236,89]`; set de tags estable; HomeFocusTest 6/0, HomeTagsTest 4/0, HomeLayout* 9/0 |
| Tests/build; sin activos propietarios ni settings/player/APE/studio | **PASS** | 172/0 (`HomeVisualSpecTest` 6/0); assemble exit 0; solo HomeLayout/OriginalHome/HomeVisualSpec/test/docs/SHA256SUMS; sin assets/fuentes/imágenes ni settings/player/APE/provider/studio |
| PASS/FAIL con métricas | **PASS** | reproducción y mejoras cuantificadas; límites de identidad de glifos documentados |

## Geometría exacta

- 1280×900: clock **72×38** `[1164,32][1236,70]`; date **187×32** `[1049,70][1236,102]`.
  `verify-home-layout.py` → `GEOMETRY_PASS`, 38 elementos, issues=[] (date bottom 102 vs contract
  JSON 108 cae dentro de la tolerancia 0,01 normalizada).
- 1280×720: clock **50×25** `[1186,32][1236,57]`; date **167×32** `[1069,57][1236,89]`;
  `GEOMETRY_PASS/38/[]`.
- `tags-bounds-720.json`: sin cambios respecto a la base 720 (39 resource-id XML, 38 de contrato).
  `tags-bounds-900.json`: solo `uhd_home_clock`/`uhd_home_date` cambian, precisamente a los bounds
  contractuales; el resto estable.
- HomeFocusTest 6/0; HomeTagsTest 4/0; HomeIconSemanticsTest 5/0; HomeLayoutTest 5/0;
  HomeLayout16x9Test 4/0.

## Diff visual (vs original t86)

- Reproducido con el script de t128 y la captura 6843: `new-diff.json`, `new-diff.png`,
  `new-diff-zoom.png`; `diff133.log` exit 0.
- Rail: fg_mae **74,31** (antes 108,1); tinta **1.313** (antes 3.172; orig 1.355);
  IoU **0,218** (antes 0,173); gris tinta 144,9 (orig 153,7; antes 190,0).
- Slots 2/3/7: bbox 19×17 / 21×17 / 15×16 (antes 34×30 / 34×28 / 28×28); IoU 0,141 / 0,156 /
  0,103 (antes 0,037 / 0,025 / 0,061).
- Clock-only (y 30–56): **48×16**, gris 142,8 (orig 181,6; antes 201,3). Date-only: **167×21**,
  gris 138,3 (orig 166,0). El bbox “clock” completo del script (153×30) está contaminado por la
  fecha que ocupa y=57..; por eso se reporta clock-only.
- Primary 146 (orig 154; antes 224); secondary 106 (orig 114; antes 206); jerarquía mejorada.
- **No PASS visual**: los glifos 2/3/7 siguen siendo Material Icons, no se copian glifos
  propietarios; solo se corrigieron escala/tinta.

## Evidencia

`app/port/docs/devices/emulator-ott33/t133-home-visual-fix/`:
`home-1280x720.png/xml`, `home-1280x900.png/xml`, `new-diff.json/png/zoom`, `diff133.py/log`,
`visual-metrics-compare.json`, `tags-bounds-720.json`, `tags-bounds-900.json`,
`verify-1280x720.json`, `verify-1280x900.json`, `claims.txt`, `scope.txt`, `gradle.log`,
`apksigner.txt`, `authorization.txt`, `install.txt`, `EVIDENCE-SHA256.txt`, este informe.

## Límites

- Solo `emulator-5568`; un frame 720p + geometría 900; sin proveedor/streams.
- No certifica fidelidad visual ni identidad de glifo 2/3/7; son Material Icons.
- Sin commits; t130/t132 siguen sin publicar.
