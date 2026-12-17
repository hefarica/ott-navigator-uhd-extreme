# SPEC-INAPP-4K · Escalado, remux y filtrado en APK

**Estado:** NORMATIVO. No es propuesta.
**Ámbito:** todo contenido servido por la app, sin excepción de resolución, barrido, relación de aspecto ni clase de color.
**Regla raíz:** ninguna fuente sale de la app sin pasar por la escalera de 4K o por un fallback declarado con causa.

## 0. El malentendido que hay que matar primero

El agente está tratando "upscaling", "remux" y "video filter" como si fueran lo mismo, y por eso concluye BLOCKED. Son **tres cosas distintas con tres costes distintos**:

| Término | Qué es | Reencodea | Latencia | Cómo se hace en la APK |
|---|---|---|---|---|
| **Upscale** | Renderizar el frame a 3840×2160 en el pipeline GL | No | 0 | `GlEffect` sobre textura de salida 4K |
| **Filter** | DNR, deband, deblock, CAS/RCAS, cadencia | No | 0 | Cadena de `GlShaderProgram` en el mismo pase |
| **Remux** | Cambiar contenedor sin tocar el bitstream | No | Segundos | `Transformer` sin `Effects` + `Muxer` |

**Ninguna de las tres requiere recodificar.** Esa es la clave que desbloquea todo: no hace falta encoder, no hace falta servidor, no hace falta fork. `androidx.media3:media3-effect` y `:media3-transformer` son Apache-2.0, así que quedan dentro del APK sin problema de licencia — que es exactamente por qué libplacebo quedó REJECTED.

Si el agente vuelve a decir "BLOCKED por túnel" o "BLOCKED por encoder", está mezclando ejes. El túnel es para el **vídeo decodificado a 4K nativo**; el upscale es para **cualquier fuente subida a 4K**. Son independientes y el segundo no depende del primero.

## 1. Invariantes

- **I-01** Todo perfil P0–P5.5 debe poder alcanzar 3840×2160, incluido P5 (480p).
- **I-02** Ningún perfil puede limitarse a "conservar resolución de entrada".
- **I-03** HDR **también** escala. La ruta de identidad para HDR que hoy existe es un fallo, no una decisión.
- **I-04** Máximo **2× por eje y por etapa**. Por debajo de 1080p son obligatorias **≥2 etapas**.
- **I-05** La región activa se mide sin relleno (Normas_9.5.1).
- **I-06** SAR/DAR se corrigen antes de escalar. Nunca se estira.
- **I-07** Orden fijo: DNR → deblock → deband → desentrelazado → escalera → sharpen → dither/color.
- **I-08** 0 descartes atribuibles al pipeline. Si hay descartes, baja de etapa, no de resolución final.
- **I-09** Un lienzo 4K no acredita nada. Solo acredita el búfer reconstruido completado + PTS + presentación.
- **I-10** Sin medición = `N/D`, nunca cero ni PASS.
- **I-11** Todo perfil declara modelo, versión, parámetros efectivos y recibo.
- **I-12** El fallback baja el **coste**, no el objetivo. El objetivo es 4K hasta que el fallback se active por causa registrada.
- **I-13** La ruta de presentación la decide solo `UhdPresentationPolicy`.
- **I-14** Ningún recibo sin `presented_size` ni `presentation_path`.
- **I-15** El umbral de aceptación se selecciona por `presented_size`.

## 2. El hueco actual, en números

El diseño vigente (Fluid 2.4.0) topa en **2× por dimensión**. Aplicado a la banda baja:

| Fuente | Con 2× | Objetivo 4K | Resultado |
|---|---|---|---|
| 1920×1080 | 3840×2160 | 3840×2160 | **OK** |
| 1280×720 | 2560×1440 | 3840×2160 | **Falla**, ×3 real |
| 854×480 | 1708×960 | 3840×2160 | **Falla**, ×4,5 real |
| 720×576 | 1440×1152 | 3840×2160 | **Falla**, ×5,33 real |

Es decir: **el 4K de la app hoy solo funciona para 1080p.** Justo el caso que ya está resuelto en origen. Para 480p —lo que el operador exige— el diseño actual no llega. Eso hay que corregirlo en el código, no en la documentación.

## 2bis. Ruta de presentación y regla de canvas

El túnel y la cadena GL son **excluyentes sobre el vídeo**: el túnel entrega por
sideband stream y los frames no pasan por textura externa; el `GlEffect` necesita
esa textura. Aplicar ambos no es posible.

| Banda | Color | Ruta |
|---|---|---|
| Cualquiera | HDR10 / HDR10+ / DV | TUNNEL |
| ≥1080 | SDR | TUNNEL |
| ≤720 | SDR | GL_CHAIN |
| ≤720 | HDR | TUNNEL (revisar si aparece HDR 480p real) |
| Cualquiera | Cualquiera | GL_CHAIN si `tunnelSupported=false`, causa registrada |

