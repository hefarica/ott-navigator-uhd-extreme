# T190-FOCUS · t27 — Corrección de color: tinta del enfocado y relleno uniforme

Estado: implementado. `:app:testBaseDebugUnitTest` 60 suites / 397 tests / 0 fallos,
`:app:assembleBaseDebug` OK, `verify-home-layout.py` GEOMETRY_PASS element_count 38 issues [].
Sin commit ni push. Se parte de la arquitectura de t16 (no se rehace nada).

## 1. Tabla token -> medido -> aplicado -> archivo:línea

| Token | Medido en el original | Aplicado ahora | Archivo:línea |
|---|---|---|---|
| Tinta del título enfocado | `launcher_item.xml` `textColor=?0x7f040229` = `attr/fg_normal` = `#FFF0F0F0` | `#FFF0F0F0` (sin cambio de color al enfocar) | `FocusHighlight.kt:122` (`inkArgb`), `:132` (`iconInkArgb`) |
| Tinta del título sin foco | `fg_normal` | `#FFF0F0F0` | `FocusHighlight.kt:122` |
| Relleno de foco (render) | `#14283E` (ventana `#11253D..#162A40`) | `#14283E` **opaco** | `FocusHighlight.kt:52`, `:71` |
| `bg_light` crudo del tema | `#FFA0A0A0` (AppTheme) | documentado, no pintado | `FocusHighlight.kt:64` |
| `bg_light` que rinde la captura | `#163A5D` a 0.63 | referencia + premezcla documentada | `FocusHighlight.kt:40`, `:46`, `:62` |
| Radio de esquina | `bg_rounded_light` 2 dp | 2 dp | `FocusHighlight.kt:67` |
| `fg_highlight` | `#FFB0D0FF` | sólo realce/subtítulo (identidad de panel, `danger`) | `OriginalHome.kt:181`, `:188` |

## 2. Defecto 1 — la tinta del enfocado pasa a `fg_normal`

`inkArgb(active)` devuelve **siempre** `fg_normal` (`FocusHighlight.kt:122`): el original no recolorea
el título al enfocar, la señal es el relleno. `iconInkArgb` (:132) hace lo mismo para el glifo: opaco
`fg_normal` con foco, `fg_normal` al alpha medido (0.7/0.8) sin foco. En `OriginalHome.kt` se
sustituyeron las ramas que pintaban `fg_highlight` al enfocar: glifo del rail (blanco al enfocar),
filas de panel (`PanelRow`, `SettingsRowView`, `PanelTabRow`, `InfoPanel`) e `IconText`. `fg_highlight`
queda reservado a realce/identidad (`accentBright`) y a `danger`.

Prueba: `FocusHighlightSpecTest."focused ink stays fg_normal like the original"` — `inkArgb(true)`,
`inkArgb(false)` e `iconInkArgb(true, ·)` = `#FFF0F0F0`; el idle a 0.7 sigue con alpha `0xB3`.

## 3. Defecto 2 — relleno opaco, uniforme entre grupos

Fórmula aplicada (elegida por el capitán, la que garantiza uniformidad):

```
fill = FOCUS_RENDERED_RGB = #14283E con alpha 0xFF
composite(fill, base) = fill   para CUALQUIER base
```

`FOCUS_FILL_ARGB = 0xFF14283E` (`FocusHighlight.kt:71`). La premezcla translúcida de t16
(`0xA10D2D50`, `:62`) queda documentada como la fórmula que producía `#14283E` sobre `#202020`, y se
explica por qué se abandona: con alpha, el color dependía de la base y el grupo secundario —que
compone sobre una base más oscura— rendía `#0E233A` (medido por t26), fuera de la ventana.

Prueba de uniformidad (matemática, sin dispositivo):
`FocusHighlightSpecTest."the opaque fill renders the measured pixel on every surface"` recorre
cuatro bases distintas (`#202020` bg_dark, `#10161B` wallpaper, `#606060` bg_normal, `#110909` base de
la referencia), calcula el compuesto y exige **delta 0** contra `#14283E` y que esté dentro de
`#11253D..#162A40` en los cuatro casos. Siendo el alpha 0xFF, el resultado es independiente de la base
por construcción, no por calibración.

## 4. Cero aros y exclusividad

`focusHighlight` sigue pintando **sólo** `background(color, shape)`: `FocusHighlightInvariantTest`
exige la ausencia de `.border(` y de `drawBehind` en la primitiva. La exclusividad (un solo elemento
con relleno) es estructural: el relleno depende del `focused` del propio nodo y Compose mantiene un
único nodo enfocado; `FocusHighlightInvariantTest."each surface owns exactly one highlight carrier"`
lo fija.

## 5. Sonda por grupo

Script listo: `docs/coordination/deepseek/T190-FOCUS/t27_probe.ps1` (instala, enfoca un tile
primario, muestrea el color modal dentro de sus bounds, baja al grupo secundario y repite; falla si
algún grupo sale de ventana o si primario y secundario no coinciden exactamente).
**NO COMPUTADA en este turno**: el Xiaomi TV Stick quedó `offline` en `adb` (`adb devices` →
`192.168.1.2:5555 offline`; `adb connect` no completa) y el emulador `emulator-5554` sigue muerto. Las
dos mediciones que sí existen son las de t26 sobre el build de t16 (primario `#112840` dentro,
secundario `#0E233A` fuera), que es exactamente lo que el relleno opaco elimina por construcción.

## 6. Sin cambios de estructura ni comportamiento

No se toca el número de tiles, ni el grafo DPAD de t15, ni `playback/`, `module/shaders/`,
`core/player/`, `player/`, `qoe/`. `HomeLayout.kt`, `HomeVisualSpec.kt`, `HomeTags.kt` y `HomeFocus.kt`
intactos (git status vacío). Cambios: `FocusHighlight.kt`, `OriginalHome.kt` (ramas de tinta),
`FocusHighlightSpecTest.kt`, y los artefactos de este informe.

## 7. NO COMPUTADO (con razón)

- **Sonda por grupo en dispositivo**: bloqueada por indisponibilidad de ambos dispositivos (stick
  `offline`, emulador muerto). Script entregado para t28/device-engineer.
- **Píxel de la etiqueta enfocada** (`main_screen_02.png` vs port): no medido aquí; la corrección está
  fijada por prueba unitaria y por el recurso del original citado en la tarea.
- **Conteo de "exactamente un elemento con relleno" por captura**: es medición de píxeles; la
  exclusividad se garantiza estructuralmente (un portador por superficie).
