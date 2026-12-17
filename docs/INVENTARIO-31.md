# Cristal 31 · Inventario de producto y prioridades

**Corte del 13 de diciembre de 2026 · Xiaomi MiTV-AFMU1 · Android 14 · baseDebug · armeabi-v7a**

**Decisión recomendada.** Conservar la 31 como punto de retorno. Antes de añadir trabajo gráfico al directo, resolver las pérdidas de cuadros con una prueba repetible y separar el tiempo de autenticación del tiempo de carga local. La portada de eventos se puede evaluar como opción reversible con imágenes fijas.

| Qué se comprobó | Qué permite concluir |
|---|---|
| La 31 recuperó Ziggo Sport 1 HD. El primer cuadro llegó a los 5,913 s. La autenticación tardó 2,620 s y la lectura de 26.568 canales terminó a los 4,032 s desde el inicio de la conexión. El índice tomó otros 1,198 s. | Se pudo abrir la lista y reproducir una emisión. Son medidas de una apertura. La causa de la indisponibilidad previa sigue abierta. |
| El vídeo entró a 1280 × 720, la superficie medía 3840 × 2160 y avanzaron vídeo y audio PCM. A los 43,504 s de posición se acumulaban 537 descartes del decodificador. La reserva siguiente fue de 23,938 s. | Hay margen de búfer y un problema de fluidez que investigar. Una superficie UHD por sí sola deja sin acreditar el detalle reconstruido. Falta medir el sincronismo labial. |
| En un ensayo anterior con la misma APK y otra emisión, la siguiente lectura se preparó en 1,610 s. El primer cuadro nuevo llegó 3,295 s después del cierre de lectura. | Hubo recuperación. El decodificador consumía la reserva anterior durante parte del intervalo. Falta medir el hueco visible entre dos cuadros y el solapamiento tras un cambio de reloj. |

Fuentes del corte en [evidencia de la 31](evidence/live-edge-31-2026-12-13.json), [SSOT](SSOT-APK.md) y [procedimiento de retorno](SOP-APK.md). La [medición de Sky Sports 4K en la 29](evidence/sky-4441-2026-12-13.json) es un antecedente de la corrección de audio. Cada medición conserva su versión y su canal.

## Qué versión contiene cada avance

