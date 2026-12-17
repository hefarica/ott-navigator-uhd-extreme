# Cristal 9.5.7 · Laboratorio UHD

El paquete independiente `com.hfrc.ottnavigator.cristal957` conserva la instalación y el almacenamiento de `com.hfrc.ottnavigator.uhdextreme`. Al estrenarlo hay que configurar el proveedor dentro de la nueva aplicación. Usar un solo reproductor a la vez. Para regresar, cerrar la nueva aplicación y abrir la anterior.

El proyecto público parte de `16cf329ba22f2dba8f770629fa7e9db829921fcf`. La compilación completa ensambla código del repositorio con los motores de la copia privada de Cristal 9.5.6. Los controles de continuidad proceden de `9def01f85379b3e187449aabdc46f3b4a32edea2`. El APK intermedio de Gradle por sí solo carece del catálogo privado y del ensamblado final. Conservar los insumos, el certificado, la APK firmada y los recibos fuera del repositorio.

## Selección del catálogo y del canal

En Laboratorio UHD se puede elegir APE, OMEGA, Fusión o TOMA 3.0 · F6 LAB PLUS. Cada elección vuelve a AUTO. Para fijar un perfil se usan Anterior, Siguiente y Aplicar perfil. El botón Ver sello y transporte identifica el documento. La selección se guarda en las preferencias privadas de esta aplicación.

Cada catálogo contiene doce objetos identificados de P0 a P5.5. La lista conserva las variantes intermedias. En AUTO se conserva la regla de altura recibida de Cristal. Se selecciona P5 hasta 480 líneas, P4 hasta 720, P3 hasta 1080, P1 hasta 2160 y P0 por encima. P2 y los perfiles intermedios se pueden elegir manualmente. Los alias de la configuración dan respaldo a los valores canónicos. El material histórico de comparación se conserva como datos.

| Clases | Entradas | Comportamiento o límite |
| --- | --- | --- |
| LabActivity, LabStore, TomaDna, UhdReceiptProfile | _meta, profiles, headers | Cargan los objetos, conservan los arrays y el SHA-256. Ante una importación inválida se recupera el contrato de respaldo. Los catálogos históricos funcionan sin escalera. |
| RefreshHost, PlaybackController, LiveLoadControl | buffer_policy, settings, prefetch_config, hlsjs | Una revisión nueva vuelve a evaluar el canal activo y el siguiente. Las superficies ya creadas pueden requerir otra sintonización. |
| LabRule, LiveFrameBudget, PlaybackController | crystal, image_engine | Aplican los parámetros compatibles con la ruta gráfica y con el motor de lectura. Con poca memoria y sin etapas solicitadas se permite salida nativa. Las recetas de comparación se conservan como referencia. |
| TomaRuntime, PressureSession, LiveReadAhead | network_pressure, quality_ceiling, output_scale | Miden reserva y descartes. La selección de pistas depende de las variantes soportadas. N3 a N5 acotan la precarga. El lienzo solicitado no acredita la resolución física. |
| TomaNet, XtreamClient, HttpTransport, HttpConnectionOpener, ResilientHttpEngine, SingleConnectionLimiter | headers.h1, h2, h3, network_pressure | Separan recursos y limitan reintentos y lecturas concurrentes. Las claves sensibles no se aceptan del documento. Se conserva el identificador del cliente existente. TS usa un único lector. Las respuestas abiertas no miden sockets TCP. |
| RefreshHost, XtreamHints, TomaRuntime | source_truth, auto_frame_rate | La tasa nominal se registra por separado. Se consideran pista y marcas PTS. Media3 puede solicitar una transición sin interrupción. La frecuencia efectiva y la presentación requieren verificar el televisor. |
| prepare.py, Link.java, assemble.py | controles de preparación y cuatro catálogos | Validan respaldo y Excel, enlazan los motores y comprueban las referencias de la aplicación y de Media3. Se excluye el receptor de depuración. |
| Smoke.java, check_delivery.py | muestras locales, XLSX y recibos | Instrumentación externa separada de la APK. Se cruzan las huellas, los perfiles, las rutas de campos y los intervalos con el libro de entrega. |

## Reproducción de la compilación privada

Utilizar una copia completa del repositorio con ambos commits, el SDK Android 36, build-tools 36.0.0, herramientas de línea de comandos, JDK compatible con el proyecto y Python 3.10 o posterior. Definir las rutas de trabajo fuera del árbol Git. Utilizar directorios de salida nuevos. El nombre público del módulo no cambia el identificador de instalación. La firma debe provenir del titular de la copia original y no debe pasar secretos en la línea de comandos.

