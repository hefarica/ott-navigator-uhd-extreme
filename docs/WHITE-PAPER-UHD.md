# Cuándo mejorar la imagen y cuándo dejarla pasar

**Continuidad del directo · 13 dic 2026.** La 45 incorpora una ventana de lectura móvil y se instaló como piloto en el Xiaomi. La continuidad sin microcortes sigue pendiente de certificación. La 31 se conserva como respaldo. Ver el [plan preventivo](PLAN-PREVENTIVO.md), los [perfiles LAB](MAPA-BUFER.md), el [registro de las pruebas](evidence/reserva-45.json) y el [simulador para abrir localmente](Reserva-en-directo.html).

**Piloto 39 en Xiaomi.** La base de retorno sigue siendo la 31. Ver [recuperación y pruebas en TNT 4K](CONTINUIDAD-EN-DIRECTO.md) y [huella y tiempos de la 39](evidence/directo-39.json). La medición del corte controlado y la del corte espontáneo corresponden a condiciones distintas.

**White Paper · OTT Navigator UHD Extreme · Diciembre de 2026**
Ingeniería de reproducción IPTV en un dispositivo compacto conectado a un televisor 4K

## El hito

En el canal Sky Sports Main Events 4K había datos de red suficientes para recibir vídeo, pero el reproductor se quedaba sin avanzar. Tras recuperar la imagen apareció otro problema. Faltaba el sonido. El usuario confirmó después que había vuelto y señaló un desfase. Fueron tres observaciones distintas de la misma emisión.

La contribución del piloto consiste en identificar la pista que impedía arrancar, recuperar el AAC del propio transporte y mantener una salida de vídeo UHD en el Xiaomi. La corrección vive en el lector común de MPEG-TS. No contiene números de canal, nombres de ligas ni una lista de proveedores. En el piloto 29 se midieron 50 cuadros por segundo en una ventana de 2,52 s, salida de audio estéreo a 48 kHz y una reserva de más de 20 s en régimen estable. Todavía falta validar el instante audible respecto a la acción visible.

El objetivo del proyecto es conservar la mejor representación que pueda sostener el conjunto formado por la señal, el reproductor, la salida HDMI y el televisor. En una transmisión deportiva, mantener el movimiento y el sonido del balón puede aportar más que aplicar una segunda pasada de nitidez que obligue a perder cuadros.

## Qué cambió al volver a la versión 31

En la [prueba de retorno](evidence/live-edge-31-2026-12-13.json), el directorio de 26.568 canales apareció en 4,032 s, incluidos 2,620 s de autenticación. En una apertura previa la autenticación había tardado 24,610 s. El catálogo local seguía esperando esa operación. Conviene medir las dos etapas y ensayar una vista local de solo lectura mientras se confirma la sesión. Las versiones se probaron en momentos distintos. La variación impide atribuir el fallo a una sola modificación.

La reserva tiene dos usos. Sostiene la imagen ante una caída y da tiempo a preparar la lectura siguiente una vez cerrada la anterior. En un corte controlado, preparar 66.475 bytes llevó 1,610 s. Al cambiar aún quedaban 17,692 s de reserva. El primer cuadro nuevo llegó 3,295 s después del corte. Ese intervalo incluye la reproducción de cuadros ya recibidos. Para conocer la interrupción visible hace falta medir entre presentaciones en pantalla.

La imagen mejorada también tiene un coste. En Ziggo Sport 1 HD, con 720p de entrada y superficie UHD, el contador de descartes pasó de 100 a 537 mientras el audio seguía avanzando. La reserva rozaba los 24 s al final. Conviene comparar en el mismo equipo y sobre el mismo fragmento la salida directa y la filtrada, registrar los tiempos entre cuadros y reducir el trabajo gráfico si aumentan las pérdidas. La cantidad de datos almacenados por sí sola no demuestra fluidez.

## 1. Qué enseñó el canal 4441

