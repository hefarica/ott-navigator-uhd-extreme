# Reporte DeepSeek — REA-0 / VISUAL SSOT / SHOPPING (2026-12-11)

## Contexto de entrada

- Checkout: `app/port` (repositorio `hefarica/ott-navigator-uhd-extreme`), rama `fix/playback`.
- HEAD de entrada: **`24eadac`** (UI replica release evidence). Código UI en **`e2f2166`**.
- APK original de referencia: `studio.scillarium.ottnavigator` **1.7.6.1**, versionCode 26110708,
  SHA256 `407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570` (del inventario
  REA-0 del PR #1).
- Coordinación: leí `AGENTS.md`; no hago nuevos commits/pushes de esta fase. Entrego patch en
  `C:\Users\HFRC\Downloads\UhdExtreme-Coordinacion\deepseek\20261211-visual-ssot-rea0.patch`.

## Entregado

1. **REA-0 adoptado del PR #1** (commit `acc790b`, rama `rea0-audit-20261211`):
   `FEATURE_INVENTORY.md`, `KEYS_1761.tsv` (285 claves), `PAGES_1761.md`,
   `SETTINGS_TREE_1761.md`, `LABELS_ES_EN.tsv`, deltas, reconciliación y evidencias.
   El gate **sigue OPEN**: 2 páginas capturadas, 17 filas, 285 claves; no se declara cerrado.
2. **Documentos visuales obligatorios**:
   - `docs/VISUAL-SSOT.md`
   - `docs/HOME-LAYOUT-CONTRACT.json`
   - `docs/NAVIGATION-GRAPH.md`
   - `docs/UI-PARITY-MATRIX.md`
   - `docs/UI-ACCEPTANCE.md`
3. **Shopping tecnológico**: `docs/SHOPPING-REGISTER.md`, con licencias verificadas por API:
   - Apache-2.0: androidx/media, androidx/androidx.
   - MIT: mpv-android (wrapper), FidelityFX-CAS.
   - LGPL-2.1: libplacebo.
   - BSD-3-Clause-Clear: vvdec.
   - NOASSERTION/por leer LICENSE: FFmpeg, mpv core, hls.js, LCEVCdec; no se adoptan.
4. **Home réplica ya implementado y release** (commit `e2f2166`):
   fondo 1920×1080, Fira Sans Condensed, MDI, rail 56 dp medido, tiles y paneles.
   Captura release: `docs/devices/evidence/replica-home-release-20261211.png`.
   Referencia: `original-home-20261211.png`, `original-settings-20261211.png`.

## Verificación ejecutada

| Comando | Resultado |
|---|---|
| `gradle_locked.ps1 :app:assembleBaseDebug` | BUILD SUCCESSFUL |
| `gradle_locked.ps1 :app:assembleBaseDebug :app:assembleFullDebug :app:assembleBaseRelease :app:assembleFullRelease` | BUILD SUCCESSFUL 14m23s |
| `:app:testBaseDebugUnitTest` | **107 tests, 0 failures** (22 suites) |
| `apksigner verify` (6 release) | exit 0 |
| `audit_no_gms.ps1` | AUDIT PASS |
| `check_apk_size.ps1 -SkipBuild` | SIZE GATE PASS (2.83 MiB/ABI) |

APK release del HEAD UI:
- base: `2.971.791` B `C02C841BCEFD47473647122F97864CCB40623E4D695A5C9ECF454C4ECA407057`
- full: `2.971.801` B `D8BD13023DDBAC2946F295762711B775CFBA4094BB459CC0D8E0FB2B2A9689AA`

## Límites reales

- **REA-0 OPEN**: faltan las 12 secciones, subpáginas, defaults/efectos y delta runtime.
- **UI PARCIAL**: home y paneles principales replicados; submenús de Ajustes, VOD/radio,
  grabaciones/parental/premium y multi-resolución no certificados.
- **Geometría 1280×900**: rail 4.375 % vs objetivo 3.8 % (Δ0.575, dentro de 1 punto); centros
  principales ~42.85/52.19/61.6 % vs 42.5/51.9/61.3 % (Δ≤0.35); vertical del grupo ~48.6 %
  vs ~47.5 % (revisar). No se declara PASS visual.
- **Fondo**: jardín del APK actual; la captura del usuario muestra dunas; no hay decisión.
- **"Shopping"**: en la especificación es shopping **tecnológico** (investigación de repos),
  no una tienda UI; así se documentó.
- **APK/debug/release** ya probados en emulador, no en Xiaomi/Fire TV.

## Próxima fase propuesta (sujeta a coordinador)

1. Cerrar brechas REA-0 con capturas/XML/valores y mapear cada fila a clave/efecto.
2. Implementar submenús 1–12 y persistencia con tests ejecutables.
3. Normalizar layout a porcentajes y medir 720p/1080p/1440p/2160p (tolerancia 1 punto).
4. Curación 4K y módulos premium propios, sin tocar la presentación base.
5. Certificación de dispositivos y 2 h; no declarar PASS sin recibos.
