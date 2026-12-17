# REA-0 — Protocolo de captura de estados, efectos y restauración (Q1/Q2/Q3/Q5/Q6/Q7/Q10)

Tarea **t66** (compat-engineer / DeepSeek) · attempt `d766a6bc` · 2026-12-12 · America/Bogota.
**Diseño, no ejecución.** No se abrió emulador, ADB, proveedor ni streams; no se editó código,
`STATE`, `LEASE` ni manifiestos. Base: [`REA0-KEY-CAPTURE-QUESTIONS.md`](REA0-KEY-CAPTURE-QUESTIONS.md),
[`REA0-KEY-CONTROL-CANDIDATES.tsv`](REA0-KEY-CONTROL-CANDIDATES.tsv) (t65) y
[`REA0-256-OBSERVATIONS.tsv`](REA0-256-OBSERVATIONS.tsv) (t61) — **no se reabren**.

Casos ejecutables: [`REA0-EFFECT-CASES.tsv`](REA0-EFFECT-CASES.tsv) (22 casos, 25 columnas). Este
documento fija la evidencia que **acepta** un estado, la que solo acepta un **efecto** y la que
**no** acepta nada.

## 0. Objetivo y no-objetivos

**Objetivo:** pasar de **candidato** (etiqueta + fila, t65) a **reconciliado** (clave↔control con
estado observado, efecto medido y persistencia comprobada), con un caso por fila y criterios
PASS/FAIL/INDETERMINADO decidibles por un tercero.

**No-objetivos explícitos:**

- Este protocolo **no** establece «defaults de fábrica». Registra **valor inicial observado (S0)**,
  valor tras la acción (S1) y valor restaurado (S0′). Un default de fábrica exigiría una instalación
  limpia medida y una autorización aparte; aquí no se infiere nunca.
- **No** se elude la licencia premium: ni parcheo, ni compra simulada, ni APK alterada. Si la fila
  está bloqueada, el caso es `INDETERMINADO_BLOQUEADO_PREMIUM`.
- **No** se toca el proveedor ni se reproduce nada: solo pantallas de ajustes. Prohibido pulsar
  `ACTUALIZAR AHORA`, `Conectar`, `Recargar datos` o cualquier fila que abra conexión/sesión.
- **No** se escribe en el almacén de preferencias: se **lee** (si está permitido) y se restaura
  **por UI**.

## 1. Modelo de evidencia

| Nivel | Qué es | Acepta estado | Acepta efecto | Acepta default |
|---|---|---|---|---|
| **EV-STATE-XML** | nodo visible del subárbol de la fila con `checkable=true` y `checked=true\|false` | **SÍ** | sí | no |
| **EV-STATE-PREF** | lectura del almacén de preferencias de la app (run-as o `adb root` autorizado) que muestra la clave serializada con su valor en D0/D1/D2/D4 | **SÍ** (con la clave y su serialización) | sí | **no** (sería valor inicial, no default) |
| **EV-EFFECT-PAIR** | par antes/después (XML+PNG) de la **misma** fila donde un observable visible cambia y la acción inversa lo devuelve | solo si un extremo se conoce por EV-STATE-* | **SÍ** | no |
| **EV-EFFECT-PREF-DIFF** | diff de preferencias en la ventana de la acción donde **exactamente una** clave cambia y la inversa la devuelve, repetido 2 veces | **SÍ** (atribución causal) | **SÍ** | no |
| **EV-NONE** | el tap no produce cambio observable ni en preferencias | no | no (rechaza el candidato) | no |

**Regla de oro:** una coincidencia de texto, una etiqueta o un candidato t65 **no son evidencia de
estado**. Sin `EV-STATE-XML`, `EV-STATE-PREF` o `EV-EFFECT-PREF-DIFF`, el estado queda `UNKNOWN`
aunque el efecto se mida.

### 1.1 ¿Está disponible EV-STATE-PREF?

Comprobación previa (una vez por sesión, con la lease):

```bash
# 1) ¿la app es debuggable? El APK oficial 1.7.6.1 es un release: se espera que NO.
adb shell run-as studio.scillarium.ottnavigator ls shared_prefs      # exit != 0 => no disponible
# 2) ¿el AVD permite root? (imagen userdebug; requiere autorización del coordinador)
adb root && adb shell id                                            # uid=0 => lectura posible
adb shell ls -l /data/data/studio.scillarium.ottnavigator/shared_prefs/
adb exec-out cat /data/data/studio.scillarium.ottnavigator/shared_prefs/<archivo>.xml > D0.xml
```

- Si (1) o (2) funcionan: **EV-STATE-PREF disponible**; se exige D0 y D1 por paso, con hash, y que
  la clave aparezca en el diff.
