# HOME-NAV-FIX — foco, DPAD y BACK (t63, actualizado t77)

Fecha: **2026-12-12** · Repo `app/port` · Base: t57 Home icons (APK ECA34 no se toca).
Candidato t63: `app/port/tools/rea0/frozen/uhd-extreme-home-nav-DC9CDA28...apk`.
Candidato t77: APK nuevo tras `focusTarget` + iconos cuadrados (ver T77-REPAIR.md).

## 1. Política de foco (estable y explícita)

- **Foco inicial:** `uhd_home_live` (primer tile del grupo principal). Se solicita con
  `FocusRequester` después del primer frame (`LaunchedEffect(panel)`), no depende del foco
  espacial de Compose.
- **Grafo DPAD:** `HomeFocusPolicy` (`HomeFocus.kt:17`) define cada arista. Cada nodo
  focusable (`homeActionNode`) maneja las cuatro direcciones con `onDirection` y aplica
  `moveHomeFocus`; el root añade `focusTarget()` + `onPreviewKeyEvent` como respaldo. Si
  `focusedHomeId` aún es null, el root no consume y deja actuar al nodo enfocado. Se consume
  siempre una dirección en un borde para que Compose no salte de grupo.
- **BACK:** `BackHandler(enabled = true)` (`OriginalHome.kt:198`).
  - En HOME: consume BACK, **no sale** de la app y **re-ancla el foco a `uhd_home_live`**
    (reset explícito, no mantiene el id anterior; `BACK_AT_HOME_EXITS = false`). La petición
    se hace en el **mismo evento BACK**, tras el frame, y se reintenta a **600/1200/2000 ms**
    (t83) para cubrir el teardown de foco; el root también restaura si Android pierde el foco.
    `retryHomeFocus` no roba foco si el usuario ya movió. Es la política estable.
  - En una sección: cierra a HOME y restaura el último id lógico del Home (`restoreTarget`), o
    `uhd_home_live` si el id ya no existe.

| desde | LEFT | RIGHT | UP | DOWN |
|---|---|---|---|---|
| `uhd_home_live` | `rail_slot_7` | `guide` | `rail_slot_2` | `search` |
| `uhd_home_guide` | `live` | `library` | `rail_slot_3` | `radio` |
| `uhd_home_library` | `guide` | borde (no-op) | `rail_slot_4` | `settings` |
| `uhd_home_search` | borde (no-op) | `radio` | `live` | `live` |
| `uhd_home_radio` | `search` | `settings` | `guide` | `guide` |
| `uhd_home_settings` | `radio` | borde (no-op) | `library` | `library` |
| `rail_slot_1` (Search) | borde | `search` | borde | `rail_slot_2` |
| `rail_slot_2..6` | borde | acción semántica (Live/Guide/Library/Radio/Settings) | slot anterior | slot siguiente |
| `rail_slot_7` (Home) | borde | `live` | `rail_slot_6` | borde (no-op) |

Los no-op de borde son intencionales y documentados: no son saltos a otro grupo.
Correcciones directas de t59: Search LEFT ya no va a main Live; Settings RIGHT ya no va a main
Library; Radio DOWN ya no es no-op (va a Guide por columna semántica); rail Home DOWN ya no va a
main Live (borde).

## 2. Implementación

- `HomeFocus.kt` (nuevo): enum de dirección, `FOCUSABLE` (7 rail + 6 acciones), `next()` con la
  tabla anterior, `restoreTarget()` y política BACK.
- `OriginalHome.kt`:
  - `requestHomeFocus()` / `openPanel()` / `closeHome()` (`:157-174`).
  - `handleHomeKey()` (`:176`) mapea Key.Direction* y consume todas las flechas en HOME.
  - `BackHandler(enabled = true)` (`:198`) aplica la política BACK; `LaunchedEffect(panel)` (`:207`)
    restaura el foco al volver a HOME.
  - `RailItem` (`:449`), `PrimaryActionTile` (`:575`) y `SecondaryActionTile` (`:708`) reciben un
    `FocusRequester`, publican `onFocusChanged` con el tag lógico y dibujan un borde de foco
    (2 dp, dentro del tile) sin cambiar tamaño/posición. La geometría de t57 queda intacta.
- Todos los `onClose`/`onHome` de los paneles usan `closeHome()`, de modo que el botón de cierre y
  BACK comparten la misma restauración.

## 3. Tests

`:app:testBaseDebugUnitTest` → **127 tests / 0 fallos** (>=116). Nuevo `HomeFocusTest` 6/0:
foco inicial/13 nodos, clamp rail y Home DOWN, bordes Search/Settings y Radio DOWN, mapeo por
columna, alcanzabilidad de los 13 nodos desde initial, y política BACK (no exit, restauración por
id disponible).

`HomeTagsTest` 4/0 (38 únicos) y `HomeLayoutTest`/`HomeIconSemanticsTest` siguen verdes.

## 4. Release firmado y freeze

```
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":app:assembleBaseRelease" -ExtraArguments "--console=plain"
```
BUILD SUCCESSFUL. `app-base-x86_64-release.apk`:
- tamaño **2.533.976 B**
- SHA-256 **DC9CDA28DDAA28F26808590DA08D8A28CF8546B54847382F50B29801515DDFB1**
- `apksigner verify --verbose` exit 0, **v1=true, v2=true**, 1 signer.
- freeze: `app/port/tools/rea0/frozen/uhd-extreme-home-nav-DC9CDA28DDAA28F26808590DA08D8A28CF8546B54847382F50B29801515DDFB1.apk`
  y `SHA256SUMS.txt` (hash verificado).

ECA34 sigue intacto (`ECA34B2F...69895`, 2.531.175 B). No se tocó player, APE, provider, assets
ni `studio.scillarium`; el delta de t63 está limitado a UI/tests/tools de freeze.

## 5. Límites

La verificación runtime independiente es **t64** (y la captura de 9674 sigue bloqueada hasta la
autorización DS-06). Este documento no declara PASS visual ni de dispositivo: prueba la política y
el build firmado. Si t64 observa que el foco inicial no se aplica en el primer frame, el fallback
del key handler enfoca `uhd_home_live` en la primera flecha; si observa merging de semántica,
habría que ajustar el tile, pero no se puede verificar desde JVM.

## 6. Archivos

- `app/port/app/src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/ui/HomeFocus.kt` (nuevo)
- `app/port/app/src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/ui/OriginalHome.kt`
- `app/port/app/src/test/kotlin/com/hfrc/ottnavigator/uhdextreme/ui/HomeFocusTest.kt` (nuevo)
- `app/port/tools/rea0/HOME-NAV-FIX.md` (este documento)
- `app/port/tools/rea0/HOME-NAV-VERIFY.txt`
- `app/port/tools/rea0/frozen/uhd-extreme-home-nav-DC9CDA28...apk` y `SHA256SUMS.txt`
