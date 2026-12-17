# Cristal 924AP · Informe de implementación

**16 de diciembre de 2026 · Versión 90524 · Laboratorio local**

La APK firmada está en `%USERPROFILE%\Downloads\Cristal-924\Cristal-924-APE-90524-Lab.apk`. Ocupa 11.508.810 bytes. El código de la entrega está en `%USERPROFILE%\Documents\Craft Anything\Cristal-924`, rama `lab/cristal-924`. La última revisión de código de la APK es `8672125`. Las pruebas se hicieron en PC. El Xiaomi conserva sus aplicaciones anteriores.

**Resultado verificable.** El archivo se generó dos veces con el mismo SHA-256. El paquete `com.hfrc.ottnavigator.cristal924` es independiente. La firma local coincide con la de 923AP. La validación aparece en `evidence/924/Final-924.txt`, `Firma-924.txt` y `AUTO.txt`. Las referencias sin ruta en este informe están en `evidence/924`.

## Qué ocurre al abrir la guía

1. Después del inicio de sesión y de cargar el catálogo de canales en directo, Cristal usa la cuenta Xtream de esa instalación. Una instalación independiente puede pedir iniciar sesión por primera vez. El uso cotidiano de la guía no requiere configurar otro servidor ni ejecutar herramientas en la PC.
2. Cristal busca la copia privada de la cuenta en SQLite. Cuando corresponde, solicita XMLTV en segundo plano. El descargador conserva el origen del panel y rechaza redirecciones. La aplicación no cambia automáticamente el protocolo configurado. Una cuenta que use HTTP transmite sus solicitudes sin cifrado.
3. La guía se revisa cada seis horas con programación útil. Si falta programación o hay un error de actualización, programa otro intento en 15 minutos. Al abrir o retomar la guía comprueba si se venció el plazo. El reloj de la interfaz se actualiza cada diez segundos y la página se vuelve a consultar al cambiar el minuto. Mientras el proceso está cerrado, la comprobación se retoma al reconectar.
4. Si se interrumpe la descarga o el nuevo documento deja sin cobertura de 12 horas una copia que aún la tenía, la transacción revierte. Con datos incompletos se intenta resolver la guía por canal en el orden XMLTV, `metadata.php` y `get_short_epg`.
5. **Probar EPG** muestra última copia, próxima revisión o reintento, fuente, tiempos, canales relacionados, canales sin relacionar y cuántos tienen programación en las siguientes 12 horas. También permite forzar una actualización. La prueba de cobertura exige al menos un programa que cruce la ventana de cada canal. Un nombre coincidente por sí solo no acredita cobertura.

La cadena está identificada en `Enlaces-DEX.txt`, líneas 24–34, `IngestController.connect`, `EpgRepository.schedule`, `GuideDb.replace`, `GuidePolicy.next` y `CrystalTvKt.EpgDiagnostic`. La base privada separa las cuentas y publica la actualización mediante una transacción WAL. La prueba de recuperación está en `scripts/flujo924/pruebas/F3/sql.py`.

**Límite de la prueba real.** La comprobación previa en PC encontró el perfil configurado para HTTP. La negociación TLS del puerto configurado agotó el tiempo y el 443 rechazó la conexión. Solo se comprobó el transporte, sin mandar credenciales. La descarga de una guía real en el Xiaomi, el porcentaje de Streamcoach y los tiempos reales de consulta están pendientes. La herramienta `epg/epg_adapter.py` es opcional para diagnóstico fuera de la aplicación.

## Procedencia y controles

Se partió del código local y del paquete 923AP verificado. El árbol anterior y sus cambios de 923AV se conservaron. `278a63e` registra la base de trabajo. Gradle compiló las clases Java y Kotlin. D8 generó sus DEX y `scripts/flujo924/Select.java` los integró selectivamente en el contenedor 923AP. Se conservaron los recursos binarios y los puntos de integración del reproductor que ya funcionaban. Es una construcción híbrida con modificación de DEX. La aplicación de Gradle por sí sola carece de los activos privados del producto.

El archivo firmado contiene siete DEX y 20.406 clases. Se seleccionaron 755 definiciones y se retiraron 71 clases anidadas que el nuevo Compose ya no generaba. El proceso revisó 538 referencias entrantes, 22.353 salientes y ocho enlaces a Voraz. De los 35 puntos de llamada auditados, todos tienen al menos una referencia en el DEX. Entre ellos hay una llamada a `AudioSync.sample` desde `OutputClocks` y una a `EpgRepository.connect` desde `IngestController`. Estas son comprobaciones estáticas. Véanse `AUTO.txt` y `Enlaces-DEX.txt`.

