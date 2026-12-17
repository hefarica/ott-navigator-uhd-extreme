# REA-0 — catálogo extendido de 147 filas a 256 observaciones interactivas

Tarea **t61** (compat-engineer / DeepSeek) · attempt `697760ad` · 2026-12-12 · America/Bogota.
Base: [`REA0-GAP-MATRIX.md`](REA0-GAP-MATRIX.md) (t58, sha256 `237777dc…d6175156`), que **no se reabre**.
Auditoría **estática**: sin emulador, sin ADB, sin proveedor, sin streams. No se editaron código,
`STATE`, `LEASE`, manifiestos ni inventarios del coordinador.

## 0. Entrada y reproducción del pipeline del coordinador

| Elemento | Valor |
|---|---|
| Evidencia | `origin/rea0-audit-20261211` → `docs/pages/1761/**` (37 capturas, 62 XML, 45 PNG, manifest) |
| APK | 1.7.6.1 · `407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570` |
| Manifest | SHA-256 `fa84cc7639304f380bd1c7d5810bb4ad8286a6127844a3b7a9ca8715dde16265` |
| Herramientas del handoff | `tools/audit_pages.py` `bd51abea…`, `tools/reconcile_inventory.py` `658ba540…`, `docs/rea-review.json` `778af6b8…` |
| Tablas congeladas | `KEYS_1761.tsv` `f23aedb8…`, `LABELS_ES_EN.tsv` `d670c2db…` |

Se materializó el árbol de evidencia en un directorio temporal y se ejecutó **el pipeline del
propio coordinador** (solo lectura sobre el repositorio, salida en temporal):

```bash
git archive --format=tar origin/rea0-audit-20261211 docs/pages/1761 | tar -x -C <tmp>
python tools/audit_pages.py <tmp>/docs/pages/1761/manifest.json --out <tmp>/audit
python tools/reconcile_inventory.py --metrics <tmp>/audit/pages-metrics.json \
    --labels docs/LABELS_ES_EN.tsv --keys docs/KEYS_1761.tsv --review <rea-review.json> --out <tmp>/inv
```

Verificación de reproducción (exit 0 en ambos comandos):

- `pages-metrics.json` `372a925c…` · `page-nodes.tsv` `982f7ef7…`.
- Inventario reproducido: **181 elementos, ids idénticos 181/181, counts idénticos, 0 diferencias de
  categoría/etiqueta** frente a `docs/rea-runtime-inventory.json` del handoff. La diferencia de hash
  (`e7d384a6…` vs `18227637…`) es solo el bloque `source_provenance` con rutas del temporal.
- Los contadores reproducidos coinciden con `handoff-reconciliation-receipt.json`: **256** observaciones
  interactivas, **147** filas catalogadas (137 función + 10 navegación), **10** encabezados, **18**
  contenedores, **16** filas ambiguas, 285 claves, 0 mapeadas.

Sobre esa base se extrajo una fila por **cada** observación interactiva (no solo por cada fila
catalogada), conservando identidad, etiqueta, geometría, ancestro y hash del XML.

## 1. Entregables

| Archivo | Contenido | Bytes | SHA-256 |
|---|---|---:|---|
| `REA0-256-OBSERVATIONS.json` | 256 observaciones + 23 capturas + 16 páginas + reglas + evidencia + resumen de diferencias | 512.360 | `c73d0cbe1b9fa11488fc61f7da4d2fb0061ac5a3c0c182d1f10890422cf197c5` |
| `REA0-256-OBSERVATIONS.tsv` | tabla plana de 256 filas, 30 columnas | 220.915 | `8e449d49dcec4aad9c4ecf3547f03a4ae453b669b81715e7e6ec7f1fbfd1c69d` |
| `REA0-256-DIFF.md` | este documento (diferencias vs las 147) | — | se publica en el mensaje de entrega (§6 no puede contener el hash de sí mismo) |
| `_t61_summary.json` | resumen auxiliar (capturas, páginas, categorías, hashes) | 35.077 | `75834da46a9dbd3d0594dc3f4c30303a544eae09c021226ecb0380970912da0b` |

Columnas del TSV, una fila por observación:

`obs_id · ev_id · section · page_id · viewport · xml · xml_sha256 · node_path · resource_id ·
class · text_es · label_basis · labels_all · identity_labels · bounds · clickable · checkable ·
checked · enabled · ancestor_path · ancestor_resource_id · group_identity · identity_ambiguous ·
category · element_id · catalogued_control_row · key · default · effect · persistence`

