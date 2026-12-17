# T92 — BACK desde search: transferir foco, no añadir owner

Fecha: 2026-12-12. Base: t91/4858. No se instaló; t93 verifica. **Sin PASS.**

## t91 confirmó

Con foco en `uhd_home_search`, el primer BACK dejaba search a 0/1/2 s; el segundo/tercer BACK
producían `[uhd_home_live, uhd_home_search]` / `[uhd_home_live, uhd_home_radio]` (dos owners).
Los `requestFocus` repetidos de t90 añadían foco, no lo transferían; el bucle 5.1 s no resolvía.

## Corrección

- `handleBack()` central:
  - si `panel != HOME`: `closeHome()` y restaura el id lógico de la sección;
  - si `panel == HOME`: `focusManager.clearFocus(force = true)` **antes** de pedir
    `uhd_home_live`, fija `restoreHomeId/focusedHomeId` y solicita el `FocusRequester`.
- BACK se intercepta en **root `onPreviewKeyEvent` para `Key.Back`** y se consume; el
  `BackHandler(enabled=true)` queda como respaldo con el mismo `handleBack()`.
- `LaunchedEffect(panel,focusEpoch)` hace una petición inmediata y **una sola** tras
  `withFrameNanos`; se eliminó el bucle de 5.1 s y los reintentos que duplicaban owner.
- `clearFocus(force=true)` elimina search/radio antes de transferir; no se vuelve a pedir search.
- DPAD, HomeFocusPolicy, 38 tags, geometría 1280x900/16:9 intactos.

## Build

- `:app:testBaseDebugUnitTest` exit 0: **131/0**.
- `:app:assembleBaseRelease` exit 0.
- APK nuevo x86_64: **2.537.124 B**, SHA-256
  **C2290E3600300627835DE9FCDA8838F6384E37BB89C47EF7356EA1CA6BD8A7A6**.
- apksigner --verbose: v1/v2 true, 1 signer, exit 0.
- Freeze: `tools/rea0/frozen/uhd-extreme-home-t92-C2290E36...A7A6.apk` + SHA256SUMS.
- 4858 `48585F1D...DA96`, 7CB5 `7CB565C0...29AB`, ECA34 `ECA34B2F...6895` intactos.

## Pendiente t93

Autorizar C229, install solo emulator-5568; seis sondas search→BACK (900/720 × 0/1/2 s) deben
dar `focused=[uhd_home_live]` y `count=1`; repetir BACK live/Guide/Library; geometría
1280x900/720 GEOMETRY_PASS/38/[]. No se declara PASS.
