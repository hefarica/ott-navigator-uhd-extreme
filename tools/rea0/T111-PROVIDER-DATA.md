# T111 — Home Settings: Datos del proveedor con estado real

Fecha: 2026-12-12. Base t110/2CEB. No se instaló; t112 verifica. **Sin PASS.**

## Implementación

- `SettingsPanel` fila **Datos del proveedor** abre `HomePanel.PROVIDER_DATA` (nuevo panel
  `ProviderDataPanel`). No abre el proveedor ni hace red.
- `ProviderDataCatalog` (UI-only) con orden estable:
  1. Conexión
  2. Panel
  3. Categorías
  4. Canales
  5. EPG
  6. Metadata
  7. Conexiones máximas permitidas (label t58 exacto)
  8. API version (t58, UNKNOWN: no está en AppUiState)
- Valores reales desde `AppUiState.ingest`:
  - Conexión: `connected` → Conectado/No conectado; subtítulo `status` saneado.
  - Panel: `panelLabel` solo si no contiene `://`, `@`, `?` ni `=`; si no, `UNKNOWN`.
  - Categorías: `categories.size`; Canales: `streams.size`; EPG: `epgListings.size`.
  - Metadata: `metadata.channels.size` + `stats.mappedEpg` (subtítulo `streams`/`withCurrent`).
  - Conexiones máximas permitidas: `maxConnections`.
  - API version: UNKNOWN.
- No se muestra `baseUrl`, `username`, `password`, `externalPlaylist` ni URL autenticada.
- Todas las filas son display-only vía `InfoPanel`: no clickable/focusable. Ningún control
  inventado, ninguna acción de red. `settings/`, player, APE, provider y studio intactos;
  HomeFocus/geometría sin cambios.

## Tests / build

- `:app:testBaseDebugUnitTest` exit 0: **145 tests / 0 fallos**.
- Nuevo `ProviderDataCatalogTest` 4/0: labels/orden, todas display-only, API version UNKNOWN,
  redacción de panel/status con URL/credenciales.
- `:app:assembleBaseRelease` exit 0.
- APK x86_64: **2.546.297 B**, SHA-256
  **FB28554627990DF50B8567BF14F6701C120669E372DCF9D91F9C1CEE7FC94026**.
- apksigner --verbose: v1/v2 true, 1 signer, exit 0.
- Freeze: `tools/rea0/frozen/uhd-extreme-home-t111-FB285546...4026.apk` + SHA256SUMS.
- 2CEB/ECA34 intactos.

## Filas conectadas vs UNKNOWN

Conectadas: Conexión, Panel, Categorías, Canales, EPG, Metadata, Conexiones máximas permitidas
(7). UNKNOWN: API version (1). Ninguna fila editable; no hay gates inventados.

## Pendiente t112

Instalar FB28 con autorización DS-06; abrir Ajustes→Datos del proveedor, verificar labels/orden,
estado real sin credenciales/URLs, UNKNOWN no enfocable, geometría Home. No se declara PASS.
