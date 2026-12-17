# REA-0 — Reconciliación 2026-12-12: 12 secciones, 285 claves, páginas, controles y acciones

Tarea **t96** (compat-engineer / DeepSeek) · attempt `f15cefac` · 2026-12-12 · America/Bogota.
**REA-0 sigue ABIERTO.** Este documento reconcilia la evidencia ya capturada; no ejecuta UI, ADB,
proveedor ni streams, no modifica `studio.scillarium`, `STATE.md`, `LEASE` ni manifiestos, y **no
declara cerrado** ningún gate.

Matriz completa: [`REA0-RECONCILIATION-20261212.tsv`](REA0-RECONCILIATION-20261212.tsv)
(380 filas × 17 columnas: 14 secciones, 69 páginas, 285 claves, 12 acciones).

## 0. Entrada y hashes

| Fuente | Qué aporta | SHA-256 |
|---|---|---|
| `REA0-256-OBSERVATIONS.tsv` (t58/t61) | Proveedor + Datos del proveedor: 16 páginas, 23 viewports, 1.323 nodos, 256 observaciones interactivas (123/99/34) | `8e449d49dcec4aad9c4ecf3547f03a4ae453b669b81715e7e6ec7f1fbfd1c69d` |
| `docs/devices/emulator-ott33/t62-settings/pages.csv` (t62) | Índice + Pantalla principal, Estilo visual, Ajustes de listas, Reproductor: 25 páginas, 1.599 nodos, 331 controles | `540698baf529ab006b1c6d3a1e8ab6ba893249fab6b7cd1494adf1659d18e84d` |
| `…/t67-settings/pages.csv` (t67) | Controles, Tele-guía EPG, Biblioteca multimedia: 18 páginas, 1.011 nodos, 205 controles | `145d6bc6e6207e4586027327ca91f62b21801d688f6b7d4b5cedef3b22bd37df` |
| `…/t68-settings/pages.csv` (t68) | Grabaciones, parental, General, Premium, Acerca: 10 páginas, 548 nodos, 104 controles | `d5c67fdd0ed68cb08b5b6b8759bf2ec5461c90c66e6062177fc50943d1e12077` |
| `REA0-KEY-CONTROL-CANDIDATES.tsv` (t65) | 285 claves: 94 con binding, 6 candidatos, 88 sin candidato, 191 sin binding | `828eb15e8f5f7ab5d52100641180f979f86bb8e53c196abe491025cae0be09e4` |
| `REA0-EFFECT-PROTOCOL.md` (t66) | Protocolo de estados/efectos/restauración (no ejecutado) | `95160d240c1179ab924e51f539e5cf57a621f077e8a67da7c2ea3a6f9b5f82b2` |
| Manifiestos t62/t67/t68 | Resumen de cobertura por tarea | `fc662939…`, `9094e629…`, `71483f50…` |

Estado del checkout citado: rama `fix/playback`, HEAD `782efca` (t95 BACK PASS) con padre `5799d57`
(t89 geometría 16:9 Home PASS).

## 1. Método

Se separan cuatro tipos de fila (`row_type`) porque son unidades distintas y no se suman entre sí:

- **SECTION** (14): las 12 secciones pedidas + Premium + Acerca de la aplicación.
- **PAGE** (69): cada página capturada por t58/t61/t62/t67/t68, con su estado
  (`REACHED`, `PARCIAL`, `NO_MORE_CONTENT`, `PREMIUM_GATE`, `ATTEMPT_FAILED`, `BLOCKED_PREMIUM`).
- **KEY** (285): cada clave del registro 1.7.6.1 con su binding y candidato de t65.
- **ACTION** (12): rutas de acción documentadas como bloqueadas/no invocadas.

Vocabulario del campo `result`: `EVIDENCIA=<estado>`, `IMPL=<estado>`,
`ESTADO/EFECTO/PERSISTENCIA=UNKNOWN`. **UNKNOWN no es PASS**: sin ejecución de la app no se acredita
estado, efecto ni persistencia, y los valores observados en XML no son defaults.