- Si ninguno: **EV-STATE-PREF no disponible**; los casos solo pueden aspirar a `PASS_EFFECT`, y el
  estado queda `INDETERMINADO_SIN_FUENTE_DE_ESTADO`. No se sustituye por una suposición.
- `adb backup` no se usa (API 33 lo ignora) y no se modifica el APK ni el almacén.

## 2. Gramática de pasos (idéntica en todos los casos)

| Paso | Acción | Evidencia |
|---|---|---|
| **P0** | precondición: pagina estable, fila visible (`element_id`), sin diálogo, premium documentado, lease tomada | nota de sesión |
| **B0/D0** | captura base (XML+PNG) + dump de preferencias (si disponible) | `ev_id` + hashes |
| **A1** | acción: foco DPAD a la fila + OK (un tap); esperar UI estable (dos dumps consecutivos idénticos) | — |
| **B1/D1** | captura + dump post-acción | `ev_id` + hashes |
| **A2** | acción inversa (segundo tap o selección del valor inicial) | — |
| **B2/D2** | captura + dump de la inversión | `ev_id` + hashes |
| **F1** | `adb shell am force-stop studio.scillarium.ottnavigator`; relanzar; abrir la misma página | — |
| **B3/D3** | captura + dump tras force-stop/relanzado | `ev_id` + hashes |
| **R1** | restauración explícita al valor inicial si algo quedó cambiado | — |
| **B4/D4** | verificación de restauración: `B4 == B0` y `D4 == D0` | comparación textual/hash |

**Convención de `ev_id` y `page_id`:** cada paso es una captura nueva del manifiesto, con
`page_id` sufijado para mantener única la terna (`section`, `page_id`, `viewport`):
`<base>__a1`, `__a2`, `__f1`, `__r1`; `ev_id` = `REA1761-<section>-<sufijo>_<detalle>` (p. ej.
`REA1761-datos-del-proveedor-a1_actualizacion_live_open`). Recibo de dump con ruta única
`/sdcard/rea-<entero>.xml`, exit 0 y confirmación exacta; hash en el manifiesto; sin sobrescribir.

## 3. Escaleras por tipo (Q2/Q3 y equivalentes)

### 3.1 BOOLEAN — hoy 0 `checkable`/0 `checked` (Q2)

Escalera obligatoria, en orden, sin saltos:

1. **H1 — XML:** buscar en el subárbol de la fila (incluido lo que aparezca tras el primer tap) un
   nodo con `checkable=true`; si existe, `checked` da el estado (EV-STATE-XML). La captura actual no
   lo muestra: puede estar en un hijo que sólo se materializa con foco o en un diálogo.
2. **H2 — par de capturas:** si no hay `checkable`, buscar un observable que cambie de forma
   atribuible: texto de resumen, icono, subtítulo, orden de una lista de opciones. Dos capturas
   inversas son `EV-EFFECT-PAIR`.
3. **H3 — preferencia:** si no hay observable, dump de preferencias antes/después (EV-STATE-PREF).
   Es la única vía que acepta estado cuando H1 y H2 fallan.
4. Si H1, H2 y H3 fallan: `FAIL` (la fila no es el control) o
   `INDETERMINADO_SIN_FUENTE_DE_ESTADO` si la UI simplemente no representa el estado.

### 3.2 INTEGER — pickers (Q3)

1. `A1` abre el selector: **B1 registra la lista completa de opciones y cuál está marcada** (el
   mapeo opción→valor es evidencia y debe guardarse).
2. `A2` elige una opción **distinta** de la inicial y **reversible**.
3. `D1` debe mostrar la clave con el valor de la opción elegida (`EV-STATE-PREF`); sin dump, el
   resumen nuevo es `EV-EFFECT-PAIR`.
4. `A2/R1` vuelve a la opción inicial y `D4 == D0`.
5. El texto observado en t65 («20 horas») se trata como **S0 observado**, no como default.

### 3.3 STRING / NO_DECLARADO

1. `A1` abre editor o picker; `B1` documenta el tipo real de control (editor de texto, lista,
   diálogo).
2. `A2` introduce un valor **de prueba reversible** (nunca una credencial real, nunca una URL
   autenticada) o elige otra opción.
3. `D1` registra la serialización exacta de la clave (para `NO_DECLARADO`, esto descubre el tipo:
   texto, entero o estructura) → `EV-STATE-PREF`.
4. `R1` restaura el valor inicial (borrar el de prueba) y `D4 == D0`.
5. Para `proxy_url`: jamás dejar un proxy configurado; si la restauración falla, parar y reportar.

### 3.4 ACTION (sin clave)