```powershell
python -B scripts/cristal957/prepare.py --previous $prior --backup $backup --workbook $book --out $part
powershell -File .\scripts\gradle_locked.ps1 -Tasks ':app:assembleFullRelease :app:testFullDebugUnitTest :core:net:testDebugUnitTest :module:shaders:testDebugUnitTest' -ExtraArguments '--max-workers=2 --console=plain'
$release = "app\build\outputs\apk\full\release\app-full-universal-release-unsigned.apk"
python -B scripts/cristal957/assemble.py --work $part --release $release --dna $dna --out $merge
& "$env:ANDROID_HOME\build-tools\36.0.0\apksigner.bat" sign --v2-signing-enabled true --ks $keystore --out "$merge\signed.apk" "$merge\aligned.apk"
& "$env:ANDROID_HOME\build-tools\36.0.0\zipalign.exe" -c -P 16 4 "$merge\signed.apk"
```

Tras ejecutar el banco aislado y exportar su Excel y sus recibos, comprobar esta entrega con el siguiente comando. El verificador corresponde a estas dos sesiones pendientes y exige conservar sus fallos.

```powershell
python -B scripts/cristal957/check_delivery.py --previous $prior --work $part --report "$merge\result.json" --apk "$merge\signed.apk" --workbook $balance --receipts $receipts
```

## 90511 · Decisiones en el dispositivo

La recepción del canal sigue utilizando el proveedor configurado. El análisis de APE funciona sin un servicio de APE. Telegram, las órdenes del titular del chat, las notificaciones y el modelo remoto opcional mantienen su código y preferencias. La aplicación no necesita activarlos para analizar una reproducción.

