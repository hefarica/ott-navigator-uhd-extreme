# T190-FOCUS · t14 — REA del APK original `studio.scillarium.ottnavigator` 1.6.9.4: spec exacta del resaltado de foco

| Campo | Valor |
|---|---|
| Tarea | `t14` — REA del APK original 1.6.9.4 |
| Autor | `rea-focus-auditor` (attempt `fdc76fd5-2efc-4e19-a69a-0c1f79b0bcb0`) |
| Fecha | 2026-12-13 02:45 -05:00 |
| APK analizado | `C:\Users\HFRC\Downloads\ott-navigator-1-6-9-4.apk` |
| SHA-256 verificado | `bd509c0cb24b32deaae19c311b5537f60d5eb4c853163829f625a13d997d6854` **(coincide con la referencia del operador)** |
| Bytes | 74 121 056 (70,69 MiB) |
| Identidad (`aapt2 dump badging`) | package `studio.scillarium.ottnavigator`, versionName **1.6.9.4**, versionCode **23072804**, compileSdk 33, minSdk 23, targetSdk 33 |
| Herramientas | `aapt2.exe` + `dexdump.exe` de build-tools **36.0.0** (SDK local); `System.IO.Compression` para el ZIP. **No se instaló nada.** |
| Alcance | Extracción de valores y estructura para replicar comportamiento (interoperabilidad). No se publica el APK ni material propietario; sólo valores numéricos, rutas `res/...` y nombres de recursos. |
| Efecto sobre el port | **Ninguno**: no se modificó código de `app/port` (sólo se escribió este documento y su copia en Downloads). |

Reproducibilidad (comandos exactos usados):

```powershell
$aapt2 = "C:\Users\HFRC\AppData\Local\Android\Sdk\build-tools\36.0.0\aapt2.exe"
& $aapt2 dump resources ott-navigator-1-6-9-4.apk > resources.txt      # 88 477 líneas, 4,56 MB
& $aapt2 dump xmltree --file res/drawable/selector_menu.xml ott-navigator-1-6-9-4.apk
& $aapt2 dump xmltree --file res/animator/focus_animator_normal.xml ott-navigator-1-6-9-4.apk
# dex: extraído del ZIP y desensamblado
dexdump.exe -d classes.dex  > classes.txt        # 4 321 503 líneas (216 MB); 65 s
dexdump.exe -d classes2.dex > classes2.txt       # 0,6 s
```

---

## A. TRATAMIENTO VISUAL DEL FOCO — el hallazgo central

**El original NO dibuja un aro. El foco se pinta como RELLENO de la propia vista, vía `android:background` con un `<selector>` de estados.**
No hay ninguna capa de "indicador de foco" separada: el ítem enfocado cambia su fondo y ya. Esa es la arquitectura que el port debe replicar.

### A.1 `res/drawable/selector_menu.xml` — selector de los ítems del rail, tiles del launcher y filas de lista

| Estado (`android:state_*`) | Drawable/color que aplica | Valor resuelto |
|---|---|---|
| `state_focused="true"` | `@drawable/bg_rounded_light` (0x7f08005f) | relleno `?attr/bg_light`, radio **2 dp** |
| `state_pressed="true"` | `@drawable/bg_rounded_light` | idéntico al enfocado |
| `state_selected="true"` | `@drawable/bg_rounded_light` | idéntico al enfocado |
| (por defecto) | `<color android:color="@android:color/transparent">` = **#00000000** | sin fondo |

Verificado con `aapt2 dump xmltree`: 3 `<item>` con esos estados + un `<item>` por defecto con un `<color>` inline.
`@0x0106000d` resuelto contra `platforms/android-36/android.jar` = **`android:color/transparent` = #00000000**.

### A.2 `res/drawable/bg_rounded_light.xml` — la forma del foco (lo que se ve)

| Propiedad | Valor |
|---|---|
| tipo | `<shape android:shape="0">` (rectángulo, NO óvalo) |
| `<solid android:color>` | `?attr/bg_light` (attr `0x7f04007c`) |
| `<corners android:radius>` | **2 dp** |
| `<stroke>` | **ausente** (ningún borde) |
| `<gradient>`, `<padding>`, `<size>` | ausentes |

