# REPORT t123 — show_numbers en Live/Search (t122/APK 1CED): **PASS**

Fecha: 2026-12-12 (America/Bogota) · `emulator-5568` (AVD ott33, API 33, x86_64) ·
APK verificado: **1CED** (2.551.638 B, SHA-256 `1CED8B14808952B83AEE2777F53CBD303A5F3FCA59612CFEB375EA9B39D41936`).

## Resultado: **PASS**

Con `show_numbers` activo, Live y Search muestran `stream.num` real como prefijo; con el ajuste
desactivado muestran exactamente el nombre, sin prefijo y sin calidad añadida. Los tests/build y
la geometría Home pasan.

| criterio | resultado | evidencia |
|---|---|---|
| ON/OFF visible en Live/Search con stream.num | **PASS** | `live-on-channels.xml`: `7  Canal Siete`, `101  Noticias`; `live-off-channels.xml`: `Canal Siete`, `Noticias`; `search-on.xml`: `7  Canal Siete`; `search-off.xml`: `Canal Siete`; `on-off-compare.json` exact=true |
| Sin calidad inferida | **PASS** | nombres sin tag; `quality_hits=[]`; `ChannelRowFormatterTest` 4/0 |
| Tests/build y geometría | **PASS** | 160/0; `assembleBaseRelease` exit 0; Home 1280×900 y 720p `GEOMETRY_PASS/38/[]` |
| Sin settings/provider/player/APE/studio | **PASS** | `scope.txt`: solo OriginalHome.kt, ChannelRowFormatter.kt/test, T122 doc, SHA256SUMS; studio intacto |

## Device

Fuente de canales: **fixture Xtream sintético local** (servidor Python en host:8080, synthetic demo account (not a real credential),
nombres `Canal Siete` num 7 y `Noticias` num 101; sin calidad en el nombre). No es un proveedor
real; se olvidó al terminar (`live-after-forget.xml` vuelve a "Añadir proveedor").

- `show_numbers=true` (default): Live `7  Canal Siete`, `101  Noticias`; Search (`Canal`) `7  Canal Siete`.
- `show_numbers=false` (prefs + reinicio): Live `Canal Siete`, `Noticias`; Search `Canal Siete`.
- `on-off-compare.json`: `on_live/off_live/on_search/off_search = true`; `quality_hits=[]`.
- Capturas `live-on-channels.png`, `live-off.png`, `search-on.png`, `search-off.png`.

## Cambio visible / wiring

`LivePanel`/`SearchPanel` leen `state.settingsModel.isOn("show_numbers")` con
`remember(state.settingsRevision)` y pasan `stream.num` a `ChannelRowFormatter.format`; ON produce
`"<num>  <name>"`, OFF el nombre exacto. El cambio se comprobó alternando el ajuste persistido y
reiniciando (no hay control de `show_numbers` en la superficie Home de esta entrega; la
recomposición por `settingsRevision` está en el código). `streamId` sigue siendo la ruta de
playback (`ingestPlayLive`).

## Integridad / alcance

- Host sha = device sha `1ced8b14…1936`; apksigner v1/v2 1 firmante; auth 1CED.
- `studio.scillarium` intacto; `wm` restaurado 1280×900/160; sin red externa.
- `git diff` de t122: solo UI/formatter/test/docs/SHA256SUMS; sin settings/provider/player/APE/studio.
- El fixture local se apagó y el proveedor se olvidó; no quedan credenciales guardadas.

## Evidencia

`app/port/docs/devices/emulator-ott33/t123-show-numbers/`:
`on-off-compare.json`, `fixture-note.txt`, `scope.txt`, `prefs-show-numbers-*.xml`,
`live-on-channels.xml/png`, `live-off-channels.xml` + `live-off.png`, `search-on.xml/png`,
`search-off.xml/png`, `live-after-forget.xml`, Home geometry 900/720 + verifies,
`apksigner.txt`, `authorization.txt`, `install.txt`, `gradle.log`, `EVIDENCE-SHA256.txt`, este
informe.

## Límites

- Solo `emulator-5568` (API 33 x86_64); 0 PASS de Mi TV/Fire TV/genérico.
- Fixture Xtream sintético local, no proveedor real; el toggle se aplicó por prefs + reinicio (no
  hay fila Home para `show_numbers`); sin 2h/RSS.
- Sin commits (AGENTS.md).

