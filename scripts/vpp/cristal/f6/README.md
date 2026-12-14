# Cristal 9.5.6 · Ajuste de pantalla en laboratorio

Estado del 14 de diciembre de 2026. La prueba de instrumentación F1 terminó y se restituyó la APK `a6d71b18`. F2 a F5 siguen pendientes. El módulo F6 se compila fuera de la aplicación. No está activo en el Xiaomi. El compilador de F1 rechaza activarlo y sigue comprobando el contenido de la APK por separado.

## Evidencia y alcance

El [recibo de F1](../../../../docs/vpp/cristal-f1-recibo.json) contiene una señal AVC 1280 × 720 y modo 45 a 50 Hz. Hubo 76 intervalos de más de 30 ms sobre 1.352. Al simular las 26 observaciones de F1 el selector mantiene cuatro coincidencias, espera en 22 y no solicita cambios. La repetición solo usa las decisiones de la sonda y el modo registrado. Dieciséis lecturas no tenían una tasa de origen válida. Las otras seis esperas preceden a una segunda lectura estable. La simulación no reproduce el canal, el coste gráfico ni la negociación HDMI.

La [configuración comprobada](../Configuracion-Cristal-9.5.6.json) reúne las 39 preferencias, las 47 entradas del reproductor, la proyección de los 36 perfiles de los LAB, las fuentes técnicas y los 60 criterios del balance. El inventario `parity` separa 14 controles de frecuencia y 8 relacionados con códecs y sonido. La referencia OTT del Xiaomi es 1.7.3.3. Para 1.7.6.1 se contrastaron [claves](../../../../docs/KEYS_1761.tsv), [etiquetas](../../../../docs/LABELS_ES_EN.tsv), [guía del fabricante](https://faq.ott-nav.com/playback/frame-rate) e [historial](https://faq.ott-nav.com/changelog). No se presume que una clave observada en una versión exista en la otra.

| Ruta comprobada en la APK de retorno | Resultado |
|---|---|
| classes4.dex · ReproductorCatalog y OriginalHomeKt.ReproductorPanel | 32 filas sin control, 6 de navegación, 5 informativas y 4 editables. Las filas 7 y 45 comparten la opción de búfer. |
| classes6.dex · SettingsCatalog, SettingsModel y SettingsStore | La fila 28 guarda auto_frame_rate como texto en uhd_settings. Valor de catálogo true. La interfaz de la 9.5.6 no enlaza las filas 29 y 30 a una acción de modo fijo o preferencias avanzadas. |
| classes4.dex · CrystalTvKt.VideoSurface y MatchCadenceKt | La activación usa PlaybackSnapshot.active. No se identificó la lectura del interruptor en el selector de la 9.5.6. Hay dos lecturas próximas antes de proponer un múltiplo y restauración al salir. |
| classes13.dex · PlaybackController.getCadenceFps y LiveFrameBudget | La estimación inicial de ocho intervalos puede confundir descartes con una tasa inferior. Comprobar la tasa con PTS y deltas del mismo decodificador. |
| classes15.dex · VideoFrameReleaseHelper | Media3 también solicita una tasa en la superficie. Al sustituir el selector, un solo responsable debe coordinar superficie y ventana. |

## Cómo se usa el módulo aislado

1. `RefreshMenu.entries` devuelve las elecciones de las filas 28, 29 y 30 sin construir vistas. `RefreshSettings.choices` usa la lista de modos de la ventana. `select` guarda únicamente la elección explícita. En el nivel simplificado las opciones no se ofrecen. El experto permite excluir modos por resolución y tasa. Se resuelven de nuevo al conectar otra pantalla. La fila de modo fijo se implementa por sesión. Falta conectar el despachador del menú de la versión aprobada y comprobar el alcance al navegar fuera del vídeo.
2. Solo al llegar a F6, sustituir el selector anterior mientras se conserva la superficie visible. Abrir una sesión de `RefreshSettings` para el reproductor y la ventana propietarios. Con `replacesLegacySelector=false` el módulo queda inactivo. Reenviar los PTS y la tasa desde el listener Media3 existente a `Session.frame`. Invocar `tick` en el hilo principal una vez por segundo, con la geometría de la pista y certeza de SDR. Cerrar al cambiar canal, pista, salida, política o reproductor. No usar la superficie interna de GL como si fuese la del televisor.
3. `RefreshPlan` exige dos lecturas concordantes. Si falta la tasa declarada usa PTS estables, con comprobación de descartes. Los valores nominales de LAB nunca participan en esa decisión. El modo exacto de validación usa `Options.exact()`. La compatibilidad con tasas cercanas es opcional. No acredita la prueba estricta. Un múltiplo entero puede ser regular. El reparto 3:2 no cuenta como tal.
4. `AndroidRefresh` se limita a API 34 o superior en el ensayo. Ante un cambio permitido desactiva las solicitudes automáticas de Media3, comunica la tasa original a la superficie e indica el modo preferido a la ventana. Comprueba la preferencia del usuario, la identidad de la pantalla y la tasa física. Si la solicitud no se confirma en cinco segundos se retira sin bucle. Cierra si cambia el propietario, se pierde la salida o se interrumpe la reproducción. Se conserva la estrategia previa admitida. Sin identificar SDR se abstiene del ajuste.
5. Para aprobar F6 hay que demostrar 23,976, 25, 50 y 59,94 Hz exactos por separado, en condiciones comparables. Registrar resolución, modo solicitado y observado, descartes y tiempos de presentación. La confirmación de un modo no basta para certificar movimiento, luz del panel ni sincronía.

## Comprobaciones reproducibles

El catálogo Java se genera a partir de arrays revisados. Para una edición deliberada se usa `arrays.py --generate` y se revisan el archivo generado y la huella del contrato. Las claves duplicadas, datos no finitos, perfiles incompletos, ajustes cambiados o referencias cruzadas inconsistentes impiden validar la preparación. El formato histórico de los tres LAB permanece intacto. El cargador original utiliza mapas por ID y espera cinco enteros en crystal cuando ese bloque existe. La auditoría lee el paquete como ZIP sin importar ni activar los perfiles. No se publican cabeceras privadas.

Desde la raíz del repositorio se pueden ejecutar estas pruebas con JDK 17 o superior y Python 3.

```sh
python3 -B scripts/vpp/cristal/arrays.py --apk "$BASE" --apk "$F1" --workbook "$BOOK"
python3 -B scripts/vpp/cristal/test-arrays.py
python3 -B scripts/vpp/cristal/audit-json.py --self-test
python3 -B scripts/vpp/cristal/audit-json.py
```

La auditoría general devuelve 1 si encuentra incluso una marca de codificación. En el árbol de entrada `0c9ae458` se examinaron 256 JSON. Un manifiesto de pruebas VVC conservaba una marca UTF-8 BOM. No se cambiaron esos bytes de referencia. Los 52 nombres de metadatos constituyen un subconjunto del total. Los archivos de evidencia no se usan como preferencias de reproducción.

Para compilar el módulo aislado se requieren el SDK Android 36 y los dos archivos classes.jar extraídos de media3-common y media3-exoplayer 1.8.1. El resultado es una biblioteca de laboratorio sin instalador.

```sh
cd scripts/vpp/cristal
mkdir -p "$OUT/classes" "$OUT/dex" "$OUT/tests"
javac --release 8 -proc:none -encoding UTF-8 -cp "$ANDROID_HOME/platforms/android-36/android.jar:$COMMON:$EXO" -d "$OUT/classes" SourceCadence.java AfrPolicy.java f6/*.java
javac --release 8 -encoding UTF-8 -cp "$OUT/classes" -d "$OUT/tests" tests/RefreshPlanTest.java
java -cp "$OUT/classes:$OUT/tests" com.hfrc.ottnavigator.uhdextreme.uhd.vpp.RefreshPlanTest
python3 -B tests/replay-f1.py | java -cp "$OUT/classes:$OUT/tests" com.hfrc.ottnavigator.uhdextreme.uhd.vpp.RefreshPlanTest replay
jar cf "$OUT/Cristal-Antijudder-F6.jar" -C "$OUT/classes" .
"$ANDROID_HOME/build-tools/36.0.0/d8" --min-api 34 --lib "$ANDROID_HOME/platforms/android-36/android.jar" --classpath "$COMMON" --classpath "$EXO" --output "$OUT/dex" "$OUT/Cristal-Antijudder-F6.jar"
```

Los cambios del módulo de frecuencia quedan fuera de F1. La prueba siguiente en el Xiaomi sigue siendo F2, que debe aislar la composición y mantener la reversión disponible. La ruta de audio, el desentrelazado, las preferencias de códec y los cambios de transporte permanecen pendientes de evidencia propia.
