# T190-FOCUS · t3 — Dynamic Visual Focus Highlighting (implementación)

Estado: implementado y verificado en `:app:testBaseDebugUnitTest` (367 tests, 0 fallos) y
`:app:assembleBaseDebug` (BUILD SUCCESSFUL, exit 0). Sin commit, sin push, sin stash/reset/clean.
El foco real de Compose es la única fuente de verdad del resaltado.

## 1. Primitiva única

| Elemento | Artefacto |
|---|---|
| Constante de transición | `FocusHighlight.kt:41` — `FOCUS_TRANSITION_MS = 100` (ventana contractual 80..120) |
| Fondo sombreado | `FocusHighlight.kt:44` — `FILL_ARGB = 0x24E8F4FF` (alpha 14 %, banda 10..18 %) |
| Contorno hielo | `FocusHighlight.kt:47-50` — `OUTLINE_ARGB = 0xFFE8F4FF`, `OUTLINE_WIDTH_DP = 2f` |
| Sombra exterior suave | `FocusHighlight.kt:53-55, 151-165` — `GLOW_RADIUS_DP = 7f`, `GLOW_ALPHA = 0.30f`, 3 capas en `drawBehind` |
| Brillo de tinta | `FocusHighlight.kt:58, 76-87` — `INK_BOOST_FRACTION = 0.22f` (lerp ARGB hacia blanco) |
| Observador de foco | `FocusHighlight.kt:115-116` — `Modifier.trackFocus { }` → `onFocusChanged { it.isFocused }` |
| Pintor del tratamiento | `FocusHighlight.kt:130-144` — `Modifier.focusHighlight(active: Boolean)` (drawBehind + background + border) |
| Resolución pura (testeable) | `FocusHighlight.kt:63-72` — `treatment(active)` |

`focusHighlight` sólo dibuja: no añade `padding`, `size`, `offset`, `width` ni `height`, y no anima
ninguna magnitud de layout (probado en `FocusHighlightInvariantTest."the primitive draws and never lays out"`).

## 2. Mecanismo corregido (orden del observador)

`FocusEventModifierNode` sólo resuelve un `FocusTargetNode` que esté **por debajo** en la cadena de
modificadores (Compose UI 1.6.8). Por eso `.focusable().onFocusChanged { }` observa `Inactive`
siempre — la causa raíz de t1 (B2). El observador se emite ahora **antes** del foco:

- `OriginalHome.kt:561-569` — `homeActionNode(...)` aplica `.trackFocus(onFocusChange)` y **después** `.focusable()`.
  Todos los slots/acciones heredan el orden correcto por construcción.
- `OriginalHome.kt:1253-1254` (ReproductorRowView), `:1379-1381` (SettingsRowView), `:1554-1555`
  (campo de Buscar), `:1705-1707` (Controles), `:2069-2071` (PanelRow), `:2111-2113` (IconText),
  `:1025-1027` (MiniPlaying), `:1955-1957` (acciones del overlay del player): mismo patrón.
- `OriginalHome.kt` ya no contiene **ningún** `.onFocusChanged` propio (7 en el árbol pre-fix → 0).

## 3. Superficies cubiertas (11 superficies = 11 puntos de pintado)

Puntos de pintado medidos: `OriginalHome.kt:619, 823, 977, 1027, 1255, 1382, 1556, 1708, 1957, 2072, 2114`
(`Select-String -Pattern "\.focusHighlight\("` → 11). Observadores `trackFocus`: `:568, 1025, 1253, 1379,
1554, 1705, 1955, 2069, 2111` más el que emite `homeActionNode` para los 7 slots y los 6 tiles.

| Superficie | Punto |
|---|---|
| Rail lateral, 7 slots (incluye Power ON/OFF) | `OriginalHome.kt:619` |
| Emisión en directo / Guía de TV / Biblioteca (3 tiles primarios) | `OriginalHome.kt:823` |
| Buscar / Emisoras de radio / Ajustes (3 tiles secundarios) | `OriginalHome.kt:977` |
| Reproduciendo (mini player) | `OriginalHome.kt:1025-1027` |
| Ajustes — filas | `OriginalHome.kt:1382` |
| Reproductor — filas | `OriginalHome.kt:1255` |
| Buscar — campo de texto | `OriginalHome.kt:1554-1556` |
| Controles — filas de páginas | `OriginalHome.kt:1708` |
| Paneles (Emisión en directo, Radio, Biblioteca, EPG, Proveedor, General, Acerca) vía PanelRow | `OriginalHome.kt:2072` |
| Cabeceras de panel (atrás/cerrar) vía IconText | `OriginalHome.kt:2114` |
| Overlay del reproductor (Inicio / Play-Pausa / Calidad / Siguiente) | `OriginalHome.kt:1955-1957` |

