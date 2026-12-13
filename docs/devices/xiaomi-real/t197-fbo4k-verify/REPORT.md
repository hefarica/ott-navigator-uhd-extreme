# t197 — Verificación FBO 4K y cap de policy: **PASS**

Fecha: 2026-12-13 (America/Bogota) · MiTV-AFMU1 API34 · t194 evidence revisada; tests/build
independientes. Sin commit, sin claim 4K.

## FBO 4K y viewport

`UHDCAP` de t194:

- `maxTextureSize=16383` (Measured), `viewport=16383x16383`, GLES `OpenGL ES 3.2`.
- `colorBufferFloat=true`, 109 extensiones.
- FBO real 3840×2160:
  - RGBA8 `internal=0x8058` → `status=0x8cd5 complete=true`;
  - RGBA1010102 `internal=0x8059` → `complete=true`;
  - R11F_G11F_B10F `internal=0x8c3a` → `complete=true`.

Los tres formatos están COMPLETE con viewport medido; no se extrapola de una etiqueta.

## Cap de policy

- `fbo4kSupported=false` → canvas **1920×1080**, `canvasLimited=true`, causa
  `FBO_4K_INCOMPLETE` (test `policy limits the canvas when the real 4K FBO is incomplete`).
- `fbo4kSupported=true/null` mantiene el canvas 3840×2160 (comportamiento previo); en Xiaomi el
  probe da **true**, por lo que el cap no se activa.
- `maxTextureSize=16383` > 3840/2160, sin cap de textura.

## Cambios fuera de scope revisados

- `core/uhd` policy: campo `fbo4kSupported` (default null), cap condicional 1920×1080 y causa;
  aditivo, no altera true/null.
- `playback/PlaybackController`: guarda el reporte, loguea fbo4k y lo pasa al policy; sin reescribir
  la ruta.
- `playback/TunnelRouting`: parámetro opcional `fbo4kSupported` forwarded; no inventa ruta.
- Tests: **377/0**; `assembleBaseRelease` **BUILD SUCCESSFUL**. Sin UI/settings.

## Claim / commit

- FBO COMPLETE es capacidad de render; **no se declara 4K** de presentación ni calidad.
- Sin commit. La corrida independiente sin playback no emitió `UHDCAP` (el probe corre en el
  flujo de reproducción); la medición FBO válida es la de t194, revisada arriba.

## Evidencia

`docs/devices/xiaomi-real/t197-fbo4k-verify/`: `t194-fbo4k.txt`, `policy-fbo-test.txt`,
`out-of-scope-review.txt`, `tests-build.txt`, `gradle.log`, `independent-uhdcap.txt` (intento sin
playback), `REPORT.md`, `summary-final.json`, `EVIDENCE-SHA256.txt`.
