# T190-FOCUS · t1 — Causa raíz medida del resaltado congelado en Power ON/OFF y del doble indicador

| Campo | Valor |
|---|---|
| Tarea | `t1` (audit) — Causa raíz del resaltado congelado en Power y del doble indicador |
| Autor | `rea-focus-auditor` (attempt `2a414bb8-e970-44da-b150-db6cbf1c396b`) |
| Repo | `app/port`, rama `fix/playback` |
| HEAD | `bfb4e55fffbdb06842a15c8d615affecd499670d` — *feat(uhd): receipt v4 reconstructs tunnel by panel or HDMI capture* (2026-12-12 23:06:32 -0500) |
| Árbol | `git status --porcelain` = **50** entradas sucias medidas al inicio de esta auditoría (el brief decía 47: el árbol cambia mientras otros miembros escriben). No se revirtió ni se limpió ninguna. **No se modificó nada fuera de este directorio.** |
| Fecha | 2026-12-12 23:35 -05:00 |
| Veredicto de oposición (`adversarial_verdict`) | **TESIS sobrevive** (peso 14 vs 1; 5 ítems con artefacto verificable). Evidencia faltante declarada en §D y §G. |

**Alcance de la lectura (honesto):** leídos **completos** `ui/HomeFocus.kt` (94 líneas), `ui/HomeTags.kt` (46),
`ui/HomeLayout.kt` (144), `ui/HomeVisualSpec.kt` (48), `ui/OriginalHome.kt` (2087 líneas, en 5 tramos) y
`ui/HomeFocusTest.kt` (88). De `ui/IngestScreen.kt` (671) y `ui/UhdApp.kt` (563) se leyeron **los tramos de foco**
(± 40 líneas alrededor de cada sitio) más un barrido completo por símbolo (`onFocusChanged|focusable|focusRequester|
isFocused|InteractionSource|border(|background(`), que es lo que la tarea pedía de esos dos archivos.
No se compiló, no se instaló APK, no se ejecutó ADB (recursos con dueño distinto, AGENTS.md regla 1 y 3).

## Artefactos citados (SHA-256, bytes)

| Artefacto | SHA-256 | Bytes |
|---|---|---:|
| `app/src/main/kotlin/.../ui/OriginalHome.kt` | `92cc5fcafe77c0cbbc5e4421c8beb637a721aea376801bbef03f0a6966078aa3` | 84569 |
| `app/src/main/kotlin/.../ui/IngestScreen.kt` | `f0513926dfca9d68d1254d205828d822ac12e5234ede3e7a66318d922ac6e0bb` | 26532 |
| `app/src/main/kotlin/.../ui/UhdApp.kt` | `e04424b66b74279ebdc60b0b31e7f2efdd9dea2fe61e761ab06283df284942cc` | 24460 |
| `docs/devices/xiaomi-real/t190-baseline/probes/probe_after_inicio.xml` | `18fcb8fc51771bfa479b8f36e1aeca6d8d7bf8eff7c3e07e0b179ceed1e922f0` | 17282 |
| `docs/devices/xiaomi-real/t190-baseline/probes/probe_after_inicio.png` | `b8b8a0bcd8af3d22f1d7290a85d038cc583e95710c9ec1ada32d905b18423dc0` | 102640 |
| `docs/devices/emulator-ott33/t59-home-nav-20261212T001039/rail_up_08.xml` | `b3583220eb46f0dfce771affea5a60d79ea2d19a308a538acb60071e4ca389a3` | 15604 |
| `docs/devices/emulator-ott33/t59-home-nav-20261212T001039/rail_up_08.png` | `5f7dafce5ac79c83f4c08e87352e7df39d880b8d9e78ed7505ff74ad53dba06a` | 69534 |
| `docs/devices/emulator-ott33/t154-clock/home-1280x720.xml` | `48fd5f7bf1a3987f4604bb821d2b0bdec54087e74aa3940ea887800f3922fcdc` | 16544 |
| `docs/devices/emulator-ott33/t154-clock/home-1280x720.png` | `0ac6613590345a242a86dc1021753829ed26229629d8fda14936975e39d38d9e` | 59379 |
| `ui-release.aar` de `androidx.compose.ui:ui-android:1.6.8` (caché Gradle) | unpack → `classes.jar` → `javap -c` (`FocusEventModifierNodeKt`) | 4842274 (aar) |

---