Fuera de alcance declarado, con razón: `IngestScreen.kt` y `UhdApp.kt` ya observan el foco con el
orden correcto (`IngestScreen.kt:350,607,629`, `UhdApp.kt:152,339,518`), no forman parte de la
superficie del defecto y cambiar su tratamiento alteraría visuales fuera del defecto.

## 4. Estados que NO pintan (desacoplados)

- **Identidad de panel**: `OriginalLook.railSelected` eliminado (`OriginalHome.kt:110-121` explica por qué).
  El relleno de identidad de panel fue el lavanda congelado en Power (t1 B1). La identidad sobrevive
  sólo como **tinta** del glifo (`OriginalHome.kt:649-655`: `else if (selected) accentBright`), nunca
  como caja.
- **Reproduciendo**: se retira el `border(1.dp, accent)` constante. Medido como navegable
  (`probe_after_inicio.xml`: `clickable="true" focusable="true"`, caja `[144,953][400,1049]`), recibe
  el mismo aro que el resto. Un borde que no lee foco no es un indicador de foco (t1 B3).
- **Filas de panel**: `selected` deja de pintar caja; pasa a peso + tinta (`OriginalHome.kt:2087-2096`,
  `:1397-1404`).
- **Código muerto de foco**: `selectedRail` eliminado; el `focused` de `SettingsRowView` y de
  `PanelRow` queda conectado al evento real (antes se declaraba y nunca se asignaba, t1 B5).

## 5. Espejo lógico y BACK

- `requestHomeFocus` (`OriginalHome.kt:192-203`) ya **no** escribe `focusedHomeId` antes de pedir el
  foco: sólo pide. El espejo se escribe desde el evento real (`onFocused`, `OriginalHome.kt:333,344,351`).
  El `try/catch` silencioso desapareció: sólo se captura `IllegalStateException` (nodo no adjunto), se
  limpia el espejo y se registra en logcat con `FOCUS_LOG_TAG` (`OriginalHome.kt:200`).
- El `onFocusChanged` defensivo del contenedor raíz (pre-fix `OriginalHome.kt:261`, detrás de
  `.focusTarget()`) se **eliminó**: nunca se ejecutó y, corregido el orden, pelearía con la navegación
  de paneles. La restauración queda gobernada por una sola ruta:
  `LaunchedEffect(panel, focusEpoch)` → `HomeFocusPolicy.restoreTarget` → `requestFocus` → evento real
  → resaltado. BACK desde un panel restaura `restoreHomeId` y el aro reaparece en ese elemento.

## 6. Pruebas añadidas (14)

`app/src/test/kotlin/com/hfrc/ottnavigator/uhdextreme/ui/FocusHighlightInvariantTest.kt` (9):
orden del observador antes del foco; el resaltado sólo lee `focused`/`fieldFocused` (nunca
`focusedHomeId`/`restoreHomeId`/`selected`); ningún flag de resaltado se escribe con una constante;
un único portador por superficie; Power se pinta desde foco y no desde identidad; Reproduciendo es
navegable y no lleva borde constante; la constante gobierna las dos animaciones; la primitiva no
hace layout; el contrato Home conserva sus 38 etiquetas (artefacto real: `HomeTags.kt:42-45`) y sus
13 ids enfocables.

`FocusHighlightSpecTest.kt` (5): ventana 80..120 ms; estado inactivo no pinta; estado activo combina
fondo+contorno+sombra+brillo con los rangos exigidos; el brillo aclara cada canal sin quemar y
conserva el alpha; el brillo está acotado para todas las tintas del Home.

La suite se evaluó contra el árbol pre-fix (`git show HEAD:...OriginalHome.kt`): 7 `onFocusChanged`,
0 `focusHighlight`, `railSelected` presente → las aserciones fallan ahí y sólo pasan con el fix.

## 7. Comandos y resultados

```
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":app:testBaseDebugUnitTest"
  -> BUILD SUCCESSFUL, exit 0, 56 suites / 367 tests / 0 fallos
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":app:assembleBaseDebug"
  -> BUILD SUCCESSFUL, exit 0
git -C app/port status --porcelain=v1 -- <playback> <module/shaders>
  -> sólo modificaciones previas de otro ingeniero (PlaybackController.kt y compañía, ya sucias
     antes de esta tarea); este cambio no toca playback/, module/shaders/, core/player/, player/ ni qoe/
```

APK empaquetada con la primitiva: `classes4.dex` del `app-base-x86_64-debug.apk` contiene
`Lcom/hfrc/ottnavigator/uhdextreme/ui/FocusHighlightSpec;` (verificado por bytes).

## 8. NO COMPUTADO

- Píxeles en pantalla (aro/lavanda) y transición percibida: no medidos aquí; corresponden a la
  verificación física de t5 con APK firmada en Xiaomi TV Stick 4K.
- Comportamiento del foco en un `LazyColumn` con reciclado bajo DPAD sostenido: no instrumentado en
  JVM; se apoya en el mismo primitivo por nodo y queda para la evidencia de dispositivo.
