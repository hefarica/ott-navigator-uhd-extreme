# Cómo interpreta el reproductor el búfer de los perfiles LAB

Las tres calibraciones integradas conservan los doce perfiles y las claves anteriores. La APK incorpora una selección de datos de los originales. La huella de cada fuente identifica el archivo entregado, mientras que el archivo de la APK contiene su selección local. Una importación posterior pasa por las mismas reglas de lectura.

| Datos del JSON | Interpretación en BufferPolicy | Ejemplo P1 para UHD |
|---|---|---|
| `effective.target_s`, `policy.cap_s` | Objetivo base en milisegundos, limitado por el tope del perfil. Si faltan segundos, se consulta `target_ms` o `settings.bufferEffectiveSec`. | 24 s frente a 40 s declarados |
| `policy.startup_ms`, `resume_ms`, `low_latency_mode` | Inicio, reanudación y preferencia de latencia. La política específica prevalece sobre la copia de hls.js. | 1,5 s, 3 s, desactivado |
| `effective.min_ms`, `max_ms`, `exo_max_ms`, `declared.max_sec` | Umbral preventivo y máximo adaptativo. El presupuesto de memoria del equipo puede reducir la reserva. | 15 s y hasta 48 s |
| `declared.buffer_ms`, `player_buffer_ms`, `effective.exo_min_ms`, `settings` | Valores de respaldo cuando falta el mínimo efectivo. Un mínimo de ExoPlayer superior al objetivo nunca se convierte en espera de arranque. | 12, 16 y 30 s |
| `effective.prefetch_segments`, `policy.segment_duration_s`, `prefetch_config` | Horizonte de lectura y referencias de llenado y recuperación. Se respetan las preferencias de precarga continua, adaptación y predicción. | 6 × 4 s, piso 30 %, recuperación 80 % |
| `settings.bandwidth_floor`, `bandwidth_target`, `bandwidth_max` | Referencias de capacidad expresadas en bits por segundo. La capacidad real debe medirse. | 24,7 / 38 / 57 Mbps |
| `settings.jitter_max_ms`, `fragLoadMaxRetry`, `hlsjs.detectStallWithCurrentTimeMs`, `maxBufferSize` | Variación tolerada, intentos rápidos, señal de estancamiento y límite de bytes del perfil. El tope de memoria local tiene prioridad. | 12,8 s, 8, 750 ms, 256 MiB |
| `buffer_aggression_policy.thresholds` | Pares completos de porcentaje y multiplicador. Se ignoran pares truncados, incompletos o fuera de rango. | Por debajo del 50 %, ×1,5. Por debajo del 40 %, ×2. |

Las cadenas de origen de `buffer_aggression_policy` y `prefetch_config.aggression_levels` terminan con puntos suspensivos en varios perfiles. Se conservaron los pares numéricos completos de la primera cadena. Los niveles de la segunda incluyen cantidades paralelas y objetivos que exceden los límites efectivos. Se prioriza la política efectiva. Para perfiles sin umbrales específicos, el piso de reserva determina el aumento de presión. El tamaño de la caché declarado por otros reproductores, sus parámetros experimentales y las cantidades paralelas no autorizan más memoria ni más conexiones.

## Cabeceras declarativas

Los archivos integrados incluyen ocho nombres presentes en las fuentes, seleccionados de `headerOverrides` antes de `headers`. Son `Accept`, `Accept-Language`, `X-Request-Priority`, `X-QoS-Priority-Class`, `X-Bandwidth-Preference`, `X-Prefetch-Enabled`, `X-Prefetch-Segments` y `X-Buffer-Strategy`. Ninguna de las fuentes incluye `Priority`. Las listas de preferencias son datos para validar y seleccionar. No se incorporan credenciales, identificadores ni instrucciones de red del proveedor. La respuesta efectiva depende del servidor. La prioridad entre dispositivos de la casa depende del equipo de red.
