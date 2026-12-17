# Cristal 924 · Diagnóstico previo de la 923

**16 de diciembre de 2026 · F0 realizado sobre 923AP · F1 pendiente de decisión**

La APK de entrada coincide con la solicitada. La 923AP contiene dos rutas de lectura de LAB. El acceso completo a XMLTV y la llamada de sincronía automática carecen de invocaciones directas en esa versión. En el Xiaomi se probó otra compilación, **923AV**, con los relojes de salida conectados. Esta comprobación no genera una 924 ni certifica señal en vivo.

Los nombres de archivos citados a continuación corresponden a la carpeta `evidence` del paquete de diagnóstico. Las líneas de smali proceden de baksmali 3.0.10. El archivo `Entradas.sha256` identifica los ocho adjuntos y el texto extraído para la tarea externa.

## Resultado de la verificación

| Objeto | Resultado verificado | Evidencia |
|---|---|---|
| Base original | `com.hfrc.ottnavigator.cristal923` · 90523 · 923AP · SDK mínimo 23, destino 36 | Badging.txt, líneas 1–3 |
| APK | `576536624109eadbe2cfd42ab1afa3cedc49a8c2505b077d9c48c686b7cd60cd` | F0_grep.txt, línea 1 y Respaldo.txt |
| LAB 4 | `a1addbaa29df80d0d87bfff7d74034d2f4d9c38bac158e7132cdaddb8b5b3a87` | F0_grep.txt, línea 3 |
| LUT | `81363a377e86193c02f66bda2fecd9375af442b6e5f65db7a587ca02091e8f17` | F0_grep.txt, línea 6 |
| Contornos | `6599d9504ee9d2182e5008e3f764f03b463d41506c8e001068979edc2af043d8` | F0_grep.txt, línea 5 |
| Identidad | `62c4a75a408d51aa9ef7c1186c52efd104eb85b12a635ee9157b9a589d28fcef` | F0_grep.txt, líneas 7–8 |
| Firma original | v1, v2 y v3 válidas. Certificado `1935b44070faa3a59386ebe3c83aeedf5b834d4b0bd4bed0c256439adc08faf2` | Firma.txt |
| Código | 7 DEX con 20.224 clases. 22 en `com/hfrc/ottnavigator/lab/`, incluidas las generadas y anidadas | F0_grep.txt, líneas 9–22 y 312 |
| Fuente | Rama local `lab/cristal-923-flujo`, revisión `afcc79542974d6ac414bcf86fa8ec3ad0a244f3f`. Contiene LabBoot, AudioSync, AvSyncGuard y CrystalTv.kt | Fuentes.txt, líneas 1–18 |
| Firma para 924 | El empaquetador histórico usa la clave de depuración de Android. La búsqueda por nombre de `krystal913.p12` dio cero coincidencias en las rutas accesibles del perfil de Windows | Fuentes.txt, empaquetar.py líneas 156 y 206. Comprobaciones.txt |

La búsqueda de ramas publicadas con «923» no devolvió coincidencias en la consulta realizada. La revisión de fuente se refiere al clon local. El empaquetador original parte de la 921 y ensambla clases seleccionadas. Una compilación genérica de Gradle por sí sola no acredita equivalencia con la APK analizada. Véanse `Fuentes.txt` y el script `scripts/flujo923/empaquetar.py` en la revisión indicada.

## Tres decisiones que cambian el alcance

**1. Mantener la validación de LAB.** La ruta firmada va de `Arranque.scan` a `LabBoot.signed` y `LabIdentity.valid`. En `LabIdentity.smali`, líneas 407–415, si la huella del binario en ejecución coincide con la 921, la condición salta a la salida de rechazo. La referencia guardada en `base_sha256` sí debe coincidir con la 921. La comparación del contenido, el certificado y las tres huellas se hace aparte. Véanse Rutas-DEX.txt, líneas 21–100, y Fuentes.txt, LabIdentity.java, líneas 52–56.

`LabStore` invoca `Lectura4.read` dos veces y este lector abre el JSON 4 y aplica la política mediante `TomaDna.apply`. Existen 13 referencias a la huella de LAB 3 y ocho a la de LAB 4. `Wire.profile` tiene las dos. El estado de cada sesión exige comprobar la selección y la validación en ejecución. La presencia de la ruta 3 no demuestra que la 4 esté bloqueada. Véanse F0_grep.txt, líneas 39–55 y 91–134.

**2. Preservar la integridad.** Las dos rutas de archivo miden 10 y 26 bytes. El cambio de una por otra contradice la exigencia de longitud fija. El cálculo independiente de 260 entradas reproduce `bc16df85…`. Sustituir en memoria únicamente el nombre de la APK dentro del JSON cambia la huella del JSON a `0f11e8a2…` y la del contenido a `8f9734ab…`. No es una prueba de rechazo en Android. Véase Integridad.json y ejecútese `revisar.py`. 

