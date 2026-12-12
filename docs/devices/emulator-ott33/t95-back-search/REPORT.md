# REPORT t95 — BACK desde Buscar en DA5F: **PASS**

Fecha: 2026-12-12 (America/Bogota) · `emulator-5568` (AVD ott33, API 33, x86_64) ·
APK verificado: **DA5F** (2.537.405 B, SHA-256 `DA5F56D69ED632E9448F4EED224122A6549074FB23CD6A1320545B9D884AD445`).

## Resultado: **PASS** de la aceptación t95

El BACK desde `uhd_home_search` deja **un único** `uhd_home_live` a 0/1/2 s en 1280×900 y
1280×720, sin `search`/`radio` ni doble foco. Se conservan BACK live/Guide/Library, geometría
1280×900/720p, hash/firma/autorización e integridad del dispositivo.

| criterio | resultado | evidencia |
|---|---|---|
| BACK desde search → `focused=[uhd_home_live]`, count=1, 0/1/2 s (900 y 720) | **PASS** | `search-back-900-*/`, `search-back-720-*/` (6/6 count=1) |
| BACK live/Guide/Library sin regresión | **PASS** | live→live; Guide→`uhd_home_guide`; Library→`uhd_home_library` |
| 1280×900 y 1280×720 `GEOMETRY_PASS/38/issues=[]` | **PASS** | `control-1280x900/verify.json`, `control-1280x720/verify.json` |
| XML/PNG frescos; hash/firma/autorización; sin provider/studio | **PASS** | `apksigner.txt`, `authorization.txt`, `install.txt`, `logcat.txt` |

## Sondas search→BACK (DA5F)

Cada sonda: cold start → `DOWN` (search) → un BACK → dump a offset 0/1/2 s en dispositivo.

| sonda | focused | count | host_ms |
|---|---|---|---|
| 900-0s | `uhd_home_live` | 1 | 2186 |
| 900-1s | `uhd_home_live` | 1 | 3180 |
| 900-2s | `uhd_home_live` | 1 | 4268 |
| 720-0s | `uhd_home_live` | 1 | 2142 |
| 720-1s | `uhd_home_live` | 1 | 3114 |
| 720-2s | `uhd_home_live` | 1 | 4131 |

El fallo t93 (doble `[uhd_home_live, uhd_home_search]`) queda cerrado: en los XML solo aparece
`uhd_home_live` con `focused=true`; `uhd_home_search` ya no está enfocado.

## Política BACK y geometría

- BACK desde live → `uhd_home_live`.
- BACK desde Guide → `uhd_home_guide` (restaura el nodo que abrió la sección).
- BACK desde Library → `uhd_home_library`.
- Control 1280×900 y 1280×720@160 → `GEOMETRY_PASS`, `element_count=38`, `issues=[]`, 38/38 tags.

## Integridad

- Host sha256 = device sha256 = `da5f56d6…d445`; `apksigner` exit 0 (Verifies, v1/v2, 1 firmante,
  cert `e1885ea2…c9d4029`); `install -r -g` exit 0.
- DS-06-LEAD-AUTHORIZATION-DA5F.md (sha `FAF253F1…0FE0`) nombra el hash y `emulator-5568`.
- `studio.scillarium.ottnavigator`: misma ruta antes/después, nunca lanzado.
- 0 marcadores `UHDSWITCH result=requested`/`UHDSTATS`; `wm` restaurado (Physical 1280×900/160);
  APK final en dispositivo = DA5F.
- Verify del contrato t95: `:app:testBaseDebugUnitTest` exit 0 y `:app:assembleBaseRelease` exit 0
  (GRADLE-LOCK released).

## Evidencia

`app/port/docs/devices/emulator-ott33/t95-back-search/`:
`search-back-900-*/`, `search-back-720-*/` (XML + metas; PNG a 0/1/2 s en 900),
`control-1280x900/`, `control-1280x720/`, `apksigner.txt`, `authorization.txt`, `install.txt`,
`t95-sequence.log`, `summary-final.json`, `EVIDENCE-SHA256.txt`, este informe.

## Límites

- Solo emulador API 33 x86_64; 0 PASS de Mi TV/Fire TV/genérico.
- Geometría XML/semántica; apariencia PNG no comparada.
- Cada offset 0/1/2 s es una prueba independiente con un BACK desde el mismo estado search; el dump
  inicia en ese offset (~2–2,5 s de latencia uiautomator).
- Sin commits (AGENTS.md).
