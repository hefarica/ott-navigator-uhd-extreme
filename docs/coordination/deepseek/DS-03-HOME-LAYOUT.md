# DS-03 — Home normalizado multi-resolución (recibo offline)

Fecha: 2026-12-11/12. **Sin ADB, sin ott33, sin proveedor.**

## Cambio propuesto

- `app/src/main/kotlin/.../ui/HomeLayout.kt`: geometría pura del contrato Visual SSOT.
  Rail 0–3.8 %, reloj al 96.6 %, tiles 42.5/51.9/61.3 %, secundarios 45.0/51.9/58.8 %;
  tipografía/iconos escalan con la altura del área útil.
- `OriginalHome.kt` usa `BoxWithConstraints` + `HomeLayout` para posicionar rail, reloj,
  tiles y fila inferior; el player reutiliza el reloj normalizado.
- `app/src/test/.../ui/HomeLayoutTest.kt`: 5 casos JVM.

## Recibo ejecutado

| Comando | Resultado |
|---|---|
| `gradle_locked.ps1 :app:compileBaseDebugKotlin :app:testBaseDebugUnitTest` | BUILD SUCCESSFUL 44 s |
| Suite `:app` | **112 tests, 0 fallos, 23 suites** |
| `HomeLayoutTest` | **5/5, 0 fallos** |
| Resoluciones cubiertas por tests | 1280×720, 1920×1080, 2560×1440, 3840×2160, 1280×900 |

## Límites

- No hay captura/XML de las cuatro resoluciones: el handoff prohíbe ADB. Los tests prueban la
  matemática, no la fidelidad visual.
- No se declara PASS visual. La verificación multi-resolución requiere una ventana autorizada
  de ott33 y comparación UI dump original/réplica.
- No se ha construido/instalado un APK nuevo en esta entrega; el patch es la propuesta.

## Archivos del patch

- `ui/HomeLayout.kt`
- `ui/HomeLayoutTest.kt`
- `ui/OriginalHome.kt` (posiciones normalizadas)
- `docs/UI-ACCEPTANCE.md` y `docs/VISUAL-SSOT.md` (recibo)
## Recibo de build (offline, sin instalar)

| Comando | Resultado |
|---|---|
| `gradle_locked.ps1 :app:assembleBaseDebug :app:assembleBaseRelease` | **BUILD SUCCESSFUL 4m44s**, exit 0 |
| Debug base x86_64 | 13.167.885 B `F9EF0E063C0F35B7DA2A91EC6257D5ECE34713CBEA6A4AE0CA3D95E2733F5B53` |
| Release base x86_64 | 2.974.469 B `D073F54415B3E5C20A56CB520A9EEB1BC52EFFD52CA5E22713393546AB839BD2` |

El APK no se copió a `dist/` ni se instaló: el handoff prohíbe ADB/instalación. No se declara ejecución visual.
### Verificación de firma de las variantes full

- `assembleFullDebug` + `assembleFullRelease`: **BUILD SUCCESSFUL 4m9s**, exit 0.
- base release x86_64: 2.974.469 B `D073F544…AB839BD2`; `apksigner verify` exit 0.
- full release x86_64: 2.974.485 B `6C37DC8D…A1ADC61E`; `apksigner verify` exit 0.
- No se instaló ni ejecutó; no se declara PASS visual.

