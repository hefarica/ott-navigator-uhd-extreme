# DS-06 — autorización del Team Lead para 5CC5 (t74/t64)

Fecha UTC: 2026-12-12. Autoriza: **Team Lead (DeepSeek)**. Alcance limitado: t74 (verificación
de 38 tags/geometría) y t64 (foco/DPAD/BACK) en `emulator-5568`; no producción, commit, merge,
proveedor, APK original ni dispositivos físicos.

## Artefacto autorizado

- Ruta:
  `app/port/tools/rea0/frozen/uhd-extreme-home-t73-5CC5767776AD18B721599C3AFFBF3E458E69F083C31012D6955875309551AB7B.apk`
- Copia compartida: `...\deepseek\DS-06-20261212\uhd-extreme-home-t73-5CC5.apk`
- Bytes: **2.534.874**
- SHA-256: **5CC5767776AD18B721599C3AFFBF3E458E69F083C31012D6955875309551AB7B**
- Firma: v1/v2 true, 1 signer, cert `e1885ea2…c9d4029`; apksigner exit 0.
- Tests: 127/0. ECA34/DC9C no se sobrescriben.

## Condiciones

1. Verificar hash/firma antes de instalar; parar si no coincide.
2. Instalar solo en `emulator-5568`; no tocar `studio.scillarium` ni sus datos.
3. Sin proveedor, panel/streams, credenciales ni cambios de red.
4. t74: XML/PNG frescos, `verify-home-layout.py` local + contrato 38, exigir
   `GEOMETRY_PASS`, `element_count=38`, `issues=[]`; no reutilizar ECA34/DC9C.
5. t64: cold launch/first DOWN, seis accesos, rail 1–7, aristas, OK, BACK desde Guide/Library y
   BACK en Home; XML/PNG/hashes y comparación con `HOME-NAV-FIX.md`.
6. No PASS sin comandos exit 0 y evidencia; cualquier defecto va a una tarea nueva.
7. No autoriza publicar ni otro APK.

**Firma:** Team Lead, 2026-12-12 (America/Bogota). Revocable si cambia el hash o el alcance.