Solo `EV-EFFECT-PAIR`: el resultado declarado de la acción (diálogo, navegación, cambio) y su
repetibilidad. Nunca se ejecuta una acción destructiva (borrar datos, restaurar, recargar).

## 4. Criterios de decisión

| Resultado | Condición exacta |
|---|---|
| **PASS_STATE** | `D0→D1` cambia **esa** clave (o `checked` cambia en la fila) y `D2/D4` la devuelve a S0; la fila es el `element_id` del candidato; force-stop conserva S0. Clave y control quedan **reconciliados**; el valor S0 queda como «valor inicial observado», no como default. |
| **PASS_EFFECT** | `B0→B1→B2` muestra un cambio visible **atribuible a la acción** y su inversión, sin fuente de estado. Se reconcilia el **efecto**; el estado sigue `UNKNOWN`. |
| **FAIL** | Tras `A1`: no hay cambio observable ni en preferencias, **o** cambia una clave distinta sin que la candidata cambie, **o** la fila abre otra página/acción. El candidato se rechaza con el motivo. |
| **INDETERMINADO_BLOQUEADO_PREMIUM** | La fila muestra «Esta función requiere premium» y no hay perfil premium legítimo. Se conserva la captura del aviso como evidencia del bloqueo. |
| **INDETERMINADO_SIN_FUENTE_DE_ESTADO** | H1/H2/H3 no disponibles: solo puede registrarse efecto (o nada). |
| **INDETERMINADO_RESTAURACION** | No se puede volver a S0: se detiene el caso, no se cierra la página y se reporta el estado alterado al coordinador. |
| **INDETERMINADO_LEASE** | Sin lease de ADB/UI o la UI fue tomada por otro operador. |

Regla de repetición: un `PASS_STATE`/`PASS_EFFECT` debe ser **repetible una segunda vez** en la
misma sesión (A1′→B1′ igual a A1→B1). Sin repetición → `INDETERMINADO`.

## 5. Q1 — premium sin eludir licencia

- **No** se parchea el APK, no se simula compra, no se toca `shared_prefs` para activar premium.
- Opciones admitidas: (a) el coordinador documenta un perfil ott33 con premium **legítimo** y su
  recibo; (b) se acepta `INDETERMINADO_BLOQUEADO_PREMIUM` y se publica el bloqueo con la captura
  del aviso (ya existe en `datos-del-proveedor/49_red.xml` y `44_actualizacion.xml`).
- Afecta a `doh`, `epg_reread`, `vod_reread`, `proxy_url` y a la sección **Grabaciones**.
- Hasta que se decida, esos 4 candidatos **no** pueden pasar de `PROPUESTO` a `reconciliado`.

## 6. Q5 — secciones que faltan: plan de captura

Orden por valor: **Reproductor** (26 claves con binding), Tele-guía EPG (5), Estilo visual (5),
Ajustes de listas (4), Grabaciones (premium), Acceso y control parental (2), General (2), Pantalla
principal, Biblioteca multimedia, Controles.

Por sección (casos `S-01`…`S-10`):

1. Entrar por la fila del índice (la raíz no se adivina: se navega con la UI).
2. Capturar la raíz (B0) y **enumerar** las filas visibles; cada fila-menu que abra página propia se
   captura como subpágina.
3. Scroll hasta que dos capturas consecutivas no cambien; cada scroll es un viewport nuevo.
4. Volver al índice; sin cambiar ajustes.
5. **Aceptación de sección CAPTURADA:** raíz + todas las subpáginas alcanzables con PNG/XML y hash
   verificado en el manifiesto, y filas enumeradas. Si el índice bloquea la sección, se captura el
   aviso y queda `INDETERMINADO_BLOQUEADO_PREMIUM`.
6. Tras capturar, se re-ejecuta el reconciliador (t61) y se vuelven a proponer candidatos (t65).

Ninguna sección se marca CAPTURADA por su nombre del índice: el índice solo acredita nombres.

## 7. Q7 — las 191 claves sin binding: atribución runtime

Caso `U-01`. Sin etiqueta no hay candidato; la vía es **causal**:

1. Con preferencias legibles, `D0` completo (todas las claves serializadas, con hash).
2. Una acción por vez (un tap), `D1` inmediato; **diff exacto** D0→D1.
3. Si **exactamente una** clave cambia y la acción inversa la devuelve (D2), y se repite dos veces,
   la clave queda atribuida a esa fila (`EV-EFFECT-PREF-DIFF`) → `PASS_STATE_RUNTIME`.
4. Si cambian varias claves, no se aísla ninguna: `FAIL` de aislamiento (no se inventa una
   atribución).
