# SOP · Operación y validación de UHD Extreme

**Continuidad del directo · 13 dic 2026.** La 45 incorpora una ventana de lectura móvil y se instaló como piloto en el Xiaomi. La continuidad sin microcortes sigue pendiente de certificación. La 31 se conserva como respaldo. Ver el [plan preventivo](PLAN-PREVENTIVO.md), los [perfiles LAB](MAPA-BUFER.md), el [registro de las pruebas](evidence/reserva-45.json) y el [simulador para abrir localmente](Reserva-en-directo.html).

**Piloto 39 en Xiaomi.** La base de retorno sigue siendo la 31. Ver [recuperación y pruebas en TNT 4K](CONTINUIDAD-EN-DIRECTO.md) y [huella y tiempos de la 39](evidence/directo-39.json). La medición del corte controlado y la del corte espontáneo corresponden a condiciones distintas.

[Inventario de la 31](INVENTARIO-31.md) y [resguardo verificado de la APK](../scripts/Guardar-ApkValidada.ps1). El retorno de Xiaomi conserva el binario original. Las pruebas de continuidad y portada se mantienen en ramas independientes.

**Vigente para el piloto Cristal del 13 de diciembre de 2026** · [Versión y huellas](SSOT-APK.md) · [Criterios de producto](../SPEC-INAPP-4K.md)

Este procedimiento sirve para actualizar sin perder una cuenta, recuperar un directo y decidir si una versión puede avanzar a homologación. El operador del mando y el responsable de registrar las medidas deben coordinarse. Una sola persona opera el dispositivo durante cada prueba.

## Recuperar la copia 31 en el Xiaomi

1. Verificar la etiqueta `xiaomi-retorno-31-20261213` con `git rev-parse "xiaomi-retorno-31-20261213^{commit}"`. Debe corresponder a `85e7b04299c8f61d496e3edd59a48af9059bd537`.
2. Localizar `OTT-UHD-Cristal-31-Retorno-Xiaomi.apk` en Descargas. Verificar con `Get-FileHash -Algorithm SHA256 $apk` la huella del [SSOT](SSOT-APK.md) y comparar ambos certificados. Conservar el original separado de la salida de Gradle. Una reconstrucción posterior difirió en cinco clases de interfaz.
3. Reservar el equipo y la conexión, comprobar la selección actual y seguir la actualización de la sección 3. Si la huella ya coincide, omitir la instalación. Mantener los datos, la cuenta y el perfil.
4. Comprobar en orden la autenticación, la lectura del directorio, el índice y la emisión seleccionada. Registrar primer cuadro, progreso de vídeo y audio, descartes y reserva antes de cambiar de canal. [Ver medición de retorno](evidence/live-edge-31-2026-12-13.json).
5. En una prueba de recuperación, separar el momento del corte, la preparación de la nueva lectura, el último cuadro presentado y el primero nuevo. Registrar `firstDeltaUs` y `clockReset` cuando estén disponibles. Un reinicio de reloj deja la repetición sin verificar.
6. Mantener los ensayos de guía y Lua en sus ramas. Antes de integrar, repetir la misma sucesión de canales con y sin actualización de metadatos y comparar resultados en condiciones equivalentes.

## 1. Preparación

1. Identificar el equipo por modelo, versión Android, firmware, ABI, modo HDMI y tipo de salida de audio. Registrar si se escucha por TV, barra, receptor o Bluetooth. Mantener la misma salida durante toda comparación.
2. Revisar [coordinación](coordination/COORDINATION.md), la reserva de equipo y la sesión del proveedor. Con una conexión disponible, comprobar que el reproductor anterior ha cerrado la suya antes de abrir otra. La consulta de la lista y la emisión son operaciones diferentes.
3. Registrar rama, commit, árbol de `app`, variante, paquete, versión y huella del APK instalado. Conservar una copia privada de la versión de retorno y comprobar que sea compatible con la firma actual. No borrar datos de la app.
4. Definir el canal de ensayo, ventana, intervención autorizada y forma de comprobar sonido. El número 4441 es específico de una lista. La recuperación se activa por la estructura del transporte.
5. Preparar una hoja con tiempo local, posición, cuadros de vídeo, pérdidas acumuladas, cuadros de audio, reserva, estado del reproductor, salida, ruta, temperatura y observación del espectador. Mantener fuera de Git URLs de medios, identificadores de cuenta, listas, claves, tokens, capturas privadas y trazas completas.

