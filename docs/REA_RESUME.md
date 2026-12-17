# REA-0 — reanudación del recorrido detenido

Estado vigente: **REANUDACIÓN AUTORIZADA POR USER_DIRECT**. El usuario confirmó «ya está todo listo, adelante» y ott33 quedó reservado a ChatGPT/root para REA local. La identidad x86_64/API33 y el hash instalado del original se comprobaron a las 17:47 de Bogotá; [recibo](evidence/rea0/user-direct-preflight-20261211T224718Z.json). No se atribuye ACK a DeepSeek. La conexión del proveedor sigue UNKNOWN y no se usa para este recorrido.

La pausa anterior se conserva como antecedente: el usuario había confirmado otra prueba en ott33 y se detuvieron las acciones. Las secciones de estado conservado describen ese corte; los recibos nuevos actualizan la ejecución. No reiniciar ni detener el AVD para recuperar acceso.

## Estado conservado

- APK oficial 1.7.6.1 ya instalado en ott33 / emulator-5568, API33, ABI x86_64.
- Dos páginas válidas y sus XML/capturas se conservan en docs/pages/1761. El manifest distingue ajustes, preparación e incidencias; no sobrescribir ev_id existentes.
- La lista local de cuatro canales sintéticos está preparada en C:\Users\HFRC\Downloads\UhdExtreme-REA-Source\local-fixtures, pero **no se importó**.
- El servidor de laboratorio fue iniciado en 127.0.0.1:18761. Comprobar su proceso antes de iniciar otro; el emulador accede mediante http://10.0.2.2:18761/rea0.m3u. No abre streams del proveedor.
- Las credenciales reales autorizadas se usaron una vez en el host. No introducirlas en capturas públicas del recorrido.

## 1. Identidad del entorno, cuando esté disponible

En PowerShell:

~~~powershell
$reaAdb = 'C:\Users\HFRC\AppData\Local\Android\Sdk\platform-tools\adb.exe'
& $reaAdb -s emulator-5568 emu avd name
& $reaAdb -s emulator-5568 shell getprop ro.product.cpu.abilist
& $reaAdb -s emulator-5568 shell getprop ro.build.version.sdk
& $reaAdb -s emulator-5568 shell pm path studio.scillarium.ottnavigator
~~~

Deben coincidir ott33, x86_64, API33 y el paquete original. Si cambian el APK, el dispositivo o la versión, iniciar otro alcance/manifest; no mezclar pruebas como si fueran de la misma sesión.

## 2. Lista local y recorrido

Comprobar las cuatro entradas y sus assets; corregir la entrada de radio a la sintaxis documentada type="radio" antes del ensayo de radio y generar nuevos hashes. Importar la URL local mediante la interfaz del original. No usar un ACTION_VIEW HTTP inventado: el manifest inspeccionado declara el esquema studio.scillarium.ottnavigator, no un contrato M3U HTTP/file/content.

Recorrer las 12 secciones y cada subpágina accesible, incluyendo scrolls. Registrar perfil, modo y restricciones de licencia. Una sección oculta o condicionada no es AUSENTE. Mantener page_id al hacer scroll y aumentar viewport; usar otro page_id para una página o diálogo distinto.

El collector portable no fue ejecutado con UI en este corte: se verificaron sintaxis y --help. El recorrido previo utilizó las versiones registradas por hash en cada captura. Tras comprobar la pantalla actual y estando reservado el AVD, la captura sin acciones se ejecuta así, usando identificadores nuevos:

~~~powershell
python -X utf8 tools/capture_1761.py proveedor anadir 02_estado --repo . --adb $reaAdb --serial emulator-5568 --avd ott33 --scope settings
~~~

Elegir sección/page_id según la ruta real; el ejemplo no prueba que el emulador siga en esa página. El collector conserva PNG, XML de ruta única, hashes, paquete y comandos. No pasar credenciales reales a --text ni capturar formularios rellenados con datos privados.

## 3. Reconciliación y tests

Regenerar con los comandos de tools/REA-CAPTURE.md. Revisar cada elemento nuevo en docs/rea-review.json antes de cerrar su clasificación. Mantener separados páginas, nodos brutos, controles catalogados, navegación y claves. No forzar 275.

Una prueba de presencia por fila comprueba su evidencia; además hacen falta pruebas del efecto que se pretende afirmar, de sus defaults y de los mapeos a claves. Conservar FeatureInventoryTest y todos los tests existentes.

## 4. Criterio pendiente de cierre

Completar cobertura de las 12 secciones/subpáginas, resolver los enlaces control↔clave con evidencia, completar los nueve grupos del delta y sus pruebas runtime, y actualizar STATE con comandos/resultados de la misma sesión. Login/persistencia en app, HTTPS y térmica mantienen UNKNOWN hasta medirse. Certificados: 0/3. No avanzar a fase 1 mientras REA-0 esté abierto.

Incidente que debe respetar cualquier informe continuo: reinicio de ott33 a 02:49:56 Bogotá / 07:49:56 UTC del 2026-12-11 antes de conocer el uso concurrente.
