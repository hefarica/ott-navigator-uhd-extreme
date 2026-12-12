# REPORT t112 — Datos del proveedor (t111/APK FB28): **PASS**

Fecha: 2026-12-12 (America/Bogota) · `emulator-5568` (AVD ott33, API 33, x86_64) ·
APK verificado: **FB28** (2.546.297 B, SHA-256 `FB28554627990DF50B8567BF14F6701C120669E372DCF9D91F9C1CEE7FC94026`).

## Resultado: **PASS**

Ajustes→Datos del proveedor abre con el orden estable de t111, muestra estado real de
`IngestUiState` (sin baseUrl/usuario/contraseña/externalPlaylist ni URL autenticada), todas las
filas son display-only, y Home 1280×900/720p sigue `GEOMETRY_PASS/38/[]`.

| criterio | resultado | evidencia |
|---|---|---|
| Labels/orden t58/t62; datos reales sin credenciales/URLs | **PASS** | `labels-order-compare.json` (8/8 exact, sin missing/extra); `secret-scan.txt` (0 URLs/usuarios/claves); `state-nonfocusable.txt` |
| UNKNOWN no enfocable; sin settings/player/APE/provider/studio | **PASS** | todas las filas `focusable_ancestor=False`; `changed-files.txt` solo UI/catálogo/tests/docs; studio intacto |
| 0 controles/gates inventados | **PASS** | `no-invented-controls.txt`: `GeneralAboutRow` INFO/UNKNOWN, sin settingId/gateId; InfoPanel display-only |
| Tests/build y geometría Home | **PASS** | 145/0 (`ProviderDataCatalogTest` 4/0); assemble exit 0; Home 1280×900 y 720p `GEOMETRY_PASS/38/[]` |

## Labels/orden

Runtime, en orden: `Conexión`, `Panel`, `Categorías`, `Canales`, `EPG`, `Metadata`,
`Conexiones máximas permitidas`, `API version`. Título de sección `Datos del proveedor` (t62).
Los labels t58 exactos `Conexiones máximas permitidas` y `API version` están presentes; las otras
filas son los nombres de campo definidos por la tarea. Nota de alcance: t58 expone 55 etiquetas del
panel (incluye URL/usuario/contraseña); esta sección **no** las renderiza por la regla de no
mostrar credenciales/URLs autenticadas (decisión registrada en t111/T111-PROVIDER-DATA.md).

## Datos reales (IngestUiState) sin secretos

- Conexión: `No conectado`, subtítulo `not connected` (estado real, sin red).
- Panel: `UNKNOWN`, subtítulo `sin URL/credenciales` (redacción cuando el label puede ser URL).
- Categorías/Canales/EPG: `0`; Metadata `channels=0 · mappedEpg=0`, subtítulo `streams=0 · withCurrent=0`.
- Conexiones máximas permitidas: `1` (default/coerce ≥1 de IngestController; dato del panel).
- API version: `UNKNOWN`, subtítulo `sin campo en AppUiState`.

`secret-scan.txt`: `http=0`, `https=0`, `username=0`, `baseUrl=0`, `externalPlaylist=0`,
`token=0`, `@=0`; las 50 apariciones de "password" son el atributo uiautomator `password="false"`,
no valores. No hay URL autenticada ni query.

## UNKNOWN no enfocable / sin controles inventados

`state-nonfocusable.txt`: las 8 filas tienen `focusable_ancestor=False` (InfoPanel no añade
clickable/focusable). `ProviderDataCatalog` no tiene `settingId`, `gateId` ni acciones; todas las
filas son `GeneralAboutRow(INFO/UNKNOWN)`. `ProviderDataCatalogTest` 4/0 cubre orden/labels,
display-only, API version UNKNOWN y redacción de panel/status.

## Integridad / dispositivo

- Host sha256 = device sha256 = `fb285546…4026`; `apksigner` exit 0 (Verifies, v1/v2, 1 firmante,
  cert `e1885ea2…c9d4029`); `install -r -g` exit 0.
- `DS-06-LEAD-AUTHORIZATION-FB28.md` nombra el hash y `emulator-5568`.
- `studio.scillarium.ottnavigator`: misma ruta antes/después, nunca lanzado.
- Sin proveedor/streams; 0 marcadores `UHDSWITCH result=requested`/`UHDSTATS`.
- `wm size/density` restaurados a Physical 1280×900/160; Home 1280×900 y 1280×720@160 →
  `GEOMETRY_PASS/38/[]`.

## Evidencia

`app/port/docs/devices/emulator-ott33/t112-provider-data/`:
`labels-order-compare.json`, `secret-scan.txt`, `state-nonfocusable.txt`,
`no-invented-controls.txt`, `changed-files.txt`, `provider-data.xml/png`, `settings.xml`,
`home-geometry-1280x900.xml/png` + `verify-1280x900.json`,
`home-geometry-1280x720.xml/png` + `verify-1280x720.json`, `apksigner.txt`, `authorization.txt`,
`install.txt`, `gradle.log`, `EVIDENCE-SHA256.txt`, este informe.

## Límites

- Solo `emulator-5568` (API 33 x86_64); 0 PASS de Mi TV/Fire TV/genérico.
- Sin proveedor configurado: los valores mostrados son el estado real por defecto de
  `IngestUiState` (no conectado/0/1), no una sesión autenticada.
- Comparación t58/t62 XML/semántica; apariencia PNG no comparada.
- Sin commits (AGENTS.md).
