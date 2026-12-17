# T115 — Controles: corregir resumen t67 (comas)

Fecha: 2026-12-12. Base t114/4373. No se instaló; t116 verifica. **Sin PASS.**

## Defecto t114

Único fallo: el resumen del índice táctil usaba puntos y coma:

- runtime/catálogo: `Doble toque; deslizamiento horizontal; deslizamiento vertical`
- t67: `Doble toque, deslizamiento horizontal, deslizamiento vertical`

## Corrección

Una sola cadena en `ControlsCatalog.pages[1].summary` cambiada a la t67 exacta con comas.
No se tocaron mando/táctil (ya exactos), filas UNKNOWN, no-editable, key mappings, geometría ni
`settings/player/APE/provider/studio`. El test de catálogo se actualizó al texto exacto.

## Tests / build

- `:app:testBaseDebugUnitTest` exit 0: **149 tests / 0 fallos**.
- `:app:assembleBaseRelease` exit 0.
- APK x86_64: **2.549.723 B**, SHA-256
  **ADCDA362C320C2A3853E149FE9CBC1F075B0CA99C26E08CD10CBD1EB223D50F8**.
- apksigner --verbose: v1/v2 true, 1 signer, exit 0.
- Freeze: `tools/rea0/frozen/uhd-extreme-home-t115-ADCDA362...50F8.apk` + SHA256SUMS.
- 4373/ECA34 intactos.

## Pendiente t116

Instalar ADCD con autorización DS-06; verificar el resumen táctil exacto (comas), que mando/táctil
siguen exactos, UNKNOWN no enfocable y geometría Home. No se declara PASS.
