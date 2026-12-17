# T73 — reparación de los 19 issues de t70 (Home semantics)

Fecha: 2026-12-12 (America/Bogota). Base: t57 iconos + t63 foco/DPAD/BACK en el árbol UI.
No se instaló nada; la verificación runtime es t74. **No se declara PASS.**

## Hallazgo real de t70 (XML, no supuesto)

`docs/devices/emulator-ott33/t70-retry/FAIL.md` + XML (SHA-256
`4C4BCD1BB0D75E3B4FC1BF0C14BBB7096AC4EC28822A4913B2056242D023757B`) muestran:

1. `uhd_home_rail_slot_1..7`: `content-desc=""`; la descripción estaba en un nodo hijo anónimo
   (`Buscar`, `TV en directo`, …), no en el nodo con testTag.
2. `uhd_home_{live,guide,library,search,radio,settings}`: `content-desc=""`; la etiqueta visible
   era un `TextView` hijo (`Emisión en directo`, `Guía de TV`, `Biblioteca multimedia`, `Buscar`,
   `Emisoras de radio`, `Ajustes`).
3. Iconos principales 72x64 (`[508,366][580,430]`) y secundarios 38x36
   (`[557,732][595,768]`); rail 36x36 correcto. Los bounds semánticos heredaban la altura de la
   línea de texto Mdi en lugar del box del icono.

## Corrección en UI (solo `OriginalHome.kt`)

### Nodo de acción único

`Modifier.homeActionNode(tag, label, activate)` concentra en **un solo** nodo semántico:

- `semantics { testTag; contentDescription = label; role = Button; onClick }`
- `focusable()` y `pointerInput { detectTapGestures }` para foco, click táctil y OK/ENTER
  (`onKeyEvent` para `Key.Enter`/`Key.DirectionCenter`).

Se eliminó `clickable()` de rail/tiles porque en t70 generaba un nodo exterior con el testTag y un
hijo con `content-desc`. Sin `clickable` no se separan las propiedades: el resource-id, el
`content-desc` de la acción/slot y `clickable/focusable/enabled` deben caer en el mismo nodo.
Los labels visibles se conservan con sus `testTag` (`*_label`), y el orden/geometría no cambia.

### Iconos de tamaño contractual

`IconNode` es ahora un Box **vacío, fijo y transparente** de `sizeDp.dp` (36/72/38) con
`testTag`, `contentDescription="icono"` y `role=Image`; el glifo Mdi se dibuja en un
`IconGlyph` **hermano**, oculto de accesibilidad (`clearAndSetSemantics`). Así el nodo semántico
mide exactamente el box y no la línea de texto:

- rail: box 36×36 centrado en el slot 48×48;
- main: box 72×72 en el offset 24/20 del tile 120×148;
- secondary: box 38×38 en el offset 25/2 del tile 88×78.

No se movieron tiles, labels, grupos, colores ni `HomeFocusPolicy`. `HomeTags` sigue con 38 tags.
El icono sigue siendo descendiente del nodo de acción/slot (padre del contrato).

## Build/tests y candidato

- `:app:testBaseDebugUnitTest` exit 0: **127 tests / 0 fallos**.
- `:app:assembleBaseRelease` exit 0.
- APK x86_64: **2.534.874 B**, SHA-256
  **5CC5767776AD18B721599C3AFFBF3E458E69F083C31012D6955875309551AB7B**.
- `apksigner verify --verbose`: exit 0, **v1 true, v2 true**, 1 signer.
- Freeze: `app/port/tools/rea0/frozen/uhd-extreme-home-t73-5CC5767776AD18B721599C3AFFBF3E458E69F083C31012D6955875309551AB7B.apk`
  y `SHA256SUMS.txt`.
- ECA34 (`ECA34B2F…6895`) y DC9C (`DC9CDA28…DDFB1`) intactos; no se instaló ninguno.
- No se tocó player/core/APE/proveedor/`studio.scillarium`.

## Verificación pendiente t74

No se ejecutó `verify-home-layout.py` sobre una captura nueva porque t73 no está autorizado para
instalar en `emulator-5568`. Por tanto **no se afirma GEOMETRY_PASS ni issues=[]**: el XML/PNG y el
verifier deben ejecutarse en t74 con este hash. El candidato está congelado para eso.
