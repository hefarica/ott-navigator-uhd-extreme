# T190-FOCUS · t17 — Auditoría de paridad UI: port vs OTT Navigator 1.6.9.4

| Campo | Valor |
|---|---|
| Tarea | `t17` — ¿todas las UI del port son iguales al original? ¿cuáles sí y cuáles no? |
| Autor | `rea-focus-auditor` (attempt `648619fb-1251-4589-b40c-440a85e14f80`) |
| Fecha | 2026-12-13 03:55 -05:00 |
| Original | `C:\Users\HFRC\Downloads\ott-navigator-1-6-9-4.apk`, sha256 `bd509c0cb24b32deaae19c311b5537f60d5eb4c853163829f625a13d997d6854`, 74 121 056 B, `studio.scillarium.ottnavigator` 1.6.9.4 / 23072804 |
| Port | `app/port` rama `fix/playback`, `app/src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/ui/` |
| Herramienta | `aapt2.exe` de build-tools 36.0.0 (`dump resources` / `dump xmltree`); lecturas del port con `read`/`Select-String` |
| Alcance | Medición estática. **No se modificó código del port**; el APK no se publica ni se copia fuera de `%TEMP%` |

Comandos usados (reproducibles tal cual):

```powershell
$aapt2="C:\Users\HFRC\AppData\Local\Android\Sdk\build-tools\36.0.0\aapt2.exe"
& $aapt2 dump resources ott-navigator-1-6-9-4.apk > resources.txt
& $aapt2 dump xmltree --file res/layout/<nombre>.xml ott-navigator-1-6-9-4.apk
```

## RESPUESTA CORTA A LA PREGUNTA DEL OPERADOR

**No: ninguna de las 16 superficies del port tiene paridad verificada con el original.**
De 16 superficies auditadas: **0 PARIDAD · 10 PARCIAL · 4 NO_PARECIDO · 2 NO_COMPARADO**, y además
hay **~25 superficies del original que el port no tiene** (`FALTA_EN_PORT`).
Sólo la Home fue construida contra un contrato medido y aun así tiene deltas medibles (tile 120 vs 128 dp,
fondo de rail y color de foco distintos, esquinas 0 vs 2 dp). Los demás paneles son reconstrucciones
funcionales con lenguaje visual propio (paleta blanco-alpha + acentos mint/blue + bordes de 1 dp),
que no proviene del APK original.

---

## 1. TABLA ÚNICA POR SUPERFICIE DEL PORT (16 filas, cobertura completa)

Leyenda de veredicto: **PARIDAD** = coincide en geometría, color, tipografía y estructura · **PARCIAL** = misma
función, deltas medidos en al menos un eje · **NO_PARECIDO** = estructura y lenguaje visual distintos ·
**NO_COMPARADO** = no se pudo establecer el equivalente · **FALTA_EN_PORT** = existe en el original y no en el port.

