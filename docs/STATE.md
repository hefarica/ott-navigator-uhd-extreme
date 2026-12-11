# STATE — estado real de las puertas G0–G7

## Autorización DS-06 — corte operativo

DeepSeek tiene la reserva exclusiva de ott33/emulator-5568 y puede iniciar una prueba visual acotada tras preflight de identidad/aislamiento del proveedor. ACK DS-01 verificado; ACK DS-06 aún no recibido. El registro operativo absoluto prevalece sobre instantáneas Git. Candidato DS-05 bytes 2.516.487, SHA256 632DFE4FBC56204B508176B30C6E9FB08477F8C9A3EC82ECA93CA88723814C27, firma v1/v2 y cert e1885ea2…c9d4029 verificados por coordinador. 116 tests base reportados por agente; sin ejecución visual ni certificación. El informe anterior de 112 corresponde a otro build. Captura autorizada, NOT_RUN al corte. [Orden DS-06](coordination/DEEPSEEK-DS06-ORDEN.md). REA-0 OPEN, 0/3, no proveedor, sin fases 1–7. Los 37 pares, 16 rutas y 147 pruebas de presencia publicados siguen vigentes; 2/12 secciones visitadas parcialmente.

## Actualización de publicación DS-04/DS-05

**REA-0 OPEN · 0/3 certificados.** 37 pares, 16 rutas de ajustes (incluye índice), 23 viewports, 2/12 secciones visitadas parcialmente, 147/147 tests de presencia; 125 filas genéricas pendientes de clasificación. 285 claves, 1713 etiquetas. Mapeo control-clave y efectos pendientes. DS-05: propuesta offline reportada 112/112 por variante, 38 tags, activos independientes; APK no ejecutado/validado por el coordinador. ACK DS-04 PENDIENTE; DeepSeek conserva ott33, proveedor UNKNOWN. Ver [publicación y límites](coordination/DS04-DS05-PUBLICATION.md). El resto de cortes son históricos. No se certifica ningún APK del nuevo checkpoint.

## Corte posterior DS-04 (11 dic 2026 Bogotá)

**REA-0 OPEN · 0/3 certificados.** Este corte sustituye los contadores y reservas de los cortes históricos siguientes: 37 pares comprobados por hash; 23 vistas de ajustes; 16 rutas incl. índice; 2 de 12 secciones principales visitadas parcialmente; 256 observaciones interactivas XML y 160–174 grupos por página sumados. 147 filas provisionales de presencia, 147/147 tests (0 fallos/errores/omisiones), 125 tipos genéricos pendientes; 17 IDs anteriores preservados. Claves 285, etiquetas 1713; mapeos control-clave acreditados 0. Efectos y persistencia no certificados. Los 3 IDs de viewport setup repetidos se corrigieron sin cambiar capturas; manifest previo preservado. DS-01 recibido, ott33 reservado a DeepSeek, ACK DS-04 pendiente; proveedor UNKNOWN, sin nuevas aperturas. Home e2f2166 presente en desarrollo 24eadac; patch selectivo comprobado, no promovido. [Revisión DS-04](coordination/DS04-REVIEW-20261211.md) y [recibos](evidence/rea0/handoff-20261211/). Los resultados siguientes son históricos; no repetir sus conteos ni transferir su PASS al nuevo corte.


## Corte vigente de REA-0 — 2026-12-11, America/Bogota

**REA-0: OPEN. Dispositivos certificados: 0/3.** Este es un checkpoint de evidencia parcial. No inicia ni acepta las fases 1–7. Las secciones históricas posteriores conservan sus recibos, pero sus expresiones «HEAD», «hoy» y «esta sesión» pertenecen al corte original y no trasladan sus PASS al árbol actual.

### Identidad, publicación y alcance

