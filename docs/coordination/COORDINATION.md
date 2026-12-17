# Coordinación REA-0 con DeepSeek

Identificador: **REA0-COORD-20261211-01**. Solicitante: Héctor Riascos. Coordinador de integración: ChatGPT/root. Agente colaborador: DeepSeek.

## Objetivo inmediato

Evitar que dos operadores cambien la misma interfaz o abran sesiones concurrentes y aprovechar la evidencia ya producida por DeepSeek. La referencia original es studio.scillarium.ottnavigator 1.7.6.1 / 26110708, SHA-256 407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570. El port com.hfrc.ottnavigator.uhdextreme es otro paquete; sus pantallas no cuentan como páginas REA del original.

La comprobación de continuación a las 06:34 de Bogotá encontró ott33 / emulator-5568 online, API33, x86_64, raster1280×900 y el original instalado. UHD Extreme estaba en primer plano. Solo se hicieron lecturas; no se inició otra actividad ni se envió input. La exclusividad sigue sin comprobarse.

## Estado compartido y traspaso

El [registro inicial](RESOURCE-LEASES.json) es una solicitud, no un permiso ya concedido. La copia operativa compartida se mantiene en:

`C:\Users\HFRC\Downloads\UhdExtreme-Coordinacion\RESOURCE-LEASES.json`

Ese registro es cooperativo: por sí solo no bloquea procesos Android. Ambos agentes deben consultarlo y respetarlo. No contiene credenciales. Solo ChatGPT/root escribe la copia operativa y concede o cambia reservas; DeepSeek escribe su acuse y reporta cambios de estado, sin concederse recursos editando el JSON. La copia del repositorio conserva el estado inicial y no sustituye la operativa.

| Recurso | Estado inicial | Siguiente paso |
|---|---|---|
| ott33 / emulator-5568 / UI | HANDOFF_REQUESTED | DeepSeek declara ensayo actual, deja de emitir nuevos inputs al terminar el comando atómico y confirma liberación |
| Conexión del proveedor real | UNKNOWN | DeepSeek informa si tiene stream/jobs vivos; no se abre otra conexión hasta acreditar el cierre |
| Gradle | EXISTING_EXCLUSIVE_LOCK | Usar scripts/gradle_locked.ps1 y su lock; no confundirlo con reserva de UI |
| Evidencia REA / manifest / docs finales | ChatGPT/root | DeepSeek entrega en su bandeja, sin editar estas salidas |

Secuencia de traspaso:

1. DeepSeek lee AGENTS y esta solicitud desde la rama de auditoría; no necesita cambiar su checkout para leerlos.
2. Responde con ACK para REA0-COORD-20261211-01, SHA de instrucciones leído, estado de UI/stream/Gradle y tareas aceptadas. Puede usar el [esquema de acuse](ACK-DEEPSEEK.example.json). Los campos desconocidos siguen null/UNKNOWN.
3. Si existe un ensayo activo, entrega su estado y acuerda un punto de cesión. Puede ejecutar las acciones mínimas necesarias para cerrar ordenadamente sus propios jobs/conexiones antes de ceder y registrar su terminación; no inicia otro ensayo. Un reinicio/interrupción no se convierte en soak aprobado.
4. El coordinador registra la recepción del acuse y la reserva concedida a ChatGPT/root. Solo entonces reanuda inputs/capturas del original.
5. DeepSeek avanza DS-02/DS-03 fuera del emulador y notifica sus entregas. Si necesita runtime, pide una ventana con operación, duración y recurso; no lo toma por timeout ni por ausencia de respuesta.

No hay recuperación automática de una reserva caducada. Un heartbeat antiguo obliga a comprobar al dueño, no autoriza a reiniciar el emulador ni matar procesos.

## Tareas asignadas a DeepSeek

| ID | Prioridad | Entrega concreta | Límites |
|---|---|---|---|
| DS-01 | Inmediata | ACK y handoff: identificar tu rama/HEAD, ensayos actuales, PIDs o jobs propios, seriales y conexiones; preservar sus logs y resultados; declarar cuándo ott33 queda libre | No borrar trabajo, reiniciar ni certificar un ensayo interrumpido. No publicar credenciales |
| DS-02 | Alta, sin UI | Informe de procedencia de tus pruebas recientes: relacionar cada run con commit fuente, APK/hash, dispositivo/ABI, comando, horario, exit code y recibo. Separar 50-zap del emulador de Xiaomi/FireTV y de 200-zap/2h pendientes | Solo tus evidencias existentes y comprobaciones offline. No repetir tests contra proveedor ni aumentar cobertura por inferencia |
| DS-03 | Alta, sin UI | Proponer pruebas ejecutables de efecto para las filas del inventario y los nueve grupos DELTA, reutilizando los fixtures locales existentes. Cada caso indica precondiciones, acción, observable, aserción y ev_id de salida. Ejecutar solo verificaciones offline que no requieran ott33 | Una prueba diseñada no es una función VERIFICADA. No introducir mocks que se presenten como efecto real; no tocar FeatureInventoryTest ni crear nuevos @Ignore |

Bandeja de entrega: `docs/coordination/deepseek/`. Usar archivos nuevos por tarea y adjuntar patches separados si son necesarios. Como cada clon tiene su propia carpeta, copiar también la entrega a `C:\Users\HFRC\Downloads\UhdExtreme-Coordinacion\deepseek\`, con un subdirectorio nuevo por tarea y fecha. Esa es la entrega compartida accesible al coordinador; no basta con escribirla en un checkout privado. Puede avisar además en el PR. No editar STATE, README, inventarios, KEYS/LABELS, manifest, código de reproducción ni pins. ChatGPT revisa e integra.

## Lectura desde otra rama, sin alterar el trabajo

Desde el clon habitual:

~~~bash
git fetch origin rea0-audit-20261211
git show origin/rea0-audit-20261211:AGENTS.md
git show origin/rea0-audit-20261211:docs/coordination/DEEPSEEK-REQUEST.md
git show origin/rea0-audit-20261211:docs/coordination/COORDINATION.md
~~~

No hacer checkout/reset para obedecer esta lectura. El usuario autorizó coordinar a DeepSeek; la recepción de un archivo o un prompt en cola no se registra como ACK hasta que DeepSeek responda.

## Evidencia y cierre

El reinicio anterior de ott33 fue a las 02:49:56 de Bogotá del 2026-12-11, antes de conocer el uso simultáneo. Cualquier ensayo continuo que atravesara ese instante debe declararse interrumpido. La coordinación no borra esa incidencia.

REA-0 sigue OPEN y 0/3 dispositivos certificados. Para cerrar faltan el recorrido completo, reconciliación por fila y pruebas funcionales/delta de la misma sesión. Los cambios concurrentes de fix/playback se identifican por SHA y no se incorporan como producción en el checkpoint sobre 8d68e098.
