# REA-0 — adopción del inventario del PR #1

Fecha: 2026-12-11. Fuente: PR **#1** (`docs(state): checkpoint fase 0`), rama
`rea0-audit-20261211`, commit **`acc790b`**, base `fix/playback`. El PR sigue **DRAFT**; el
gate REA-0 sigue **OPEN**. No se declara cerrado.

## Evidencia adoptada (sin sobrescribir STATE/README del PR)

- `docs/FEATURE_INVENTORY.md`
- `docs/FEATURE_INVENTORY_PROTOTYPE.md`
- `docs/KEYS_1761.tsv` (285 entradas; 285 cadenas distintas)
- `docs/KEYS_METHOD_1761.md`
- `docs/LABELS_ES_EN.tsv`
- `docs/PAGES_1761.md`
- `docs/SETTINGS_TREE_1761.md`
- `docs/SETTINGS_TREE_PROTOTYPE.md`
- `docs/DELTA_1694_1761.md`
- `docs/DELTA_STATIC_1761.md`
- `docs/QA_RECONCILIATION_20261211.md`
- `docs/REA-0-CONTINUATION-20261211.md`
- `docs/REA_RESUME.md`
- `docs/REA_RUNTIME_INCIDENTS.md`
- `docs/REA_SOURCE.md`

## Lo que el inventario acredita

- APK oficial 1.7.6.1, SHA256 `407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570`.
- **2 páginas** realmente capturadas; cobertura de las 12 secciones **no** acreditada.
- **17 filas visibles** catalogadas (7 controles/acciones + 10 menús/navegación), no 285
  controles.
- **285 claves** extraídas estáticamente; no equivalen a 285 controles ni a defaults.
- Valores observados no demuestran valores de fábrica; defaults/efectos = UNKNOWN.
- Tests `FeatureInventoryTest` 14/14 y evidencia en `docs/evidence/rea0/` del PR.

## Lo que NO se puede declarar

- REA-0 cerrado.
- Paridad funcional de las 12 secciones.
- Que las 285 claves sean 285 funciones.
- Que una etiqueta estática pruebe persistencia o efecto.
- Que el APK original esté reconstruido.

## Uso en este repositorio

- `docs/VISUAL-SSOT.md`, `HOME-LAYOUT-CONTRACT.json`, `NAVIGATION-GRAPH.md`,
  `UI-PARITY-MATRIX.md` y `UI-ACCEPTANCE.md` son la capa visual/UX construida sobre esta
  referencia.
- El inventario REA-0 es la lista de trabajo para las doce secciones; cada función se marcará
  FUNCIONAL_VERIFICADA solo con ejecución y recibo.