## A. Inventario de sitios que dibujan resaltado y su fuente de estado

Estado "foco real" = `FocusState.isFocused` del nodo Compose. Barrido ejecutado sobre todo `app/src/main/kotlin`:

```
Select-String -Pattern "collectIsFocusedAsState|InteractionSource|isSelected|isPressed|MutableInteractionSource"
  → 0 coincidencias
Select-String -Pattern "onFocusChanged"
  → 3 imports (OriginalHome.kt:45, IngestScreen.kt:31, UhdApp.kt:29) + 12 usos:
    OriginalHome.kt:261,604,793,948,1230,1681  ·  IngestScreen.kt:350,607,629  ·  UhdApp.kt:152,339,518
```

Es decir: **no existe ni un solo `InteractionSource`/`collectIsFocusedAsState`** en la app; toda la pintura de foco
depende de `onFocusChanged` con estado local, o de un booleano `selected` pasado por parámetro, o de nada.

| # | Sitio | file:line | Fuente del dibujo | Se dibuja cuándo | ¿Sigue al foco real? |
|---|---|---|---|---|---|
| A1 | Relleno del slot del rail | `OriginalHome.kt:590-596` (`when { selected -> railSelected; focused -> White .10; else -> Transparent }`) | **`selected`** (parámetro) | siempre que `selected==true` | **NO** — `selected` = identidad de panel |
| A2 | Tinta del glifo del rail | `OriginalHome.kt:626-630` (`if (selected || focused) accentBright`) | `selected` **o** `focused` | `selected` ya es true para Power en Home | **NO** (la rama `selected` gana) |
| A3 | Aro 2 dp tile primario | `OriginalHome.kt:797` (`border(2.dp, if (focused) accentBright else Transparent)`) | `focused` local de `793-796` | si `onFocusChanged` reportara `isFocused` | **NO se dibuja nunca** (ver §B2) |
| A4 | Aro 2 dp tile secundario | `OriginalHome.kt:952` ← `948-951` | `focused` local | idem | **NO** |
| A5 | "Restauración defensiva" del foco | `OriginalHome.kt:261-266` (`.focusTarget().onFocusChanged { if (!state.hasFocus) requestHomeFocus(...) }`) | `state.hasFocus` | si el `onFocusChanged` observara el `focusTarget()` | **NO** — es código inerte |
| A6 | Fila de Reproductor | `OriginalHome.kt:1218-1224` + `1230` | `selected` (fijo `false` en `:1181`) + `focused` (muerto) | nunca | **NO** |
| A7 | Fila de Controles (índice) | `OriginalHome.kt:1673-1681` (`background(if (focused) ...)`) | `focused` local de `1681` | si observara | **NO** |
| A8 | Fila de Ajustes | `OriginalHome.kt:1351` + `1356-1362` | `selected` (igualdad de etiqueta, se fija en el click `:1329`) + `focused` **jamás asignado** | solo `selected` | **NO** |
| A9 | `PanelRow` (listas de paneles) | `OriginalHome.kt:2041` + `2046-2052` | `selected` (parámetro) + `focused` **jamás asignado** | solo `selected` | **NO** |
| A10 | Tarjeta "Reproduciendo" (mini player) | `OriginalHome.kt:988-1003`, borde en `:994` `border(1.dp, OriginalLook.accent)` | **constante de diseño** | siempre que `playbackActive` (`:336`) | **NO** — no lee ningún estado de foco |
| A11 | Botones del reproductor | `OriginalHome.kt:1961-1990` | `.clickable{}` sin estado de foco | — | **NO** (sin indicador) |
| A12 | `IconText` (cabeceras de panel) | `OriginalHome.kt:2079-2084` | `.clickable().focusable()`, sin estado | — | **NO** (sin indicador) |
| A13 | `StreamRow` (IngestScreen) | `IngestScreen.kt:350-353` | `onFocusChanged` **antes** de `.clickable{}` | sí | **SÍ** (orden correcto) |
| A14 | `SelectableRow` | `IngestScreen.kt:607-610` | `onFocusChanged` antes de `.clickable{}` | sí | **SÍ** |
| A15 | `IngestActionButton` | `IngestScreen.kt:629-633` | `onFocusChanged` antes de `.clickable{}` | sí | **SÍ** |
| A16 | `TabRow` (UhdApp) | `UhdApp.kt:152-157` (+ `focusRequester` en `:161`) | `onFocusChanged` antes de `.clickable{}` | sí | **SÍ** |
| A17 | UhdApp fila | `UhdApp.kt:339-344` | idem | sí | **SÍ** |
| A18 | UhdApp botón | `UhdApp.kt:518-521` | idem | sí | **SÍ** |

