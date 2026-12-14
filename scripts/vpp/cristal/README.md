# Cristal 45 LAB-BRAIN 9.5.6 con VPP

Esta variante conserva la interfaz que el usuario tenía en el Xiaomi. La compilación Android general de `fix/playback` tiene el mismo paquete, versión Android y certificado de depuración, pero otra interfaz y otro reproductor. **No instales el APK general de Gradle sobre esta variante.** La firma acredita al firmante. La comparación del contenido acredita qué interfaz se conserva.

## Base y alcance

El punto de partida es la copia local de la APK 9.5.6 aportada por el propietario. Esta versión incorpora cambios posteriores al código fuente de Cristal 45 publicado. La herramienta requiere esa base exacta y trabaja sobre una copia local. El repositorio no incluye la APK, las claves de firma ni los datos del usuario.

| Componente | Comprobación |
|---|---|
| Base 9.5.6 | SHA-256 `a6d71b184e3d5e003e24694ca433730e550ac0791ca7650a1342a9363dc986d0` |
| Interfaz de Cristal | `classes4.dex` contiene 468 clases de UI. Su SHA-256 se conserva en `cc8340be2b3b84b5fbabf85dbfff15314b01000ce160ca66d754cb5b12ec3108` |
| Archivos protegidos | 432 entradas idénticas, incluidos manifiesto, recursos, fuentes, iconos, catálogo, ajustes y los demás DEX. Se excluyen las firmas de la comparación de contenido |
| Código cambiado | En `classes2.dex` se modifica EasuProgram. En `classes13.dex` se modifica PlaybackController. Audit.java normaliza y compara los demás métodos y campos |
| Código añadido | `classes17.dex` contiene únicamente las clases VPP. La verificación rechaza clases de otros paquetes o definiciones duplicadas |
| Versión rechazada y retirada el 13 de diciembre de 2026 | SHA-256 `5f2686dcf57339375ca7f1d589fdba8a83e2031be379655877cf40aaa0707add`. La instalación conservó el UID y la firma. Esta huella corresponde a ese archivo firmado concreto |

## Decisión del 13 de diciembre de 2026

La versión VPP 5f2686dc se retiró. Se restauró la 9.5.6 a6d71b18 con el mismo UID y volvió a reproducir. El propietario confirmó el menú y reportó problemas de imagen o movimiento. Es la referencia de interfaz y recuperación, sin aprobación de calidad.

| Sesión en Colombia | Señal | Capa | Intervalos | Mayores de 30 ms | Máximo | Menor búfer |
|---|---|---|---:|---:|---:|---:|
| Modelo 22:11:48 | HEVC HLG 2160p | DEVICE | 1500 | 0 | 20,574 ms | 12,749 s |
| [Rechazada 23:04:42](../../../docs/vpp/cristal-vpp-rechazada.json) | AVC 1080p | CLIENT | 1167 | 163 | 140,000 ms | 23,162 s |
| [Restaurada 23:10:30](../../../docs/vpp/cristal-restaurada.json) | AVC 720p | CLIENT | 1286 | 108 | 140,000 ms | 21,473 s |

Son sesiones diferentes. El comparador rechaza atribuir una diferencia a la APK al cambiar la señal. El compositor, las llamadas de dibujo y los contadores del decodificador miden fenómenos distintos. Los registros anteriores a VPP-01 carecen de vinculación automática del hash. La identificación procede de la verificación separada de instalación. No se suman incrementos de descartes con extremos solapados.

En la rechazada, UHDVPP indicó `SOURCE_FPS_N_D` y cero dibujos con ganancia. El adaptador solo leía `Format.frameRate`. En la restaurada, la lectura independiente a las 23:15:03 indicó P4, GL_CHAIN, FIT −7, spatial 0, dnr false y petición de 50 Hz. Esos datos no se trasladan entre sesiones.

### Prueba aislada VPP-01

La copia firmada de prueba es `f3a90b1e28fadce63940544c0e6cc7c9e41c845357fd69b0e1da5aceb8962b02`. Conserva 432 entradas, 483 clases de interfaz y actividad y las rutas de salida anteriores. Añade 30 clases VPP sobre la restaurada. Frente a la retirada se incorpora SourceCadence. No se fuerza la salida directa.