| Observación | Interpretación | Cambio verificable |
|---|---|---|
| Llegaban bytes, pero la reserva reproducible seguía a cero | La descarga no garantizaba pistas válidas. Se registraron errores en el análisis de cabeceras AC-3 y formatos de audio inválidos. | Separar el caudal, el descubrimiento de pistas, las muestras válidas y el progreso de reproducción. |
| Al aislar la pista 257 se recuperó el vídeo | El fallo de una pista podía bloquear toda la presentación. El usuario confirmó imagen sin sonido. | Limitar el aislamiento a la sintonización afectada. Probar de nuevo la pista en una sintonización manual. |
| La tabla de programa anunciaba E-AC-3, pero aparecían tramas ADTS coherentes | Una palabra de sincronía aislada no identifica el formato. | Examinar un máximo de 32 paquetes durante la detección y exigir cuatro cabeceras ADTS consecutivas, con frecuencia y canales compatibles y saltos determinados por las longitudes. |
| Cuatro cabeceras de inicio repetían una marca de tiempo incompatible con el vídeo | Tratar la marca como válida inmovilizaba el reloj de audio. La posición de llegada en red tampoco determina el momento de emisión. | Conservar las marcas plausibles. Si están fuera de la ventana de ±500 ms respecto al primer cuadro clave observado, usar esa referencia de vídeo y continuar con el reloj de muestras de AAC. |
| A los diez minutos el audio avanzaba, los cuadros se detenían y la superficie medía 0 × 0 | Android había activado el salvapantallas. Subir la reserva habría dejado el síntoma intacto. | Pedir pantalla activa desde la vista de vídeo durante reproducción o llenado. Retirar la petición cuando ya no corresponde. |

La detección solo se intenta en el camino de directo que utiliza este extractor. Conserva el lector del formato declarado si la evidencia es insuficiente. La recuperación de cabeceras se restringe a errores reconocidos. La ruta evita sustituir el audio por el de otra emisión, que podría tener un horario o una realización diferentes.

### El reloj y el desfase

A 48.000 muestras por segundo, una trama AAC de 1.024 muestras representa unos 21,33 ms. Ese dato permite construir una cadencia cuando el origen pierde las marcas de tiempo. Permanece una incógnita física. ¿A qué instante de la jugada corresponde la primera muestra? En esta señal, la cola de audio crecía a ráfagas mientras el vídeo avanzaba a otra velocidad. Restar los extremos de las dos colas habría dado correcciones de varios segundos y, en ocasiones, de signo contrario.

El ajuste A/V inserta silencio o descarta muestras PCM hasta alcanzar el desplazamiento elegido. Una orden de 50 ms equivale a 2.400 muestras por canal a 48 kHz. El procesador limita el relleno adicional a 40 ms por llamada y deja de corregir al alcanzar el objetivo. La calibración tiene sentido si el desfase permanece estable. Si cambia después de cada reconexión, el primer objetivo de investigación es hallar una referencia temporal fiable para cada tramo.

## 2. Lo que se puede pedir a la red

El arranque y la reserva de seguridad tienen metas distintas. El reproductor intenta ofrecer imagen en cuanto dispone de pistas válidas y suficiente material para arrancar. Después continúa cargando hasta el objetivo del perfil o el techo de memoria. Si la reserva cae, vuelve a pedir datos antes de agotarla. Una segunda interrupción exige una reanudación más conservadora.

| Estado del control de carga | Comportamiento |
|---|---|
| START | Alcanza el umbral de inicio. En P1 se observó un objetivo de 1,5 s de material disponible. |
| FILL | Mantiene la lectura hasta completar la reserva permitida. |
| CRUISE | Detiene la carga al alcanzar el objetivo o el límite en bytes, dejando margen para reanudar. |
| RECOVER | Recupera la lectura ante un descenso relevante o una interrupción. En P1 se observó un objetivo de reanudación de 3 s. |

**Ejemplo de capacidad, calculado para planificación.** Una señal constante de 16 Mb/s consume aproximadamente 48 MB de datos comprimidos en 24 s. Si la red baja a 8 Mb/s durante 10 s, la reserva pierde unos 5 s. Con 24 Mb/s útiles después de la caída se necesitan otros 10 s para reponerlos, siempre que el servidor permita leer por delante. Las colas de decodificación, el audio, las texturas y la aplicación consumen memoria adicional.

