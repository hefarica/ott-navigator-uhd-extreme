# T125 — Search: canales + programas EPG reales

Fecha: 2026-12-12. Base t124/1CED. No se instaló; t126 verifica. **Sin PASS.**

## Implementación

- Nuevo `SearchMatcher` puro (sin red ni Android):
  - query vacía/espacios → lista vacía;
  - canales: `ingest.streams.distinctBy(streamId)` + `name.contains(query)`;
  - programas: `ingest.epgListings.distinctBy(id|channel|title|start)` + `title.contains(query)`;
  - cada programa resuelve su canal por `epgChannelId == listing.channelId` o
    `== listing.epgId`; si el EPG cargado pertenece al `selectedStream`, ese es el fallback exacto;
    si no hay owner no se inventa canal y el resultado se omite;
  - etiquetas usan `ChannelRowFormatter` (respeta `show_numbers`) y `listing.title`.
- `SearchPanel` muestra resultados con icono live/calendar y canal+programa; al seleccionar
  cualquiera ejecuta `actions.ingestPlayLive(result.stream.streamId)` y `onPlay()` sobre el canal
  correcto. Mantiene el campo de búsqueda, `show_numbers`, Help y geometría.
- No se tocó `settings/`, player, APE, provider ni studio; no hay descarga ni llamada de red.

## Tests / build

- `:app:testBaseDebugUnitTest` exit 0: **166 tests / 0 fallos**.
- Nuevo `SearchMatcherTest` 6/0: vacío, canal, programa con owner, fallback selectedStream,
  duplicados de listing, canales+programas y ausencia de calidad inferida.
- `:app:assembleBaseRelease` exit 0.
- APK x86_64: **2.552.835 B**, SHA-256
  **8992AFD05988B9833EFE8CAEC5644C073523F0115FE7B4F3A037021CC0BD9C34**.
- apksigner --verbose: v1/v2 true, 1 signer, exit 0.
- Freeze: `tools/rea0/frozen/uhd-extreme-home-t125-8992AFD0...9C34.apk` + SHA256SUMS.
- 1CED/ECA34 intactos.

## Pendiente t126

Instalar 8992 con autorización DS-06; buscar un título de programa real y comprobar que aparece con
su canal y que al seleccionarlo reproduce ese canal; buscar un canal; comprobar query vacía,
sin duplicados, `show_numbers` ON/OFF y geometría Home. No se declara PASS.
