# t193 — Verificación maxTextureSize y surface 480p: **PASS**

Fecha: 2026-12-12 (America/Bogota) · MiTV-AFMU1 API34 · t192 evidence revisada; tests/build
independientes. Sin commit, sin UI/settings, sin claim visual/4K.

## maxTextureSize y decisión

- `UHDCAP maxTextureSize=16383 fact=Measured(value=16383) glExtensions=109` (contexto EGL ES2
  offscreen; t192).
- `UhdPolicyInput.maxTextureSize` se usa para cap:
  `capWidth=min(3840, limit)`, `capHeight=min(2160, limit)`, incluso y nunca por debajo de
  presentado.
- Tests de política: `2048 -> 2048x2048 limited=true`; `16384 -> 3840x2160 limited=false`;
  Xiaomi **16383 > 3840/2160** → 4K canvas permitido por el límite de textura.
- Si el límite fuese < requerido, el canvas se recorta y `MAX_TEXTURE_SIZE_BELOW_4K`; no se
  declara 4K.

## Surface 480p / causa

- 720p: surface 1920×1080, source 1280×720 → canvas **3840×2160**, limited=false; ACTIVE
  `uhd-P3-2s effects=5`.
- 480p 4:3 SAR8:9: PlayerView `RESIZE_MODE_FIT` reduce la superficie de 1920×1080 a
  **1440×1080**; policy recalcula canvas **2880×2160**, limited=true. **N_D** frente al oracle
  1920×1080; no se falsifica 1920 ni se declara 4K. La causa es layout del PlayerView (fuera del
  scope de policy); no se corrige aquí.

## RSS

- Con canvas 3840×2160 ACTIVE: `TOTAL PSS=105105 KB`, `TOTAL RSS=174076 KB` (~170 MB), por debajo
  del umbral 350 MB. Es una medición de memoria, no una certificación de calidad.

## Gates

- `:app:testBaseDebugUnitTest`: **367/0**, exit 0.
- `:app:assembleBaseRelease`: **BUILD SUCCESSFUL**, exit 0.
- Sin UI/settings; sin commit; sin claim 4K.

## Evidencia

`docs/devices/xiaomi-real/t193-maxtexture-verify/`: `t192-evidence.txt`, `t192-review.txt`,
`policy-lines.txt`, `policy-tests.txt`, `claim-scope.txt`, `tests-build.txt`, `gradle.log`,
`REPORT.md`, `summary-final.json`, `EVIDENCE-SHA256.txt`.