| Componente | SHA-256 verificado |
|---|---|
| APK 923AP original y respaldo | `576536624109eadbe2cfd42ab1afa3cedc49a8c2505b077d9c48c686b7cd60cd` |
| APK 924AP firmada | `d64e8b89dfdaa4208a3143dee25fd3057872cd1f3e37cf3d81296083178fcb1c` |
| Certificado de ambas instalaciones | `1935b44070faa3a59386ebe3c83aeedf5b834d4b0bd4bed0c256439adc08faf2` |
| LAB 4 en 923AP | `a1addbaa29df80d0d87bfff7d74034d2f4d9c38bac158e7132cdaddb8b5b3a87` |
| LAB 4 en 924AP | `6a9d08dc7e090d8ce8ce2b18730df7e4760a5c18a3aec00500c7797451df4f1f` |
| Contornos de entrada | `6599d9504ee9d2182e5008e3f764f03b463d41506c8e001068979edc2af043d8` |
| Contornos regenerados | `1360431125442e3caa7c04f4ff97e63bb114f68fab4c6ec9d66eaa1a5b079f68` |
| LUT conservada | `81363a377e86193c02f66bda2fecd9375af442b6e5f65db7a587ca02091e8f17` |
| Identidad 924AP | `4401c2b0be50ddb968f068284be340eff12b37b51666e849034c3ee3927fc576` |
| Contenido verificado de 924AP | `2660289642b0c5c72ef441f751fb70c8d0be859c29519dc1935eb25bdeed7371` |

El certificado es el de laboratorio Android Debug de la 923. `apksigner verify --verbose --print-certs` validó v1, v2 y v3. `zipalign -c -P 16 4` terminó correctamente. Se conservaron las 53 advertencias del firmador sobre entradas JAR de `META-INF`. La comparación con 923AP encontró cero diferencias entre los avisos. El registro está en `Comparacion-firma.txt`. Se conservaron las advertencias completas en `Firma-924.txt`. La clave permaneció en el PC.

## Estado por fase

**Verificado** identifica una prueba local o inspección. **Solicitado** identifica el criterio de aceptación del usuario. **Propuesto** se reserva para pruebas o funciones pendientes. **Medido en dispositivo** permanece vacío para 924AP. La aceptación local permite integrar los cambios en la rama. La aceptación en dispositivo queda abierta.

| Fase | Estado | Verificado y evidencia | Solicitado y pendiente |
|---|---|---|---|
| F0 | Hecho | `344907b`. APK y activos de entrada contrastados. Siete DEX, 20.224 clases y 22 clases LAB. `evidence/F0_grep.txt`, `Badging.txt`, `Fuentes.txt`. | Diagnóstico cerrado. |
| F1 | Parcial | `5c3f969`. Se activaron 12 perfiles en JVM y se rechazaron cambios de archivos. 83 controles independientes de 24 clases. `F1.txt`, `AUTO.txt`. | Arranque Android real. No se recibió el listado histórico exacto de 55 controles y 23 clases. |
| F2 | Parcial | `eb5f783`. Pares de relojes, generación, temporizador de 125 ms, ajuste PCM16 transitorio y traza acotada. `F2.txt` y `Final-924.txt`. | Medir la deriva y los intervalos en el Stick. La suite histórica AvSyncTest de 15 casos no estaba en el árbol disponible. |
| F3 | Parcial | `4918376` y `8672125`. Lector progresivo, caché, programación multicanal, reproducir, archivo del proveedor y renovación automática. `AUTO.txt`. | Cobertura ≥ 80 %, guía con caché < 2 s y actualización < 60 s en el Stick. |
| F4 | Parcial | `9128af3`. Posición, foco, canal, búsqueda y páginas de 200 en la interfaz de TV. `F4.txt`, `Notas-UI.md`. | Volver después de 100 filas, filtro < 200 ms y FPS reales con 28.000 canales. |
| F5 | Parcial | `d1956fd` y `8672125`. Panel de motores y un almacén de ajustes. De 39 entradas, 4 controles tienen consumidor, 34 exponen motivo y se oculta grabación. 38 etiquetas en español e inglés. `F5.txt`, `AUTO.txt`. | Contrastar cada acción y el panel con una sesión real. No se copian datos privados entre paquetes. |
| F6 | Parcial | `c2f894c`. Reintento, diagnóstico, ayuda de LAB, confirmación y 10 s para deshacer antes de ejecutar. `F6.txt`. | Recorrer fallos y cancelaciones con el mando. |
| F7 | Parcial | `fef04f9`. Solicitud de frecuencia real, subtítulos compatibles, tres estilos, ±5 s y referencia de vídeo relativa al audio. `F7.txt`, `Notas-Subtitulos.md`. | Medir 50 fps, lector de subtítulos y salida. Quedan pendientes el retardo independiente de vídeo, nuevas rutas HDR, DVR y multivista. |
| F8 | Parcial | `744af92`. 11 pruebas de ADB simulado y 3.017 controles de intervalos. Se entregan el colector, instrucciones y plantilla vacía. `F8.txt` y `scripts/flujo924/F8-Guia.md`. | A/B, tres canales y referencia de sincronía. |
| F9 | Parcial | Archivo firmado, informe, Excel, manifiesto de cambios, fuentes y respaldo verificados en el PC. `Final-924.txt` y `Validacion-924.txt`. | Incorporar los resultados físicos al expediente. |

