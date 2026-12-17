# SHOPPING TECNOLÓGICO — registro de adquisiciones

Fecha de verificación: **2026-12-11**. Fuente de licencia/estado: API pública de GitHub
consultada en esa fecha (campos `license.spdx_id`, `default_branch`, `pushed_at`) y el propio
repositorio. Un `NOASSERTION` **no** es una licencia: exige leer `LICENSE` antes de adoptar.

Regla: no se importa un repositorio completo. Solo mecanismos justificados, con licencia
compatible, ABI/API verificadas y una prueba definida.

| Repositorio | Versión/rama examinada | Licencia observada | Función aprovechable | Decisión | Riesgo / prueba requerida |
|---|---|---|---|---|---|
| [androidx/media](https://github.com/androidx/media) | API `release`, consulta 2026-12-11 | **Apache-2.0** | Media3/ExoPlayer, datasource, LoadControl, pistas, recuperación | **ADOPTAR** (ya en 1.8.1) | subir a 1.9+ exige minSdk 23; probar API21/2 GB |
| [androidx/androidx](https://github.com/androidx/androidx) | `androidx-main` | **Apache-2.0** | Compose for TV, foco, navegación, compatibilidad | **ADOPTAR** (tv-material 1.0.0) | tv-foundation exige minSdk 23; conservar tv-material |
| [mpv-android/mpv-android](https://github.com/mpv-android/mpv-android) | `master`, consulta 2026-12-11 | **MIT** (wrapper) | JNI, superficie, controles de mpv | **INVESTIGAR** | el core mpv tiene su propia licencia; impacto nativo y 2 GB; no adoptar hasta resolver core |
| [mpv-player/mpv](https://github.com/mpv-player/mpv) | `master` | **NOASSERTION** (GitHub); leer `LICENSE` | decodificación/render avanzado, libplacebo | **INVESTIGAR** | posible GPL/LGPL; obligaciones de distribución; tamaño/CPU |
| [haasn/libplacebo](https://github.com/haasn/libplacebo) | `master` | **LGPL-2.1** | scalers, debanding, color, shaders GPU | **INVESTIGAR** | enlace dinámico, aviso de fuente; requiere GPU; medir 2 GB |
| [GPUOpen-Effects/FidelityFX-CAS](https://github.com/GPUOpen-Effects/FidelityFX-CAS) | `master` | **MIT** | CAS/RCAS shader de nitidez | **ADAPTAR** | shader no Android nativo; portar y validar A/B, no llamar CAS a un sharpen genérico |
| [FFmpeg/FFmpeg](https://github.com/FFmpeg/FFmpeg) | `master` | **NOASSERTION** (GitHub); build LGPL/GPL | demux/decoder/remux/filtros | **ADAPTAR** (build LGPL) | compilar sin `--enable-gpl`; revisar códecs; ABI y tamaño |
| [fraunhoferhhi/vvdec](https://github.com/fraunhoferhhi/vvdec) | `master` | **BSD-3-Clause-Clear** | decodificador VVC (H.266) | **INVESTIGAR** | CPU alta; sin hardware VVC en sticks; mantener apagado si no hay prueba |
| [v-novaltd/LCEVCdec](https://github.com/v-novaltd/LCEVCdec) | `main` | **NOASSERTION** | decodificador MPEG-5 LCEVC | **DESCARTAR por ahora** | licencia no aclarada; no integrar sin autorización; sin stream LCEVC real |
| [video-dev/hls.js](https://github.com/video-dev/hls.js) | `master` | **NOASSERTION** (GitHub); revisar `LICENSE` | referencia de ABR, búfer, recuperación | **ADAPTAR conceptos** | no es runtime Android; ya se usó la matemática EWMA documentada |
| [hefarica/APE-ARA-Crystal-UHD](https://github.com/hefarica/APE-ARA-Crystal-UHD) | por resolver con coordinador | **por verificar** | 12 perfiles/84 etapas, Canary, API | **INVESTIGAR** | no hay evidencia de aplicación efectiva; no declarar FrameProof |
| [hefarica/IPTV_Navigator_PRO_v5.4_MAX_AGGRESSION](https://github.com/hefarica/IPTV_Navigator_PRO_v5.4_MAX_AGGRESSION) | por resolver | **por verificar** | capacidades propias recuperables | **INVESTIGAR** | reutilizar solo contratos verificados, no UI |

## Decisiones inmediatas

1. **Media3 y Compose TV** se mantienen; no se sube una versión que rompa API 21 sin gate.
2. **CAS/libplacebo/mpv** no se integran en esta fase: primero REA-0 y pruebas en dispositivo.
3. **LCEVC** no se adopta con licencia `NOASSERTION`.
4. **FFmpeg** solo build LGPL; cualquier componente GPL requiere revisión y autorización.
5. **APE** se integra por API bilateral; ADB no es canal operativo; no tocar pines 689/692.

## Pruebas mínimas antes de adoptar

- Compilación por ABI (`armeabi-v7a`, `arm64-v8a`, `x86_64`) y API 21/33/36.
- Tamaño/impacto de RAM en 2 GB.
- Reproducción real de 30 min y zapping con una sola conexión.
- Recibo de ejecución (no solo etiqueta de módulo) y comparación A/B cuando aplique.
- Revisión de licencia y obligaciones de distribución.
