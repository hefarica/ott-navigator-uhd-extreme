# REA-0 — Diff visual original vs Home candidato (1280×720)

Fecha: 2026-12-12 · tarea **t128** · solo análisis local con **PIL 13.0 + numpy 2.5.4**:
sin UI, ADB, proveedor ni cambios de código. **No se declara PASS ni copia exacta.**

| Entrada | Ruta | Bytes | SHA-256 |
|---|---|---:|---|
| Original 1.7.6.1 Home | `docs/devices/emulator-ott33/t86-home-16x9/home-1280x720.png` | 32.424 | `e51182e18bdc21eb6d49f4b7df35a5f07d33a0e80f424a0056f8e14417033f06` |
| Candidato Home (h720) | `docs/devices/emulator-ott33/t89-16x9/h720-1280x720/home.png` | 63.108 | `6da7f4af123994f10dfd24938e55f87cce9b10ac61cd7a81c90e20f973a4616a` |

Entregables: este MD, [`VISUAL-DIFF-20261212.json`](VISUAL-DIFF-20261212.json),
[`VISUAL-DIFF-20261212.png`](VISUAL-DIFF-20261212.png) (original | candidato | \|diff\|×6),
[`VISUAL-DIFF-20261212-zoom.png`](VISUAL-DIFF-20261212-zoom.png) (recortes ×2) y
[`VISUAL-DIFF-20261212.py`](VISUAL-DIFF-20261212.py) (script reproducible).

## 1. Método

- Regiones fijas sobre 1280×720 (coordenadas completas, no de la previsualización):
  `rail` (0,0,48,720), `clock_date` (1000,25,1255,100), `main_tiles` (490,275,840,395),
  `secondary` (545,550,790,635) y tres muestras de fondo sin UI (`bg_left_sample`,
  `bg_top_sample`, `bg_bottom_right_sample`).
- **Tinta (ink)** por umbral adaptativo `max(60, mediana_región + 45)` sobre luminancia:
  separa iconos/texto del fondo. Sobre la tinta se calculan IoU, bbox, relleno, gris medio,
  filas/columnas de tinta y centroide.
- Métricas de región: MAE, RMSE, **SSIM** (ventanas 8×8, gris), correlación de histogramas (64 bins),
  RGB medio de la región y de la tinta.
- **Fondo vs composición**: se excluyen las cuatro cajas de UI (87,4 % del frame) para medir el fondo;
  la composición se compara por tinta, no por píxel, porque el fondo cambia.
- Diff PNG: \|gris_original − gris_candidato\| ×6 con las cajas dibujadas.

## 2. Global (dominado por el fondo)

| Métrica | Valor |
|---|---:|
| MAE global RGB | **29,44** |
| RMSE global RGB | 37,64 |
| SSIM gris global | **0,041** |
| Correlación de histogramas | −0,048 |
| RGB medio original | (4,2, 4,2, 4,6) — negro |
| RGB medio candidato | (26,6, 32,9, 34,9) — wallpaper azul |

El SSIM global no es interpretable como fidelidad: el candidato sustituye el negro por un
**fondo propio/autorizado** (wallpaper de montañas). Por eso el análisis de composición va por tinta.

## 3. Fondo (recurso propio) vs composición

| Zona | Píxeles | % frame | MAE | Gris medio orig | Gris medio cand |
|---|---:|---:|---:|---:|---:|
| Fondo fuera de cajas UI | 805.090 | **87,4 %** | 27,05 | **0,0** (negro puro) | 27,0 (wallpaper) |

- El fondo del original es **negro puro** (gris 0,0); el del candidato es el wallpaper autorizado
  (gris medio 27, p99 57,8; el sol/luna queda por debajo del umbral de tinta de las cajas UI).
- **Diferencia esperada y autorizada**, no brecha de composición. Efecto colateral: el contraste
  texto/fondo es distinto (blanco sobre negro vs blanco sobre azul).

## 4. Regiones de UI

| Región | MAE | MAE solo tinta | SSIM | IoU tinta | Tinta orig/cand | Gris tinta orig/cand | Δ centroide |
|---|---:|---:|---:|---:|---:|---:|---|
| rail | 20,87 | **108,1** | 0,730 | 0,173 | 1.355 / 3.172 (×2,34) | 153 / 192 | (+0,0, +0,1) |
| clock_date | 44,12 | **143,9** | 0,016 | 0,239 | 1.842 / 2.039 (×1,11) | 170 / 202 | (+7,3, −3,5) |
| main_tiles | 67,44 | **150,5** | 0,028 | 0,272 | 7.079 / 8.618 (×1,22) | 154 / 226 | (−1,0, +0,3) |
| secondary | 39,98 | **143,3** | 0,043 | 0,323 | 1.851 / 2.742 (×1,48) | **114** / 207 | (+1,1, −3,2) |

Lectura: la alineación horizontal es buena (rail Δ≈0; main Δx=−1; secondary Δx=+1), pero la
**tinta del candidato es entre 1,25× y 1,5× más brillante** y la `secondary` del original está
atenuada (gris 114 vs 207) — el candidato no reproduce esa jerarquía de atenuación.

## 5. Elementos: iconos y tipografía