**Consecuencia de A1–A10:** en la Home no existe **ni un solo** indicador que dependa del foco real. Lo que el
usuario ve como "selección" es A1 (identidad de panel) y lo que ve como "contorno" es A10 (constante de diseño).

---

## B. Cadena de causa (cada eslabón con archivo:línea y artefacto)

### B1 — El relleno del slot 7 (Power) es *identidad de panel*, no foco

Cadena exacta:

1. `Rail(selected = when (panel) { HomePanel.HOME -> HomePanel.HOME; HomePanel.PROVIDER -> HomePanel.SETTINGS; else -> panel })` — `OriginalHome.kt:289-295`.
2. `RailItem(..., selected = selected == slot.third, ...)` — `OriginalHome.kt:509`; el slot 7 es
   `Triple(HomeTags.railSlots[6], MdiIcons.power, HomePanel.HOME)` — `OriginalHome.kt:499`.
3. `background(when { selected -> OriginalLook.railSelected (0x33FFFFFF); ... })` — `OriginalHome.kt:590-596`.
4. `panel` arranca en `HomePanel.HOME` (`:161`) y `closeHome()` lo vuelve a poner en `HOME` (`:189-192`).

⇒ Mientras `panel == HomePanel.HOME`, el slot 7 se pinta con `railSelected` **siempre**, haya o no foco sobre él.
El estado no "queda sucio": se **recalcula idéntico** en cada recomposición porque su entrada es `panel`, no el foco.

**Medición que lo prueba (dos estados, mismo código):**

| Estado | Nodo con `focused="true"` (UI Automator) | Píxel del slot 7 (x=5/6/42) | Píxel del nodo enfocado |
|---|---|---|---|
| **A** Xiaomi 1920×1080 (`probe_after_inicio.png+xml`) | `uhd_home_live`, `bounds=[726,390][906,599]` | `#5A5B61` en (20,470) y (20,500) | borde del tile = `#192123` (**sin aro**) |
| **B** emulador 1280×900 (`rail_up_08.png+xml`) | `uhd_home_rail_slot_1`, `bounds=[0,5][48,53]` | `#5C5D62` en (5/6/42, 329) | slot 1 en (24,29) = `#2D2E34` (**sin relleno**) |

`#5C5D62/#5A5B61` = `railSelected` 0x33FFFFFF compuesto sobre `rail` 0xE635363D (predicción analítica `#5C5D63`,
diferencia ≤ 1 nivel: el PNG no está calibrado exactamente igual en las dos capturas).
En el estado B, el glifo dorado del rail está en el **slot 7**: caja de píxeles dorados `(11,316)-(36,341)`,
158 px, **todos** dentro del rail (`x<90`), y el slot 1 (el que tiene el foco) está en color base.

**Falsación de B1:** si el relleno siguiera al foco, en el estado B debería estar en el slot 1. No lo está.

### B2 — Ningún nodo del Home dibuja su aro de foco: `onFocusChanged` está colocado *después* del `focusable`

Sitios con orden invertido (6): `OriginalHome.kt:604` (tras `.focusable()` de `:603`), `:793` (tras `:792`),
`:948` (tras `:947`), `:1230` (tras `.clickable().focusable()` de `:1228-1229`), `:1681` (tras `:1679-1680`),
`:261` (tras `.focusTarget()` de `:260`).

Mecanismo, medido en el binario que la app enlaza (`androidx.compose.ui:ui-android:1.6.8`):

```
javap -p -c -classpath <aar>/classes.jar androidx.compose.ui.focus.FocusEventModifierNodeKt
  getFocusState(FocusEventModifierNode):  NO contiene ninguna llamada a Modifier$Node.getParent$ui_release;
      recorre getDelegate$ui_release / getChild$ui_release / visitChildren (hacia el interior de la cadena)
      y devuelve FocusStateImpl.Inactive si no encuentra un FocusTargetNode por debajo.
  refreshFocusEventNodes(FocusTargetNode): usa visitAncestors y getParent$ui_release / LayoutNode.getParent$ui_release
      (hacia el exterior) para notificar a los FocusEventModifierNode ANCESTROS.
```