⇒ **Spec de foco = rectángulo relleno con radio 2 dp, sin borde.** (El port hoy dibuja un `border(2.dp, accentBright)`; **eso no existe en el original**.)

### A.3 `res/drawable/item_bg_selector.xml` — selector de las celdas (canales, categorías, VOD, y el "player menu")

| Estado | Aplica |
|---|---|
| `state_selected="true"` | `@drawable/bg_rounded_light` |
| `state_focused="true"` | `@drawable/bg_rounded_light` |
| `state_pressed="true"` | `@drawable/bg_rounded_light` |
| `state_hovered="true"` | `@drawable/bg_rounded_light` |
| (por defecto) | `?attr/bg_normal` (attr `0x7f04007d`) |

⇒ En las celdas, el estado **sin foco** ya tiene fondo `?bg_normal` (no transparente) y el foco lo cambia a `?bg_light`.

### A.4 `res/drawable/item_bg_selector_glass.xml` — variante "glass" con color FIJO (no usa attrs)

| Estado | Color |
|---|---|
| `state_selected` / `state_focused` / `state_pressed` / `state_hovered` | **#A078909C** (ARGB: A=0xA0 63%, R=0x78 120, G=0x90 144, B=0x9C 156) |
| (por defecto) | `@android:color/transparent` #00000000 |

Nota: **este drawable no lo referencia ningún `res/layout*`** (barrido de bytes de los 398 layouts) → ver §H (no se afirma que esté en uso).

### A.5 Otros drawables con estados/marco que conviven con el foco (para no confundirlos con foco)

| Recurso | Tipo | Valores exactos | ¿Es indicador de foco? |
|---|---|---|---|
| `res/drawable/bg_rounded_dark_l.xml` | shape | radio **6 dp**, solid `?attr/bg_dark` | No: es el fondo del panel (`main_screen.xml`, LinearLayout `0x7f0b0d72`) |
| `res/drawable/bg_rounded_box_s.xml` | layer-list | radio 2 dp; capa 1: fill **#4037474F**, insets 4 px; capa 2: stroke **2 px #44000000**; capa 3: stroke **1 px #6037474F** inset 3 px; capa 4: stroke **1 px #8037474F** inset 2 px | No: caja del sidebar/browser (`d_list_browser`, `d_search`, `show_desc_view_*`) |
| `res/drawable/bg_bdr_1p_l_n_d.xml` | shape | solid **#8F000000**, stroke **1 px #60FFFFFF**, sin radio | No: marcos (`current_show_view*`) |
| `res/drawable/selector_widget_close.xml` | layer-list | radio **20 dp**, stroke **2 px #EE000000**, solid **#55000000**, + `@drawable/selector_oval` | No: botón cerrar |
| `res/drawable/bg_rounded_1bl.xml` | layer-list | radio **20 dp**, solid **#11000000**, + `@drawable/selector_oval` | No: `player_layer_overlay_view` |
| `res/drawable/oval.xml` | shape oval | solid `@android:color/white` = **#FFFFFFFF** | No |
| `res/drawable/selector_oval.xml` | ripple | color `?attr/fg_normal`; máscara `@android:id/mask` + `@0x7f0802ab` | No |

**No existe** ningún recurso con nombre `*focus*` que sea drawable: los únicos `animator/focus_animator_*` son animaciones (§D). Y **no hay `state_activated`** en ningún selector del APK (relevante: el original no usa `activated` como indicador).

---

## B. COLORES — el foco NO es un color fijo: es `?attr/bg_light` del tema activo

El color del relleno de foco es un **atributo de tema** (`bg_light` = `0x7f04007c`, `format=color`). Los valores concretos dependen del tema aplicado. Medido:

### B.1 `style/AppTheme` (0x7f130008) — **es el `android:theme` del manifest**

Evidencia: `aapt2 dump xmltree --file AndroidManifest.xml` → `E: application` con `android:theme(0x01010000)=@0x7f130008` (y `android:name="studio.scillarium.ottnavigator.App"`). Los dos temas de actividad que existen **derivan de AppTheme**: `style/OverlayScreenTheme` (0x7f130156, `parent=style/AppTheme`, `windowBackground=@android:color/transparent`) y `style/PlayerScreenTheme` (0x7f1301b8, `parent=style/AppTheme`, `windowBackground=@null`). `MainActivity` no declara `android:theme` propio → hereda **AppTheme**.

