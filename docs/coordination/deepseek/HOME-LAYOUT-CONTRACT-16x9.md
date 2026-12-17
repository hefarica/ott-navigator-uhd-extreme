# Home 16:9 — contrato de layout derivado de la referencia original (t150)

Fecha: 2026-12-12 · tarea **t150** · derivación **solo** de la referencia original 1280×720
(`docs/devices/emulator-ott33/t86-home-16x9/`). El candidato (t89/6843) **no se abrió** en ningún
momento. Sin UI, APK, ADB ni proveedor. No se declara PASS: el contrato es la vara de medida para
t151.

| Entregable | Bytes | SHA-256 |
|---|---:|---|
| [`HOME-LAYOUT-CONTRACT-16x9.json`](HOME-LAYOUT-CONTRACT-16x9.json) | 38.305 | `b45ed40e421a71bcc39ec620fd3bfc2d3e1863368cbe99b7d58d49acbdb3b6d8` |
| [`HOME-LAYOUT-CONTRACT-16x9.derive.py`](HOME-LAYOUT-CONTRACT-16x9.derive.py) | — | (script de derivación) |
| [`HOME-LAYOUT-CONTRACT-16x9.validate.py`](HOME-LAYOUT-CONTRACT-16x9.validate.py) | — | (script de validación) |

## 1. Fuente y hashes

| Artefacto | SHA-256 |
|---|---|
| `home-1280x720.xml` | `48f147913b3718cd72d02f91a3317b112c187f0b6187287e5739c367590b0754` |
| `home-1280x720.png` | `e51182e18bdc21eb6d49f4b7df35a5f07d33a0e80f424a0056f8e14417033f06` |
| `manifest.json` | `de4fa3adb3bb58474d1b2e58292bd7a3027dbb6006dce44cccb326a82e09eee6` |
| APK de referencia (ficha t86) | `407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570` |

Sesión: `emulator-5568`, app `studio.scillarium.ottnavigator` 1.7.6.1 (26110708), viewport
1280×720, densidad 160, capturado 2026-12-12T03:16:24-05:00, pairing XML→PNG no atómico.

## 2. Metodología

1. Parseo del XML con `ElementTree`; se indexa cada nodo por `resource-id` y por su cadena de
   índices (`node_path`).
2. Mapeo **un elemento del contrato ↔ un nodo XML** (tabla §4). Nada se interpola ni se estima:
   los bounds son los enteros que reporta uiautomator.
3. Normalización: `x/1280`, `y/720`; centro = punto medio del rectángulo; tamaño = diferencia de
   bordes. Todo redondeado a 6 decimales.
4. Escalado a 1920×1080, 2560×1440 y 3840×2160 con
   `px = round(normalized × eje)`, redondeo al entero más cercano (empates hacia arriba).
5. Los 38 tags son los de `HomeTags` (wallpaper, rail, 7 slots, 7 iconos, main group, secondary
   group, 6 acciones, 6 iconos de acción, 6 etiquetas, clock, date).

## 3. Los 38 elementos

| id | rol | bounds px (t86) | bounds normalizados | centro normalizado |
|---|---|---|---|---|
| wallpaper | background | [0, 0, 1280, 720] | [0, 0, 1, 1] | [0.5, 0.5] |
| rail | container | [0, 0, 48, 720] | [0, 0, 0.0375, 1] | [0.01875, 0.5] |
| rail_slot_1..7 | interactive | [5, 5+50k, 43, 53+50k] | [0.003906, y, 0.033594, y+0.066667] | [0.01875, 0.040278+0.069444k] |
| rail_icon_1..7 | icon | [6, 11+50k, 42, 47+50k] | [0.004687, y, 0.032813, y+0.05] | [0.01875, 0.040278+0.069444k] |
| main_group | container | [484, 260, 844, 399] | [0.378125, 0.361111, 0.659375, 0.554167] | [0.51875, 0.457639] |
| secondary_group | container | [532, 558, 796, 628] | [0.415625, 0.775, 0.621875, 0.872222] | [0.51875, 0.823611] |
| live | interactive | [484, 260, 604, 399] | [0.378125, 0.361111, 0.471875, 0.554167] | [0.425, 0.457639] |
| live_icon | icon | [508, 280, 580, 352] | [0.396875, 0.388889, 0.453125, 0.488889] | [0.425, 0.438889] |
| live_label | label | [488, 344, 600, 387] | [0.38125, 0.477778, 0.46875, 0.5375] | [0.425, 0.507639] |
| guide | interactive | [604, 260, 724, 399] | [0.471875, 0.361111, 0.565625, 0.554167] | [0.51875, 0.457639] |
| guide_icon | icon | [628, 280, 700, 352] | [0.490625, 0.388889, 0.546875, 0.488889] | [0.51875, 0.438889] |
| guide_label | label | [608, 344, 720, 387] | [0.475, 0.477778, 0.5625, 0.5375] | [0.51875, 0.507639] |
| library | interactive | [724, 260, 844, 399] | [0.565625, 0.361111, 0.659375, 0.554167] | [0.6125, 0.457639] |
| library_icon | icon | [748, 280, 820, 352] | [0.584375, 0.388889, 0.640625, 0.488889] | [0.6125, 0.438889] |
| library_label | label | [728, 344, 840, 387] | [0.56875, 0.477778, 0.65625, 0.5375] | [0.6125, 0.507639] |
| search | interactive | [532, 558, 620, 628] | [0.415625, 0.775, 0.484375, 0.872222] | [0.45, 0.823611] |
| search_icon | icon | [557, 560, 595, 598] | [0.435156, 0.777778, 0.464844, 0.830556] | [0.45, 0.804167] |
| search_label | label | [534, 596, 618, 626] | [0.417187, 0.827778, 0.482812, 0.869444] | [0.45, 0.848611] |
| radio | interactive | [620, 558, 708, 628] | [0.484375, 0.775, 0.553125, 0.872222] | [0.51875, 0.823611] |
| radio_icon | icon | [645, 560, 683, 598] | [0.503906, 0.777778, 0.533594, 0.830556] | [0.51875, 0.804167] |
| radio_label | label | [622, 596, 706, 626] | [0.485938, 0.827778, 0.551562, 0.869444] | [0.51875, 0.848611] |
| settings | interactive | [708, 558, 796, 628] | [0.553125, 0.775, 0.621875, 0.872222] | [0.5875, 0.823611] |
| settings_icon | icon | [733, 560, 771, 598] | [0.572656, 0.777778, 0.602344, 0.830556] | [0.5875, 0.804167] |
| settings_label | label | [710, 596, 794, 626] | [0.554688, 0.827778, 0.620313, 0.869444] | [0.5875, 0.848611] |
| clock | text | [1173, 32, 1236, 64] | [0.916406, 0.044444, 0.965625, 0.088889] | [0.941016, 0.066667] |
| date | text | [1063, 64, 1236, 96] | [0.830469, 0.088889, 0.965625, 0.133333] | [0.898047, 0.111111] |

