# T139 — Home Radio: emisoras reales de categorías Radio

Fecha: 2026-12-12. Base t138/6843 · APK **AE2A**. t140 verifica con fixture. **Sin PASS de dispositivo.**

## Implementación

- `RadioCatalog` puro (sin red/Android):
  - categorías `categoryName.contains("radio", ignoreCase = true)`, deduplicadas por `categoryId`;
  - emisoras de esas categorías por `categoryId` o en `categoryIds`, deduplicadas por `streamId`;
  - sin categoría/streams → lista vacía;
  - etiqueta con `ChannelRowFormatter` (respeta `show_numbers`).
- `RadioPanel` sustituye el placeholder:
  - conserva header y pestañas `Todas/Favoritas/Recientes`;
  - si no hay emisoras mantiene exactamente `Sin emisoras cargadas.`;
  - si hay, lista `PanelRow(MdiIcons.radio, label)` y al seleccionar llama
    `actions.ingestPlayLive(station.streamId)` + `onPlay()`;
  - lee `show_numbers` de SettingsModel observando `settingsRevision`.
- Sin llamadas de red/proveedor, sin calidad inferida, sin tocar settings/player/APE/studio;
  geometría del panel y HomeFocus intactos.

## Tests / build

- `:app:testBaseDebugUnitTest` exit 0: **176 tests / 0 fallos**.
- Nuevo `RadioCatalogTest` 4/0: vacío, solo Radio, duplicados de categoría/stream, label
  show_numbers ON/OFF y `streamId` real.
- `:app:assembleBaseRelease` exit 0.
- APK x86_64: **2.555.712 B**, SHA-256
  **AE2A4687FCEA8C94D5D3E30428086E42F50837231449F3824D3F11237CA70E64**.
- apksigner --verbose: v1/v2 true, 1 signer, exit 0.
- Freeze: `tools/rea0/frozen/uhd-extreme-home-t139-AE2A4687...0E64.apk` + SHA256SUMS.
- 6843/ECA34 intactos.

## Pendiente t140

Instalar AE2A con autorización DS-06; cargar fixture con categoría Radio y streams, abrir Radio,
comprobar solo emisoras Radio, show_numbers ON/OFF, selección reproduce el streamId correcto,
vacío sin categoría/streams, geometría/HomeFocus. No se declara PASS.
