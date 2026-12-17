# REA-0 — Candidatos de reconciliación clave↔control (94 bindings / 256 observaciones)

Tarea **t65** (compat-engineer / DeepSeek) · attempt `7c06062b` · 2026-12-12 · America/Bogota.
Base: [`REA0-256-OBSERVATIONS.tsv`](REA0-256-OBSERVATIONS.tsv) (t61) y
[`REA0-GAP-MATRIX.md`](REA0-GAP-MATRIX.md) (t58) — **no se reabren**. Auditoría estática; sin
emulador, ADB, proveedor ni streams. No se editó código, `STATE`, `LEASE` ni manifiestos.

## 0. Entrada

| Fuente | Uso | SHA-256 |
|---|---|---|
| `REA0-256-OBSERVATIONS.tsv` | 256 observaciones interactivas (texto ES, resource-id, bounds, ancestro, xml+hash) | `8e449d49dcec4aad9c4ecf3547f03a4ae453b669b81715e7e6ec7f1fbfd1c69d` |
| `KEYS_1761.tsv` | 285 claves (tipo y ámbito de default) | `f23aedb8f690bfdf62da9d706d9fecf814dc7a7c1a4fdc61775af6d131e21cb8` |
| `LABELS_ES_EN.tsv` | 1.713 etiquetas (texto ES → recurso) | `d670c2dbf64a463a1cf864f022921b18e06ef04ac1f659d2ee1cb301802fed1c` |
| `settings-bindings-proposal-v2.tsv` (origin) | 95 definiciones key↔field↔recurso↔etiqueta; 94 claves únicas | `53a83cb08aae22447c8bf846fb84a924e0ea17d243bc0ebd1b3541adf14c446d` |

Se excluyen de la comparación las **34 observaciones del índice** (`indice/ajustes`): son filas de
navegación a sección, no controles de ajuste. Quedan **222 observaciones** de control evaluadas.

**Nota de identidad de observación:** `obs_id` es content-addressed
(`sha256(xml_sha256 | node_path)`), y dos pares de capturas tienen XML **byte-idéntico**
(`indice/28` ≡ `indice/37` y `proveedor/31_propiedades` ≡ `proveedor/35_cancelar_conexiones`). Por
eso las 256 filas contienen **214 `obs_id` distintos** (42 colisiones de contenido). No cambia
ningún conteo del handoff ni de t61: son 23 viewports y 256 observaciones; solo dos viewports
re-observan exactamente el mismo estado. Las citas de evidencia de este informe usan `obs_id` +
`xml_sha256`, de modo que una captura duplicada no añade ni quita prueba.

## 1. Método: señales convergentes y rúbrica

| Señal | Qué aporta | Fuerza |
|---|---|---|
| `LABEL_RESOURCE_IDENTITY` | el texto de la fila capturada coincide exactamente (NFC) con la etiqueta ES del **recurso** citado por el binding, resuelto con `LABELS_ES_EN.tsv` (la misma regla RUNTIME+STATIC del coordinador) | **fuerte** (identidad de recurso, no solo de cadena) |
| `NORMALIZED_TEXT_EQUALITY` | igualdad tras minúsculas, acentos y puntuación, cuando falla la anterior | media |
| `SINGLE_ELEMENT` / `MULTIPLE_PAGES` | la etiqueta aparece en una sola fila (`element_id`) o en varias páginas | desempata |
| `ROW_AFFORDANCE_MENU_ITEM` | la fila es `menu_item_holder` dentro de `bottom_sheet_grid` (fila de ajuste, no cabecera) | contextual |
| `OBSERVED_ROW_TEXT` | la fila muestra un texto de valor (p. ej. `20 horas`, `códec predeterminado del proveedor`); **valor observado, nunca default** | contextual |
| `PREMIUM_LOCKED` | la fila muestra `Esta función requiere premium` (bloqueada en este perfil) | limita |
| tipo del registro vs afordancia | BOOLEAN sin `checkable` observado = estado no observable (0/256); INTEGER con resumen/picker; STRING con editor/picker; NO_DECLARADO = tipo desconocido | limita |

Sin señal de resource-id de widget: el `resource_id` del binding es un **recurso de etiqueta**
(`0x7f13…`), no un id de widget, así que no puede casar con el `resource-id` del XML; se usa el
ancestro (`bottom_sheet_grid` / `menu_item_holder`) como contexto.

Rúbrica (nunca "probado"): **HIGH** = identidad de etiqueta por recurso + una sola fila + tipo
compatible; **MEDIUM** = identidad de etiqueta con premium-lock, BOOLEAN sin estado observable o
tipo no declarado; **LOW** = solo normalización/parcial (ninguno en este corte); **UNKNOWN** = sin
coincidencia de etiqueta.

## 2. Resultado

| Medida | Valor |
|---|---:|
| Claves en el registro | **285** |
| Con binding estático (94 claves / 95 definiciones) | **94** |
| Sin binding | **191** |
| Observaciones de control evaluadas (256 − 34 del índice) | **222** |
| **Candidatos propuestos** | **6** (2 HIGH, 4 MEDIUM, 0 LOW) |
| Con binding pero sin candidato | **88** |
| Sin binding, sin candidato | **191** |

### Candidatos (cada uno: propuesta, no prueba)

