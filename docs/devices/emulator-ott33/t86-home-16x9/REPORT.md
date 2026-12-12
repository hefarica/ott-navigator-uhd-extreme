# t86 — Home del original a 1280×720 (16:9)

Fecha: 2026-12-12 03:16 America/Bogota · `emulator-5568` (AVD ott33) · app original
`studio.scillarium.ottnavigator` **1.7.6.1** (versionCode 26110708), datos conservados.

## Resultado

**REACHED / CAPTURED.** El Home original es alcanzable a 1280×720@160; se capturó XML+PNG
frescos y se restauró el display a 1280×900@160.

## Display (antes / durante / después)

| momento | `wm size` | `wm density` |
|---|---|---|
| antes | Physical 1280×900 | Physical 160 |
| durante | Physical 1280×900 + **Override 1280×720** | 160 |
| después | Physical 1280×900 (sin override) | Physical 160 |

El PNG capturado mide **1280×720**. La restauración se ejecutó en `finally` y se verificó con
`wm size`/`wm density`.

## Captura

- Ruta: cold launch de `studio.scillarium.ottnavigator/.MainActivity` → **Home**
  (`am start -W`: Status ok, LaunchState COLD, TotalTime 1917 ms).
- Timestamp XML: **2026-12-12T03:16:24.8194712-05:00**.
- Viewport: **1280×720** (density 160).
- Etiquetas observadas: `Emisión en directo | Guía de TV | Biblioteca multimedia | 03:16 |
  sábado, 12 diciembre | Buscar | Emisoras de radio | Ajustes`.
- Foco observado: un único nodo `focused=true`, `android.view.View`, bounds `[0,0][1,1]`, sin
  `resource-id`/`content-desc`/texto. No se observó un nodo de contenido enfocado; se reporta
  como estado observado, sin inferir navegación.
- `home-1280x720.xml` — SHA-256 **48F147913B3718CD72D02F91A3317B112C187F0B6187287E5739C367590B0754**
- `home-1280x720.png` — SHA-256 **E51182E18BDC21EB6D49F4B7DF35A5F07D33A0E80F424A0056F8E14417033F06**

## studio.scillarium intacto

- Mismo `pm path`: `/data/app/~~NdNvmTY0fdb4zBOy9R75wA==/studio.scillarium.ottnavigator-WpzsI5pnPYWmN3Th7N7lrQ==/base.apk`.
- Mismo `versionName=1.7.6.1`, `versionCode=26110708`, `firstInstallTime=lastUpdateTime=2026-12-11 02:35:22`.
- `/data/data/studio.scillarium.ottnavigator` existe (`drwx------ 8 u0_a175 u0_a175 ... 2026-12-11 02:35`).
- No se instaló/desinstaló/limpió nada; solo `force-stop` + launch para cold start.
- No se abrió proveedor, panel, stream ni credenciales; no se modificaron ajustes ni se extrajeron
  claves.

## Archivos

`docs/devices/emulator-ott33/t86-home-16x9/`: `home-1280x720.xml`, `home-1280x720.png`,
`manifest.json`, `display-state.txt`, `REPORT.md`.
