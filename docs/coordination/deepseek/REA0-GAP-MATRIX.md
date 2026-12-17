# REA-0 — Matriz de brechas de las 12 secciones y subpáginas

Tarea **t58** (compat-engineer / DeepSeek) · attempt `4c81bb3e` · 2026-12-12 · zona America/Bogota.
**REA-0 OPEN.** Gate abierto, **0/3 dispositivos certificados**, runtime REA-0 = 0.

Auditoría **estática** con el material actual del checkout y la evidencia aceptada del handoff.
No se abrió emulador, proveedor ni streams; no se editó código, `STATE`, `LEASE`, inventarios ni
el manifest. Este documento es una **propuesta** para el coordinador en
`docs/coordination/deepseek/`; no sustituye ningún documento del coordinador.

## 0. Entrada y procedencia

| Elemento | Valor |
|---|---|
| Checkout | rama `fix/playback`, HEAD `24eadac` (`C:\Users\HFRC\Documents\Craft Anything\ott-navigator-1-6-9-4-1\app\port`) |
| Evidencia de capturas | rama `origin/rea0-audit-20261211` → `docs/pages/1761/**`, `docs/evidence/rea0/**` (no está en el árbol de trabajo) |
| APK de referencia | 1.7.6.1 · `407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570` |
| Manifest normalizado | `docs/pages/1761/manifest.json` · SHA-256 `fa84cc7639304f380bd1c7d5810bb4ad8286a6127844a3b7a9ca8715dde16265` (coincide con `handoff-reconciliation-receipt.json`) |
| Reconciliación del handoff | `docs/evidence/rea0/handoff-20261211/handoff-reconciliation-receipt.json` · SHA-256 `f30eac395729faececfad83d324b08816c8623107cd390746a16c15e5d43d7a3` · `gate: OPEN` |
| Sesión de captura | `rea0-20261211-ott33-1761` · AVD `ott33` x86_64 API 33 · pantalla 1280×900 en las 37 capturas |

**Corte vigente, no el histórico de 2 páginas.** El material actual contiene **37 capturas**, de
ellas **23 viewports de ajustes en 16 páginas** y 3 rutas de sección (`proveedor`,
`datos-del-proveedor`, `indice`). Los documentos publicados `PAGES_1761.md` (2 páginas),
`FEATURE_INVENTORY.md` (17 filas) y `SETTINGS_TREE_1761.md` son **byte-idénticos** a las copias
`previous-*` del handoff (hashes en §6): no incorporan la reconciliación de 147 filas/256
observaciones. Eso es una brecha documental P0 (§5), no una discusión de conteo.

## 1. Separación de dimensiones (definiciones usadas)

- **Página**: ruta `sección/page_id` con al menos un par PNG/XML cuyo hash figura en el manifest y
  cuyo recibo de dump confirma ruta única y exit 0. `indice` es el índice de Ajustes y **no** se
  cuenta como una de las 12 secciones (nota del handoff).
- **Viewport**: captura adicional de la misma página (scroll o recomposición), deduplicada solo por
  identidad `resource-id`/etiqueta/clase.
- **Nodo XML**: nodo visible (`visible-to-user` propio y de ancestros) con rectángulo de área
  positiva; el nodo raíz `/hierarchy` no se cuenta.
- **Control/fila**: nodo visible con `clickable=true` o `checkable=true`. Filas ≠ funciones globales
  ≠ claves. La medida bruta incluye `click_catcher` y encabezados clicables; el handoff los separa
  en encabezados (10), contenedores (18) y filas ambiguas (16).
- **Clave**: entrada de `KEYS_1761.tsv` (preferencia del APK). No se llama "clave" a un control.
- **Valor observado**: texto/estado leído en el XML (`text`, `checked`, `summary`). No es default.
- **Default**: valor estático declarado en el registro de preferencias (columna `default` de
  `KEYS_1761.tsv`). Default ≠ valor observado.