El único objetivo es recuperar y verificar la activación del refuerzo cuando faltan fps declarados. Se leen los PTS de entrada de drawFrame. Se requieren al menos tres segundos compatibles con una sola frecuencia antes de aceptar la estimación. Si todos los cuadros alternos faltan desde el primer PTS, la estimación por sí sola es ambigua. Los descartes del decodificador, la cadencia de capa y la señal declarada se revisan por separado. Los descartes impiden calentar el filtro y tras el primer intento bloquean otra intervención incluso cuando se pierde simultáneamente la estimación. En FIT de copia se introduce ganancia cero. El modo FIT −7 sí admite intervención. Se registran el origen de la tasa, la secuencia y los fallos de vinculación.

Con FIT −7 y spatial 0, una franja sintética de 3840 × 16 cambió en 4.813 píxeles al usar 0,6 y en 5.971 al usar 0,8. Las zonas de control se conservaron. Estos resultados de Mesa no acreditan la imagen en un Xiaomi.

## Control de versiones

El archivo privado `Control-Cristal-Xiaomi.xlsx` se conserva con las APK y una copia de solo lectura del respaldo. Su contrato en `control.json` protege las 21 reglas, los identificadores, la modificación única y las huellas de los inventarios. El validador usa los datos originales de la hoja, sin fiarse de resultados de fórmulas guardadas. Para otra prueba se crea una copia del Excel, se conservan los registros anteriores y se revisan el contrato y el nuevo contenido en el repositorio. No aceptar una APK general de Gradle con el mismo nombre y firma. No publicar APK, datos de acceso ni claves.

1. Ejecutar `Preparar` antes de construir. El comando de compilación lo exige. Usar el original extraído y una copia protegida independiente.
2. Antes de instalar en el equipo de ensayo, validar E01 a E07, incluido el estado del dispositivo, y ejecutar `Ensayar` con el archivo firmado. Solo con este resultado y la autorización aplicable se puede sustituir la APK de ensayo conservando los datos. No interrumpir una edición en el laboratorio.
3. Conservar la misma señal para comparar. Medir el vídeo con la superficie visible y guardar un informe nuevo vinculado a la candidata. Para esta prueba de 50 fps se exige evidencia positiva en los tres tramos, sin descartes, huecos de muestras ni pausas mayores de 30 ms. No se extrapola el umbral a señales de otra cadencia.
4. Registrar las comprobaciones de imagen y continuidad en el Excel. Ejecutar `Aprobar` solo con evidencia de la APK firmada. Las evidencias manuales requieren revisión independiente. El programa verifica su presencia, sin certificar por sí mismo la imagen. Si hay regresión, restaurar el respaldo verificado con la misma firma sin borrar datos y comprobar huella y UID.

```sh
python3 -B scripts/vpp/cristal/control.py Preparar --workbook "$BOOK" --previous "$BASE" --backup "$BACKUP"
python3 -B scripts/vpp/cristal/control.py Ensayar --workbook "$BOOK" --previous "$BASE" --backup "$BACKUP" --candidate "$SIGNED"
python3 -B scripts/vpp/reference.py --serial "$SERIAL" --windows 3 > "$REPORT"
python3 -B scripts/vpp/compare-live.py "$BEFORE" "$REPORT"
python3 -B scripts/vpp/cristal/control.py Aprobar --workbook "$BOOK" --previous "$BASE" --backup "$BACKUP" --candidate "$SIGNED" --report "$REPORT"
```

## Resultado de VPP-01 y ampliación a 60 reglas

**VPP-01 quedó rechazada.** El 13 de diciembre de 2026, entre las 23:32:48 y las 23:35:46 de Bogotá, se ensayó la APK `f3a90b1e`. La reversión automática restauró la 9.5.6 `a6d71b18`. Se verificaron la huella y la conservación del UID. Después se observó vídeo de 720p.

La [evidencia de las 25 muestras](../../../docs/vpp/cristal-ensayo-vpp-01.json) registra 1.323 dibujos de EASU, ninguno con refuerzo. En 21 muestras se estimaron 50 fps por PTS. Las 21 registraron descartes previos a la activación (`BASELINE_DROPS`). En 20 hubo más de dos descartes y en una hubo dos. La última muestra pertenece a otra ejecución, con superficie de 0 × 0.