5. Sin preferencias legibles: `INDETERMINADO_SIN_FUENTE_DE_ESTADO`; alternativa = extracción
   estática v3 autorizada (fuera de este protocolo).

## 8. Q10 — `codec_exo_as` duplicado

Dos definiciones para una clave (95 defs / 94 claves). Antes de ejecutar: el coordinador confirma si
ambas apuntan al **mismo campo** serializado o a dos campos distintos.

- Mismo campo: **un solo caso** (plantilla `T-BOOL`) citando ambos `binding_id`.
- Campos distintos: **dos casos** separados y la clave→campo queda `PENDIENTE` hasta evidencia.
- Prohibido publicar dos filas de evidencia para la misma clave sin resolver el campo.

## 9. Seguridad, limpieza y evidencia

- Solo pantallas de ajustes; **cero** proveedor, streams, zapping o reproducción.
- Prohibido `ACTUALIZAR AHORA`, `Conectar`, `Recargar datos`, `Restaurar al estado original`,
  `Eliminar datos`. Si un caso los abre por error: cerrar sin confirmar y reportar.
- Cada paso con su recibo de dump (ruta única, exit 0, confirmación exacta), hash de XML y PNG, y
  entrada en el manifiesto; nunca sobrescribir evidencia.
- Al cerrar cada caso: misma página, mismo estado (`B4 == B0`, `D4 == D0`). Si no, parar y reportar.
- Credenciales: no se capturan valores reales; los valores de prueba se enmascaran.
- Tiempo máximo por caso: 10 min y 40 acciones; superado → `INDETERMINADO`.

## 10. Índice de casos (`REA0-EFFECT-CASES.tsv`, 22 filas × 25 columnas)

| Caso | Tipo | Clave / alcance | Estado inicial |
|---|---|---|---|
| `C-01` | candidato concreto | `live_reread` · actualizacion · `REA1761-d67b2b706ec9` | PROPUESTO (sin premium) |
| `C-02` | candidato concreto | `studio_cdc` · propiedades · `REA1761-3feec2505dae` | PROPUESTO (sin premium) |
| `C-03` | candidato concreto | `doh` · red · `REA1761-3f2c15d40137` | bloqueado premium |
| `C-04` | candidato concreto | `epg_reread` · actualizacion · `REA1761-4e758e1e1387` | bloqueado premium |
| `C-05` | candidato concreto | `vod_reread` · actualizacion · `REA1761-9cbfbdaabad0` | bloqueado premium |
| `C-06` | candidato concreto | `proxy_url` · red · `REA1761-46e4c66e770e` | bloqueado premium |
| `T-BOOL` | plantilla | 38 claves BOOLEAN con binding | PLANTILLA |
| `T-INT` | plantilla | 32 claves INTEGER con binding | PLANTILLA |
| `T-STR` | plantilla | 21 claves STRING con binding | PLANTILLA |
| `T-ACTION` | plantilla | filas ACTION (efecto sin clave) | PLANTILLA |
| `S-01`…`S-10` | captura de sección | 10 secciones del índice | PROPUESTO (`S-08` probable bloqueo premium) |
| `U-01` | runtime | 191 claves sin binding | PROPUESTO |
| `D-01` | duplicado | `codec_exo_as` | requiere decisión |

Cada fila del TSV lleva: precondición, acción, observable antes, observable después, acción inversa,
restauración, paso force-stop, evidencia de estado exigida, criterio PASS/FAIL/INDETERMINADO,
artefactos, cadena de `ev_id` y estado actual.

## 11. Lo que este protocolo no afirmará nunca

- No llamará «default» a S0: es el **valor inicial observado** de esta sesión.
- No llamará «reconciliada» a una clave sin `PASS_STATE` (o `PASS_STATE_RUNTIME` en `U-01`).
- No llamará «efecto» a una coincidencia de etiqueta: el efecto exige cambio medido e inversión.
- No declarará PASS una fila premium bloqueada: será `INDETERMINADO_BLOQUEADO_PREMIUM`.
- No convertirá una captura de sección en paridad funcional: CAPTURADA ≠ RECONCILIADA ≠ FUNCIONAL.

## 12. Verificación de este entregable

- `REA0-EFFECT-CASES.tsv`: 22 casos (6 concretos + 4 plantillas + 10 secciones + 1 runtime + 1
  duplicado), 25 columnas, todas las filas con PASS/FAIL/INDETERMINADO y restauración.
- Sin cambios en `STATE` (sha256 `135aee1e…`), `LEASE`, manifiestos, `docs/pages` ni `docs/evidence`.
- Ningún paso de este documento se ha ejecutado: todos los casos están en `PROPUESTO`/`PLANTILLA`.