(En el JSON cada elemento lleva además `scaled_bounds` para 1920×1080, 2560×1440 y 3840×2160,
`node_path`, `source_node`, `observed_text` y `state`.)

## 4. Invariantes derivadas

| Invariante | Valor |
|---|---|
| ancho del rail | 48 px = **0,0375** del ancho |
| paso vertical de slots del rail | 50 px; slot 48×48; icono 36×36 |
| centro x del contenido | **664** px (48..1280) |
| centro del grupo principal | **(664, 329.5)** |
| centro del grupo secundario | **(664, 593)** |
| paso horizontal de tiles principales | **120** px (3×120 = 360) |
| paso horizontal de tiles secundarios | **88** px (3×88 = 264) |
| icono principal / secundario | **72×72** / **38×38**; ratio **1,894737** |
| etiqueta principal / secundaria | **112×43** / **84×30** |
| margen derecho del reloj | **44** px |
| slots del rail / etiquetas | 7 / 3+3 |

## 5. Tolerancias (ingeniería, no constantes de fábrica)

| Regla | Valor | Equivalente a 720p / 1080p / 1440p / 2160p |
|---|---|---|
| borde normalizado | 0,01 | 12,8 / 19,2 / 25,6 / 38,4 px (x) |
| centro normalizado | 0,005 | 6,4 / 9,6 / 12,8 / 19,2 px (x) |
| tamaño normalizado | 0,01 | 12,8 / 19,2 / 25,6 / 38,4 px (x) |
| misma relación de aspecto | 0,005 relativo | — |
| icono cuadrado | 0,02 relativo | — |
| ratio icono principal/secundario | 0,05 relativo | — |
| texto dinámico (reloj/fecha) | solo borde derecho y vertical | — |

Son tolerancias **elegidas para absorber el redondeo entero del XML y el escalado por densidad**;
no son constantes medidas en fábrica. Relación de aspecto distinta → `BLOCKED_NEEDS_NEW_REFERENCE`.

## 6. UNKNOWN

**0 elementos UNKNOWN.** El XML de t86 expone los 38 tags con bounds; por eso
`derivation.unknown_elements = []` y ningún elemento se rellena a mano. Si en el futuro un tag del
contrato no aparece en una referencia, debe añadirse ahí como UNKNOWN sin geometría.

## 7. Validación ejecutada

- **38/38 tags** del contrato coinciden exactamente con `HomeTags` (sin duplicados, sin faltantes).
- Los 38 `bounds_px` existen **verbatim** en los 52 bounds únicos del XML de t86.
- `bounds_normalized` y `scaled_bounds` recalculados desde px: coinciden en los 3 targets.
- Comparación informativa con el contrato preexistente `tools/HOME-LAYOUT-CONTRACT-16x9.json`
  (sha256 `491f8688…`): **38/38 ids con geometría idéntica, 0 diferencias**. No se usó como entrada
  (la derivación leyó solo t86); se cita como confirmación independiente.

## 8. Límites

- Una sola sesión de referencia (1280×720, densidad 160); no hay medidas en otros viewports.
- Los bounds son enteros a densidad 160: el sub-píxel no es observable.
- Reloj y fecha son dinámicos: solo su geometría es contractual, no su contenido.
- Colores, anillos de foco, glifos de iconos y tipografías quedan fuera de este contrato geométrico.
- El fondo de la referencia es negro; el contrato no prescribe el wallpaper.
- El pairing XML→PNG no es atómico; aquí solo se usa el XML para geometría y el PNG para identidad.
- Sin UI/APK/ADB/proveedor; sin cambios de código; `STATE` (hash `135aee1e…`) intacto.

## 9. Uso por t151

Para cada resolución 1080/1440/2160: localizar el tag (`candidate_test_tag`), comparar sus bounds
contra `elements[].scaled_bounds[<res>]` (o `bounds_normalized × eje`) con las tolerancias de §5;
para `clock`/`date` comparar solo borde derecho y vertical; cualquier tag ausente o fuera de
tolerancia es una brecha, no un PASS automático.
