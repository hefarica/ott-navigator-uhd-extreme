# Coordinación de agentes — OTT Navigator UHD Extreme

## Mandato y fase vigente

Por instrucción expresa de Héctor Riascos del 2026-12-11, ChatGPT/root coordina la integración y DeepSeek colabora como responsable de las tareas QA que se le asignen. Este acuerdo organiza este repositorio; no modifica las autorizaciones ni las instrucciones posteriores del usuario.

**Fase activa: REA-0 OPEN (no cierra la ejecución 4K; ver [ADR-0001](docs/adr/ADR-0001-SUCCESSION.md) D3). Gate OPEN. Dispositivos certificados: 0/3.** Los módulos preautorizados por ADR-0001 D5 (`t161`, `t162`, `t166` y `t163`–`t199` desde 2026-12-13) pueden integrarse al pasar D2; los gates abiertos no bloquean fixes verificados, solo el cierre del goal. Una fase, un commit consolidado, un gate.

## SPEC-INAPP-4K — NORMATIVO

**[SPEC-INAPP-4K.md](SPEC-INAPP-4K.md) es obligatorio y prevalece sobre cualquier interpretación anterior de upscale/remux/filtros.** Toda fuente servida por la app debe pasar por la escalera multi-etapa a 3840×2160 o por un fallback declarado con causa y recibo. Upscale, filtro y remux son ejes distintos; ninguno requiere encoder. El túnel 4K es otro eje y no sustituye la escalera. No se admite `BLOCKED` por “no hay API” sin investigación previa. Leer la spec completa antes de implementar P0–P5.5, geometría/SAR, HDR, cadena GL, recibo, remux o export. **I-13:** la ruta la decide solo `UhdPresentationPolicy`; **I-14:** ningún recibo sin `presented_size`/`presentation_path`; **I-15:** el umbral de aceptación se selecciona por `presented_size`.

Gobernanza de integración: **[ADR-0001 · sucesión](docs/adr/ADR-0001-SUCCESSION.md)**. La rama de referencia de producto es `fix/playback`; `master` puede estar atrasada y no se usa como referencia hasta que se actualice explícitamente.

Antes de trabajar, leer [el reparto y protocolo](docs/coordination/COORDINATION.md), [la solicitud a DeepSeek](docs/coordination/DEEPSEEK-REQUEST.md) y el estado de recursos indicado allí. No interpretar este archivo como un acuse recibido: el traspaso requiere una respuesta real de DeepSeek.

## Propiedad del trabajo

| Área | Responsable | Regla |
|---|---|---|
| Recorrido original 1.7.6.1, capturas, XML y conteos | ChatGPT/root | Único operador de UI una vez confirmado el traspaso de ott33 |
| STATE, README, inventarios, claves/etiquetas congeladas, manifest y publicación | ChatGPT/root | DeepSeek entrega propuestas en su bandeja, sin sobrescribir estos archivos |
| Evidencia de ensayos previos y tareas QA DS-01 a DS-03 | DeepSeek | Preservar trabajo y recibos; no convertir informes previos en PASS del checkpoint |
| Emulador, proveedor y Gradle | Un dueño explícito por recurso | La autorización general de probar no implica una reserva simultánea |

DeepSeek: empezar por DS-01, confirmar lectura y registrar tus procesos/ensayos activos. Termina el comando atómico en curso antes de ceder UI. Si hay un soak en marcha, informa su estado y el punto de transferencia; no lo marques completo ni lo mates silenciosamente. Se permiten únicamente las acciones adicionales necesarias para cerrar ordenadamente tus propios jobs/conexiones y documentar el cierre, sin iniciar otro ensayo. ChatGPT no toma la UI hasta recibir ese estado.

## Reglas obligatorias durante la colaboración

1. No ejecutar ADB/input, iniciar o cerrar actividades, instalar APK, reiniciar o detener ott33, cambiar sus recursos o modificar el canal mientras otro agente tenga su reserva. No usar adb kill-server. Leer el estado compartido antes de cada lote de acciones. El lock del manifest no reserva el emulador.
2. Proveedor real: max_connections=1. No abrir un stream, iniciar zapping ni reintentos mientras exista otra sesión o su cierre sea UNKNOWN. El dueño saliente debe cerrar y esperar la terminación efectiva de sus jobs antes de transferir. La lista REA local de cuatro canales no consume la sesión del proveedor.
3. Usar el wrapper de exclusión de Gradle existente. No lanzar builds simultáneos ni borrar caches/build de un proceso activo. El lock de Gradle no protege ADB, UI o conexiones.
4. Preservar cambios propios y ajenos. No hacer reset/clean/checkout destructivo, borrar evidencias, reescribir fix/playback/master/tag, ni resolver conflictos eligiendo todo ours/theirs. El coordinador integra el checkpoint en rea0-audit-20261211 con padre 8d68e098 y lease exacto.
5. DeepSeek entrega su colaboración en docs/coordination/deepseek/ o como patch separado. No hacer nuevos commits/pushes de este plan de reparación en fix/playback sin la integración coordinada, **salvo lo preautorizado en ADR-0001 D5** (t161, t162, t166 y t163–t199 desde 2026-12-13, al cumplir D2). No mezclar cambios funcionales con el checkpoint REA.
6. No borrar, debilitar ni omitir tests existentes. FeatureInventoryTest 14/14 se conserva. Los tests de presencia no acreditan efectos ni defaults; cada afirmación funcional requiere su ejecución y ev_id.
7. Separar páginas, nodos XML, controles catalogados, navegación y claves. Hay 285 claves extraídas en este APK; no forzar 275 ni llamar claves a los controles. Los valores observados no demuestran valores de fábrica.
8. Mantener HTTPS, login/persistencia en app y térmica como UNKNOWN hasta medirlos. Un 513 vacío es NO CONCLUYENTE. No afirmar IDR exacto, capacidad de códec, HDR transformado, FrameProof o certificación por etiquetas/optimización estática.
9. No publicar credenciales, URL autenticadas, tokens, cookies, keystores, respuestas privadas completas ni APK. Preservar los bytes y hashes de XML, PNG, TSV y recibos; no normalizarlos para aparentar coincidencia.
10. No tocar los pins APE 689/692 ni la TV principal. El funcionamiento APE continúa por API bilateral. ADB aquí se limita al laboratorio REA acordado.

## Entrega y aceptación

Cada entrega debe identificar tarea, commit/árbol de entrada, versión/hash del APK si aplica, comandos, tiempos, exit codes, ev_id y limitaciones. Guardar el resultado en la bandeja asignada y copiar los archivos/patches a `C:\Users\HFRC\Downloads\UhdExtreme-Coordinacion\deepseek\` para que sean accesibles al coordinador sin depender de otro checkout. Avisar en el canal de coordinación. No sustituir UNKNOWN por PASS por falta de errores visibles.

El coordinador valida el trabajo recibido, reconcilia los documentos y publica el único commit de fase. El gate permanece abierto mientras falten secciones, subpáginas, mapeos, efectos o delta runtime.
