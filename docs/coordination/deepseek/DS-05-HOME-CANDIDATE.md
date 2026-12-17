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
1280×720, 1920×1080, 2560×1440, 3840×2160 y 1280×900; `HomeTagsTest` verifica que el contrato
tipado contiene exactamente 38 tags únicos y el orden de los seis accesos.

## 3. Recibos de compilación

| Comando | Resultado |
|---|---|
| `:app:compileBaseDebugKotlin :app:testBaseDebugUnitTest` | **BUILD SUCCESSFUL 40s**, exit 0 |
| Suite `testBaseDebugUnitTest` | **116 tests / 0 fallos** (incluye `HomeLayoutTest` y `HomeTagsTest`) |
| `:app:assembleFullDebug :app:testFullDebugUnitTest` | **BUILD SUCCESSFUL 1m52s**, exit 0; full **112/0** (antes de `HomeTagsTest`) |
| `:app:assembleBaseRelease :app:assembleFullRelease` | **BUILD SUCCESSFUL 6m14s**, exit 0 |
| release base x86_64 | **2.531.175 B** `ECA34B2F…BB69895`; apksigner verify 0 |
| release full x86_64 | **2.516.482 B** `3F478BC7…1C283D8` (build anterior; no incluye últimos cambios de iconos) |
| debug x86_64 | **12.962.497 B** `FAA6E104…39737CDF`; apksigner verify 0 (build anterior a `HomeTags`) |

El APK release contiene cuatro entradas TTF: los tres activos nuevos (`roboto_condensed_regular`,
`roboto_condensed_semibold`, `material_icons`) y `res/RV.ttf` (3.316 B), no identificado en esta
revisión. No contiene `fira`, `mdi` ni `ott_wallpaper`.

AAPT: `com.hfrc.ottnavigator.uhdextreme`, versionName `0.1.0-phase1-base`, **minSdk 21**,
targetSdk 36. Firma release: SHA-256 `e1885ea23dad500fa0fc0960d7e43d16a38ab776d2eff28e390ec23bfc9d4029`.

Capturador preparado y validado sintácticamente: `tools/rea0/capture_candidate.ps1`. Exige
`UHD_UI_AUTHORIZED=1` y no se ha ejecutado; instala el APK, lanza MainActivity, dumpea
`uiautomator`, captura PNG y corre `--mode candidate`.

APK candidato compartido en
`...\UhdExtreme-Coordinacion\deepseek\DS-05-20261212\uhd-extreme-home-candidate-release.apk`
(2.531.175 B, `ECA34B2F…BB69895`). `apksigner verify`: **exit 0**, v1/v2 true, certificado
`e1885ea2…c9d4029`; apksigner advierte de entradas `META-INF/*.version` no protegidas por v1,
cubiertas por v2. Instalado en `emulator-5568` para la captura.

## 3.1 Captura real en emulador (2026-12-12)

Con autorización directa del usuario (“sigue”), `ott33` estaba libre (la app propia tenía el
foco), se instaló el release y se capturó:

- APK medido: **2.531.175 B** `ECA34B2F…BB69895` (release base x86_64).
- Serial `emulator-5568`; raster **1280×900**, densidad 160.
- XML: `docs/devices/evidence/candidate-home-20261212o/uhd-home.xml`.
- PNG: `candidate-home-20261212o/uhd-home.png` (1280×900).
- `verify-home-layout.py --mode candidate`: **exit 1**, `GEOMETRY_FAIL`,
  `reason="uhd_home_rail_icon_1: expected one node; found 0"`.

Lo que la captura **sí** demuestra: fondo, rail de 7 slots, grupo principal 360×148, tiles de
120, grupo inferior 264×78, reloj/fecha, etiquetas ES y acciones con `content-desc` y
clickable/focusable. Lo que **falla**: los 13 tags de icono no llegan al árbol de UI Automator
(el verificador aborta en el primero). Por eso el candidato **no es PASS** aunque la composición
visual se vea alineada.

## 4. Límites y siguiente gate

- **Sí se instaló y capturó** el APK en `emulator-5568` el 2026-12-12, sin abrir proveedor ni
  stream; el XML/PNG están en la evidencia. La captura demuestra la composición, no aceptación.
- `verify-home-layout.py --mode candidate` falla por los tags de icono; no se declara geometría
  observada completa ni PASS.
- Las etiquetas y acciones ya exponen texto/desc correctos; queda la semántica de los 13 nodos de
  icono (el contenedor Compose no se materializa en UI Automator con el tamaño exacto).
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
