# REPORT t106 — Home Settings: Reproductor (t105/APK 70BD)

Fecha: 2026-12-12 (America/Bogota) · `emulator-5568` (AVD ott33, API 33, x86_64) ·
APK verificado: **70BD** (2.542.272 B, SHA-256 `70BD53D003EAF3F03F739F078662643699DCB768C2FF81BBADEE9CCADA7065D3`).

## Resultado: **FAIL**

La sección Reproductor abre, mapea solo controles existentes, persiste tras relanzar y mantiene
Home/geometría; pero **no reproduce las etiquetas/orden exactos de t62** y **la UI no refleja las
mutaciones aceptadas hasta relanzar**. No se declara PASS.

| criterio | resultado | evidencia |
|---|---|---|
| Sección Reproductor trazable a t62; 0 controles inventados | **FAIL** | 2 labels alterados, 1 orden invertido y faltan filas t62 (`t62-label-compare.json`) |
| Persistencia y gate verificados; UNKNOWN no editable | **FAIL/PARCIAL** | persiste tras relanzar (buffer 90, show_quality No) pero la UI no se actualiza en vivo; UNKNOWN no enfocable; gate solo por modelo (6/0), ninguna fila Reproductor tiene `gateId` |
| Tests/build ejecutados; PASS/FAIL con evidencia | **PASS** | 136 tests/0 fallos; assembleBaseRelease exit 0 |
| Sin player/APE/proveedor/studio | **PASS** | solo UI/catálogo/tests; studio intacto; 0 marcadores de playback |
| Home 1280×900 y 16:9 sin regresión (extra) | **PASS** | ambos `GEOMETRY_PASS/38/issues=[]` |

## Hallazgos de trazabilidad t62 (FAIL)

Comparación independiente catalog vs XML t62 (`t62-label-compare.json`):

1. **Imagen** — t62: `Zoom, %`; catálogo/UI: `Zoom; %` (puntuación alterada). Posición del label:
   ausente exacta en t62.
2. **Interfaz del reproductor** — t62: `Dónde mostrar el estado (búfer, volumen)`; catálogo/UI:
   `Dónde mostrar el estado (búfer; volumen)` (coma → punto y coma). Ausente exacta en t62.
3. **Configurar preferencias de códecs** — orden invertido: t62 tiene primero
   `Usar decodificador de audio de software` y después `Calidad del códec de hardware`; el
   catálogo los muestra al revés (posiciones t62 5→6, catálogo 6→5).
4. **Índice superior incompleto**: el XML t62 `08_reproductor_top2.xml` contiene, entre
   `Tamaño del búfer de emisión…` y `Retardo antes del cambio rápido de canal`, la sección
   `REPRODUCCIÓN` con 8 filas (`Atrás desde el reproductor`, `Detener la reproducción`, toggle PiP,
   `Sonido con la pantalla apagada`, `Posición de la imagen en imagen`, `Tamaño de la imagen en
   imagen`, `Selección de códecs para imagen en imagen`, ...). El catálogo/UI no las incluye.
   Las 9 filas que sí implementa están en el mismo orden relativo de t62.

**Controles**: los 8 `settingId` usados existen en `SettingsCatalog` y su `kind` coincide
(buffer_seconds CHOICE; show_quality/auto_frame_rate TOGGLE; resize_mode/codec_mode/
menu_hide_seconds/quick_switch_ms/retry_times INFO); no hay ids nuevos/inventados. Las filas
UNKNOWN no tienen `settingId` y no son editables. Esto sí pasa; el fallo es de etiquetas/orden.

## Hallazgo funcional: la UI no refleja mutaciones aceptadas (FAIL)

En dispositivo, con la sección Reproductor abierta:

- Tap en `Tamaño del búfer de emisión…` → toast `saved buffer_seconds = 90`; el valor mostrado
  sigue `60` incluso 3 s después. Tras force-stop + relanzar, la fila muestra `90` (persistió).
- Tap en `Mostrar calidad del flujo` → toast `saved show_quality = false`; la fila sigue mostrando
  `Sí` (dos dumps separados). Tras relanzar muestra `No` (persistió).
- Conclusión: `SettingsModel`/`SettingsStore` persisten bien, pero `ReproductorPanel` no recomputa
  el valor visible tras una mutación aceptada; hace falta observar la revisión/modelo (p. ej.
  `derivedStateOf` sobre `settingsRevision`) o refrescar la fila.

## UNKNOWN no editable (PASS)

En la UI: `Temporizador de apagado`, `Tiempo para ocultar el menú`, `Estilo de la interfaz del
reproductor`, etc. muestran `UNKNOWN` / `sin control sustentado` y **no tienen padre
clickable/focusable** en el XML (a diferencia de las filas soportadas, p. ej. `Mostrar calidad del
flujo` con padre `clickable=true focusable=true`).

## Gate (parcial)

`SettingsModel` aplica `SettingsGate` y hay pruebas que lo demuestran
(`SettingsModelGatingTest` 6/0: 2 GB rechaza tunnel/ML/6K/Atmos; Xiaomi rechaza KEY_OPERATING_RATE;
sanitize apaga un `true` persistido; toggle soportado cambia). Pero **ninguna fila de Reproductor
tiene `gateId`**: `buffer_seconds`, `show_quality`, `auto_frame_rate`, INFO… no son
capability-gated, así que el gate no se puede observar en esta sección. El panel sí consulta
`gateState` y muestra el motivo/deshabilita si existiera.

## Device / integridad

- Host sha256 = device sha256 = `70bd53d0…65d3`; `apksigner` exit 0 (Verifies, v1/v2, 1 firmante,
  cert `e1885ea2…c9d4029`); `install -r -g` exit 0.
- `DS-06-LEAD-AUTHORIZATION-70BD.md` presente (hash 70BD y emulator-5568).
- `studio.scillarium.ottnavigator`: misma ruta antes/después; nunca lanzado.
- Sin proveedor/streams; 0 marcadores `UHDSWITCH result=requested`/`UHDSTATS`.
- `wm size/density` restaurados a Physical 1280×900/160; Home 1280×900 y 1280×720@160 →
  `GEOMETRY_PASS`, 38 elementos, `issues=[]` (sin regresión visual/Home).

## Evidencia

`app/port/docs/devices/emulator-ott33/t106-reproductor/`:
`t62-label-compare.json`, XML/PNG de Home/Settings/Reproductor/Interfaz antes y después de
relanzar (`home-*`, `settings*`, `reproductor-*`, `interfaz*`), `verify-1280x900.json`,
`verify-1280x720.json`, `apksigner.txt`, `authorization.txt`, `install.txt`, `gradle.log`,
`EVIDENCE-SHA256.txt`, este informe.

## Límites

- Solo emulador API 33 x86_64; 0 PASS de Mi TV/Fire TV/genérico.
- Se usó tap/ADB para abrir Ajustes→Reproductor; sin proveedor ni stream.
- La comparación t62 es XML/semántica; no se comparó apariencia PNG.
- Sin commits (AGENTS.md).