## Resultados y límites

- **Compilación.** 571 pruebas de aplicación y 82 de red, sin errores, fallos u omisiones. Se encuentran en `AUTO.txt`. Es el total de la última versión, sin acumular las repeticiones de cada fase.
- **Sincronía.** En el ensayo JVM se simularon 360 pulsos por sentido y se reservaron los primeros 120 para asentamiento. Con desfases iniciales de +91,700 y −92,300 ms, el P95 absoluto estable fue de 9,773 y 13,517 ms. El P99 fue de 9,796 y 13,542 ms. No faltaron pares en esas series. Pasaron 129.808 comprobaciones de PruebaAv y 3.856 de AvSync924Test. La ruta PCM16 aplica corrección gradual por solapamiento. La velocidad de Sonic independiente continúa sin adaptador. El audio comprimido de paso directo queda en observación. No se inventa una corrección ni un reloj ausente. Véanse `OutputClocks.java`, `SlewPcm.java` y `Final-924.txt`.
- **Guía.** La ejecución final con Java 17 del PC leyó 209.715.200 bytes sintéticos, 28.000 canales y 457.763 programas en 1.599 ms con cero horarios inválidos en ese documento. Esa cifra solo mide el lector. En otro ensayo, Linux registró un pico de 53.878.784 bytes del proceso lector. La medición de RSS no estaba disponible en el ensayo Windows. Pasaron 2.883 comprobaciones del lector, 27 de política, 9 ensayos de SQL y 15 del adaptador. Véanse `Final-924.txt`, `AUTO.txt` y `Lector-Linux.txt`.
- **Excel.** `Brechas-Competencia-Plan-Cristal924.xlsx` conserva las nueve hojas originales y agrega dos de control. Incluye 19 brechas parciales y 7 pendientes, sin métricas atribuidas al televisor. Se reabrió, se comprobaron 1.602 celdas originales y se verificó el recálculo. Su función es el seguimiento técnico. El contrato de los catálogos del generador LAB se detalla en `Catalogos.md`.
- **Dispositivo.** No se instaló la 924 en el Xiaomi, no se abrió otra reproducción y no se certificaron latencia, zapping, congelamientos, volumen, calidad del canal Sky ni eficacia con el proveedor. Los resultados históricos de 923AV se mantienen separados.

## Fallos detectados y correcciones

El primer empaquetado esperaba modificar `classes5.dex`. El análisis mostró que 923AP ya contiene los enlaces de vídeo y DASH. Se conserva ese DEX y se exige una llamada por enlace. La primera integración de la guía encontró tres referencias a funciones de Compose reemplazadas. Se retiraron únicamente anidadas obsoletas de las familias recompiladas y se comprobó que no quedaran llamadas huérfanas. Para D8 se incorporó el classpath de Gradle. Véanse `F1.txt`, `F3.txt` y `Select.java`.

El ensayo A/V detectó una segunda orden de 652 ms frente a un objetivo de 620 ms. Se acotó la corrección al desfase observado y se repitieron las pruebas. Windows detectó conexiones SQLite abiertas durante la limpieza de las pruebas y rechazó reemplazar un catálogo existente con `renameTo`. Se cerraron las conexiones y se verificó el reemplazo atómico sin borrar primero la copia anterior. Véanse `Notas-AV.md`, `F8.txt` y `CatalogStore.java`.

## Reproducción de las pruebas y reversión

Los comandos se ejecutan desde la raíz del repositorio en la misma PC. `SOP.md` contiene las comprobaciones separadas por fase. El informe de cambios `evidence/924/Cambios-924.tsv` identifica los archivos por revisión, huellas de los objetos Git antes y después y prueba asociada. El registro de diferencias de archivos se distingue de las huellas del APK firmado.

```powershell
$anterior = Join-Path $env:USERPROFILE 'Documents\Craft Anything\Cristal-audio-921-20261216'
$json = Join-Path $anterior '.git\sky\orgjson923.jar'
powershell.exe -NoProfile -File .\scripts\flujo924\validar.ps1 -JsonJar $json
```

Para volver al uso anterior basta con abrir la 923 que ya estaba instalada. Su paquete es diferente. La copia de referencia 923AP está en `%USERPROFILE%\Downloads\Cristal-923-Respaldo`. 923AV y 923AP comparten código de versión y se distinguen por nombre y SHA. Para estudiar una restauración de código se puede abrir un árbol de trabajo independiente en `278a63e`. No se deben borrar datos ni sobrescribir el árbol anterior para esta reversión.
