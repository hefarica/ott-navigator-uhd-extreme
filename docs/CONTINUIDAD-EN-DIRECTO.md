# Recuperación de una señal en directo

**Xiaomi MiTV-AFMU1 · 13 de diciembre de 2026 · horas de Colombia · piloto de reproducción**

## Qué causó la detención

El canal 4394, TNT Sports Ultimate 4K, dejó de entregar bytes durante la lectura. La telemetría identifica el punto de fallo de la APK y los errores de transporte. No permite asignar el primer cierre al Wi-Fi, al operador de internet ni al servidor de origen. Un panel que acepta la cuenta y devuelve el catálogo no acredita que la ruta de vídeo esté sirviendo cuadros actualizados.

| Hora | Observación en la 31 | Consecuencia |
|---|---|---|
| 14:00:57 | Se interrumpió la lectura con 18.554 ms almacenados. La apertura anticipada terminó sin datos en 1.569 ms. | La 31 sustituyó la fuente con 17.403 ms aún en cola. El primer cuadro nuevo llegó a los 6.860 ms con cambio de reloj. |
| 14:01:22 | Segundo corte, con 305 ms de reserva. | Tras consumir más de 12 MiB de muestras que el reloj consideró antiguas, el reproductor volvió a abrir el canal. |
| 14:01:41 y 14:01:46 | Android informó de 407 mientras indicaba que no usaba proxy. | Se agotaron tres intentos. La 31 esperaba intervención manual. La excepción por sí sola no identifica dónde se generó esa respuesta. |
| Más tarde | Se observaron también un tiempo de espera agotado y respuestas 502. | El servicio podía responder sin entregar vídeo reproducible. |

## Qué cambia para todos los directos

1. Una conexión de vídeo por cuenta. Tras cerrar el lector se intenta preparar una única respuesta nueva mientras se reproduce lo que queda. Una apertura vacía conserva la cola útil. El cambio de canal, la pausa, la salida y la liberación invalidan las tareas pendientes.
2. Los fallos recuperables de un directo seleccionado se atienden sin un tope de intentos. Las pausas entre solicitudes son 0, 250, 750, 1.500 y 2.500 ms. Luego se espera 4 s hasta el décimo intento y 8 s en adelante. El tiempo real incluye la respuesta de la red y el primer cuadro decodificable. Tras 15 s de reproducción estable se restablece el ritmo inicial.
3. Sin ruta de red se consulta el estado local cada 1,25 s. El retorno de la ruta adelanta el intento sin saltarse una espera del servicio. Un rechazo de acceso, un error TLS o una respuesta HTTP 407 directa no disparan la secuencia rápida. Para la excepción concreta de Android «407 sin proxy» la 39 espera 8, 15 y luego 30 s, sin cambiar identidad ni destino.
4. En MPEG-TS se compara el reloj de la señal con el último cuadro enviado a presentación. La 39 retira las muestras solapadas antes de encolar su contenido. Conserva la parte de la siguiente muestra, espera un cuadro clave posterior al corte y aplica el mismo ajuste al audio. Puede atravesar más de 12 MiB de solapamiento si las marcas de vídeo avanzan. La memoria temporal se limita a 4 MiB por pista de vídeo y 256 KiB por pista de audio. Se conserva la protección contra una señal inmóvil.
5. Con reserva parcial detenida durante cinco segundos, el vigilante solicita otra apertura. También caduca una precarga que no termina. La pantalla indica el intento actual cuando espera la imagen. Un vídeo bajo demanda o diferido conserva su política propia.

## Validación en el televisor

**Piloto 37.** La petición inicial tardó 18,753 s hasta el primer cuadro. A las 14:17:34 se interrumpió la lectura espontáneamente. Quedaban 800 ms. Cuatro intentos encontraron un transporte atrasado y dos recibieron la excepción 407. El séptimo recuperó la emisión a las 14:19:52, sin pulsaciones. Transcurrieron 137,736 s entre detección y primer cuadro. Se omitieron 885 muestras y el primer cuadro aceptado tenía una marca 2,560 s posterior al último enviado. A los 205,838 s de posición se registraron 10.294 cuadros de vídeo, 9.666 de audio, dos descartes del decodificador y unos 20 s de reserva. La demora motivó el tratamiento de solapamientos prolongados de la 39.

**Piloto 39.** Se instaló por actualización y se cotejó el SHA-256 en el dispositivo. El primer cuadro de TNT apareció en 3,606 s. En la prueba se interrumpió una lectura desde la propia APK de depuración a las 14:25:21. Se mantuvieron la red y el canal. La precarga acabó en 1,718 s y aún quedaban 19,808 s en cola. El primer cuadro nuevo llegó a las 14:25:24, en el primer intento, 3,069 s desde la detección. La APK descartó 184 muestras que sumaban 2.933.446 bytes. La marca de tiempo avanzó 720 ms sin reiniciar el reloj. La imagen entraba a 3840 × 2160 HEVC, con superficie UHD y salida PCM. A los 50,813 s de posición había 2.544 cuadros de vídeo, 2.397 de audio y un descarte en el nuevo decodificador. El arranque anterior había acumulado 24 descartes.

El corte espontáneo de la 37 y el inducido de la 39 ocurrieron en condiciones de servicio diferentes. No procede calcular una mejora porcentual entre ambos. El tiempo desde el corte hasta el nuevo cuadro incluye la precarga durante la que siguió disponible el vídeo anterior. La medición del hueco visible requiere medir cuadros efectivamente presentados por el panel. La marca positiva descarta retroceso de reloj en este ensayo, sin demostrar unicidad del contenido si el proveedor cambia las marcas. La prueba de más de 38 MiB de solapamiento es unitaria. El ensayo físico de la 39 solo alcanzó 2,93 MB.

## Cómo repetir y decidir

1. Comprobar el identificador y la firma. Instalar sobre la aplicación existente, sin borrar datos. Verificar el hash del paquete del dispositivo contra el [registro de prueba](evidence/directo-39.json). Mantener la [31 como punto de retorno](INVENTARIO-31.md).
2. Con control exclusivo, confirmar un solo lector, el canal correcto, al menos dos muestras con avance de vídeo y audio y una reserva útil. Conservar la hora local. En la variante de depuración y con autorización, el marcador privado de un solo uso `cache/live-io.once` simula un error de lectura. La variante de producción ignora la prueba.
3. Medir el intervalo de `bodyCut` a `recoveredMs`, registrar `handoff`, `attempts`, `discardedBytes`, `firstDeltaUs`, `clockReset`, `activeHttp`, búfer y descartes por decodificador. Exigir avance de audio y vídeo después del retorno. No publicar URL, credenciales, imágenes del proveedor ni registros sin sanear.
4. Ensayar aparte pérdida total de red y retorno, respuestas 5xx, rechazo explícito, pausa, salida, cambio de canal con espera pendiente y solapamiento largo en 4K. Repetir sobre HLS, Xiaomi, Fire TV y ONN antes de extrapolar. Quedan pendientes los ensayos largos y la certificación de presentación 4K, HDR y sincronía labial.

El ajuste de la 39 se limita a la recuperación. Se conservan los perfiles de la 31 y el inicio clásico. El menú opcional se evalúa por separado. Las 15 tareas de prueba de la 39 registraron 1.124 casos, 1.098 aprobados, 26 omitidos y cero fallos. Se ensambló la variante base de depuración ARM de 32 bits. No es una certificación de distribución.