- **Efecto**: cambio provocado y medido con prueba de cambio/restauración. **Presencia ≠ efecto.**
- **Persistencia**: supervivencia del valor tras reinicio de app / force-stop. **UNKNOWN** hoy.

## 2. Tabla de dimensiones — medido hoy vs publicado

| Dimensión | Medido hoy | Fuente (SHA-256) | Publicado (desactualizado) | Estado |
|---|---|---|---|---|
| Páginas de ajustes | **16 páginas / 23 viewports / 3 rutas** (proveedor 5, datos-del-proveedor 10, indice 1) | manifest `fa84cc76…` | "2 páginas / 2 viewports" (`f2998078…`, `53dee8dc…`, `64cd56fa…`) | **DESACTUALIZADO** |
| Capturas totales | **37** (23 ajustes + 10 preparación + 4 setup válidas) + **6 incidencias excluidas** (`target_present=false`) | manifest + `incidents` | — | medido |
| XML | **62 blobs** en la rama; **37/37** del manifest verificados byte a byte (0 discrepancias); 25 `.before.xml` fuera del manifest | `analysis.json` de esta auditoría | 6 XML listados | **DESACTUALIZADO** |
| Nodos XML visibles | **2.223** (ajustes 1.323: proveedor 618, datos 505, indice 200; preparación 477; setup 423) | 62 XML + reglas §1 | 6 filas | medido |
| Nodos interactivos visibles | **256** en ajustes (proveedor 123, datos 99, indice 34) | 62 XML | "20 observaciones / 20 grupos" | **DESACTUALIZADO** |
| Estado booleano | **0 `checkable`, 0 `checked`** en los 62 XML | 62 XML | no declarado | **BRECHA TOTAL** |
| Controles catalogados | **147 filas** (137 función + 10 navegación; 10 encabezados, 18 contenedores, 16 ambiguas, 125 genéricas sin revisar) y **147 tests de presencia ejecutados, 0 fallos** | receipt `f30eac39…`, `presence-canonical.txt` `0565e096…` | 17 filas | **DESACTUALIZADO** |
| Claves | **285 / 285 únicas**; **94 con binding estático** (95 definiciones: 39 BOOLEAN, 32 INTEGER, 21 STRING, 3 NO_DECLARADO); **0 mapeos demostrados**; **0/95 etiquetas de binding aparecen en el XML capturado**; 191 sin binding | `KEYS_1761.tsv` `f23aedb8…`; `settings-bindings-proposal-v2.tsv` `53a83cb0…` | 285 (vigente) | medido |
| Etiquetas | **1.713** recursos / 1.616 con ES / 1.512 únicas; 260 `cfg_*`/`settings_*`; **19 textos de esas familias presentes en filas capturadas** (11 son nombres de sección); además **14/14 entradas del índice tienen etiqueta estática** (`player_select_screen_main`, `recordings`, `about_app` incluidas) | `LABELS_ES_EN.tsv` `d670c2db…` | 1.713 (vigente) | medido |
| Valores observados | **7 cadenas distintas (≈9 apariciones)**: URL real ×2, `v2`, `Sin definir` ×3, `20 horas`, `Conexiones máximas | 1`, `por defecto` ×2, `v1.7.6.1`. **0 valores `checked`** | 62 XML | "4 valores" | medido |
| Defaults | **285 estáticos** (267 `STATIC`, 16 `DYNAMIC_CALLBACK`, 2 `CONDITIONAL`), todos `PENDIENTE_RECONCILIACION_XML` | `KEYS_1761.tsv` | "UNKNOWN" | medido (estático) |
| Efectos | **0** pruebas de efecto runtime | 147 tests de presencia ≠ efecto | "UNKNOWN" | **BRECHA TOTAL** |
| Persistencia | **0** pruebas (sin force-stop/resume) | — | "UNKNOWN" | **BRECHA TOTAL** |