## 2. Matriz de las 12 secciones (+2 extra)

| # | Sección | Evidencia | Páginas/nodos/controles | Implementación actual | Resultado |
|---:|---|---|---|---|---|
| 1 | Proveedor | t58/t61 PARCIAL | 5 páginas; 123 observaciones | PARCIAL — `IngestScreen`/`IngestController` (base) | EVIDENCIA=PARCIAL; resto UNKNOWN |
| 2 | Datos del proveedor | t58/t61 PARCIAL | 10 páginas; 99 observaciones | PARCIAL — metadatos de ingest; sin las 10 subpáginas | EVIDENCIA=PARCIAL; resto UNKNOWN |
| 3 | Pantalla principal | t62 PARCIAL (gate premium en Orden de botones) | 6/429/80 | Home replica **PASS t89/t95**; la sección de ajustes no existe | EVIDENCIA=PARCIAL; Home impl. verificada |
| 4 | Estilo visual | t62 REACHED | 5/294/66 | AUSENTE (solo `themes.xml` fijo) | EVIDENCIA=REACHED; IMPL=AUSENTE |
| 5 | Ajustes de listas | t62 PARCIAL (gate premium en Categorías) | 5/246/45 | AUSENTE (catálogo prototipo de 18 ids) | EVIDENCIA=PARCIAL; IMPL=AUSENTE |
| 6 | Reproductor | t62 REACHED | 6/361/65 | PARCIAL — motor Media3 (`PlaybackController`, `ThermalGovernor`, `AbrCalibration`, net) | EVIDENCIA=REACHED; IMPL=PARCIAL |
| 7 | Controles | t67 REACHED | 4/237/42 | PARCIAL — `KeyMapping`, `HomeFocus` | EVIDENCIA=REACHED; IMPL=PARCIAL |
| 8 | Tele-guía EPG | t67 PARCIAL (recarga red BLOQUEADA_BY_POLICY; recarga datos premium) | 4/124/24 | PARCIAL — `GuidePanel` | EVIDENCIA=PARCIAL; IMPL=PARCIAL |
| 9 | Biblioteca multimedia | t67 PARCIAL (DLNA/UPnP y destructivas bloqueadas) | 7/382/71 | STUB — `LibraryPanel` | EVIDENCIA=PARCIAL; IMPL=STUB |
| 10 | Grabaciones | t68 BLOQUEADA_PREMIUM | 1/26/4 | AUSENTE | EVIDENCIA=BLOQUEADA_PREMIUM |
| 11 | Acceso y control parental | t68 PARCIAL (subpáginas con PIN no abiertas) | 3/114/21 | AUSENTE | EVIDENCIA=PARCIAL; IMPL=AUSENTE |
| 12 | General | t68 PARCIAL (acciones no invocadas) | 2/130/22 | AUSENTE | EVIDENCIA=PARCIAL; IMPL=AUSENTE |
| — | Premium (extra) | t68 BLOQUEADA_PREMIUM | 1/26/4 | AUSENTE | EVIDENCIA=BLOQUEADA_PREMIUM |
| — | Acerca de la aplicación (extra) | t68 REACHED (enlaces externos no invocados) | 1/52/9 | AUSENTE | EVIDENCIA=REACHED; IMPL=AUSENTE |

Resumen: **3 secciones REACHED** (Estilo visual, Reproductor, Controles), **8 PARCIALES** y
**1 BLOQUEADA por premium** (Grabaciones); de las extra, Premium BLOQUEADA y Acerca REACHED.
Ninguna sección está implementada como pantalla en el port (salvo superficies parciales citadas) y
ninguna tiene estado/efecto/persistencia medidos.

## 3. Cobertura y recuentos

