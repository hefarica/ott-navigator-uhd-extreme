# T190-FOCUS · t11 — DPAD navegable en toda la UI (entrada de foco por panel)

Estado: implementado y verificado en `:app:testBaseDebugUnitTest` (385 tests, 0 fallos) y
`:app:assembleBaseDebug` (BUILD SUCCESSFUL, exit 0). Sin commit, sin push, sin stash/reset/clean.

## 1. Causa raíz (medida en el árbol pre-fix, `git show HEAD`)

| Hecho | Artefacto medido |
|---|---|
| `requestFocus` sólo existía en `requestHomeFocus`, que únicamente conoce los 13 requesters de Home | `OriginalHome.kt:193-203` (pre-fix) — 1 ocurrencia de `.requestFocus(` en todo el archivo |
| El único `LaunchedEffect(panel, focusEpoch)` pedía foco **sólo** si `panel == HomePanel.HOME` | `OriginalHome.kt:260-274` (pre-fix) |
| Ningún panel pedía foco al abrirse: el `when (panel)` sólo componía | `OriginalHome.kt:365-417` (pre-fix) |
| Por eso abrir una sección dejaba la superficie con **cero** nodos enfocados: el nodo de Home que tenía el foco se descomponía y nadie pedía otro. DPAD sin origen = UI "congelada" | 0 `panelFocusRequesters`, 0 `entryFocus`, 0 `requestPanelFocus`, 0 `pushPanel` en el árbol pre-fix |

`handleHomeKey` ya devolvía `false` con `panel != HOME` (pre-fix `:224-225`), así que el preview de
teclas nunca fue el culpable: el panel no estaba consumiendo DPAD, **no tenía foco**.

Medición mecánica pre-fix vs. actual (mismo `Select-String` sobre
`app/src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/ui/OriginalHome.kt`):

| Token | pre-fix | ahora |
|---|---|---|
| `.requestFocus(` | 1 | 3 (`requestHomeFocus`, `requestPanelFocus`, `requestPanelEntry`) |
| `entryFocus = panelFocusRequesters.getValue(` | 0 | 13 |
| `focusRequester = entryFocus` (nodo que lo recibe) | 0 | 13 |
| `pushPanel(` | 0 | 6 |
| `panel = HomePanel.X` directo | 4 (asignaciones sueltas) | 1 (sólo `closeHome`) |

## 2. Diseño: un dueño de foco por superficie

- `panelFocusRequesters` (OriginalHome.kt:196-199): un `FocusRequester` por valor de `HomePanel`.
  Home conserva sus 13 requesters; el grafo DPAD de Home no se toca.
- `rowFocusRequesters` + `rowFocusRequester` (OriginalHome.kt:200-203): requester propio para cada
  fila que abre un subpanel, para que BACK devuelva el foco exactamente a esa fila.
- `panelParents` + `panelReturnRequesters` + `pendingPanelEntry` (OriginalHome.kt:204-207): pila de
  paneles y la fila que abrió cada subpanel.
- `requestPanelFocus` (OriginalHome.kt:231-252): pide foco al abridor pendiente y, si no está
  disponible (fila fuera del `LazyColumn`), al nodo de entrada del panel. Un `IllegalStateException`
  se registra en logcat, nunca se traga.
- `openPanel` (OriginalHome.kt:254-261, sección desde Home: limpia la pila y fija `restoreHomeId`),
  `pushPanel` (:263-270, subpanel con el abridor), `closeHome` (:272-277, vuelta a Home) y
  `handleBack` (:306-325, pop de un nivel y luego Home).
- `LaunchedEffect(panel, focusEpoch)` (OriginalHome.kt:333-353): rama `else` con espera de un frame
  (para que el panel componga y adjunte sus requesters) y `requestPanelFocus(panel)`.

### Nodo de entrada por panel (el primer navegable)