Cifras de reconciliación del handoff (no del análisis histórico de 2 páginas): 16 páginas, 23
viewports, 256 observaciones interactivas, grupos de interacción 160–174, 147 filas catalogadas,
285 claves, 0 claves con control demostrado, 125 filas genéricas sin revisar.

## 3. Matriz de las 12 secciones (+2 extra del índice)

El índice capturado (`indice/28`, `indice/37`) lista **14 entradas**; sus 14 nombres están
confirmados por etiqueta estática (RUNTIME+STATIC = coincidencia exacta de texto, no prueba de
clave). `indice` en sí no es una de las 12.

| # | Sección | Etiqueta estática | Páginas | Vp | Interactivos | Estado | Brecha principal | Prioridad |
|---:|---|---|---:|---:|---:|---|---|---|
| 1 | Proveedor | `settings_provider` | 5 | 8 | 123 | **PARCIAL** | 7 flujos del añadir + sub-diálogos sin capturar; 0 claves; 0 estados | P0 |
| 2 | Datos del proveedor | `cfg_section_provider_data` | 10 | 13 | 99 | **PARCIAL** | diálogos de filtros/categorías e intervalos premium sin capturar; 0 claves; 0 estados | P0 |
| 3 | Pantalla principal | `player_select_screen_main` | 0 | 0 | 0 | **FALTA** | sólo nombre confirmado en el índice | P0 |
| 4 | Estilo visual | `settings_visual` | 0 | 0 | 0 | **FALTA** | ídem | P0 |
| 5 | Ajustes de listas | `cfg_section_lists` | 0 | 0 | 0 | **FALTA** | ídem | P0 |
| 6 | Reproductor | `settings_player` | 0 | 0 | 0 | **FALTA** | ídem | P0 |
| 7 | Controles | `cfg_section_control` | 0 | 0 | 0 | **FALTA** | ídem | P0 |
| 8 | Tele-guía EPG | `settings_epg` | 0 | 0 | 0 | **FALTA** | ídem | P0 |
| 9 | Biblioteca multimedia | `settings_media_library` | 0 | 0 | 0 | **FALTA** | ídem | P0 |
| 10 | Grabaciones | `recordings` | 0 | 0 | 0 | **FALTA (premium)** | fila premium observada; decisión de alcance necesaria | P0 |
| 11 | Acceso y control parental | `cfg_section_access` | 0 | 0 | 0 | **FALTA** | ídem | P0 |
| 12 | General | `cfg_section_general` | 0 | 0 | 0 | **FALTA** | ídem | P0 |
| — | Premium | `settings_premium` | 0 | 0 | 0 | **FALTA (extra)** | no es una de las 12; decisión de alcance | P1 |
| — | Acerca de la aplicación | `about_app` | 0 | 0 | 0 | **FALTA (extra)** | fila con `v1.7.6.1` observada | P1 |

Resultado: **2/12 secciones con captura parcial y 10/12 sin ninguna página capturada**. El índice
prueba que las 14 entradas existen y cómo se llaman; no prueba su contenido.

## 4. Huecos de las dos secciones existentes

### 4.1 Proveedor (5 páginas, 8 viewports, 123 observaciones, 62 etiquetas distintas)

Capturado: `anadir` (hoja de añadir), `lista` (proveedores), `detalle` (acciones),
`propiedades` (3 viewports), `conexiones_maximas` (2 viewports).

Filas presentes pero **sin flujo capturado** (7): `MAC Portal`, `Stalker Portal`,
`Plantillas comunes cercanas (idioma y región)`, `Cesbo Astra`, `Ayuda`,
`Cargar una copia de seguridad de la configuración hecha previamente`,
`Lista de reproducción desde archivo`.

