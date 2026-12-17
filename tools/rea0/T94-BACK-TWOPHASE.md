# T94 — BACK search: transferencia en dos fases + re-key

Fecha: 2026-12-12. Base: t93/C229 (6/6 live+search, count=2). No se instaló; t95 verifica.
**Sin PASS.**

## t93 confirmó

C229 deja `focused=[uhd_home_live, uhd_home_search]`, count=2 en 6/6 sondas 900/720 × 0/1/2 s;
`clearFocus(force)+request` en el mismo instante no retira el owner search.

## Corrección

1. **Un solo handler lógico:** `handleBack()` ya no hace clear/request; solo fija
   `restore/focused=INITIAL` e incrementa `focusEpoch`. Root `onPreviewKeyEvent(Key.Back)` y
   `BackHandler` llaman al mismo handler, con guarda `previewHandledBack` para que un mismo BACK
   no se procese dos veces.
2. **Recomposición del subárbol:** Rail, HomeCenter y HomeBottom van dentro de
   `key(focusEpoch)`. Al hacer BACK, los nodos search/live se destruyen y recrean; el nodo
   search anterior desaparece del árbol de accesibilidad en lugar de quedar focused.
3. **Transferencia en dos fases:** `LaunchedEffect(panel,focusEpoch)`:
   - `focusManager.clearFocus(force=true)`;
   - `withFrameNanos`;
   - segundo `clearFocus(force=true)`;
   - `withFrameNanos`;
   - **solo entonces** `requestHomeFocus(uhd_home_live)`.
   No hay `requestFocus` en el mismo instante del clear ni bucles de petición.
4. BACK Guide/Library sigue usando `closeHome()` y restaura su id; DPAD/38 tags/geometría
   1280x900/16:9 intactos.

## Build

- `:app:testBaseDebugUnitTest` exit 0: **131/0**.
- `:app:assembleBaseRelease` exit 0.
- APK nuevo x86_64: **2.537.405 B**, SHA-256
  **DA5F56D69ED632E9448F4EED224122A6549074FB23CD6A1320545B9D884AD445**.
- apksigner --verbose: v1/v2 true, 1 signer, exit 0.
- Freeze: `tools/rea0/frozen/uhd-extreme-home-t94-DA5F56D6...D445.apk` + SHA256SUMS.
- C229 `C2290E36...A7A6`, 4858 `48585F1D...DA96`, ECA34 `ECA34B2F...6895` intactos.

## Pendiente t95

Autorizar DA5F, install solo emulator-5568; seis sondas search→BACK (900/720 × 0/1/2 s) deben dar
`focused=[uhd_home_live]`, count=1; repetir live/Guide/Library y geometría. No se declara PASS.
