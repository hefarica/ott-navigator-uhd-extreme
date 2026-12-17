# T105 — Home: sección Reproductor funcional (UI only)

Fecha: 2026-12-12. Base: t104/settings model existente (sin editar `settings/`).
No se instaló; t106 verifica. **Sin PASS.**

## Qué se implementó

- `SettingsPanel` → fila **Reproductor** abre `HomePanel.REPRODUCTOR`.
- Nuevo `ReproductorPanel` (en `ui/OriginalHome.kt`) con:
  - índice t62 en orden: Interfaz del reproductor, Imagen, Sonido y subtítulos,
    Configurar preferencias de códecs, Ajustes de códecs…, Red y errores,
    Tamaño del búfer de emisión…, Retardo antes del cambio rápido de canal,
    Temporizador de apagado;
  - subpáginas t62 15–19 con sus labels y orden;
  - back interno a la lista y back del panel a Home.
- Catálogo UI puro `ui/ReproductorCatalog.kt`: cada fila t62 tiene `settingId` **solo** si
  existe en `SettingsCatalog`; el resto queda `UNKNOWN`. No contiene valores ni defaults.
- Filas sustentadas:
  - `buffer_seconds` CHOICE (buffer top/Red)
  - `show_quality`, `auto_frame_rate` TOGGLE
  - `resize_mode`, `codec_mode`, `menu_hide_seconds`, `quick_switch_ms`, `retry_times` INFO
- Toggles/choices mutan por `UiActions.flipSetting/setSetting` (SettingsModel/Store existentes,
  gate-aware); los INFO y UNKNOWN no son clickable/focusable. Si `SettingsModel.gateState`
  rechaza una fila, se muestra el motivo y no es editable.
- No se tocó `settings/`, player, APE, proveedor, studio ni la geometría del Home.

## Tests

- `:app:testBaseDebugUnitTest` exit 0: **136 tests / 0 fallos**.
- Nuevo `ReproductorCatalogTest` 5/0:
  - orden/labels t62 del índice y de Imagen/Red;
  - todos los ids sustentados existen en SettingsCatalog y su kind coincide;
  - filas UNKNOWN sin settingId y no soportadas;
  - setValue/flip + snapshot/load idempotente de `buffer_seconds` y `show_quality`;
  - ids desconocidos no se cargan ni mutan.
- Tests previos (HomeFocus, HomeLayout, HomeTags, gating) verdes.

## Build / freeze

- `:app:assembleBaseRelease` exit 0.
- APK x86_64: **2.542.272 B**, SHA-256
  **70BD53D003EAF3F03F739F078662643699DCB768C2FF81BBADEE9CCADA7065D3**.
- apksigner --verbose: v1/v2 true, 1 signer, exit 0.
- Freeze: `tools/rea0/frozen/uhd-extreme-home-t105-70BD53D0...65D3.apk` + SHA256SUMS.
- 511F/DA5F/ECA34 intactos.

## Pendiente t106

Instalar T105 solo con autorización DS-06 en emulator-5568; abrir Ajustes→Reproductor, verificar
labels/orden, editar buffer/toggles y persistencia tras relanzar, comprobar UNKNOWN no enfocable
y gate; geometría Home 1280x900/16:9. No se declara PASS.
