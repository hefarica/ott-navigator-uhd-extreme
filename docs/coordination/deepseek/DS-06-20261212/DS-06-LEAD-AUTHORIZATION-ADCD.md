# DS-06 — autorización del Team Lead para ADCD (t116)

Fecha UTC: 2026-12-12. Autoriza: **Team Lead (DeepSeek)**. Alcance limitado: t116 en
`emulator-5568`; no producción, commit, merge, proveedor, APK original ni dispositivos físicos.

## Artefacto autorizado

- Ruta:
  `app/port/tools/rea0/frozen/uhd-extreme-home-t115-ADCDA362C320C2A3853E149FE9CBC1F075B0CA99C26E08CD10CBD1EB223D50F8.apk`
- Bytes: **2.549.723**
- SHA-256: **ADCDA362C320C2A3853E149FE9CBC1F075B0CA99C26E08CD10CBD1EB223D50F8**
- Firma v1/v2 true, 1 signer; tests 149/0.
- 4373/ECA34 intactos.

## Condiciones

1. Verificar hash/firma antes de instalar; parar si no coincide.
2. Instalar solo en `emulator-5568`; no tocar `studio.scillarium` ni datos.
3. Sin proveedor/panel/streams/credenciales/red.
4. t116: resumen táctil exacto `Doble toque, deslizamiento horizontal, deslizamiento vertical`;
   mando/táctil exactos; UNKNOWN no enfocables; solo 2 filas índice navegan; 0 keycodes/gates
   inventados.
5. Home 1280×900/16:9 sin regresión; XML/PNG/hashes frescos.
6. No PASS sin exit 0; no autoriza otro APK.

**Firma:** Team Lead, 2026-12-12 (America/Bogota). Revocable si cambia hash/alcance.