Sub-diálogos/pickers vistos como fila y **nunca abiertos**: `Catchup type`, `Catchup days`,
`HTTP Referer`, `HTTP User Agent (API)`, `HTTP User Agent (Content)`, `RED`,
`Ajustes de códecs` (→ Datos del proveedor), `MUESTRA EL ARCHIVO`, `MÓDULOS ACTIVADOS`
(estado de Emisión en directo / Biblioteca multimedia / EPG / etc.), `RESTRINGIR ACCESO`,
`Renombrar categorías…`, `Eliminar algunas categorías…`, `Renombrar`/`Eliminar`/`Desactivar`/
`Recargar datos` del detalle.

Estado booleano: **0**. Los módulos y switches se observan como filas clicables; su `checked`
no aparece en ningún XML.

Valores observados: `Conexiones máximas permitidas | 1`, `HTTP User Agent (API) | por defecto`,
`HTTP User Agent (Content) | por defecto`; el resto, sin valor.

### 4.2 Datos del proveedor (10 páginas, 13 viewports, 99 observaciones, 55 etiquetas distintas)

Capturado: `xtream_codes`, `m3u`/`url_local` (2 vp), `confirmacion`, raíz `datos`,
`gestion_canales`, `categorias`, `canales`, `actualizacion` (2 vp), `procesamiento`, `red`.

Filas presentes pero **sin diálogo capturado**: `Filtros: oculto`, `Filtros: acceso restringido`,
`Mostrar en las listas`, `Todo`, `Filtrar por categorías`, `Favoritos`,
`Restaurar al estado original (Todos los canales)`, `Eliminar datos que no se usan actualmente`,
`EPG: actualizar cada`, `Biblioteca multimedia: actualizar cada`, `Usar DNS sobre HTTPS`,
`Servidor proxy`, `HTTP User-Agent`.

Valores observados: `Lista de canales: actualizar cada | 20 horas`, `API version | v2`,
`Dirección URL | Sin definir` (×2) y la URL real `http://10.0.2.2:18761/v3-20261211T230000Z/rea0-v2.m3u`
en `m3u` vp2 y `confirmacion`. Ningún `checked`.

Claves: 0. Efectos: 0. Persistencia: 0.

## 5. Matriz priorizada para la siguiente ola

