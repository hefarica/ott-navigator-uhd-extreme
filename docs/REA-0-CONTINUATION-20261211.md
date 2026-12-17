# REA-0 — continuación del 11 de diciembre de 2026

**Gate OPEN. 0/3 dispositivos certificados.** Esta entrega amplía la evidencia estática y prepara el recorrido del original. No añade páginas runtime ni acredita efectos, reproducción, arranque o certificación. Fecha de referencia: America/Bogota.

## Resultado y alcance

| Frente | Resultado medido | Límite |
|---|---|---|
| Extracción congelada | 285 claves únicas; 1.713 recursos de etiqueta | Sus archivos y hashes se conservan |
| Vínculos DEX v2 | 95 definiciones de ajuste, 94 claves únicas; 68 vínculos nuevos | No son 95 controles visibles; faltan contexto de página y PNG/XML |
| Revisión de vínculos | 95/95 cotejados con KEYS, LABELS y proof; 27/27 filas v1 conservadas | Revisión estática, sin ejecución de la app |
| Despacho de dos callbacks | 154 comprobaciones de tablas, offsets y correspondencia correctas | Solo los dos casos prioritarios; no es una revisión independiente de los 95 despachos |
| Capturador | 8/8 pruebas nuevas, 0 fallos; 65 archivos protegidos sin cambios | Subprocesos simulados; no prueba comportamiento del dispositivo |
| Fixtures locales | 4 canales y una biblioteca VOD separada; 47/47 referencias servidas por loopback con hash correcto | No importados ni reproducidos en OTT; clips finitos, no soak |
| Runtime conservado | 2 páginas; 17 elementos interactivos catalogados; 285 claves | Sigue pendiente el recorrido de las 12 secciones/subpáginas |

Los 17 elementos runtime se separan en 7 controles/acciones y 10 entradas de navegación. El XML contiene 20 nodos con flags interactivos; se excluyen dos encabezados deshabilitados y un `click_catcher`. Estos números proceden del inventario ya publicado, no de las definiciones estáticas añadidas aquí. Véanse [PAGES](PAGES_1761.md), [árbol](SETTINGS_TREE_1761.md) y [claves](KEYS_1761.tsv).

## 1. Vínculos estáticos acumulativos

El [informe v2](evidence/rea0/settings-bindings-report-v2.md), la [propuesta TSV](evidence/rea0/settings-bindings-proposal-v2.tsv), el [proof](evidence/rea0/settings-bindings-proof-v2.json) y el [recibo](evidence/rea0/settings-bindings-receipt-v2.json) amplían el análisis sin sustituir los cuatro archivos v1. De 103 definiciones candidatas se enlazan 95. `codec_exo_as` aparece en dos definiciones, por lo que hay 94 claves únicas.

Las ocho definiciones no resueltas son `ua`, `child-code`, `api-tqa`, `mdalng`, `mdalngsub`, `auto-sys-pip`, `ch-sort-fb` y `desc-all`. No se fuerza una asociación. Las claves fuera de este subconjunto tampoco se reclasifican como internas de toda la app.

Dos casos que requerían cerrar el flujo de etiqueta:

| Clave | Cadena de evidencia | Default estático |
|---|---|---|
| `codec_exo_amf` | Constructor `Lq4(21)` → campo de variante → selector → destino `0xc4` → recurso en `0xc6` → `getString` → sufijo literal ` (AmLogic)` | Condicional: `SDK_INT < 26 ? true : false` |
| `studio_cdc` | Constructor `Lab0(17)` → campo de variante → selector → destino `0x17f` → recurso → `getString` | `auto`, STRING |

El [suplemento de despacho](evidence/rea0/settings-bindings-dispatch-supplement-v2.json) contiene las dos tablas completas de 29 destinos y sus palabras crudas. Los desplazamientos son relativos al PC del switch y se expresan en unidades DEX de 16 bits. La [revisión independiente adicional](evidence/rea0/settings-bindings-dispatch-independent-review-20261211T203904Z.json) reconstruye la aritmética y el flujo de estos dos casos. La [revisión de las 95 filas](evidence/rea0/settings-bindings-independent-review-final-20261211T203146Z.json) coteja claves, campos, tipos, defaults, recursos, textos, sufijos y conservación de v1.

La [procedencia de ejecución](evidence/rea0/settings-bindings-execution-provenance-v2.json) registra scripts, dependencias, rutas, hashes y resultados. El generador terminó con exit 0 en 2,16 s; el comando de despacho, con exit 0 en 2,00 s. El inicio y fin absolutos del primer proceso no fueron expuestos y permanecen `null`: las marcas de escritura de las 15:26:47 de Bogotá no se convierten en horarios inventados de inicio/fin.