Antes del ensayo, a las 23:30:17, la 9.5.6 ya mostraba 30 intervalos mayores de 30 ms entre 1.438 intervalos de presentación en AVC 720p. Durante el ensayo se perdieron marcas de presentación de la capa y faltó una medición continua de 30 segundos. Quedan sin determinar la diferencia de fluidez y la calidad visual.

El control se amplió de las 21 reglas iniciales a 60. Este ensayo queda registrado como fallido. Para aprobar otro ensayo se requiere comprobar que el refuerzo se aplicó en cada uno de los tres tramos y medir por separado la continuidad de la presentación y la imagen.

## Funcionamiento

Se conservan el menú, la navegación y el laboratorio originales. En esta variante no se añade el panel de imagen del prototipo. El código consulta MQF y amvecm en modo de lectura, mide la interfaz y los contadores de vídeo por separado y usa la [referencia del canal modelo](../../../docs/vpp/referencia-4k.json). El registro local UHDVPP omite títulos, direcciones y credenciales.

La corrección utiliza las muestras espaciales del shader existente. No agrega lecturas de textura, otra pasada, otro reproductor ni una conexión de red. Requiere que la app anterior ya esté dibujando con EasuProgram, una señal de directo SDR identificada, superficie UHD, datos de temperatura válidos, al menos 2,5 segundos de búfer y tres muestras estables. La intensidad máxima es 1 hasta 576 líneas, 0,8 hasta 720 y 0,6 por encima. Conserva los límites locales y de color del filtro anterior. La orden caduca a los 1.500 ms sin renovación.

La ruta directa queda intacta. El ajuste adicional se omite en UHD, HDR, HLG, Dolby Vision, DRM, modo FIT sin corrección y cuando faltan datos. Los descartes y el déficit de cadencia suspenden el refuerzo. La app original sigue controlando la selección de ruta y su presupuesto de procesamiento. Los ensayos manuales de perfiles MQF y el selector de MP4 del prototipo permanecen fuera de esta variante. Una llamada de dibujo con ganancia no certifica la salida óptica ni la composición HWC.

## Reconstrucción privada

Requiere Java 17, Python 3.10 o superior, SDK Android 36 con build-tools 36.0.0, las herramientas de línea de comandos con dexlib2 y las dependencias Media3 1.8.1 y Kotlin 2.1.20 en la caché de Gradle. Compila primero `:app:compileBaseDebugKotlin` y `:core:uhd:classes` con el mecanismo de exclusión del repositorio. Solo se importan las clases VPP listadas en build.py. Usa un directorio privado de salida vacío.

```sh
python3 -B scripts/vpp/cristal/test-verify.py
python3 -B scripts/vpp/cristal/build.py --previous "$BASE" --backup "$BACKUP" --workbook "$BOOK" --out "$OUT" --sdk "$ANDROID_HOME"
python3 -B scripts/vpp/cristal/test-shader.py "$OUT/fragment.glsl" "$OUT/candidate.glsl"
```

La prueba del shader se ejecuta con Mesa EGL/GLES en Linux. En la franja sintética de 3840×16, las 20 configuraciones sin refuerzo coincidieron byte por byte con el original. Con refuerzo se redujo el error cuadrático del ruido sintético en los dos niveles evaluados. La escena real y la imagen final del panel requieren medición independiente.

Firma `aligned.apk` con la misma clave local que la base. Verifica el APK firmado y compara el SHA-256 del certificado con el original. Ejecuta la comprobación de contenido después de firmar.

```sh
apksigner verify --verbose --print-certs "$BASE"
apksigner verify --verbose --print-certs "$SIGNED"
python3 -B scripts/vpp/cristal/verify.py "$BASE" "$SIGNED"
```

Si cambia la interfaz, el paquete, la firma o la base, se descarta el candidato. Para la recuperación se conserva la APK original exacta. La instalación sobre la misma aplicación debe mantener los datos. Tras actualizar, comprueba la huella instalada, el UID y el arranque cuando el dispositivo esté libre. Comprueba UHDVPP, UHDPROGRESS y UHDRESERVE en una reproducción autorizada antes de declarar mejoras de imagen.

## Diagnóstico F1 y orden del ensayo de refresco

La medición de F1 se construye desde la base a6d71b18. El selector de refresco se reserva para F6. El control rechaza la construcción activa y exige el plan F1 a F9 registrado en el libro. El cambio de cuenta, la pérdida del vídeo o un tramo incompleto invalidan la toma. Una retirada se verifica por la huella del paquete y la identidad Android en el mismo perfil. Una prueba de diagnóstico no sustituye la versión instalada permanentemente.

