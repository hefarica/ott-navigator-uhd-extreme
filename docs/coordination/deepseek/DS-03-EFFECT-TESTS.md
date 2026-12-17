# DS-03 — Casos ejecutables de efecto (propuesta offline)

Estado: **PROPUESTA**. Ningún caso está ejecutado en esta entrega; una prueba diseñada no es
una función VERIFICADA. No se toca `FeatureInventoryTest`, no se crean `@Ignore`, no se abre
el proveedor ni ott33. Los fixtures existen o se proponen en el servidor local de fixtures.

## Convenciones

- `ev_id`: identificador del resultado que debe quedar (captura/XML/log/hash).
- `PRE`: precondición verificable.
- `ACT`: acción única.
- `OBS`: observable.
- `ASSERT`: aserción binaria.
- Estado esperado de la implementación actual: FALTA / PARCIAL / NO_COMPATIBLE / INDETERMINADO.

## DELTA-01 — Radio: página y continuidad

- PRE: fixture M3U local con `type="radio"` y audio sintético; proveedor real no usado.
- ACT: importar, abrir Radio, reproducir estación y navegar al Home/otra sección.
- OBS: posición de audio/PTS o medidor de nivel; evento de sesión.
- ASSERT: el audio sigue tras la navegación y la estación sigue seleccionada.
- ev_id: PNG/XML de Radio + log de audio 10 s antes/después + hash del fixture.
- Actual: **FALTA** (RadioPanel es shell).

## DELTA-02 — Centro deportivo

- PRE: EPG sintética con evento deportivo y canal asociado; reloj controlado.
- ACT: abrir centro deportivo/Guía y seleccionar el evento.
- OBS: canal/evento mostrado y reproducción.
- ASSERT: el evento aparece y abre el canal correcto.
- ev_id: EPG/hash, PNG/XML de resultados, log de switch.
- Actual: **FALTA**.

## DELTA-03 — Audio con pantalla apagada

- PRE: dispositivo phone/tablet compatible; no TV; perfil con audio de hardware.
- ACT: reproducir fixture, apagar pantalla, esperar 30 s, encender.
- OBS: continuidad de audio y recuperación de imagen.
- ASSERT: sin corte de audio >1 s; imagen vuelve.
- ev_id: identidad del dispositivo/perfil, log de audio, tiempos.
- Actual: **NO_COMPATIBLE_EN_EMULADOR_TV** (el AVD es perfil TV; no se fuerza).

## DELTA-04 — `event-start`, `event-end`, `expires`

- PRE: fixture M3U local con tres entradas y reloj controlado.
- ACT: importar y observar antes/después de inicio, fin y expiración.
- OBS: presencia/visibilidad del canal y transiciones.
- ASSERT: cada transición ocurre en el instante declarado, no por ocultación manual.
- ev_id: M3U/hash, reloj, PNG/XML before/after.
- Actual: **FALTA** (parser del original no se replica aún).

## DELTA-05 — Subtítulos externos por lista

- PRE: VOD local con SRT/WebVTT y `#EXTVLCOPT:sub-file` o campo OTV.
- ACT: abrir VOD, seleccionar subtítulo, reproducir 10 s.
- OBS: petición del subtítulo, texto renderizado y sincronía.
- ASSERT: texto visible en el intervalo correcto; cambio de pista funciona.
- ev_id: fixture/hash, log HTTP local, captura de texto.
- Actual: **FALTA** (Biblioteca es shell).

## DELTA-06 — AFR 59,94/60 Hz

- PRE: pantalla/AVD con modos reales 59,94 y 60; perfil no TV si aplica.
- ACT: alternar la opción y reproducir fixture 59,94 fps.
- OBS: modo HDMI/refresh anunciado y seleccionado.
- ASSERT: el modo cambia solo si la opción está activa; sin falsa equivalencia.
- ev_id: `dumpsys display`, logs de modo, ajuste observado.
- Actual: **NO_COMPATIBLE_EN_EMULADOR** (un solo modo; no se declara).

## DELTA-07 — VLC 3.7.7

- PRE: artefacto libVLC identificado por hash/ABI; no descarga a ciegas.
- ACT: cargar el artefacto y decodificar fixture conocido.
- OBS: versión reportada por el binario y reproducción.
- ASSERT: hash/versión del `.so` cargado coincide; decodifica.
- ev_id: hash del `.so`, salida de versión, frame/LOG.
- Actual: **FALTA** (no se empaqueta libvlcjni; no se declara 3.7.7).

## DELTA-08 — DASH multi-period

- PRE: MPD local con ≥2 Period y segmentos.
- ACT: reproducir y cruzar el límite de Period.
- OBS: PTS de entrada/salida y continuidad.
- ASSERT: no hay salto/corte no declarado; el parser seleccionado es el efectivo.
- ev_id: MPD/segmentos/hash, PTS, log de transición.
- Actual: **INDETERMINADO** (Media3 soporta DASH; falta fixture y prueba).

## DELTA-09 — Cuenta Huawei / ottnav

- PRE: build Huawei autorizado y cuenta de prueba; no usar credenciales reales en Git.
- ACT: login, reinicio, verificar sesión/dispositivo.
- OBS: respuestas redactadas y estado persistido.
- ASSERT: sesión sobrevive al reinicio; no se publican tokens.
- ev_id: respuestas redactadas + log de persistencia.
- Actual: **NO_COMPATIBLE_EN_ESTE_BUILD** (standalone sin variante Huawei; no se simula).

## Checklist offline previo a ejecutar

1. Confirmar hash del APK original `407d4cbb…f27570` y del port del commit bajo prueba.
2. Confirmar fixture y su SHA-256 antes de cada caso.
3. Confirmar una sola conexión de proveedor; estos casos usan fixtures locales, no panel real.
4. Registrar dispositivo/ABI/API, comando, hora, exit code y ev_id.
5. Si no se puede ejecutar, dejar **INDETERMINADO/NO_COMPATIBLE**, nunca PASS.

## Entrega

- `docs/coordination/deepseek/DS-03-EFFECT-TESTS.md`
- Copia: `C:\Users\HFRC\Downloads\UhdExtreme-Coordinacion\deepseek\DS-03-20261212\`
- No se editó `FeatureInventoryTest` ni se ejecutaron casos runtime en esta entrega.
