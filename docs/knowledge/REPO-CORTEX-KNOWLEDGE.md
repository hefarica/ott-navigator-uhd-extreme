# Repo-Cortex — conocimiento reutilizable (OTT Navigator UHD Extreme)

Fecha: 2026-12-12. Fuente: repos indexados por Repo-Cortex. Esto es **conocimiento**,
no una autorización para copiar código. Cada decisión separa idea, licencia y producto.

## Regla de trabajo

No se barre un repo por porcentaje. Se identifican 3–5 archivos/mecanismos con valor,
se leen, se extrae el mecanismo y se decide: **ADOPTAR / ADAPTAR / INVESTIGAR / DESCARTAR**.
Un `INCOMPATIBLE` estructural (D3D11, Electron, Scala tooling) no se audita 352 veces.

## Matriz

| Repo | Licencia | Qué aporta de verdad | Código al producto | Decisión |
|---|---|---|---|---|
| `haasn/libplacebo` | LGPL-2.1+ | tone mapping BT.2446a/BT.2390/ST2094-40, kernels EWA Lanczos/Jinc, color primaries/transfer, plantillas GLSL | **No** (sin binding Media3; copiar shader LGPL es derivado) | **REJECTED**; reimplementar matemáticas si hace falta |
| `joernio/joern` | Apache-2.0 | CPG, `kotlin2cpg`, consultas de seguridad Android/Kotlin | No es runtime; herramienta de auditoría | **TOOL_ONLY**; índice truncado 1.200/16.656 |
| `OpenHands/agent-canvas` | no establecida en índice | UI de agentes, stores optimistas, orquestación | No es Android/player | **TOOL_ONLY/REJECTED**; patrón de UX, no dependencia |
| `TNTwise/REAL-Video-Enhancer` | AGPL-3.0 | RIFE/GMFSS/IFRNet, PySceneDetect, spandrel, tiling por presupuesto | **No** (AGPL) | **CONCEPTO**; no copiar |
| `igv/FSRCNN-TensorFlow` | GPL-3.0 | FSRCNN: feature extraction, shrink, mapping, expand, deconv; `gen.py` genera GLSL | **No** (GPL) | **REJECTED**; idea de pipeline SISR |
| `Artoriuz/ArtCNN` | MIT | SISR C4F32/C4F16 para anime/real-time, GLSL + ONNX, YCbCr | Sí, con aviso MIT, **si se obtienen los assets** | **INVESTIGAR**; el índice no trae `.glsl/.onnx` |
| `sczhou/Upscale-A-Video` | S-Lab no comercial | difusión temporal, RAFT, `flow_warp`, propagación, módulos 3D | **No** (no comercial; requiere GPU ≥24–48 GB) | **REJECTED**; solo referencia |
| `MiTV-AFMU1` (dispositivo) | — | HDMI/panel 4K50/4K59.94; decoder 4K; UI 1080 por tope de SurfaceFlinger | — | **4K UI no certificable; decode/scanout 4K con composición 0.5** |

## Mecanismos aprovechables (sin copiar)

### 1. Crystal / tone mapping / color

- **BT.2446a, BT.2390 EETF, ST 2094-40**: curvas publicadas; implementación propia posible,
  con medias de exposición/escena y validación A/B. No copiar `tone_mapping.c`.
- **EWA Lanczos/Jinc**: kernel polar con antialiasing/anti-ringing; matemáticas publicadas.
  Un pase GLES propio es viable, pero compite con **FSR1 EASU / CAS / RCAS** ya MIT y medidos.
- **Dolby Vision IPT / reshaping perfiles 5/8**: **patente/licencia Dolby**, no es solo
  LGPL. No reimplementar desde libplacebo; sin acuerdo con Dolby, no hay DV.
- **Color management**: primarias/transferencias/matrices son matemáticas; la app ya tiene
  pipeline de color; no duplicar.

### 2. FSRCNN / ArtCNN / TNTwise

- **FSRCNN** enseña el orden: extract → shrink → map → expand → deconv. Es una arquitectura
  de referencia; el código GPL no se copia.
- **ArtCNN C4F32/C4F16** es el candidato MIT más directo para Mali-G310: un pase GLES de
  SISR, pensado para tiempo real. **Falta el asset** en el índice; si se obtiene del upstream
  autorizado, se evalúa con presupuesto de frame, sin tocar la UI ni Canary.
- **TNTwise** aporta la idea de **scene-cut/RIFE/tiling** y el coste real: interpolación y
  upscale pesados no caben en 2 GB. Se queda como referencia; AGPL impide copiar.

### 3. Joern / OpenHands (herramientas, no producto)

- **Joern**: `kotlin2cpg` puede auditar el APK Kotlin en busca de flujos peligrosos
  (red, almacenamiento, intents). Requiere instalación aislada e índice completo; no se
  embarca en el APK.
- **OpenHands Agent Canvas**: patrón de **estado optimista** y orquestación de agentes;
  útil para el harness/AgentTeams, no para la UI del TV. No se copia.

### 4. Xiaomi 4K (hecho medido)

- HDMI/panel: 4K50 y 4K59.94; panel LG 4K; decoder 4K (gralloc 3840×2176).
- UI: `ro.surface_flinger.max_graphics_width/height=1920/1080` (solo lectura); `wm size`
  override rechazado; `cur/app=1920×1080`.
- t155: video layer 3840×2160 con **transform 0.5** y región visible 1920×1080;
  scanout 3840×2160. **4K decode + 4K scanout, no 4K nativo de composición.**
- Por eso: UI 4K no certificable; vídeo 4K nativo no demostrado; 4K50/59.94 no es
  certificación de contenido 4K60.

## Aplicación inmediata al proyecto

1. **No integrar libplacebo/FSRCNN/Upscale/TNTwise**: licencia o hardware.
2. **Mantener CAS/RCAS MIT** ya medidos; siguiente evaluación **FSR1 EASU/Anime4K** (t156).
3. **ArtCNN**: obtener GLSL/ONNX MIT aparte, verificar aviso, medir en Mali-G310;
   si no hay assets, no se declara.
4. **Joern**: usar solo como auditoría de código en entorno aislado; no producto.
5. **4K**: emulador para layout 1440/2160; Xiaomi solo 1080 UI; no claim 4K nativo.
6. **VOD**: `IngestUiState` sin VOD es ausencia de fuente, no deuda inventada.

## Límites

- LGPL/Apache/GPL/MIT/S-Lab se citan según el índice; el commit registrado no prueba HEAD.
- Un índice truncado no es un inventario completo.
- Ninguna idea de este documento autoriza copiar código, pesos o shaders sin revisar su
  licencia y obtener autorización.
