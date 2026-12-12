# REPORT t129 — Verificación del diff visual t128 (1280×720): **PASS (evidencia)**

Fecha: 2026-12-12 (America/Bogota) · Sin UI/ADB/proveedor · solo PNG locales + Python.

## Resultado: **PASS de la evidencia**, no de fidelidad visual

El diff de t128 es reproducible: el script produce los mismos PNG (sha256 idénticos) y las mismas
métricas numéricas/estructurales (0 diferencias tras normalizar rutas absolutas). La separación
fondo/composición, los iconos y el reloj están documentados, y no se declara PASS ni copia exacta.

| criterio | resultado | evidencia |
|---|---|---|
| Métricas/regiones reproducidas desde los PNG citados | **PASS** | `repro-compare.json`: 0 diferencias; PNG diff/zoom sha256 idénticos; `independent-check.json` |
| Fondo vs composición separados; iconos/reloj documentados | **PASS** | fondo fuera de UI 805.090 px (87,4 %), gris 0,0 vs 27,0; regiones por tinta; rail 1.355→3.172 px, IoU 0,173; reloj 48×15→70×23 (×1,458/×1,533) |
| Sin PASS/copia exacta; límites claros | **PASS** | `claims.txt`: solo aparecen negaciones ("No se declara PASS ni copia exacta") y "altura de línea exacta"; §7 de t128 declara límites (un frame/720p, umbral heurístico, SSIM no fidelidad, fondo autorizado) |
| PASS/FAIL de la evidencia | **PASS** | este informe + JSON/log/hashes |

## Reproducción

- Copia aislada de los dos PNG citados y del script, con `REPO` redirigido a un árbol temporal
  (no se sobrescribieron los entregables de t128).
- `python VISUAL-DIFF-20261212.py`: exit 0.
- Salidas: `reproduced-diff.png` 3840×720, 172.613 B, sha256 `ac59466c…e39f` (idéntico a t128);
  `reproduced-zoom.png` 1858×1620, 82.992 B, sha256 `a3d20569…dc9f` (idéntico).
- `reproduced-json.json` 20.112 B: las únicas diferencias con el JSON citado son las rutas
  absolutas (inputs/artifacts) y el tamaño; tras normalizar rutas, **0 diferencias** en
  `global`, `regions`, `elements` y `background_outside_ui` (`repro-compare.json`).

## Comprobación independiente (PIL/numpy, sin usar las funciones del script)

- Global: MAE **29,44**, RMSE **37,64** (coinciden); RGB medio orig (4,2;4,2;4,6) y cand
  (26,6;33,0;34,8) — diferencia de 0,1 por redondeo.
- Fondo fuera de las 4 cajas UI: 805.090 px, **87,4 %**, gris medio **0,0 → 27,0**, MAE gris
  **27,05** (el MAE RGB canal a canal da 27,20; se explicita el método).
- Rail: umbrales 105,0/97,1; tinta 1.355→3.172; IoU **0,173**; MAE tinta **108,1**; gris tinta
  153,7→190,0. Coincide con t128.
- Reloj: bbox orig (136,11)-(183,25) = **48×15**; cand (125,9)-(194,31) = **70×23**; escala
  **×1,458 / ×1,533**. Coincide con t128.

## Fondo vs composición

t128 separa correctamente el fondo autorizado (negro puro vs wallpaper, 87,4 % del frame) de la
composición de la UI, que se compara por tinta/IoU/geometría. El fondo no se usa para declarar
fidelidad. Los iconos y el reloj están cuantificados por bbox/tinta; las brechas (§6) son
coherentes con los datos.

## Sin PASS ni copia exacta

`claims.txt` recoge las únicas coincidencias: dos negaciones explícitas (“No se declara PASS ni
copia exacta”) y “medir altura de línea exacta”. No hay afirmación de PASS visual, copia exacta ni
certificación. El MD declara límites (un frame 1280×720, umbral heurístico, SSIM de región no
fidelidad, fondo propio, hora distinta 03:16 vs 03:42).

## Evidencia

`app/port/docs/devices/emulator-ott33/t129-visual-diff/`:
`reproduced-json.json`, `reproduced-diff.png`, `reproduced-zoom.png`, `reproduction.log`,
`repro-compare.json`, `independent-check.json`, `claims.txt`, `inputs-hashes.txt`,
`deliverables-hashes.txt`, `REPORT.md`, `summary-final.json`, `EVIDENCE-SHA256.txt`.

## Límites

- Verificación de la **evidencia** de t128; no certifica fidelidad visual ni sustituye una
  comparación con más frames/estados de foco/1080p.
- Solo 1280×720 y los dos PNG citados; sin UI/ADB/proveedor.
- El JSON reproducido conserva rutas temporales; la igualdad se acredita tras normalizarlas.