| Elemento | Estado vigente y evidencia |
|---|---|
| Congelación | Tag remoto audit-2026-12-11 → 35093d42b30f22fd2ae487b97dea58c0a891cab8. Master histórico: c201102aeb12dca461905f0478b30a0b0b69f954. |
| Push | **RESUELTO.** Git/gh autenticados publicaron rea0-audit-20261211. Último SHA publicado confirmado antes de esta enmienda: c60d3e1ee8c909906df255ba989bf18eb1994ea7. Padre fijo 8d68e0982e1edc0b0abbda6551349c7ee441c274; un commit, mensaje «docs(state): checkpoint fase 0». [PR #1](https://github.com/hefarica/ott-navigator-uhd-extreme/pull/1) OPEN/DRAFT. |
| Permisos | GET repositorio: push=true; GET fix/playback: protected=false. El 403 del conector es histórico; no se atribuye a branch protection ni exige inventar un PAT. |
| Resultado de publicación | Push inicial exit 0 y readback remoto en §15. La enmienda conserva un solo commit y usa lease exacto del SHA anterior. Su SHA se confirma por ref/PR fuera de este mismo commit, que no puede contener su propio hash. Véase [recibo previo](evidence/rea0/github-prepublish.json). |
| Desarrollo concurrente | Último GET de esta continuación: fix/playback=c74a93d3e3dd2b4212530f517d196a9cc44ed7ba. Ese árbol y sus builds son ajenos al checkpoint sobre 8d68e098; no se sustituyen ni certifican desde esta auditoría. |
| APK propio | La release firmada b7f9d54 es histórica, no del HEAD auditado. Los hashes t55 251303… / FD07… se atribuyen documentalmente a fuente fd7b24b…, ficha aaeef90…. No se revalidaron esos binarios aquí ni se firmó una release del checkpoint. [Reconciliación QA](QA_RECONCILIATION_20261211.md). |
| CI histórico confirmado | Run 48736116655 success sobre 7db47bdd84e160edc589dae07b81921e15b4fe8c; suites enumeradas y base debug. No acredita release/firma, REA, dispositivos ni este commit. |
| APK oficial REA | 1.7.6.1 / 26110708, 24.261.161 bytes, SHA-256 407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570; apksigner exit 0. Standalone oficial, fuera de Git. [REA_SOURCE.md](REA_SOURCE.md). |
| Compatibilidad | APK: arm64-v8a, armeabi-v7a, x86_64; 15 .so / 5 basenames frente a 40 / 10 del antecedente 1.6.9.4. AVD ott33 / emulator-5568, API33, ABI x86_64 comprobada antes de instalar. Sin split ausente observado. |
| Host HTTP, esta sesión | Una petición, HTTP 200, auth=1, Active, active_cons=0, max_connections=1, 938 ms, **0 aperturas de stream**. Datos sensibles omitidos del [recibo](evidence/rea0/xtream-host-access.json). No prueba autenticación en app. |
| HTTPS del panel | **UNKNOWN**: falta handshake TLS/certificado medidos. CONNECT_FAILED no demuestra por sí solo ausencia de listener. |
| Login / persistencia en app | **UNKNOWN / UNKNOWN**. Una respuesta HTTP desde el host no acredita esos comportamientos. |
| Térmica / certificación | **UNKNOWN / 0 de 3 dispositivos**. No se sustituye UNKNOWN por NONE. Un emulador de referencia no certifica Xiaomi, Fire TV ni genérico. |

### Gate REA-0 por requisito

| Paso | Resultado de esta sesión | Estado |
|---|---|---|
| R0.2a compatibilidad y firma | ZIP, badging, 3 ABI, firma válida, instalación standalone y pm path base.apk; [recibo](evidence/rea0/compatibility-receipt.json). | PASS limitado a identidad/compatibilidad |
| R0.2b páginas | **2 páginas/rutas observadas**, 2 viewports de ajustes; **20 nodos** con flags clicables/checkables. No son 12 secciones recorridas. [PAGES_1761.md](PAGES_1761.md). | PARCIAL |
| R0.3 claves deterministas | **285 campos y 285 claves únicas** de Lyy3; Lcg/k4 y Ljc/a no existen en este APK. XOR/tablas/asset, defaults y tipos documentados; 3245 contrastes independientes. [KEYS_METHOD_1761.md](KEYS_METHOD_1761.md), [KEYS_1761.tsv](KEYS_1761.tsv). | PASS de extracción |
| R0.4 etiquetas | **1713 recursos**, 1616 pares default/es, 97 solo default y 0 solo es; extracción de resources.arsc. [LABELS_ES_EN.tsv](LABELS_ES_EN.tsv). | PASS de extracción |
| R0.5 reconciliación | **17 elementos interactivos catalogados = 7 controles/acciones + 10 menús/navegación**. Los otros 3 nodos brutos son 2 encabezados deshabilitados y 1 click_catcher. Procedencia y PNG/XML por fila en [SETTINGS_TREE_1761.md](SETTINGS_TREE_1761.md). | PARCIAL |
| R0.6 delta | 9 grupos: 7 PRESENTE_SIN_PROBAR, 2 NO_CONCLUYENTE provisionales (VLC 3.7.7 y cuenta OTT/Huawei), 0 VERIFICADO, 0 AUSENTE demostrado. [DELTA_1694_1761.md](DELTA_1694_1761.md). | PARCIAL |
| R0.7 tests | FeatureInventoryTest **14/14** conservado; herramientas XML/reconciliación **33/33**; inventario observado **17/17 pruebas de presencia**, con sus recibos previos de esta sesión. Se añaden **8/8 pruebas del capturador** ejecutadas en esta continuación. No son pruebas de efecto ni cobertura de funciones aún no recorridas. [Recibo previo](evidence/rea0/test-tools-final-receipt.json), [recibo nuevo](evidence/rea0/capture-io-integration.json). | PARCIAL para el gate integral |

**Tres contadores separados: 2 páginas · 17 elementos interactivos catalogados (20 nodos brutos) · 285 claves.** No se llama 275 ni 285 al número de controles. El inventario conserva las observaciones de navegación por página, no afirma 17 funciones globales distintas.

No existe aún un enlace probado entre control runtime y clave: las 17 filas interactivas son SIN_CLAVE y las 285 claves figuran INTERNA **solo en el alcance de estas dos páginas**, con motivo explícito en [keys-reconciliation.tsv](keys-reconciliation.tsv). No se afirma que sean internas en toda la app. Los defaults de interfaz y sus efectos permanecen UNKNOWN; «Sin definir» y «v2» son valores observados, no defaults demostrados. Los inventarios históricos del prototipo se conservan en [FEATURE_INVENTORY_PROTOTYPE.md](FEATURE_INVENTORY_PROTOTYPE.md) y [SETTINGS_TREE_PROTOTYPE.md](SETTINGS_TREE_PROTOTYPE.md).

### Coordinación con DeepSeek — REA0-COORD-20261211-01

El usuario asignó expresamente a ChatGPT/root la coordinación y pidió instrucciones desde el repositorio. [AGENTS.md](../AGENTS.md) y [la solicitud concreta](coordination/DEEPSEEK-REQUEST.md) asignan a DeepSeek DS-01 (acuse/traspaso), DS-02 (procedencia de evidencias) y DS-03 (pruebas funcionales offline). No se atribuye recepción a DeepSeek por publicar estos archivos.

**Estado autorizado para esta reanudación: ott33 asignado a ChatGPT/root por USER_DIRECT.** El usuario confirmó «ya está todo listo, adelante». Esta concesión directa sustituye la espera de traspaso para el recorrido REA-0; no se registra como ACK de DeepSeek. El estado anterior HANDOFF_REQUESTED y la ausencia de acuse se conservan como historia. La autorización no demuestra el cierre de conexiones del proveedor: ese estado continúa UNKNOWN y su máximo sigue siendo una conexión. El [registro de recursos](coordination/RESOURCE-LEASES.json) es cooperativo, no un bloqueo técnico. La copia operativa se mantiene en `C:\Users\HFRC\Downloads\UhdExtreme-Coordinacion\RESOURCE-LEASES.json`. El acuse real se registrará como evidencia posterior, nunca se rellena la plantilla como si hubiera respondido el otro agente.

Comprobación de continuación a las 06:34:01 de Bogotá / 11:34:01 UTC: ott33 / emulator-5568 online, API33, x86_64, original 1.7.6.1 instalado y UHD Extreme en primer plano. Fue solo lectura; no se lanzaron actividades, inputs, instalaciones, reinicios ni conexiones al proveedor. El archivo externo `continue-20261211T113401Z.json` conserva el recibo. No se añade esta pantalla del port al conteo del original.

El canal DSH actual de DeepSeek escucha localmente en 3080. La autenticación de ese proceso no está disponible en las raíces de archivos autorizadas a esta sesión; no se consultaron archivos restringidos ni se envió un prompt autenticado. La entrega por repositorio/PR y su SHA se verifican por lectura remota; eso no equivale a un acuse del agente.

### Revisión de continuación — 10:56 de Bogotá

La carpeta compartida seguía sin `ACK-DEEPSEEK.json` y sin entregas de DeepSeek; GitHub tampoco tenía respuesta al mensaje de coordinación. **En ese corte se mantenían HANDOFF_REQUESTED sin concesión de UI y proveedor UNKNOWN.** La comprobación de estado no utilizó ADB ni abrió conexiones del proveedor.

La rama de desarrollo publicó el ensayo largo en `e0c8a75f712956eb17d9855baeb25aede31d82f3`. La [revisión del coordinador](coordination/SOAK-REVIEW-20261211.md) distingue el informe de 3 h 49 min de sus recibos: CSV con 11 muestras, 113,509 min entre primera y última, un hueco máximo de 56,646 min, buffer observado 8.777–31.510 ms y RSS 141–156 MB. CSV final, informe y XML contienen cortes de contadores distintos (12.654, 12.819 y 13.219) que requieren correlación. Falta el denominador medido; no se acepta porcentaje ni continuidad/crash/ANR por inferencia. El campo bruto térmico NONE se mantiene como **UNKNOWN** para la auditoría. Esta evidencia corresponde a otro árbol y no cierra REA-0 ni certifica dispositivos.

Se preservan los recibos de preparaciones anteriores con sus fechas y hashes originales; sus huellas de README/STATE/.gitattributes describen esas preparaciones, no las revisiones documentales posteriores. Los bytes originales de XML/PNG/TSV y las claves/etiquetas congeladas no se modifican.

### Vínculos estáticos adicionales, sin elevar el conteo runtime

[Informe de vínculos](evidence/rea0/settings-bindings-report.md): 27 definiciones de ajuste vinculadas a 26 claves únicas mediante flujo DEX de argumentos, máscaras y callbacks de etiqueta; la clave `codec_exo_as` aparece en dos definiciones. Se conservan [TSV](evidence/rea0/settings-bindings-proposal.tsv), [prueba](evidence/rea0/settings-bindings-proof.json) y [recibo](evidence/rea0/settings-bindings-receipt.json). **0 controles runtime adicionales, 0 efectos verificados por este análisis.** Hace falta el contexto de página y PNG/XML para convertir un vínculo en RUNTIME+STATIC. Las 285 claves y sus hashes no cambian; los defaults dinámicos/condicionales permanecen como tales.

### Continuación de la tarde — trabajo offline y recursos

La ampliación estática acumulativa [v2](evidence/rea0/settings-bindings-report-v2.md) contiene **95 definiciones vinculadas a 94 claves únicas**, con 68 vínculos nuevos y los 27 anteriores reproducidos sin cambiar sus IDs. Ocho definiciones quedan sin resolver; no se fuerzan asociaciones ni se elevan a RUNTIME+STATIC. **No añade páginas, controles visibles ni efectos ejecutados.** Se preservan los archivos v1, las 285 claves y las 1.713 etiquetas originales.

La revisión independiente contrastó las 95 filas con KEYS/LABELS congelados, incluidos campos, defaults, tipos, recursos y sufijos, y confirmó la conservación de los 27 IDs anteriores. El suplemento y su recibo adicional comprueban las tablas de despacho y la selección de variantes **solo para `codec_exo_amf` y `studio_cdc`**. Esa comprobación de dos casos no equivale a validar independientemente el despacho de los 95 vínculos ni acredita visibilidad o efecto runtime.

El capturador incorpora protección de archivos, rechazo de XML cuyo dump no confirma la ruta nueva, protección de valores privados antes de escribir y actualización atómica del manifest. Las **8 pruebas nuevas offline pasaron**, con subprocess simulado y exit 0. Se verificaron 65 archivos protegidos sin cambios. Este lock protege la escritura del manifest; no reserva el emulador. La evidencia anterior conserva el hash del collector con el que fue producida. Ver [recibo de integración](evidence/rea0/capture-io-integration.json).

En el corte offline anterior a la concesión USER_DIRECT, ott33 permanecía HANDOFF_REQUESTED y no se había recibido ACK ni entrega en los canales acordados. La consulta normal del canal local DeepSeek a las 15:19 de Bogotá devolvió **HTTP 401**; no se envió un prompt directo. La lectura del host a las 15:18:48 encontró **1.405,9 MB libres de 16.107,9 MB de RAM** y 10.670.170.112 bytes libres en C:. Son mediciones de ese instante, no una prueba de causa de frames perdidos. Durante ese tramo offline no se arrancó un segundo AVD ni se usaron ADB/proveedor.

La [revisión de la nueva evidencia concurrente](coordination/SOAK-LIMITS-E0-C74.md) conserva como indeterminada la tasa de descartes por falta de denominador. Las acciones registradas en una repetición posterior no explican causalmente los descartes de la sesión anterior. Térmica sigue UNKNOWN. Los detalles de los fixtures preparados y de la validación offline están en [la continuación REA-0](REA-0-CONTINUATION-20261211.md).

### Verificación de la reserva directa — 17:47 de Bogotá

El usuario confirmó «ya está todo listo, adelante». La [comprobación de reanudación](evidence/rea0/user-direct-preflight-20261211T224718Z.json) verificó ott33, boot completo, ABI x86_64, API33 y el SHA-256 del APK instalado `407d4cbb…`, idéntico al original auditado. El paquete original no tenía proceso vivo y el port tenía PID 14679; todavía no se habían enviado inputs. La lista v2 respondió HTTP 200 desde loopback con su hash esperado. La reserva operativa se registró como RESERVED/ChatGPT-root, base USER_DIRECT; ACK de DeepSeek permanece false y proveedor UNKNOWN.

### Pausa anterior y reanudación autorizada

El usuario había confirmado que **otra prueba utilizaba ott33**, por lo que se detuvieron las acciones ADB de este recorrido. Posteriormente concedió el recurso a ChatGPT/root mediante USER_DIRECT. Al corte de la preparación offline, la lista local de cuatro canales sintéticos estaba preparada, **sin importación acreditada**; los recibos posteriores del recorrido actualizarán ese estado. Las seis incidencias de ANR del sistema o de otra aplicación quedan fuera del conteo del original.

Antes de conocer la concurrencia se reinició el AVD a las **02:49:56 de Bogotá / 07:49:56 UTC**. Cualquier ensayo continuo que atravesara ese instante debe registrarse como interrumpido. El original quedó instalado; no se tocó un dispositivo físico ni el pin APE 689/692. [Incidencias y evidencia](REA_RUNTIME_INCIDENTS.md).

Con la asignación USER_DIRECT vigente: verificar identidad/ABI y estado actual de ott33, cargar la lista local, recorrer las 12 secciones y subpáginas reales, obtener PNG/XML nuevos, revisar los mapeos, ejecutar efectos por función y completar el delta. [Procedimiento y comandos](REA_RESUME.md). **El gate sigue abierto; las comprobaciones estáticas no aprueban arranque, reproducción, 2 h, zapping ni térmica.**

### Integridad de bytes al publicar

La comprobación de los objetos Git del primer envío consolidado (4fe3e93) detectó normalización CRLF/LF por core.autocrlf=true en algunos recibos. El checkpoint incorpora .gitattributes, limitado a sus archivos de auditoría, para conservar los bytes originales y sus SHA-256. Se contrasta cada blob preparado con el archivo medido antes de enmendar/publicar; no se reescriben las salidas de los comandos para hacerlas coincidir artificialmente.

### Archivo histórico de G0–G7 y checkpoints anteriores

El contenido siguiente se conserva como historia de sus respectivos cortes. Ante discrepancias, prevalecen esta cabecera, los hashes de los recibos enlazados y el alcance explícito de cada ejecución. No reinterpretar declaraciones antiguas de «sin CI», «unsigned», «MISMATCH», «código sin cambios» o «sin AVD» como estado vigente.

Fecha: **2026-12-10 (America/Bogota); actualizado 2026-12-11 con G3-retry (t51)**. Ámbito: rama `fix/playback` del repositorio
`hefarica/ott-navigator-uhd-extreme`, checkout local
`C:\Users\HFRC\Documents\Craft Anything\ott-navigator-1-6-9-4-1\app\port`.

Regla de este documento: solo se presenta como hecho lo comprobado con un comando de esta
sesión o citado con su evidencia. Lo demás se marca **sin verificar en esta sesión** o
**PENDIENTE/INDETERMINADA**. **No se reclama ningún PASS de dispositivo.**

## 1. Repositorio, rama y commits

| dato | valor | evidencia |
|---|---|---|
| remoto | `origin` → `https://github.com/hefarica/ott-navigator-uhd-extreme.git` | `git remote -v` (esta sesión) |
| rama de trabajo | `fix/playback` | `git rev-parse --abbrev-ref HEAD` (esta sesión) |
| HEAD al empezar G1-b | `3e1e17b0fed82946b4bba912892d48a03a7395c1` (`g1: clean flavor/abi build evidence`) | `git log` / `git rev-parse HEAD` (esta sesión) |
| `origin/fix/playback` al empezar G1-b | mismo `3e1e17b` (sin ahead/behind) | `git status -sb` + `git ls-remote --heads origin fix/playback` (esta sesión) |
| base estable | `master` = `c201102aeb12dca461905f0478b30a0b0b69f954` | [ACCESS.md](ACCESS.md) §1 y `docs/AUDIT.md` |
| G0 (acceso + auditoría) | `5f008bee421fe58b59b4b952447491db363848a1` | [ACCESS.md](ACCESS.md) §4, [AUDIT.md](AUDIT.md) §8 |
| G3 host login probe (documento) | `2c200b6` (`g3: host login probe http/https`) | `git log --oneline` (esta sesión) |
| G3 retry post-cooldown (t51) | `g3: post-cooldown host retry` (hash en el reporte de t51) | `git log --oneline` + [G3_LOGIN_HOST.md](G3_LOGIN_HOST.md) apéndice 2026-12-11 |
| G1 build limpio (t43) | `3e1e17b` (`g1: clean flavor/abi build evidence`) | `git log` (esta sesión) + [BUILD.md](BUILD.md) append t43 |
| G2 startup gate (intento 1) | `d32ffdc` (`g2: startup gate evidence`) | `git log` (esta sesión) + [G2_STARTUP.md](G2_STARTUP.md) |
| G7-a firma y distribución (t48) | `g7a: signed release and adb install script` (hash en el reporte de t48) | `docs/SIGNING.md`, `docs/devices/evidence/logs/g7a-*` |
| commit de esta entrega (G1-b) | `g1: truthful README, STATE and secret ignores` (hash en el reporte de t45) | commit de docs sobre `d32ffdc` |

Comprobado en esta sesión: `git diff --name-only c201102..HEAD` **no contiene ningún fichero
`.kt`/`.kts`/`.gradle`/`.xml`**; el diff es solo documentación y logs de evidencia. El código
fuente del APK es, por tanto, el mismo `c201102` sobre el que se midió la matriz de tests de t33
(no re-ejecutada en G1-b; ver §4).

## 2. Tabla de puertas

| puerta | estado | evidencia / motivo |
|---|---|---|
| **G0** acceso + inventario | **HECHA** | Acceso HTTPS verificado y rama publicada; [ACCESS.md](ACCESS.md); auditoría real de 63 filas en [AUDIT.md](AUDIT.md) (51 FUNCIONAL, 6 STUB, 0 ROTO, 6 FALTA). Commit `5f008be`; aceptada por el Lead (AUDIT §8). |
| **G1** build limpio base+full × 3 ABI | **HECHA** (t43) | Build desde limpio real con `clean :app:assembleBaseDebug :app:assembleFullDebug`: exit 0, 4m51s, 257 tareas ejecutadas; 6 APK; `assembleBaseRelease` exit 0 y `check_apk_size` PASS; auditoría no-GMS exit 0. Evidencia: [BUILD.md](BUILD.md) append t43 + `docs/devices/evidence/logs/g1-*`. Artefactos y hashes re-verificados en esta sesión (§3). |
| **G2** acceso a dispositivo real (ADB) | **FAIL objetivo (target real corregido)** | **Ruling del Lead (2026-12-10):** el runtime `MiTV-AFMU1` (Xiaomi, Android 14 / API 34, `AMLS905X5M`, `armeabi-v7a`, 2 GB, `192.168.1.2:5555`) es el **target Xiaomi real corregido**; el brief API30/S905Y4 queda como dato histórico erróneo. Contrato de identidad actualizado en `scripts/device` (modelo normalizado). Cold start G2-bis en el target corregido: **4162 / 3760 / 4003 / 3840 / 3828 ms → 0/5 < 2,5 s**, sin crash/ANR; **G2 no es PASS** y t50 (app-engineer) lo optimiza. El antiguo MISMATCH de `docs/G2_STARTUP.md` se conserva como histórico. Evidencia: `docs/devices/xiaomi-real/g2bis-coldstart-20261210T142636.txt`, `docs/devices/evidence/preflight-20261210T142033.json`. |
| **G3** login real contra panel | **HOST HTTP PASS / HTTPS INDETERMINADA / APP INDETERMINADA** | Reintento post-cooldown 2026-12-11 (t51), 4 peticiones seriales + 1 TCP: login HTTP **200** `auth=1`, `max_connections` String `"1"`, formatos `m3u8/ts/rtmp`; **737** categorías; **26 525** canales; HTTPS :25463 sigue cerrado (TCP `CONNECT_FAILED` ~6,0 s) → INDETERMINADA; credenciales inválidas: HTTP **513** `application/json` cuerpo 0 B, NO `{"user_info":{"auth":0}}` (desviación del proveedor/CDN, sin 401/500). Autenticación en APP y persistencia de sesión tras reinicio: INDETERMINADAS (G2/dispositivo). Evidencia: [G3_LOGIN_HOST.md](G3_LOGIN_HOST.md) apéndice 2026-12-11 + commit `g3: post-cooldown host retry`. |
| **G4** primer frame en dispositivo | **INDETERMINADA / PARCIAL** | Target real corregido: primer `PLAYING` TS a ~21,5 s (buffer 15,1 s, `video/avc`, RSS 98–112 MB, dropped 0), sin crash/ANR; el soak de 10 min/HLS/zap **no se completó** porque el ADB del equipo se cayó (ping OK, 5555/43201 TIMEOUT, `adb devices` offline; 3 reintentos). Evidencia: [G4_DEVICE_BASELINE.md](G4_DEVICE_BASELINE.md), `docs/devices/xiaomi-real/`. 30 min/2 h/HLS sostenido siguen INDETERMINADOS. |
| **G5** zapping real (30 cambios) | **PENDIENTE** | `ZapModel` + `fixture-30` + `KeyMapping` tienen tests estáticos, pero los 30 cambios reales no se ejecutaron; además el zapping contra el panel real depende de G3 (AUDIT §5). |
| **G6** agresión de calidad / motores | **PENDIENTE / INDETERMINADA** | Existen shaders (43/0), LL (33/0), VVC probe (18/0), Lua (38/0) y selector de motores (19/0), pero: `:player:mpv` es placeholder y libmpv es UNAVAILABLE; shaders/LL/Lua no están cableados al player; VVC solo tiene probe/política (decode BLOCKED); Conviva real BLOCKED; no hay `.so` empaquetadas; no hay medición en dispositivo (RSS/térmica/dropped). Cualquier afirmación de “agresión” hoy sería teórica (AUDIT §4–§5). |
| **G7** release firmada / distribución | **PARCIAL (G7-a HECHA; G7 total PENDIENTE)** | `signingConfig.release` lee `app/port/keystore.properties` (git-ignored) y firma el release; keystore PKCS12/RSA-4096 **fuera del repo** (`%USERPROFILE%\.uhd\release.keystore`); 6 APK release firmados (base/full × 3 ABI) verificados con `apksigner verify --print-certs` (v1+v2, v3 no presente) y copiados a `app/port/dist/` (git-ignored); certificado SHA-256 `e1885ea2…c9d4029`. Instalador `scripts/install_adb.sh` + wrapper `.ps1`. Pendiente para cerrar G7: CI, QA_REPORT, instalación/verificación en dispositivo y publicación; **no hay PASS de dispositivo**. Evidencia: [SIGNING.md](SIGNING.md), `docs/devices/evidence/logs/g7a-*`. |

## 3. Build, flavours y artefactos (G1 / t43)

Comando real de t43 (wrapper serializado; `clean` limpia todos los subproyectos):

```
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks "clean :app:assembleBaseDebug :app:assembleFullDebug" -ExtraArguments "--console=plain"
-> exit 0, BUILD SUCCESSFUL in 4m 51s, 257 actionable tasks: 257 executed
```

- Flavours: `base` (sin `:player:mpv`, sin `:qoe:conviva`, sin NDK) y `full` (añade ambos).
- ABI splits: `arm64-v8a`, `armeabi-v7a`, `x86_64`; `universalApk=false` → 3 APK por variante.
- `minSdk 21`, `compileSdk/targetSdk 36`, `buildTools 36.0.0`; Gradle 8.11.1 / AGP 8.9.2 /
  Kotlin 2.1.20. `compileSdk = 36` está fijado en `app/build.gradle.kts:9` (verificado en esta
  sesión).
- `:app` EXISTE: `settings.gradle.kts:52` contiene `include(":app")` (verificado en esta sesión)
  y se compila en el build de G1.
- Las tres ABI de un flavour son byte-idénticas **hoy** porque el APK aún no empaqueta `.so`.

APK de t43 (hashes **recalculados en esta sesión** sobre los ficheros existentes; coinciden con
t43):

| flavour | ABI | bytes | sha256 |
|---|---|---|---|
| base debug | arm64-v8a (idéntico en las 3) | 11.883.928 | `1C2AF10E5E73F9800B7724AB024CEE9396B4029D7AE92FC08B5A2B5D59F5743C` |
| full debug | arm64-v8a (idéntico en las 3) | 11.893.303 | `C8BE73C05D8E706660B0967249C65C92A5ACAE6DA715CA69EED6204A6443E675` |
| base release | arm64-v8a (idéntico en las 3) | 2.067.468 | `9CFD645B7141D840E87909F0B5B3043BC59C044C1345AACBE7E50BC23558ED64` |

Rutas: `app/port/app/build/outputs/apk/{base,full}/debug/app-<flavour>-<abi>-debug.apk` y
`.../base/release/app-base-<abi>-release-unsigned.apk`.

Los hashes de la matriz `c201102` (12.226.789 B `C840DAEC…`; full 16.342.291 B `5119DA04…`;
release `17602121…`) son **históricos**: el build limpio de G1 produjo otros bytes y el lock
válido es el de la tabla anterior ([BUILD.md](BUILD.md) append t43 §5). No reutilizar `c201102`.

## 4. Tests

- Matriz final t33 sobre `c201102`: **738 ejecuciones, 0 fallos**, 26 skipped diseñados
  (mechanics 203, compat 75, player 19, modules 32, net 44, qoe:api 34, qoe:otel 33,
  conviva 30+30, shaders 43, ll 33, vvc 18, lua 38, app 53 base + 53 full). Evidencia:
  [ACCEPTANCE.md](ACCEPTANCE.md) §0.1 y `docs/devices/evidence/logs/t33-final-matrix-*.log`.
- **Esta matriz NO se ha re-ejecutado en G1-b** → estado honesto: **sin verificar en esta
  sesión**. Se cita como evidencia de t33, no como resultado nuevo.
- Lo que sí se comprobó en esta sesión es que el código fuente no cambió desde `c201102`
  (`git diff --name-only c201102..HEAD` sin `.kt/.kts/.gradle/.xml`), por lo que la matriz
  describe el mismo código, no un árbol distinto.

## 5. Resumen del AUDIT (G0) y stubs que afectan a reproducción

AUDIT de 63 filas: **51 FUNCIONAL (incluye «estático»), 6 STUB, 0 ROTO, 6 FALTA**
([AUDIT.md](AUDIT.md) §7). No hay ninguna fila de dispositivo PASS: 0 PASS, 3 targets BLOCKED.

Stubs/huecos que afectan al camino de reproducción (§4 de AUDIT):

1. `:player:media3` es placeholder; el motor Media3 real vive en `:app/PlaybackController`, no
   detrás del módulo.
2. `:player:mpv` es placeholder y `libmpv.so` no existe en este host: no hay motor mpv real.
3. `:qoe:conviva` compila contra stubs; SDK propietario + customer key BLOCKED.
4. `:module:vvc` solo aporta probe/política; la decodificación VVC real está BLOCKED.
5. Captura/equivalencia del panel PHP BLOCKED sin credenciales reales.
6. vvdec se construyó en host (evidencia en `native/evidence/`) pero no está integrado ni
   empaquetado en el APK.

Huecos estructurales adicionales: sin `.so` en el APK; shaders/LL/Lua no cableados al player;
registro de módulos (`:core:modules`) no usado por `:app`; sin `androidTest`; sin firma de
release; sin CI.

## 6. Política de logs

Inventario comprobado en esta sesión con `git ls-files`:

- `logs/` (raíz del checkout) tenía **1** fichero trackeado: `logs/vvdec-3.3.0.log` (65 B; solo
  una cabecera `===== build_vvdec.ps1 … =====`, sin contenido de evidencia).
  **Decisión:** se retira del índice (`git rm --cached`), se ignora `/logs/` y no se commitea
  ningún log de build de la raíz. La evidencia real de vvdec está en
  `native/evidence/vvdec-3.3.0-symbols.txt` (citada en AUDIT §3.9 tras esta corrección).
- `docs/devices/evidence/logs/` tiene **34** ficheros trackeados. **Se conservan**: son
  evidencia de aceptación/dispositivo citada por ACCEPTANCE/BUILD/STATE (preflight y errores
  ADB de t2/t8/t9/t10, verificación offline del harness, fixtures, matriz t12/t33/t39, build
  limpio G1, auditoría no-GMS y size gate). No son logs de build genéricos: cada uno está
  referenciado por un documento o una puerta.
- `.gitignore` añade: `keystore.properties`, `*.jks`, `*.keystore`, `.env`, `.env.*` (con
  excepción `!server/.env.example`), `*.log` y `/logs/`, re-incluyendo la evidencia:
  `!docs/devices/evidence/logs/*.log`. Los directorios `build/` y `.gradle/` ya estaban
  ignorados, así que los logs de build dentro de ellos no entran al repo.

## 7. Política de secretos

- No hay `keystore.properties`, `.env`, `.jks` ni `.keystore` trackeados (comprobado con
  `git ls-files`; el `.env.example` sintético de `server/.env.example` sí se mantiene y no
  contiene secretos).
- El token de GitHub nunca se imprime ni se commitea; el acceso usa `gh` + credential helper
  ([ACCESS.md](ACCESS.md) §5).
- Las credenciales del panel se guardan en la app con `EncryptedSharedPreferences` (API 23+) y
  solo se persisten tras login correcto; el panel de referencia usa `demo`/`demo` sintético.
- El release ya está firmado localmente (G7-a): el keystore vive **fuera del repositorio**
  (`%USERPROFILE%\.uhd\release.keystore`) y `app/port/keystore.properties` (contraseñas incluidas)
  está cubierto por el `.gitignore` de §6 (`git check-ignore -v` verificado). `dist/` también está
  gitignored. No hay ningún secreto trackeado.

## 8. Comprobaciones ejecutadas para escribir este documento

| comprobación | comando (resumen) | resultado |
|---|---|---|
| rama/HEAD/sincronía | `git -C app/port status -sb`, `git log`, `ls-remote --heads origin fix/playback` | `fix/playback` partió de `3e1e17b`; durante la ronda aterrizó `d32ffdc` (G2 startup) y el commit G1-b va encima, sin ahead/behind tras el push |
| `:app` existe | `Select-String settings.gradle.kts -Pattern ':app'` | `include(":app")` en línea 52 |
| `compileSdk` fijado | lectura de `app/build.gradle.kts` | `compileSdk = 36`, `targetSdk = 36`, `minSdk = 21` |
| flavours/ABI | lectura de `app/build.gradle.kts` | `base`/`full`; `arm64-v8a, armeabi-v7a, x86_64`; `universalApk=false` |
| release sin firma | `apksigner verify app-base-arm64-v8a-release-unsigned.apk` | exit 1, `DOES NOT VERIFY — Missing META-INF/MANIFEST.MF`; sin `signingConfig` |
| hashes de artefactos | `Get-FileHash` sobre 6 debug + 3 release | coinciden con t43 (§3) |
| código sin cambios desde `c201102` | `git diff --name-only c201102..HEAD -- '*.kt' '*.kts' '*.gradle' '*.xml'` | vacío |
| logs trackeados | `git ls-files logs docs/devices/evidence/logs` | 1 log de build (retirado) + 34 de evidencia (conservados) |
| contrato de mecánicas | lectura de `Mechanics.kt` | `VALUE_COUNT = 184`, `SOURCED_COUNT = 158` |
| tests | — | **no re-ejecutados en G1-b** (evidencia t33, §4) |
| firma release | `apksigner verify --print-certs` sobre los 6 APK release | exit 0, 1 firmante, `Verifies`; v1=true, v2=true, v3=false; cert SHA-256 `e1885ea2…c9d4029` |
| keystore fuera del repo | `git check-ignore -v keystore.properties` y `dist/...` | ambos ignorados; keystore en `%USERPROFILE%\.uhd\release.keystore` |

## 9. Lo que queda explícitamente sin verificar

- La matriz completa de 738 tests sobre este árbol limpio (solo citada de t33).
- Cualquier ejecución en dispositivo (G2–G6): 0 PASS para los targets previstos; G2 está
  INDETERMINADA (runtime Xiaomi alternativo, MISMATCH) y G4–G6 sin ejecución.
- Login real contra panel: parte **host HTTP verificada** en el reintento 2026-12-11 (login/listas, ver G3); HTTPS :25463 y autenticación en la APP siguen **INDETERMINADAS**; captura/equivalencia PHP real sin credenciales de captura.
- Conviva real, libmpv, decodificación VVC software y shaders/LL cableados (G6).
- CI/publicación de la release firmada (G7 total) y la instalación/verificación de los APK firmados
  en dispositivo (G7-a solo produjo y verificó los artefactos en host).
- La afirmación de G3_LOGIN_HOST sobre el host: es un documento de sonda, no un PASS de app; el reintento 2026-12-11 da **HTTP PASS** en host, pero HTTPS y la autenticación en la APP siguen INDETERMINADAS.

## 10. Actualización G4 (t47) — Media3 y camino de reproducción

Esta sección registra el cambio de runtime de reproducción de t47. No reclama PASS de dispositivo:
el primer frame/soak siguen siendo evidencia de la puerta de dispositivo correspondiente.

### Media3 1.4.1 → 1.8.1

| elemento | valor |
|---|---|
| versión anterior | **1.4.1** (exoplayer, exoplayer-hls, ui, datasource) |
| versión nueva | **1.8.1** (`app/build.gradle.kts:160-163`) |
| motivo | La última estable de Media3 **1.11.1** se intentó de verdad y falló en `:app:processBaseDebugMainManifest`: `uses-sdk:minSdkVersion 21 cannot be smaller than version 23 declared in library androidx.media3:media3-exoplayer-hls:1.11.1`. Las notas oficiales de Media3 indican que **1.9.0** subió `minSdk` a 23; **1.8.1** es la última estable compatible con el `minSdk 21` del producto. |
| compatibilidad | El código existente compila sin cambios de API con 1.8.1; `:core:net`, `:app:testBaseDebugUnitTest`, `:app:assembleBaseDebug` y `:app:assembleFullDebug` en verde. |
| APK debug (base/full, arm64) | base 15.788.171 B sha256 `30DBE7BC…FB3182`; full 15.797.546 B sha256 `555A9CCB…B8F0D`. El tamaño sube por las clases nuevas de Media3; el gate de 45 MiB es de release (G1/G7). |

### Cambios de camino de reproducción (t47)

- **Datasource resiliente** (`app/src/main/kotlin/.../playback/net/`): clasificación de
  403/404/4xx/5xx/timeout, backoff exponencial con jitter/techo derivado de
  `Mechanics.Buffering.retry_times`+`quick_switch`, hooks inyectables de rotación 403 y
  re-resolución 404 (sin credenciales en código), `Range` y cancelación cooperativa.
- **Buffer** (`PlaybackBufferPlan.kt`): `minBufferMs`=suelo 30 s, `maxBufferMs`=`BudgetPolicy`
  acotado al cap 90 s (30 s en el perfil 2 GB), pre-roll 15 s (pánico), `targetBufferBytes`
  explícito positivo (nunca -1).
- **Conexión única** (`SingleConnectionLimiter.kt`): `max_connections` leído de `user_info` en
  ingest; permiso uno-a-uno desde `open` hasta `close`; el controller hace `stop()` de la fuente
  anterior antes de abrir la siguiente.
- **Cola de cambios** (`SerialSwitchQueue.kt`): un cambio en vuelo, coalescing al último; prueba
  de 20 cambios rápidos sin solape y con una sola conexión; placeholder hasta primer frame.
- **Forma real del panel** (`:core:net`): tolera `category_ids` array, `is_adult` int y
  `custom_sid: null` observados en G3, manteniendo fixtures y rechazos de tipo/extra.
- **IDR:** Media3 1.8.1 no expone API pública de IDR/keyframe (verificado con `javap` sobre
  `ExoPlayer`/`DefaultTrackSelector`); el cambio se aplica en la siguiente frontera de
  chunk/segmento con placeholder; no se promete alineación IDR exacta.
- Documento completo con `archivo:línea`: [G4_PLAYBACK_PATH.md](G4_PLAYBACK_PATH.md).

### Verificación y límites

- `:core:net:testDebugUnitTest`: **47/0** (3 tests nuevos de forma real).
- `:app:testBaseDebugUnitTest`: **78/0** (25 tests nuevos de resiliencia/buffer/cola).
- `:app:assembleBaseDebug` y `:app:assembleFullDebug`: BUILD SUCCESSFUL.
- Commits de t47: `3aa055e`, `46a2cfe`, `7676f74` y este commit de Media3/docs.
- **INDETERMINADO:** primer frame/soak de 30 min con este código en el dispositivo (la evidencia
  G4-bis de la puerta de dispositivo es de otro workstream y no se reclama aquí); token/re-resolve
  reales no cableados (hooks null); retry de mitad de cuerpo no implementado (solo apertura/
  cabeceras); HLS serializado puede bajar throughput con `max_connections=1`.

## 11. Actualización G3-retry (t51, 2026-12-11)

Reintento corto post-cooldown con presupuesto **4 peticiones HTTP + 1 TCP**, seriales
(≥1,6 s entre ellas), `Connection: close`, UA `okhttp/4.12.0`:

- login `player_api.php`: HTTP **200**, `application/json`, 524 B, `auth=1`,
  `max_connections` String `"1"`, formatos `m3u8/ts/rtmp`;
- `get_live_categories`: **737** categorías (200, JSON, 58 350 B);
- `get_live_streams`: **26 525** canales (200, JSON, 9 307 849 B);
- credenciales inválidas (una sola petición): HTTP **513**, `application/json`,
  cuerpo 0 B — **no** `{"user_info":{"auth":0}}`, sin 401/500 → desviación del
  proveedor/CDN;
- HTTPS :25463: comprobación TCP única → **CONNECT_FAILED** (~6,0 s); sin
  handshake TLS, certificado no validado → **INDETERMINADA**.

Resultado: **HOST HTTP = PASS**; **HTTPS = INDETERMINADA**; **APP login y
persistencia de sesión tras reinicio = INDETERMINADAS** (dispositivo pendiente).
Evidencia: [G3_LOGIN_HOST.md](G3_LOGIN_HOST.md) apéndice 2026-12-11; commit
`g3: post-cooldown host retry`. No se commitean credenciales.

## 12. Rebuild de APK (2026-12-11, HEAD 35093d4 + ABR t52)

Build completo de las 4 variantes sobre el árbol actual (G4 + startup t50 + ABR t52;
t56 solo tests/docs), con el wrapper serializado:

`pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":app:assembleBaseDebug :app:assembleFullDebug :app:assembleBaseRelease :app:assembleFullRelease"`

Resultado: **BUILD SUCCESSFUL in 6m 22s, exit 0**, 636 tareas. APK (las 3 ABI de un
flavour son byte-idénticas hoy porque aún no hay `.so` empaquetadas):

| flavour | variante | bytes | sha256 |
|---|---|---:|---|
| base | debug | 12.010.243 | `2D311FABAF5AF029158686CC0972CA517C8B10BFEBE7FC37C5AE791FFC465189` |
| full | debug | 15.797.546 | `1CCC78CD76B7C03B7743E8D726C06618B4FD6367AD672441B3C5304949ED5ED6` |
| base | release **firmada** | 2.133.966 | `FFC62439F8CEEB273854C70D6A2CCE7FE6AA8E71A123BF89527A429DA71DA62F` |
| full | release **firmada** | 2.133.955 | `63748F45E28486ABA86FD7508D69790E4057994B81EDA58908830F40DD5091FC` |

- `dist/`: `app-{base,full}-<abi>-release-signed.apk` (3 ABI cada uno).
- `apksigner verify` → **exit 0** en los 6 release; certificado `e1885ea2…c9d4029` (mismo keystore de G7-a).
- `audit_no_gms.ps1` → **AUDIT PASS** (6 debug APK, 2 escaneados, 13 dex/APK; 254 fuentes, 1 allowlist).
- `check_apk_size.ps1 -SkipBuild` → **SIZE GATE PASS**: 3 release base de 2.133.966 B = **2,03 MiB** ≤ 45 MiB.
- Los hashes de §10 (G1: base 11.883.928 B / full 11.893.303 B) quedan **históricos**.
- **INDETERMINADO**: instalación/arranque/reproducción/ABR con este APK en el Xiaomi (ADB offline);
  no se reclama PASS de dispositivo.

## 11. ABR dual-EWMA (t52)

- `PlaybackController` ya no usa el `DefaultBandwidthMeter` implícito: recibe
  `DualEwmaBandwidthMeter` (hls.js `EwmaBandWidthEstimator`: fast 3 s, slow 9 s, default
  500 000 bps, `min(fast,slow)`, filtro de muestras <50 ms) mediante
  `ExoPlayer.Builder.setBandwidthMeter`.
- `AdaptiveTrackSelection.Factory` configurado con `bandwidthFraction=0.95`,
  `minDurationForQualityIncreaseMs=10 000`, `maxDurationForQualityDecreaseMs=25 000`.
  `abrBandWidthUpFactor=0.7` **no existe 1:1** en Media3: el helper
  `AbrCalibration.upgradeVetoed` documenta la regla hls.js, pero no se cablea al selector; el
  mapeo es parcial (ver [ABR_CALIBRATION.md](ABR_CALIBRATION.md)).
- La implementación es local y testeada (**96 tests/0 fallos**, 18 nuevos) y el APK base compila;
  el comportamiento ABR en dispositivo sigue **INDETERMINADO** (Xiaomi ADB offline). No se reclama
  PASS. Logs `UHDABR meter=…` / `UHDABR estimate_bps=…` quedan para la validación real.
- Archivos: `playback/net/{Ewma,DualEwmaEstimator,DualEwmaBandwidthMeter}.kt`,
  `playback/AbrCalibration.kt`, tests de `playback/{AbrCalibrationTest,...}` y
  [ABR_CALIBRATION.md](ABR_CALIBRATION.md).

## 12. Content Brain opcional en ingestión (t54)

- `:core:net` añade `MetadataClient` + modelos tolerantes `MetadataDocument`/`MetadataChannel`/
  `MetadataProgram`/`MetadataStats` para `metadata.php` (t53). Timeout corto 2 s, sin retries y
  **fallback silencioso** (null) si el endpoint falta/está off/falla; no toca login, listas,
  EPG estricta ni reproducción.
- `IngestController` fetcha el sidecar en un worker separado tras el connect, con guard de
  generación; publica `IngestUiState.metadata` sin cambiar `error`/`status`/`loading` si falla.
- UI Live/EPG: con metadata muestra logo (imagen o slot `LOGO`), categoría, `NOW`/`NEXT` y un
  toggle **Hide duplicates** que filtra sólo la presentación por `duplicate_group`; sin metadata
  la pantalla queda exactamente como antes. La lista estricta `streams` nunca se filtra, por lo
  que el playback sigue por `streamId`.
- Tests: `:core:net` **66/0** (parser tolerante, fallback 404/timeout/disabled/malformed, merge y
  dedupe de presentación), `:app` **98/0** (estado de ingestión + 96 previos); build base OK.
- **INDETERMINADO**: validación visual en dispositivo (Xiaomi ADB offline); no se reclama PASS.
  Documento: [INGESTION.md](INGESTION.md) §7.



## 13. Repair plan — phase 0 freeze / truth gate (2026-12-11)

**Gate REA-0: BLOCKED / OPEN.** Documentary checkpoint only; no production code, tests, APE pins or device settings changed.

| Item | State and provenance |
|---|---|
| Historical master | c201102aeb12dca461905f0478b30a0b0b69f954 |
| Audited repair baseline | 35093d42b30f22fd2ae487b97dea58c0a891cab8 (fix/playback) |
| Concurrent branch checkpoint | 8d68e0982e1edc0b0abbda6551349c7ee441c274; only docs/STATE.md and docs/ACCEPTANCE.md changed after baseline. |
| Freeze tag | audit-2026-12-11 created and resolved locally to 35093d42b30f22fd2ae487b97dea58c0a891cab8. Remote tag not published. |
| Historical signed build | b7f9d54: base F138F8B0…B7253, full 08C6B8CD…ADB. NOT evidence of audited HEAD. |
| Subsequent signed build | Documentation at 8d68e098 reports a build of 35093d42: base FFC62439…A62F, full 63748F45…91FC; certificate e1885ea2…c9d4029 and verification exit 0 are historical reports, NOT freshly verified this session. No APK built from this documentary checkpoint. |
| HTTPS panel | UNKNOWN — no verified TLS handshake/certificate validation. |
| App login | UNKNOWN — host HTTP auth does not prove app login. |
| App session persistence | UNKNOWN — no verified restart/session restoration. |
| Thermal status | UNKNOWN — no fresh sensor evidence; absence must never mean NONE. |
| Certified devices | 0/3; Xiaomi partial historical observations do not certify the target; Fire TV and generic UNKNOWN. |
| Reference APK | Downloads rechecked with aapt2: 1.6.9.4 (23072804), 1.7.3.3 (25110201) and four APE test APKs. Exact studio.scillarium.ottnavigator 1.7.6.1 build 2026-11-08 not found within checked scope. |
| AVD | emulator -list-avds returned no configured AVD; C: free 11,891,519,488 bytes. No reference runtime traversal. |
| REA inventory | Existing prototype inventory (63 settings / 70 rows / 14 sections) and Android declarations do not establish target APK tree. 275 count must be resolved as keys vs visible controls, mapped individually with runtime evidence. |
| Tests | No tests deleted, weakened or skipped by this checkpoint. Prior 203 Mechanics cases (177 passed, 26 existing skips) were run on c201102, NOT a fresh matrix on 35093d42. |
| GitHub write | Contents API returned HTTP 403 Resource not accessible by integration. Checkpoint remains local on rea0-audit-20261211. No force-push or remote changes. |

**Same-session observations:** GitHub branch/ref and compare readbacks, local git fetch/tag rev-parse, aapt2 package/version inspection and emulator list on LAPTOP-A80AL617. No player/provider session or APE pin 689/692 changed.

**Next gate:** obtain exact authorized reference APK, hash/identify, configure isolated AVD, walk every settings page, capture individual ev_id, reconcile keys vs controls, complete FEATURE_INVENTORY and SETTINGS_TREE plus behavioral tests, preserving existing tests. Only then enter phase 1. No phase 1–7 acceptance or implementation under blocked REA-0.

**Later gate constraints:** enforce global maximum 23 opens (4×5+3) rather than multiplying independent retry caps; cancellation/join must await actual media-loader/connection release without blocking main thread. A 15 s pre-roll before playback conflicts with <2 s warm-zap first-PLAYING: keep both requirements documented and distinguish sustained buffer target from startup gate before implementing. No fabricated IDR, HDR, thermal or codec evidence.

### 14. Recheck of publication permissions — 2026-12-11

GET repository: permissions.push=true, admin=true. GET fix/playback: protected=false, protection.enabled=false. Therefore branch protection is not the established cause of the earlier Contents API HTTP 403 `Resource not accessible by integration`; effective integration authorization is insufficient. Remote rea0-audit-20261211 and audit-2026-12-11 tag absent at check (404). Remote fix/playback advanced to eeaa5e3a12c0d707e065d3943ba70fbd659a118c (optional metadata, no STATE.md changes); checkpoint retains the expressly requested parent 8d68e0982e1edc0b0abbda6551349c7ee441c274. Publish separate branch only, no force. SHA of the resulting commit cannot be embedded in that same commit; read back remote ref/PR as separate evidence. AVD preflight: WHPX usable; sdkmanager/avdmanager present; no configured AVD or installed system image found in prior check; free C: 11,854,467,072 bytes (below documented 12 GB headroom).

### 15. Publication and original APK — same-session receipt

Push RESOLVED via local authenticated Git: `git push --porcelain --atomic origin refs/heads/rea0-audit-20261211:refs/heads/rea0-audit-20261211 refs/tags/audit-2026-12-11:refs/tags/audit-2026-12-11` returned PUSH_EXIT=0. Remote readback: branch `06bc397b7efaee2b99690d7b8d337de68672ad7f` (one commit, parent 8d68e098, message `docs(state): checkpoint fase 0`), tag `35093d42b30f22fd2ae487b97dea58c0a891cab8`. GitHub connector PR POST returned HTTP 403 `Resource not accessible by integration`; authenticated local `gh pr create --draft` returned PR_EXIT=0, [PR #1](https://github.com/hefarica/ott-navigator-uhd-extreme/pull/1), OPEN/DRAFT, base fix/playback; remote readback confirms one commit. Prior claims of remote absence/403 are historical, not current blockers.

Exact original APK obtained from publisher's official stable HTTPS endpoint, no MOD, no split merge. 1.7.6.1 / 26110708; 24,261,161 bytes; SHA-256 `407D4CBB28325E4980071C17E03810EBDBE90E4331D9AD1E72FBA97108F27570`; apksigner exit 0; certificate SHA-256 `43d06afff0eb4c945eb3966d2900bb0c90dd1817fe62e00c9241b503cdb860df`. See [REA_SOURCE.md](REA_SOURCE.md). APK remains outside Git. The source-unavailable blocker is resolved, but 275 keys vs visible controls and runtime 12 sections remain unverified. AVD SDK install initiated; no runtime pass until actual traversal. No device or APE pin changed.

### 16. Gate REA-0: partial, not accepted

Same-session `:core:mechanics:test --tests com.hfrc.ottnavigator.uhdextreme.mechanics.FeatureInventoryTest --offline --console=plain --no-daemon` on checkpoint 06bc397 (production/test source unchanged from audited 35093d42): BUILD SUCCESSFUL, FEATURE_TEST_EXIT=0, 14 tests, 0 failures/errors/skips. This is the existing prototype inventory test; NOT one behavioral test per 1.7.6.1 feature. APK resource inspection: 1,713 string resource IDs, 3,263 es configuration lines, neither is visible controls or a verified preference-key count. System image install requested via SDK manager, download at last observation 17%; WHPX usable, no AVD boot/install or page capture yet. `Start-REA0-AVD.ps1` saved outside repo beside reference APK, PowerShell syntax parsed with zero errors; runtime untested until system image installed. Only emulator-5568 selected, no physical ADB targets. REA-0 OPEN: 0 target runtime sections/captures verified, visible-control count UNKNOWN, 275-key count UNKNOWN, no per-function behavioral certification. No phase 1 work.

To keep one commit on the dedicated draft branch while adding these receipts, the initial published SHA 06bc397 is the exact lease for a consolidated amendment; do not rewrite fix/playback or master. The final amended SHA is recorded by remote PR/ref readback, not self-embedded in its own commit. Do not merge as gate acceptance.
