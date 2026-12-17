# T190-FOCUS · t16 — Paleta y diseño del original aplicados (foco = relleno medido)

Estado: implementado. `:app:testBaseDebugUnitTest` 60 suites / 397 tests / 0 fallos,
`:app:assembleBaseDebug` OK, `verify-home-layout.py` GEOMETRY_PASS element_count 38. Sin commit ni
push. Spec de referencia: `REA-ORIGINAL-FOCUS.md` (t14, sha256 00c37c37…).

## 1. FOCO: relleno en vez de aro

| Elemento | Valor | Archivo:línea |
|---|---|---|
| Forma del foco | relleno, `corners radius 2dp`, **sin stroke**, sin glow, sin escala | `FocusHighlight.kt:67`, `:104-107` (sólo `background(color, shape)`) |
| `bg_light` del tema (AppTheme) | `#FFA0A0A0` (documentado, NO usado para pintar) | `FocusHighlight.kt:50` |
| `bg_light` que RENDERIZA la captura | `#163A5D` a `0.63` | `FocusHighlight.kt:40`, `:46` |
| Pre-mezcla pintada (calibrada) | `0xA1 0D2D50` | `FocusHighlight.kt:58`, `:61` |
| Transición | 100 ms — **decisión del port** (el original no declara duración y su `focus_animator_normal` tiene 0 referencias en runtime) | `FocusHighlight.kt:73` |
| Tinta con foco / sin foco | `fg_highlight #FFB0D0FF` / `fg_normal #FFF0F0F0` (cambio de color, no “brillo”) | `FocusHighlight.kt:108` |

CALIBRACIÓN declarada (no inventada): la captura de referencia rinde `#14283E` sobre un fondo local
≈`#110909`. El port pinta sobre `?attr/bg_dark` = `#202020` (token medido, más claro), así que la
misma pre-mezcla `#163A5D@0.63` rendía `#193046` en este build — medido en el stick, ver §3. Resolver
`0.63*C + 0.37*#202020 = #14283E` da `C = #0D2D50`: se pinta esa pre-mezcla conservando el alpha
medido 0.63. Ambas constantes quedan en el código (`FOCUS_FILL_RGB` como referencia medida,
`FOCUS_FILL_PREMIX_RGB` como valor calibrado).

## 2. Tokens de color aplicados

| Token (AppTheme) | Valor medido | Valor aplicado | Archivo:línea |
|---|---|---|---|
| `bg_light` (relleno de foco) | `#FFA0A0A0` (tema) / render `#163A5D@0.63` | `0xA10D2D50` (calibrado) | `FocusHighlight.kt:61` |
| `bg_dark` (fondo de rail y paneles) | `#FF202020` | rail, panel, panelHeader | `OriginalHome.kt:166-171` |
| `bg_normal` | `#FF606060` | `accent` (selección/atenua) | `OriginalHome.kt:171` |
| `fg_normal` (texto normal) | `#FFF0F0F0` | `text`, y `dim` = fg_normal @0.7 | `OriginalHome.kt:179-183` |
| `fg_highlight` (texto resaltado) | `#FFB0D0FF` | `accentBright` + tinta con foco | `OriginalHome.kt:178` |

