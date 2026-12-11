# DS-05 — Home candidato con activos independientes (B)

**Fecha:** 2026-12-12, America/Bogota.
**Decisión del usuario:** opción **B** — Roboto Condensed + Material Icons independientes.
**Checkout:** `app/port`, rama `fix/playback`, HEAD **`24eadac`** (sin commit nuevo).
**Estado:** candidato compilado; **candidate NOT_RUN** (sin ADB/UI dump); no es PASS.

## 1. Activos sustituidos

Se eliminaron del APK:

- `fira_condensed_regular.ttf`, `fira_condensed_semibold.ttf`, `fira_sans_regular.ttf`
- `mdi.ttf`
- `ott_wallpaper.jpg`

Se añadieron activos independientes:

| Activo | Repositorio/pin | SHA-256 | Licencia |
|---|---|---|---|
| Roboto Condensed variable | `google/fonts@97b86ff6f36da243cc5de16185f9e82eebec2970`, `ofl/robotocondensed/RobotoCondensed[wght].ttf` | `dace262a…09a8d0` | OFL 1.1 |
| Roboto Condensed Regular (instanciada 400) | derivada de la anterior con fontTools | `00e9b424…99d580` | OFL 1.1 |
| Roboto Condensed SemiBold (instanciada 600) | derivada de la anterior con fontTools | `dc02b3fc…df156517` | OFL 1.1 |
| Material Icons Regular | `google/material-design-icons@10ecc14790612ca8fd164e3f4ffe9c16fc50d5b7`, `font/MaterialIcons-Regular.ttf` | `ef149f08…5bedda` | Apache-2.0 |

Licencias completas: `docs/licenses/ROBOTO_CONDENSED_OFL.txt` y
`docs/licenses/MATERIAL_ICONS_APACHE.txt`.

El fondo ya no es una imagen: `WallpaperBackdrop()` dibuja un paisaje propio con `Canvas`
(colinas, sol y lago). No se copió ningún píxel del APK.

## 2. Geometría y semántica

`HomeLayout` se alineó al contrato medido de 38 elementos:

- rail 48 px (3.75 %), slot 38×48, icono 36, paso 50;
- grupo principal 360×148 en (484,346), tile 120×148, icono 72, etiqueta 112×52;
- grupo inferior 264×78 en (532,730), tile 88×78, icono 38, etiqueta 84×38;
- reloj/fecha borde derecho 1236, margen 44, top 32.

Se añadieron los 38 tags `uhd_home_*` con `Modifier.testTag` y
`testTagsAsResourceId = true` en la raíz. `HomeLayoutTest` verifica la geometría a
1280×720, 1920×1080, 2560×1440, 3840×2160 y 1280×900.

## 3. Recibos de compilación

| Comando | Resultado |
|---|---|
| `:app:compileBaseDebugKotlin :app:testBaseDebugUnitTest` | **BUILD SUCCESSFUL 2m21s**, exit 0 |
| Suite `testBaseDebugUnitTest` | **112 tests / 0 fallos** (23 suites) |
| `:app:assembleBaseDebug :app:assembleBaseRelease` | **BUILD SUCCESSFUL 3m59s**, exit 0 |
| `:app:assembleFullDebug :app:testFullDebugUnitTest` | **BUILD SUCCESSFUL 1m52s**, exit 0; full **112/0** |
| debug x86_64 | **12.962.497 B** `FAA6E104…39737CDF`; apksigner verify 0 |
| release x86_64 | **2.515.870 B** `42C01E94…4483C559`; apksigner verify 0 |

El APK release contiene cuatro entradas TTF: los tres activos nuevos (`roboto_condensed_regular`,
`roboto_condensed_semibold`, `material_icons`) y `res/RV.ttf` (3.316 B), no identificado en esta
revisión. No contiene `fira`, `mdi` ni `ott_wallpaper`.

## 4. Límites y siguiente gate

- **No se instaló ni ejecutó** el APK; no hay `uiautomator` ni XML del candidato. Por tanto
  `verify-home-layout.py --mode candidate` sigue **NOT_RUN**; no se declara geometría observada.
- Las etiquetas se han posicionado por caja, pero no se ha medido su bounds real en pantalla.
- El glifo de Material Icons no es idéntico al del APK; el contrato permite iconos propios.
- No se ejecutaron DPAD, BACK, foco ni persistencia.
- REA-0 sigue OPEN; la integración y la captura dependen del coordinador y de una ventana de
  `ott33` autorizada.

## 5. Archivos

- `app/src/main/kotlin/.../ui/HomeLayout.kt`
- `app/src/main/kotlin/.../ui/OriginalHome.kt`
- `app/src/test/kotlin/.../ui/HomeLayoutTest.kt`
- `app/src/main/res/font/roboto_condensed_regular.ttf`, `roboto_condensed_semibold.ttf`,
  `material_icons.ttf`
- `docs/licenses/ROBOTO_CONDENSED_OFL.txt`, `MATERIAL_ICONS_APACHE.txt`

**No se hace commit ni push.** El patch actualizado se entrega en la bandeja de coordinación.