**Propuesta para F1.** Conservar ambos lectores, certificar qué perfil se aplica al arrancar y cambiar únicamente los consumidores que queden en la ruta antigua por error. Si se decide migrar el contrato, generar en una copia las referencias de LAB, contornos, identidad y código, y recalcular el contenido antes de firmar. La clave privada debe quedarse en el equipo de firma. No se usó una clave alternativa para 924.

**3. Probar la ruta real de la guía y del refresco.** La 923AP contiene dos referencias internas a `XtreamUrls.xmltvUrl`. Solo `XtreamClient.xmltv` llama al método principal `XmltvParser.parse`. Otras dos coincidencias de prefijo son `parseEpochSeconds`. No aparecen llamadas directas a `XtreamClient.xmltv()` ni a su método público de URL. En cambio, `IngestController` invoca `MetadataClient.fetch` y la guía corta. La prueba estática no permite atribuir a Streamcoach un fallo HTTP, falta de datos o cobertura. Véanse F0_grep.txt, líneas 159–188, y Contexto.txt, líneas 33–49.

## Hallazgos técnicos de F0

| Área | Evidencia verificable | Alcance |
|---|---|---|
| Sincronía en 923AP | F0_grep.txt, líneas 136–157. Cero llamadas a `AudioSync.sample`, cero construcciones de `Output`, dos ajustes manuales desde CrystalTv. `Flujo` llama a reset y unavailable. | El código existe. No se observó en esos DEX una llamada directa de la ruta automática. |
| Guía | Rutas-DEX.txt, XmltvParser.smali, 381–423. Contexto.txt, 33–49. El lector usa DOM, intenta impedir DOCTYPE y tiene valores predeterminados de 15.000 ms y 33.554.432 bytes. | Falta validar XMLTV real, la caché y la cobertura. El prototipo adjunto conserva el documento y la lista de programas en memoria. Véase el adaptador, líneas 42–102. |
| Mapeo | F0_grep.txt, 183–188. Aparece `epg_channel_id`. Sin coincidencias literales exactas para `url-tvg`, `x-tvg-url` ni `tvg-id`. | Las búsquedas de literales no descartan construcción dinámica o por expresión regular. |
| Navegación | F0_grep.txt, 191–226. Hay 15 referencias de LazyColumn, incluidas sus firmas LazyListState, sin las llamadas de restauración buscadas. Fuentes.txt, IngestController.kt, 221–237. | Cambio de categoría con vaciado de streams. No se ha medido el recorrido de 100 posiciones con la lista real. |
| Ajustes | F0_grep.txt, 237–310. Las siete claves señaladas aparecen una vez cada una en SettingsCatalog. Contexto.txt, 59–85, contiene los nombres reales de los controles ML y de nitidez. | Falta una prueba de efecto por control. La ausencia de llamadas directas desde el código de la app a MediaRecorder y MediaMuxer no certifica que sea imposible otra ruta de grabación. |
| Cadencia | F0_grep.txt, 227–231. Cero invocaciones directas a Surface.setFrameRate desde los paquetes de la app. Contexto.txt, 12–25 y 153. Cadencia.txt, MatchCadence.kt, 33–64. | CrystalTv invoca MatchCadence. La rutina consulta FPS y modos compatibles, solicita preferredDisplayModeId y restaura el anterior. Faltan la comprobación del interruptor y los intervalos de presentación en pantalla. |

## Medido en el Xiaomi con 923AV

El equipo MiTV-AFMU1, perfil 0, conservó la 921 con huella `66bcc14c…`. La versión instalada es 923AV, 90523, con huella `aaf2a8440b9852050943365ae3316ecd1ed464fb7d5608a42cf707c1ec24b66a`. La sonda temporal se retiró. Véase 923AV/Dispositivo.txt. Las pruebas usaron un clip local AVC 720p50 con audio AAC a 48 kHz decodificado a PCM. El sondeo del estado se hizo aproximadamente cada 300 ms durante unos 13 s por pasada. Se emplearon componentes reales del reproductor bajo instrumentación. No se ejecutó una sesión completa con la lista de canales.

| Ruta sin desfase inducido | Pares de reloj | Muestras de estado válidas | P95 absoluto | Primer cuadro | Descartes | Rebuffers posteriores |
|---|---:|---:|---:|---:|---:|---:|
| Directa | 640 | 43 | 8,970 ms | 749 ms | 0 | 0 |
| GL con contraste, repetición | 639 | 43 | 4,256 ms | 587 ms | 2 | 0 |