Reglas fijas de la extracción: nodo **visible** (`visible-to-user` propio y de ancestros), rectángulo
con intersección positiva con el raster 1280×900, y `clickable=true` o `checkable=true`. `obs_id` es
`sha256(xml_sha256 | node_path)` truncado: reproducible y estable para la misma evidencia.

**Nada se inventa:** todas las filas llevan `key=SIN_CLAVE`, `default=UNKNOWN`, `effect=UNKNOWN`,
`persistence=UNKNOWN`. La etiqueta ES sale del XML (nodo título o texto del subárbol), no de una
suposición.

## 2. Diferencia agregada: 147 → 256

| Medida | Handoff (catálogo de 147) | Este catálogo | Delta | Explicación |
|---|---:|---:|---:|---|
| Páginas / viewports | 16 / 23 | **16 / 23** | 0 | mismo manifest |
| Observaciones interactivas | 256 medidas, **147 con fila** | **256 con fila** | **+109 filas** | la extensión pedida |
| Filas catalogadas de control | 147 (137 función + 10 navegación) | **147 idénticas** | 0 | no se añaden funciones nuevas |
| Encabezados | 10 elementos | **10** (9 con observación + 1 anclado en texto) | 0 | separados |
| Contenedores | 18 elementos | **18** | 0 | separados |
| Elementos totales | 181 | **181** (ids idénticos) | 0 | reproducción exacta |
| Filas de control ambiguas | 16 | **16** (34 observaciones ambiguas) | 0 | conservadas |
| Repeticiones por viewport | grupos 160–174 | **82** marcadas (72 control + 10 encabezado) | +82 | 256 obs → 174 elementos |
| Claves asignadas | 0 | **0** | 0 | `SIN_CLAVE` |
| Defaults / efectos / persistencia | UNKNOWN | **UNKNOWN** | 0 | no se inventan |
| Filas sin etiqueta ES | n/d | **33** (18 contenedores + 15 controles-ícono) | — | identidad por resource-id/bounds/nodo |

Descomposición exacta del delta **+109**:

- **+72** observaciones son repeticiones en otro viewport de una fila catalogada ya contada
  (219 observaciones de control sobre 147 filas).
- **+37** observaciones corresponden a anclas **no catalogadas** como control: 19 de encabezado
  (9 elementos) y 18 de contenedor (18 elementos).
- 72 + 37 = **109** = 256 − 147.

## 3. Reparto por categoría (observaciones → elementos)

| Categoría | Observaciones | Elementos distintos | ¿Fila catalogada? |
|---|---:|---:|---|
| CONTROL | 203 | 131 | sí |
| ACTION | 6 | 6 | sí |
| MENU | 6 | 6 | sí (navegación) |
| NAVIGATION | 4 | 4 | sí (navegación) |
| HEADER | 19 | 9 | no (encabezado) |
| CONTAINER | 18 | 18 | no (contenedor) |
| **Total observado** | **256** | **174** | 147 catalogadas + 27 no catalogadas |

Fuera de las 256 observaciones quedan **7 elementos anclados en texto no interactivo** (6 `TEXT` +
1 `HEADER` "Xtream Codes"): 174 + 7 = **181** elementos del inventario, todos reproducidos.

## 4. Detalle por página (16 páginas, 23 viewports)

| Sección | Página | Viewports | Observaciones | Elementos | Filas catalogadas |
|---|---|---:|---:|---:|---:|
| proveedor | anadir | 1 | 13 | 13 | 10 |
| proveedor | lista | 1 | 6 | 6 | 6 |
| proveedor | detalle | 1 | 8 | 8 | 7 |
| proveedor | propiedades | 3 | 54 | 25 | 18 |
| proveedor | conexiones_maximas | 2 | 42 | 23 | 21 |
| datos-del-proveedor | xtream_codes | 1 | 7 | 7 | 7 |
| datos-del-proveedor | m3u | 2 | 8 | 6 | 6 |
| datos-del-proveedor | generico | 1 | 4 | 4 | 4 |
| datos-del-proveedor | ajustes | 2 | 14 | 9 | 7 |
| datos-del-proveedor | gestion_canales | 1 | 7 | 7 | 5 |
| datos-del-proveedor | categorias | 1 | 5 | 5 | 4 |
| datos-del-proveedor | canales | 1 | 8 | 8 | 7 |
| datos-del-proveedor | actualizacion | 2 | 28 | 16 | 12 |
| datos-del-proveedor | procesamiento | 1 | 12 | 12 | 11 |
| datos-del-proveedor | red | 1 | 6 | 6 | 5 |
| indice | ajustes | 2 | 34 | 19 | 17 |
| **Total** | | **23** | **256** | **174** | **147** |