La decisión la emite `UhdPresentationPolicy` (t171). Ni t163 ni t170 la reimplementan.

**Canvas:** solo aplica a GL_CHAIN.

- `factor` por defecto **2,0**; reducible a **1,5** bajo presión de descartes o
  térmica (t168); suelo **1,0**.
- `canvas = min(presented × factor, 3840×2160)`, redondeado a par, nunca menor
  que `presented`.
- En TUNNEL, `canvas = presented` (el plano va a resolución de códec) y
  `canvasLimited = false`.
- Si `canvas < 3840`, `canvasLimited = true` con causa. Reducir el factor es
  fallback válido (I-12); reducir `presented` no.

## 3. Escalera obligatoria por banda

Factor por eje y etapas, con canvas de destino 3840×2160:

| Banda | Ejes a 4K | Etapas | Escalera |
|---|---|---|---|
| ≥2160 | — | 0 | Conservar, solo filtros |
| 1440p | ×1,5 | 1 | 2560×1440 → 3840×2160 |
| 1080p | ×2 | 1 | 1920×1080 → 3840×2160 |
| 720p | ×3 | 2 | 1280×720 → ×1,5 → 1920×1080 → ×2 → 4K |
| 576p | ×3,75 / ×5,33 | 2 | corrección SAR → 4:3 pillarbox 2880×2160 → ×1,33 → 4K |
| 480p | ×4,5 | 2 | 854×480 → ×2,25 → 1922×1080 → ×2 → 4K |
| <480p | ≥×4,5 | 3 | ×2 → ×2 → ×resto, con deband entre etapas |

Ninguna etapa supera 2×. La última etapa es siempre hasta el borde del canvas.

## 3bis. UhdReceipt — campos obligatorios

Campos obligatorios añadidos:

- `presentation_path`: TUNNEL | GL_CHAIN | FALLBACK_GL
- `presented_size`: resolución real entregada al compositor
- `canvas`: resolución de render efectiva
- `canvas_limited`: booleano + causa

Un recibo sin `presented_size` no es comparable y se rechaza.

## 4. Geometría y SAR

1. Leer SAR de la pista. Si SAR ≠ 1: corregir a píxel cuadrado **antes** de escalar.
2. Calcular DAR. Si DAR ≠ 16:9, pillarbox o letterbox centrado sobre 3840×2160.
3. 480p 4:3 típico (SAR 8:9, DAR 4:3): región activa **2880×2160**, barras de 480 px por lado.
4. Registrar `active_region` en el recibo. La medición de nitidez se hace ahí, no en el lienzo.
5. Prohibido: escalar 720×480 directo a 3840×2160 sin corrección. Da imagen estirada 1,78× en horizontal.

## 5. Filtros: equivalencia GLSL de la cadena LAB

La cadena LAB es FFmpeg; en APK se reimplementa en GLSL. **No se declara equivalencia** (VF-03) — se declara función y parámetros.

| Etapa LAB | GLSL mínimo |
|---|---|
| `hqdn3d` | Bilateral espacial 4 taps + historial temporal 1 frame. P5: fuerza 3,0. P4: 2,0. P3: 2,5 |
| `atadenoise` | Deband con ruido azul a 1/255, sin amplificar grano |
| `gradfun` | Deband por difusión de error, radio 16 (P0) a 12 (P5) |
| `bwdif` / `yadif` | Solo si la pista es entrelazada. MediaCodec suele entregar progresivo: verificar `KEY_STRIDE`/flags antes de aplicar un segundo desentrelazado |
| Escalera | Kernel Lanczos-3 o bicúbico B-spline por etapa |
| `unsharp` | Sharpen por etapa final, 3×3, cantidad de la tabla de perfiles |
| `cas` (P3–P5.5) | CAS/RCAS **después** de la escalera, nunca antes |
| `zscale` + dither | Solo SDR: bt709, range limited, dither error_diffusion. HDR: PQ/bt2020 sin tone mapping |

HDR: la escalera se ejecuta igual. El color se trabaja en lineal o en PQ según el perfil; CAS va en dominio perceptual, no en lineal.

## 6. Remux: matriz y límite real

Remux **solo** cuando el contenedor de origen no es reproducible o el operador exporta un clip. No es la vía de reproducción normal.

| Origen | Destino | Permitido |
|---|---|---|
| MPEG-TS | fMP4/CMAF | Sí, passthrough de códec |
| fMP4 | fMP4 | No necesario |
| MKV/AVI | fMP4 | Sí, si el códec está en la whitelist |
| HEVC/AV1/VP9 | igual | Passthrough, sin tocar el bitstream |
| Audio AC-3/E-AC-3 | AAC | **Requiere transcode de audio** |

Límite duro: **8 GB de almacenamiento**. Una película 4K de 2 h no cabe entera. Por eso:

