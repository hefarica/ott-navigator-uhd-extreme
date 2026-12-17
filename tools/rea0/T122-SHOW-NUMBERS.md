# T122 — Live/Search: show_numbers sobre XtreamLiveStream.num

Fecha: 2026-12-12. Base t121/3AE0. No se instaló; t123 verifica. **Sin PASS.**

## Implementación

- Nuevo formateador puro `ChannelRowFormatter.format(name, number, showNumbers)`:
  - ON → `number + "  " + name` (prefijo numérico real);
  - OFF → `name` exacto.
  No añade ni infiere calidad (`HD/FHD/UHD/4K`) y no usa `show_quality`.
- LivePanel lee el ajuste persistido efectivo:
  `state.settingsModel?.isOn("show_numbers") != false` (default actual si no hay modelo),
  y lo observa con `remember(state.settingsRevision)` para refrescar si cambia.
- La fila de Live usa `ChannelRowFormatter.format(stream.name, stream.num, showNumbers)` y
  conserva `stream.streamId` para `ingestPlayLive`.
- SearchPanel hace lo mismo sobre sus resultados filtrados.
- No se tocó `settings/`, provider, player, APE ni studio; HomeFocus/geometría sin cambios.

## Tests / build

- `:app:testBaseDebugUnitTest` exit 0: **160 tests / 0 fallos**.
- Nuevo `ChannelRowFormatterTest` 4/0: ON/OFF, número real, sin tag de calidad, 0/9999 literal.
- `:app:assembleBaseRelease` exit 0.
- APK x86_64: **2.551.638 B**, SHA-256
  **1CED8B14808952B83AEE2777F53CBD303A5F3FCA59612CFEB375EA9B39D41936**.
- apksigner --verbose: v1/v2 true, 1 signer, exit 0.
- Freeze: `tools/rea0/frozen/uhd-extreme-home-t122-1CED8B14...1936.apk` + SHA256SUMS.
- 3AE0/ECA34 intactos.

## Pendiente t123

Instalar 1CED con autorización DS-06; con show_numbers=true comprobar prefijo `num` en Live y
Search; con false comprobar ausencia de prefijo y nombre intacto; confirmar que no aparece ninguna
calidad inferida y que la geometría Home no cambia. No se declara PASS.
