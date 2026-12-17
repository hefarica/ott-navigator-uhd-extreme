# FLUENCY CONTRACT (krystal.fluency/1) - fuente pura del motor
Cualquier agente que toque este sistema, la APK o el JSON metadata DEBE emitir y respetar este contrato.
Origen: "Cristal en Xiaomi - Recuperar fluidez" (MD, 16-dic-2026) y "Manejo de FPS y doble procesamiento" (docx).
Estado: reglas de diseno y protocolo de medicion tomadas de los documentos; su validacion en la TV se mide aparte (medido vs asumido).

## 1. Un solo responsable del refresco (obligatorio)
- En directo, Media3 (ONLY_IF_SEAMLESS) solicita la frecuencia de la superficie. Android decide si la aplica.
- La ventana/UI NO debe emitir una segunda orden (preferredDisplayModeId) para el mismo canal y sesion.
- Si el gobernador de cadencia calcula Hz, solo LOGUEA (UHDCAD hz/k). No ejecuta setPreferredDisplayModeId mientras Media3 lo controle.
- Un cero de "cadence fps" significa "otro controlador lo gestiona", NUNCA "canal sin cuadros".

## 2. Tabla de cadencias (progresivo)
| fps origen | por cuadro (ms) | salida Hz posibles | refrescos por cuadro |
|---|---|---|---|
| 23.976 | 41.71 | 23.976 / 47.952 | 1 / 2 |
| 24 | 41.67 | 24 / 48 / 120 | 1 / 2 / 5 |
| 25 | 40.00 | 50 / 100 | 2 / 4 |
| 29.97 | 33.37 | 59.94 | 2 |
| 30 | 33.33 | 60 | 2 |
| 50 | 20.00 | 50 / 100 | 1 / 2 |
| 59.94 | 16.68 | 59.94 | 1 |
| 60 | 16.67 | 60 / 120 | 1 / 2 |
Reglas: conservar la precision fraccionaria (24.000/1.001, 30.000/1.001, 60.000/1.001). Si la salida ya es compatible, conservarla. Tasa desconocida: esperar marcas estables. Si el equipo no acepta el cambio sin interrupcion, registrar Hz reales y continuar; nunca repetir solicitudes por cuadro. 1080i: medir cadencia DESPUES de desentrelazar.

## 3. Judder esperado (no es fallo)
Fuente 50 fps en pantalla 60 Hz: 5 cuadros en 100 ms, 6 refrescos: 1 de cada 5 intervalos dura ~33.3 ms (>30 ms) => ~20%. Ningun intervalo >=60 ms. El umbral de alarma es RELATIVO al periodo: >30 ms = period*1.5; >=60 ms = period*3. A 25 fps (40 ms/cuadro) el mismo umbral absoluto seria falso positivo.

## 4. Un solo trabajo por etapa y por cuadro (sin doble procesamiento)
- Cada etapa (escalado, grano, contornos, presentacion) ejecuta solo las pasadas previstas para ese cuadro.
- Fusionar una presentacion redundante cuando la geometria lo permita (misma geometria y el segundo no aporta transformacion).
- Conservar escalado en 2 pasos (reconstruir detalle + ajustar al lienzo 4K) y grano/contornos distintos.
- Evitar redibujar el mismo cuadro sin cambio de contenido. Dos PTS iguales por si solos NO prueban duplicado: contar por separado decodificados, pasadas GPU (noteGpuPass) y presentados.
- El control de FPS no modifica audio, codec ni filtros por nivel de buffer.

## 5. Metricas obligatorias (log UHDCAD, 1 Hz)
fps origen (mediana de intervalos PTS, us->ns), cv, VFR, adn, present (fps presentados/fps origen), hz/k/judder (solo informativo), bottleneck (render|network|none), p95 (ms), max (ms), gt30, gt60 (relativos al periodo), dup (PTS repetido), gpu (pasadas de etapa).

## 6. Protocolo de aceptacion (TV, canal directo, menus cerrados)
1. Referencia: version, canal, perfil, codec, resolucion de entrada, modo de imagen, Hz reales, ruta. Una sola reproduccion.
2. Tres ventanas consecutivas de 10 s; por ventana: descartes nuevos del mismo decodificador (final - inicial), reserva minima, p95, >30 ms, >=60 ms, fps origen, Hz reales.
3. Meta 50 fps con salida compatible: 50 presentaciones/s, 0 descartes nuevos, p95 <=20 ms, ningun intervalo >30 ms, A/V <20 ms. A 25 fps usar umbrales relativos.
4. Cambio de canal 50 -> 59.94 -> 50: ninguna orden antigua debe persistir; el perfil visual sigue activo.
5. Ante caida: si la reserva se agota, revisar entrega (red). Si queda reserva y el audio avanza, medir decodificacion, filtros y presentacion. Fusionar solo el paso redundante demostrado y revertir si pierde detalle, fluidez o sincronia.

## 7. Datos emitidos en JSON (assets/metadata/fluency.json y lab-4.json/cristal.metadata.json)
{"schema":"krystal.fluency/1","single_refresh_owner":"media3_only_if_seamless","cadence_table":[...],"judder":{"threshold_gt_ms_relative":1.5,"threshold_ge_ms_relative":3.0,"expected_gt30_pct_50fps_at_60hz":20},"acceptance":{"window_s":10,"windows":3,"p95_ms":20,"none_gt_ms":30,"av_sync_ms":20},"rules":["no_setPreferredDisplayModeId_in_live","one_pass_per_stage_per_frame","no_redraw_same_content","fp_no_touch_audio_codec_filters"]}
Estado de cada regla: assumed (diseno) hasta medir en TV; medido solo con UHDCAD de 3 ventanas.

## 1bis. Arbitraje ASINCRONO (permite doble control sin superposicion)
- Se permite que coexistan Media3 (ONLY_IF_SEAMLESS) y la ventana/RefreshHost, pero NUNCA simultaneamente sobre el modo de panel.
- Propiedad con un unico escritor a la vez: por defecto Media3. La ventana toma el control solo tras concesion explicita (RefreshHost.replaces) y lo suelta al salir/stop.
- Comunicacion asincrona (hilo propio, cola de 1, sin esperar al hilo de video); nunca bloquear el renderer ni el hilo de reproduccion.
- Ninguno emite mientras el otro esta en transicion (cooldown entre solicitudes >= 1 s; una solicitud por cambio, nunca por cuadro).
- Si ambos piden Hz distintos: gana el escritor actual; el otro registra "superseded" y no reintenta hasta el cooldown.
