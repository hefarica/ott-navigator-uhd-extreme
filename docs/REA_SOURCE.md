# REA_SOURCE — APK oficial 1.7.6.1

Corte: 2026-12-11, America/Bogota. Esta ficha identifica el binario de referencia. La certificación funcional y el gate REA-0 se evalúan por separado.

## Origen y firma

Distribución del editor: https://faq.ott-nav.com/about/downloads. Descarga utilizada: https://app.ott-nav.com/dist/std/stable.apk, HTTP 200 por HTTPS. Se eligió el standalone oficial; no es un MOD y no se fusionó ni volvió a firmar. El APK permanece fuera de Git, en `C:\Users\HFRC\Downloads\UhdExtreme-REA-Source\official-standalone.apk`.

| Campo | Medición |
|---|---|
| Paquete | studio.scillarium.ottnavigator |
| versionName / versionCode | 1.7.6.1 / 26110708 |
| minSdk / targetSdk / compileSdk | 21 / 36 / 36 |
| Tamaño | 24.261.161 bytes |
| SHA-256 del APK | `407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570` |
| Certificado SHA-256 | `43d06afff0eb4c945eb3966d2900bb0c90dd1817fe62e00c9241b503cdb860df` |
| Certificado SHA-1 | `4b3479402f5b5467146818a91899c8c047fd0250` |
| Clave pública SHA-256 | `32a8899f3ea65d445736bf550d81b1ed89c849e8cc02e0506cb4d06d90977623` |
| Firmante | Uno; DN C=UK; RSA 2048 |
| apksigner verify --print-certs -v | exit 0; v1 y v2 válidas; v3/v3.1/v4/SourceStamp false |
| Actividad de inicio | studio.scillarium.ottnavigator.MainActivity |

La verificación se repitió a las 07:53:13 UTC (02:53:13 Bogotá) en esta sesión. Recibos íntegros: [compatibility-receipt.json](evidence/rea0/compatibility-receipt.json), [official-badging.txt](evidence/rea0/official-badging.txt) y [official-signature.txt](evidence/rea0/official-signature.txt). El verificador emite avisos sobre entradas META-INF no protegidas por la firma v1; la comprobación v2 termina correctamente. La comprobación criptográfica y el origen HTTPS quedan registrados; no se presenta el certificado como certificación independiente de identidad del editor.

## R0.2a — compatibilidad nativa, antes de instalar

Se enumeraron las entradas ZIP `lib/<abi>/*.so` con Python zipfile, equivalente a listar el ZIP y agrupar por ABI. Se conservan los nombres y resultados en el recibo anterior.

| ABI | Entradas .so |
|---|---:|
| arm64-v8a | 5 |
| armeabi-v7a | 5 |
| x86_64 | 5 |
| **Total** | **15** |

**Cinco basenames distintos**: `libapplovin-native-crash-reporter.so`, `libchelper.so`, `libffmpegJNI.so`, `librtmp-jni.so` y `libzstd-jni-1.5.7-4.so`.

Comparación solicitada: la inspección anterior de 1.6.9.4 de esta sesión registró **40 entradas / 10 basenames**, 74.121.056 bytes, SHA-256 `bd509c0cb24b32deaae19c311b5537f60d5eb4c853163829f625a13d997d6854`. El binario actual tiene **15 / 5**. La diferencia no demuestra por sí sola pérdida o presencia de motores: pueden existir cambios de empaquetado, dependencia o carga que requieren comprobación específica.

`aapt2 dump badging` declara las tres ABI y no declara splits. La instalación standalone terminó con `Success`; `pm path studio.scillarium.ottnavigator` devuelve únicamente `base.apk`. No hizo falta extraer, fusionar ni reconstruir splits.

**Decisión:** x86_64 está incluido, por lo que se utilizó AVD x86_64. No se activó el fallback al Xiaomi físico.

## Runtime de referencia

| Campo | Evidencia de sesión |
|---|---|
| AVD / serial | ott33 / emulator-5568 |
| Imagen | system-images;android-33;google_apis;x86_64 |
| Android / API | 13 / 33 |
| Modelo anunciado | sdk_gphone64_x86_64 |
| ABI consultada antes de instalar | ro.product.cpu.abilist = x86_64 |
| Perfil | pixel_c; pixel_tablet no figura en los perfiles del SDK instalado |
| Emulador | 37.3.10.0; WHPX utilizable |
| Instalación | adb -s emulator-5568 install -r -g official-standalone.apk → Success |
| Primer lanzamiento original | am start -W: Status ok, COLD, TotalTime 4190 ms |
| Alcance de ese tiempo | Tiempo de lanzamiento del APK original en el laboratorio; no es primer frame, PLAYING ni ensayo del port UHD Extreme |
| Locale solicitado | system_locales=es-ES y locales de app [es-ES]; la interfaz inicial siguió en inglés; tras reiniciar, la captura 09 confirma etiquetas en español |

La configuración inicial Pixel C 2560×1800 hizo que el emulador elevara automáticamente la RAM a 4096 MB. Se capturaron avisos ANR del sistema Android. Tras guardar la evidencia se reinició solo el AVD, sin solicitar wipe-data, con raster nativo 1280×900, densidad 160, RAM 2048 MB, dos núcleos, `-no-snapshot -gpu swiftshader_indirect -no-boot-anim`. El paquete original volvió a aparecer en `pm path` tras completar el arranque. Estas incidencias impiden atribuir estabilidad o rendimiento certificado al entorno.

Las capturas y sus XML deben pasar el verificador de pertenencia, hashes y volcado nuevo; una captura de otra aplicación o un XML anterior no mide los controles del original. Las incidencias se conservan aparte. Véanse [REA_RUNTIME_INCIDENTS.md](REA_RUNTIME_INCIDENTS.md) y [PAGES_1761.md](PAGES_1761.md).

## Datos estáticos y contadores separados

El APK contiene cuatro DEX. No se hallaron los descriptores históricos `Lcg/k4;` y `Ljc/a;`; el registro equivalente inspeccionado es `Lyy3;`. La extracción determinista produjo **285 claves distintas**, con valores estáticos, callbacks y condiciones registrados expresamente. No se fuerza el conteo esperado de 275. Ver [KEYS_1761.tsv](KEYS_1761.tsv) y el método/recibo del decoder.

[La tabla de etiquetas](LABELS_ES_EN.tsv) procede directamente de `resources.arsc`, evitando la alteración de caracteres de una tubería PowerShell. Tiene **1713 recursos**: 1616 pares default/es, 97 solo default y ninguno solo es. Su recibo y hash están en [labels-receipt.json](evidence/rea0/labels-receipt.json). La primera extracción textual fue preliminar y queda sustituida por esta.

Los tres contadores requeridos son **páginas observadas**, **controles visibles medidos por XML** y **claves estáticas**. Las etiquetas son un cuarto conjunto de datos auxiliar; ninguno de estos números sustituye a los demás.

## Alcance de pruebas de red

El usuario autorizó las credenciales del archivo local Provider IPTV.txt. Se ejecutó una sola petición de login desde el host: HTTP 200, auth=1, estado Active, active_cons=0, max_connections=1, sin abrir streams ni reintentar. El recibo saneado está en [xtream-host-access.json](evidence/rea0/xtream-host-access.json). Usuario, contraseña, URL autenticada y respuesta completa no se almacenan en Git.

Este resultado no verifica login/persistencia dentro de la app ni HTTPS. Está preparada una lista local de cuatro canales sintéticos, pero no se importó: el usuario confirmó otra prueba usando ott33 y se detuvieron las acciones ADB. El recorrido completo sigue pendiente.