| ID | Brecha | Evidencia requerida | Criterio de aceptación | Dueño |
|---|---|---|---|---|
| **P0-1** | 10 secciones de las 12 sin captura (+Premium, +Acerca) | PNG+XML por página y subpágina, recibo de dump (exit 0, ruta única), paquete `studio.scillarium.ottnavigator`, hash en manifest | 12/12 secciones con raíz y **todas** las subpáginas visibles en su raíz; `indice` excluido del conteo | Operador (ChatGPT/root) |
| **P0-2** | **0 `checkable`/0 `checked`** en 256 observaciones | Capturas de pantallas con switches (módulos, DNS over HTTPS, proxy, Mostrar en listas, Actualizar solo manualmente) con `checked=true` y `checked=false` + cambio/restauración | ≥1 observación de cada tipo de switch con estado leído y cambio evidenciado | Operador |
| **P0-3** | Catálogo incompleto: 147 filas vs 256 observaciones; 125 genéricas sin revisar | Extender el catálogo a todas las filas de las 16 páginas: categoría, etiqueta, valor observado, `default=UNKNOWN`, `efecto=UNKNOWN`, `ev_id`, test de presencia | Catálogo cubre 100% de las observaciones; cada fila con `ev_id` y prueba; encabezados/contenedores separados | Coordinador (catálogo) + DeepSeek (propuesta) |
| **P0-4** | 285 claves, **0** con control demostrado; 94 con binding estático y **0/95** etiquetas visibles en el XML actual | Método de reconciliación declarado (etiqueta + dump de preferencias antes/después) y ejecución al menos de las 94 claves con binding | Cada clave mapeada con evidencia de la misma sesión; las no mapeadas quedan `SIN_CLAVE` explícito | Operador + coordinador |
| **P0-5** | **0** efectos y **0** persistencia | Ejecutar el plan DS-03: cambio → captura → restauración → force-stop/resume por control | Por control: valor inicial, valor cambiado, valor restaurado, persistencia tras force-stop; 0 PASS por presencia | Operador |
| **P0-6** | Documentos publicados desactualizados (2 páginas/17 filas vs 16/147) | Regenerar `PAGES_1761.md`, `FEATURE_INVENTORY.md`, `SETTINGS_TREE_1761.md` desde el manifest normalizado + catálogo | Nuevos hashes publicados ≠ `previous-*`; totales 16/23/256/147/285 | Coordinador |
| **P1-1** | Proveedor: 7 flujos del añadir y sub-diálogos sin capturar | Páginas de MAC Portal, Stalker Portal, Plantillas, Cesbo Astra, Ayuda, backup, lista desde archivo; pickers catchup/UA/RED/códecs | Cada entrada del añadir con su página y subpáginas | Operador |
| **P1-2** | Datos del proveedor: diálogos de filtros/categorías e intervalos premium | Páginas/diálogos de filtros, categorías, intervalos EPG/VOD, proxy/DNS | Cada fila con diálogo capturado o decisión de alcance premium registrada | Operador + coordinador |
| **P1-3** | `NAVIGATION-GRAPH.md` no refleja el índice observado (14 entradas) | Actualizar el grafo con las 14 entradas y marcar Premium/Acerca como extra | Grafo = índice capturado; 12 secciones + 2 extra | Coordinador |
| **P1-4** | 10 de 16 páginas con 1 solo viewport; scroll no acreditado | Capturas de scroll hasta el final de cada página | Cada página con viewports que cubran 100% de filas | Operador |
| **P2-1** | 6 capturas de setup excluidas por incidente (`target_present=false`) | Recapturar bajo paquete objetivo o conservar como incidente documentado | 0 capturas excluidas sin decisión | Operador |
| **P2-2** | 3 pares PNG/XML no atómicos con >3 s de diferencia | Re-capturar o anotar en el manifest | Pares con desfase declarado | Operador |
| **P2-3** | `presence-canonical.txt` vs `presence-publication.txt` difieren solo en la línea de tiempo (`0.004s` vs `0.003s`) | Sin acción; conservar ambos | — | — |
| **P2-4** | Todas las capturas en 1280×900 | Cobertura multi-resolución para paridad visual | Declarar resoluciones objetivo (stick 1080p/4K) | Coordinador |

## 6. Evidencia citada (archivo → SHA-256 → qué prueba)

| Archivo | SHA-256 | Qué prueba |
|---|---|---|
| `docs/pages/1761/manifest.json` (origin) | `fa84cc7639304f380bd1c7d5810bb4ad8286a6127844a3b7a9ca8715dde16265` | 37 capturas, 23 viewports de ajustes, 16 páginas, 3 rutas; 6 incidencias excluidas |
| `docs/evidence/rea0/handoff-20261211/handoff-reconciliation-receipt.json` | `f30eac395729faececfad83d324b08816c8623107cd390746a16c15e5d43d7a3` | 147 filas catalogadas, 147 tests de presencia (0 fallos), 256 observaciones, 0 claves mapeadas, `gate: OPEN` |
| `docs/evidence/rea0/handoff-20261211/presence-canonical.txt` | `0565e096e408b498f80db0f21868860b159e4d7f8ba83700607e0e98f79231d8` | 147 tests de presencia ejecutados, 0 fallos |
| `docs/evidence/rea0/settings-bindings-proposal-v2.tsv` | `53a83cb08aae22447c8bf846fb84a924e0ea17d243bc0ebd1b3541adf14c446d` | 95 bindings estáticos (94 claves), todos `PENDIENTE_XML_MISMA_SESION` |
| `docs/KEYS_1761.tsv` | `f23aedb8f690bfdf62da9d706d9fecf814dc7a7c1a4fdc61775af6d131e21cb8` | 285 claves únicas, 285 defaults estáticos, 0 reconciliadas |
| `docs/LABELS_ES_EN.tsv` | `d670c2dbf64a463a1cf864f022921b18e06ef04ac1f659d2ee1cb301802fed1c` | 1.713 recursos; 14/14 nombres de sección con etiqueta |
| `docs/PAGES_1761.md` | `f2998078946e45599d997eed0131c3941756914ca8d125c23e72f04ad30fcd5b` | Publicado: 2 páginas/2 viewports; idéntico a `previous-PAGES_1761.md` |
| `docs/FEATURE_INVENTORY.md` | `53dee8dce49ba4bd7ed30a9a7147ede228fb770adc1a92fe002b0c9421334fed` | Publicado: 17 filas; idéntico a `previous-FEATURE_INVENTORY.md` |
| `docs/SETTINGS_TREE_1761.md` | `64cd56fa0f45d4241104775509b03d760a39e5ab8fac9cca65c3ca6d4665b534` | Publicado: 341 líneas, 22 filas de elementos; idéntico a `previous-SETTINGS_TREE_1761.md` |
| 62 XML de `docs/pages/1761` (origin) | por-archivo; 37/37 contra `xml_sha256` del manifest, 0 discrepancias | Conteos de §2 y §3 |

