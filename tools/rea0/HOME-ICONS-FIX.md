# HOME-ICONS-FIX — 13 nodos semánticos de icono (t57)

Fecha: **2026-12-12** · Repo `app/port` · Candidato Home congelado de entrada:
`ECA34B2F3723F9E3CD9553E73A6B97B22D0055FF3B80AA1A61762B7CFBB69895`
(`docs/coordination/deepseek/DS-06-20261212/frozen/...`), **sin modificar ni sobrescribir**.

## 1. Síntoma y causa raíz

La captura independiente `docs/devices/evidence/candidate-home-20261212o/` abortaba en:

```json
{"status":"GEOMETRY_FAIL","reason":"uhd_home_rail_icon_1: expected one node; found 0"}
```

En el XML real los 13 iconos no existían como nodos accesibles: solo aparecían los
`android.widget.TextView` del glifo Mdi (sin `resource-id`) y los nodos de acción/rail. Los iconos
se implementaban con `AndroidView` + `View.AccessibilityDelegate` (`IconProbe`), que Compose no
materializaba en el árbol de UI Automator; además, el nodo de icono era **hermano** del nodo de
acción, no descendiente, así que no podía cumplir `parent: rail_slot_N` / `parent: live` del
contrato.

## 2. Solución (solo semántica, sin tocar geometría/composición visual)

Cambios en `app/src/main/kotlin/.../ui/OriginalHome.kt`:

- **`IconNode`** (`OriginalHome.kt:535`): un `Box` Compose de tamaño exacto del icono
  (`Modifier.size(sizeDp.dp)`) con semántica:
  - `testTag = <tag>_icon` (el `testTagsAsResourceId` existente lo publica como `resource-id`),
  - `contentDescription = "icono"`,
  - `role = Role.Image`.
  El glifo Mdi sigue dibujándose dentro, pero con `clearAndSetSemantics {}` (`:555`), de modo que
  UI Automator ve **un solo nodo cuadrado** y no un TextView extra.
- **Rail** (`RailItem`, `:369`): el `IconNode` vive **dentro** del `Box` clickable/focusable que
  ya tiene `semanticsTestTag = rail_slot_N`; el icono queda como descendiente del slot, centrado
  (36×36) dentro del área táctil 48×48 existente.
- **Acciones primarias** (`PrimaryActionTile`, `:476`): un único tile de 120×148 con
  `testTag = uhd_home_<action>`, `contentDescription = label`, `role = Button`, clickable y
  focusable. Dentro se colocan:
  - `IconNode` de 72×72 en `offset((120-72)/2, 20)`, y
  - el `BasicText` de etiqueta de 112×52 en `offset((120-112)/2, 84)` con `testTag = tag_label`.
  Las coordenadas absolutas son idénticas a las anteriores (main group 484,346).
- **Acciones secundarias** (`SecondaryActionTile`, `:588`): tile 88×78; icono 38×38 en
  `offset((88-38)/2, 2)`; etiqueta 84×38 en `offset((88-84)/2, 38)`.
- Se elimina `IconProbe`/`HomeIcon`/`HomeLabel`/`BottomIcon`/`BottomLabel` (ya no se usan) y sus
  imports Android (`View`, `AccessibilityNodeInfo`). **No** se cambian `HomeTags.kt`, el orden de
  composición, dimensiones, colores, fuentes, assets, player, APE ni el APK ECA34.

Los 13 iconos quedan: 7 rail (`uhd_home_rail_icon_1..7`, padre `uhd_home_rail_slot_N`) y 6 de
acción (`uhd_home_{live,guide,library,search,radio,settings}_icon`, padre `uhd_home_<action>`).

## 3. Contrato preservado

- `HomeTags` sigue con **38 tags únicos** (sin cambios; `HomeTagsTest`).
- Geometría del contrato intacta: rail 48 px, iconos 36/72/38 cuadrados, grupos 360×148 y 264×78,
  tiles/etiquetas en los mismos offsets; `HomeLayoutTest` sigue verde.
- **No se toca** `player/`, `core/`, `server/`, APE, assets ni el APK original
  `studio.scillarium`; el árbol de trabajo conserva los cambios previos del candidato Home, que
  esta tarea no modifica. ECA34 no se sobrescribe (hash comprobado antes/después).

## 4. Tests

Suite base `:app:testBaseDebugUnitTest` (Gradle serializado):

- **121 tests, 0 fallos** (>= 116 requerido).
- Nuevo `HomeIconSemanticsTest` (5 tests): 13 iconos únicos dentro de los 38 tags, relación
  icono→padre para rail y acciones, pairing rail icon/slot, y tamaños cuadrados 36/72/38 con la
  ratio primaria/secundaria 72/38.
- `HomeTagsTest`: 38 tags únicos. `HomeLayoutTest`: geometría 1280×900 y escalado.

## 5. Build release firmado y freeze content-addressed

Comando:

```powershell
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":app:assembleBaseRelease" -ExtraArguments "--console=plain"
```

Resultado: **BUILD SUCCESSFUL**, 3 APK base release (arm64-v8a/armeabi-v7a/x86_64), idénticos en
esta build. APK x86_64:

- tamaño: **2.531.201 B**
- SHA-256: **9674052D29DE4039E4027C221EE78F067E8B82DA55AFE1EB06461F3567469A02**
- `apksigner verify --verbose` → **exit 0**, `Verified using v1 scheme: true`,
  `v2: true`, `v3: false`, 1 signer.
- Freeze: `app/port/tools/rea0/frozen/uhd-extreme-home-icons-9674052D29DE4039E4027C221EE78F067E8B82DA55AFE1EB06461F3567469A02.apk`
  con `SHA256SUMS.txt` en la misma carpeta (hash verificado tras la copia).
- ECA34 intacto: `ECA34B2F3723F9E3CD9553E73A6B97B22D0055FF3B80AA1A61762B7CFBB69895`
  (mismo tamaño 2.531.175 B antes y después).

## 6. Límites / verificación pendiente

Esta tarea no ejecuta la captura visual ni UI Automator (la hará **device-verifier en t60**). La
corrección se apoya en la semántica Compose (`testTag` + `testTagsAsResourceId`, nodos de tamaño
fijo anidados bajo la acción) y en los tests de contrato; **no se declara PASS visual**. Si t60
observa que Compose no expone el nodo hijo (p. ej. por merging del clickable), el siguiente ajuste
sería marcar explícitamente el tile con `mergeDescendants = false` y repetir la captura; no se
puede verificar desde JVM sin dispositivo/AVD.

## 7. Archivos modificados

- `app/port/app/src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/ui/OriginalHome.kt`
- `app/port/app/src/test/kotlin/com/hfrc/ottnavigator/uhdextreme/ui/HomeIconSemanticsTest.kt`
- `app/port/tools/rea0/HOME-ICONS-FIX.md`
- `app/port/tools/rea0/frozen/uhd-extreme-home-icons-9674052D29DE4039E4027C221EE78F067E8B82DA55AFE1EB06461F3567469A02.apk`
- `app/port/tools/rea0/frozen/SHA256SUMS.txt`
