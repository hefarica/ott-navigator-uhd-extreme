# t191 — Verificación UHD GL (round 2): **PASS de verificación; 480p N_D, no 4K**

Fecha: 2026-12-12 (America/Bogota) · MiTV-AFMU1 API34 · t190 evidence + independent static/RSS checks.
Sin commit, sin claim visual/4K.

## Resultado

El cableado policy/resolver/chain está en el player y el **720p alcanza el canvas 4K**
(3840×2160). El **480p 4:3 queda N_D**: el PlayerView reduce la superficie a 1440×1080 y el policy
recalcula un canvas 2880×2160 (`canvasLimited=true`). No se acepta 4K para esa fila.

| aceptación | resultado |
|---|---|
| Policy + chain cableados; no hardcode | **PASS** |
| 480p/720p multi-etapa y CAS después | **PASS** (720p effects=5; 480p effects=6; CAS after scale) |
| TUNNEL HOLD; sin UI/settings | **PASS** |
| Medición Xiaomi o N_D; sin claim 4K | **PASS** (720p oracle 4K; 480p N_D; sin 4K claim) |

## t190

- **720p**: surface 1920×1080, source 1280×720 → presented 1920×1080, canvas **3840×2160**,
  `canvasLimited=false`; `UHDGLES ACTIVE uhd-P3-2s effects=5 active=3840x2160 pillarbox=0`.
- **480p**: surface inicial 1920×1080 → canvas 3840×2160; PlayerView luego reduce surface a
  1440×1080 → policy presented 1440×1080, canvas **2880×2160**, `canvasLimited=true`; **N_D**
  frente al oracle 1920×1080, no 4K.
- El cambio de surface se **recalcula**: dos líneas `UHDTUNNEL policy` (1920 y 1440) con canvas
  distinto.
- TUNNEL: `hook=false path=GL_CHAIN requestTunneling=false`; queda HOLD. Sin UI/settings.

## maxTextureSize / RSS

- `maxTextureSize`: **N_D**. El probe usa `GL_MAX_TEXTURE_SIZE`, pero esta corrida no emitió el
  número; SurfaceFlinger reporta GLES ARM Mali-G310 OpenGL ES 3.2, no el límite numérico. No se
  afirma capacidad de textura 4K.
- RSS independiente (720p playing): `UHDSTATS rssMb` **124–128 MB**; `dumpsys meminfo` TOTAL PSS
  **124.904 KB**, TOTAL RSS **188.768 KB**. La corrida independiente no adjuntó la superficie
  (UHDGLES HOLD/N_D); t190 es la medición activa autoritativa.
- No 4K claim; no visual claim.

## Tests/build

- `:app:testBaseDebugUnitTest`: **351/0**, exit 0.
- `:app:assembleBaseRelease`: **BUILD SUCCESSFUL**, exit 0.
- Sin commit; sin UI/settings.

## Límites

- 480p es N_D por el shrink del PlayerView; se documenta como causa out-of-scope (layout del
  PlayerView, no policy de canvas). No se promociona como 4K.
- maxTexture numérico N_D; no se extrapola desde el modelo de GPU.
- La corrida RSS independiente no adjuntó surface; la geometría activa se toma de t190.

## Evidencia

`docs/devices/xiaomi-real/t191-uhdgl-verify/`: `t190-review.txt`, `t190-surface-policy.txt`,
`maxtexture-rss.txt`, `720p-surface-rss.txt`, `tests-build.txt`, `gradle.log`, `REPORT.md`,
`summary-final.json`, `EVIDENCE-SHA256.txt`.
