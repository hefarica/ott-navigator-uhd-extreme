# T190-FOCUS · t15 — El panel abierto posee el DPAD y el arranque en frío nunca queda sin foco

Estado: implementado y verificado. `:app:testBaseDebugUnitTest` 390 tests / 0 fallos,
`:app:assembleBaseDebug` OK. Medición de dispositivo en el Xiaomi TV Stick 4K (`MiTV-AFMU1`,
1920x1080, ABI armeabi-v7a) con el APK de este cambio. Sin commit ni push.

## 1. Defecto 1 — DOWN escapaba al rail (causa medida)

El panel ya pedía foco al abrirse (t11), pero **no poseía las teclas**. En Compose, una tecla
direccional que ningún nodo consume cae en la búsqueda espacial global; el rail de Home ocupa toda la
altura en el borde izquierdo, así que es un candidato válido en esa búsqueda: el foco saltaba del
panel a `uhd_home_rail_slot_N`.

Antes/después con el MISMO instrumento (`docs/coordination/deepseek/T190-FOCUS/t15_panels.ps1`):

| Build | Dispositivo | Buscar | Biblioteca | Emisoras | Guía |
|---|---|---|---|---|---|
| 13ab6a9 (pre-fix, ya instalado) | emulador 1280x900 | FAIL rail_escape (d1→slot_3) | FAIL rail_escape (d2→slot_3) | FAIL rail_escape (d1→slot_2) | FAIL rail_escape (d1→slot_2) |
| este cambio | stick 1920x1080 | PASS (2 movimientos DOWN) | PASS (2) | PASS (2) | PASS (1 DOWN + 1 UP) |

Los números de entrada del build pre-fix coinciden con los que reportó t13 ([182,52][278,148] en
Buscar, [106,0][202,92] en Biblioteca/Emisoras), así que es la misma superficie.

## 2. Arreglo estructural (no un parche por panel)

**a) La superficie abierta consume UP/DOWN.** `Modifier.panelDpadCapture` (OriginalHome.kt:139-165)
mueve el foco él mismo (`focusManager.moveFocus(direction)`) y **consume** la tecla: en un borde el
resultado es un no-op dentro del panel, nunca un salto a Home. Se instala **una sola vez** en la raíz,
derivado del panel abierto: `OriginalHome.kt:438`
`.panelDpadCapture(focusManager, enabled = panel != HomePanel.HOME)`.
LEFT/RIGHT se dejan a la búsqueda por defecto (con el rail no-enfocable, quedan confinados) para que el
campo de texto de Buscar conserve sus teclas de cursor.

**b) El rail no es candidato de foco mientras hay un panel abierto.** `homeActionNode` acepta
`focusable` (OriginalHome.kt:758) y aplica `.focusable(enabled = focusable)` (:764); el rail lo recibe
desde `homeFocusable = panel == HomePanel.HOME` (OriginalHome.kt:492) y lo propaga a cada slot
(`Rail`/`RailItem`). En Home vale `true` siempre: el comportamiento de Home no cambia.

**c) Cada panel de los medidos tiene un camino vertical real** (antes eran texto muerto):
`PanelTabRow` (:2324) y `PanelInfoRow` (:2356) son filas pasivas y **enfocables** con la primitiva
`focusHighlight` de t3. Se aplican en Biblioteca (:1831, :1836), Emisoras (:1866, :1872), Buscar
(:1798) y Guía (:1715, :1737). No ejecutan acción: sólo dan recorrido UP/DOWN.

## 3. Defecto 2 — arranque en frío

`LaunchedEffect(panel, focusEpoch)` sólo corría al cambiar esas claves; una petición que llegaba antes
de que el primer nodo estuviera adjunto se perdía y la app podía quedar con cero nodos enfocados.
Ahora `requestHomeFocus`/`requestPanelFocus` devuelven `Boolean` (OriginalHome.kt:264, :287) y una
segunda `LaunchedEffect(Unit)` (OriginalHome.kt:407-421) reintenta hasta `STARTUP_FOCUS_ATTEMPTS = 8`
cuadros (:106) y, como último recurso, `focusManager.moveFocus(FocusDirection.Next)`.

Medición de arranque en frío (`am force-stop` + `am start`, 3 lanzamientos seguidos, logcat limpio):

```
launch 1 : window focus at 2303ms
launch 2 : window focus at 1893ms
launch 3 : window focus at 2482ms
ANR in / Application does not have a focused window / Input dispatching timed out -> 0 líneas
```

Y el primer dump tras el arranque reporta **exactamente 1** nodo `focused="true"`
(`uhd_home_live`, bounds [726,390][906,599]): el aro tiene dónde dibujarse desde el primer frame útil.

