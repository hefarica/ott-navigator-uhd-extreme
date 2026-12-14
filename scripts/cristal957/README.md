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
