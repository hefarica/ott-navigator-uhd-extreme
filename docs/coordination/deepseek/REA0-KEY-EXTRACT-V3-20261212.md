# REA-0 — Extracción estática v3: 191 claves sin binding + 47 UNKNOWN de t97 (2026-12-12)

Tarea **t98** (compat-engineer / DeepSeek) · attempt `0793dd7a` · 2026-12-12 · America/Bogota.
**REA-0 sigue ABIERTO.** Extracción estática sobre el APK oficial 1.7.6.1 identificado por hash;
sin UI, ADB, proveedor ni streams, sin mutar `studio.scillarium`, `STATE.md`, `LEASE`, manifiestos
ni documentos de otros. No se declara ningún default ni efecto.

Matriz: [`REA0-KEY-EXTRACT-V3-20261212.tsv`](REA0-KEY-EXTRACT-V3-20261212.tsv) (238 filas × 25 columnas).

## 0. Artefacto e identidad

| Elemento | Valor |
|---|---|
| APK | `official-standalone.apk`, **24.261.161 B**, SHA-256 **`407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570`** (re-verificado en esta tarea) |
| DEX extraídos del APK (coinciden byte a byte) | `classes.dex` `84ced4d9…`, `classes2.dex` `ff8452a9…`, `classes3.dex` `cc8c9f25…`, `classes4.dex` `d03a490f…` |
| Registro de claves | `docs/KEYS_1761.tsv` (285 claves; campo, dex, pc, máscara, tipo, scope) |
| Bindings v2 | `settings-bindings-proposal-v2.tsv` (95 definiciones / 94 claves) |
| Suplemento v3 del coordinador | `settings-bindings-supplement-v3.json` (8 bindings nuevos; 102 claves únicas con binding) |
| Referencias estáticas | `settings-map-allrefs.json` (115.071 métodos recorridos; 28 claves objetivo; 66 métodos candidatos) |
| Estado previo | `REA0-KEY-MAP-20261212.tsv` (t97: 46 RECONCILIADO, 1 CANDIDATO, 47 UNKNOWN con binding, 191 sin binding) |

## 1. Hallazgo que condiciona el método: las claves no son literales del DEX

`KEYS_METHOD_1761.md` §R0.3 documenta que los nombres y las claves del registro `Lyy3;` se
obtienen de **tablas cifradas** (`char[]`, `int[]`, `int[]`, `byte[]`) en helpers `a(int): String`
de `classes4.dex`, con una máscara de 256 B en `assets/strings_index.dat`
(SHA-256 `62d05cbb…fc946`). Por eso una búsqueda de la cadena de la clave en el DEX **no es
evidencia válida**:

- sonda de control ejecutada en esta tarea: `clave + NUL` en los cuatro DEX → **0/238** claves
  encontradas como literal (solo coincidencias accidentales de subcadenas como `codec`).
- sonda de `enum_name` → 18/285 coincidencias accidentales; tampoco es señal.

En consecuencia la atribución v3 se hace por **campo/enum, builder, callback de etiqueta y
co-ocurrencia de recursos**, no por texto de la clave.

## 2. Capas de evidencia y estados

| Capa | Qué prueba | Uso |
|---|---|---|
| L1 binding v2/v3 (campo↔recurso de etiqueta↔builder) | que la clave alimenta una etiqueta concreta | `RECONCILIADO_ESTATICO_V3` solo si además se halla el control capturado con esa etiqueta; si no, `UNKNOWN` con etiqueta |
| L2 co-ocurrencia estática (clave + recurso en el mismo método) | que la clave y unos recursos conviven en un método | `CANDIDATO_COOCURRENCIA` (LOW), nunca prueba control↔clave |
| L3 fila de registro (`field`, `dex`, `pc`, `constructor_mask`, tipo, scope) | existencia y forma de la preferencia | evidencia de soporte; módulo inferido por semántica |
| L4 texto de etiqueta en página capturada | que la fila existe en una captura | base del `RECONCILIADO` estático |

`state` es granular; `state_binary` da el binario pedido (`RECONCILIADO` / `UNKNOWN`).
`default_estado` y `efecto_estado` son **UNKNOWN en las 238 filas**: no se ha observado ningún
default ni efecto, y el default estático del registro queda excluido por indicación de la tarea.

## 3. Resultado global (238 filas = 191 sin binding + 47 UNKNOWN de t97)

| Estado | Filas |
|---|---:|
| **RECONCILIADO_ESTATICO_V3** (binding + control capturado) | **5** |
| CANDIDATO_COOCURRENCIA (referencias estáticas, sin control) | 8 |
| UNKNOWN con binding v2/v3 y etiqueta no capturada | 42 |
| UNKNOWN sin binding (183; solo registro) | 183 |
| Total | **238** |

Desglose por binding: 47 solo-v2, 8 v3-nuevos, 183 sin binding. El suplemento v3 del coordinador
fija en **183** las claves del registro sin binding en los builders seleccionados, coherente con
esta tabla (285 − 102 con binding).

## 4. Las 5 claves reconciliadas en v3

Etiquetas resueltas por el suplemento v3 que **sí** aparecen en páginas ya capturadas:

| Clave | Etiqueta v3 | Página (captura) | Control | Bounds | Confianza |
|---|---|---|---|---|---|
| `ua` | HTTP User-Agent | Datos del proveedor/red | `menu_item_holder` | `[700,78][1266,123]` | HIGH |
| `mdalng` | Idioma de la pista (Audio) | Reproductor/17_reproductor_sub_sonido | `menu_item_holder` | `[700,145][1266,212]` | HIGH |
| `mdalngsub` | Idioma de la pista (Subtítulos) | Reproductor/17_reproductor_sub_sonido | `menu_item_holder` | `[700,212][1266,279]` | HIGH |
| `auto-sys-pip` | ⌂ Entrar automáticamente en el modo imagen en imagen… | Reproductor/08_reproductor_top2 | `menu_item_holder` | `[700,403][1266,494]` | HIGH |
| `ch-sort-fb` | Ordenar canales por (con menor prioridad) | Ajustes de listas/20_listas_sub_orden | `menu_item_holder` | `[700,145][1266,212]` | HIGH |