Los scripts auxiliares de ese análisis están en Source, fuera del repositorio, con rutas locales y dependencias declaradas. No se presentan como una herramienta portable. Una reproducción requiere una copia aislada, adaptar las rutas y registrar sus nuevos hashes; las salidas congeladas no se sobrescriben. El extractor solicitado [decode_k4.py](../tools/decode_k4.py) permanece intacto.

**Estos vínculos siguen siendo evidencia estática.** Los defaults observados en interfaz, la visibilidad y el efecto de los controles necesitan ejecución y capturas de la misma sesión. No se eleva ninguna fila a RUNTIME+STATIC solo con este análisis.

## 2. Captura con preservación de evidencia

Se integran [capture_1761.py](../tools/capture_1761.py), [rea_capture_io.py](../tools/rea_capture_io.py) y [test_capture_io.py](../tools/test_capture_io.py). El capturador comprueba valores privados antes de persistir el árbol previo o enviar input, rechaza un dump fallido o que no confirme la ruta solicitada, crea archivos sin sobrescribir evidencia existente y actualiza el manifest con sustitución atómica y un lock breve. Los recibos ocultan el argumento de `input text`.

El [recibo de integración](evidence/rea0/capture-io-integration.json) registra la ejecución en Windows a las 15:20:41–15:20:43 de Bogotá. El comando `python -B -X utf8 -m unittest -v test_capture_io.py`, desde `tools`, produjo **8 pruebas, 0 fallos, exit 0**. La suite duró 0,107 s. Se conservan stdout, stderr y los manifiestos de integridad antes/después en el mismo directorio de evidencia.

Las pruebas simulan los subprocesos: **no hubo ADB, UI, proveedor ni Gradle en esta integración**. Los hashes de 65 archivos protegidos coinciden antes y después. XML y PNG reciben tiempos separados porque no se obtienen atómicamente. El lock del manifest evita escrituras concurrentes de ese archivo; no reserva el AVD ni impide input de otro operador.

FeatureInventoryTest 14/14, las 33 pruebas previas de herramientas y las 17 pruebas de presencia conservan sus recibos de esta sesión. No se anuncian como reejecutadas en esta continuación. Las ocho pruebas se añaden; no reemplazan ni relajan las anteriores.

## 3. Bundle local de reproducción

Se publica el bundle sintético completo en [tools/fixtures/v2-20261211T203000Z](../tools/fixtures/v2-20261211T203000Z). Contiene **49 archivos y 1.645.191 bytes**, incluido su recibo. Sus 42 medios/manifiestos existentes se copiaron con validación de hashes; los 52 archivos de entrada se conservaron. No contiene un APK ni medios descargados del proveedor.

| Entrada | Contenido preparado | Lo que todavía no acredita |
|---|---|---|
| `rea0-v2.m3u` | Cuatro canales locales; radio, eventos, EPG y límite declarado de una conexión | Importación, clasificación, caducidad o exclusividad real en OTT |
| `vod.m3u` y `subs.srt` | Una entrada VOD y cuatro cues originales de subtítulos | Selección y renderizado de subtítulos |
| `hls_fmp4` | 12 s, seis segmentos y ENDLIST | Reproducción continua o soak |
| `ll_short` | 12 s, doce segmentos y ENDLIST | LL-HLS real; segmentos cortos por sí solos no lo demuestran |
| `dash/manifest.mpd` | Dos Periods de 16 s; total 32 s; medios locales con BaseURL relativo | Decodificación o transición entre Periods en OTT |
| `epg.xml` | Cuatro canales, trece programas sintéticos | Visibilidad o navegación de EPG |