| # | Superficie del port (file:line) | Equivalente original | Evidencia del original (res/ + id/dimens/color) | Evidencia del port | Deltas medidos | Veredicto | Razón |
|---|---|---|---|---|---|---|---|
| 1 | **Home** `OriginalHome.kt:159-414`; rail `:475-519` + `:572-636`; tiles `:734-831`; fila inferior `:889-986`; reloj `:639-731`; fondo `:423-472` | `res/layout/main_screen.xml` + `res/layout/menu_button_small.xml` + `res/layout/launcher_item.xml` + `res/layout/launcher_item_btm.xml` | Rail: `VerticalGridView` id `0x7f0b0b2a`, `layout_width=@dimen/menu_item_width`=48 dp, `padding=4dp`, contenedor `0x7f0b0b2b` `bg=?attr/bg_dark` alpha 0.9. Slot: `menu_button_small` alto 48 dp, `bg=@drawable/selector_menu` (`0x7f0802d6`), icono `MaterialIconView` 36×36 dp alpha 0.7, `materialIconSize=24 dp`. Tile: `launcher_item` **128 dp** de ancho, padding 4/12 dp, `bg=selector_menu`, icono 72 dp alpha 0.7 + `ChannelIconView` 64 dp alpha 0.8, título 17 sp (`?font_large`) `marginTop=76 dp` `textScaleX=0.95`. Fila inferior: `launcher_item_btm` **96 dp**, icono **32 dp**, label **13 sp** (`?font_small`) alpha 0.6. Reloj/fecha: 2×`OutlineTextView` `ts=?font_huge`=**22 sp** `tc=?fg_normal`, pad 2 dp. Fondo: `SimpleDraweeView` (Fresco) `0x7f0b00b5` + raíz `bg=@drawable/back` = PNG `res/drawable-xhdpi-v4/back.png` (`0x7f080059`) | Rail 48 dp (`HomeLayout.kt:31`), slot 38×48 (`:32-33`), icono 36 (`:34`), `rail=0xE635363D` (`OriginalHome.kt:104`), `railSelected=0x33FFFFFF` (`:105`), panel `0xF0171919` (`:106`), `text=0xFFF2F0EA` (`:110`), `dim=0xFFAAA79E` (`:111`), tile 120×139 (`HomeLayout.kt:53-54`), icono 72 (`:55`), label 20 sp (`:58`), secundario 88×70 (`:65-66`), icono 38 (`:67`), label 15 sp (`:70`), reloj 32×0.69=22,08 sp (`HomeVisualSpec.kt:19,45`), fecha 22+2=24 sp (`:22,47`), fondo = `Canvas` pintado (`OriginalHome.kt:423-472`) | Rail/slot alto 48 dp ✔ y icono 36 dp ✔; **tile 120 vs 128 dp (−8)**, **secundario 88×70 vs 96×wrap**, **icono secundario 38 vs 32 dp (+6)**, **label secundaria 15 vs 13 sp (+2)**, **label primaria 20 vs 17 sp (+3)**, **fecha 24 vs 22 sp (+2)**, **radio de esquina 0 vs 2 dp**, **fondo de rail `#E635363D` vs `?bg_dark` #FF202020**, **relleno de foco `#33FFFFFF` vs `?bg_light` #FFA0A0A0**, **texto `#FFF2F0EA` vs `?fg_normal` #FFF0F0F0**, **fondo pintado vs Fresco + drawable `back`** | **PARCIAL** | Coincide la geometría del rail y los iconos; divergen tile, fila inferior, tipografías secundarias, radios, paleta y el mecanismo del fondo. Es la superficie con más paridad del port y aun así no llega a PARIDAD |
| 2 | **Live** `OriginalHome.kt:1008-1099` | `res/layout/live_screen.xml` (contenedor) + filas `res/layout/d_list_item.xml` | `live_screen`: FrameLayout > `studio.scillarium.ottnavigator.ui.views.ListWDesc` id `0x7f0b07a1` a pantalla completa (lista construida en código, 2 elementos en el XML). Fila `d_list_item`: `bg=@drawable/selector_menu`, padding 8/2 dp, icono 42 dp alpha 0.8, título **17 sp** `?fg_normal`, subtítulo **15 sp** `?fg_highlight` | `LivePanel` = `Column` 330 dp con `padding(start=56.dp)` (`:1022-1030`), `PanelHeader` 44 dp (`:2002-2032`), `PanelRow` alto 36 dp (`:2045`), icono 16 sp (`:2061`), label 15 sp (`:2066`), `PanelRow` no enfocable (`focused` jamás asignado, `:2041`) | Contenedor: 330 dp fijo vs pantalla completa; header 44 dp propio (el original no tiene header en `live_screen`); fila 36 dp vs altura wrap del original; título 15 vs 17 sp; **sin subtítulo `?fg_highlight`**; icono 16 sp vs 42 dp; **fila no enfocable** (el original sí: `selector_menu`) | **PARCIAL** | Misma función (lista de canales) y misma fila base (`d_list_item`), pero contenedor, tipografía, icono y estados de foco no coinciden. La estructura del original no es comparable 1:1 porque delega en `ListWDesc` (clase propia) |
| 3 | **Guide** `OriginalHome.kt:1441-1491` | `res/layout/tvg_screen_rc.xml` + `res/layout/tv_guide_item.xml` (+ `tv_guide_item_epg`) | `tvg_screen_rc`: 30 elementos · scrim `#FF000000` alpha 0.2 · 4× `MaterialIconView` 42×36 dp alpha 0.4 `bg=@drawable/selector_oval` · label 180×36 dp `bg=selector_menu` **15 sp** `?fg_highlight` · contenedor `bg=?bg_dark` alpha 0.9 con título **13 sp** y **13 `include`** de widgets · 2 vistas divisoras `?fg_highlight` alpha 0.075/0.35 · `ShowDescriptionViewHor` **120 dp** de alto. `tv_guide_item`: icono 36 dp + título 15 sp + `RecyclerView bg=?bg_dark` (rejilla EPG) | `GuidePanel` = `PanelHeader` + un `BasicText` y `LazyColumn` de `PanelRow` (`:1450-1489`), fila 36 dp, label 15 sp | **Estructura**: el original es rejilla EPG con cabecera de tiempos, divisores y panel de descripción de 120 dp; el port es una lista de textos. **Sin** rejilla, **sin** descripción, **sin** scrim, **sin** iconos, **sin** `?fg_highlight` | **NO_PARECIDO** | No comparten estructura ni lenguaje visual: el port no tiene rejilla EPG ni panel de descripción; el original no tiene "PanelHeader" |
| 4 | **Library** `OriginalHome.kt:1556-1577` | `res/layout/vod_screen.xml` + `vod_screen_item*.xml` + `vod_screen_dir_item.xml` | `vod_screen`: 22 elementos · `SimpleDraweeView` fondo alpha 0.8 · barra **48 dp** `bg=@drawable/bg_rounded_dark_l` · iconos 42 dp alpha 0.6 · `VerticalGridOttView` · `HorizontalGridView` + `VerticalGridOttView` con alturas de dimens · `ShowDescriptionViewVodGallery` · `ShowDescriptionView` **260 dp** · `VerticalGridView` **200 dp** | `LibraryPanel` = header + una `Row` con 3 `BasicText` ("Todo/Favoritos/Carpetas", 15 sp) + un mensaje "Sin contenido VOD cargado" (`:1565-1574`) | Sin rejilla, sin carátulas, sin descripción, sin barra de 48 dp. El port muestra 3 etiquetas y un texto; el original 22 elementos con 2 rejillas y 2 paneles de descripción | **NO_PARECIDO** | La Biblioteca del port no es una pantalla de VOD: es un stub funcional. No hay nada que compare geometría o color |
| 5 | **Radio** `OriginalHome.kt:1580-1626` | **AUSENTE** como layout: el original sirve radio con `live_screen.xml` filtrado por categoría (no hay `radio_*.xml` entre los 222 layouts) | — (no existe recurso dedicado) | `RadioPanel` = columna 420 dp + header + 3 etiquetas + `LazyColumn` de `PanelRow` (`:1590-1623`) | No comparable: no hay superficie de radio propia en el original | **NO_COMPARADO** | Sin equivalente identificable. Declarar AUSENTE es más honesto que forzar el layout de Live |
| 6 | **Search** `OriginalHome.kt:1494-1553` | `res/layout/d_search.xml` + `d_search_item.xml` + `search_section_item.xml` + `d_search_browser.xml` | `d_search`: raíz `bg=#AA000000` (overlay translúcido) · barra 48 dp `bg=bg_rounded_dark_l` · 3× `MaterialIconView` 42 dp · `EditText bg=@drawable/bg_edit_text` **13 sp** (`?font_small`) · `ShowDescriptionView` · `OutlineTextView bg=bg_rounded_box_s` 15 sp · **6 `include` de 84 dp** (filtros) · `VerticalGridOttView` de resultados · `IconView` 42 dp | `SearchPanel`: caja a pantalla completa con `padding(start=56.dp)`, `BasicTextField` con `bg=panelHeader` + `border(1.dp, line)` **20 sp** (`:1519-1531`), resultados en `LazyColumn` de `PanelRow` | Campo **20 vs 13 sp**; fondo **opaco vs overlay `#AA000000`**; **sin chips de 84 dp**; resultados **lista vs rejilla**; **sin** `ShowDescriptionView`; borde 1 dp vs `bg_rounded_box_s` (marco por capas) | **PARCIAL** | Misma idea (campo + resultados) pero con otro contenedor, otro tamaño de texto y sin filtros ni rejilla |
| 7 | **Settings** `OriginalHome.kt:1269-1347` (+ `SettingsRowView:1350-1403`) | `res/layout/player_menu_item_row.xml` / `player_menu_item_cell.xml` (id `menu_item_holder` `0x7f0b0816`) — evidencia cruzada: el dump del original en `docs/devices/emulator-ott33/t62-settings/01_settings_index.xml` muestra filas `studio.scillarium.ottnavigator:id/menu_item_holder` (LinearLayout, `clickable=true focusable=true focused=true`, bounds `[700,48][1266,93]`) | Fila: `bg=@drawable/item_bg_selector` (foco → `bg_rounded_light` `?bg_light` #FFA0A0A0 radio 2 dp; normal → `?bg_normal` #FF606060), padding 2 dp, icono `ChannelIconView` 32 dp alpha 0.8, título **12/13 sp** (`?font_tiny`/`?font_small`) `?fg_normal` `textScaleX=0.9`, detalle **12 sp** `textScaleX=0.8`; celda 96×96 dp | `LazyColumn` de 14 filas (`:1277-1292`), `SettingsRowView` alto 36/44 dp, `padding(start=240.dp)`, título **17 sp**, icono = glifo 19 sp, `selected` por igualdad de etiqueta (`:1327`), **`focused` jamás asignado** (`:1351`) → fila no enfocable | Alto 36/44 vs 96 dp (celda) o wrap (fila); título **17 vs 12/13 sp**; icono **glifo 19 sp vs `ChannelIconView` 32 dp**; **sin `item_bg_selector`** (fondo `OriginalLook.accent` al seleccionar); **sin estado de foco**; padding 240 px fijo vs 2 dp | **PARCIAL** | Misma función y mismo tipo de lista, pero la fila no comparte altura, tipografía, icono ni tratamiento de foco. El mapeo a `player_menu_item_row` está sostenido por el id `menu_item_holder` del dump, no por el nombre del layout |
| 8 | **Reproductor** `OriginalHome.kt:1104-1203` (+ `ReproductorRowView:1206-1266`) | misma familia `res/layout/player_menu_item_row.xml` (filas de ajustes del reproductor; id `menu_item_holder`) | igual que la fila 7 | `LazyColumn` de filas con label + valor, alto 36/46 dp, título 16 sp, valor 13 sp, `selected=false` fijo (`:1181`), `focused` muerto (`:1214`) | Igual que la fila 7 (alto, tipografía, icono, foco) + **sin icono** + **sin `?fg_highlight`** | **PARCIAL** | Reconstrucción funcional del árbol de ajustes; la fila no replica la del original |
| 9 | **General** `OriginalHome.kt:1792-1809` → `InfoPanel:1838-1913` | filas de ajustes del original (`player_menu_item_row.xml`) | igual que la fila 7 | `InfoPanel`: `LazyColumn` de filas 46 dp con label 16 sp + subtítulo 11 sp + valor 13 sp; **ninguna fila es enfocable ni clicable** (`:1882-1909` no usa `clickable`/`focusable`) | Sin foco, sin icono, sin `item_bg_selector`; label 16 vs 12/13 sp; subtítulo 11 vs 12 sp | **PARCIAL** | Mismo contenido informativo, tratamiento de fila distinto y no navegable |
| 10 | **ProviderData** `OriginalHome.kt:1759-1789` → `InfoPanel` | filas de ajustes del original | igual que la fila 7 | idéntico a la fila 9; valores calculados desde `AppUiState` | idénticos a la fila 9 | **PARCIAL** | Igual razón que General |
| 11 | **Controles** `OriginalHome.kt:1629-1756` | **NO IDENTIFICADO**. `res/layout/one_hand_control_widget.xml` es el HUD en pantalla (6× `IconView` 48 dp alpha 0.8 sobre `bg_rounded_dark_l`), no el editor de mapeo | `one_hand_control_widget`: 9 elementos, `ConstraintLayout bg=bg_rounded_dark_l` pad 8 dp, iconos 48 dp | `ControlsPanel` = índice de 2 páginas + filas header/dato (`:1671-1752`), fila 52/36/46 dp, texto 17/16/12 sp | No hay equivalente: el HUD del original no es una pantalla de ajustes | **NO_COMPARADO** | No se localizó el layout del editor de controles; compararlo con el HUD sería falso |
| 12 | **Provider** `OriginalHome.kt:1408-1436` → `IngestScreen` | `res/layout/providers_screen.xml` + `provider_edit.xml` (29 elementos, 22 `textSize`, `ScrollView`) + `provider_item.xml` | `providers_screen`: barra de iconos (`IconView` 60×40 y 40×40 `bg=selector_menu` alpha 0.6 pad 8 dp) + `Button bg=selector_menu` 15 sp + `ListView` + texto 12 sp alpha 0.8. `provider_edit`: formulario en `ScrollView` con 22 textos y 15 fondos | `ProviderPanel` = header 44 dp + `IngestScreen` a pantalla completa (`:1409-1435`) | El original separa **lista** (`providers_screen`) y **formulario** (`provider_edit`); el port muestra el formulario + 3 paneles siempre. Sin barra de iconos, sin `ListView`, sin `bg_rounded_dark_l` | **PARCIAL** | Misma función (gestionar proveedor), estructura distinta |
| 13 | **About** `OriginalHome.kt:1812-1827` → `InfoPanel` | filas de ajustes del original | igual que la fila 7 | idéntico a las filas 9/10 | idénticos a la fila 9 | **PARCIAL** | Igual razón que General |
| 14 | **Player** `OriginalHome.kt:1918-1997` | `res/layout/player_layer_overlay_view.xml` + `manual_seek_widget.xml` + `long_hud_info.xml` + `channel_info_quickswitch.xml` + `epg_info_widget.xml` + `net_speed_widget.xml` + `number_input4_widget.xml` + `reposition_widget.xml` + `surface_view.xml`/`texture_view.xml`/`vlc_video_layout.xml` | `player_layer_overlay_view`: `HudInfoView` id `0x7f0b06b1` a pantalla completa + `OutlineTextView` 17 sp/40 dp + 2× `VerticalSeekBar` 100 dp + `StackedIconView bg=bg_rounded_1bl`. `manual_seek_widget`: `GridLayout bg=?bg_dark` con 6 etiquetas 15 sp `?fg_normal`. HUD: 8+ widgets | `PlayerLayer`: `AndroidView(PlayerView)` + `Clock` + `Row` de 5 `BasicText` clicables ("‹ Inicio", "Play/Pausa", "Calidad", "Siguiente", nombre) con `bg=Color.Black 55%` (`:1952-1995`) | **Ningún HUD** (ni seek, ni info, ni quickswitch, ni net speed, ni número); los controles son 5 textos con fondo negro 55%; el original tiene `VerticalSeekBar`, `HudInfoView` y 8 overlays; tipografía 14-15 sp vs 17 sp | **NO_PARECIDO** | El reproductor del port es un `PlayerView` con una fila de botones; el original es un HUD multicapa. Es la brecha estructural más grande después de Guide/Library |
| 15 | **IngestScreen** `IngestScreen.kt:60-102` (`PanelForm:107`, `ExternalPlaylistForm:175`, `CategoriesPane:270`, `StreamsPane:291`, `EpgPane:474`) | `res/layout/provider_edit.xml` (formulario) + `d_list_browser.xml` (listas) | `provider_edit`: `ScrollView`, **29 elementos, 22 `textSize`, 15 `background`**; `d_list_browser`: `selector_menu` en raíz, `bg_rounded_box_s` | `IngestScreen` = `Column` con `padding(horizontal=20.dp, vertical=8.dp)`, `PanelForm` + 3 paneles con pesos 0.27/0.39/0.34 (`:77-79`), textos 9-13 sp, `Palette` = blanco-alpha 6/18/92/48 % + mint/blue (`UhdApp.kt:580-590`) | Formulario: 22 `textSize` del original vs ~10 campos del port; layout `ScrollView` vs `Column` con 3 paneles; color de texto `#FFF0F0F0` (original) vs blanco 92 %; **tipografías 9-13 sp** vs 15/13/12/11 del original | **PARCIAL** | Es la superficie más completa del port en función (form + categorías + canales + EPG) pero su estructura y tipografía son propias; el original separa formulario y navegador |
| 16 | **UhdApp** `UhdApp.kt:79-83` | **AUSENTE**: el original no tiene shell con pestañas (`Header`/`TabRow`/`PlayerScreen`/`SettingsScreen` son código muerto del port: `UhdApp()` sólo llama a `OriginalHome`) | — | `Header:88-128`, `TabRow:141-179`, `PlayerScreen:180-267`, `SettingsScreen:281-325`, `SettingRow:326-394` no se renderizan | No comparable: no existe la superficie | **NO_PARECIDO** | El "UhdApp" del port no llega a pantalla; el original no tiene pestañas. Se declara además que ese código es inerte hoy |

**Recuento de veredictos:** PARIDAD **0** · PARCIAL **10** · NO_PARECIDO **4** (Guide, Library, Player, UhdApp) · NO_COMPARADO **2** (Radio, Controles) · FALTA_EN_PORT **~25** (§3).

---

## 2. MEDIDAS GLOBALES: color, tipografía, radios, estructura

### 2.1 Paleta

| Concepto | Original (AppTheme, `res/values` del APK) | Port (file:line) | Veredicto |
|---|---|---|---|
| Fondo de panel / rail | `?attr/bg_dark` = **#FF202020** (rail al 90 % → #E6202020); panel = `bg_rounded_dark_l` radio 6 dp solid `?bg_dark` | rail `#E635363D` (`OriginalHome.kt:104`), panel `#F0171919` (`:106`), panelHeader `#FF121316` (`:107`) | **NO_PARECIDO** — Δ hue (gris azulado vs neutro) y Δ alpha |
| Texto normal | `?attr/fg_normal` = **#FFF0F0F0** | `text = #FFF2F0EA` (`:110`); paneles: `White 92%` (`UhdApp.kt:588`) | **PARCIAL** — Δ (2,0,−6) en Home; en paneles cambia el mecanismo (alpha vs color sólido) |
| Texto secundario | no hay attr "dim": el original usa `?fg_normal` con `alpha` 0.6-0.9 en cada vista (medido en `launcher_item_btm` alpha 0.6, `d_list_item` alpha 0.8-0.9) | `dim = #FFAAA79E` (`:111`), `White 48%` (`UhdApp.kt:589`) | **NO_PARECIDO** — el original no tiene color "dim": usa alpha sobre `fg_normal` |
| Acento / selección | `?attr/fg_highlight` = **#FFB0D0FF** (azul hielo); relleno de foco `?bg_light` = **#FFA0A0A0** | `accent = #FF807663` (tan), `accentBright = #FFD7C49A` (crema) (`:108-109`); paneles: mint/blue de `Mechanics.Look` (`UhdApp.kt:584-585`, valores no localizados → §4) | **NO_PARECIDO** — ni el tono ni el rol coinciden |
| Relleno de foco | `selector_menu`: `state_focused/selected/pressed` → `bg_rounded_light` = rectángulo **radio 2 dp**, solid `?bg_light`, **sin borde** | `RailItem`: `railSelected #33FFFFFF` + tinta `accentBright` (`:590-596,626-630`); tiles: `border(2.dp, accentBright)` (`:797`, `:952`) | **NO_PARECIDO** — el original rellena, el port dibuja aro; radios 2 vs 0 |
| Radios de esquina | 2 dp (foco), 6 dp (paneles), 20 dp (botón cerrar) | 0 (ningún `RoundedCornerShape`/`shape` en los composables) | **NO_PARECIDO** |
| Marco de caja | `bg_rounded_box_s`: 4 capas (fill #4037474F + strokes #44000000 2 px / #6037474F 1 px / #8037474F 1 px) | `line = #22FFFFFF`, `border(1.dp, line)` | **NO_PARECIDO** |
| Iconografía | `net.steamcrafted.materialiconlib.MaterialIconView` (rail, Guide, VOD, Search) y `studio.scillarium.icon.IconView` (shell, providers) a 36/42/48/60 dp | fuente `material_icons` dibujada como texto (`OriginalHome.kt:121-147,864-886`) a 36/38/72 dp | **PARCIAL** — misma familia Material; tamaños y codepoints difieren (codepoint del original **NO COMPUTADO**, se fija en código) |

**Corrección honesta al acta previa (t131):** el original **también** usa Material Icons en el rail
(`menu_button_small.xml` → `MaterialIconView`, `materialIconSize=24 dp`), no un "set propietario".
La desviación real no es la familia de iconos sino el **tamaño** (36 dp de caja / 24 dp de glifo en el original)
y el **codepoint** (no comparable estáticamente). Queda retirada la afirmación "glifos 2/3/7 con Material Icons
en vez del set propietario" como delta de *familia*: es un delta de *glifo*.

### 2.2 Tipografía (original: `sans-serif-condensed`; port: `r.font.roboto_condensed_*`)

| Rol | Original | Port | Veredicto |
|---|---|---|---|
| Reloj | 22 sp (`?font_huge`) `?fg_normal` | 32×0.69 = 22,08 sp (`HomeVisualSpec.kt:19,45`) | **PARIDAD** |
| Fecha | 22 sp (`?font_huge`) `?fg_normal` | 22+2 = **24 sp** (`HomeVisualSpec.kt:22,47`) | **PARCIAL** (+2 sp) |
| Tile grande (label) | 17 sp (`?font_large`) `textScaleX=0.95`, 2 líneas | 20 sp (`HomeLayout.kt:58`), 2 líneas | **PARCIAL** (+3 sp) |
| Fila inferior del Home | 13 sp (`?font_small`) alpha 0.6 | 15 sp (`HomeLayout.kt:70`) | **PARCIAL** (+2 sp) |
| Título de lista (fila) | 17 sp (`d_list_item`) / 15 sp (`PanelHeader` del original no existe) | 15 sp (`:2066`), 16 sp (`:1246`) | **PARCIAL** |
| Texto de formulario | 15 sp (`?font_normal`) | 13 sp (`IngestScreen.kt:256,360`), 12 sp, 11 sp, 10 sp, 9 sp, **7 sp** (`:441`) | **NO_PARECIDO** — el port baja hasta 7 sp; el original no tiene `font_<9sp>` (mínimo `font_very_tiny` = 11 sp) |
| Escala del original | `font_huge` 22 · `font_large` 17 · `font_normal` 15 · `font_small` 13 · `font_tiny` 12 · `font_very_tiny` 11 sp | 22 · 24 · 20 · 18 · 17 · 16 · 15 · 14 · 13 · 12 · 11 · 10 · 9 · 7 sp (dispersa) | **NO_PARECIDO** — el port no usa una escala; cada composable elige tamaño |

### 2.3 Dimens del original que el port ignora o cambia

| Dimens (nombre exacto del APK) | Valor original | Uso en el port | Veredicto |
|---|---|---|---|
| `menu_item_width` | **48 dp** | rail 48 dp (`HomeLayout.kt:31`) | **PARIDAD** |
| — (alto de slot) | 48 dp (`menu_button_small` `layout_height=@dimen/menu_item_width`) | 48 dp (`HomeLayout.kt:33`) | **PARIDAD** |
| — (tile grande) | **128 dp** (`launcher_item`) | 120 dp (`HomeLayout.kt:53`) | **PARCIAL** (−8 dp) |
| — (ítem fila inferior) | **96 dp** (`launcher_item_btm`) | 88 dp (`HomeLayout.kt:65`) | **PARCIAL** (−8 dp) |
| `play_menu_cell_width` / `_height` | 96×96 dp | filas de ajustes 36/44/46 dp (`:1217`, `:1355`) | **NO_PARECIDO** |
| `padding_huge` / `large` / `normal` / `small` / `tiny` / `very_tiny` | 48 / 24 / 12 / 8 / 4 / 2 dp | 20 dp, 240 dp, 200 dp, 56 dp, 14 dp, 500 dp (valores propios) | **NO_PARECIDO** — el port no usa la escala de paddings |
| `cell_l_width` / `cell_s_width` / `cell_t_width` / `cell_xt_width` | 176 / 128 / 102 / 96 dp | 0 (no hay celdas de contenido en el port) | **FALTA_EN_PORT** |

---

## 3. SUPERFICIES DEL ORIGINAL QUE EL PORT NO TIENE (FALTA_EN_PORT)

Se listan con su `res/layout` y, donde se midió, su id raíz. **Ninguna tiene contraparte en el port.**

| Layout del original | Contenido medido (resumen) | Superficie que falta |
|---|---|---|
| `res/layout/palette_select.xml` | `VerticalGridView` id `0x7f0b0955` 320 dp `bg=?bg_dark` + `LinearLayout` 200 dp `bg=@drawable/gradient_0_1` (`0x7f080112`) con 5 etiquetas 15 sp | Selector de estilo visual (83 paletas) |
| `res/layout/palette_item.xml` | ítem del selector de paleta | idem |
| `res/layout/wallpaper_select.xml` | `VerticalGridView` id `0x7f0b0d7f` **412 dp** `bg=?bg_dark` pad 24 dp | Selector de fondo de pantalla |
| `res/layout/cell_wallpaper.xml` | celda de fondo | idem |
| `res/layout/manage_screen.xml` | `ConstraintLayout bg=?bg_dark` + `MaterialIconView` 60×40 + label 13 sp `?fg_highlight` + `ListView` 320 dp | Gestión (importar/exportar/limpiar) |
| `res/layout/studio_screen.xml` | raíz `#FF000000` + `TextView` 13 sp + `FrameLayout` 711×400 dp + `FrameLayout` full | "Studio" (editor) |
| `res/layout/studio_screen_video.xml` | variante de Studio | idem |
| `res/layout/providers_screen.xml` / `_vertical` | iconos `IconView` 60×40 y 40×40 + `Button` 15 sp + `ListView` + texto 12 sp | Lista de proveedores (el port sólo tiene el formulario) |
| `res/layout/provider_edit.xml` / `_vertical` | `ScrollView` 29 elementos · **22 `textSize`** · 15 fondos | Formulario completo de proveedor |
| `res/layout/provider_item.xml` | ítem de proveedor | idem |
| `res/layout/tvg_screen_touch.xml` | guía EPG táctil | Guía táctil |
| `res/layout/vod_play_screen.xml` | pantalla de reproducción VOD | Pantalla de play VOD |
| `res/layout/vod_screen_dir_item.xml`, `vod_screen_item.xml`, `_h`, `_list`, `_small`, `_vert` | ítems de VOD | idem |
| `res/layout/d_search_browser.xml`, `search_section_item.xml` | navegador de búsqueda + sección | Búsqueda por secciones |
| `res/layout/w_qr.xml` | widget QR | Emparejamiento por QR |
| `res/layout/channel_info_quickswitch.xml` / `_other` | zapping rápido (11 elementos, 2 textos) | Quickswitch de canal |
| `res/layout/reposition_widget.xml` / `_vertical` | overlay de reposicionamiento (12 elementos, 7 fondos) | Ajuste de posición de imagen |
| `res/layout/one_hand_control_widget.xml` | HUD de control a una mano: 6× `IconView` 48 dp alpha 0.8 | Control en pantalla |
| `res/layout/player_menu_widget.xml` | 4 grids (`HorizontalGridView` 0x7f0b09c1/09c2/09c3 + `VerticalGridView` 0x7f0b09c4) con alturas de dimens | Menú del reproductor |
| `res/layout/manual_seek_widget.xml` | `GridLayout bg=?bg_dark` con 6 etiquetas 15 sp | Seek manual |
| `res/layout/long_hud_info.xml` | HUD largo (7 elementos, 4 textos) | Info extendida en pantalla |
| `res/layout/number_input4_widget.xml` | entrada numérica 4 dígitos (10 elementos) | Entrada numérica |
| `res/layout/text_status_widget.xml` / `_vert`, `net_speed_widget.xml`, `epg_info_widget.xml` | widgets de estado/velocidad/EPG | HUD del player |
| `res/layout/custom_dialog.xml`, `dlg_text_input.xml`, `bottom_sheet_grid.xml`/`_l`/`_vertical` | diálogo base, entrada de texto, hojas inferiores | Diálogos y hojas |
| `res/layout/surface_view.xml` / `texture_view.xml` / `vlc_video_layout.xml` | rutas de vídeo (Surface/Texture/VLC) | El port usa `PlayerView` de Media3 (`OriginalHome.kt:1921-1934`) |
| `res/layout/menu_button_small_vertical.xml`, `launcher_item_vertical.xml` | variantes de orientación del Home | Home en orientación vertical |
| `res/layout/tv_guide_item_epg.xml`, `tvg_item_this.xml` | variantes de fila de guía | idem |

---

## 4. NO COMPUTADO (con razón)

| Ítem | Estado | Razón |
|---|---|---|
| Codepoints de los iconos del original | **NO COMPUTADO** | Se fijan en código (`MaterialIcon` enum / `IconView`); el recurso sólo declara tamaño y color. No se puede afirmar equivalencia glifo a glifo sin descompilar el enum y dibujarlo |
| Valores de `Mechanics.Look.backdrop/accent_mint/accent_blue` | **NO COMPUTADO** | `Palette` (`UhdApp.kt:580-590`) los consume, pero `Mechanics` **no está en `app/src`** (búsqueda: `Get-ChildItem app/src -Recurse -Include *.kt,*.java | Where Name -match Mechanics` → 0 resultados; `Select-String accent_mint` en `app/src/**/*.kt` → sólo las 2 referencias de `Palette`). Su valor vive fuera de ese árbol o se genera |
| Colores reales en pantalla del port (render) | **NO COMPUTADO** | No se ejecutó el APK del port; los valores citados son los declarados en el código fuente |
| Mapeo Settings/Reproductor → `player_menu_item_row` | **PARCIAL** | Sostenido por el id `menu_item_holder` del dump del original (`t62-settings/01_settings_index.xml`) con clase `LinearLayout`; el layout `player_menu_item_row.xml` declara raíz `ConstraintLayout`. **La clase no coincide**: puede haber otra variante o el dump reflejar otro contenedor. Se declara como mapeo probable, no confirmado |
| Estructura interna de `ListWDesc` (Live), `VerticalGridOttView` (Guide/VOD), `HudInfoView` (Player) | **NO COMPUTADO** | Son vistas propias construidas en código; el XML sólo declara el contenedor. Comparar su estructura exigiría descompilar esas clases |
| Comportamiento runtime (transiciones, zapping, EPG en vivo) | **NO COMPUTADO** | Auditoría estática. No se ejecutó el original ni el port |
| Paridad de la guía en 4K/densidades | **NO COMPUTADO** | Todo lo medido es en dp/sp; no se midió en dispositivo |
| `res/layout/main_screen.xml` fondo raíz `@drawable/back` | **NO COMPUTADO su contenido** | Es un **PNG** (`res/drawable-xhdpi-v4/back.png`, `0x7f080059`) y el port pinta un `Canvas`; no se hizo comparación píxel a píxel entre el PNG y el degradado pintado |

---

## 5. PRIORIZACIÓN POR IMPACTO VISUAL (qué arreglar primero)

Orden propuesto por **(superficie que el usuario ve) × (tamaño del delta)**. La columna "delta" resume lo medido en §1.

| # | Prioridad | Superficie | Por qué primero | Delta que hay que cerrar |
|---|---|---|---|---|
| 1 | **P0** | **Home** (fila 1) | Es la pantalla de arranque y la única que el usuario ve en cada sesión. Hoy muestra dos indicadores falsos (relleno de panel + borde de diseño) en vez del foco real | Relleno de foco `?bg_light` #FFA0A0A0 radio 2 dp vs aro 2 dp; tile 120→128 dp; fila inferior 88→96 dp e icono 38→32 dp; labels 20→17 sp y 15→13 sp; fecha 24→22 sp; fondo de rail `#E635363D`→`?bg_dark`; quitar el relleno por identidad de panel |
| 2 | **P0** | **Player** (fila 14) | Ocupa la pantalla completa durante la reproducción y no tiene HUD: cualquier usuario que pulse OK nota la ausencia | Añadir HUD (`HudInfoView` + `manual_seek_widget` + seek vertical 100 dp) y sustituir los 5 `BasicText` por el overlay del original |
| 3 | **P1** | **Guide** (fila 3) | Pantalla de guía completa: hoy es una lista de textos; el original es una rejilla EPG con descripción de 120 dp | Rejilla con cabecera de tiempos, divisores `?fg_highlight` 0.075/0.35, panel de descripción 120 dp, iconos 42×36 dp |
| 4 | **P1** | **Library** (fila 4) | Stub de 4 líneas frente a 22 elementos con 2 rejillas y descripción 260 dp | Rejilla de carátulas + `ShowDescriptionView` 260 dp + barra 48 dp |
| 5 | **P1** | **Search** (fila 6) | Overlay de búsqueda muy visible | Campo 20→13 sp, overlay `#AA000000`, chips de filtro 84 dp, resultados en rejilla |
| 6 | **P2** | **Settings / Reproductor / General / ProviderData / About** (filas 7-10, 13) | Cinco superficies comparten la misma desviación de fila; arreglar la fila una vez arregla cinco pantallas | Fila: alto 36/44→96 dp (celda) o wrap; título 17→12/13 sp; icono glifo→`ChannelIconView` 32 dp; fondo `item_bg_selector`; **hacer las filas enfocables** |
| 7 | **P2** | **Provider / IngestScreen** (filas 12 y 15) | Función completa pero shell distinto; el original separa lista y formulario | Barra de iconos + `ListView` 320 dp; formulario en `ScrollView` con escala 15/13/12/11 sp |
| 8 | **P2** | **Live** (fila 2) | Lista de canales: sólo deltas de fila y contenedor | Fila 36 dp→wrap, título 15→17 sp, subtítulo `?fg_highlight` 15 sp, icono 16 sp→42 dp, fila enfocable |
| 9 | **P3** | **Radio / Controles** (filas 5 y 11) | No hay equivalente en el original: primero decidir si se mantienen | Cerrar el mapeo o declararlas superficie propia del port |
| 10 | **P3** | **UhdApp** (fila 16) | Código muerto: no se renderiza | Eliminar o documentar como shell de desarrollo |
| 11 | **P3** | **FALTA_EN_PORT** (§3) | No es paridad de lo existente, es producto ausente: 83 paletas, selector de fondo, gestión, Studio, proveedores como lista, QR, HUD, diálogos, hojas | 25 superficies: palette_select, palette_item, wallpaper_select, cell_wallpaper, manage_screen, studio_screen(_video), providers_screen(_vertical), provider_edit(_vertical), provider_item, tvg_screen_touch, vod_play_screen + 6 ítems VOD, d_search_browser, search_section_item, w_qr, channel_info_quickswitch(_other), reposition_widget(_vertical), one_hand_control_widget, player_menu_widget, manual_seek_widget, long_hud_info, number_input4_widget, text_status_widget(_vert), net_speed_widget, epg_info_widget, custom_dialog, dlg_text_input, bottom_sheet_*, surface_view/texture_view/vlc_video_layout, variantes verticales |

### Nota final de honestidad

La nota del capitán se **confirma y se amplía**: sólo Home fue construida contra un contrato medido (38 elementos)
y aun así tiene **11 deltas medidos** (tile, ítem inferior, icono inferior, dos labels, fecha, radio de esquina,
fondo de rail, relleno de foco, color de texto, fondo); los otros 15 paneles no tienen contrato y su lenguaje visual
(blanco-alpha, bordes de 1 dp, tamaños 7-20 sp arbitrarios, iconos dibujados como texto) **no proviene del APK original**.
Las dos superficies que hoy se ven más lejos del original son **Player** (sin HUD) y **Library** (stub),
y la que más se acerca es **Home**, que sigue sin llegar a PARIDAD.
