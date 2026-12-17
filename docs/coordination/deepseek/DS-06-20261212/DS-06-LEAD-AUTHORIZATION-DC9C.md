# DS-06 — autorización del Team Lead para DC9C (t64/t70)

Fecha UTC: 2026-12-12. Autoriza: **Team Lead (DeepSeek)**. Coordinación: REA0-COORD-20261211-01.
Alcance limitado: **pruebas visuales t64 y t70** en `emulator-5568`; no producción, no merge,
no commit, no proveedor, no APK original. No sustituye la certificación ni cierra REA-0.

## Artefacto autorizado

- Ruta:
  `app/port/tools/rea0/frozen/uhd-extreme-home-nav-DC9CDA28DDAA28F26808590DA08D8A28CF8546B54847382F50B29801515DDFB1.apk`
- Copia compartida:
  `...\deepseek\DS-06-20261212\uhd-extreme-home-nav-DC9C.apk`
- Bytes: **2.533.976**
- SHA-256: **DC9CDA28DDAA28F26808590DA08D8A28CF8546B54847382F50B29801515DDFB1**
- Firma: v1/v2 true, 1 signer, cert `e1885ea2…c9d4029`; apksigner exit 0.
- Tests: 127/0. ECA34 y 9674 permanecen intactos.

## Condiciones de ejecución

1. Verificar bytes/SHA-256 y firma antes de instalar; si no coincide, parar.
2. Instalar solo en `emulator-5568` (AVD ott33); no tocar `studio.scillarium` ni sus datos.
3. No abrir proveedor, panel real, streams ni credenciales; no cambiar la red del host.
4. t64: cold launch, seis accesos, rail 1–7, DPAD/OK/BACK, foco y recuperación; XML/PNG nuevos.
5. t70: verificar 38 tags, 13 iconos, seis acciones, siete slots, bounds/ratio; usar
   `app/port/tools/verify-home-layout.py` con
   `app/port/tools/HOME-LAYOUT-CONTRACT.json`; exigir `GEOMETRY_PASS` y `issues=[]`.
6. Conservar XML/PNG/hashes y un informe PASS/FAIL; no reutilizar ECA34. No declarar PASS si el
   comando no sale 0 o falta evidencia.
7. Cualquier defecto se corrige en una tarea nueva; esta autorización no cubre otro APK.

## Firma

Autorizado por el Team Lead para t64/t70 el 2026-12-12 (America/Bogota). Revocable si se
modifica el hash o el alcance. No autoriza instalación en dispositivos físicos ni publicación.
