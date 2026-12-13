# t199 — Verificación 480p opción B: **PASS**

Fecha: 2026-12-13 (America/Bogota) · MiTV-AFMU1 API34 · t198 evidence; tests/build independientes.
Sin commit, sin claim visual/4K.

## Medición

- **720×480 SAR8:9**: PlayerView 16:9/FIT; `presented=1920x1080`, `canvas=3840x2160`,
  `active=2880x2160`, `pillarbox=480`, `canvasLimited=false`.
- **854×480**: `presented=1920x1080`, `canvas=3840x2160`, `active=3840x2160`, `pillarbox=0`.
- Superficie 1920×1080 conservada; no se reduce a 1440×1080.

## Geometría única

`UhdSurfacePlan` y `PlaybackShaderController` usan ambos `UhdGeometryResolver`; la región activa y
el pillarbox del surface plan coinciden con el canvas/active medidos. No hay segunda geometría ni
doble escalado en el PlayerView.

## Home intacto / scope

`OriginalHome.kt` solo tiene **2 inserciones**: el import de `UhdPlayerViewConfig` y
`UhdPlayerViewConfig.apply(this)` en el `PlayerView` del layer. No hay cambios de layout, rail,
tiles, contenido ni navegación de Home. La excepción de scope queda revisada y aceptada como
config-only.

## Gates

- `:app:testBaseDebugUnitTest`: **377/0**, exit 0.
- `:app:assembleBaseRelease`: **BUILD SUCCESSFUL**, exit 0.
- Sin commit; sin claim visual/4K.

## Límite

- La medición es capacidad de superficie/upscale; no acredita 4K de presentación ni calidad visual.
  `854x480` llega a canvas 3840 sin pillarbox, `720x480` 4:3 conserva 480 px de pillarbox.

## Evidencia

`docs/devices/xiaomi-real/t199-480p-verify/`: `t198-evidence.txt`, `home-diff.txt`,
`geometry-review.txt`, `tests-build.txt`, `gradle.log`, `REPORT.md`, `summary-final.json`,
`EVIDENCE-SHA256.txt`.
