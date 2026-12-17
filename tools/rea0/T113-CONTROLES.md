# T113 — Home Settings: Controles con evidencia t67

Fecha: 2026-12-12. Base t112/FB28. No se instaló; t114 verifica. **Sin PASS.**

## Implementación

- `SettingsPanel` fila **Controles** abre `HomePanel.CONTROLES` (`ControlsPanel`).
- `ControlsCatalog` (UI-only) reproduce t67:
  - Índice: `Configurar el mando a distancia` (🆗 ← ↑ → ↓) y
    `Configuración de zonas táctiles` (Doble toque; deslizamiento horizontal; vertical).
  - Mando: 13 filas en orden t67 — OK/Abrir menú, ←/canal anterior, →/canal siguiente,
    ↑/lista de canales, ↓/archivo→programación, botones rojo/verde/amarillo/azul (premium),
    VOL-/VOL+ (premium), Buscar/Búsqueda por voz, Retroceso.
  - Táctil: 13 filas en orden t67, incluyendo las 7 zonas, el encabezado **DOBLE TOQUE** y las
    5 filas de doble toque; Centro→Abrir menú y Centro→Información sobre la emisión actual.
- Solo se muestran valores observados en t67. Las filas premium sin valor muestran `UNKNOWN`
  y el subtítulo `Esta función requiere premium`. Ninguna fila es editable y el modelo no tiene
  campo de keycode/acción: **0 mapeos de teclas, 0 valores o gates inventados**.
- Las dos filas de índice son navegables (abren su subpágina); el resto es display-only.
  No se tocó `settings/`, player, APE, provider ni studio; HomeFocus/geometría sin cambios.

## Filas conectadas vs UNKNOWN

- Mando: 6 filas con valor observado (OK, ←, →, ↑, ↓, Buscar) y 7 UNKNOWN (4 botones de color,
  VOL-, VOL+, Retroceso).
- Táctil: 2 filas con valor observado (Centro/Abrir menú, Centro/Información) y 10 UNKNOWN
  (zonas premium); 1 encabezado DOBLE TOQUE.
- Total: 8 filas con valor observado, 17 UNKNOWN, 1 encabezado; 0 editables/0 mapeos.

## Tests / build

- `:app:testBaseDebugUnitTest` exit 0: **149 tests / 0 fallos**.
- Nuevo `ControlsCatalogTest` 4/0: orden/labels índice, mando y táctil, flags premium y
  no-editable.
- `:app:assembleBaseRelease` exit 0.
- APK x86_64: **2.549.721 B**, SHA-256
  **43736B537258C1BE9FA14AD3A26444405A2CB755F56C2FBCA33E07CB648070F9**.
- apksigner --verbose: v1/v2 true, 1 signer, exit 0.
- Freeze: `tools/rea0/frozen/uhd-extreme-home-t113-43736B53...70F9.apk` + SHA256SUMS.
- FB28/ECA34 intactos.

## Pendiente t114

Instalar 4373 con autorización DS-06; abrir Ajustes→Controles, verificar labels/orden/subpáginas,
UNKNOWN no enfocable, ausencia de mapeos/valores/gates inventados y geometría Home. No se declara PASS.