| Referencia | Alcance y uso |
|---|---|
| [Base de producto · bd3bfa2](https://github.com/hefarica/ott-navigator-uhd-extreme/tree/bd3bfa2ad7eeb401c662cfe946d632aa9a704f66) | Corte de `fix/playback` utilizado para distinguir lo heredado de lo añadido. |
| [Retorno 31 · 85e7b04](https://github.com/hefarica/ott-navigator-uhd-extreme/tree/xiaomi-retorno-31-20261213) | Código etiquetado. La referencia binaria es `OTT-UHD-Cristal-31-Retorno-Xiaomi.apk`, 13.602.997 bytes. SHA-256 `E8BA1AA8B986FE7D8BCAC88D8255546DA7599F25E82FBB9463D80D4E94AAC949`. |
| [Continuidad 33 · ee0306a](https://github.com/hefarica/ott-navigator-uhd-extreme/tree/ee0306a0acb08b821c90836939c8207033e1889e) | Ensayo posterior de Lua para red, predicción de caída y lectura anticipada serial. La 32 fue una prueba del módulo. |
| [Guía 36 · 83fd240](https://github.com/hefarica/ott-navigator-uhd-extreme/tree/83fd240ef5b1d4327284099be9b2c5f142b87928) | Ensayo posterior de guía persistente, consulta por lotes, actualización de cambios, programación cada dos horas y caché de imágenes. La entrega de cambios por el proveedor requiere soporte y evidencia en vivo. |
| Continuidad posterior a la 31 | En TNT Sports Ultimate 4K se agotaron tres reintentos tras un corte y se perdió la reserva aún útil en una precarga fallida. La rama `fix/retorno-directo-31` incorpora recuperación persistente para fallos transitorios. |
| Portada temática | Evolución opcional descrita en el apartado 4, desarrollada por separado en `feat/inicio-tematico-31`. Las mejoras posteriores a la etiqueta quedan fuera de la evaluación binaria de la 31. |

**Límite de reproducibilidad.** En la validación registrada hubo 1.067 pruebas aprobadas, 26 omitidas y cero fallos. Las primeras 14 tareas excluyeron `:core:uhd:test`. La ejecución adicional de esa tarea el mismo día verificó las 20 pruebas de geometría y presentación, todas aprobadas. Al reconstruir cambiaron cinco clases de interfaz en `classes4.dex`. Las otras 433 entradas comparadas coincidieron, excluidas las firmas. Para restaurar el televisor se comprueba la huella del original. La comparación de código describe la etiqueta y la observación de campo describe el binario.

## 1. Qué ya funciona o tiene implementación en la 31

La filosofía del producto combina reproducción local, una conexión por emisión cuando así lo limita el proveedor, calidad ajustada a las capacidades medidas y verificación de lo que llega al televisor. La [especificación de imagen](../SPEC-INAPP-4K.md) separa reconstrucción, filtros y cambio de contenedor. A continuación, **medido** identifica una observación del piloto, **código** identifica lógica inspeccionada y **parcial** indica que falta una parte del recorrido o su prueba.

Las rutas cortas parten de [la aplicación](https://github.com/hefarica/ott-navigator-uhd-extreme/tree/85e7b04299c8f61d496e3edd59a48af9059bd537/app/src/main/kotlin/com/hfrc/ottnavigator/uhdextreme), [el núcleo UHD](https://github.com/hefarica/ott-navigator-uhd-extreme/tree/85e7b04299c8f61d496e3edd59a48af9059bd537/core/uhd) o [los shaders](https://github.com/hefarica/ott-navigator-uhd-extreme/tree/85e7b04299c8f61d496e3edd59a48af9059bd537/module/shaders). El [índice de Gradle](../settings.gradle.kts) incluye 16 módulos. La inclusión de un módulo no garantiza que su motor actúe en esta variante.

| Función | Cobertura de la 31 | Dónde verificar |
|---|---|---|
| Capacidad del equipo | **Código.** Perfil local, límites de memoria, capacidades multimedia, pruebas de textura y de búfer gráfico, estado térmico y restricciones por dispositivo. | `AppGraph.kt`, `uhd/capability/UhdCapabilityProbe.kt`, `:core:compat` |
| Cuenta y canales | **Medido.** El cliente Xtream inicia sesión, recupera la cuenta guardada, muestra una primera página de 96 canales y decodifica el catálogo cifrado fuera del hilo de interfaz. | `ingest/IngestController.kt`, `IngestSettingsStore.kt`, `CatalogSnapshot.kt` |
| Mando y navegación | **Código y piloto.** Inicio, barra lateral, búsqueda, grupos, selección numérica, guía, radio, favoritos, historial, panel del reproductor y regreso al vídeo. El Centro deportivo reúne canales por categorías y nombres. | `ui/OriginalHome.kt`, `CrystalTv.kt`, `CrystalCatalog.kt` |
| Guía y archivo | **Parcial.** Consulta de guía corta tras 420 ms de foco y hasta 75 guías en memoria. El acceso a emisiones anteriores depende del archivo del proveedor. Los logos se solicitan con concurrencia limitada y prioridad para el vídeo. | `ui/CrystalTv.kt`, `ingest/IngestController.kt`, `:core:net` |
| Motor y red | **Medido en MPEG-TS.** Media3 1.8.1, limitador de conexión, reintentos, estimador de caudal y control de reserva. Hay soporte HLS en el código. La adaptación de bitrate depende de las variantes realmente disponibles. | `playback/PlaybackController.kt`, `playback/net/`, `LiveLoadControl.kt`, `LiveReserve.kt` |
| Continuidad | **Medido en un corte.** Se compara el avance de posición y cuadros, se releva la lectura y se descartan muestras ya entregadas cuando los relojes son comparables. | `LiveProgress.kt`, `LiveBody.kt`, `LiveEdge.kt`, `net/LiveHandoff.kt` |
| Audio | **Parcial.** Identificación de AAC con tramas ADTS en transportes mal señalizados y ajuste manual por canal de −12 a +12 s con PCM de 16 bits. | `LiveTsReaders.kt`, `ChannelAudioSync.kt` |
| Laboratorio y asistencia | **Código.** Doce perfiles JSON, validación y persistencia cifrada. El asesor estima riesgo aproximadamente cada segundo y conserva el resumen cada 60 muestras. El LLM opcional solo admite automático, estabilidad y detalle. Telegram tiene permisos separados. | `ui/LabActivity.kt`, `playback/LabPolicy.kt`, `LabStore.kt`, `PlaybackCoach.kt` |

### Los 15 requisitos de imagen

| ID | Estado al corte | Evidencia o trabajo restante |
|---|---|---|
| I-01 | Parcial | El plan calcula una salida UHD desde distintas bandas. Falta demostrar la entrega por perfil, en especial P5 y P5.5. |
| I-02 | Parcial | Hay rutas de escalado. Una ruta directa necesita una causa y evidencia de la presentación alcanzada. |
| I-03 | Parcial | `UhdHdrRoute.kt` contempla PQ y BT.2020. Hay que comprobar en panel tanto el color como la escala de fuentes HDR de menor resolución. |
| I-04 | Código | `UhdGeometryResolver.kt` limita a 2× por eje y calcula las etapas necesarias. Para 854 × 480 a pantalla completa, el plan da 960 × 540 → 1920 × 1080 → 3840 × 2160. |
| I-05 | Parcial | Se calcula la región activa sin barras. Faltan mediciones de nitidez y contornos limitadas a esa zona. |
| I-06 | Código | El resolver corrige la relación de aspecto de píxel y pantalla, centra la imagen y controla el error de proporción. Confirmar en material anamórfico real. |
| I-07 | Parcial | `UhdEffectChain.kt` ordena etapas. En `UhdShaderPlanner.kt`, la reducción de ruido, la eliminación de artefactos de bloque y el desentrelazado están declarados como pasos sin transformación. El directo SDR usa otra ruta ligera con reducción espacial según el presupuesto. |
| I-08 | Sin acreditar | Hay descartes medidos. Se debe aislar el coste del filtro, el decodificador y la presentación antes de atribuirles la causa. |
| I-09 | Sin acreditar | Falta enlazar búfer reconstruido, marca de tiempo y cuadro presentado. La resolución de la superficie es solo un dato auxiliar. |
| I-10 | Código | El sondeo y el formato de recibo distinguen datos desconocidos o no disponibles. Los informes deben mantener esa distinción al agregarlos. |
| I-11 | Parcial | Existen perfiles y esquema de recibo. Falta asociar en cada sesión modelo, versión, parámetros aplicados y resultado. |
| I-12 | Parcial | `UhdFallbackController.kt` reduce etapas opcionales. `PlaybackShaderController.applyUhd` llama al resolver con el lienzo predeterminado, sin pasar las dimensiones limitadas de la decisión. Comprobar coherencia entre plan, coste y presentación. |
| I-13 | Parcial | `UhdPresentationPolicy` existe. `PlaybackController.kt` también anticipa la vía directa para MiTV-AFMU1 por nombre, formato y pérdidas. Concentrar la selección en una sola política. |
| I-14 | Parcial | `UhdReceipt.kt` identifica como ausentes `presented_size` y `presentation_path` cuando faltan. Queda conectar el recibo completo al directo. |
| I-15 | Parcial | El recibo calcula 2 m para 1080 y 2,5 m para 2160 según lo presentado. Falta evaluar en esas condiciones y registrar el veredicto por banda. |

**Dos aclaraciones para mantener la especificación coherente.** En §3 el ejemplo 480p propone un salto 2,25× que excede I-04. El plan de tres etapas de la tabla respeta el máximo. En §2bis, el túnel HDR excluye el procesamiento GL de esos mismos cuadros. Para cerrar I-03 hay que identificar qué componente escala, qué conserva el color y qué evidencia demuestra ambos efectos.

## 2. Qué estaba previsto o disponible y sigue pendiente

La [referencia visual](VISUAL-SSOT.md) y el [estado histórico de las pruebas](STATE.md) describen metas de fechas y equipos distintos. Para hablar de regresión se necesita una acción reproducible que funcionase en la base y falle en la candidata bajo las mismas condiciones.

### Rutas desplazadas o desconectadas

| Hallazgo de navegación o ejecución | Consecuencia y comprobación necesaria |
|---|---|
| `UhdApp` ya abría `OriginalHome` en la base. En la 31, `OriginalHome` delega en `CrystalTv` Inicio, Directo, Guía, Reproductor, Radio y Biblioteca en horizontal desde 600 dp de ancho. | Parte de los paneles anteriores sigue en el código y queda fuera del recorrido normal del televisor. Probar foco, Atrás, menú, reconexión y retorno al canal en ambas rutas. |
| La biblioteca de Cristal usa `Source.SAVED` y el Centro deportivo usa `Source.SPORTS`. | La primera reúne favoritos e historial. El segundo busca categorías y nombres deportivos. Quedan pendientes un catálogo completo de películas y series y una agenda de encuentros vinculada a emisiones verificadas. |
| La base enviaba el plan de efectos a Media3. En directo SDR la 31 elige una vía más ligera, con reconstrucción direccional o solo ajuste geométrico. Los formatos y condiciones de salida pueden activar vía directa. | Comparar el plan solicitado con los pases realmente activos. Un distintivo «4K» en el nombre del canal solo orienta la selección inicial. |
| Desde la base, seis filas de Ajustes carecen de destino en `OriginalHome.kt`. Son Pantalla principal, Estilo visual, Ajustes de listas, Grabaciones, Acceso y control parental y Premium. | Cada acción requiere una pantalla funcional o una indicación visible de indisponibilidad. Un icono de candado por sí solo deja sin acreditar control parental o autorización. |
| `ReproductorCatalog.kt` marca 32 de 47 filas como `UNKNOWN`. `ControlsCatalog.kt` es de consulta. | Las otras 15 incluyen navegación y datos. Probar cada opción editable, su persistencia y su efecto. Comprobar en particular `show_quality` y `auto_frame_rate` frente al HUD y a `MatchCadence`. |
| `CrystalState` guarda favoritos e historial por `streamId` sin separar cuentas. `play` llama a `tv.played` antes de recibir el primer cuadro. | Un intento fallido puede contar como visto. Dos cuentas con el mismo identificador pueden mezclar historial. Separar por cuenta y canal, y confirmar la visita con vídeo presentado o audio iniciado en radio. |

### Funciones pendientes de completar o acreditar

| Necesidad | Qué queda por cerrar |
|---|---|
| Arranque independiente de la guía | En la 31 la autenticación precede a la lectura del catálogo. Ensayar caché de la cuenta correcta en modo de consulta, caducidad, cambio de cuenta y rechazo de credenciales. Autorizar siempre la emisión antes de reproducir. |
| Programación y logos persistentes | Reintegrar selectivamente lo probado en la 36. Verificar renovación cada dos horas, conservación de la última copia válida, actualización de filas cambiadas, carga por lotes y consumo durante el directo. Distinguir actualización solicitada de notificación enviada por el servidor. |
| Recuperación sin repetir contenido | Medir marcas de tiempo del emisor y huecos visibles en TS y HLS durante pérdida, retorno, cambio de reloj y pausa. Registrar como indeterminado cualquier solapamiento que no pueda medirse. |
| Asistencia y automatización | La estimación local de riesgo guarda estadísticas. Falta demostrar una mejora aprendida y sostenida, integrar alertas por correo si se requieren y probar con autorización el servicio externo y los comandos de Telegram. |
| Motores opcionales | La variante base excluye las dependencias exclusivas de `full` para mpv y Conviva. Los contratos de VVC, Lua y baja latencia requieren prueba de ejecución en el reproductor antes de ofrecer cada función. El ensayo de Lua de la 33 se evalúa aparte. |
| Deportes y nitidez | Una salida compatible a 120 Hz no restituye las posiciones del balón que falten en la fuente. Quedan sin demostrar la reproducción a 120 fps, la reconstrucción neuronal en directo y la mejora sistemática de rostros, césped y logos sin halos. |
| Imagen y exportación | `UhdRemuxWindow.kt` y `UhdExportTranscode.kt` planifican. Falta comprobar un archivo generado y reproducible, el límite de bytes durante la escritura y la capacidad real del codificador antes de anunciar exportación UHD. El remux cambia el contenedor y conserva el vídeo. |
| Validación por equipo | REA-0 continúa abierto. La homologación se mantiene en **0/3**. Separar Xiaomi, Fire TV Android y onn. 4K por modelo y firmware. Probar además la interfaz en distintas resoluciones y la sincronía con salidas de audio diferentes. |

## 3. Qué incorporó la 31 frente a la base de producto

La [comparación completa](https://github.com/hefarica/ott-navigator-uhd-extreme/compare/bd3bfa2ad7eeb401c662cfe946d632aa9a704f66...85e7b04299c8f61d496e3edd59a48af9059bd537) comprende **20 commits, 67 archivos nuevos, 18 modificados y ninguno eliminado**. Las cifras son acumuladas desde la base. El último [commit de retorno](https://github.com/hefarica/ott-navigator-uhd-extreme/commit/85e7b04299c8f61d496e3edd59a48af9059bd537) tocó 14 archivos. La base ya incluía Media3, Xtream, gestión de cuenta, guía corta, archivo, estimación de ancho de banda, integración de shaders y planificación UHD.

| Frente | Nuevos | Modificados | Qué cambió en el periodo |
|---|---:|---:|---|
| Interfaz | 6 | 3 | `CrystalTv`, índice `CrystalCatalog`, foco, estilo, laboratorio y `MatchCadence`. Solicita un modo de refresco compatible a igual resolución. Conservar un múltiplo adecuado evita cambios innecesarios. No genera cuadros adicionales. |
| Catálogo y cuenta | 1 | 3 | `CatalogSnapshot` añade primera página y directorio cifrado con caducidad y renovación. El cliente actual sigue construyendo la URL de la emisión. |
| Reproducción y transporte | 15 | 6 | Se descartan órdenes antiguas al cambiar de canal, se conserva el grafo de vídeo cuando es viable y se gestionan arranque, llenado, crucero y recuperación. Se incorporan lectura TS, reparación de AAC, ajuste PCM, preparación serial, control del reloj, LAB y asesor. Incluye las variantes de diagnóstico y distribución de `LiveCutProbe`. |
| Procesamiento de imagen | 3 | 0 | `EasuEffect`, `UhdRealtime` y `LiveFrameBudget`. El control baja el coste tras dos muestras por encima del 80 % del tiempo de cuadro, limita por calor y exige estabilidad para recuperar calidad. La promoción por tiempo de GPU exige 120 muestras favorables. |
| Integración y recursos | 9 | 3 | Reglas de archivos, aplicación, manifiesto, icono, fondo, banner y tres plantillas JSON. El LAB valida doce perfiles por documento. El consumo efectivo de campos se detalla en el [contrato del LAB](SSOT-APK.md#contrato-del-lab). |
| Pruebas | 13 | 1 | Casos de foco, navegación, catálogo, arranque, audio, continuidad, asesor y efectos. |
| Documentación y evidencia | 20 | 2 | Procedimientos, análisis del piloto, auditoría de interfaz, coordinación y registros históricos. |
| **Total** | **67** | **18** | **85 archivos** |

### Cómo interpretar los perfiles

El perfil de operación del LAB y la banda para calcular la geometría tienen reglas diferentes. Si se registra solo «P3» se pierde el contexto de la decisión.

| Altura de entrada | `LabPolicy.select` en automático | `UhdGeometryResolver.bandFor` |
|---:|---|---|
| 480 | P5 | P5 |
| 576 | P4 | P4 |
| 720 | P4 | P3 |
| 1080 | P3 | P2 |
| 1440 | P1 | P1 |
| 2160 | P1 | P0 |

Registrar ambos identificadores, la selección manual si existe y las dimensiones efectivas por sesión. La resolución solicitada en JSON tampoco determina por sí sola la imagen que recibe el televisor.

## 4. Qué vale la pena incorporar

Las siguientes son propuestas a evaluar frente al comportamiento de la 31. La prioridad 0 protege la reproducción y los datos, la 1 mejora el descubrimiento y la 2 amplía la comparación entre equipos.

| Prioridad | Propuesta | Prueba para decidir si se incorpora |
|---|---|---|
| 0 | **Conservar la última APK validada.** Guardar cada candidata en un directorio independiente y asociar firma, variante, hash, commit y evidencia. | Simular una APK corrupta, otra firma y una prueba fallida. En los tres casos la copia correcta de Descargas debe conservar su huella. Promover otra versión solo tras verificar el avance de imagen y audio en una sesión real y conservar la anterior por su huella. |
| 0 | **Medir la fluidez durante toda la emisión.** Usar ventanas móviles de descartes y tiempo entre cuadros. La salida directa de emergencia para deportes de la 31 está condicionada a 1080p, al menos 47 fps y una ventana de arranque de 1 a 8 s en el Xiaomi. | Repetir el mismo fragmento de 720p50 y 1080p50 con salida directa y filtrada. Registrar distribución de tiempos, descartes, temperatura y consumo. Reducir coste sin reabrir la emisión antes de cambiar de ruta. |
| 0 | **Aislar el tráfico de metadatos.** Dar preferencia al vídeo durante apertura o recuperación y limitar reintentos de guía entre cambios de foco. | Simular demora, HTTP 503, respuesta vacía y XML incompleto. Comprobar que se conserva la última copia válida y que sigue habiendo una sola emisión con audio y vídeo en avance. |
| 1 | **Portada temática reversible.** Ofrecer Fútbol ahora y permitir extender el mismo patrón a otros deportes, cine o noticias con datos suficientes. Mantener el inicio clásico como opción predeterminada. | Navegar con mando, abrir un evento, elegir canal, reproducir y volver al mismo foco. Verificar que una portada sin datos permite entrar al directo y que mostrar el menú no reinicia la reproducción. |
| 1 | **Preferir la mejor señal disponible para cada evento.** Separar resolución anunciada, resolución observada y fecha de la última medición. | Probar dos emisiones simultáneas del mismo evento, una etiqueta «4K» incorrecta, un canal sin medición y un dato caducado. Mostrar la incertidumbre y permitir elegir manualmente. |
| 2 | **Comparador por equipo y versión.** Mantener una colección de clips autorizados con movimiento rápido, rostros, césped, texto y gradientes. | Repetir la misma prueba con versión, modo de salida y temperatura registrados. Comparar resultados por banda y modelo sin generalizar desde el Xiaomi. |

### Portada de eventos sin bordes

La opción puede aprovechar el Centro deportivo y el reproductor existente. Fútbol sería la primera temática. Las demás se habilitarían según la programación disponible. La [referencia de interfaz](VISUAL-SSOT.md) conserva el diseño clásico. Para evaluar la variante se propone este recorrido.

1. **Descubrir.** Una imagen destacada estática y autorizada, con degradado para el texto, acompaña los encuentros vigentes. Filas sin borde muestran el canal, horario y calidad disponible. El foco cambia mediante luz, contraste y tamaño, con una señal adicional al color.
2. **Confirmar el evento.** Usar horario vigente en la zona correcta, vínculo de guía con canal y nombres de los participantes. Agrupar por identificador de evento si existe. Si solo consta una categoría deportiva, ofrecer «Canales deportivos». Evitar inventar partidos, marcadores o derechos de emisión.
3. **Elegir la señal.** Priorizar la preferencia de resolución y las mediciones recientes de la misma cuenta, con alternativas visibles. Evitar abrir transmisiones para generar miniaturas. Confirmar el formato al comenzar a reproducir.
4. **Proteger el directo.** Cargar únicamente imágenes visibles de tamaño acotado, cancelar descargas al perder foco y pausar las opcionales si cae la reserva. Sin imágenes, usar texto y fondo local. Con la guía vencida, retirar la indicación «En vivo» hasta comprobarla.
5. **Medir el coste.** Comparar inicio clásico y temático con idéntica lista. Registrar tiempo al primer foco, latencia de mando, memoria máxima, tráfico de imágenes, tiempo al primer cuadro, descartes y vaciados de búfer. Acordar los límites antes de activar la variante por defecto.

## Criterio de cierre

Aplicar [SPEC-INAPP-4K §§6bis y 9](../SPEC-INAPP-4K.md) a la banda y presentación reales. Medir región activa, desviación de aspecto ≤0,5 %, sobreimpulso de luminancia y color ≤2 %, error RMS de contorno ≤0,5 píxeles, grano y parpadeo añadidos, descartes y congelamientos. Sin medición se registra `N/D`. Para homologar, acreditar 7.200 s continuos y ≥20 cambios. Si también se cubre la prueba histórica G5, ejecutar 30 cambios y registrar ambos criterios por separado. El [ADR de integración](adr/ADR-0001-SUCCESSION.md) permite avanzar con mejoras verificadas mientras se completa la homologación.