⇒ Un `onFocusChanged` colocado **por debajo** (después) del `focusable/clickable/focusTarget` no es ancestro de ese
focus target: nadie le entrega el estado y, si se le consulta, `getFocusState` busca hacia el interior y devuelve
**Inactive**. Por eso `focused` (en `:585`, `:781`, `:936`, `:1214`, `:1673`, `:1351`, `:2041`) nunca pasa a `true`.

**Medición que lo prueba:** en el estado A el nodo `uhd_home_live` **tiene el foco real** y su aro de 2 dp
(`accentBright` `#D7C49A`, 3 px a densidad 1.5) no aparece en ninguno de sus cuatro bordes:
x=723..731 → `#192123`; y=387..395 → `#1D272C`; y=596..602 → `#192123`; y además
**`content gold px = 0`** en todo el cuadro fuera del rail (barrido completo: 0 píxeles `#D7C49A` fuera de `x<90`).
En el mismo cuadro, el detector de color sí encuentra dorado dentro del rail (122 px, `probe_after_inicio.png`;
158 px en `rail_up_08.png`) ⇒ el instrumento no es ciego al color: el aro simplemente no se pinta.

Reproducción independiente en el par del emulador 1280×720 (`t154-clock/home-1280x720.xml+png`, densidad 1.0):
`uhd_home_live` con `focused="true"`, tile en `[484,260][604,399]`; el aro de 2 dp ocuparía x=484-485 e y=260-261 y
se midió `#192123` en (482..488, 330) y `#1D272C` en (544, 258..262) — **sin aro**; y el slot 7 del rail en
(24,330)/(24,340) = `#5A5B61` frente a (24,20)/(24,70) = `#313239` en los slots 1 y 2 — **relleno sólo en Power**.

**Contraste interno (control de orden):** los 6 sitios de `IngestScreen.kt`/`UhdApp.kt` (`:350,:607,:629` y
`:152,:339,:518`) ponen `onFocusChanged` **antes** del `clickable` — el orden que sí funciona con `getFocusState`.
La regresión es local a `OriginalHome.kt`.

### B3 — El "contorno en Reproduciendo" es un borde de diseño constante

`MiniPlaying` (`OriginalHome.kt:988-1003`):

```kotlin
Box(modifier = modifier
    .padding(start = 72.dp, bottom = 22.dp)
    .background(OriginalLook.panel.copy(alpha = 0.94f))
    .border(1.dp, OriginalLook.accent)      // :994  ← constante, sin estado
    .clickable(onClick = onOpen)            // :995  → aporta focusabilidad
    .padding(horizontal = 14.dp, vertical = 8.dp))
```
Se dibuja siempre que `playbackActive` (`:336-342`), con `OriginalLook.accent = 0xFF807663` (`:108`), y **no lee
ningún estado de foco**. Medición: 676 píxeles `#807663±10` en caja `(144,966)-(279,1035)` de
`probe_after_inicio.png` = el rectángulo del borde de 1 dp.

⇒ El "doble indicador" de la foto **no son dos indicadores de foco**: son (i) el relleno de identidad de panel en
Power y (ii) el borde de diseño del mini player. Ambos son independientes del foco y por eso pueden coexistir
indefinidamente. `MiniPlaying` además es focusable por `.clickable` y **no pertenece** al grafo DPAD
(`HomeFocusPolicy.FOCUSABLE` = 7 railSlots + 6 acciones, `HomeFocus.kt:24`), así que puede recibir foco real sin
que el grafo lo sepa y sin dibujar nada.

### B4 — `focusedHomeId` es un espejo optimista que se escribe *antes* de pedir el foco y traga la excepción

```kotlin
fun requestHomeFocus(id: String?) {
    val target = HomeFocusPolicy.restoreTarget(id, homeFocusRequesters.keys)
    focusedHomeId = target                      // :176  ← se declara "enfocado" ANTES de pedir el foco
    try { homeFocusRequesters[target]?.requestFocus() }
    catch (t: Throwable) { /* :179-181 se ignora */ }
}
```
`focusedHomeId` sólo se lee para lógica DPAD/restauración (`:190,:196,:213,:228,:264`), nunca para pintar
(verificado por barrido). Con B2, el único productor real de foco (`onFocused = { focusedHomeId = it }`, `:313,:324,:331`)
nunca dispara. Resultado: **el estado lógico y el foco real no se reconcilian en ningún punto**; el DPAD "funciona"
(id lógico correcto) y la pantalla no muestra ese hecho.