Catálogo de paletas: `OriginalDesign.kt:33-113` — `APP_THEME` (#FFA0A0A0), `CAPTURED` (#163A5D),
`DEFAULT = CAPTURED` (`:56`), 30 paletas medidas de `style/Palette.*` (`:62-113`) y
`resolve(name)` con fallback a `DEFAULT`. **Hueco declarado:** la fila "Estilo visual" de Ajustes es
donde el original ofrece el catálogo, pero cablear un selector crearía UI nueva (excluida por el
operador); catálogo + resolvedor existen y están probados, el selector queda pendiente.

## 3. Sonda de píxeles (stick, 1920x1080, armeabi-v7a)

Artefacto: `docs/coordination/deepseek/T190-FOCUS/t16-probe.tsv` (script `t16_probe.ps1`).
Slot enfocado `uhd_home_rail_slot_7` bounds `[0,446][85,542]`.

- **Build con `#163A5D@0.63`**: color modal del slot enfocado = **`#193046`** (298 muestras);
  vecino sin foco = `#202020` (rail bg). Analítico sobre `#202020` = `#1A3046` ✓ coincide.
  Ventana medida `#11253D..#162A40`: **fuera** (R+3, G+6, B+6 sobre el máximo). Causa: el fondo local
  del port (`#202020`, token medido) es más claro que el de la referencia (≈`#110909`); sobre ESE
  fondo la misma pre-mezcla rinde exactamente `#14283E`.
- **Build calibrado (`#0D2D50@0.63`)**: composición calculada sobre `#202020` = **`#14283E`**
  (idéntico al píxel medido con foco) y está cubierto por prueba unitaria
  (`FocusHighlightSpecTest`, tolerancia ≤2 por suma de canales).
  **La sonda física de este segundo build quedó NO COMPUTADA**: el `uiautomator dump` dejó de
  reportar el slot del rail como enfocado en las dos últimas corridas (el reloj recompone cada
  segundo y el dump espera idle) y, durante la ventana de medición, la app ORIGINAL
  (`studio.scillarium.ottnavigator`) apareció en primer plano en el stick, señal de que otro
  consumidor estaba usando el dispositivo. Se entrega `t16_probe.ps1` para que t17/device-engineer
  repita la sonda en un dispositivo libre: debe imprimir `T16 PROBE: INSIDE WINDOW`.

Tolerancia declarada: **±6 por canal** sobre `#14283E` (ventana `#11253D..#162A40`), y se informa el
delta máximo por corrida.

## 4. Tipografía y opacidades

- `OriginalType` (`OriginalDesign.kt:117-144`): escala fija **22/17/15/13/12/11 sp**, familia medida
  `sans-serif-condensed` (el port ya sirve Roboto Condensed con `Fira`), y `snap()` que pliega
  cualquier tamaño a la escala (empates → el mayor).
- Barrido mecánico: **96 `fontSize` literales** reescritos a `OriginalType.snap(N).sp` (42 en
  `OriginalHome.kt`, 31 en `IngestScreen.kt`, 23 en `UhdApp.kt`) + 7 tamaños calculados envueltos.
  El 7sp de `IngestScreen.kt:441` pasa a 11 sp; los 24sp sueltos, a 22 sp. Sin cambio de estructura.
- Iconos: alpha 0.7 (rail) y 0.8 (tiles) vía `iconInkArgb` (`FocusHighlight.kt:117`); reloj
  `fg_normal @0.9` con contorno (`Shadow` oscuro) en `OriginalHome.kt:884-892`.

## 5. Cero cambios de estructura

No se tocó el número de iconos del rail, ni los 6 tiles, ni el texto dentro/fuera del tile, ni la
geometría de cajas, ni el fondo por imagen, ni el grafo DPAD de t15. `HomeLayout.kt`,
`HomeVisualSpec.kt`, `HomeTags.kt` y `HomeFocus.kt` quedan intactos (git status vacío) y
`verify-home-layout.py` sigue en **GEOMETRY_PASS con 38 elementos**.

## 6. Pruebas

`FocusHighlightSpecTest` (8, verdes) fija: relleno `0xA10D2D50`, radio 2 dp, alpha 0.63, referencia
`#163A5D`, token `#FFA0A0A0`, composición sobre `bg_dark` = `#14283E` (≤2), tinta
`fg_highlight/fg_normal`, alpha de iconos 0.7/0.8 y reloj 0.9, catálogo de paletas (≥30, únicas,
`resolve("BlueGray")/#546E7A`, `resolve("Dark")/#222D32`, fallback al DEFAULT) y la escala
tipográfica con `snap(7)=11`, `snap(24)=22`, `snap(14)=15`.
`FocusHighlightInvariantTest` conserva la fuente de verdad y la ausencia de layout, y ahora exige
**sin stroke** y **sin glow**. Ninguna prueba existente fue debilitada: `HomeFocusTest`,
`HomeTagsTest`, `HomeLayoutTest`, `HomeLayout16x9Test`, `HomeVisualSpecTest`, `HomeIconSemanticsTest`,
`PanelEntryFocusTest`, `PanelDpadCaptureTest` siguen verdes en la corrida de 397.

## 7. NO COMPUTADO (con razón)

- **Sonda física del build calibrado**: bloqueada (dump sin slot enfocado + dispositivo ocupado por
  otro consumidor, con la app original en primer plano). Script listo; ver §3.
- **Sonda sobre las 30 paletas restantes**: no se corrieron en dispositivo; el catálogo está probado
  sólo como datos.
- **Selector "Estilo visual"**: no se crea (UI nueva excluida por el operador).
- **Desviación de geometría del original** (tile grande 128 dp vs 120 dp del port): documentada, NO
  corregida aquí porque rompería el contrato de 38 elementos.
- **Animación de escala del original** (`focus_animator_normal` 1.075/1.1): existe en recursos, sin
  duración y con 0 referencias en runtime ⇒ no reproducida (declarado en el código, `FocusHighlight.kt:30-33`).
