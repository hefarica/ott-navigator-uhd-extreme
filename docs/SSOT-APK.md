# SSOT de la APK · OTT Navigator UHD Extreme

**13 de diciembre de 2026 · Rama `ui/cristal-rea` · Piloto en Xiaomi · REA-0 abierto · Homologación 0/3**

Esta ficha identifica el ejecutable instalado, su código y la evidencia disponible para tomar decisiones. La [especificación de presentación UHD](../SPEC-INAPP-4K.md) y el [ADR de sucesión](adr/ADR-0001-SUCCESSION.md) conservan la autoridad normativa. El [estado de las puertas históricas](STATE.md) y la [referencia visual](VISUAL-SSOT.md) conservan su alcance original.

## Identidad reproducible

| Dato | Valor |
|---|---|
| Producto y ámbito | `com.hfrc.ottnavigator.uhdextreme` · variante `baseDebug` · laboratorio local |
| Rama de producto incorporada | `fix/playback` en `bd3bfa2ad7eeb401c662cfe946d632aa9a704f66` |
| Código instalado | `61ccc127ba29a813f4521780bc7059e77d94ccd5` |
| Árbol Git de `app` | `37a6fd8afac577a43b004262786053b971b78b24` |
| Árbol Git de `module/shaders` | `3152f389b684186fbee8373d160a2cd76d0adb71` |
| SHA-256 del archivo instalado | `C696140F63B3C116DAF94F43954DAFDA42ADE7119DCF1002696AD8FE180DA0BE` |
| Plataforma observada | Xiaomi MiTV-AFMU1, Android 14, salida conectada a TV UHD |
| Referencia de interacción | OTT Navigator 1.7.6.1, compilación 26111201 observada en el mismo equipo |
| Pruebas Android locales | 14 tareas de prueba y ensamblado de `baseDebug`. 1.081 casos registrados, 1.055 aprobados, 26 omitidos por `MechanicsGoldenTest` y cero fallos |
| Evidencia cuantitativa | [Registro del canal 4441](evidence/sky-4441-2026-12-13.json) · [Cómo reproducir las pruebas](SOP-APK.md) |

Una nueva compilación debe recibir su propia huella. La firma de prueba, el APK, los datos del proveedor y las claves del usuario permanecen fuera del repositorio. Una revisión posterior exclusivamente documental puede apuntar al mismo árbol ejecutable.

**Ventana de 10 min 53 s en el 4441.** Se registraron 32.644 cuadros de vídeo y 30 pérdidas del decodificador, 28 de ellas durante el primer minuto. Las 563 muestras de progreso mostraron avance de audio y vídeo. Se observó una reserva final de 23,216 s y la pantalla permanecía activa más de 600 s después de la última pulsación. La medición a intervalos no descarta microcortes entre muestras.

## Mapa de responsabilidades

Los enlaces de código parten de [la aplicación](../app/src/main/kotlin/com/hfrc/ottnavigator/uhdextreme) y del [módulo de efectos](../module/shaders/src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/module/shaders).

| Tramo | Implementación | Qué observamos y dónde termina la evidencia |
|---|---|---|
| Inicio y directo | `ui/CrystalTv.kt`, `ui/CrystalCatalog.kt`, `ui/OriginalHome.kt` | Foco visible, reloj, paneles translúcidos, grupos, lista, guía, retorno al vídeo y selección numérica probados en el Xiaomi. Se integraron icono y banner originales. |
| Directorio | `ingest/CatalogSnapshot.kt`, `ingest/IngestController.kt`, `ingest/IngestSettingsStore.kt` | Copia cifrada, primera página de 96 entradas e índice completo fuera del hilo de interfaz. En una apertura se midieron 0,87 s y 5,09 s respectivamente para un total de 26.568 entradas. La URL de reproducción la genera el cliente actual. |
| Guía, imágenes y biblioteca | `ui/CrystalTv.kt` | Consulta EPG tras 420 ms de foco, hasta 75 guías en memoria, favoritos e historial. Dos descargas de logotipos simultáneas como máximo y caché en memoria. El archivo depende del proveedor. Quedan pendientes cobertura total de EPG, VOD y previsualización en movimiento. |
| Conexión y reserva | `playback/net/ResilientDataSource.kt`, `DualEwmaBandwidthMeter.kt`, `playback/LiveLoadControl.kt`, `LiveReserve.kt` | Una emisión a la vez. Arranque, llenado, crucero y recuperación en MPEG-TS en directo. El resto conserva el plan de carga base. Una señal de bitrate único limita la adaptación disponible. |
| Avance | `playback/LiveProgress.kt`, `PlaybackController.kt` | El control comprueba avance de posición y cuadros cuando corresponde. Tras 8 s sin progreso permite dos reaperturas, con recuperación del presupuesto tras 60 s sanos. Los errores de apertura se tratan por separado. |
| Transporte y audio | [LiveTsReaders.kt](../app/src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/playback/LiveTsReaders.kt), [ChannelAudioSync.kt](../app/src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/playback/ChannelAudioSync.kt) | Busca secuencias ADTS coherentes en pistas declaradas Dolby y mantiene el reloj AAC. Ajuste manual PCM de −12 a +12 s por canal. La fase respecto a los labios requiere contraste audiovisual. |
| Superficie y cadencia | `ui/MatchCadence.kt`, `ui/CrystalTv.kt` | Prefiere un múltiplo compatible a igual resolución si hay cadencia fiable. El Xiaomi cambió de 59,94 a 50 Hz en una prueba de 720p50. La vista visible solicita mantener la pantalla activa al reproducir o llenar el búfer. |
| Imagen | `playback/PlaybackShaderController.kt`, `NativeLiveRouting.kt`, `EasuEffect.kt`, `LiveFrameBudget.kt` | Escalado direccional inspirado en EASU, reducción espacial de ruido y nitidez acotada. FIT, MOBILE y DETAIL indican carga de filtrado. En el 4441 se midió la ruta directa y no se atribuye ningún filtro GPU a esa muestra. |
| Laboratorio y asistencia | `ui/LabActivity.kt`, `playback/LabPolicy.kt`, `LabStore.kt`, `PlaybackCoach.kt` | Importación, validación, persistencia y selección local. El asistente opcional y Telegram tienen controles limitados. No se probaron servicios externos con credenciales reales. |