| Panel | Nodo que recibe `entryFocus` |
|---|---|
| LIVE | primer `IconText` del `PanelHeader` (las tres ramas del panel son excluyentes) |
| GUIDE, LIBRARY, RADIO, SEARCH | primer `IconText` del `PanelHeader` |
| SETTINGS | `IconText` de atrás en la cabecera propia |
| REPRODUCTOR, CONTROLES | `IconText` de atrás en la cabecera propia |
| PROVIDER | `IconText` de atrás en la cabecera propia |
| GENERAL, PROVIDER_DATA, ABOUT | `IconText` de atrás de `InfoPanel` |
| PLAYER | primera acción del overlay ("‹ Inicio") |

### Navegación dentro del panel

- Las filas de panel (`PanelRow`), de Ajustes (`SettingsRowView`), de Reproductor
  (`ReproductorRowView`), de Controles, el campo de Buscar y las acciones del overlay ya son
  `focusable` y llevan la primitiva `focusHighlight` de t3, así que el aro sigue al foco real.
- Las filas de `InfoPanel` (GENERAL / PROVIDER_DATA / ABOUT) **no eran focusables**: eran texto
  muerto y el panel sólo tenía un nodo navegable (el icono de atrás). Ahora son focusables con el
  mismo tratamiento; el valor sigue siendo de sólo lectura.
- Cambios de vista interna (`LIVE.showStreams`, `REPRODUCTOR.page`, `CONTROLES.page`) descomponen la
  fila que tenía el foco: cada panel re-arma su nodo de entrada con `requestPanelEntry` en un
  `LaunchedEffect` sobre ese estado.
- Con un panel abierto, el grafo explícito de Home deja de manejar DPAD
  (`onDirection = { id, dir -> panel == HomePanel.HOME && moveHomeFocus(id, dir) }`,
  OriginalHome.kt:418): los 6 nodos de acción no están compuestos, así que el grafo pediría foco
  a un nodo inexistente y dejaría el rail atrapado. Ahora el rail se mueve por búsqueda espacial
  normal y se puede volver al panel.

### BACK

- Subpanel: `handleBack` saca un nivel de `panelParents` y pide foco al requester del abridor
  (`panelReturnRequesters.remove(panel)`).
- Panel de primer nivel: `closeHome()` fija `restoreHomeId` con el último id real de Home y la rama
  Home del `LaunchedEffect` restaura el foco con `HomeFocusPolicy.restoreTarget`.
- Los botones "cerrar" (X) siguen cerrando a Home; BACK es el que retrocede un nivel.

## 3. Cobertura de los 13 valores de `HomePanel`

HOME no aplica (es la superficie de origen). Los otros 13 tienen dueño de entrada y nodos
navegables:

| Panel | Entrada | Navegables dentro |
|---|---|---|
| LIVE | cabecera | cabecera (2 iconos) + filas de proveedor/categorías/canales |
| GUIDE | cabecera | cabecera + filas EPG/canales |
| LIBRARY | cabecera | cabecera (2 iconos). Sin filas: el panel sólo declara el estado vacío de VOD por diseño (`OriginalHome.kt:1743-1764`); no se inventó contenido |
| RADIO | cabecera | cabecera + emisoras |
| SEARCH | cabecera | cabecera + campo + resultados |
| SETTINGS | cabecera | cabecera + 14 filas |
| REPRODUCTOR | cabecera | cabecera + filas (y subpáginas internas) |
| GENERAL / PROVIDER_DATA / ABOUT | cabecera | cabecera + filas (ahora focusables) |
| CONTROLES | cabecera | cabecera + páginas + filas de página |
| PROVIDER | cabecera | cabecera + `IngestScreen` (sus propios focusables) |
| PLAYER | "‹ Inicio" | 4 acciones del overlay |

## 4. Pruebas añadidas

`app/src/test/kotlin/com/hfrc/ottnavigator/uhdextreme/ui/PanelEntryFocusTest.kt` (8, todas verdes):