| Conjunto | Páginas | Nodos | Controles/observaciones |
|---|---:|---:|---:|
| t58/t61 (Proveedor, Datos, índice) | 16 | 1.323 | 256 observaciones interactivas |
| t62 | 25 | 1.599 | 331 controles |
| t67 | 18 | 1.011 | 205 controles |
| t68 | 10 | 548 | 104 controles |
| **Total** | **69** | **4.481** | **896** (unidades distintas por conjunto; no se suman como funciones) |

Los 69 recuentos de página están en el TSV fila a fila; los `PAGE` incluyen las capturas de índice y
Home de los tres conjuntos (`Ajustes (índice)` 6, `Home (original)` 2) que no son secciones.

## 4. Claves: 285 separadas de páginas y controles

| Estado | Claves |
|---|---:|
| Total del registro | **285** |
| Con binding estático (94 claves / 95 definiciones) | 94 |
| Con candidato propuesto (2 HIGH, 4 MEDIUM premium) | **6** |
| Con binding pero sin etiqueta capturada | 88 |
| Sin binding | 191 |
| Con mapeo clave↔control **demostrado** | **0** |
| Con default/efecto/persistencia medidos | **0** |

Implementación actual: `app/.../settings/SettingsCatalog.kt` define **18 ids prototipo**
(`buffer_seconds`, `resize_mode`, `codec_mode`, `auto_frame_rate`, `retry_times`, `quick_switch_ms`,
`hud_style`, `menu_hide_seconds`, `audio_delay_ms`, `pip`, `recording`, `show_numbers`,
`show_quality`, `remove_sd`, `favorites_first`, `merge_categories`, `guide_catchup`,
`decoder_instances`). **Ninguno de los 18 corresponde a una de las 285 claves** del APK: la
persistencia del port (`SettingsStore`) guarda ids prototipo, no claves del original. Por eso las
285 filas `KEY` del TSV quedan `RECONCILIACION=UNKNOWN; EFECTO=UNKNOWN; DEFAULT=UNKNOWN`.

## 5. Acciones (12 filas)

| ID | Acción | Sección | Estado |
|---|---|---|---|
| A-01 | Recargar tele-guía EPG… | Tele-guía EPG | BLOCKED_BY_POLICY (red/proveedor) |
| A-02 | Recargar datos cuando se detecten nuevos canales… | Tele-guía EPG | PREMIUM/BLOCKED |
| A-03 | Personalizar inicio | Biblioteca multimedia | PREMIUM/BLOCKED |
| A-04 | UPnP/DLNA, añadir servidor, carpetas de red | Biblioteca multimedia | BLOCKED_BY_POLICY (red) |
| A-05 | Restablecer recomendaciones / Recargar datos | Biblioteca multimedia | BLOCKED_BY_POLICY (destructivas) |
| A-06 | Copia de seguridad | General | NOT_INVOKED |
| A-07 | Integración con servicios externos | General | NOT_INVOKED |
| A-08 | Ajustes del sistema | General | NOT_INVOKED |
| A-09 | Restablecer todos los ajustes | General | NOT_INVOKED (destructiva) |
| A-10 | Iniciar sesión / Registrarse (premium) | Premium/Grabaciones/Pantalla principal/Ajustes de listas | BLOCKED_PREMIUM (no eludida) |
| A-11 | Restringir acceso / 18+ / Ocultar / Modo infantil (PIN) | Acceso y control parental | PIN_GATED |
| A-12 | Buscar actualizaciones / Contactar / Privacy / FAQ | Acerca de la aplicación | NOT_INVOKED (externos) |

Ninguna acción fue invocada; el estado es el documentado por t62/t67/t68, no un PASS.

## 6. Restricciones premium (no se eluden)

- **Grabaciones** (sección) y **Premium** (pantalla): login gate capturado, sin credenciales →
  `BLOCKED_PREMIUM`.
- **Pantalla principal > Orden de botones** (t62) y **Ajustes de listas > Categorías** (t62):
  gate premium → contenido no alcanzable.