## Contrato del LAB

El importador recibe JSON UTF-8 de 32 bytes a 4 MiB. Requiere `_meta.version` y doce reglas con su identificador coincidente, desde `P0` hasta `P5.5` en incrementos de 0,5. Comprueba el árbol, limita la profundidad y guarda el documento en dos espacios alternos cifrados. Un valor preservado puede servir para investigación futura sin tener un consumidor activo.

| Entrada | Uso |
|---|---|
| `buffer_policy.effective.target_s`, `policy.cap_s` | Objetivo limitado por la regla y por la memoria del equipo. Ambos valores deben estar entre 3 y 180 s. |
| `buffer_policy.policy.startup_ms` y `resume_ms` | Arranque entre 300 y 8.000 ms y reanudación entre 500 y 12.000 ms, con límites adicionales por reserva. |
| `output_scale.real_source_px` y `canvas_px` | Validación de la geometría declarada. El formato decodificado determina la selección automática. El lienzo pedido queda registrado. |
| `image_engine.dnr_calibration.params[0]` | Reconoce `luma_spatial` o `nlmeans=s` como valor de intensidad para el filtro espacial disponible, limitado a 0,18. |
| Otros campos | Se recorren como metadatos. No se evalúan scripts, instrucciones de shell o URLs incrustadas. |

El original OMEGA 9.4.2 importado en un ensayo tenía 2.196.393 bytes y 46.685 valores escalares. El arranque del ejecutable final registró **12 perfiles y 307 valores**. Se incluyen plantillas compactas de APE 9.3, Fusión 9.4 y OMEGA 9.4.2. En automático se seleccionan P5 hasta 480 líneas, P4 hasta 720, P3 hasta 1080, P1 hasta 2160 y P0 por encima. P2 y las medias etapas quedan disponibles por selección explícita. Los objetivos observados de P5, P4, P3 y P1 son 17, 30, 27 y 24 segundos.

## Decisión de aceptación

- **Validado en el piloto.** Instalación sobre la copia existente, retorno al directo, caché, lectura del LAB y recuperación AAC en el 4441. El [registro](evidence/sky-4441-2026-12-13.json) separa los tiempos de apertura, los cuadros descartados y la actividad de audio.
- **Abierto.** Sincronía labial, reanudación ante una caída controlada de red, arranque del 4441 por debajo de diez segundos, 20 cambios completos, estabilidad de 7.200 s, paridad integral de la UI y certificación visual de detalle, grano, movimiento y HDR.
- **Deuda de arquitectura.** `PlaybackController` todavía puede seleccionar la ruta directa según el modelo MiTV-AFMU1 antes de pasar por la política común. Para cumplir I-13 se debe concentrar esa decisión en `UhdPresentationPolicy`. Para I-14 e I-15 se requieren recibos con `presented_size` y `presentation_path` y umbrales derivados de la presentación real. Este registro de diagnóstico no es un recibo de homologación.
- **Sin medición en hardware.** Fire TV con sistema Android compatible y onn. 4K requieren una campaña independiente por modelo y firmware. La prueba de este Xiaomi no certifica toda una familia comercial.

Cada cambio de comportamiento debe actualizar la fila correspondiente, identificar el commit ejecutable, repetir las pruebas aplicables y dejar evidencia sin secretos. Para la justificación y las prioridades consulta el [White Paper](WHITE-PAPER-UHD.md).