Fuentes de las filas en 923AV/Base-directa-y-primera-GL.json y 923AV/Base-GL-repeticion.json. El P95 se calcula sobre las muestras válidas. Los pares son el contador acumulado del adaptador. El primer intento GL no produjo primer cuadro ni pares. Se corrigió la superficie de la sonda y se repitió. En las dos mediciones válidas el campo de política final fue `lab4`. Estos relojes internos no miden la salida acústica de un altavoz con una cámara externa.

| Impulso PCM | Mediana inicial de deriva | Mediana final | P95 de la prueba completa |
|---|---:|---:|---:|
| Directa, +70 ms | −86,943 ms | −14,633 ms | 86,945 ms |
| Directa, −70 ms | +63,600 ms | +11,994 ms | 63,603 ms |
| GL, −70 ms | +69,742 ms | +16,911 ms | 69,743 ms |

Los estímulos se aplicaron entre 2 y 5 s, con la corrección suspendida durante esa ventana. Se compara la mediana entre 5 y 6,2 s con la obtenida desde 10,8 s. Hubo mejoría en las tres pasadas. En GL la última mediana supera la banda de 15 ms en 1,911 ms. La pasada directa de −70 ms registró un estado `policy_unavailable`. La prueba no acredita la cadencia solicitada de 100–200 ms ni el criterio de cero incidencias de política. Los JSON incluyen la serie, el estado y los contadores originales. Véanse 923AV/Directa-mas-70.json y 923AV/Ambas-menos-70.json.

**Cambio de canal y reserva en 923AV.** El último pedido tiene prioridad y el primer cuadro válido confirma el cambio. Se probó la lógica con 100 ráfagas y 7.791 aserciones, más 32 del adaptador simulado. El banco de carga verificó 34.962.697 bytes por ejecución en doce perfiles. Con reserva inicial de un segundo y pausa de unos 450 ms a 7,52 Mbps hubo cero faltantes en 400 lecturas TCP locales. Véanse 923AV/Zapping.md, Pruebas-JVM.txt, Carga.md, Reserva.txt y TCP.txt. Faltan mediciones de zapping en vivo, estabilidad prolongada, audio comprimido sin decodificar y Sky 4K.

## Estado por fase

| Fase | Estado | Evidencia | Pendiente para aceptar la 924 |
|---|---|---|---|
| F0 | Hecho | F0_grep.txt, Badging.txt, Firma.txt, Fuentes.txt, Contexto.txt | Acordar las correcciones de F1 y el procedimiento de firma. |
| F1 | Bloqueado | Integridad.json, Comprobaciones.txt y Rutas-DEX.txt | Resolver conflicto de huellas, verificar clave autorizada, lectores, arranque y pruebas de alteración. El inventario de 22 clases LAB es una métrica distinta de las 23 clases de prueba solicitadas. |
| F2 | Parcial en 923AV | 923AV/*.json | Falta implementar y probar en 924. Validar intervalos, política, corrección PCM y exclusión de passthrough. |
| F3 | Bloqueado por secuencia | F0_grep.txt, 159–189 | Lectura XMLTV, caché, UI y cobertura real de 12 h. |
| F4 | Bloqueado por secuencia | Fuentes.txt y F0_grep.txt, 191–226 | Posición, foco, filtro, páginas de 200 y medición con la lista real. |
| F5 | Bloqueado por secuencia | F0_grep.txt, 227–310 | Panel, persistencia y validación funcional de cada ajuste. |
| F6 | Bloqueado por secuencia | Solicitud, sección F6 | Probar errores, acciones, confirmación y reversión. |
| F7 | Opcional pendiente | Cadencia.txt y Contexto.txt | Confirmar el refresco efectivo y evaluar las funciones opcionales en orden. |
| F8 | Pendiente | 923AV/Dispositivo.txt y pruebas cortas | Faltan A/B de 4 h por versión, 30 min por canal, HEVC 4K, captura externa y métricas de reproducción, guía, temperatura y memoria. |
| F9 | Parcial | Informe de diagnóstico, evidencias y respaldos | Sin 924 firmada. El Excel que acompaña la tarea se conserva como entrada original sin cambio de estados. |

## Reproducción de F0 y retorno

Los comandos de PowerShell están en `Reproducir.md`. Los resultados de Android posteriores a F0 requieren una nueva prueba. La carpeta `Descargas\Cristal-923-Respaldo` del PC contiene la 923AP de entrada y la 923AV probada, verificadas por SHA-256 en Respaldo.txt. No se instaló una 924 y no hay que revertir nada para dejar la reproducción actual como está. Si después se ensaya una compilación aparte, conservar ambos paquetes originales y volver a abrir el instalado. Si se actualiza el mismo paquete y la versión nueva impide el retorno, detener el procedimiento. No desinstalar ni borrar datos para forzar el cambio.

