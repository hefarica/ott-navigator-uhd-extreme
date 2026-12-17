# REA-0 / t68 — original settings: Grabaciones, Parental, General, Premium/Acerca

Date: 2026-12-12 00:57–01:03 America/Bogota · `emulator-5568` (AVD `ott33`, SDK 33,
**1280x900**) · original `studio.scillarium.ottnavigator` **1.7.6.1** (versionCode 26110708),
data preserved. No install/uninstall/clear; no PIN entered; no control changed; no provider,
panel, stream or credentials.

## Manifest / separated tables

Directory: `docs/devices/emulator-ott33/t68-settings/`

| file | contents |
|---|---|
| `pages.csv` | 10 pages: page_id, section, route, label, status, timestamp, viewport, node/clickable/focusable counts, XML+PNG SHA-256, paths |
| `nodes.csv` | every XML node (id/text/desc/class/states/bounds) |
| `controls.csv` | clickable/focusable nodes only |
| `keys.csv` | observed text strings only (not defaults) |
| `manifest.json` | task/device/app/sections/counts/blocked-route summary |

Totals: **10 pages, 548 nodes, 104 controls, 99 observed text keys**. All page hashes are in
`pages.csv`; viewport 1280x900 on every page.

## Coverage

| section | captured | scroll / subpages | status |
|---|---|---|---|
| Grabaciones | premium login gate (`01b_grabaciones_gate_retry`) | content not reachable; no credentials entered | **BLOCKED_PREMIUM** |
| Acceso y control parental | top + 2 scrolls (`03_parental_top2`, `_scroll2`, `_scroll3`) | all three XML SHA-256 identical (`BE11ACC3…`) → no more content; subpages (`Restringir acceso`, `Categoría 18+`, `Ocultar…`, `Modo infantil`) are PIN-gated and were **not opened** | **PARTIAL** (page reached; PIN subpages not entered) |
| General | top + scroll (`04e_general`, `04f_general_scroll1`) | identical XML hash (`3F5F53B2…`); `Perfiles de usuario` premium label; `Copia de seguridad`, `Integración con servicios externos`, `Ajustes del sistema`, `Restablecer todos los ajustes` are actions/external and were **not invoked** | **PARTIAL** |
| Premium | premium login gate (`05b_premium`) | content not reachable; no credentials entered | **BLOCKED_PREMIUM** |
| Acerca de la aplicación | about page (`06b_acerca`) | shows “Versión y número de instalación v1.7.6.1 (34 días)”, “candy curtain entire special”, “Premium no activado”, Contactar/Privacy Policy/FAQ/update channel stable/Buscar actualizaciones | **REACHED** (external links/update checks not invoked) |

The settings index was re-observed (`00b_settings_retry`, `07_settings_index_final`). With
t62+t67+t68 the **12 settings sections are now nominally covered**, but this does **not** close
REA-0 and does not claim any effect, default or persistence.

## BLOCKED / not invoked

- **Grabaciones** and **Premium**: premium login gate; no credentials entered → **BLOCKED_PREMIUM**.
- **Acceso y control parental** subpages: PIN-gated; **no PIN entered** → not captured.
- **General** backup/restore/integration/system-settings actions: not invoked (would change
  state or open external settings).
- **Acerca de** Contactar/Privacy/FAQ/update-check: external/network actions not invoked.
- No EMPTY state was reached; none is claimed as PASS.

## Observed-state rule

Only captured XML/PNG facts are recorded. Strings such as “Auto (detección automática)”,
“Modo normal”, “v1.7.6.1 (34 días)”, “stable”, “activar” are **observed UI states**, not
factory defaults, effects or persistence. Pages, nodes, controls and keys are separated; no
key/default inventory is inferred.

## Evidence

`docs/devices/emulator-ott33/t68-settings/`: `00b_settings_retry`, `01b_grabaciones_gate_retry`,
`03_parental_top2`/`_scroll2`/`_scroll3`, `04e_general`/`04f_general_scroll1`, `05b_premium`,
`06b_acerca`, `07_settings_index_final` (XML+PNG), plus `pages.csv`, `nodes.csv`,
`controls.csv`, `keys.csv`, `manifest.json`.

No app data modified; force-stop/relaunch only reset the settings sheet. t70 remains waiting on
t69/DS-06 authorization; DC9C/9674 were not installed.