| Atributo | ARGB |
|---|---|
| `bg_light` (`?attr/bg_light`) → **relleno enfocado** | **#FFA0A0A0** |
| `bg_dark` (`?attr/bg_dark`) | #FF202020 |
| `bg_normal` (`?attr/bg_normal`) | #FF606060 |
| `fg_highlight` (`?attr/fg_highlight`) | #FFB0D0FF |
| `fg_normal` (`?attr/fg_normal`) | #FFF0F0F0 |

Tipografías del tema (para paridad de texto): `font_huge` 22 sp, `font_large` 17 sp, `font_normal` 15 sp, `font_small` 13 sp, `font_tiny` 12 sp, `font_very_tiny` 11 sp.

### B.2 Catálogo `style/Palette.*` — el "Estilo visual" que la app aplica en runtime

Jerarquía medida: `Palette` (0x7f130157, vacío) ← `Palette.Defaults` (0x7f13016f: sólo `fg_normal=#FFE0E0E0`) ← cada paleta declara 3–4 valores: `bg_dark`, `bg_light`, `bg_normal`, `fg_highlight`. Variantes `*Glass` bajan el alpha (normalmente `0xD0`) y `*Transparent` dejan `bg_normal` en `0x10` y **no declaran `bg_light`**.

**Recuento exacto (script sobre el dump, no estimación):** **83 estilos `Palette.*`**, de los cuales **61 declaran `bg_light`** (el resto son variantes `*Transparent` que heredan el `bg_light` de su padre Glass/Base). Valores medidos (los que importan: `bg_light` = relleno de foco):

| Estilo | `bg_light` (FOCO) | `bg_dark` | `bg_normal` | `fg_highlight` |
|---|---|---|---|---|
| `Palette.BerryBlues` | **#FF4D648D** | #FF1E1F26 | #FF283655 | #FFB0D1F9 |
| `Palette.BerryBluesGlass` | #D04D648D | #D01E1F26 | #A0283655 | — |
| `Palette.BlueGray` | **#FF546E7A** | #FF13191C | #FF37474F | #FFB0D0FF |
| `Palette.BlueGrayGlass` | #D0546E7A | #D013191C | #A037474F | — |
| `Palette.BlueMintGlass` | #E0506070 | #D0152535 | #D0425262 | #FF749EEA |
| `Palette.Brilax` | #FF6C697D | #FF2D2843 | #FF4C495D | #FFD0ABFF |
| `Palette.Brown` | #FF6D4C41 | #FF1F1311 | #FF4E342E | #FFF0D0D0 |
| `Palette.Browny` | #FFA6452C | #FF301B28 | #FF523634 | #FFFDD5A2 |
| `Palette.CharcoalSienna` | #FF376E6F | #FF2E151B | #FF2F4454 | #FFDA7B93 |
| `Palette.Contrast` | #FF606060 | #FF000000 | #FF181818 | #FFF0A0F0 |
| `Palette.Cyan` | #FF00ACC1 | #FF003032 | #FF00838F | #FFA0D0F0 |
| `Palette.Dark` | #FF222D32 | #FF070912 | #FF1B2227 | #FF7F9F7F |
| `Palette.DeepPurple` | #FF5E35B1 | #FF180D49 | #FF4527A0 | #FFF0D0EF |
| `Palette.EclecticShades` | #FF8E8268 | #FF484953 | #FF743D26 | #FF96C3E1 |
| `Palette.ForestGreenGlass` | #D028A428 | #D00A280A | #A0196519 | #FFB0FFB0 |
| `Palette.FruitGarden` | #FFB38540 | #FF563E20 | #FF7E7B15 | #FFEBDF00 |
| `Palette.Gray` | #FF757575 | #FF151515 | #FF424242 | #FFD0B0B0 |
| `Palette.Green` | #FF43A047 | #FF0D2F10 | #FF2E7D32 | #FFD0FFD0 |
| `Palette.IcelandBeauty` | #FF598234 | #FF505160 | #FF68829E | #FFBEDD48 |
| `Palette.LightBlue` | #FF039BE5 | #FF012B4D | #FF0277BD | #FFA0D0FF |
| `Palette.MilkChoko` | #FFA08070 | #FF503020 | #FF806153 | #FFF0D0C0 |
| `Palette.ModernContrast` | #FF61892F | #FF222629 | #FF474B4F | #FF96D242 |
| `Palette.NavyGlass` | #D00000CC | #D0000032 | #A0000080 | #FFC0C0FF |
| `Palette.Pink` | #FFD81B60 | #FF440727 | #FF880E4F | #FFE0E0FF |
| `Palette.Purple` | #FF8E24AA | #FF250746 | #FF6A1B9A | #FFD0B0F0 |
| `Palette.Red` | #FFC62828 | #FF5B0E0E | #FF971C1C | #FFF0B0B0 |
| `Palette.RedClay` | #FF742810 | #FF46211A | #FF693D3D | #FFDA7556 |
| `Palette.Teal` | #FF00897B | #FF002620 | #FF00695C | #FFA0E0D0 |
| `Palette.Vermautumn` | #FF9B4F0F | #FF1E434C | #FF5D130F | #FFC99E10 |
| `Palette.VividBlues` | #FF29648A | #FF25274D | #FF464866 | #FF2E9CCA |
| `Palette.WateryGreen` | #FF2C7873 | #FF021C1E | #FF004445 | #FF6FB98F |