### B5 — Estados muertos y consecuencia de accesibilidad

- `selectedRail` (`:162`) se escribe en `:297` y **no se lee nunca** (barrido: 2 apariciones, 1 escritura 1 declaración).
- `focused` de `SettingsRowView` (`:1351`) y de `PanelRow` (`:2041`) se declaran, se leen (`:1359`, `:2049`) y
  **jamás se asignan**: rama muerta.
- Accesibilidad: en el dump, `uhd_home_rail_slot_7` reporta `selected="false"`; el código nunca usa
  `Modifier.semantics { selected = … }` (0 usos de `isSelected`), así que ni el pintado ni el árbol semántico
  declaran el estado. Un lector de pantalla tampoco puede saber dónde está el foco.

---

## C. Alternativa elegida y alternativas descartadas

**Elegida (C1): doble fuente falsa.** La Home pinta dos cosas que *parecen* selección y ninguna es el foco:
(a) relleno de identidad de panel en el slot 7 (B1) y (b) borde de diseño del mini player (B3); y el indicador real
de foco (aro 2 dp / relleno 0.10 / tinta `accentBright`) está **inerte por orden de modificadores** (B2).
Es la única hipótesis que explica simultáneamente (i) que el relleno no se mueva al mover el foco, (ii) que el foco
real sí se mueva (UI Automator lo reporta) y (iii) que haya dos marcas a la vez sin ninguna sobre el nodo enfocado.

| Alternativa | Veredicto | Razón medida |
|---|---|---|
| C2 "El nodo que recibe `focusRequester` no es el que observa `onFocusChanged`" | **DESCARTADA** | Es el mismo nodo: `focusRequester` precede al `focusable` en la misma cadena (`:602-603`, `:791-792`, `:946-947`) y el dump marca `focused="true"` exactamente sobre el nodo semántico del tile (`uhd_home_live`). El desajuste no es de nodo sino de *estado dibujado*: el `focusable` está en la cadena, el `onFocusChanged` mira hacia el lado equivocado (B2). |
| C3 "Estado compartido / `remember` hoisteado entre slots" | **DESCARTADA** | Cada `RailItem`/tile tiene su propio `remember` dentro de su composición (`:585`, `:781`, `:936`, y también `:1214`, `:1673`); además todo el bloque va bajo `key(focusEpoch)` (`:288`, `:320`), que recrea el estado al cambiar la época. El único estado compartido (`focusedHomeId`, `:163`) **no alimenta ninguna pintura** (barrido de lecturas). |
| C4 "Orden `focusable` antes/después de `focusRequester`" | **DESCARTADA como causa** | El `focusRequester` está en la posición correcta (antes del `focusable`, `:602-603`) y el foco real llega al nodo. El orden que sí está invertido es el de `onFocusChanged`. |
| C5 "Doble dibujo sobre el mismo nodo (relleno + contorno)" | **DESCARTADA** | El relleno del slot 7 se pinta en el `Box` padre del slot (`:586-596`) y el contorno en `MiniPlaying` (`:994`), que es otro composable en otra rama del layout (`:336-342`). No son dos capas del mismo nodo. |
| C6 "Estado que no se limpia al perder foco" | **PARCIAL, mal formulada** | No hay nada que limpiar: `selected` se **recalcula** desde `panel` en cada recomposición y vale `true` por construcción. El defecto no es un `false` que falta, es un `true` estructural en la fuente equivocada. |
| C7 "El `focusTarget()` del contenedor roba el foco inicial" | **DESCARTADA** | `focusTarget()` no es focusable (comentario del propio código `:258-259`); el dump muestra el foco en `uhd_home_live`, no en el contenedor. |
| C8 "Falta de repintado / recomposición" | **DESCARTADA** | El glifo del slot 7 sí se repinta en `accentBright` y el reloj se actualiza cada segundo en los mismos frames; el problema es la fuente del estado, no el ciclo de composición. |

---

## D. Test discriminante (ejecutable por `device-evidence-engineer`)

### D1 — Estático, sin dispositivo: el orden de modificadores
Falla hoy, debe pasar tras el fix. Un `Select-String` con contexto demuestra el orden; el assert es mecánico:

```powershell
# 1) listar cada onFocusChanged de OriginalHome.kt con las 4 lineas previas
Select-String -Path app\src\main\kotlin\com\hfrc\ottnavigator\uhdextreme\ui\OriginalHome.kt `
  -Pattern "onFocusChanged" -Context 4,0
# ASSERT: por cada sitio, el token 'focusable(' o 'clickable(' debe aparecer DESPUES del 'onFocusChanged',
#         es decir NINGUNA linea previa al onFocusChanged puede contener focusable(/clickable(/focusTarget(.
# Estado actual (falla): :261 (focusTarget en :260), :604 (focusable en :603), :793 (:792), :948 (:947),
#                        :1230 (clickable/focusable en :1228-1229), :1681 (:1679-1680).
# Criterio de aceptacion: 0 violaciones en OriginalHome.kt.
```

Variante fuerte (JVM, sin device, requiere Gradle — dueño distinto): test de Compose
`Box(Modifier.onFocusChanged { seen = it.isFocused }.focusable())` + `requestFocus()` ⇒ `seen == true`; y el mismo
test con el orden invertido ⇒ `seen == false`. Ese par fija la semántica de la versión **y** prueba el mecanismo
(es la "intervención sobre el mecanismo" que la oposición marcó como faltante).

### D2 — Dispositivo, 13 estados: un solo indicador y pegado al foco real
Protocolo (Xiaomi TV Stick 4K, APK firmada):
1. Instalar, abrir Home, esperar 3 s.
2. Para cada uno de los 13 nodos alcanzables con DPAD (`HomeFocusPolicy.FOCUSABLE`: 7 railSlots + 6 acciones,
   `HomeFocus.kt:24`), navegar hasta él y capturar **en el mismo instante**: `uiautomator dump` + `screencap`.
3. Medir sobre el PNG del par (script de referencia: `docs/devices/xiaomi-real/t190-baseline/tools/focus_probe.py`,
   modelo de color `railSelected→#5C5D63`, `accentBright→#D7C49A`, `accent→#807663`):

```
ASSERT R1 (aro único y pegado): la caja de píxeles #D7C49A±12 fuera del rail (x>=90) es exactamente 1,
        su grosor es 2 dp (3 px a densidad 1.5, 2 px a 1.0) y su rectángulo coincide con el `bounds` del
        nodo `focused="true"` del XML del mismo par, tolerancia ±2 px por lado. 13/13 estados.
ASSERT R2 (relleno sólo en el slot enfocado): la banda #5C5D63±9 en x<90 existe si y sólo si el nodo
        enfocado es ese rail slot, y su banda y coincide con el `bounds` del slot ±3 px.
ASSERT R3 (un solo indicador): si el nodo enfocado es una acción (6 estados), la banda de relleno del rail
        debe estar AUSENTE (0 px); y el contorno de MiniPlaying (#807663) puede seguir presente sólo si
        deja de ser el único indicador visual de "Reproduciendo" (se acepta borde de diseño si y sólo si
        está declarado como tal y no coincide con ningún `focused=true`).
ASSERT R4 (Power ya no está congelado): en el estado con foco en `uhd_home_rail_slot_1` (o cualquier tile),
        el píxel del slot 7 en (x≈24·d, y≈329·d) NO es #5C5D63.
```
4. Falsación de esta auditoría: si tras corregir el orden de `onFocusChanged` (D1) el aro sigue ausente y
   `content gold px` sigue en 0, entonces **B2 queda falsificada** y la causa del aro es otra (declararlo, no
   reinterpretarlo). Si el aro aparece pero el relleno del slot 7 sigue en su sitio, B1 está confirmada y falta el
   cambio de la fuente de `selected`.

Criterio de aceptación para el fix completo (SPEC del goal): 200 movimientos DPAD, 200/200 con R1–R4, transición
80–120 ms medida entre frames consecutivos del mismo `bounds`.

---

## E. REA del OTT Navigator original — **NOT COMPUTED**

No hay APK original en el workspace. Búsqueda ejecutada y resultado exacto:

