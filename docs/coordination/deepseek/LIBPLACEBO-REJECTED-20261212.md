# libplacebo — decisión final: REJECTED para Media3 GLES

Fecha: 2026-12-12. Repo-Cortex job `2a4e6d729c39a38046d868e127268d23`,
repo `haasn-libplacebo-6c5e2994`, commit registrado `8f69942453a3a88911afa84e4693e4232f80cea8`.

## Decisión

**No se integra libplacebo en UHD Extreme.** No se enlaza, no se copian shaders ni
fragmentos, no se añade una `.so`, no se toca el renderer Media3.

Motivos, en orden:

1. **Sin binding/call-site Android/Media3.** libplacebo es una API C para Vulkan,
   OpenGL, D3D11 y renderers de escritorio; el player usa Media3 GLES. No hay punto
   de llamada compatible sin un puente nativo nuevo.
2. **El barrido secuencial no era señal.** El 3,02 % revisado era
   mayoritariamente `demos/`, `src/vulkan/`, `src/d3d11/`, tests y GLSLang: estructura
   irrelevante para Android. Un 99,6 % de incompatibilidad ya era la respuesta.
3. **Licencia.** LGPL-2.1+: el enlace dinámico sería posible con una `.so` sustituible;
   el enlace estático o copiar shaders/fragmentos impone obligaciones. No se copia nada.
   Reimplementar matemáticas publicadas (BT.2446a, Lanczos, Jinc) sí es limpio; el
   **reshaping Dolby Vision (IPT perfiles 5/8) es patente/licencia Dolby** y queda fuera.

## Únicos 4 puntos que se evaluaron

- `src/tone_mapping.c` / `tone_mapping.h`: curvas BT.2446a, BT.2390 EETF,
  ST 2094-40, spline/mobius. Matemáticas publicadas; candidatas a reimplementación
  propia, **no** a copia.
- `src/scalers.c` / `filters.h`: kernels EWA Lanczos/Jinc, anti-ringing, radio.
  Matemáticas publicadas; no se copian.
- `src/colorspace.c` / `colorspace.h`: primarias, transferencias, matrices,
  normalización. Matemáticas publicadas; el pipeline actual ya tiene color.
- `src/shaders/`: plantillas GLSL LGPL (debanding, dithering, scaling, custom shaders).
  **No se copian**; cualquier reimplementación tendría que ser propia y medida.

## Lo que sí se conserva

- **CAS/RCAS** (MIT): cadena GLES `tier-1080p` ya medida en t147/t148
  (62 s PLAYING, 0 dropped, 25,01 FPS, RSS 108 MB).
- **FSR1 EASU** y **Anime4K ligero** (MIT): siguientes candidatos, con pase GLES y
  presupuesto de frame; no se anuncian hasta medirlos.
- Canary/APE intactos; ningún cambio de producto en esta decisión.

## Métrica

El 3,02 % de cobertura del job es un **conteo de unidades**, no progreso útil.
Quedan 342 lotes, pero no se recorren: la decisión ya está tomada con los 4 puntos
que podían aportar. El job se cierra como **REJECTED/BLOCKED**, no como PASS.
