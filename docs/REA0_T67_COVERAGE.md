# REA-0 / t67 — original settings: Controles, Tele-guía EPG, Biblioteca multimedia

Date: 2026-12-12 00:49–00:55 America/Bogota · `emulator-5568` (AVD `ott33`, SDK 33,
**1280x900**) · original `studio.scillarium.ottnavigator` **1.7.6.1** (versionCode 26110708),
data preserved. No install/uninstall/clear; no provider/panel/stream/credentials opened.

Scope: **Ajustes → Controles, Tele-guía EPG, Biblioteca multimedia**, with safe visible
subpages and full-scroll attempts. Unsafe routes (network/provider/destructive/premium) are
listed as BLOCKED/EMPTY, never PASS.

## Manifest / separated tables

Directory: `docs/devices/emulator-ott33/t67-settings/`

| file | contents |
|---|---|
| `pages.csv` | page_id, section, route, label, status, timestamp, viewport 1280x900, node/clickable/focusable counts, XML+PNG SHA-256, paths |
| `nodes.csv` | every XML node (id/text/desc/class/states/bounds) |
| `controls.csv` | clickable/focusable nodes only |
| `keys.csv` | observed text strings only (not defaults) |
| `manifest.json` | task/device/app/sections/counts/blocked-route summary |

Counts: **18 pages, 1011 nodes, 205 controls, 188 observed text keys**. All page hashes are in
`pages.csv`.

## Coverage

| section | captured | scroll completeness | subpages / routes |
|---|---|---|---|
| Controles | top + scroll | top and scroll have identical XML SHA-256 (`F5784FD9…`) → no more content | `Configurar el mando a distancia` REACHED (`02_controles_sub_remote`); `Configuración de zonas táctiles` REACHED (`03_controles_sub_touch`) |
| Tele-guía EPG | top + 2 scrolls | identical XML hash (`90CB45E7…`) → no more content | `Fuentes EPG proporcionadas por el usuario` REACHED (`10_epg_sub_fuentes`); `Recargar tele-guía EPG…` **not opened** (would fetch network/provider) → **BLOCKED_BY_POLICY**; `Recargar datos…` premium action **not opened** → **PREMIUM/BLOCKED** |
| Biblioteca multimedia | top + 2 scrolls | identical XML hash (`A9D3D49D…`) → no more content | `Aspecto de la biblioteca multimedia` REACHED (`06_…_aspecto`); `Seleccionar reproductor…` REACHED (`07_…_reproductor`); `Fuentes de biblioteca…` REACHED (`08_…_fuentes`, shows “Añadir fuente proporcionada por el usuario”, no source list); `Tamaño del búfer…` REACHED (`09_…_buffer`). |

## BLOCKED / EMPTY / not PASS

- `Ajustes > Tele-guía EPG > Recargar tele-guía EPG…` — **BLOCKED_BY_POLICY** (network/provider
  fetch; deliberately not invoked).
- `Ajustes > Tele-guía EPG > Recargar datos cuando se detecten nuevos canales…` — visible
  “Esta función requiere premium”; **PREMIUM/BLOCKED**, not invoked.
- `Ajustes > Biblioteca multimedia > Personalizar inicio` — visible premium label;
  **PREMIUM/BLOCKED**, not opened.
- `Ajustes > Biblioteca multimedia > Buscar fuentes UPnP/DLNA / Añadir un servidor DLNA /
  Carpetas de red` — **BLOCKED_BY_POLICY** (network discovery; not invoked).
- `Ajustes > Biblioteca multimedia > Restablecer recomendaciones / Recargar datos` —
  destructive actions; **BLOCKED_BY_POLICY**, not invoked.
- No EMPTY library/source state was reached: `Fuentes de biblioteca…` shows the add-source UI,
  not an empty list. No PASS is claimed.
- Controles has no premium/empty route in the captured view.

## Observed-state rule

Only captured XML/PNG facts are recorded. Observed strings/values (e.g. “🆗 ← ↑ → ↓”,
“Doble toque…”, “por defecto”, “Usar reproductor interno”, key glyphs) are **observed UI
states**, not factory defaults, effects or persistence. Pages, nodes, controls and keys are in
separate tables; no key/default inventory is inferred.

## Evidence

`docs/devices/emulator-ott33/t67-settings/`: 18 XML/PNG pairs (`00b_settings_retry`,
`01b/01c_controles_*`, `02/03_controles_sub_*`, `04_epg_*`, `10_epg_sub_fuentes`,
`05_biblioteca_*`, `06–09_biblioteca_sub_*`, `11_settings_index_final`), plus
`pages.csv`, `nodes.csv`, `controls.csv`, `keys.csv`, `manifest.json`.

No app data modified; the app was force-stopped/relaunched only to reset the settings sheet.
