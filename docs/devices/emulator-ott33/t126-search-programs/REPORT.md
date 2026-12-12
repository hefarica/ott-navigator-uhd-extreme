# REPORT t126 — Búsqueda de canales y programas EPG (t125/APK 8992): **PASS**

Fecha: 2026-12-12 (America/Bogota) · `emulator-5568` (AVD ott33, API 33, x86_64) ·
APK verificado: **8992** (2.552.835 B, SHA-256 `8992AFD05988B9833EFE8CAEC5644C073523F0115FE7B4F3A037021CC0BD9C34`).

## Resultado: **PASS**

Buscar encuentra el canal y el programa EPG reales, la etiqueta del programa incluye canal+título,
la selección abre el reproductor en el canal correcto (`Canal Siete`), el query vacío no devuelve
filas y los duplicados del fixture se deduplican. `show_numbers` se conserva ON/OFF y la geometría
Home no cambia.

| criterio | resultado | evidencia |
|---|---|---|
| Búsqueda de canal y programa EPG; selección reproduce canal | **PASS** | `search-compare.json`: canal ON `7  Canal Siete`; programa ON `7  Canal Siete · Documental Nocturno`; selección → player `Canal Siete`, `UHDSWITCH result=requested format=MPEG_TS` (`selection.txt`) |
| Matcher vacío/duplicados testeado | **PASS** | query vacía → hint sin filas; fixture con 3 streams y 2 listings → 1 resultado de canal y 1 de programa (`dedup_ok=true`); `SearchMatcherTest` 6/0 |
| show_numbers/geometría; sin settings/player/APE/studio | **PASS** | OFF: `Canal Siete` y `Canal Siete · Documental Nocturno`; Home 1280×900 y 720p `GEOMETRY_PASS/38/[]`; `scope-fixture.txt` solo UI/matcher/test/docs/SHA256SUMS |
| Tests/build/evidencia | **PASS** | 166 tests/0; `assembleBaseRelease` exit 0; XML/PNG/JSON + `EVIDENCE-SHA256.txt` |

## Device

Fixture Xtream sintético local (host:8080; cuenta sintética no real) con:
- 3 filas de canal (duplicado `Canal Siete` 1001) y 2 listings EPG duplicados para `c7`;
- títulos EPG base64 `Documental Nocturno` (c7) y `Noticias Medianoche` (c101).

Comprobaciones:
- Query vacío: solo “Buscar por canales o programas”.
- `Canal`: un único `7  Canal Siete`.
- `Documental`: un único `7  Canal Siete · Documental Nocturno` (dedup de 2 listings).
- Selección del programa: player con `Canal Siete` y `playing live · Canal Siete`; log
  `UHDSWITCH result=requested reason=url format=MPEG_TS` (el reintento 4001 es del fixture, no de
  la selección).
- `show_numbers=false` (prefs + reinicio): `Canal Siete` y `Canal Siete · Documental Nocturno`.
- Home 1280×900/720p `GEOMETRY_PASS/38/[]`; `wm` restaurado; `studio.scillarium` intacto.
- Proveedor olvidado al terminar (`provider-forgotten.xml`: “credentials forgotten”); servidor
  local detenido.

## Alcance

`scope-fixture.txt`: solo `OriginalHome.kt`, `SearchMatcher.kt/test`, `T125-SEARCH-PROGRAMS.md` y
`frozen/SHA256SUMS.txt`; sin `settings/`, player, APE, provider, studio. La búsqueda no descarga
EPG: usa `state.ingest.epgListings` ya cargadas por el fixture.

## Evidencia

`app/port/docs/devices/emulator-ott33/t126-search-programs/`:
`search-compare.json`, `selection.txt`, `scope-fixture.txt`, `prefs-show-numbers-*.xml`,
`search-empty.xml`, `search-channel-on/off.xml`, `search-program-on/off.xml` (+ PNG),
`player-after-program.xml/png`, `provider-epg*.xml`, `provider-forgotten.xml`,
Home geometry 900/720 + verifies, `apksigner.txt`, `authorization.txt`, `install.txt`,
`gradle.log`, `EVIDENCE-SHA256.txt`, este informe.

## Límites

- Solo `emulator-5568` (API 33 x86_64); 0 PASS de Mi TV/Fire TV/genérico.
- Fixture local sintético, no proveedor real; EPG de prueba; sin 2h/RSS.
- `show_numbers` OFF por prefs + reinicio (no hay fila Home para ese ajuste).
- Sin commits (AGENTS.md).
