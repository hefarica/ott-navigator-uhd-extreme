# T130 — Home Visual: glifos rail, reloj/fecha y jerarquía de tinta

Fecha: 2026-12-12. Base t129/8992 · APK **5F3C**. t131 verifica con nuevo diff. **Sin PASS visual.**

## Cambios de apariencia (solo UI)

- `HomeVisualSpec` nuevo, con:
  - tamaños de glifo del rail por slot a 1280×720: **23, 21, 23, 25, 24, 24, 21** (los nodos
    semánticos siguen siendo 36; solo cambia la fuente dibujada), aplicados a los slots 1..7
    incluidos **2, 3 y 7**;
  - escala del reloj `0.69` (32→22,08 sp; bbox esperado ≈48×15);
  - fecha 24 sp con tracking `-2 sp`, conservando la caja/altura de 32 dp;
  - tinta rail/primaria **#9A9A9A**, secundaria **#727272**, reloj/fecha **#A2A2A2**.
- `IconGlyph` acepta un `fontSizeDp` separado del `sizeDp` de caja; el nodo de 36/72/38 no se
  redimensiona. `RailItem` recibe el tamaño por índice.
- Colores aplicados solo a Home: iconos/labels primarios, iconos/labels secundarios, glifos del
  rail y Clock/Date. No se cambió `OriginalLook.text` global ni otros paneles.
- Sin mover `mainGroup`, rail, tiles, labels, clockRight/clockTop, HomeFocus/DPAD ni las 38 tags.
  Sin activos propietarios: siguen los Material Icons (Apache-2.0), Fira/Roboto Condensed y
  wallpaper propio ya existentes.

## Límites conocidos

- Los glifos 2/3/7 siguen siendo Material Icons (no se copian los glifos propietarios); se corrige
  escala/brillo, no identidad exacta del set.
- El fondo autorizado (wallpaper) no se toca.
- El diff nuevo debe producirlo t131 sobre el APK 5F3C; no se declara PASS.

## Tests / build

- `:app:testBaseDebugUnitTest` exit 0: **170 tests / 0 fallos**.
- Nuevo `HomeVisualSpecTest` 4/0: tamaños por slot, escalado 1080p, legacy 1280×900, clock/date
  y niveles de gris; `HomeTagsTest` 38 tags, `HomeLayout*` y `HomeFocus*` verdes.
- `:app:assembleBaseRelease` exit 0.
- APK x86_64: **2.553.800 B**, SHA-256
  **5F3C27006D3FE8D40D42509D75B9763ADDF3CD4175E6C934D3D3D8AA8F73B82B**.
- apksigner --verbose: v1/v2 true, 1 signer, exit 0.
- Freeze: `tools/rea0/frozen/uhd-extreme-home-t130-5F3C2700...B82B.apk` + SHA256SUMS.
- 8992/ECA34 intactos.

## Pendiente t131

Instalar 5F3C con autorización DS-06 y ejecutar el diff visual contra la referencia 1280×720:
comprobar reducción de glifos rail (slots 2/3/7), clock ~48×15, date ~160×23, tinta #9A/#72/#A2,
38 tags/bounds/HomeFocus y geometría; publicar nuevo PNG/JSON reproducible. No se declara PASS.