- **Tele-guía EPG > Recargar datos** y **Biblioteca > Personalizar inicio**: etiqueta premium.
- **General > Perfiles de usuario**: premium.
- Decisión pendiente del coordinador (t66/§5): perfil premium legítimo documentado **o** aceptar
  `INDETERMINADO_BLOQUEADO_PREMIUM`. No se parchea la app ni se simula compra.

## 7. Funciones que faltan para cerrar REA-0

1. **Pantallas de sección en el port**: 0/14 secciones implementadas como pantalla; existen Home
   (verificada), ingest (parcial), motor de reproducción y mapeo de teclas. Faltan Estilo visual,
   Ajustes de listas, Tele-guía EPG (UI), Biblioteca, Grabaciones, parental, General, Premium,
   Acerca y las subpáginas de Reproductor/Controles.
2. **Reconciliación clave↔control**: 0/285 demostradas; 6 candidatos esperan el protocolo t66.
3. **Estados**: 0 `checkable`/`checked` en las 69 páginas capturadas; sin `EV-STATE-PREF` resuelto
   (run-as/root pendiente de autorización) el estado booleano sigue `UNKNOWN`.
4. **Efectos y persistencia**: 0 pruebas; el protocolo t66 está listo pero no ejecutado.
5. **Cobertura premium**: Grabaciones, Premium y 2 subpáginas bloqueadas; decidir alcance.
6. **Parental con PIN**: 4 subpáginas no abiertas; decidir si se introduce un PIN de prueba.
7. **Acciones de red/destructivas**: 5 rutas bloqueadas por política; decidir cómo evidenciarlas sin
   proveedor/red (probablemente `INDETERMINADO_BLOQUEADO_POLITICA`).
8. **Duplicado `codec_exo_as`** (95 definiciones/94 claves): confirmar campo canónico.
9. **Refresco documental**: `FEATURE_INVENTORY.md`, `PAGES_1761.md` y `SETTINGS_TREE_1761.md`
   siguen publicando el corte de 2 páginas/17 filas, mientras la evidencia actual tiene 69 páginas.

## 8. Lo que este informe NO afirma

- **REA-0 no está cerrado.** No hay PASS de efecto, default, persistencia, paridad funcional ni
  certificación de dispositivo.
- Las 12 secciones están **nominalmente cubiertas**, con 8 parciales y 1 bloqueada; cobertura de
  página ≠ paridad de comportamiento.
- Ninguna clave queda reconciliada: los 6 candidatos son propuestas, no pruebas.
- Los valores observados en XML (`20 horas`, `v1.7.6.1 (34 días)`, `stable`, `100%`, `Sí`…) son
  estados observados, no defaults.

## 9. Reproducción

```bash
# recuentos de secciones/páginas desde los CSV aceptados
python - <<'PY'   # o el lector equivalente
# t62/t67/t68: docs/devices/emulator-ott33/<tarea>/pages.csv
# t58/t61: docs/coordination/deepseek/REA0-256-OBSERVATIONS.tsv
PY
# claves: docs/coordination/deepseek/REA0-KEY-CONTROL-CANDIDATES.tsv (285 filas)
# implementación: app/src/main/kotlin/... + docs/UI-PARITY-MATRIX.md + docs/NAVIGATION-GRAPH.md
```

## 10. Límites

- Solo estático: no se abrió la app, ni ADB, ni AVD, ni proveedor, ni streams.
- El estado de implementación se toma de `UI-PARITY-MATRIX.md`, `NAVIGATION-GRAPH.md`, el árbol de
  módulos y los commits `5799d57`/`782efca`; no se re-ejecutó ningún test en esta tarea.
- Los recuentos de t58/t61 y de t62/t67/t68 usan reglas de medida distintas (observaciones
  interactivas vs nodos clickable/focusable): se presentan por separado y no se suman como funciones.
- Sin cambios en código, `STATE` (hash `135aee1e…`), `LEASE`, manifiestos, `docs/pages` ni
  `docs/evidence`; solo se añaden los entregables en `docs/coordination/deepseek/`.
