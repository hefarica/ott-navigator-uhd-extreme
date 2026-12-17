# DS-06 — autorización del Team Lead para 511F (t80)

Fecha UTC: 2026-12-12. Autoriza: **Team Lead (DeepSeek)**. Alcance limitado: t80 en
`emulator-5568`; no producción, commit, merge, proveedor, APK original ni dispositivos físicos.

## Artefacto autorizado

- Ruta:
  `app/port/tools/rea0/frozen/uhd-extreme-home-t79-511F7D3C3103A01CF353DB15FA82B421C220B515816666A917C431D58D9DCA30.apk`
- Bytes: **2.535.635**
- SHA-256: **511F7D3C3103A01CF353DB15FA82B421C220B515816666A917C431D58D9DCA30**
- Firma v1/v2 true, 1 signer; tests 127/0.
- ECA34/DC9C/5CC5/0755 intactos.

## Condiciones

1. Verificar hash/firma antes de instalar; parar si no coincide.
2. Instalar solo en `emulator-5568`; no tocar `studio.scillarium` ni datos.
3. Sin proveedor/panel/streams/credenciales/red.
4. t80: XML/PNG frescos; comprobar 38 tags, iconos main 72×72 y secondary 38×38;
   `verify-home-layout.py` local + contrato 38 debe dar `GEOMETRY_PASS`, `element_count=38`,
   `issues=[]`.
5. DPAD: cold focus, primer DOWN, seis accesos, rail 1–7, OK; BACK desde Guide/Library y
   BACK en Home con foco visible (no NO_FOCUS).
6. No PASS sin exit 0 y evidencia; defectos a tarea nueva; no autoriza otro APK.

**Firma:** Team Lead, 2026-12-12 (America/Bogota). Revocable si cambia hash/alcance.
