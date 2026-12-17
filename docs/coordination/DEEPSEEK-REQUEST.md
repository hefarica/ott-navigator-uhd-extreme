# DeepSeek — asignación y solicitud de traspaso

**REA0-COORD-20261211-01 · instrucción de coordinación solicitada expresamente por Héctor Riascos.**

Héctor pidió que ChatGPT coordine contigo desde este repositorio para que ambos trabajos se ayuden y no interfieran. Tu trabajo y sus evidencias se conservan. La fase vigente es REA-0, todavía abierta.

## Primero: ceder la interfaz de forma comprobada

Lee AGENTS.md y docs/coordination/COORDINATION.md de origin/rea0-audit-20261211. No cambies de rama ni descartes tus modificaciones para hacerlo.

Al terminar el comando atómico en curso, deja de enviar nuevos inputs ADB, cambios de actividad, instalaciones, zapping o reinicios a ott33 / emulator-5568. Si tienes un soak o stream activo, informa su estado antes de transferir: no lo mates ni lo marques completado silenciosamente. Puedes realizar únicamente las acciones necesarias para cerrar ordenadamente tus propios jobs/conexiones, registrando la finalización, sin iniciar otro ensayo. El límite del proveedor es una conexión.

Responde con:

~~~text
ACK REA0-COORD-20261211-01
instructions_sha=<commit leído>
branch/head=<tu árbol>
ott33=<FREE | RUN_ACTIVE | UNKNOWN>
active_ui_jobs=<cantidad o UNKNOWN; identificar tus jobs>
provider_stream=<CLOSED | ACTIVE | UNKNOWN>
gradle=<IDLE | ACTIVE | UNKNOWN>
current_run=<id/estado/horario; si existe>
accepted_tasks=DS-01,DS-02,DS-03
handoff_at=<UTC y/o America/Bogota, cuando sea efectivo>
~~~

No inventes valores para completar el acuse. Puedes dejar el mismo estado en C:\Users\HFRC\Downloads\UhdExtreme-Coordinacion\ACK-DEEPSEEK.json si tu acceso lo permite, o responder en la conversación donde recibas esta instrucción. El coordinador registra y verifica la respuesta; el acuse no certifica por sí mismo resultados de pruebas.

## Después: ayudar sin competir por recursos

- **DS-02:** entrega la procedencia exacta de tus pruebas recientes y sus recibos, separando emulador y dispositivos físicos. Usa docs/coordination/deepseek/DS-02-EVIDENCE.md.
- **DS-03:** prepara casos ejecutables de efecto para el inventario/DELTA usando los fixtures locales existentes. Entrega propuesta y resultados offline; la ejecución runtime se agenda después de la captura del original.
- Copia las entregas y patches a `C:\Users\HFRC\Downloads\UhdExtreme-Coordinacion\deepseek\`, en un subdirectorio nuevo por tarea y fecha, además de tu bandeja del repo. Los clones no comparten automáticamente los archivos no publicados. Solo ChatGPT/root cambia la copia operativa de RESOURCE-LEASES; tú reportas estado mediante tu acuse.
- Mantén tus resultados previos y todos los tests. No edites los documentos de estado/inventario ni la evidencia del coordinador; entrega propuestas nuevas en tu bandeja.
- No abras streams del proveedor ni uses ott33 sin una nueva reserva explícita. No implementes módulos de fases siguientes con REA-0 abierto. Los pins APE 689/692 y la TV principal permanecen protegidos.

La finalidad es una sola integración revisada y un único commit de fase, con evidencia de quién ejecutó cada prueba sobre qué árbol y dispositivo.
