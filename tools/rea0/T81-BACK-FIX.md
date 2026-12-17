# T81 — BACK en Home conserva foco (1s/2s)

Fecha: 2026-12-12. Base: t79/511F (t80: geometría y DPAD PASS; único fallo BACK→NO_FOCUS).
No se instaló; t82 verifica. **Sin PASS.**

## Fallo t80

Primer BACK en Home: `NO_FOCUS` a 1 s y 2 s; el segundo BACK recuperaba `uhd_home_live`.
El código anterior solo hacía `restoreHomeId=INITIAL; focusEpoch++` y el
`LaunchedEffect(panel,focusEpoch)` pedía foco tras `withFrameNanos`; la pérdida de foco
provocada por el propio BACK podía ocurrir después de esa única petición.

## Corrección

- `BackHandler` en HOME ahora **solicita foco en el mismo evento**:
  `restoreHomeId=INITIAL; requestHomeFocus(INITIAL); focusEpoch++`.
- `LaunchedEffect(panel,focusEpoch)` hace una petición inmediata, otra tras `withFrameNanos`,
  y reintentos acotados a **80 ms y 240 ms** después, para cubrir el teardown de foco del BACK.
- `requestHomeFocus` actualiza `focusedHomeId=target` antes de pedir el `FocusRequester`, así el
  DPAD ya conoce el nodo.
- No se toca DPAD, HomeFocusPolicy, 38 tags, geometría, labels, player/APE/proveedor/studio.

## Build

- `:app:testBaseDebugUnitTest` exit 0: **127/0**.
- `:app:assembleBaseRelease` exit 0.
- APK x86_64: **2.536.496 B**, SHA-256
  **FF1329466144A74588E91CE7A31EEC018123947B4EBA62B237C0B107D6303380**
- apksigner --verbose: v1/v2 true, 1 signer, exit 0.
- Freeze: `tools/rea0/frozen/uhd-extreme-home-t81-FF132946...03380.apk` + SHA256SUMS.
- 511F/0755/5CC5/DC9C/ECA34 intactos; no reutilizados.

## Pendiente t82

Autorizar FF13, instalar solo en `emulator-5568`, BACK en Home y comprobar foco `uhd_home_live`
a 1 s y 2 s; repetir BACK dos veces; confirmar que no hay NO_FOCUS y que DPAD/geometría siguen
PASS. No se declara PASS.