Los XML/PNG y el manifest viven en `origin/rea0-audit-20261211`, **no** en el árbol de trabajo
`fix/playback`; una auditoría que solo mire el working tree vería 0 páginas y 0 capturas.

## 7. Límites y no-afirmaciones

- No se abrió emulador, no se ejecutó ADB/input, no se contactó al proveedor ni se abrió un stream.
- No se ejecutó la app: efectos, reproducción, login, HTTPS y persistencia siguen **UNKNOWN**.
- Los 147 tests de presencia son de atributos del XML; **no** acreditan efecto ni default.
- Coincidencia de etiqueta (`RUNTIME+STATIC`) ≠ relación con una clave de preferencias.
- Los valores observados no son valores de fábrica; los defaults son estáticos del registro.
- Las filas numéricas de `conexiones_maximas` (1…20) son opciones de picker, no 20 funciones.
- Premium/Grabaciones: filas observadas con aviso "Esta función requiere premium"; sin decisión de
  alcance no se puede prometer cobertura total.
- `indice` no es una de las 12 secciones; cuenta como evidencia de nombres, no de contenido.

## 8. Reproducción (solo lectura)

```bash
# desde app/port
git ls-tree -r --name-only origin/rea0-audit-20261211 -- docs/pages docs/evidence
git show origin/rea0-audit-20261211:docs/pages/1761/manifest.json | sha256sum
# auditoría estática ejecutada para este informe (Python 3.12, sin red, sin ADB):
#   análisis de 62 XML: nodos, clickables, checkables, checked, EditText, etiquetas
#   cruce con KEYS_1761.tsv, LABELS_ES_EN.tsv y settings-bindings-proposal-v2.tsv
#   comparación de hashes de los 37 XML del manifest (37/37 OK, 0 mismatch)
```

## 9. Conclusión para la siguiente ola

El material actual **supera el corte de 2 páginas** (37 capturas, 16 páginas de ajustes, 23
viewports, 256 observaciones), pero el gate sigue abierto por cinco razones medidas:

1. **10/12 secciones sin capturar** (más Premium/Acerca).
2. **0 estados booleanos** (`checkable`/`checked`) en 256 observaciones.
3. **147 de 256** observaciones catalogadas y **125 filas genéricas sin revisar**; los documentos
   publicados aún muestran 17 filas.
4. **285 claves, 0 mapeadas**; los 94 bindings estáticos no aparecen en el XML capturado.
5. **0 pruebas de efecto y 0 de persistencia**.

La siguiente ola debe atacar P0-1…P0-6 en ese orden. Sin capturas de las 10 secciones, sin estados
booleanos observados, sin mapeo clave↔control y sin pruebas de cambio/restauración no hay base para
declarar paridad funcional ni para cerrar REA-0.