Sobre el ANR que registró t13 al instalar: en este build **no se reproduce** (0 líneas en logcat tras
tres arranques en frío) y el foco de ventana se mide en ≤2.5 s. No atribuyo ese ANR al foco: la
evidencia disponible no lo sostiene y la primera línea de logcat del evento original no está en este
árbol. Lo que este cambio garantiza es que exista un nodo enfocado en ≤3 s aunque el primer
`requestFocus` falle.

## 4. Medición de dispositivo (artefacto `panels.tsv`)

`pwsh -NoProfile -File docs/coordination/deepseek/T190-FOCUS/t15_panels.ps1 -Serial 192.168.1.2:5555 -Apk app/build/outputs/apk/base/debug/app-base-armeabi-v7a-debug.apk`

```
panel	entry_bounds	down1	down2	moves_down	moves_total	rail_escape	back_rid	verdict
Ajustes	[1376,0][1472,76]	row [1000,76][1920,148]	row [1000,148][1920,220]	2	3	False	uhd_home_rail_slot_6	PASS
Emisoras_de_radio	[106,0][202,92]	"Todas"	"Sin emisoras cargadas."	2	3	False	uhd_home_rail_slot_5	PASS
Biblioteca_multimedia	[106,0][202,92]	"Todo"	"Sin contenido VOD cargado..."	2	3	False	uhd_home_rail_slot_4	PASS
Buscar	[182,52][278,148]	campo [216,140][1816,236]	"Buscar por canales o programas"	2	3	False	uhd_home_rail_slot_1	PASS
Emision_en_directo	[106,16][202,112]	row [112,96][772,168]	row [112,168][772,264]	2	3	False	uhd_home_rail_slot_2	PASS
Guia_de_TV	[106,0][202,92]	"Selecciona un canal..."	(no cambia)	1	2	False	uhd_home_rail_slot_3	PASS
```

- Ningún panel deja escapar una dirección al rail (`rail_escape=False` en las seis filas).
- BACK devuelve el foco al **slot de rail que abrió** cada panel en las seis filas.
- Live y Ajustes (los que ya funcionaban) siguen con 2 movimientos DOWN adentro.
- Guía sin proveedor sólo tiene cabecera + estado vacío enfocable: 1 movimiento DOWN y el UP de vuelta
  (2 movimientos dentro), nunca salto al rail.

Nota de instrumento: en este stick `uiautomator dump` tarda ~5-7 s porque el reloj de la Home
recompone cada segundo y el dump espera el idle; el coste es del **instrumento**, no de la app. Por eso
el arranque se mide con dos señales: foco de ventana por `dumpsys window` (rápido) y el primer dump
para el nodo.

## 5. Pruebas

`app/src/test/kotlin/.../ui/PanelDpadCaptureTest.kt` (5 tests, verdes) falla en el árbol pre-fix:
`panelDpadCapture` instalado una vez y derivado de `panel != HOME`; consume UP/DOWN y deja LEFT/RIGHT;
el rail no es candidato (`focusable=false` con panel abierto); los paneles medidos exponen filas
enfocables; el arranque en frío reintenta y cae a `moveFocus(Next)`; Home conserva su grafo y su
contrato (13 ids, 38 etiquetas).

Suites previas verdes: 390 tests / 0 fallos en total (incluye HomeFocusTest, HomeLayoutTest,
HomeLayout16x9Test, HomeVisualSpecTest, HomeIconSemanticsTest, HomeTagsTest, FocusHighlight*Test,
PanelEntryFocusTest).

## 6. Comandos

```
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":app:testBaseDebugUnitTest"
  -> BUILD SUCCESSFUL, exit 0, 59 suites / 390 tests / 0 fallos
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":app:assembleBaseDebug"
  -> BUILD SUCCESSFUL, exit 0
adb -s 192.168.1.2:5555 install -r -g app/build/outputs/apk/base/debug/app-base-armeabi-v7a-debug.apk
  -> Success   (el stick es armeabi-v7a: ro.product.cpu.abilist=armeabi-v7a,armeabi)
python tools/verify-home-layout.py --mode candidate --contract tools/HOME-LAYOUT-CONTRACT.json \
  --xml docs/devices/emulator-ott33/t154-clock/home-1280x900.xml
  -> GEOMETRY_PASS, element_count 38, issues []
git -C app/port status --porcelain=v1 -- <HomeLayout|HomeVisualSpec|HomeTags|HomeFocus>
  -> vacío
```

## 7. NO COMPUTADO (con razón)

- **200 movimientos de Home**: no se ejecutaron en esta tarea; el grafo de 13 ids se ejercitó al
  navegar el rail en las seis filas (movimientos UP/DOWN reales sobre `uhd_home_rail_slot_*`).
- **"exactamente 1 aro por frame"**: es medición de píxeles; la exclusividad del resaltado está
  cubierta por las pruebas de invariante de t3 (un solo portador por superficie), no por un conteo de
  píxeles en este turno.
- **ANR original de t13**: no reproducido; ver §3.
