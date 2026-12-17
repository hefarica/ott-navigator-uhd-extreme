# DS-06 — autorización del Team Lead para debug 0C08 (t144/t145)

Fecha UTC: 2026-12-12. Autoriza: **Team Lead (DeepSeek)**. Alcance limitado: verificación
on-device en `MiTV-AFMU1` (`192.168.1.2:5555`); no producción, no publicación, no VPS, no
proveedor. Artefacto **debug** solo para fixture local.

## Artefacto autorizado

- Ruta:
  `app/port/app/build/outputs/apk/base/debug/app-base-arm64-v8a-debug.apk` (mismo hash en las
  variantes debug de la build actual)
- Bytes: **12.790.160**
- SHA-256: **0C08FECC22B6B69DCAB30DD56597D91D219DD1282EC76A441917660BDBF82B1B**
- Firma debug v1/v2; test hooks de `AppGraph.isDebuggable` habilitados.

## Condiciones

1. Instalar solo en MiTV-AFMU1; desinstalar la release si hay conflicto de firma; no tocar
   `studio.scillarium` (no instalado) ni Canary/APE.
2. Sin VPS/red externa/proveedor/credenciales. Fixture local por `adb reverse`/LAN.
3. Lanzar con el hook local permitido; verificar que el paquete en foreground es
   `com.hfrc.ottnavigator.uhdextreme`, no `appnovatica.tv`.
4. Capturar `UHDGLES` (supported/status/chain) y `UHDSTATS` (estado, dropped, RSS, códec) durante
   ≥20 s; si falta soporte o fixture, `HOLD_NATIVE`/BLOCKED, nunca PASS.
5. No se autoriza release, tienda, VPS ni cambio de Canary/APE. Terminar con force-stop y limpiar
   `adb reverse`.

**Firma:** Team Lead, 2026-12-12 (America/Bogota). Revocable si cambia hash/alcance.
