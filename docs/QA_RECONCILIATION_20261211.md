# Reconciliación QA G0–G7 y REA-0 — 2026-12-11

**Resultado: CI confirmado; REA-0 OPEN; dispositivos certificados 0/3.** Esta ficha separa el árbol auditado, los builds históricos, el desarrollo concurrente y el APK oficial de referencia. Una prueba de un árbol no se hereda como PASS de otro.

## Identidad y publicación verificadas por GET en esta sesión

| Elemento | Resultado observado | Evidencia |
|---|---|---|
| Permisos GitHub | `push=true`, `admin=true`, `maintain=true` | [GET repositorio](https://api.github.com/repos/hefarica/ott-navigator-uhd-extreme) |
| Protección de `fix/playback` | `protected=false`; no explica el 403 del conector | [GET rama](https://api.github.com/repos/hefarica/ott-navigator-uhd-extreme/branches/fix/playback) |
| Tag remoto `audit-2026-12-11` | `35093d42b30f22fd2ae487b97dea58c0a891cab8` | [GET tag](https://api.github.com/repos/hefarica/ott-navigator-uhd-extreme/git/ref/tags/audit-2026-12-11) |
| Checkpoint publicado | `ee889c3134bc52fc977eb579a4410656233cb0e5`; un commit, mensaje `docs(state): checkpoint fase 0` | [Commit](https://github.com/hefarica/ott-navigator-uhd-extreme/commit/ee889c3134bc52fc977eb579a4410656233cb0e5) |
| Padre del checkpoint | `8d68e0982e1edc0b0abbda6551349c7ee441c274` | [GET rama de auditoría](https://api.github.com/repos/hefarica/ott-navigator-uhd-extreme/branches/rea0-audit-20261211) |
| Desarrollo concurrente, último corte consultado | `fix/playback` = `6ae399ad1372176c1cb90140b298a67bf830d294` | [Commit](https://github.com/hefarica/ott-navigator-uhd-extreme/commit/6ae399ad1372176c1cb90140b298a67bf830d294) |
| PR #1 | OPEN/DRAFT, un commit; respuesta consultada `mergeable=false`; cuerpo aún citaba `06bc397…` | [PR](https://github.com/hefarica/ott-navigator-uhd-extreme/pull/1) |

La publicación está resuelta mediante Git/gh autenticados. El conector devolvió antes `HTTP 403 Resource not accessible by integration`; ese resultado no demuestra protección de rama ni ausencia de permiso de push de Git. Las URL de ramas son mutables: para una nueva publicación se debe leer su SHA otra vez. No reescribir `fix/playback`, `master` ni el tag congelado.

## CI confirmado y su alcance

[Run 48736116655](https://github.com/hefarica/ott-navigator-uhd-extreme/actions/runs/48736116655): `completed/success`, rama `fix/playback`, SHA **`7db47bdd84e160edc589dae07b81921e15b4fe8c`**, 2026-12-11 **02:24:52–02:27:55 America/Bogota** (07:24:52–07:27:55Z). Los jobs Android y PHP devolvieron `success`. [API del run](https://api.github.com/repos/hefarica/ott-navigator-uhd-extreme/actions/runs/48736116655)

El [workflow de ese SHA](https://github.com/hefarica/ott-navigator-uhd-extreme/blob/7db47bdd84e160edc589dae07b81921e15b4fe8c/.github/workflows/ci.yml) ejecuta las suites enumeradas, `:app:testBaseDebugUnitTest`, `:app:assembleBaseDebug` y tres suites PHP. No ejecuta tests de app full, build release, apksigner, instalación, recorrido REA, medición de arranque ni soak. La [API de artifacts](https://api.github.com/repos/hefarica/ott-navigator-uhd-extreme/actions/runs/48736116655/artifacts) devolvió **0 artifacts**. Su success no verifica los APK firmados ni el checkpoint REA.

## APK y procedencia: hashes distintos, alcances distintos

| Artefacto / alcance | Fuente atribuida | SHA-256 | Estado de evidencia |
|---|---|---|---|
| Release histórica base | `b7f9d54` | `F138F8B0…B7253` — prefijo/sufijo históricos, no hash íntegro | Antecedente documental. No es APK del HEAD auditado ni del checkpoint. |
| Release histórica full | `b7f9d54` | `08C6B8CD…ADB` — prefijo/sufijo históricos, no hash íntegro | Antecedente documental; firma/hash no recalculados en esta reconciliación. |
| Release base, rebuild t55; 2.149.927 B | Fuente `fd7b24b6365f2d02be3de9914d9a36749fa8745e`; ficha en `aaeef90…` | `251303647C2434E0BCAD27BA09AC7888F068AD6F19BCD1369312B601684A60E9` | Hash y apksigner reportados en documentos; binario no revalidado por esta reconciliación. |
| Release full, rebuild t55; 2.149.934 B | Misma fuente/ficha | `FD07CBF10108A0DDD5A18023AABDD88C1C6C1D31A23A3614F053CD1E49574740` | Misma limitación. El CI citado no firma ni publica este binario. |
| OTT oficial standalone 1.7.6.1 / 26110708; 24.261.161 B | Editor, APK usado para REA | `407D4CBB28325E4980071C17E03810EBDBE90E4331D9AD1E72FBA97108F27570` | Referencia externa al producto propio; su identificación/firma se registra en [REA_SOURCE.md](REA_SOURCE.md). No se incorpora APK a Git. |

La atribución de t55 está en [STATE al corte consultado](https://github.com/hefarica/ott-navigator-uhd-extreme/blob/6ae399ad1372176c1cb90140b298a67bf830d294/docs/STATE.md). El [commit `aaeef90c36e4bf600f03828893b7139fb2d4a14d`](https://github.com/hefarica/ott-navigator-uhd-extreme/commit/aaeef90c36e4bf600f03828893b7139fb2d4a14d) solo cambia dos documentos y tiene como padre `fd7b24b…`. Por eso «APK del HEAD aaeef90» no es la procedencia de build demostrada.

La [comparación fd7b24b→6ae399ad](https://github.com/hefarica/ott-navigator-uhd-extreme/compare/fd7b24b6365f2d02be3de9914d9a36749fa8745e...6ae399ad1372176c1cb90140b298a67bf830d294) contiene solo documentación/CI: demuestra equivalencia de fuentes Android entre esos cortes, no firma del HEAD final. La [comparación 8d68e098→6ae399ad](https://github.com/hefarica/ott-navigator-uhd-extreme/compare/8d68e0982e1edc0b0abbda6551349c7ee441c274...6ae399ad1372176c1cb90140b298a67bf830d294) sí contiene cambios de código de metadata y JWT; no deben atribuirse al checkpoint de auditoría.

## Correcciones de verdad documental

| Hallazgo en README/STATE/QA consultados | Redacción necesaria |
|---|---|
| Release «firmada» y, en otra sección, «unsigned/sin signingConfig» | Distinguir t43 histórico de las fichas de firma posteriores. |
| Xiaomi corregido y 0/5, pero otra tabla mantiene MISMATCH y 1/5 | Conservar el MISMATCH solo como antecedente fechado. Resultado documentado corregido: 0/5 bajo 2,5 s; 0 certificaciones. |
| QA_REPORT declarado actual y también anterior a la app | Identificar la versión del documento; el QA actual no es aquel informe antiguo. |
| «Código sin cambios desde c201102» presentado como vigente | Acotar ese resultado al corte histórico donde se ejecutó el diff. |
| «CÓDIGO PASS» para G4 | Identificar suites/SHA. No equivale a reparar reintentos, generaciones, buffer ni cancelación. |
| BUFFERING/PLAYING llamados «primer frame» | Mantener los nombres de eventos. Primer frame requiere su propio callback/recibo. |
| «HTTPS sin listener» deducido de CONNECT_FAILED | Informar fallo TCP observado; causa, handshake TLS y certificado permanecen UNKNOWN. |
| 513 vacío ligado a credenciales | Resultado NO CONCLUYENTE. No clasificar credenciales desde ese código/cuerpo. |

Fuentes de las contradicciones: [README](https://github.com/hefarica/ott-navigator-uhd-extreme/blob/6ae399ad1372176c1cb90140b298a67bf830d294/README.md), [QA_REPORT](https://github.com/hefarica/ott-navigator-uhd-extreme/blob/6ae399ad1372176c1cb90140b298a67bf830d294/docs/QA_REPORT.md), [STATE](https://github.com/hefarica/ott-navigator-uhd-extreme/blob/6ae399ad1372176c1cb90140b298a67bf830d294/docs/STATE.md). El inventario histórico 51/6/0/6 no sustituye el inventario del APK oficial 1.7.6.1.

## Último avance REA comunicado por el ejecutor principal

Estos resultados se incorporan como recibos del trabajo principal de la misma sesión, no como ejecuciones adicionales de esta reconciliación.

| Paso | Estado / alcance |
|---|---|
| Sonda host de credenciales | HTTP 200, `auth=1`, `active_connections=0`, `max_connections=1`, 938 ms, **stream_opens=0**. Fuente local autorizada ProviderIPTV; datos sensibles omitidos. No demuestra login/persistencia en la app ni HTTPS. |
| R0.3 | Extracción estática completa: **285 claves reales**, sin forzar 275. Vincular su recibo, clasificación y tests antes de cerrar el gate. |
| R0.4 | **1.713 recursos**: 1.616 pares default/es, 97 solo default, 0 solo es. SHA del TSV `e3fd358d0dd80af4acd28f395e10074ce5d79ab8d47bf61968086932e8040221`. No son controles. |
| R0.2b / R0.5 | Recorrido runtime PARCIAL. El usuario confirmó otra prueba usando `ott33`; esta auditoría detuvo las acciones ADB. Dos páginas de proveedor se documentan con XML/captura; no hay cobertura integral. El reinicio del AVD a las 02:49:56 Bogotá interrumpe cualquier ensayo continuo que atravesara ese instante. |
| Cierre | REA-0 **OPEN**; HTTPS, login/persistencia en app y térmica **UNKNOWN**; dispositivos certificados **0/3**. |

Ningún resultado de esta ficha autoriza saltar a fase 1 o declarar los gates de dispositivo aprobados.

## Readback previo a consolidar el checkpoint

El GET posterior de esta sesión observó fix/playback en 738eb1584d275a3f97e34ee18117ffc7751c8b57; el alcance de las comparaciones anteriores sigue fijado en 6ae399ad. El nuevo árbol concurrente no fue certificado por esta auditoría. La rama de auditoría seguía en ee889c3134bc52fc977eb579a4410656233cb0e5, con padre 8d68e098 y un commit. PR #1 OPEN/DRAFT; su mergeable actual se devolvió null/unknown, por lo que el false anterior no se presenta como estado actual. [Recibo del GET](evidence/rea0/github-prepublish.json).

La reconciliación final observó **2 páginas, 20 nodos brutos, 17 elementos catalogados (7 controles/acciones y 10 menús/navegación), 285 claves**; 33/33 tests de herramientas y 17/17 pruebas de presencia, con FeatureInventoryTest 14/14 preservado. No acredita defaults, efectos ni mapeos control↔clave. [Recibo final](evidence/rea0/test-tools-final-receipt.json). El usuario confirmó el emulador compartido; no se reanudó ADB.