```powershell
# a) inventario completo de APK del workspace + lectura del AndroidManifest de CADA uno
$apks = Get-ChildItem <workspace> -Recurse -File -Filter *.apk      # -> 41
#    se abre AndroidManifest.xml de cada APK y se busca 'scillarium' (ASCII y UTF-16) y
#    'com.hfrc.ottnavigator.uhdextreme'
#    RESULTADO MEDIDO: total=41  ours=41  original_scillarium=0  desconocido=0
#    desglose: 26 en app\port\tools\rea0\frozen, 6 en app\port\dist, 2 en app\port\dist\debug,
#              6 en app\port\app\build\outputs\apk\base\{debug,release}, 1 en
#              app\port\docs\coordination\deepseek\DS-06-20261212\frozen
# b) busqueda por nombre en TODO el workspace:
Get-ChildItem -Recurse -File | Where-Object { $_.Name -match "scillarium|407d4cbb|1\.7\.6\.1" }
#    -> SIN RESULTADOS
# c) rutas que la tarea ordeno revisar:
#    capture\        -> 1 archivo (README.md)          NO APK
#    pinned\         -> 1 archivo (play.log)            NO APK
#    reference\      -> 0 archivos                      NO APK
#    tools\rea0\frozen\ -> 26 APK, 41/41 verificados como com.hfrc...  NO APK ORIGINAL
#    artifacts\      -> 9 archivos (md/json/png/cjs)    NO APK
```

Identidad conocida del original, sólo como referencia documental (no como artefacto disponible):
`docs/coordination/deepseek/REA-0-EVIDENCE-MANIFEST.md:4` cita `APK oficial: 407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570`.

Por tanto: **la semántica del original a nivel de código es NOT COMPUTED** (razón: APK ausente; sin él no hay
`open_binary`/`jadx`/`search_strings` que ejecutar y no se inventa).

Lo único adyacente y **de nivel UI, no de código**, que sí existe: dumps del original corriendo en ott33.
Ejemplo textual de `docs/devices/emulator-ott33/t62-settings/01_settings_index.xml`:

```
resource-id="studio.scillarium.ottnavigator:id/menu_item_holder" class="android.widget.LinearLayout"
clickable="true" focusable="true" focused="true" bounds="[700,48][1266,93]"
(la fila siguiente, misma id, focused="false")
```

Lectura honesta de ese artefacto: en el original la fila es un `View` real y **el foco del sistema Android es el
único dueño del estado** (`focused` se mueve de fila en fila). Cómo lo pinta (selector/drawable) es **NOT COMPUTED**.
Es exactamente el invariante que el goal de T190 pide restablecer en Compose: una sola fuente de verdad.

---

## F. Qué debe cambiar `compose-focus-engineer` (archivos y líneas, con la razón)

Ordenados por impacto. **No se toca geometría** (`HomeLayout.kt`, `HomeVisualSpec.kt` quedan intactos) ni las 38
etiquetas (`HomeTags.kt`) ni la política DPAD (`HomeFocusPolicy`), que son correctas y están cubiertas por
`HomeFocusTest` (6 tests, política pura).

1. `OriginalHome.kt:600-607` (**RailItem**), `:791-797` (**PrimaryActionTile**), `:946-952` (**SecondaryActionTile**),
   `:1228-1230` (**ReproductorRowView**), `:1679-1681` (**Controles**), `:260-266` (**contenedor**) —
   **mover `.onFocusChanged { … }` antes** de `.focusable()` / `.clickable()` / `.focusTarget()` en la cadena.
   Razón: B2 (Compose 1.6.8 sólo entrega el estado al evento que está *por encima* del focus target; hoy esos 6
   sitios reciben `Inactive` y su `focused` local nunca pasa a `true`). Es el cambio que enciende el aro 2 dp,
   el relleno 0.10 y la tinta `accentBright` del rail.
2. `OriginalHome.kt:289-295` + `:499` + `:509` + `:590-596` — **desacoplar la pintura de `selected`**.
   La identidad de panel (`panel == HomePanel.HOME → slot 7`) no puede compartir el mismo canal visual que el foco.
   Opciones válidas: (a) pintar el panel actual con un acento distinto y no competitivo (p.ej. barra de 1-2 px en el
   borde del rail o el icono de cabecera), nunca un relleno de tarjeta; o (b) si el diseño exige que el slot del
   panel actual se vea marcado, que sea un elemento que se apague al mover el foco. Razón: B1 + §B "doble indicador".