## 5. Igualdad con el handoff y separación pedida

- **147/147 filas conservadas**: `handoff_rows_preserved=147`, `handoff_rows_missing=[]`.
- **181/181 ids de elemento idénticos** (no solo los 147): misma categoría y etiqueta, 0 diferencias.
- **16 filas de control ambiguas** reproducidas (34 observaciones ambiguas en total; las demás
  ambiguas son contenedores/encabezados). La ambigüedad se marca, no se resuelve por suposición.
- **Encabezados y contenedores separados** desde el origen: 10 y 18 elementos, con su razón
  (`XML_DISABLED_SUBTITLE`, `HEURISTICA_GEOMETRICA`, `REVISION_EXPLICITA`).
- **Base de clasificación, transparente**: 22 elementos con `REVISION_EXPLICITA` (las dos páginas
  revisadas y las filas del handoff), 125 controles con `TIPO_UNKNOWN` (sin revisar), 17 contenedores
  `HEURISTICA_GEOMETRICA`, 7 encabezados `XML_DISABLED_SUBTITLE`, 3 acciones
  `XML_TIPO_ACCION_DESCONOCIDA`, 2 `XML`, 5 textos `XML_NO_INTERACTIVO`.
- **Ningún tipo funcional se eleva**: `CONTROL`/`ACTION`/`MENU`/`NAVIGATION` son categorías de
  catálogo, no prueba de efecto. Siguen 0 efectos y 0 persistencia.

## 6. Evidencia (SHA-256)

| Archivo | SHA-256 |
|---|---|
| `docs/pages/1761/manifest.json` (origin) | `fa84cc7639304f380bd1c7d5810bb4ad8286a6127844a3b7a9ca8715dde16265` |
| `pages-metrics.json` reproducido | `372a925cc2b132c4d71d4df3ec94486e27ff632db89f26fe5a4f6e9e33c424a5` |
| `page-nodes.tsv` reproducido | `982f7ef747e055f3741dd1aad72e5707cbbd1f083c55e15ed1923fa175ba8854` |
| Inventario reproducido | `e7d384a68768cb4f0615f094672de4deeb8967cfdb45c03a02f849b65c6610e3` |
| Inventario del handoff | `1822763739d45b590c635ca0e0e020500c828c66dc0a3410e0cb306366506427` |
| `docs/rea-review.json` | `778af6b81fd19d66a4445dd00556ab2a6cdafd774771d2cd8bf67888413f46a1` |
| `docs/KEYS_1761.tsv` | `f23aedb8f690bfdf62da9d706d9fecf814dc7a7c1a4fdc61775af6d131e21cb8` |
| `docs/LABELS_ES_EN.tsv` | `d670c2dbf64a463a1cf864f022921b18e06ef04ac1f659d2ee1cb301802fed1c` |
| `tools/audit_pages.py` | `bd51abeabb2d292917de8d5d6a79c63ba6bf2917d33253c27222ba8cf17fd24a` |
| `tools/reconcile_inventory.py` | `658ba5408f1208f3a6117a3dda1da09c35d519b56b9228c4663366e56447a7ea` |

Cada fila del TSV cita además el `xml_sha256` de su captura y el `png_sha256` en el JSON, de modo
que cualquier fila se puede re-verificar contra el blob de la rama.

## 7. Límites

- Auditoría **estática**; no se ejecutó la app, ni ADB, ni proveedor, ni streams. 0 efectos, 0
  persistencia: los valores siguen siendo `UNKNOWN` por diseño.
- Las categorías de las 13 páginas sin revisión explícita son heurísticas del propio reconciliador
  (125 `TIPO_UNKNOWN`); no son prueba funcional. Marcadas fila a fila en `category_basis`.
- 33 observaciones no tienen etiqueta ES: son contenedores `click_catcher` e íconos (`back`,
  `extra_btn`, `manage_help`…). Se conservan con resource-id, bounds y `node_path`.
- 0 `checkable`/0 `checked`: no existe todavía evidencia de estado booleano (brecha P0-2 de t58).
- No se editaron el manifest, `STATE`, `LEASE`, código ni inventarios del coordinador; la evidencia
  se materializó solo en un directorio temporal.