La estimación de caudal del cliente y sus reintentos actúan dentro de la aplicación. Si el origen ofrece una sola variante, el reproductor depende de los bytes que lleguen y de lo que ya guardó. La prioridad del tráfico en el router, el ritmo de entrega del servidor y la duración de una caída requieren mediciones aparte. Abrir varias señales en una cuenta de una conexión degradaría precisamente el servicio que se busca proteger.

## 3. Cuánto detalle se puede sostener

El presupuesto de un cuadro es 40 ms a 25 fps, 20 ms a 50 fps y 16,67 ms a 60 fps. Con 50 fps, dos costes válidos consecutivos por encima de 16 ms activan una reducción de trabajo. El ascenso exige al menos 120 observaciones estables y margen térmico. Sin temporización fiable de GPU, una cadencia sostenida permite volver al nivel móvil. El nivel de detalle superior necesita medición válida.

En material SDR, el filtro direccional inspirado en EASU usa el vecindario de cada píxel para limitar el realce. La reducción espacial busca zonas planas donde el ruido es más visible. Cuando se dispone de historial, la diferencia de luminancia reduce la intervención en movimiento. El píxel previo sirve para detectar cambio y no se mezcla con la imagen presentada. En la ruta ligera de alta cadencia se evita la copia adicional. Así se acota una fuente de estela introducida por el propio filtro.

| Entrada y condición | Resultado puntual en el piloto | Próxima comprobación |
|---|---|---|
| Carta 854 × 480 a 25 fps | Dos ventanas a 25 fps con etapa intermedia de 960 × 540 | Medir bordes, bandas y recuperación de texto pequeño con referencia. |
| Partido 1280 × 720 a 50 fps | Primer cuadro en 2,09 s en una sintonización. Se observaron 50 fps y un cambio de 59,94 a 50 Hz en la campaña. | Comparar césped, marcador y desplazamiento del balón con y sin el filtro hasta 1080p. |
| 1080p25 en vivo | 25 fps con el LAB abierto en una ventana de prueba | Medir tiempos del menú y cuadros de vídeo simultáneamente. |
| Carta local 1080p50 | En la vía gráfica se midieron 46,99, 45,96 y 44,96 fps en ensayos separados. Una ventana registró 62 pérdidas en 13 s. | Comparar la salida directa con la versión ligera. El fallo con fuente local permite aislar la carga gráfica de la red. |
| TNT Sports Ultimate y Sky en UHD | En la ruta directa se observaron HEVC de 3840 × 2160 y ventanas cercanas a 50 fps | Confirmar la resolución efectiva, color y detalle en la presentación física. La captura externa quedó negra en esa ruta. |

Una señal de 480 líneas puede llenar un panel 4K. Para afirmar que la mejora conserva textura hay que medirla. Para afirmar origen UHD genuino hace falta descartar escalado previo del emisor. La resolución declarada por el decodificador por sí sola no resuelve ninguna de esas dos preguntas.

### Cómo comparar lo que ve un aficionado

Usar una secuencia autorizada con versión de referencia, bajarla a cada resolución y volver a reproducirla con los mismos ajustes del televisor. Alternar ruta directa y filtro con el mismo tramo y el mismo refresco. Reservar las observaciones perceptuales para una prueba a ciegas.

| Región | Qué observar | Cómo detectar una regresión |
|---|---|---|
| Logo y marcador | Letras pequeñas, halo y contraste | Medir sobreimpulso en luma y croma y error de contorno sobre la referencia. |
| Balón y guayos | Doble contorno y pérdida de movimiento | Comparar posición por cuadro, repeticiones y residuo detrás del objeto. |
| Césped, pelo y piel | Textura fina, ruido y color | Comparar energía de detalle en zonas con textura y variación temporal en zonas planas. Rechazar una mejora que borre las dos por igual. |
| Cielo y sombras | Bandas y negros recortados | Usar rampas y una ruta de color conocida. Validar HDR por separado. |

## 4. Configuración y asistencia

La importación de doce perfiles permite cambiar objetivos de reserva y parte del filtrado sin recompilar. El [SSOT](SSOT-APK.md) enumera los campos interpretados. Los metadatos admitidos como descripción no demuestran la ejecución de un modelo, un remultiplexado ni una conversión de color.

