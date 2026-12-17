# Evidencia estática adicional de DELTA — 1.7.6.1

Fecha de sesión: 2026-12-11. APK oficial standalone, SHA-256 `407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570`.

**7 grupos con presencia estática, 2 no concluyentes, 0 verificaciones runtime y 0 ausencias demostradas.** Este documento no demuestra por sí mismo una diferencia frente al binario 1.6.9.4.

La evidencia estructurada está en [delta-static.json](evidence/rea0/delta-static.json); SHA-256 `79f73f1c6237bc79040c5d388dd86dc43fd795a45a40c956ebc62e8055598e2b`. Incluye hashes DEX, nombres de métodos, PC hexadecimales en unidades de 16 bits e instrucciones obtenidas con `dexdump -d` de SDK 36.0.0. Las búsquedas candidatas se contrastaron con instrucciones del desensamblador antes de incorporarlas.

| Grupo | Resultado estático | Evidencia | Límite |
|---|---|---|---|
| radio | PRESENTE_SIN_PROBAR | `resources.radio` | Etiqueta de recurso; sintonía y reproducción no ejecutadas. |
| sports_center | PRESENTE_SIN_PROBAR | `resources.sports`, `resources.sports_description` | Recursos de menú y descripción; carga/acciones del centro no ejecutadas. |
| audio_screen_off | PRESENTE_SIN_PROBAR | `resources.screen_off_audio` | Etiqueta de ajuste; continuidad de audio con pantalla apagada no ejecutada. |
| event_start_end_expires | PRESENTE_SIN_PROBAR | `events_enum`, `events_json` | Campos registrados y reconocidos en parser; no prueba aplicación temporal o caducidad en runtime. |
| playlist_subtitles | PRESENTE_SIN_PROBAR | `subfile_enum`, `subfile_dispatch`, `subfile_parser` | #EXTVLCOPT:sub-file es reconocido y almacenado; descarga/renderizado/sincronización del subtítulo no ejecutados. |
| afr_59_94 | PRESENTE_SIN_PROBAR | `resources.afr_fractional` | Recurso del ajuste de equivalencia de frecuencias fraccionales; cambio HDMI/59,94 medido no ejecutado. |
| vlc_3_7_7 | NO_CONCLUYENTE | `vlc_url_binding`, `vlc_decoded_helpers`, `vlc_system_load_library`, `vlc_version_literal_search` | Endpoint externo y carga de bibliotecas presentes. No se demuestra versión 3.7.7 ni descarga satisfactoria ni decodificación. No clasificar AUSENTE por carecer del literal. |
| dash_multi_period | PRESENTE_SIN_PROBAR | `dash_parser_1`, `dash_parser_2` | Dos parsers acumulan Period en lista y vuelven al bucle MPD. No se demuestra que sean el camino seleccionado ni transición/reproducción de fixture con >=2 Period. |
| ottnav_account_huawei | NO_CONCLUYENTE | `huawei_account_types` | El APK standalone contiene SDK Huawei Account, también utilizable por publicidad. No hay evidencia suficiente de enlace de cuenta OTT en variante Huawei. |

## Evidencia específica de parsers

- `Le92$b.<clinit>` registra `event-start`, `event-end` y `expires` en PC `032d`, `0340`, `0353`. `Lh10.invoke` reconoce `event_start`, `event_end`, `expires` y los almacena en los mismos campos del enum mediante un mapa.
- `Le92.a` deriva `#EXTVLCOPT:` a `Le92.c`; este compara `sub-file` en PC `0082`, selecciona `Le92$b.E` (`SUB_FILE`) en `008d` y escribe el valor en `EnumMap.put` en `0093`. Esto prueba reconocimiento de la sintaxis, no subtítulos visibles.
- `Lak2.g` reconoce `Period` en `00c7`, agrega el objeto a una lista en `0553` y, si aún no termina `MPD`, vuelve al bucle en `05cf`. `Lyw0.m` contiene otro camino con `Period` en `022b`, `ArrayList.add` en `10de` y comprobación de cierre MPD en `111b–1121`. La transición audiovisual entre períodos requiere un fixture runtime.

## VLC: ruta externa presente, versión pendiente

`Lih0.a(0)` se decodifica de forma determinista a `https://raw.githubusercontent.com/ottnav/ott-nav-vlc/master`. `Lpq4.<clinit>` invoca ese helper y guarda el valor en `Lpq4.e`. Los helpers `Ljw0.a(2)` y `Lbp0.a(2)` contienen `libvlcjni.so` y `vlcjni`; `Lpq4` contiene un bucle real que llama a `System.loadLibrary`.

El APK inspeccionado no empaqueta `libvlcjni.so`. El barrido de 4 tablas DEX, 497 helpers (2482 cadenas, 0 fallos) y cadenas ASCII de las 15 bibliotecas `.so` no encontró el literal `3.7.7`. Esa ausencia no demuestra que la capacidad no exista: la ruta externa configurada no fija aquí un artefacto/versionado verificable y no se trazó ni ejecutó una descarga. No se descargaron dependencias ni se probó decodificación VLC en esta tarea.

## Cuenta Huawei

Los tipos Huawei Account encontrados son evidencia de SDK empaquetado. No demuestran una integración de cuenta OTT ni la variante Huawei citada en el delta. Se mantiene no concluyente hasta obtener el contrato concreto y ejecutarlo.

## Reproducción del análisis

Fuente externa al repositorio: `C:\Users\HFRC\Downloads\UhdExtreme-REA-Source\official-standalone.apk`. No se añadió el APK al repositorio. El JSON conserva hashes de los cuatro DEX y de cada volcado seleccionado, además del script y recibo del barrido. Para reproducir las instrucciones, extraer el DEX indicado del mismo APK y ejecutar `dexdump.exe -d <classesN.dex>`; buscar el método y PC registrados. La transformación de helpers se documenta en [KEYS_METHOD_1761.md](KEYS_METHOD_1761.md).

Las etiquetas proceden del TSV congelado [LABELS_ES_EN.tsv](LABELS_ES_EN.tsv), no de OCR ni de estimación visual. Se preservan 1713 recursos: 1616 configuraciones default+es, 97 solo default, 0 solo es. Una cadena default vacía cuenta como configuración presente.

## Contrato del manifest para importación

`MainActivity` está exportada y declara `ACTION_VIEW`, `DEFAULT` y `BROWSABLE` con esquema `studio.scillarium.ottnavigator`. No declara en ese filtro HTTP/file/content ni MIME M3U. El manifest no proporciona un extra o URI concreto de importación; no se inventó ni ejecutó ninguno. Este hallazgo no cambia el recorrido runtime pendiente.