Se integran los componentes Kotlin y datos de [APE unified-700](https://github.com/hefarica/APE-ARA-Crystal-UHD/tree/b37ac0c205dffef1bd66dfd45528c254be41de37/devices/unified-700) del mismo proyecto. Las clases Json, QualityMaster y QualitySpine y los casos de referencia se conservan. PlaybackGuard mide cada entrada en espera desde su comienzo, separa pausas y admite una directiva local limitada. No se importa el cliente del servidor. El catálogo de APE se valida por su huella interna y se coteja contra el del banco. Los 84 pasos del catálogo describen parámetros de diseño.

| Módulo | Origen | Aplicación |
| --- | --- | --- |
| LabStore, ApeLocal | quality-master.json | Validación local y análisis fuera de la hebra del reproductor. Se mantiene LAB si falla el catálogo. |
| ApePolicy, PlaybackGuard | Reloj monotónico, posición, cuadros, estado, reserva y perfil | La pausa voluntaria no genera recuperación. Cada decisión caduca a los 2,5 segundos y se invalida al cambiar de canal. |
| QualitySpine, LiveForecast | buffer.by_profile.floor_ms y objetivo LAB | El mínimo queda limitado al objetivo de LAB. RAISE_BUFFER prioriza lecturas sin cambiar resolución, pista, proveedor o credenciales. |
| LiveProgress | Vídeo detenido y contador de progreso | Se habilita la comprobación a partir de cuatro segundos con una decisión reciente. Se conserva el controlador único de reapertura y su límite. Sin decisión se conserva su plazo habitual. |
| TomaRuntime | ape_state, ape_local, ape_age_ms, ape_video_frozen, ape_advice_digest | El recibo registra una decisión. La confirmación de retorno depende de cuadros posteriores y de la reserva. |
| LabActivity | Diagnóstico local | Se añade al final de Laboratorio UHD, después del asistente opcional y de Telegram. |

El análisis usa las muestras de reproducción publicadas por el reproductor tras el primer cuadro. La protección de apertura y la supervisión de lectura de red permanecen independientes. El banco compara doce casos de referencia con los resultados generados en Python. La APK incluye el motor Kotlin y el catálogo de ejecución. Las pruebas con el proveedor y la visualización en el Xiaomi siguen pendientes. No usar las ventanas de 90508 como evidencia de estas compilaciones.

## Candidatas 90509 y 90510

Cada código conserva la identidad de la rama 9.5.7. Los resultados de Xiaomi de 90508 quedan como referencia histórica. No instalarlas sucesivamente para hacer la prueba. Usar únicamente la candidata elegida y comprobar firma, versión y respaldo primero.

* 90509. LiveReserve y LiveLoadControl usan el retorno del perfil después de un corte. Se registra la excepción de límite de memoria. El vigilante de lectura y el propio socket aplican la ventana de frescura del TS en serie, entre 4,5 y 6,5 s, dentro del límite H3 de 20 s. Los segmentos mantienen H3. La vista conserva el contenido mientras se recupera el mismo canal. La salida física depende del decodificador, la superficie y la fuente.
* 90510. Laboratorio UHD ofrece Original, SDR hasta 1080p y una prueba SDR hasta 4K. El predeterminado limita la ruta nueva a 1080p. Cambiar de ruta puede requerir resintonizar. El catálogo TOMA conserva su sello y el ajuste de imagen añade el suyo. El filtro se arma con cuadros de vídeo contados, formato SDR y reserva suficiente. El control de presupuesto puede dejar el dibujo en identidad. El contador de dibujo cambia únicamente tras una orden GL válida. Un dibujo no prueba presentación física.
* El coste de textura se estima con el criterio de APE REA para la entrada y dos salidas, 12,5 % de margen y 16 MiB. La asignación local se limita a la décima parte de la memoria total y a lo disponible sobre la alerta del sistema. Es una estimación de admisión.
* Referencia de origen en [APE](https://github.com/hefarica/APE-ARA-Crystal-UHD/tree/b37ac0c205dffef1bd66dfd45528c254be41de37/grain-x). El contrato 1.0.1 y su mapa definen clases de diseño y pisos de bits por píxel. El límite local de limpieza es el mínimo entre el perfil y 0,16 veces la limpieza espacial de luminancia. El detalle se acota por la clase. El cociente de tasa media indicada por la pista y píxeles por segundo observados es diagnóstico. Sin medición se publica NO_DATA. Se omiten la síntesis de grano y la cadena temporal de FFmpeg. No se certifica ejecución completa de GRAIN-X.
* Ejecutar `python scripts/cristal957/contour_bench.py` con NumPy, Mesa EGL y GLES 2. Se compila el GLSL real y se comparan los doce perfiles contra identidad. Volver a medir en Xiaomi tres ventanas de 10 s por condición, con el mismo canal, descartes, reserva, exposición, color y contornos. Validar el corte, el primer cuadro nuevo y la ausencia de pantalla negra con observación externa.

## Corrección 90508 y prueba de reproducción

La 90507 se cerraba al leer el primer flujo. El lector incluido en la copia invoca `ResilientHttpConnection.availableBytes$app_baseDebug()I`. El tipo de compilación había cambiado el sufijo del método. La 90508 conserva el nombre que espera el lector. La corrección no modifica los perfiles, el menú, las credenciales ni el modo de pantalla.

* El verificador de referencias ya rechaza un método Kotlin específico de la aplicación que solo parezca resolverse a través de una interfaz externa. `python -B scripts/cristal957/reader_abi.py RUTA_APK` comprueba las referencias de los DEX del archivo ensamblado y del instalador firmado.
* El binario anterior falla esa prueba. La corrección resuelve los 16 métodos de módulo. Pasaron 471 pruebas de aplicación, 81 de red y 50 de filtros. ReaderLoopback verificó la lectura de 464.736 bytes de TS sintético a través del transporte de la compilación completa.
* La firma v2 se conservó. La huella SHA-256 del instalador 90508 es `0e317d7208c81abdbc1dba234d37c561bbff17bf1aefb5003c28c5abf4c27332`. La actualización corresponde únicamente al paquete 9.5.7. La 9.5.6 sigue independiente.
* El cruce de entrega coteja nueve ventanas del Xiaomi con la hoja Sesiones y conserva las dos pasadas del emulador en el apartado histórico de la 90507. Las ventanas de presentación no cubren toda la sesión. El registro de estados detectó tres pausas tras el arranque. Con salida a 60 Hz y señal de 50 FPS, la cadencia tampoco es uniforme. **Homologación pendiente.** El recibo privado y los datos de acceso se mantienen fuera de Git.

## Histórico de 90507 · retirada tras el cierre

* SHA-256 del instalador firmado con v2, `0b0aaacf2be148855342619bd31558057014046e5ee5e582c8d0c0e377f81edc`.
* 470 pruebas de aplicación, 81 de red y 50 de filtros sin fallos ni omisiones. Se resolvieron 36.481 referencias estáticas. La instrumentación aislada API 33 x86_64 resolvió 48 identificadores y observó P4 → AUTO → P5 en una señal local de 180 líneas.
* Dos pasadas de AVC y AAC en TS local a 25, 30000/1001 y 50 FPS. Hubo 29, 80 y 316 descartes en la primera y 52, 48 y 379 en la segunda. Ninguna superó el criterio de avance en las tres señales. Las 19 ventanas miden entregas programadas. Un valor nulo identifica una métrica sin lectura.
* **Decisión pendiente.** Falta medir con señal real, verificar el número de sockets, la precarga útil y el cambio de variantes, validar cada ruta de salida y completar F1 a F9 en el Xiaomi. No se ha instalado esta candidata sobre la referencia ni se ha modificado el modo HDMI.