### Originales contrastados

| Producto | Evidencia y alcance |
|---|---|
| OTT Navigator 1.7.3.3, build 25110201 | Huella idéntica del paquete instalado y la copia local. El DEX incluye afr2, afrr, afrmd, modos compatibles y preferencia de modo. Sin reproducción de una segunda sesión ni lectura de las opciones privadas de OTT. |
| OTT Navigator 1.7.6.1, build 26110708 | El [catálogo extraído](../../../docs/KEYS_1761.tsv) y el [historial del fabricante](https://faq.ott-nav.com/changelog) identifican afr-twins. La [guía de refresco](https://faq.ott-nav.com/playback/frame-rate) distingue frecuencia exacta, múltiplos y modos fijos. El ajuste automático se activa por elección del usuario en OTT. |
| Cristal 9.5.6 | MatchCadence ya exige dos lecturas próximas, mantiene resolución, evalúa múltiplos y recupera la preferencia previa al salir. La versión de partida consulta LiveFrameBudget. F1 observa la tasa declarada, los PTS y el modo físico de forma independiente. |

El Xiaomi anunció a 3840 × 2160 los modos 23,976, 24, 25, 29,97, 30, 50, 59,94 y 60 Hz. Los identificadores son locales. Una frecuencia múltiplo de los fps puede permitir intervalos regulares. No acredita que cada cuadro llegara. Se registran por separado la solicitud, el modo físico observado, el compositor, los intervalos de capa y los descartes de decodificación. En los registros de observación de F1, issued es la propuesta descartada, no una solicitud a Android. La [documentación de Android](https://developer.android.com/media/optimize/performance/frame-rate) explica el carácter consultivo de la preferencia. El [aviso de Media3](https://developer.android.com/reference/androidx/media3/exoplayer/video/VideoFrameMetadataListener) proporciona el tiempo objetivo de presentación. No mide la ejecución real de la liberación ni el final de GPU.

### Cambios de la copia F1

| Clase y archivo | Alcance de la modificación |
|---|---|
| PlaybackController en classes13.dex | bindPlayer$lambda$34 observa presentación y tiempo objetivo. getCadenceFps conserva el registro v0 con el resultado original. emitStats observa contadores y modo. applyPlayback, bindPlayer, stop y release reinician el observador. |
| AfrBridge, AfrPolicy y SourceCadence en classes17.dex | Tres clases para diagnóstico. La predicción se descarta en F1. No se añade el filtro VPP, ni se reemplaza la superficie, el reproductor o la política térmica. |
| 483 clases de interfaz y actividad, 433 entradas protegidas | Se conservan AndroidManifest, recursos, ajustes, laboratorio, shaders y clases de interfaz. La auditoría normaliza y comprueba todo el DEX modificado salvo las siete firmas indicadas. |

El libro de preparación debe ser el correspondiente a la fase abierta. La versión archivada con la prueba cerrada impide repetirla como una prueba nueva. El siguiente ejemplo genera una copia local sin instalarla. Después de la firma, el parámetro PAYLOAD se toma del resultado de la compilación.

```sh
python3 -B scripts/vpp/cristal/build-afr.py --previous "$BASE" --workbook "$BOOK" --backup "$BACKUP" --out "$OUT" --sdk "$ANDROID_HOME" --trace
python3 -B scripts/vpp/cristal/build-afr.py --previous "$BASE" --verify "$SIGNED" --sdk "$ANDROID_HOME" --payload-sha256 "$PAYLOAD"
python3 -B scripts/vpp/reference.py --serial "$SERIAL" --windows 3 --detail > "$RAW"
python3 -B scripts/vpp/cristal/receipt.py docs/vpp/cristal-f1-base.json
```

La captura de reference.py es solo de lectura. Para completar un recibo se exige corroborar por separado misma selección, UID y sesiones, muestras de UHDAFR y traza de Perfetto en las ventanas de la candidata. No se publican UID, nombre, historial de canales, dirección del equipo ni traza privada. [Medición inicial](../../../docs/vpp/cristal-f1-base.json) y [recibo de fase](../../../docs/vpp/cristal-f1-recibo.json). Los máximos y porcentajes se calculan en intervalos de presentación. Los pares de contadores válidos tienen duración menor de 2.500 ms, la misma fuente y contadores no decrecientes. Al agregar, deduplicar por ambos extremos del par.

F1 exige tres ventanas enlazadas y justificación explícita de todo dato no disponible. La aprobación de fluidez requiere además tiempos reales de GPU y liberación. F2 exige observar DEVICE en la capa de vídeo de la ruta directa y un máximo de dos descartes por intervalo con cobertura continua. F3 evalúa temporización. F4 evalúa presupuesto gráfico. F5 exige refuerzo VPP en los tres tramos. Solo entonces F6 puede cambiar el refresco. Siguen audio, calidad visual y estabilidad prolongada.

Para medir F1 manualmente sobre el canal ya abierto, se puede usar el siguiente lector. Verificar antes la cuenta de ensayo, el identificador del paquete, la huella de la candidata y que solo exista una sesión del proveedor. El lector ejecuta una serie de sondeos desde el equipo para que el intervalo entre llamadas de red no vacíe el historial de SurfaceFlinger. La comparación del primer elemento de recientes se hace exclusivamente en memoria. Esa comprobación solo establece continuidad de la selección. La traza local puede contener datos de aplicaciones y debe mantenerse privada.

```sh
python3 -B scripts/vpp/cristal/capture-f1.py --serial "$SERIAL" --out "$PRIVATE_CAPTURE"
python3 -B scripts/vpp/cristal/receipt.py "$PRIVATE_CAPTURE/F1.json"
```

El formato de configuración de Perfetto se probó en Android 14. Si una captura queda sin tiempos compartidos entre sondeos o se interrumpe la sesión, descartar la toma completa. No combinar ventanas de distintos intentos. Una APK de retorno es una copia del programa. La reinstalación no sustituye la copia de datos privados, preferencias e historial del usuario.

### F1 del 14 de diciembre de 2026

[Medición de diagnóstico](../../../docs/vpp/cristal-f1-medicion.json). El objetivo fue medir la cadencia sin cambiar el menú, el modo de pantalla ni el tratamiento visual. La app volvió al respaldo `a6d71b18` con la misma selección y vídeo visible. La instrumentación cumplió la toma de datos. La fluidez sigue sin aprobarse.

| Ventana de 10 s | Marcas de vídeo en Perfetto | Intervalos de presentación | Más de 30 ms | P95 | Máximo | Mayor delta de descartes |
|---|---:|---:|---:|---:|---:|---:|
| 1 | 450 | 443 | 26 | 40 ms | 120 ms | 9 |
| 2 | 458 | 453 | 25 | 40 ms | 100 ms | 9 |
| 3 | 459 | 456 | 25 | 40 ms | 100 ms | 7 |

La entrada fue AVC 1280 × 720. Se observaron 50 Hz en el modo 45 y composición CLIENT. De 26 lecturas, diez estimaron 50 fps por PTS y dieciséis siguieron en espera. Se contaron 25 objetivos de entrega en las ventanas. La primera lectura se refería a un objetivo 55 ms anterior al comienzo. En 25 de los 27 pares de contador distintos hubo más de dos descartes. La referencia previa y F1 son emisiones en momentos distintos con diferencias de configuración y carga. La causa del retraso sigue abierta. F2 debe aislar la composición antes de intervenir en la temporización.

El archivo de Perfetto permanece privado. El lector de Android 14 `traceclock.py` compara las instantáneas de BOOTTIME y MONOTONIC y corrobora los tiempos de metadatos con la marca E1. La traza cubrió las tres ventanas, con una diferencia máxima de 43.959 ns entre marcas y avisos de la aplicación. La marca indica un aviso del reproductor. La composición se observó por sondeo, la presentación se midió por la capa y los tiempos reales de GPU y liberación permanecen sin dato.

Para verificar la huella y la firma de la copia conservada y volver a calcular las ventanas sin abrir el reproductor se usan los siguientes comandos.

```sh
sha256sum "$SIGNED"
"$ANDROID_HOME/build-tools/$BUILD_TOOLS/apksigner" verify --verbose --print-certs "$SIGNED"
python3 -B scripts/vpp/cristal/receipt.py docs/vpp/cristal-f1-medicion.json
python3 -B scripts/vpp/cristal/test-receipt.py
```