(30 de las 61 paletas con `bg_light`; el resto —`Jhabby`, `Latte`, `Lime`, `MyrtleGreen`, `PaleNature`, `SolarinHas`, `SpaSerene`, `SoilCarmineGlass`— se reproduce con el script del §B.4. **No se tabulan de memoria: las 4 filas que en una versión previa de este documento estaban mal quedaron corregidas con la medición** — `Palette.Dark` no es #FFA0A0A0 sino #FF222D32.)

### B.4 Cómo reproducir la tabla completa (sin depender de este documento)

```powershell
# por cada style/Palette*: nombre + bg_light / bg_dark / bg_normal / fg_highlight
$lines = Get-Content resources.txt; $cur=$null; $buf=@{}
foreach ($l in $lines) {
  if ($l -match "^\s+resource 0x7f13\w+ style/(Palette\S*)\s*$") {
    if ($cur) { "$cur`t$($buf['light'])`t$($buf['dark'])`t$($buf['normal'])`t$($buf['fgh'])" }
    $cur=$matches[1]; $buf=@{}
  } elseif ($cur) {
    if ($l -match "bg_light\(0x7f04007c\)=(#\w+)")    { $buf['light']=$matches[1] }
    if ($l -match "bg_dark\(0x7f04007b\)=(#\w+)")     { $buf['dark']=$matches[1] }
    if ($l -match "bg_normal\(0x7f04007d\)=(#\w+)")   { $buf['normal']=$matches[1] }
    if ($l -match "fg_highlight\(0x7f040228\)=(#\w+)"){ $buf['fgh']=$matches[1] }
  }
}
```

**NO COMPUTED:** qué `Palette.*` aplica por defecto una instalación limpia (requiere leer el valor por defecto del ajuste "Estilo visual" en preferencias/código; el recurso `string/settings_palette_style` existe pero no declara el default). Las dos anclas ciertas son: (a) sin tema de paleta el manifest da **AppTheme → #FFA0A0A0**; (b) la primera paleta del catálogo es **Palette.BerryBlues → #FF4D648D**.

### B.3 Colors nombrados propios de la app (no son el foco)

| Recurso | ARGB |
|---|---|
| `color/default_icon_bg` | #FF37474F |
| `color/dialog_bg_overlay` | #88555555 |
| `color/black` | #FF000000 |
| `color/highlighted_text_material_dark` | #6680CBC4 |

---

## C. DIMENSIONES Y GEOMETRÍA DEL HOME (contrato con el original)

| Elemento | Recurso / atributo | Valor medido |
|---|---|---|
| **Ancho del rail** | `res/layout/main_screen.xml` → `androidx.leanback.widget.VerticalGridView` id `0x7f0b0b2a` `layout_width` | **`@dimen/menu_item_width` = 48 dp** |
| Fondo del contenedor del rail | FrameLayout `0x7f0b0b2b` `background` | `?attr/bg_dark` |
| **Alto de cada slot del rail** | `res/layout/menu_button_small.xml` `layout_height` | **`@dimen/menu_item_width` = 48 dp** |
| Fondo del slot | `menu_button_small` FrameLayout `background` | `@drawable/selector_menu` |
| Icono del slot | `MaterialIconView` 36×36 dp, `alpha=0.7`, `materialIconSize=24 dp`, `materialIconColor=?attr/fg_normal` | 36 dp / 24 dp |
| Slot vertical (rail horizontal) | `res/layout/menu_button_small_vertical.xml` | mismo contenido, `layout_width=48 dp`, `layout_height=match_parent` |
| **Tile grande del Home** | `res/layout/launcher_item.xml`: FrameLayout id `0x7f0b0702`, `background=@drawable/selector_menu`, `focusable=true`, `clickable=true`, `layout_width=**128 dp**`, padding 4 dp H / 12 dp V | 128 dp |
| Icono del tile | ImageView 72×72 dp `alpha=0.7` + `ChannelIconView` 64×64 dp `alpha=0.8` `marginTop=12 dp` | 72 / 64 dp |
| Texto del tile | `OutlineTextView`: `textSize=?font_large` (17 sp), `textColor=?fg_normal`, `marginTop=76 dp`, `textScaleX=0.95`, `lines=2`, `textAlignment=center`, `fontFamily=sans-serif-condensed` | 17 sp |
| Fila de lista | `res/layout/d_list_item.xml`: `background=@drawable/selector_menu`, paddingV 2 dp / paddingH 8 dp, icono 42 dp `alpha=0.8`, título 17 sp `?fg_normal`, subtítulo 15 sp **`?fg_highlight`** `textScaleX=0.8` | — |
| Player menu (celda / fila) | `res/layout/player_menu_item_cell.xml` y `player_menu_item_row.xml`: id **`menu_item_holder`**, `background=@drawable/item_bg_selector`, padding 2 dp; celda `@dimen/play_menu_cell_width` × `@dimen/play_menu_cell_height` = **96×96 dp**; icono `ChannelIconView` 32 dp `alpha=0.8`; título 13 sp (`cell`) / 12 sp (`row`), `textScaleX=0.9`, `lines=2`; detalle 12 sp `textScaleX=0.8` | 96 dp |
| Paddings del tema | `padding_huge` 48 dp, `padding_large` 24 dp, `padding_normal` 12 dp, `padding_small` 8 dp, `padding_tiny` 4 dp, `padding_very_tiny` 2 dp | — |
| Celdas de grilla | `cell_l_width` 176 dp, `cell_s_width` 128 dp, `cell_t_width` 102 dp, `cell_xt_width` 96 dp | — |

**Contraste con el contrato del port** (`HomeLayout.kt`): rail 48 → **coincide**; slot 38×48 → el original declara **48 dp de ancho de rail** y **48 dp de alto por slot**, sin ancho de slot explícito (el slot ocupa el ancho del rail por `layout_width=match_parent` en `menu_button_small`); tile primario del port 120 dp vs **128 dp del original**; icono 72 dp → **coincide** (72 dp). El icono del rail del port es 36 dp → **coincide**.

---

## D. ANIMACIONES DE FOCO

### D.1 `res/animator/focus_animator_normal.xml`

`<selector>` (StateListAnimator) con 4 ramas:

| Rama | `objectAnimator` | `valueTo` |
|---|---|---|
| `state_selected=true` | `propertyName="scaleX"` / `"scaleY"` | **1.075** / **1.1** |
| `state_focused=true` | `propertyName="scaleX"` / `"scaleY"` | **1.075** / **1.1** |
| `state_pressed=true` | `propertyName="scaleX"` / `"scaleY"` | **1.075** / **1.1** |
| `state_pressed=false` | `propertyName="scaleX"` / `"scaleY"` | **1** / **1** |

### D.2 `res/animator/focus_animator_small.xml`

Mismas 4 ramas, con **1.05 / 1.05** al enfocar y **1 / 1** al soltar.

### D.3 Duración e interpolador

**No declarados en el recurso.** `aapt2 dump xmltree` lista por cada `objectAnimator` exactamente dos atributos: `valueTo` y `propertyName`; no hay `android:duration`, `android:startOffset`, `android:interpolator` ni `android:valueFrom`, ni atributos en el `<set>`.

⇒ Lectura honesta: el recurso no fija duración ni curva. Si se usara tal cual, aplicarían los **defaults de la plataforma Android** (300 ms, `AccelerateDecelerateInterpolator`), que es contrato del framework, **no un valor de este APK**.

### D.4 ¿Se aplican?

- No hay ninguna referencia desde `res/layout*` (barrido de bytes de los 398 layouts buscando los ids `0x7f020003`/`0x7f020004`: 0 coincidencias).
- `setStateListAnimator` aparece 2 veces en el dex, ambas de librerías: `Lcb/c;` (implementación del FloatingActionButton de Material) y `AppBarLayout.setTargetElevation`.
- Buscando las constantes `#7f020003` / `#7f020004` en el desensamblado completo de `classes.dex` (4 321 503 líneas): **0 apariciones** (sí aparecen `#7f020005`…`#7f02000a` y `#7f020033/34`, otros animators).

⇒ **NO COMPUTED si `focus_animator_normal`/`_small` se aplican en runtime.** Los recursos existen y están bien formados, pero no se localizó el sitio que los engancha. No se afirma que el original escale al enfocar.

---

## E. COMPORTAMIENTO DE FOCO Y NAVEGACIÓN (lo que el binario permite afirmar)

### E.1 Cadena medida: Leanback propaga el foco al estado `selected` de la MISMA vista

Evidencia en `classes.dex` (desensamblado `dexdump -d`):

```
Landroidx/leanback/widget/r;            -> ItemBridgeAdapter (extends RecyclerView$e; field d = ObjectAdapter)
Landroidx/leanback/widget/r$b;          -> su ViewHolder (implements View.OnFocusChangeListener)

r$b.<init>:
  ... invoke-virtual {v6}, Landroid/view/View;.getOnFocusChangeListener:()Landroid/view/View$OnFocusChangeListener;
  ... invoke-direct {v3, v7, v2}, Landroidx/leanback/widget/r$b;.<init>:(...)V
  ... invoke-virtual {v6, v3}, Landroid/view/View;.setOnFocusChangeListener:(Landroid/view/View$OnFocusChangeListener;)V

r$b.onFocusChange(View v, boolean hasFocus):
  0004: invoke-virtual {v3}, Landroid/view/View;.getParent:()Landroid/view/ViewParent;
  0008: check-cast v3, Landroid/view/View;                       // v3 = la vista del ítem
  0011: invoke-virtual {v3, v4}, Landroid/view/View;.setSelected:(Z)V   // <-- selected = hasFocus
  0014: invoke-virtual {v0, v3}, Landroidx/leanback/widget/i$a;.a:(Landroid/view/View;)Landroidx/leanback/widget/i$b;
  0019: invoke-virtual {v0, v4, v1}, Landroidx/leanback/widget/i$b;.a:(ZZ)V
```

⇒ El estado `state_selected` del ítem **es un espejo del foco real**, mantenido por Leanback en la misma vista, no por estado de aplicación. Por eso `selector_menu` puede mapear `focused` y `selected` al mismo drawable sin ambigüedad.

### E.2 Vista del ítem del rail: focusable explícito

`Lstudio/scillarium/ottnavigator/i$a.d(RecyclerView)` (presenter/creador del ítem del rail):

```
0010: if-eqz ... (flag Lstudio/scillarium/ottnavigator/i;.J0:I)
0012: const v0, #7f0e00e5      // res/layout/menu_button_small_vertical.xml
0016: const v0, #7f0e00e4      // res/layout/menu_button_small.xml
001c: LayoutInflater.inflate(v0, parent, false)
0021: invoke-virtual {v4, v0}, Landroid/view/View;.setFocusable:(Z)V            // v0 = 1
0024: invoke-virtual {v4, v0}, Landroid/view/View;.setFocusableInTouchMode:(Z)V // v0 = 1
```

⇒ El ítem del rail se infla de `menu_button_small(_vertical)` y se marca `focusable=true` **y** `focusableInTouchMode=true` por código.

### E.3 Símbolos de navegación/foco presentes en el dex (conteo de ocurrencias)

| Símbolo | Ocurrencias | Dónde (clases medidas) |
|---|---|---|
| `requestFocus()` | 5 (app: 3) | `Lstudio/scillarium/ottnavigator/i;.l0/.m0/.w`, `Lstudio/scillarium/ottnavigator/v;.h`, + librerías |
| `setFocusable` | 5 (app: 2) | `Lstudio/scillarium/ottnavigator/i$a;.d`, `Lstudio/scillarium/ottnavigator/v$a;.d` (éste además `setFocusableInTouchMode`) y `v$d.<init>` |
| `setDescendantFocusability` | 1 (app) | `Lc1/b;.setActivated` (contenedor propio, `extends FrameLayout`, gestiona columnas: `setColumns`, `setSelectedColumn` → `requestFocus`) |
| `focusSearch` | 2 | `androidx.leanback.widget.d.focusSearch` (VerticalGridView/HorizontalGridView), `RecyclerView.focusSearch` |
| `FOCUS_DOWN` / `FOCUS_UP` | 2 + 2 | constantes de `android.view.View` referenciadas por Leanback/RecyclerView |
| `setNextFocusDownId` | 2 | `androidx.leanback.widget.SearchBar.setNextFocusDownId` |
| `setSelected` | 10 (app: 0 propias) | `leanback r$b.onFocusChange`, `y0$c.b`, `ClockFaceView.p` |
| `requestFocusFromTouch` | 1 | `androidx.leanback.widget.d0.run` (Leanback) |

**Lo que esto afirma y lo que no:** el original delega la navegación DPAD en **Leanback** (`VerticalGridView` para el rail, `RecyclerView`/grids para paneles) y sólo pide foco explícito en 3–4 puntos (`i.l0/m0/w`, `v.h`, `c1.b.setSelectedColumn`). No hay una "política DPAD" propia con mapa de vecinos ni `nextFocusDown` en layouts del Home: la búsqueda espacial la resuelve la plataforma (Leanback/RecyclerView).

**NO COMPUTED:** el destino exacto de cada `requestFocus` (qué id se enfoca al abrir/cerrar un panel) — requiere descompilar los métodos `i.l0`, `i.m0`, `i.w`, `v.h` completos; aquí sólo se midió la existencia y la clase contenedora.

---

## F. CRITERIO DE PARIDAD — cómo se comprueba cada valor en pantalla

| Valor | Cómo se verifica en pantalla / captura |
|---|---|
| Relleno de foco = `?attr/bg_light` | capturar el ítem enfocado y muestrear el píxel central del fondo: debe ser exactamente el ARGB de `bg_light` del tema activo (AppTheme → `#A0A0A0`; Palette.BerryBlues → `#4D648D`). Sin blending si alpha=FF; con alpha 0xD0/0xA0/0x10 se compone sobre el fondo del panel. |
| Radio 2 dp | en la esquina del ítem enfocado, el relleno debe empezar a ~2 dp del borde recto; medir con densidad conocida (2 px a 1.0, 3 px a 1.5, 4 px a 2.0). |
| **Sin borde/aro** | ningún píxel del perímetro del ítem enfocado puede ser de un color distinto al relleno o al fondo (no hay `stroke` en `bg_rounded_light`). Si aparece un contorno, es un defecto. |
| `state_selected == state_focused` | al mover el foco con DPAD, el ítem que se enfoca es el único que cambia de fondo; no puede quedar un segundo ítem con relleno. |
| Sin foco = transparente (listas/rail/launcher) | el ítem no enfocado del rail/launcher no tiene relleno propio: se ve el fondo del panel/rail (`?bg_dark`). |
| Sin foco = `?bg_normal` (celdas) | en las celdas de canal/categoría el ítem no enfocado mantiene `#283655`(BerryBlues)/`#37474F`(BlueGray)/`#606060`(AppTheme). |
| Animación (si se replica) | `focus_animator_normal`: escala 1.075 en X y 1.1 en Y al enfocar; `_small`: 1.05 en ambos. Comparar el `bounds` del dump uiautomator contra el ancho/alto base: `w_focused ≈ 1.075·w`, `h_focused ≈ 1.1·h` (±1 px). |
| Alto de slot del rail 48 dp | uiautomator: alto del slot = 48·densidad px; en 1280×720 (densidad 1.0) = 48 px. |
| Fila de lista: subtítulo en `?fg_highlight` | muestrear el texto del subtítulo: debe ser el ARGB de `fg_highlight` (AppTheme `#B0D0FF`). |

---

## G. Consecuencias directas para el port (spec a replicar)

1. **El foco del original es un RELLENO con radio 2 dp, no un aro.** `OriginalHome.kt:797` y `:952` dibujan `border(2.dp, accentBright)`; eso **no tiene equivalente** en el original y debe sustituirse por el relleno `?bg_light` sobre `RoundedCornerShape(2.dp)`.
2. **Un solo ítem puede estar relleno: el enfocado.** El original garantiza que `selected` es espejo del foco (Leanback `setSelected(hasFocus)`); el port debe eliminar el relleno por identidad de panel (`OriginalHome.kt:509,590-596`).
3. **El color es de tema, no constante.** Equivalente Compose: exponer `bg_light` como color del tema con `AppTheme = #FFA0A0A0` como fallback y el catálogo `Palette.*` (14 valores tabulados en §B.2) como estilos.
4. **El rail mide 48 dp de ancho** y el slot 48 dp de alto; el tile grande **128 dp** (el port usa 120 dp). El icono de rail 36 dp y el del tile 72 dp coinciden con el port.
5. **La transición 80–120 ms del goal no está medida en el original**: sus animators no declaran duración. Si se adopta `scale 1.075/1.1`, debe declararse la duración explícitamente (el recurso del original no la tiene).

---

## H. NO COMPUTED (con razón exacta)

| Ítem | Estado | Razón / evidencia |
|---|---|---|
| Duración e interpolador de `focus_animator_*` | **NOT COMPUTED** | No están declarados en el recurso (aapt2 lista sólo `valueTo` y `propertyName`). No se inventa un valor: los defaults serían de la plataforma, no del APK. |
| Si `focus_animator_normal`/`_small` se aplican en runtime | **NOT COMPUTED** | Recurso presente, sin referencia en ningún `res/layout*` (barrido de bytes) y sin constante `#7f020003/#7f020004` en el desensamblado completo. `setStateListAnimator` sólo aparece en Material FAB y AppBarLayout. |
| Qué `Palette.*` usa una instalación limpia | **NOT COMPUTED** | El manifest fija `AppTheme` (0x7f130008); la paleta se aplica en runtime por ajuste y el recurso `string/settings_palette_style` no declara el default. |
| `item_bg_selector_glass` en uso | **NOT COMPUTED** | El drawable existe con color fijo `#A078909C`, pero **ningún** `res/layout*` lo referencia (barrido de 398 layouts). Se tabula el valor, no se afirma uso. |
| Destino de cada `requestFocus()` (qué nodo se enfoca al abrir/cerrar panel) | **NOT COMPUTED** | Requiere descompilar `i.l0`, `i.m0`, `i.w`, `v.h`; aquí se midió existencia + clase contenedora. |
| Tabla completa de las 83 paletas | **PARCIAL** | 30 de las 61 que declaran `bg_light` están tabuladas (§B.2); las 83 se reproducen con el script del §B.4. Se declara parcial, no como total. |
| Comportamiento en 4K / densidades distintas | **NOT COMPUTED** | Los recursos son dp/sp (independientes de densidad), pero no se midió en dispositivo 3840×2160. |
| `state_activated` como indicador | **MEDIDO: ausente** | Ningún selector del APK usa `android:state_activated`. |
| Valores "de fábrica" del ajuste de tema | **NOT COMPUTED** | No se ejecutó la app; un valor observado no demuestra el default de fábrica (regla 7 de AGENTS.md). |

---

## I. Resumen en una línea

El original pinta el foco como **relleno de la propia vista** (`selector_menu`/`item_bg_selector` → `bg_rounded_light` = rectángulo **radio 2 dp**, solid **`?attr/bg_light`**, **sin borde**), con el estado `selected` **espejado del foco por Leanback** (`r$b.onFocusChange` → `View.setSelected`), sobre un rail **Leanback VerticalGridView de 48 dp** y tiles de **128 dp**; el color concreto depende del tema (**AppTheme `#FFA0A0A0`**, **Palette.BerryBlues `#FF4D648D`**, **Palette.BlueGray `#FF546E7A`**), y la animación de escala declarada (**1.075×/1.1×**, **1.05×/1.05×**) **no declara duración** ni se localizó su aplicación.
