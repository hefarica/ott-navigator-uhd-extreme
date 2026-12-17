# T83 — BACK en Home: retries 600/1200/2000 ms + restore on focus loss

Fecha: 2026-12-12. Base: t81/FF13. No se instaló; t84 verifica. **Sin PASS.**

## t82 confirmó

FF13: geometría, cold focus, primer DOWN y DPAD PASS; BACK1 en Home seguía NO_FOCUS a 1 s/2 s;
BACK2 recuperaba `uhd_home_live`. Los reintentos de t81 terminaban a 240 ms.

## Corrección

- `BackHandler` en HOME mantiene la petición en el mismo evento:
  `restoreHomeId=INITIAL; requestHomeFocus(INITIAL); focusEpoch++`.
- `LaunchedEffect(panel,focusEpoch)` reintenta a **600 ms, 1200 ms y 2000 ms** además de la
  petición inmediata y tras `withFrameNanos`.
- Los reintentos usan `retryHomeFocus()`, que **no roba foco si el usuario ya movió**:
  solo actúa si `focusedHomeId == restoreHomeId`.
- El root (focusTarget) añade `onFocusChanged`: si el panel es HOME y Android pierde el foco,
  vuelve a pedir `focusedHomeId ?: restoreHomeId`.
- No se toca DPAD, HomeFocusPolicy, 38 tags, geometría, labels, player/APE/proveedor/studio.

## Build

- `:app:testBaseDebugUnitTest` exit 0: **127/0**.
- `:app:assembleBaseRelease` exit 0.
- APK nuevo x86_64: **2.536.801 B**, SHA-256
  **27778DB9EE4D844D77B9FFCF0914B0F72543E652C67E04199BAB0A390418E6DF**.
- apksigner --verbose: v1/v2 true, 1 signer, exit 0.
- Freeze: `tools/rea0/frozen/uhd-extreme-home-t83-27778DB9...E6DF.apk` + SHA256SUMS.
- FF13 `FF132946...03380`, 511F `511F7D3C...DCA30`, ECA34 `ECA34B2F...6895` intactos.
- El contrato t83 verifica también FF13 (apksigner exit 0); el APK nuevo es para t84.

## Pendiente t84

Autorizar 2777, instalar solo en emulator-5568, BACK en Home y comprobar `uhd_home_live` a
1 s y 2 s con XML real; repetir BACK y confirmar que DPAD/geometría siguen PASS. No se declara PASS.
