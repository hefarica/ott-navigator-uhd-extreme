# Reserva y reconexión del directo con una conexión de vídeo

**Xiaomi MiTV-AFMU1 · TNT Sports Ultimate 4K · 13 de diciembre de 2026 · Bogotá**

El objetivo es conservar la reproducción actual hasta comprobar que el siguiente tramo contiene vídeo nuevo y audio utilizable. Una respuesta HTTP, incluso 206, solo confirma transporte. Aumentar la frecuencia de reintento resuelve una parte del problema.

## Esquema de control

1. **Vigilar.** Medir reserva reproducible, avance del vídeo y el audio, bytes recibidos, silencio de red y memoria. Estimar la pendiente del búfer durante la carga. El perfil P1 parte de 24 s de objetivo y 15 s de aviso. El objetivo aumenta con variación, coste de filtros y recuperaciones lentas, sujeto a tiempo y memoria.
2. **Preparar sin ocupar otro cupo.** Al inicio o ante riesgo, resolver el nombre del servidor y preparar localmente la petición del mismo canal. Sin un segundo socket de vídeo, sin petición de prueba y sin cortar una lectura útil por una oscilación.
3. **Recuperar.** Ante fin de flujo o error real, cerrar la lectura averiada, liberar su permiso y usarlo en la siguiente mientras el decodificador consume la cola anterior. Primer intento inmediato tras estabilidad. Reintentos transitorios persistentes, incluso con reserva cero. Pausar al detener la reproducción, cambiar de canal o perder la ruta. Verificar de nuevo la ruta cada 500 ms.
4. **Comprobar antes del cambio.** En TS con reserva y reloj disponible, buscar un cuadro clave posterior al último enviado al renderizador y, si había audio, una muestra próxima. Comprobar otra vez el reloj al entregar el flujo. Mantener la reserva anterior si el candidato falla. Al agotarse la cola, seguir intentando la apertura directa.
5. **Rellenar y estabilizar.** Una sola descarga, con lectura anticipada concurrente con la decodificación y presentación. En TS, hasta 12 lecturas de 32 KiB por tanda si hay bytes disponibles. Solo la primera puede esperar datos. Las adicionales comparten 2 ms. El límite real lo imponen la fuente, la red y la memoria. Con 32 MiB de carga y 20 Mbit/s constantes caben como máximo teórico 13,42 s antes de otros costes. El objetivo de 24 s no siempre cabe.

## Cuánto tiempo queda

Sea B la reserva en segundos reproducibles, r los segundos de contenido útil aceptados por segundo de reloj y v la velocidad de reproducción. No contar bytes repetidos, todavía sin decodificar por falta de referencia o que no pueden presentarse a tiempo. Con tasas constantes, sin reinicios y antes de llegar a los límites,

- Cambio de reserva en Δt → **ΔB = (r − v) Δt**.
- Tiempo hasta vaciarse → **B / (v − r)** si r < v. Con r ≥ v la reserva no disminuye mientras esas tasas se mantengan.
- Tiempo de llenado hasta G > B → **(G − B) / (r − v)** si r > v. A igualdad de entrada y consumo no hay ganancia.
- Ante pérdida total de entrada, solo se cubre el corte con margen si **B / v > apertura + reintentos + preparación para presentar + margen**. Una espera adicional debe caber en el sobrante. Si ya no queda margen, iniciar el siguiente intento admisible en cuanto se libere el cupo.

Para tasas variables la condición de reserva estrictamente positiva se comprueba en **cada instante** del intervalo. B inicial + segundos útiles admitidos − consumo previsto − segundos perdidos al sustituir la cola tiene que ser mayor que cero. Conservar el búfer ayuda, pero los saltos de reloj, la decodificación y la sincronización también pueden interrumpir la imagen.

## Evidencia en el dispositivo

| Versión y evento | Reserva al detectar | Resultado observado |
|---|---:|---|
| 39 · 14:36:13 · espontáneo | 2,308 s | La apertura falló en 1,599 s. Quedaban 1,216 s cuando se ordenó esperar 8 s. El primer cuadro nuevo tardó 13,001 s. |
| 39 · 14:46:33 · espontáneo | 2,291 s | La apertura falló en 0,723 s. Quedaban 1,880 s y la espera fue de 8 s. Retorno en 11,168 s. |
| 43 · 15:01:10 · una lectura interrumpida a propósito | 23,448 s | Se tomó la solicitud preparada 17 ms después de programar el retorno. Apertura y prefijo en 1,834 s. Quedaban 21,697 s al cambiar. Cola nueva a cero, una muestra BUFFERING y primer cuadro en 2,605 s. Reserva de 24,096 s a las 15:01:28. |
| 43 · 15:02:00 · espontáneo | Al cambiar quedaban 18,682 s | Tras 3,003 s sin bytes, el primer cuerpo aportó 69.371 bytes antes del cambio. La nueva cola quedó en cero. El segundo intento esperó 250 ms. Retorno en 14,430 s. |