| Elemento | BBox orig | BBox cand | Escala | Filas orig/cand | Gris orig/cand | IoU |
|---|---|---|---|---:|---:|---:|
| rail icono 1 (buscar) | 17×17 | 27×27 | ×1,59 | 1 / 1 | 147 / 184 | 0,148 |
| rail icono 2 | 20×18 | 34×30 | ×1,70 | 1 / 1 | 155 / 186 | **0,037** |
| rail icono 3 | 22×18 | 34×28 | ×1,55 | 1 / 1 | 158 / 176 | **0,025** |
| rail icono 4 | 21×21 | 30×30 | ×1,43 | 1 / 1 | 155 / 201 | 0,266 |
| rail icono 5 | 20×21 | 30×32 | ×1,50 | 1 / 1 | 156 / 199 | 0,258 |
| rail icono 6 (ajustes) | 20×20 | 30×30 | ×1,50 | 1 / 1 | 150 / 196 | 0,345 |
| rail icono 7 (power) | 16×17 | 28×28 | ×1,65 | 1 / 1 | 148 / 181 | **0,061** |
| main tile 1 (Emisión) | 70×90 | 87×98 | ×1,24/1,09 | 3 / 3 | 158 / 221 | 0,149 |
| main tile 2 (Guía) | 69×80 | 87×74 | ×1,26/0,93 | 2 / 2 | 149 / 226 | 0,206 |
| main tile 3 (Biblioteca) | 74×93 | 89×98 | ×1,20/1,05 | 3 / 3 | 153 / 226 | 0,413 |
| secondary Buscar | 34×48 | 40×46 | ×1,18 | 2 / 2 | 110 / 196 | 0,208 |
| secondary Radio | 60×56 | 71×65 | ×1,18/1,16 | 4 / 3 | 113 / 205 | 0,346 |
| secondary Ajustes | 36×52 | 46×50 | ×1,28 | 2 / 2 | 116 / 212 | 0,365 |
| reloj | 48×15 | 70×23 | **×1,46/×1,53** | 1 / 1 | 182 / 214 | 0,204 |
| fecha | 160×23 | 186×20 | ×1,16/0,87 | 1 / 1 | 166 / 193 | 0,256 |

### Iconos

- **Escala**: los iconos del rail son ~1,5× más grandes en el candidato; el reloj ~1,5×.
- **Estilo**: el original usa glifos de contorno más pequeños y grises (≈#9A); el candidato usa
  glifos rellenos/blancos (≈#C8–#E2). El relleno (`fill_ratio`) es similar (0,3–0,6), así que la
  diferencia es de **diseño de glifo y tamaño**, no solo de trazo.
- **Coincidencia baja** en los slots 2 (IoU 0,037), 3 (0,025) y 7 (0,061): no son el mismo icono;
  en el resto (4–6) el glifo se reconoce pero el tamaño/brillo difieren.
- Los tiles principales: el original dibuja TV/EPG/carrete de contorno; el candidato dibuja
  TV con play, monitor y “play-in-square”. El tile 3 es el más parecido (IoU 0,413).

### Tipografía

- Etiquetas: mismas líneas en la mayoría (3/3, 2/2, 3/3); “Emisoras de radio” pasa de 4 a 3 bandas
  de tinta (posible diferencia de salto/altura de línea, no concluyente).
- Reloj: **+46 % de ancho y +53 % de alto** (48×15 → 70×23); fecha +16 % de ancho y −13 % de alto.
  El candidato usa un reloj claramente mayor y más grueso.
- El texto del candidato es más brillante (gris 176–226 vs 147–182), sin cambio de matiz
  (RGB casi neutro en ambos).

### Color

- Original: negro puro de fondo + tinta gris neutra (#8A–#A2 en main/rail; #72 en secondary).
- Candidato: wallpaper azul (26,6/32,9/34,9) + tinta casi blanca (#B0–#E2).
- No hay desviación de matiz en la tinta; la brecha es de **luminancia y jerarquía**, no de tono.

## 6. Brechas para fidelidad visual

1. **Escala de iconos**: rail ×1,5; reloj ×1,5; tiles ×1,2. Falta fijar el tamaño de glifo por slot.
2. **Set de glifos del rail**: slots 2, 3 y 7 no coinciden (IoU 0,025–0,061).
3. **Peso/brillo de tinta**: candidato 1,25–1,5× más brillante; el original usa grises.
4. **Jerarquía atenuada** de la fila secundaria (orig 110–116 vs cand 196–212).
5. **Reloj/fecha**: tamaño y posición (Δ +7,3/−3,5 px en el bloque); el reloj debe reducirse ~35 %.
6. **Tipografía de etiquetas**: tamaño/peso ligeramente mayores; medir altura de línea exacta.
7. **Fondo**: el negro del original se sustituye por wallpaper autorizado — decisión de producto,
   no defecto; cambia el contraste y debe evaluarse con texto encima.
8. La hora difiere (03:16 vs 03:42): parte del diff del reloj es contenido, no estilo.

## 7. Límites

- Un solo frame y un solo tamaño (1280×720); no cubre 1080p/4K ni estados de foco.
- El umbral de tinta es heurístico (mediana + 45); las cifras de filas/columnas dependen de él.
- SSIM sobre regiones con fondo distinto no mide fidelidad de composición; se aporta solo como
  referencia y el análisis principal es tinta/IoU/geometría.
- El fondo es un recurso propio/autorizado: se separa del juicio de composición.
- **No se declara PASS, copia exacta ni certificación visual.** Sin UI/ADB/proveedor; sin cambios
  de código; `STATE` (hash `135aee1e…`) intacto.

## 8. Reproducción

```bash
python VISUAL-DIFF-20261212.py
# lee los dos PNG, escribe VISUAL-DIFF-20261212.json y los dos PNG de diff
```