## 2. Compilación de referencia

Desde la raíz, con JDK 17, SDK de Android y dependencias disponibles, ejecutar en PowerShell. El envoltorio de Gradle serializa los trabajos. El argumento de modo local presupone que las dependencias ya están en caché.

```powershell
git status --short
git rev-parse HEAD
git rev-parse HEAD:app
git rev-parse HEAD:module/shaders
$tasks = ':core:mechanics:test :core:compat:test :core:player:test :core:modules:test :core:net:testDebugUnitTest :qoe:api:test :qoe:otel:testDebugUnitTest :qoe:conviva:testDebugUnitTest :qoe:conviva:testReleaseUnitTest :module:shaders:testDebugUnitTest :module:ll:testDebugUnitTest :module:vvc:testDebugUnitTest :module:lua:testDebugUnitTest :app:testBaseDebugUnitTest :app:assembleBaseDebug'
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\gradle_locked.ps1 -Tasks $tasks -ExtraArguments '--offline'
if ($LASTEXITCODE -ne 0) { throw 'Falló la validación de Android' }
Get-ChildItem .\app\build\outputs\apk\base\debug -Filter *.apk | Get-FileHash -Algorithm SHA256
```

Comprobar los XML de cada tarea en `build/test-results`. Contar una vez cada combinación de módulo y variante. La validación del retorno 31 terminó con 1.067 aprobadas, 26 omitidas y cero fallos en dos ejecuciones de 35 y 156 segundos. El piloto anterior, versión 29, terminó en 24 s con caché de Gradle, 262 tareas, 14 ejecutadas y 248 al día. Hubo 1.055 pruebas aprobadas, 26 omitidas previamente en `MechanicsGoldenTest` y cero fallos. Se comprobó la igualdad binaria de 62 archivos de ensayo con sus objetos Git tras corregir la conversión de finales de línea. Ante un fallo de huella, verificar `git ls-files --eol` y `git hash-object --no-filters` antes de modificar archivos. Conservar las sumas de verificación de referencia.

El conjunto cubre Android local. La comprobación independiente del servidor y el resultado de un flujo remoto de CI deben figurar por separado. El flujo `ci.yml` en este corte se activa con una solicitud de integración o con envíos a `master` y `fix/playback`.

## 3. Actualización privada

Verificar ambos certificados con `apksigner verify --print-certs`. Detener la operación si difieren. En el laboratorio autorizado, usar el dispositivo previamente reservado y la ruta local de la copia verificada.

```powershell
adb -s $serial shell pm path com.hfrc.ottnavigator.uhdextreme
adb -s $serial install -r $apk
if ($LASTEXITCODE -ne 0) { throw 'Conservar instalación y revisar firma o versión' }
adb -s $serial shell am start -n com.hfrc.ottnavigator.uhdextreme/.MainActivity
```

Confirmar la huella de la copia instalada, la lista esperada y los perfiles cargados. No introducir una cuenta distinta para salvar un error de actualización. ADB se usa aquí para instrumentación local. La reproducción ordinaria funciona con el mando.

## 4. Del inicio a la emisión

1. Cronometrar por separado el tiempo hasta la primera página utilizable y hasta el índice completo. Repetir en frío y en caliente. Anotar cuántas entradas aparecen en cada caso.
2. Abrir **Directo**, navegar por grupos y canales, mover el foco a la guía y regresar. Pulsar **OK** sobre un canal o escribir su número. Verificar que el vídeo siga avanzando bajo los paneles.
3. Medir desde la primera solicitud hasta el primer cuadro y el primer sonido, incluyendo esperas y reintentos. Anotar la reserva al primer cuadro y al minuto. Si hay una sola variante, registrar su bitrate cuando esté disponible.
4. Dejar reproducir sin tocar el mando durante más tiempo que el salvapantallas configurado. En el Xiaomi ensayado el límite fue 600 s. Comprobar que la superficie conserve dimensiones y que ambos contadores avancen. Probar pausa, reanudación y salida en una ventana independiente.
5. Si se autoriza la campaña multicanal, completar al menos 20 cambios secuenciales. Registrar cada fallo, mediana, p95 y máximo, contando el tiempo total. No abrir canales auxiliares para anticipar el siguiente cambio.

