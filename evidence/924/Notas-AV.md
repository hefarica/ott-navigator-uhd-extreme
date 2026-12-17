# F2 · Sincronía A/V de Cristal 924

## Cambios y comprobaciones

| Archivo o prueba | Resultado observable |
|---|---|
| Flujo.kt, startAv, begin y finish | Un pulso de 125 ms en el looper del reproductor. Se cancela al cerrar la sesión y valida generación, propietario y formatos. El resumen de cada segundo consume la última decisión. |
| ClockAdapters.java y HeadPairs.java | Código conservado de la 923AV. Se interpola la posición del AudioSink entre dos lecturas que encierran la presentación MediaCodec o EGL, con separación máxima de 90 ms. El instante de beforeFrame describe la programación. Emplearlo como presentación real introduciría el tiempo de cola de vídeo en la deriva. |
| OutputClocks.java, pair, sample y dispatch | Descarte de pares de otra generación, repetidos o con más de 250 ms. Se conserva la fase de cinco fotogramas. Un cambio de formato o discontinuidad abre otra generación de salida. El reloj monotónico de los pares y el instante de la muestra se registran por separado. |
| AudioSync.java y AvSyncGuard.java | La política se obtiene del manifiesto validado. Se comprueban 15/120/400 ms, espera de 2 s, enfriamiento de 5 s, reserva mínima de 1 s y máximo gradual de 3 % con paso de 1 %. La reserva sólo aplaza la corrección A/V. |
| EventosFlujo.kt | Señal independiente de discontinuidad para el pulso rápido. Se conserva la señal utilizada por las estadísticas de continuidad. |
| ChannelAudioSync.kt, SlewPcm.java y Flujo.kt | En PCM16 se usa el actuador de solapamiento. Una orden fuerte se valida en el controlador activo y pasa por adjustAudio(targetMs,false) de forma transitoria. El ajuste manual prevalece, considera los cuadros de audio ya generados y conserva las preferencias. El límite es ±12 000 ms. |
| AvTrace.java, offer y export | Se serializa en el trabajador del LAB. Logcat usa av_sync. El fichero privado Cristal-923-Flujo.jsonl rota con dos segmentos de 4 MiB y arranca de nuevo al iniciar otro proceso. La exportación incluye decisiones y ventanas. La cola acepta 128 registros y cuenta descartes, rotaciones y errores. Para una prueba prolongada se necesita captura continua de logcat. |

Los campos `decision`, `offset_requested_ms`, `offset_generated_ms`, `offset_applied_ms` y `applied` distinguen una solicitud, las muestras producidas y el desplazamiento calculado al alcanzar la posición de salida. Este último es una estimación del reloj del sumidero. La sincronía física de pantalla y altavoz requiere una prueba externa de referencia. `drift_us` queda nulo cuando falta el par. Un valor positivo significa audio adelantado. `interval_ms` y `sample_in_range` reflejan cada intervalo real, incluido el que exceda 200 ms.

La integración emplea la salida PCM16 y el mecanismo de solapamiento existente. Sonic independiente sigue en `independent_speed_unavailable`. En audio comprimido de paso directo se registra `bitstream_observed` y, si el guard solicita un desplazamiento, `offset_unavailable`. La ruta comprimida carece del actuador PCM. La sincronía deja intactos la velocidad del reproductor, el vídeo, la LUT, los códecs y la selección de transporte.

## Prueba JVM local

Se ejecutó `bash av924/run.sh` desde el directorio de trabajo. Java 21 admite el nivel de código fuente y destino 17. En este entorno faltan los símbolos de `--release 17`. La herramienta informa una advertencia de ruta de módulos con `-source 17 -target 17`. Se usó un mapa auxiliar de JSON y la política de prueba definida en AvSync924Test.fixture. La clase Platform sólo sustituye el punto de arranque Android y el enganche EGL durante esta prueba. Ambas ayudas quedan fuera de la aplicación. El registro es jvm.log.

- PruebaAv produjo 129 808 comprobaciones aprobadas, incluida la coherencia multicanal y la contabilización de lo enviado al sumidero.
- AvSync924Test produjo 3 856 comprobaciones aprobadas. Se simularon ambas direcciones de deriva con pulsos de 125 ms durante 45 s, 15 s de asentamiento y 30 s de medición estable. Cada serie terminó con 240 muestras de medición y cero pares ausentes.
- La suite histórica AvSyncTest de 15 casos no apareció en la copia del repositorio consultada. Las comprobaciones anteriores corresponden a otras suites.

| Deriva inicial | P95 de deriva absoluta | P99 de deriva absoluta |
|---:|---:|---:|
| +91,700 ms | 9,773 ms | 9,796 ms |
| −92,300 ms | 13,517 ms | 13,542 ms |

Se detectó un fallo en la simulación de una segunda orden tras el intervalo de 5 segundos. Con una referencia de 620 ms se pidieron 652 ms al sumar una media móvil atrasada a la corrección ya reproducida. OutputClocks.dispatch limita ahora el nuevo ajuste a la fase medida pendiente. La prueba de repetición pasa en ambos sentidos, con tolerancia de 1 ms.

Para repetir en Windows con JDK 17 y el JSON generado de la aplicación, desde la raíz del repositorio, una vez reunidos F2.ps1, Platform.java y las dos pruebas en la misma carpeta, ejecutar el siguiente comando. La variable de entorno JSON_JAR debe señalar el archivo local de org.json.

```powershell
.\scripts\flujo924\pruebas\F2\F2.ps1 -JsonJar $env:JSON_JAR
```

## Pendiente en dispositivo

Comprobar que la APK firmada activa LAB 4, detectar intervalos fuera de 100–200 ms y estados de política ausente, medir deriva física con referencia A/V, verificar actuación en PCM y ausencia de ajustes en paso directo. Los percentiles anteriores proceden de entradas sintéticas. Para revertir, restaurar los archivos de la copia previa a F2, retirar AvTrace.java si era nuevo y volver a generar el paquete sobre la base original correspondiente.
