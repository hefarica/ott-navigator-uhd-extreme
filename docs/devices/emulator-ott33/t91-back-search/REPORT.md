# REPORT t91 — BACK desde Buscar en 4858: **FAIL**

Fecha: 2026-12-12 (America/Bogota) · `emulator-5568` (AVD ott33, API 33, x86_64) ·
APK verificado: **4858** (2.537.846 B, SHA-256 `48585F1D1AD6C023E93238F2C91DC8AFF3E65362BDABD9E631C97D6BBE32DA96`).

## Resultado: **FAIL** de la aceptación t91

La geometría sigue PASS y la política BACK live/Guide/Library se conserva, pero **el borde
BACK-desde-Buscar no está resuelto**: con foco en `uhd_home_search`, un BACK deja el foco en
`uhd_home_search` a 0 s, 1 s y 2 s (seis sondas: 1280×900 y 1280×720 × 0/1/2 s). No aparece
`uhd_home_live` en el XML en ninguna de las seis. No se declara PASS.

| criterio | resultado | evidencia |
|---|---|---|
| BACK desde search → único `uhd_home_live` a 0/1/2 s | **FAIL** | `search-back-900-*`, `search-back-720-*`: focused=`uhd_home_search` en 6/6 |
| BACK live/Guide/Library sin regresión | **PASS** | live→live; Guide→`uhd_home_guide`; Library→`uhd_home_library` (`extra-policy/`) |
| 1280×900 y 1280×720 con GEOMETRY_PASS/38/[] | **PASS** | `control-1280x900/`, `control-1280x720/` |
| XML/PNG frescos; hash/firma/autorización; sin provider/studio | **PASS** | `apksigner.txt`, `authorization.txt`, `install.txt`, `logcat.txt` |

## Detalle BACK-desde-search (4858)

Cada sonda parte de cold start, `DOWN` deja `uhd_home_search`, se pulsa **un** BACK y se lanza el
dump a offset 0/1/2 s en dispositivo:

| sonda | focused tras BACK | count | host_ms |
|---|---|---|---|
| 900-0s | `uhd_home_search` | 1 | 2250 |
| 900-1s | `uhd_home_search` | 1 | 3203 |
| 900-2s | `uhd_home_search` | 1 | 8531 |
| 720-0s | `uhd_home_search` | 1 | 3012 |
| 720-1s | `uhd_home_search` | 1 | 3304 |
| 720-2s | `uhd_home_search` | 1 | 6925 |

- Es un único foco (no doble), pero **es search, no live**. En el segundo/tercer BACK desde search
  aparece `[uhd_home_live, uhd_home_search]` (dos focos) y desde radio `[uhd_home_live, uhd_home_radio]`.
- La estabilización de t90 (`backStabilizing`, live forzado cada 100 ms durante 5.1 s) no se refleja
  en el XML en el primer BACK desde search: el primer BACK no mueve el foco observable; el segundo
  añade live sin retirar search. Es el mismo defecto funcional del borde t89, no resuelto.
- No es un fallo del arnés: la misma secuencia desde live sí deja live, y Guide/Library restauran su
  nodo; el estado pre-BACK se verificó (`search-$label.xml` con focused search único).

## Integridad

- Host sha256 = device sha256 = `48585f1d…32da96`; `apksigner` exit 0 (Verifies, v1/v2, 1 firmante,
  cert `e1885ea2…c9d4029`); `install -r -g` exit 0.
- DS-06-LEAD-AUTHORIZATION-4858.md (sha `119B738C…E90E`) nombra el hash y `emulator-5568`.
- `studio.scillarium.ottnavigator`: misma ruta antes/después, nunca lanzado.
- 0 marcadores `UHDSWITCH result=requested`/`UHDSTATS`; `wm` restaurado (Physical 1280×900/160);
  APK final en dispositivo = 4858.

## Reparación necesaria

El primer BACK desde un nodo de la fila secundaria (`search`, y también `radio`) debe mover el foco
observable (XML) a `uhd_home_live` **único** a 0/1/2 s. Forzar `requestFocus` repetidamente no basta
si el primer BACK no llega al `BackHandler`/no actualiza el foco de accesibilidad. Posibles líneas
para t92: interceptar BACK en el nodo enfocado o en el preview del root y limpiar el foco anterior
antes de pedir live; comprobar el efecto con el mismo método XML 0/1/2 s; no tocar geometría/DPAD.

## Evidencia

`app/port/docs/devices/emulator-ott33/t91-back-search/`:
`search-back-900-*/`, `search-back-720-*/` (XML + PNG + meta), `control-1280x900/`,
`control-1280x720/`, `extra-policy/` (q0–q5, s0–s7, policy-results.txt), `apksigner.txt`,
`authorization.txt`, `install.txt`, `t91-sequence.log`, `EVIDENCE-SHA256.txt`, este informe.

## Límites

- Solo emulador API 33 x86_64; 0 PASS de Mi TV/Fire TV/genérico.
- Geometría XML/semántica; apariencia PNG no comparada.
- La sonda 0/1/2 s inicia el dump en ese offset (uiautomator ~2–2.5 s); cada offset es una prueba
  independiente con un BACK, desde el mismo estado search.
- Sin commits (AGENTS.md).
