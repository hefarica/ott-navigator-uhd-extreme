# REPORT t140 — Home Radio (t139/APK AE2A): **PASS**

Fecha: 2026-12-12 (America/Bogota) · `emulator-5568` (API 33, x86_64) ·
APK verificado: **AE2A** (2.555.712 B, SHA-256 `AE2A4687FCEA8C94D5D3E30428086E42F50837231449F3824D3F11237CA70E64`).

## Resultado: **PASS**

Con un fixture local de categorías reales, Radio lista **solo** las emisoras de categorías Radio
(dedup de categoría/stream), conserva el estado vacío sin Radio, respeta `show_numbers` ON/OFF y
al seleccionar reproduce la emisora correcta. Sin proveedor real, sin calidad inferida y sin tocar
settings/player/APE/studio.

| criterio | resultado | evidencia |
|---|---|---|
| Solo categorías/streams Radio; vacío conservado | **PASS** | TV-only: `Sin emisoras cargadas.`; Radio fixture: solo `7  Radio Uno`, `101  Radio Dos`; TV y duplicados excluidos (`radio-compare.json`) |
| Selección reproduce streamId; show_numbers | **PASS** | Selección Radio Dos → player `playing live · Radio Dos`, `UHDSWITCH result=requested format=MPEG_TS`; ON `7  Radio Uno`/`101  Radio Dos`; OFF `Radio Uno`/`Radio Dos` |
| Sin red/proveedor/calidad; tests/geometría | **PASS** | fixture local únicamente, proveedor olvidado y servidor detenido; `quality_hits=[]`; 176/0; Home 900 y 720 `GEOMETRY_PASS/38/[]` |
| Sin settings/player/APE/studio | **PASS** | cambios t139 solo OriginalHome/RadioCatalog/test/T139/SHA256SUMS; cambios concurrentes de shader/player ajenos no tocados |

## Fixture y resultados

Fixture Xtream sintético local (no proveedor real):
- categorías TV + Radio + Radio FM, con categoría Radio duplicada;
- streams TV (1001), Radio Uno (1002, num 7, cat 201), Radio Dos (1003, num 101, categoryIds
  `["202"]`), Radio Uno duplicado.

Comprobaciones:
- **Sin Radio** (fixture TV-only): panel muestra exactamente `Sin emisoras cargadas.` (`radio-empty.xml`).
- **Con Radio**: lista 2 filas deduplicadas, sin `Canal TV`; `7  Radio Uno` y `101  Radio Dos`
  (`radio-on.xml`, `radio-compare.json` exact=true).
- **Selección**: Radio Dos → player con `playing live · Radio Dos`; `UHDSWITCH result=requested
  format=MPEG_TS`. El fixture no sirve media y el player reintenta (code 3003), pero la emisora y el
  `streamId` 1003 son los seleccionados por `RadioCatalog`/test.
- **show_numbers=false** (prefs + reinicio): `Radio Uno`, `Radio Dos` sin prefijo (`radio-off.xml`).
- Sin tags de calidad (`quality_hits=[]`); labels usan `ChannelRowFormatter`.

## Tests/geometría/alcance

- `:app:testBaseDebugUnitTest` exit 0: **176/0** (`RadioCatalogTest` 4/0); `assembleBaseRelease` exit 0.
- Home 1280×900 y 1280×720@160: `GEOMETRY_PASS/38/[]`; HomeFocusTest 6/0, HomeTagsTest 4/0.
- t139 cambia solo `OriginalHome.kt` (RadioPanel), `RadioCatalog.kt/test`, `T139-RADIO.md` y
  `SHA256SUMS`; sin settings/APE/provider/studio. Hay cambios concurrentes en
  PlaybackController/IngestionPlayerEngine/shaders de otra tarea, **no tocados** por t140.
- Fixture local detenido; proveedor olvidado (`provider-forgotten.xml`: “credentials forgotten”);
  `studio.scillarium` intacto; wm restaurado 1280×900/160.

## Evidencia

`app/port/docs/devices/emulator-ott33/t140-radio/`:
`radio-compare.json`, `fixture-note.txt`, `scope.txt`, `radio-empty.xml/png`, `radio-on.xml/png`,
`radio-off.xml/png`, `player-radio-dos.xml/png`, `selection.txt`,
`prefs-show-numbers-*.xml`, `provider-*.xml`, Home geometry 900/720 + verifies,
`apksigner.txt`, `authorization.txt`, `install.txt`, `gradle.log`, `EVIDENCE-SHA256.txt`, este
informe.

## Límites

- Solo `emulator-5568`; fixture Xtream sintético local, no proveedor real; sin media válida, el
  player reintenta (la selección/streamId sí se verifica).
- `show_numbers` OFF por prefs + reinicio (no hay fila Home para ese ajuste).
- Sin commits; cambios concurrentes de shader/player ajenos no forman parte de t140.