## 5. Caso especial de audio

| Síntoma | Diagnóstico | Acción |
|---|---|---|
| Red activa y cero reserva | Comprobar si hay formato, paquetes de inicio, pista inválida o espera de pistas | Observar el reintento acotado. Evitar iniciar otro cliente. |
| Vídeo sin audio | Revisar formato seleccionado, muestras de audio, pista excluida, estado y silencio de AudioTrack | Distinguir salida silenciada, ausencia de muestras y formato mal declarado. Registrar si se validó ADTS y el PID. |
| El sonido llega antes | Comparar al menos tres contactos visibles y audibles o cierres de labios claros | Abrir **OK → A/V**. Derecha retrasa 50 ms. Arriba retrasa 1 s. |
| El sonido llega después | Usar los mismos eventos con la misma salida | Izquierda adelanta 50 ms. Abajo adelanta 1 s. |
| El desfase aumenta o cambia de signo | Repetir la observación al inicio, al minuto y a los diez minutos | Cancelar el desplazamiento fijo y registrar una deriva. Revisar discontinuidades, tasa de muestreo y reloj de origen. |
| La imagen desaparece mientras suena | Revisar superficie, estado de pantalla y foco. Una captura negra de vídeo directo es ambigua | Si hay `0x0` y estado `Dreaming`, recuperar la vista y comprobar qué ventana mantiene activa la pantalla. |

**Guardar una calibración.** Con la ventana A/V abierta, probar pasos cortos. Esperar entre cambios. **OK** guarda la corrección por canal, **Atrás** restaura el valor previo y **0** seguido de **OK** elimina la corrección. El procesador trabaja sobre PCM de 16 bits. Un cambio positivo puede introducir un silencio breve y uno negativo puede omitir muestras al aplicarse. La señal original y los demás canales se mantienen separados.

**Validar sincronía.** Usar una marca audiovisual de referencia autorizada, o registrar localmente el evento visible y su sonido con un reloj común y sin retener la emisión. Anotar la diferencia entre el instante audible y el visible, la incertidumbre y la ruta acústica. A 50 fps un cuadro dura 20 ms. No atribuir el retardo natural del micrófono del estadio a la app. Si falta un evento fiable, registrar *sincronía indeterminada*. El conteo de muestras recibidas compara colas y no mide el instante de salida del altavoz.

## 6. Laboratorio y contingencia

- En **Ajustes → Laboratorio UHD** o **OK → LAB**, guardar el modo inicial. Importar el documento de 12 perfiles, verificar versión y número de valores, reiniciar y verificar la lectura. En equipos sin selector de archivos, la opción **Importar del PC** necesita el archivo preparado en la caché privada. Para volver, elegir la plantilla anterior y Automático.
- Para asistencia opcional, ingresar solo en el equipo la URL HTTPS completa compatible con Chat Completions, modelo y clave. Usar un bot dedicado y un chat privado para Telegram. Activar avisos y recepción por separado. Probar `/estado` antes de `/auto`, `/estable` o `/detalle` con autorización para enviar datos. Al desconectar el servicio, comprobar que el control local continúa.
- Ante cortes, comparar reserva, caudal, pérdidas y calor. Probar Estabilidad antes de subir detalle. Conservar la causa y los tiempos de cada recuperación. Un ajuste de imagen no repone paquetes perdidos.
- Si la nueva versión pierde la cuenta, bloquea un canal estable o presenta fallos repetibles, cerrar su única sesión y restaurar la copia validada de la misma firma por actualización compatible. Si el sistema rechaza bajar de versión, reconstruir el código de retorno con versión admisible y la firma original. Evitar desinstalar o borrar el almacén cifrado.

## 7. Cierre

Completar el [registro de evidencia](evidence/sky-4441-2026-12-13.json) por versión. Mantener el original inalterado y crear un nuevo archivo para otra sesión. Contrastar geometría, sombras, bordes, cadencia y HDR en la salida real. La homologación requiere los umbrales de la [especificación](../SPEC-INAPP-4K.md), los recibos completos, 7.200 s continuos y al menos 20 cambios. Guardar el resultado de cada requisito como aprobado, fallido o sin evidencia. Devolver el mando con el canal acordado y liberar la reserva del equipo.