- Remux por **ventana** (export de clip), no de película completa.
- Ventana por defecto: 120 s. Máximo: 600 s o hasta 2 GB.
- **El límite de tiempo es nominal; el límite de bytes (2 GB) es vinculante.** Si los bytes se alcanzan antes, el export se corta ahí; los 600 s no amplían el presupuesto.
- Remux a caché local y reproducir desde ahí solo si el origen no es reproducible en directo.

## 6bis. Doble umbral de aceptación

El criterio depende del tamaño **presentado**, no del canvas.

| Presentado | Distancia | Criterio |
|---|---|---|
| 1080 | 2,0 m | Texto y rostros legibles sin piel plástica |
| 2160 | 2,5 m | Idem, más ausencia de halos en contornos de alto contraste |

Medir a 2,5 m con presentado 1080 produce FAIL masivo por causa equivocada.
`presented_size` decide qué umbral se aplica, y se registra en el recibo.

## 7. Límite duro que hay que asumir: no hay encoder 4K

El S905X5M es **decode-only** en la práctica. Verificar antes de prometer nada:

```kotlin
MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos
    .filter { it.isEncoder }
    .filter { it.supportedTypes.any { t -> t.startsWith("video/") } }
    .map { it to it.getCapabilitiesForType("video/avc").videoCapabilities }
    .filter { (_, c) -> c.isSizeSupported(3840, 2160) }
```

- **Si no hay encoder 4K:** el 4K es **render-time** (upscale en GL). El archivo exportado sale a la resolución del encoder disponible, con la escalera aplicada. Se documenta y punto.
- **Si hay encoder 4K:** el export 4K es viable solo para ventanas cortas.

Nunca prometer "archivo 4K" sin esta comprobación.

## 8. Contratos de módulo (dentro del APK)

```
UhdCapabilityProbe      → encoders, maxTextureSize, extensiones GL, memoria libre
UhdGeometryResolver     → SAR/DAR → activeRegion → canvas → escalera[]
UhdEffectChain          → List<GlEffect> construida desde la escalera, no hardcodeada
UhdFallbackController   → bajar etapa por descartes/térmica, con causa
UhdReceipt              → perfil, modelo, params, activeRegion, PTS, drops, coste
UhdRemuxWindow          → Transformer sin Effects, ventana acotada
UhdExportTranscode      → Transformer con Effects, solo si hay encoder
```

`UhdEffectChain` se construye desde `UhdGeometryResolver`. Si el agente hardcodea una cadena de dos etapas, rompe 480p otra vez.

## 9. Aceptación por banda

Cada banda exige, en el panel final:

- Región activa correcta y sin deformación (delta de DAR ≤0,5 %).
- Overshoot luma/croma ≤2 %, contorno RMS ≤0,5 px.
- 0 grano, parpadeo o realce de croma añadidos.
- 0 descartes, 0 congelamientos.
- Mejora visible frente al objetivo inferior viable; si no, `N/D`, no PASS.
- 7200 s de estabilidad y ≥20 zaps solo para homologación, no para piloto.

**Criterio específico 480p:** aplicar el umbral de §6bis según `presented_size`:
presentado 1080 → 2,0 m; presentado 2160 → 2,5 m. A 2,5 m con panel real 4K,
texto y rostros legibles sin piel plástica; si hay que acercarse, el pipeline falló.

## 10. Estados

`UNTESTED` → `TESTED` → `PASS` → `HOMOLOGATED`. Y `N/D` cuando falta medición.

`BLOCKED` solo se admite con causa externa demostrada y owner. **"No hay API" no es causa: es una tarea de investigación pendiente.**

## 11. Checklist de lo que el agente no puede reinterpretar

1. ¿P5 (480p) llega a 3840×2160? Si no, el trabajo no está hecho.
2. ¿Hay más de una etapa por debajo de 1080p? Si no, no llega.
3. ¿HDR pasa por la escalera? Si no, falta la mitad de la banda.
4. ¿SAR corregido antes de escalar? Si no, deformación.
5. ¿La región activa está en el recibo? Si no, la evidencia no vale.
6. ¿CAS después de la escalera? Si está antes, es sharpen sobre 480p y amplifica bloques.
7. ¿Remux acotado a ventana? Si no, revienta los 8 GB.
8. ¿Encoder 4K sondeado antes de prometer archivo 4K? Si no, promesa falsa.
9. ¿Fallback baja etapa y no resolución? Si baja resolución, incumple I-12.
10. ¿`UhdEffectChain` se construye desde la geometría? Si está hardcodeada, no escala.

---

**Resumen para el agente en una línea:** el 4K no es un modo, es la salida por defecto de toda señal; se consigue con escalera multi-etapa en GL dentro del APK, sin encoder, sin servidor y sin fork, y el único BLOCKED legítimo que queda es el del túnel, que es otro eje.