1. todo `.requestFocus(` vive en uno de los tres puntos de entrada nombrados;
2. los 13 paneles (enum leído del propio fuente) tienen su `entryFocus` cableado, exactamente una vez;
3. ese requester se adjunta a un nodo navegable (≥13 adjuntos, en `PanelHeader`/`IconText`/`PlayerActionLabel`);
4. abrir un panel pide su entrada (rama `else` del `LaunchedEffect` con `requestPanelFocus(panel)`);
5. los paneles sólo se entran por `openPanel`/`pushPanel`/`closeHome` (una sola asignación directa y es `closeHome`);
6. BACK saca un nivel y restaura el abridor antes de cerrar a Home;
7. LIVE/REPRODUCTOR/CONTROLES re-arman foco al cambiar de vista interna;
8. el grafo de Home sigue siendo el dueño de DPAD en Home, `handleHomeKey` no consume DPAD en paneles,
   13 ids y 38 etiquetas intactos.

Sobre el árbol pre-fix (1 `.requestFocus`, 0 `entryFocus`, 0 `pushPanel`, 0 `requestPanelFocus`) la
suite falla en los asserts 1-7: es la prueba que exige el contrato.

Suites previas verdes: HomeFocusTest 6/6, HomeTagsTest 4/4, HomeLayoutTest 5/5, HomeLayout16x9Test
4/4, HomeVisualSpecTest 6/6, HomeIconSemanticsTest 5/5, FocusHighlightInvariantTest 9/9,
FocusHighlightSpecTest 5/5.

## 5. Comandos y resultados

```
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":app:testBaseDebugUnitTest"
  -> BUILD SUCCESSFUL, exit 0, 58 suites / 385 tests / 0 fallos
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":app:assembleBaseDebug"
  -> BUILD SUCCESSFUL, exit 0
git -C app/port status --porcelain=v1 -- <HomeLayout|HomeVisualSpec|HomeTags|HomeFocus>
  -> vacío (intactos)
git -C app/port status --porcelain=v1 -- .../playback module/shaders
  -> sólo TunnelSpike.kt sin seguimiento, previo de otro ingeniero; este cambio no toca esos árboles
python tools/verify-home-layout.py --mode candidate --contract tools/HOME-LAYOUT-CONTRACT.json \
  --xml docs/devices/emulator-ott33/t154-clock/home-1280x900.xml
  -> GEOMETRY_PASS, element_count 38, issues []
```

`verify-home-layout.py` se corrió sobre capturas ya existentes (t106 y t154 dan GEOMETRY_PASS con
38 elementos; la de t131 falla por bordes de reloj/fecha, diferencia previa entre capturas, no de
este cambio). Una captura nueva del APK de este cambio es trabajo de dispositivo.

## 6. NO COMPUTADO (con razón)

- **`focused_count` en dispositivo antes/después de abrir un panel**: no medido aquí.
  `device-evidence-engineer` tenía la UI reservada (t9 `in_progress`) al ejecutar esta tarea, y la
  regla 1 del protocolo prohíbe ADB/input sobre esa reserva. La prueba mecánica del defecto es el
  conteo pre-fix de la sección 1 (1 `requestFocus`, 0 dueños de entrada por panel).
  Receta exacta para el dueño de dispositivo: instalar el APK firmado, Home → `KEYCODE_DPAD_DOWN`
  hasta Ajustes → `KEYCODE_DPAD_CENTER` → `uiautomator dump` y contar `focused="true"` dentro del
  panel. Pre-fix esperado 0; con este cambio esperado 1 (el icono de atrás de Ajustes).
- **Movimiento real de DPAD dentro de cada panel** (≥2 movimientos por panel): sólo verificable en
  dispositivo; el código garantiza el origen de foco y ≥2 nodos navegables por panel, pero la
  búsqueda espacial de Compose en `LazyColumn` (elementos compuestos vs. no compuestos) no se puede
  instrumentar en JVM.
- **`GEOMETRY_PASS` del APK nuevo**: no medido; requiere una captura del build actual.
