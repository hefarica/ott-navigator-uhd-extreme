# Cristal 924AP · Arquitectura y criterios de funcionamiento

La calidad de una señal depende de cómo llegan los datos, de cuánto contenido queda reproducible, de la entrega al decodificador y de cuándo se presenta cada muestra. Una cifra alta de memoria reservada no garantiza que se estén reproduciendo cuadros a tiempo. La instrumentación separa esas cantidades y las relaciona con una generación de reproducción.

## Entrada y decisiones

La sesión Xtream aporta catálogo, canales y formatos anunciados. La guía utiliza la misma cuenta mediante solicitudes de metadatos. El selector de entrega da prioridad a LL-HLS, DASH-LL, HLS fragmentado, HLS TS y TS continuo, con las restricciones del dispositivo y del servidor. Una extensión por sí sola no demuestra la entrega de partes de baja latencia. El orden de los códecs se conserva. El cambio de respaldo a TS está limitado por el primer cuadro de la generación.

`Flujo.prepare` inicia el escaneo y registra la notificación de finalización. La primera lectura de LAB y la de metadatos son asíncronas. Al terminar la validación, se comunica la política al selector, se actualiza el perfil y se vuelve a publicar el catálogo compatible. `LabIdentity` compara el certificado y el contenido verificado con la identidad del paquete. `Lectura4.active` además requiere que la política activa tenga la huella del LAB actual. Se conservan LAB 3 y los catálogos heredados con verificación independiente.

## Reserva, entrega y cambio de canal

| Etapa | Medición o función | Pregunta que permite contestar |
|---|---|---|
| Entrada | `Wire`, reglas HTTP, tiempos y reintentos | ¿Está entrando contenido sin reintentos o esperas excesivas? |
| Reserva | `Flujo.tick` calcula el mínimo entre duración total almacenada y posición con datos menos posición reproducida | ¿Cuántos milisegundos son realmente utilizables? |
| Entrega | `EventosFlujo`, `LiveReserve`, `Continuidad` y `DecisionFlujo` | ¿Se están entregando muestras al ritmo esperado? |
| Salida de vídeo | `ClockAdapters`, `DisplayStamps` y `Presentation924` | ¿El decodificador o EGL presentan cuadros y en qué intervalos? |
| Salida de audio | `HeadPairs`, `OutputClocks` y `ChannelAudioSync` | ¿El reloj de salida de audio y el de vídeo son comparables? |

La meta de reserva combina perfil, disponibilidad del servidor, límite de memoria, duración de las partes y variación de tiempos. `Wire.configure` y `Wire.tune` reciben objetivo, techo, anticipación y parámetros de llenado. El gasto de datos de red, los bytes de la reserva, el coste de procesamiento de imagen y el tiempo de vídeo reproducible son magnitudes distintas. La 924 conserva la política de imagen y no incorpora una orden de desactivar filtros desde la sincronización.

Al comenzar otro canal, `ZapSession.request` abre una generación. `SerialSwitchQueue` y `Flujo.zapLinear` delimitan la entrega de la fuente continua. Las señales de fin, recuperación y primer cuadro quedan sujetas al propietario de la sesión. `ZapSession.first` evita atribuir al canal nuevo la imagen tardía del anterior. La latencia real depende de la red, el servidor y el primer cuadro decodificable.

## Relojes y corrección

`beforeFrame` informa del instante programado y del PTS de vídeo. La comparación utiliza además las marcas de salida disponibles. Mezclar un PTS programado con un instante físico de reproducción puede introducir una corrección artificial. `OutputClocks` rechaza generaciones incompatibles, discontinuidades y marcas antiguas. Cuando faltan pares se conserva un diagnóstico explícito.

Cada 125 ms de programación nominal el controlador evalúa el estado. Una deriva positiva indica audio adelantado. La orden de ajuste se limita, se comprueba contra el controlador activo y se aplica fuera de las preferencias automáticas. La compensación audible puede llegar después de la orden. La telemetría registra la diferencia. El ajuste PCM16 trabaja por solapamiento. La velocidad independiente de Sonic sigue sin adaptador, y la salida comprimida de paso directo se observa sin modificarla.

En vídeo, `MatchCadence` solicita una frecuencia compatible cuando el usuario la habilita y el equipo lo permite. `Cadence924` preserva la resolución y exige estabilidad. Solicitud de frecuencia y confirmación de modo son estados distintos. `Presentation924` mide intervalos por generación y por fuente de reloj. El tiempo de interfaz y una marca de adquisición de superficie no prueban cuándo el panel físico mostró la imagen.

## Programación y continuidad de la guía

Después de autenticar, `EpgRepository` conserva una sola descarga concurrente. `EpgDownload` fija un tiempo de espera de 120 s, dos reintentos para errores transitorios y un límite de 256 MiB. `EpgParser` usa SAX, procesa gzip, normaliza las fechas y cuenta las filas con tiempos inválidos. La aplicación no resuelve entidades externas. Las identificaciones ambiguas por nombre quedan sin asignar.

`GuideDb` usa un índice por canal e inicio. Una escritura sustituye canales, programas y asociaciones dentro de la misma transacción. Los lectores siguen consultando la versión anterior hasta publicar la siguiente. Se conservan los identificadores auxiliares del mismo usuario y se purgan entradas de más de tres días. La vista solicita los canales cercanos a la posición visible y la ventana horaria. Los cambios de perfil de proveedor invalidan la sesión anterior.

**Cobertura en 12 horas** equivale a canales únicos de la lista con al menos un programa que empieza antes del final de la ventana y termina después de su comienzo, divididos entre todos los canales únicos de la lista. El cociente se presenta separado del número de asociaciones. La entrada XMLTV tiene prioridad sobre el servicio de metadatos y la guía corta por canal. La programación diferida requiere que el proveedor anuncie archivo válido para esa señal.

## Cómo se interpreta la evidencia

Los resultados de `Final-924.txt` identifican el archivo, las pruebas del lector, el muestreo sintético y la validación de formato y firmas. `Enlaces-DEX.txt` enumera conexiones en el código entregado. La medición real exige correlacionar eventos de tiempo, estado de reproducción, reserva, interrupciones por falta de datos y salida en la misma sesión. Los campos de `F8-Informe-vacio.md` quedan vacíos hasta obtener registros del Xiaomi. La cobertura de la cuenta, el porcentaje de intervalos mayores de 30 ms y la sincronía del canal Sky permanecen abiertos.