| Clave | Tipo | Binding | Etiqueta ES | Candidato (sección / página · elemento) | Texto observado en la fila | Confianza |
|---|---|---|---|---|---|---|
| `live_reread` | INTEGER | `BIND-1761-057` | Lista de canales: actualizar cada | datos-del-proveedor / actualizacion · `REA1761-d67b2b706ec9` | `Lista de canales: actualizar cada | 20 horas` | **HIGH** |
| `studio_cdc` | STRING | `BIND-1761-029` | Ajustes de códecs | proveedor / propiedades · `REA1761-3feec2505dae` | `Ajustes de códecs | códec predeterminado del proveedor` | **HIGH** |
| `doh` | BOOLEAN | `BIND-1761-047` | Usar DNS sobre HTTPS | datos-del-proveedor / red · `REA1761-3f2c15d40137` | `Esta función requiere premium` | MEDIUM |
| `epg_reread` | INTEGER | `BIND-1761-048` | EPG: actualizar cada | datos-del-proveedor / actualizacion · `REA1761-4e758e1e1387` | `Esta función requiere premium` | MEDIUM |
| `vod_reread` | INTEGER | `BIND-1761-094` | Biblioteca multimedia: actualizar cada | datos-del-proveedor / actualizacion · `REA1761-9cbfbdaabad0` | `Esta función requiere premium` | MEDIUM |
| `proxy_url` | NO_DECLARADO | `BIND-1761-077` | Servidor proxy | datos-del-proveedor / red · `REA1761-46e4c66e770e` | `Esta función requiere premium` | MEDIUM |

Evidencia XML por candidato (hash del blob):

- `live_reread`, `epg_reread`, `vod_reread` → `datos-del-proveedor/44_actualizacion.xml`
  `1136e613d0c6d55fcc69ff3a3d2b7751b9d25d88f4d871a6ca0b99fc96c8539a` y
  `45_actualizacion_vp02.xml` `8e0d7efc79edebb9e04fd9548a0137fc5dca3418c8d8bc5041b1af9df8cc2305`
  (misma fila en los dos viewports; un solo `element_id`).
- `doh`, `proxy_url` → `datos-del-proveedor/49_red.xml`
  `304211328f20e18156ded901b632c635638a390fa825a01242c7ca5b1a1224bc`.
- `studio_cdc` → `proveedor/35_cancelar_conexiones.xml`
  `7c1e848b9c615e72cee18393b12f37bbc79fa65dada7bf62a5b96ad51497719c` (la hoja de propiedades se
  capturó en 31/32/35; la observación se deduplica a un `element_id`).

Detalle completo por clave (señales, rechazo, pista de sección, tipo, evidencia): columna a columna
en [`REA0-KEY-CONTROL-CANDIDATES.tsv`](REA0-KEY-CONTROL-CANDIDATES.tsv) (285 filas × 30 columnas).

### Distribución de los 88 con binding y sin candidato (pista de sección **inferida**, no evidencia)

Reproductor 26 · Tele-guía EPG 5 · Estilo visual 5 · Ajustes de listas 4 · Acceso y control
parental 2 · General 2 · Datos del proveedor 1 · Pantalla principal 1 · Biblioteca multimedia 1 ·
Proveedor 1 · sin pista 40.

### Las 191 claves sin binding

Sin etiqueta ni campo estático que comparar: **no se propone candidato**. Se listan en el TSV con
`binding_status=NO_BINDING`, `candidate_status=UNKNOWN` y la misma pista inferida (Grabaciones 9 ·
Biblioteca multimedia 11 · Tele-guía EPG 9 · Ajustes de listas 4 · Acceso y control parental 4 ·
General 4 · Estilo visual 3 · sin pista 147). Su reconciliación exige runtime (dump de preferencias
+ XML de la misma sesión) o una extracción estática v3 con más definiciones.

## 3. Corrección de un dato de t58

t58 informó «0/95 etiquetas de binding aparecen en el XML capturado». Con etiquetas **por nodo**
(t61) la comparación correcta da **6/94 claves con binding con identidad de etiqueta**: el 0
anterior venía de comparar la cadena completa de la fila (título + subtítulo unidos por ` | `), que
nunca iguala la etiqueta del binding. Se corrige aquí; t58 no se reabre y su matriz sigue válida en
lo demás.

## 4. Lo que **no** se afirma

- Un candidato no es una prueba: las 6 filas quedan `runtime_status=PENDIENTE_EJECUCION`.
- **Ninguna** fila convierte la coincidencia de texto en valor: `control_default`, `control_effect`
  y `control_persistence` son `UNKNOWN` en las 285.
- `20 horas` y `códec predeterminado del proveedor` son **texto observado en la UI**, no defaults.
- No se propone clave para las 88 sin etiqueta capturada ni para las 191 sin binding.
- 4 de los 6 candidatos están premium-locked en este perfil: sin esa condición no pueden probarse.
- Sigue sin existir evidencia de estado booleano (0 `checkable`/0 `checked` en 256 observaciones).

## 5. Preguntas para la captura de estados/efectos

En [`REA0-KEY-CAPTURE-QUESTIONS.md`](REA0-KEY-CAPTURE-QUESTIONS.md): 9 preguntas con su bloqueo,
la evidencia que las responde y las claves afectadas.

## 6. Reproducción

```bash
git show origin/rea0-audit-20261211:docs/evidence/rea0/settings-bindings-proposal-v2.tsv  # 95 defs
# análisis estático (sin red, sin ADB): resolución texto→recurso con LABELS_ES_EN.tsv,
# comparación con las 222 observaciones de control y rúbrica de §1
```

## 7. Límites

- Estático: no se ejecutó la app; los efectos y la persistencia siguen sin medir.
- La pista de sección es una inferencia por tokens de la clave/etiqueta; no es evidencia y no se usa
  para elevar confianza.
- La confianza HIGH solo significa «candidato fuerte para probar», no «reconciliado».
- No se tocaron código, `STATE` (hash `135aee1e…`), `LEASE`, manifiestos, `docs/pages` ni
  `docs/evidence`.