La 39 notificó el primer fallo de lectura al controlador en 1 ms. Faltaba la hora del último byte para medir el plazo anterior al fallo. Los 13,001 s llegan hasta el primer cuadro de la fuente nueva. La duración visible de la pausa no se midió. Las pruebas forzada y espontánea tienen condiciones distintas. El contador de descartes del decodificador UHD en la prueba forzada de la 43 fue cero, aunque el contador global ya contenía descartes de otro canal AVC 1080p. La salida de pantalla 4K por sí sola tampoco demuestra resolución nativa del contenido de origen.

## Qué cambia en el piloto 44

- **Tiempos independientes.** Se separa la detección de riesgo de la expiración de una lectura y de la pausa entre intentos. El plazo por lectura TS es la referencia de segmento más la tolerancia de estancamiento, acotado entre 4,5 y 6,5 s. En P1 da 4,75 s. Los 3 s del piloto 43 coincidieron con varios fallos tras 3,003 s de silencio. Eso no identifica la causa externa del silencio.
- **Reintentos.** La espera programada en fallos transitorios queda limitada a 500 ms en los primeros ocho intentos P1 con reserva baja y a 1 s después. La excepción específica de Android por desafío de proxy sin proxy recibe entre 350 y 1.000 ms. Estos límites controlan el tiempo inactivo después del fallo. DNS, conexión, redirecciones, lectura y servidor tienen tiempos propios. Una petición que aún sigue en curso ocupa el único permiso. Las denegaciones de acceso, los límites explícitos del servicio y los errores de seguridad quedan fuera del ciclo rápido.
- **Validación de la entrada TS.** Con más de 800 ms y reproducción en marcha cabe preparar una apertura. Si existe reloj del proveedor, un extractor de Media3 inspecciona en memoria el mismo cuerpo HTTP. Busca vídeo con dimensiones, cuadro clave y, si la fuente anterior tenía audio, una muestra de audio a ±250 ms del cuadro. Es un umbral de admisión, no una medición de sincronización labial. Maneja el reinicio de reloj mediante dos marcas de vídeo en avance y revisa el último PTS antes del cambio. Usa páginas de hasta 64 KiB bajo demanda, con máximo adicional de 12 MiB en UHD o 6 MiB en otras resoluciones. En la 44, el reproductor recibe una sola vez los bytes del prefijo admitido. Sin reloj, o si ya no queda cola útil, sigue disponible el retorno convencional.
- **Recuperación y cadencia.** Se conserva la reproducción directa de 4K del Xiaomi. Tras al menos 10 s con poca reserva y flujo activo, en TS adaptativo con PCM, fuera de túnel y sin velocidad manual, la aplicación puede pasar temporalmente a 0,985×. A una entrada exacta de 1× se ganan 0,9 s por minuto a costa de retraso y posible variación de cadencia. Vuelve a 1× al recuperar el umbral o al dejar de aplicar. El retorno automático oculta el aviso de reconexión.
- **Compatibilidad.** La APK usa las [reglas del JSON](MAPA-BUFER.md). Para el directo lineal pide el inicio de la representación actual con `Range: bytes=0-` y `Accept-Encoding: identity`. Valida el intervalo de un 206 y acepta un 200 completo. No arrastra el desplazamiento de un TS anterior. Los segmentos HLS siguen su rango declarado. `Priority` expresa una preferencia para la petición siguiente. No reserva capacidad en el router ni obliga al proveedor a entregar más contenido. Véanse [RFC 9110 §14](https://www.rfc-editor.org/rfc/rfc9110.html#section-14), [RFC 8216 §4.3.2.2](https://www.rfc-editor.org/rfc/rfc8216.html#section-4.3.2.2) y [RFC 9218](https://www.rfc-editor.org/rfc/rfc9218.html).

## Resultado de la 44 y decisión para la 45

En la 44, el primer cuadro de TNT llegó en **2,581 s**. Fuente y superficie indicaron 3840 × 2160. El audio AAC se entregó en PCM. Se observaron 24 descartes iniciales del decodificador. La reserva alcanzó 19,880 s y se observó el límite de 32 MiB antes del objetivo P1.

A las 15:08:08 la APK detectó riesgo con 16,578 s de reserva. A las 15:08:12, tras 4,762 s sin bytes, quedaron 13,154 s. La petición preparada tomó el permiso 12 ms después de programar el retorno. Dos intentos de preparación tardaron 5,893 y 5,947 s y fallaron con clasificación OTHER. Se preservaron 7,411 s tras el primero y 1,212 s tras el segundo. Las esperas fueron 250 y 500 ms. Con unos 707 ms restantes se pasó a apertura directa.

El primer cuadro nuevo apareció a los **27,501 s**. La APK registró 46.198.050 bytes excluidos por solapamiento temporal y una diferencia de +320 ms en el reloj de vídeo. Volvió a entrar en recuperación con solo 178 ms de reserva y persistió incluso a cero. El contador llegó como mínimo al intento 13. Esto **no acredita continuidad**. El motivo exacto de cada fallo OTHER quedó sin identificar. El volumen observado posteriormente supera el tope fijo del intento anterior, pero no demuestra que ambos intentos chocaran con ese tope.

La **45** mueve la ventana de lectura en el mismo cuerpo TS cuando el reloj confirma material anterior en avance. Reutiliza páginas múltiplo de 188 bytes, conserva el tramo reciente y acota el consumo de memoria del prefijo. Al cumplirse 12 s solo prolonga la preparación si las marcas siguen avanzando, con reevaluaciones cada 2,5 s y un límite de aproximadamente un minuto. Evita que una muestra baja de 400 ms cancele el llenado si están entrando bytes recientes. Mantiene la vigilancia por falta de progreso. Un flujo con imágenes antiguas congeladas, un formato incompatible o la ausencia de datos útiles siguen siendo causas de fallo.

## Medición del piloto 45 instalado

En el Xiaomi, TNT Sports Ultimate 4K entregó HEVC 3840 × 2160 y audio AAC por PCM. Primer cuadro en 2,887 s. Se observó una muestra de carga inicial antes del primer estado PLAYING. La consulta con rango recibió HTTP 200. La preparación local se registró sin abrir un socket adicional.

Entre las 15:15:02.332 y las 15:17:09.065 de Bogotá se registraron **109 de 109 muestras en PLAYING** y 0 en BUFFERING, durante 126,7 s. Reserva máxima de 24,458 s y última de 23,389 s. Último contador de descartes del decodificador de vídeo en 28 desde las 15:15:04.589. No hubo una pérdida de lectura ni un cambio de fuente en esa ventana. La recuperación real de la 45 sigue por demostrar. No se indujeron cortes.

La compilación baseDebug para ARM de 32 bits pasó 1.136 pruebas, con 26 omitidas y cero fallos. La prueba sintética modeló el volumen de 46.198.050 bytes en una conexión simulada, comprobó el límite de memoria del prefijo y comparó byte por byte el tramo conservado. La señal real puede tener otros códecs, ritmos, relojes o tablas de programa. La firma y huella de la APK instalada coincidieron con las de la copia en Descargas. Los números 31, 39, 43, 44 y 45 identifican pilotos internos. Para identificar la compilación se debe comparar la huella, dado que el paquete de prueba conserva versionCode 1.

## Cómo validar el siguiente hito

1. Registrar por canal y versión el último byte, la última imagen enviada, los PTS de audio y vídeo, los permisos ocupados, los milisegundos de espera y el primer cuadro presentado. Separar cortes espontáneos de fallos de lectura provocados. Publicar P50 y P95 por causa y número de eventos. Evitar direcciones, claves y contenido multimedia en las trazas.
2. Con una fuente de prueba propia, reproducir fallos de 0,5 / 1 / 2 / 4 / 6 / 8 / 13 s con 4, 5, 6, 8, 15 y 24 s de reserva. Variar las tasas de entrega, insertar material repetido y reinicios de PTS. Probar zapeo, pausa y cancelación mientras se abre. Exigir un permiso máximo, cola conservada si falla el candidato y cero retrocesos con reloj comparable.
3. En el Xiaomi, ampliar la prueba de la 45 con el mismo canal y con 480p, 720p, 1080p y 2160p. Medir el mayor intervalo real entre cuadros y las interrupciones de audio. Una captura, el estado PLAYING o un cuadro aislado no certifican ausencia de microcortes. Repetir con señal de deporte y tasas de 25/50 y 30/60 fps.
4. Para eliminar el hueco al cambiar, validar un empalme dentro de la misma cola de Media3 cuando códec, reloj y pistas sean compatibles. El cambio actual aún puede reinicializar la cola. Si faltan segundos en el origen, dar prioridad al primer punto nuevo decodificable, registrar el salto y evitar repetir escenas. Mantener la 31 como punto de retorno y la 39 como referencia comparativa.

[Mediciones y huellas](evidence/reserva-45.json) · [Simulador de los cortes de la 39](Reserva-en-directo.html) · [Mapa de perfiles](MAPA-BUFER.md)
