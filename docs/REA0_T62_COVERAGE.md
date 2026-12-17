# REA-0 / t62 — original app settings capture: coverage report

Date: 2026-12-12 00:24–00:34 America/Bogota · `emulator-5568` (AVD `ott33`, SDK 33,
**1280x900**) · original app `studio.scillarium.ottnavigator` **1.7.6.1**
(`versionCode=26110708`, installed 2026-12-11, data preserved).

Scope executed: **Settings index + the four requested sections** (Pantalla principal,
Estilo visual, Ajustes de listas, Reproductor) with their visible subpages and full-scroll
attempts. No install/uninstall/clear, no provider/panel, no stream, no credentials entered.

## Manifest / tables (separated)

Directory: `docs/devices/emulator-ott33/t62-settings/`

| file | contents |
|---|---|
| `pages.csv` | one row/page: page_id, section, route, label, status, timestamp, viewport, node/clickable/focusable counts, XML and PNG SHA-256, file paths |
| `nodes.csv` | every XML node: page_id, index, resource-id, text, content-desc, class, clickable, enabled, focused, selected, bounds |
| `controls.csv` | only clickable/focusable nodes: page_id, index, resource-id, label, class, clickable, focusable, enabled, focused, bounds |
| `keys.csv` | observed text strings per page (observed state only; **not** defaults, effects or persistence) |
| `manifest.json` | page/coverage summary and source files |

Total: **25 pages, 1599 nodes, 331 controls, 333 observed text keys**. Every page has its XML
and PNG hash in `pages.csv`; viewport is 1280x900 for all pages.

## Section coverage

| section | index | section page | scroll | visible subpages | status |
|---|---|---|---|---|---|
| Ajustes (index) | `01_settings_index` | — | — | 13 entries (Proveedor…Acerca de) | **REACHED** |
| Pantalla principal | entry y150 | `02_pantalla_principal` | 3 swipes; XML hash identical each time → no additional content | `Módulos activados` (`02_sub_modulos`); `Botones del lanzador: Seleccionar orden` | **PARTIAL** — section + Módulos reached; Botones order opens **premium login gate**, content **BLOCKED** |
| Estilo visual | entry y195 | `04_estilo_top` | 2 swipes; XML hash identical → no additional content | `Imagen de fondo` (`11_estilo_sub_fondo`); `Esquema de paleta de colores` (`12_estilo_sub_paleta`) | **REACHED** |
| Ajustes de listas | entry y240 | `06_listas_top` | 1 swipe; XML hash identical → no additional content | `Seleccionar orden` (`20_listas_sub_orden`); `Canales` (`21b_listas_sub_canales`); `Categorías` | **PARTIAL** — Orden/Canales reached; Categorías opens **premium login gate**, content **BLOCKED** |
| Reproductor | entry y285 | `08_reproductor_top2` | content fits viewport (last item y≤881); no further scroll | `Interfaz del reproductor` (`15`), `Imagen` (`16`), `Sonido y subtítulos` (`17`), `Configurar preferencias de códecs` (`18`), `Red y errores` (`19`) | **REACHED** |

## BLOCKED / FAIL routes

- `Ajustes > Pantalla principal > Botones del lanzador: Seleccionar orden` → **premium login
  prompt** (“Iniciar sesión / Registrarse / Cree una cuenta…”); page content not reachable under
  the current non-premium session. Captured as `10_pantalla_sub_orden_botones` with status
  `PREMIUM_GATE`. No credentials were entered.
- `Ajustes > Ajustes de listas > Categorías` → **premium login prompt**; captured as
  `21_listas_sub_categorias` with status `PREMIUM_GATE`. Content **BLOCKED**.

No other route was unreachable. The scroll attempts produced identical XML hashes for the
section content, so the captured list is the full visible list at 1280x900 (not an inference).

## Observed-state rule

Only what the XML/PNG shows is recorded. The captured values (e.g. text “elección aleatoria”,
“Texto normal”, “100%”, “Sí”, “2 segundos”, “por defecto”, “3”) are **observed UI values**, not
claimed factory defaults, effects or persistence. `keys.csv` lists observed strings, not the
285-key inventory; keys, pages, nodes and controls are kept in separate tables.

## Evidence inventory (selected)

- `00_initial.*` — original app Home at capture start.
- `01_settings_index.*`, `09_settings_index_final.*` — settings index and re-observation.
- Pantalla: `02_pantalla_principal.*`, `02_pantalla_scroll1..3.*`, `02_sub_modulos.*`,
  `10_pantalla_sub_orden_botones.*` (premium gate).
- Estilo: `04_estilo_top.*`, `04_estilo_scroll1..2.*`, `11_estilo_sub_fondo.*`,
  `12_estilo_sub_paleta.*`.
- Listas: `06_listas_top.*`, `06_listas_scroll1.*`, `20_listas_sub_orden.*`,
  `21_listas_sub_categorias.*` (premium gate), `21b_listas_sub_canales.*`.
- Reproductor: `08_reproductor_top2.*`, `15_reproductor_sub_interfaz.*`,
  `16_reproductor_sub_imagen.*`, `17_reproductor_sub_sonido.*`,
  `18_reproductor_sub_codecs.*`, `19_reproductor_sub_red_errores.*`.
- `pages.csv`, `nodes.csv`, `controls.csv`, `keys.csv`, `manifest.json`.

No provider, panel or stream was opened. `studio.scillarium.ottnavigator` data was preserved;
the app was force-stopped/relaunched only to reset the settings sheet between subpage captures.
