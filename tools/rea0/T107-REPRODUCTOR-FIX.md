# T107 — Reproductor: labels t62, orden, filas REPRODUCCIÓN y refresh live

Fecha: 2026-12-12. Base t106/70BD. No se instaló; t108 verifica. **Sin PASS.**

## Correcciones

1. **Labels exactos t62:**
   - `Zoom, %` (coma, antes `Zoom; %`).
   - `Dónde mostrar el estado (búfer, volumen)` (coma, antes `;`).
2. **Codecs order:** `Usar decodificador de audio de software` antes de
   `Calidad del códec de hardware`, como t62 (18_reproductor_sub_codecs).
3. **8 filas REPRODUCCIÓN t62** añadidas al índice después de `Tamaño del búfer de emisión…`,
   en orden y sin settingId (INFO/UNKNOWN, no enfocables):
   - Atrás desde el reproductor
   - Detener la reproducción
   - ⌂ Entrar automáticamente en el modo imagen en imagen del sistema al cambiar del reproductor a la pantalla de inicio
   - Sonido con la pantalla apagada
   - Posición de la imagen en imagen
   - Tamaño de la imagen en imagen
   - Selección de códecs para imagen en imagen
   - Retardo antes del cambio rápido de canal (INFO `quick_switch_ms`, solo lectura)
4. **Refresh tras mutación aceptada:** `ReproductorPanel` ya observaba `settingsRevision`; ahora
   las filas usan `key = label + "#" + revision` en `items`, de modo que una mutación aceptada
   recrea la fila y recalcula el valor visible (buffer 90, show_quality OFF) sin relanzar.
5. **Gate:** ninguna fila t62 del Reproductor mapea a un `SettingSpec` con `gateId`; no se inventó
   ninguno. `SettingsModel`/`SettingsGate` sigue aplicándose en el modelo (tests 6/0) y el panel
   consulta `gateState`/deshabilita si existiera, pero **el gate no es ejercitable en esta sección**
   y así se documenta.

No se tocó `settings/`, player, APE, proveedor, studio ni geometría Home.

## Tests / build

- `:app:testBaseDebugUnitTest` exit 0: **137 tests / 0 fallos**.
- Nuevo/actualizado `ReproductorCatalogTest`: top t62 con las 8 filas, labels exactos,
  orden de codecs, ids/kind, UNKNOWN no soportados, snapshot/load y desconocidos.
- `:app:assembleBaseRelease` exit 0.
- APK x86_64: **2.541.788 B**, SHA-256
  **B6D6245BBD6FBAF73F861CADE8DB3D5105392EF7A33E17BEA0B8035EA88A2E68**.
- apksigner --verbose: v1/v2 true, 1 signer, exit 0.
- Freeze: `tools/rea0/frozen/uhd-extreme-home-t107-B6D6245B...2E68.apk` + SHA256SUMS.
- 70BD/511F/ECA34 intactos.

## Pendiente t108

Instalar B6D6 con autorización DS-06; abrir Ajustes→Reproductor, comparar labels/orden con t62
(incluidas las 8 filas REPRODUCCIÓN), editar buffer/toggle y ver el valor nuevo sin relanzar,
comprobar persistencia, UNKNOWN no enfocable y ausencia de gate inventado; geometría Home.
No se declara PASS.