El controlador local calcula un riesgo suavizado aproximadamente una vez por segundo. Pondera el estado anterior al 95 % y la alarma actual al 5 %. Conserva el contador y el valor cada 60 muestras. Esta memoria permite reaccionar a la historia reciente. La inferencia neuronal de imagen queda fuera de ese cálculo.

El usuario puede habilitar un servicio compatible con Chat Completions. Recibe perfil, reserva, pérdidas, estado de reproducción, estado térmico, caudal y riesgo. El cliente admite únicamente Automático, Estabilidad o Detalle. El control local continúa si falla la consulta. Telegram tiene permisos separados para enviar y recibir, con comprobación del remitente, el chat privado y la antigüedad. La campaña dejó los servicios externos sin activar.

## 5. Hoja de ruta para una familia de reproductores

| Orden | Trabajo y coste relativo | Evidencia que permite avanzar |
|---|---|---|
| 1 | Sincronía y arranque del 4441 · medio | Medir una referencia audiovisual común, estimar el desfase y su deriva tras reconectar. Reducir los 21,14 s totales del ensayo conservando pistas correctas. |
| 2 | Una sola política de presentación · medio | Trasladar la excepción del Xiaomi a `UhdPresentationPolicy` y registrar tamaño, ruta y causa de degradación en cada sesión. Aplicar I-13 a I-15. |
| 3 | Continuidad con red limitada · medio | Repetir caídas controladas sobre fuentes autorizadas, medir tiempos hasta agotar y reponer reserva, y completar las pruebas de cambio y duración. |
| 4 | Comparación visual e instrumental · alto | Medir variación de aspecto de hasta 0,5 %, sobreimpulso hasta 2 % y error de contorno hasta 0,5 px RMS según la especificación vigente. Documentar cadencia y temperatura sostenidas. |
| 5 | Portabilidad por capacidad · alto | Repetir en Xiaomi TV Stick 4K de segunda generación y sucesores, en Fire TV con sistema Android compatible y en onn. 4K. Documentar cada modelo, SoC, firmware, salida y margen de memoria antes de compartir una política. |
| 6 | Procesamiento más costoso · alto | Comparar una red pequeña a resolución de entrada y posprocesado direccional solo cuando quepan en el tiempo por cuadro. Reservar procesado fuera de línea y remultiplexado para pruebas específicas. |

La frecuencia se elige entre modos reales de la cadena de salida. En el Xiaomi conectado se observó un máximo de 60 Hz. Una ruta de 120 Hz deberá demostrar compatibilidad de dispositivo, puerto, televisor y fuente. Duplicar la presentación de un cuadro no añade posiciones del balón.

### Referencias de implementación

La [evidencia del piloto](evidence/sky-4441-2026-12-13.json), el [procedimiento reproducible](SOP-APK.md) y la [especificación 4K](../SPEC-INAPP-4K.md) son las fuentes para los resultados del proyecto. Las referencias externas orientan las siguientes mejoras.

| Referencia y licencia del repositorio | Aplicación y prioridad |
|---|---|
| [AndroidX Media 1.8.1](https://github.com/androidx/media/tree/1.8.1) · Apache 2.0 | Alta. Integración de Media3, lectores de transporte, efectos y control de carga. Coste incremental bajo. |
| [Android TV Samples](https://github.com/android/tv-samples) · Apache 2.0 | Alta. Contrastar navegación, foco y listas Compose con JetStream. Coste medio. |
| [Coil](https://github.com/coil-kt/coil) · Apache 2.0 | Media. Evaluar caché persistente de logos y miniaturas permitidas sin abrir otra conexión de vídeo. Coste medio. |
| [Android Performance Samples](https://github.com/android/performance-samples) · Apache 2.0 | Media. Medir arranque, interacción y cuadros tardíos con Macrobenchmark y perfiles de inicio. Coste medio. |

La meta de salida es una reproducción que se sostenga durante todo el partido. El avance que justifica la siguiente fase es concreto. Un fallo de audio que antes impedía ver el canal ahora se puede identificar, recuperar y ajustar desde el mando. Certificar que imagen y sonido corresponden al mismo instante es la siguiente medición decisiva.