3. `OriginalHome.kt:988-1003` (**MiniPlaying**) — decidir explícitamente una de dos: (a) sacarlo del grafo de foco
   (quitar `.clickable` y dar la entrada por otra vía), o (b) darle `FocusRequester` + entrada en
   `HomeFocusPolicy.FOCUSABLE` + aro de foco real. En ambos casos, **el borde `border(1.dp, accent)` de `:994`
   debe dejar de ser un contorno ambiguo** (es el "contorno en Reproduciendo" de la foto). Razón: B3.
4. `OriginalHome.kt:1351` y `:2041` — `focused` jamás asignado: o se conecta a un `onFocusChanged` correctamente
   ordenado, o se elimina el estado muerto. Razón: B5 (hoy la rama `focused` es inalcanzable; `selected` de Ajustes
   sólo cambia al hacer click, no al navegar con DPAD → fila "seleccionada" no es la fila enfocada).
5. `OriginalHome.kt:162` (`selectedRail`) — eliminar (no se lee) o usarlo como la marca de panel de (2). Razón: B5.
6. `OriginalHome.kt:174-182` (`requestHomeFocus`) — el foco real debe ser la **única** fuente: no escribir
   `focusedHomeId` antes de saber si `requestFocus` tuvo efecto; derivar el id del `onFocusChanged(isFocused=true)`
   y limpiarlo en `isFocused=false`. Razón: B4 (divergencia lógica↔real sin reconciliación).
7. Transición 80–120 ms: al encender el aro (§F1), animarlo con `animateColorAsState`/`animateFloatAsState` sobre el
   **estado de foco real** (p. ej. 100 ms `tween`), no sobre `selected`. Razón: el goal exige transición y hoy no
   existe ninguna (el relleno del rail no tiene animación: `:590` es un `Color` directo).
8. No tocar: `HomeLayout.kt`, `HomeVisualSpec.kt` (geometría e ink medidos), `HomeTags.kt` (contrato de 38 etiquetas,
   `init` con `require`), `HomeFocusPolicy` (política DPAD verificada por 6 tests).

Invariante de aceptación del fix: en cualquier frame, **como máximo un** indicador visual de foco, y su rectángulo
coincide con el `bounds` del nodo `focused="true"` del dump simultáneo (D2, R1–R4).

---

## G. NO COMPUTADO (con razón) y limitaciones

| Ítem | Estado | Razón |
|---|---|---|
| Semántica de foco del APK original (código) | **NOT COMPUTED** | APK `studio.scillarium.ottnavigator` 1.7.6.1 ausente del workspace (§E). Sin artefacto no hay `open_binary`/`jadx`. No se inventa. |
| Aro tras el fix (que el cambio de orden lo encienda) | **NOT COMPUTED** | Requiere recompilar e instalar (Gradle/emulador tienen dueño distinto, AGENTS.md regla 3). Es la prueba D2 / "intervención sobre el mecanismo" que la oposición declaró faltante. |
| Secuencia exacta de callbacks de Compose (¿un `Inactive` y nunca más, o ninguno?) | **NOT COMPUTED** | No se instrumentó el runtime. El observable medido es el mismo en ambos casos: `focused` nunca pasa a `true`. Se declara como desconocido, **no como cero**. |
| 3840×2160 y densidades ≠ 1.0/1.5 | **NOT COMPUTED** | Los artefactos medidos son 1280×900 (emulador) y 1920×1080 (Xiaomi). Las fórmulas de `HomeLayout` son lineales, pero no se midió 4K. |
| 200 movimientos DPAD | **NOT COMPUTED** | Corresponde a `device-evidence-engineer` (protocolo D2). |
| Borde de mini player en capturas con `playbackActive=false` | **NOT COMPUTED** | Sólo hay captura con reproducción activa; el código (`:336`) dice que el bloque no se compone sin `playbackActive`. |

**Nota de etiqueta:** los ítems de esta tabla son *desconocidos*, no 0. En particular "0 píxeles dorados fuera del
rail" es una medición de un instrumento que sí detecta ese color en otros 122-158 píxeles del mismo frame; no es una
ausencia sin control.

---

## H. Resumen de una línea

Power queda resaltado **porque su relleno se deriva de `panel == HOME` y no del foco** (`OriginalHome.kt:509,590-596`),
"Reproduciendo" muestra contorno **porque su borde es una constante de diseño** (`:994`), y el foco real no dibuja
nada **porque los `onFocusChanged` del Home están al otro lado del `focusable`** (`:261,604,793,948,1230,1681`):
tres hechos medidos, ninguno de los cuales es un indicador de foco.
