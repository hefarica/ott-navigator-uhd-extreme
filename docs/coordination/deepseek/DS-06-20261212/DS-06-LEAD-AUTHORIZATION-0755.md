# DS-06 — autorización del Team Lead para 0755 (t78)

Fecha UTC: 2026-12-12. Autoriza: **Team Lead (DeepSeek)**. Alcance limitado: t78 en
`emulator-5568`; no producción, commit, merge, proveedor, APK original ni dispositivos físicos.

## Artefacto autorizado

- Ruta:
  `app/port/tools/rea0/frozen/uhd-extreme-home-t77-0755B4DCE89E9319545277A1E724B49B1291E041C56DB9487E744A5350410E57.apk`
- Bytes: **2.535.028**
- SHA-256: **0755B4DCE89E9319545277A1E724B49B1291E041C56DB9487E744A5350410E57**
- Firma v1/v2 true, 1 signer, cert `e1885ea2…c9d4029`; tests 127/0.
- ECA34/DC9C/5CC5 intactos.

## Condiciones

1. Verificar hash/firma antes de instalar; parar si no coincide.
2. Instalar solo en `emulator-5568`; no tocar `studio.scillarium` ni sus datos.
3. Sin proveedor, panel/streams, credenciales ni cambios de red.
4. Capturar XML/PNG frescos; verificar 38 tags, 6 acciones, 7 rail slots, iconos
   main 72×72 y secondary 38×38; `verify-home-layout.py` local con contrato 38 debe dar
   `GEOMETRY_PASS`, `element_count=38`, `issues=[]`.
5. Verificar DPAD: cold focus, primer DOWN, seis accesos, rail 1–7, OK, BACK desde
   Guide/Library y BACK en Home; evidencia `edges.csv` + XML/PNG.
6. No PASS sin exit 0 y evidencia; defectos a tarea nueva; no autoriza otro APK.

**Firma:** Team Lead, 2026-12-12 (America/Bogota). Revocable si cambia hash/alcance.
