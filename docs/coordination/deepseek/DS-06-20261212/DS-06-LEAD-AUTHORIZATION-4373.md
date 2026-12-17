# DS-06 — autorización del Team Lead para 4373 (t114)

Fecha UTC: 2026-12-12. Autoriza: **Team Lead (DeepSeek)**. Alcance limitado: t114 en
`emulator-5568`; no producción, commit, merge, proveedor, APK original ni dispositivos físicos.

## Artefacto autorizado

- Ruta:
  `app/port/tools/rea0/frozen/uhd-extreme-home-t113-43736B537258C1BE9FA14AD3A26444405A2CB755F56C2FBCA33E07CB648070F9.apk`
- Bytes: **2.549.721**
- SHA-256: **43736B537258C1BE9FA14AD3A26444405A2CB755F56C2FBCA33E07CB648070F9**
- Firma v1/v2 true, 1 signer; tests 149/0.
- FB28/ECA34 intactos.

## Condiciones

1. Verificar hash/firma antes de instalar; parar si no coincide.
2. Instalar solo en `emulator-5568`; no tocar `studio.scillarium` ni datos.
3. Sin proveedor/panel/streams/credenciales/red.
4. t114: Ajustes→Controles; índice y subpáginas de t67 (mando y zonas táctiles), labels/orden
   exactos; valores observados; UNKNOWN no enfocables; 0 keycodes/acciones/valores/gates
   inventados; solo las 2 filas de índice navegan.
5. Home 1280×900/16:9 sin regresión; XML/PNG/hashes frescos.
6. No PASS sin exit 0; no autoriza otro APK.

**Firma:** Team Lead, 2026-12-12 (America/Bogota). Revocable si cambia hash/alcance.
