# REPORT t93 — BACK desde Buscar en C229: **FAIL (doble foco)**

Fecha: 2026-12-12 (America/Bogota) · `emulator-5568` (AVD ott33, API 33, x86_64) ·
APK verificado: **C229** (2.537.124 B, SHA-256 `C2290E3600300627835DE9FCDA8838F6384E37BB89C47EF7356EA1CA6BD8A7A6`).

## Resultado: **FAIL** de la aceptación t93

Mejora respecto a 4858 (antes el XML quedaba solo en `search`), pero **sigue sin cumplir**: tras un
BACK desde `uhd_home_search`, el XML muestra **dos** nodos con `focused=true`:
`uhd_home_live` **y** `uhd_home_search`, en las seis sondas (1280×900 y 1280×720 × 0/1/2 s).
La aceptación exige `focused=[uhd_home_live]`, `count=1`, sin search/radio ni doble foco. No se
declara PASS.

| criterio | resultado | evidencia |
|---|---|---|
| BACK desde search → único `uhd_home_live` a 0/1/2 s | **FAIL** | 6/6 sondas `[uhd_home_live, uhd_home_search]`, count=2 |
| BACK live/Guide/Library sin regresión | **PASS** | live→live; Guide→`uhd_home_guide`; Library→`uhd_home_library` |
| 1280×900 y 1280×720 `GEOMETRY_PASS/38/[]` | **PASS** | `control-1280x900/`, `control-1280x720/` |
| XML/PNG frescos; hash/firma/autorización; sin provider/studio | **PASS** | `apksigner.txt`, `authorization.txt`, `install.txt`, `logcat.txt` |

## Sondas search→BACK (C229)

Cada sonda: cold start → `DOWN` (search) → un BACK → dump a offset 0/1/2 s en dispositivo.

| sonda | focused | count | host_ms |
|---|---|---|---|
| 900-0s | `uhd_home_live, uhd_home_search` | 2 | 5147 |
| 900-1s | `uhd_home_live, uhd_home_search` | 2 | 3192 |
| 900-2s | `uhd_home_live, uhd_home_search` | 2 | 4323 |
| 720-0s | `uhd_home_live, uhd_home_search` | 2 | 2322 |
| 720-1s | `uhd_home_live, uhd_home_search` | 2 | 5286 |
| 720-2s | `uhd_home_live, uhd_home_search` | 2 | 4200 |

En el XML de `back-900-1s.xml`: `uhd_home_live` `focused=true` `[484,346][604,494]` y
`uhd_home_search` `focused=true` `[532,730][620,808]`. El clearFocus(force) + request live de t92
consigue que live aparezca, pero **no retira el foco de search**.

## Integridad

- Host sha256 = device sha256 = `c2290e36…a7a6`; `apksigner` exit 0 (Verifies, v1/v2, 1 firmante,
  cert `e1885ea2…c9d4029`); `install -r -g` exit 0.
- DS-06-LEAD-AUTHORIZATION-C229.md (sha `43410A90…CCF1`) nombra el hash y `emulator-5568`.
- `studio.scillarium.ottnavigator`: misma ruta antes/después, nunca lanzado.
- 0 marcadores `UHDSWITCH result=requested`/`UHDSTATS`; `wm` restaurado (Physical 1280×900/160);
  APK final en dispositivo = C229.
- Verificación de contrato t93: `:app:testBaseDebugUnitTest` exit 0 y `:app:assembleBaseRelease`
  exit 0 (GRADLE-LOCK released).

## Reparación necesaria (t94)

Tras transferir el foco a `uhd_home_live`, hay que **retirar el foco del nodo anterior** (search):
el XML sigue con `focused=true` en search. Líneas: limpiar el foco de accesibilidad/Compose del nodo
anterior además del `clearFocus(force)` global, o mover el foco en dos fases (clear → live → verificar
`search.focused=false`), y repetir las seis sondas XML 0/1/2 s exigiendo count=1. Mantener
geometría/DPAD y BACK Guide/Library.

## Evidencia

`app/port/docs/devices/emulator-ott33/t93-back-search/`:
`search-back-900-*/`, `search-back-720-*/` (XML; PNG a 0/1/2 s en 900), `control-1280x900/`,
`control-1280x720/`, `apksigner.txt`, `authorization.txt`, `install.txt`, `t93-sequence.log`,
`summary-final.json`, `EVIDENCE-SHA256.txt`, este informe.

## Límites

- Solo emulador API 33 x86_64; 0 PASS de Mi TV/Fire TV/genérico.
- Geometría XML/semántica; apariencia PNG no comparada.
- Cada offset 0/1/2 s es una prueba independiente con un BACK desde el mismo estado search; el dump
  inicia en ese offset (~2–2,5 s de latencia uiautomator).
- Sin commits (AGENTS.md).