Cada fila del TSV cita el XML y su SHA-256. **No se acredita estado/efecto**: que la etiqueta
identifique la fila no prueba que la clave esté detrás de ese control en runtime; eso exige el
protocolo t66.

Los otros 3 bindings v3 (`child-code`, `api-tqa`, `desc-all`) tienen etiqueta resuelta pero **no**
aparecen en las páginas capturadas → siguen UNKNOWN.

## 5. Los 8 candidatos por co-ocurrencia estática

`settings-map-allrefs.json` (alcance declarado: "candidate co-occurrence only, NOT proven
control-to-key mapping") aporta 8 claves del objetivo con métodos donde conviven clave y recursos:

| Clave | Métodos | Recursos co-ocurrentes (muestra) |
|---|---|---|
| `afr-twins` | 1 | — |
| `afrr` | 1 | — |
| `codec_exo_tun` | 1 | — |
| `codec_vlc_q` | 1 | — |
| `ign-l-codec` | 1 | `arch_ask_leave_ask`, `btn_ignore`, `do_not_offer_any_more`, `error_stream_not_reachable` |
| `pla_time` | 1 | `applies_to_category_of_item`, `applies_to_every_category`, `applies_to_final_ch_list` |
| `prev_vc` | 1 | — |
| `retry-buf` | 1 | `error_occurred`, `hud_short_bright`, `hud_short_seeking`, `player_state_*` |

Son **candidatos**, no reconciliaciones: la co-ocurrencia no demuestra que el recurso sea el
control de la clave. Módulo probable: Reproductor.

## 6. Módulo probable (inferido por semántica, no evidencia)

Distribución de `module_inferred` sobre las 238 filas: Reproductor 59, Biblioteca multimedia 27,
Tele-guía EPG 13, Ajustes de listas 13, Grabaciones 12, Pantalla principal 8, Proveedor/Datos 7,
General 7, Estilo visual 7, parental 5, sin módulo 80. **Es una inferencia léxica** sobre
clave+enum+etiqueta; se marca como tal y no sustituye a una pantalla capturada ni a un control.

## 7. Qué cambia respecto a t97

- t97 dejó 191 sin binding + 47 UNKNOWN = 238. v3 **mueve 5 de esas 238 a RECONCILIADO**
  (`ua`, `mdalng`, `mdalngsub`, `auto-sys-pip`, `ch-sort-fb`) por el suplemento v3 + captura.
- 8 quedan como candidatos por co-ocurrencia; 225 siguen UNKNOWN (42 con etiqueta v2/v3 no
  capturada + 183 sin binding).
- El total reconciliado estático del registro pasa de **46 (t97)** a **51** (46 + 5), siempre
  estático, nunca runtime.
- Actualización **por referencia**: no se sobrescribe el TSV de t97 ni documentos ajenos.

## 8. Evidencia y hashes

| Elemento | SHA-256 |
|---|---|
| APK oficial | `407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570` |
| `classes.dex` / `classes2.dex` / `classes3.dex` / `classes4.dex` | `84ced4d9…`, `ff8452a9…`, `cc8c9f25…`, `d03a490f…` |
| `settings-bindings-supplement-v3.json` | el suplemento cita `source_proof_v2_sha256`; su contenido se usó tal cual |
| `settings-map-allrefs.json` | 115.071 métodos; 66 candidatos; alcance "co-occurrence only" |
| `KEYS_1761.tsv` | `f23aedb8f690bfdf62da9d706d9fecf814dc7a7c1a4fdc61775af6d131e21cb8` |
| `REA0-KEY-MAP-20261212.tsv` (t97) | `4d6e241a706c6c4b4baa00684a7e321c04443c25c4ecba54c540feeaf10b645f` |
| `REA0-KEY-EXTRACT-V3-20261212.tsv` | se publica en la entrega |

## 9. Límites

- Solo estático: sin ejecución, sin runtime, sin efectos, sin defaults, sin persistencia.
- `RECONCILIADO` aquí = etiqueta del binding v3 + control con esa etiqueta en una captura; no
  acredita que la clave esté operativa en ese control.
- 183 claves siguen sin binding en los builders seleccionados; solo runtime (t66) o una extracción
  v4 de los helpers cifrados podría atribuirlas.
- La co-ocurrencia no es prueba (alcance explícito del artefacto del coordinador).
- 80 filas sin módulo inferido; el módulo inferido no es evidencia.
- Sin cambios en código, `STATE` (hash `135aee1e…`), `LEASE`, manifiestos ni documentos ajenos.
- **REA-0 no está cerrado**: 0 efectos, 0 persistencia, 0 defaults medidos y 225 de estas 238
  claves siguen UNKNOWN.

## 10. Reproducción

```bash
# 1) verificar APK: sha256 == 407d4cbb…f27570
# 2) cargar KEYS_1761.tsv, bindings v2, supplement-v3.json, map-allrefs.json, KEY-MAP (t97)
# 3) indexar controles clickable de t62/t67/t68 (bottom_sheet_path) + 256 observaciones t58/t61
# 4) por clave objetivo: binding v3 -> etiqueta; buscar control con esa etiqueta;
#    si no, co-ocurrencia allrefs; si no, registro (field/dex/pc/mask)
# 5) estado binario: RECONCILIADO solo con control capturado; default/efecto siempre UNKNOWN
```