Los atributos siguen el [formato publicado por OTT Navigator](https://faq.ott-nav.com/formats/m3u): radio usa `type="radio"`; los eventos usan `event-start`, `event-end` y `expires`; `vod_library` apunta a una biblioteca aparte y `sub-file` se aplica al VOD. `max-conn` declara un límite, no demuestra el comportamiento de las conexiones.

El [generador](../tools/make_fixtures_v2.py) registra origen, hashes, tiempo explícito y referencias. Para regenerarlo se requieren los assets y el recibo de entrada identificados; el bundle publicado sí incluye los medios necesarios para servirlo. La fecha base es `2026-12-11T20:30:00Z`: el evento comienza a las 20:00Z, termina a las 22:00Z y vence el 12 de diciembre a las 20:30Z. Si se ensaya después, conservar este bundle y generar uno nuevo con otra fecha, sin reescribir su evidencia.

La validación levantó un servidor efímero solo en `127.0.0.1:62375`, verificó **47 respuestas HTTP 200 con identidad de bytes** y lo cerró. No se inició un servidor permanente en 18761 ni se importó la lista en el emulador. Se conserva el [recibo del bundle](../tools/fixtures/v2-20261211T203000Z/receipt-v2.json).

Para el recorrido reservado, servir `tools/fixtures` como raíz permite la URL `http://10.0.2.2:18761/v2-20261211T203000Z/rea0-v2.m3u`. Con ott33 asignado a ChatGPT/root por USER_DIRECT, comprobar quién usa 18761 y verificar la identidad/estado del AVD; no terminar un proceso ajeno. Véanse [instrucciones del bundle](../tools/fixtures/README-REA0.md) y [reanudar REA](REA_RESUME.md). Son comandos de reanudación, no una ejecución ya realizada.

## 4. Coordinación y recursos observados

El usuario había confirmado otra prueba en ott33 y el corte offline se mantuvo en HANDOFF_REQUESTED, sin ACK de DeepSeek ni concesión de UI. Posteriormente confirmó «ya está todo listo, adelante»: **ott33 queda asignado a ChatGPT/root por USER_DIRECT para continuar REA-0**. Esta autorización directa sustituye la espera de traspaso y se registra con esa procedencia, sin fabricar un ACK. La publicación previa en repo/PR sigue sin acreditar por sí misma lectura o aceptación de DeepSeek. El estado de conexiones del proveedor permanece UNKNOWN; la concesión del AVD no demuestra su cierre.

El [sondeo del canal local](evidence/rea0/deepseek-channel-20261211T201922Z.json) respondió **HTTP 401** a las 15:19:22 de Bogotá. No se envió un prompt autenticado ni se accedió a archivos restringidos. La [medición del host](evidence/rea0/host-resource-summary-20261211.json), a las 15:18:48 de Bogotá, registró 1.405,9 MB de RAM libre de 16.107,9 MB y 10.670.170.112 bytes libres en C:. Es una medición puntual, no prueba causal de los descartes de vídeo.

La preparación offline no arrancó un segundo AVD sobre ese margen de RAM ni ejecutó inputs, instalaciones, reinicios, peticiones al proveedor o una segunda sesión. Esas mediciones describen el corte anterior; el recorrido autorizado posterior se documentará con sus propios recibos. La asignación de ott33 no comprende cambios en el Xiaomi, Fire TV, la TV principal ni los pins APE 689/692.

La [revisión e0→c74](coordination/SOAK-LIMITS-E0-C74.md) conserva los ensayos de la otra rama con su procedencia. Una entrada posterior en la repetición no explica causalmente los descartes de la sesión larga anterior. Faltan continuidad, correlación de contadores y denominador de frames; no se atribuye autoría del input ni se convierte thermal=NONE en medición térmica.

La [verificación de reanudación de las 17:47 de Bogotá](evidence/rea0/user-direct-preflight-20261211T224718Z.json) confirmó ott33/x86_64/API33, arranque del sistema completo y SHA-256 del APK instalado idéntico al original. La lista v2 volvió a responder HTTP 200 con su hash esperado. Se registró la reserva USER_DIRECT; esa comprobación fue de lectura y no cuenta como captura o efecto ejecutado.

## 5. Publicación y trabajo que falta

Esta ampliación pertenece a `rea0-audit-20261211`, con un único commit consolidado y padre `8d68e0982e1edc0b0abbda6551349c7ee441c274`. Se usa lease exacto al publicar y se verifica el SHA remoto. Se preservan el tag auditado, la rama de desarrollo y los bytes de la evidencia congelada. El APK oficial permanece fuera de Git. [STATE](STATE.md) y el [PR #1](https://github.com/hefarica/ott-navigator-uhd-extreme/pull/1) muestran el estado de publicación, separado del cierre del gate.

La reserva USER_DIRECT permite continuar. La identidad/ABI y el APK instalado ya se comprobaron en la reanudación. Falta recorrer las 12 secciones y sus subpáginas, medir cada página por XML, enlazar controles con claves y etiquetas con procedencia por fila, ejecutar las pruebas de efecto por función y completar el delta runtime. HTTPS del panel, login/persistencia en app y térmica continúan UNKNOWN. Las fases 1–7 y la certificación no se aceptan con estos resultados estáticos.
