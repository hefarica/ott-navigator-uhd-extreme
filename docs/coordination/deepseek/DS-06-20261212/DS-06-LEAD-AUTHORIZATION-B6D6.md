# DS-06 — autorización del Team Lead para B6D6 (t108)

Fecha UTC: 2026-12-12. Autoriza: **Team Lead (DeepSeek)**. Alcance limitado: t108 en
`emulator-5568`; no producción, commit, merge, proveedor, APK original ni dispositivos físicos.

## Artefacto autorizado

- Ruta:
  `app/port/tools/rea0/frozen/uhd-extreme-home-t107-B6D6245BBD6FBAF73F861CADE8DB3D5105392EF7A33E17BEA0B8035EA88A2E68.apk`
- Bytes: **2.541.788**
- SHA-256: **B6D6245BBD6FBAF73F861CADE8DB3D5105392EF7A33E17BEA0B8035EA88A2E68**
- Firma v1/v2 true, 1 signer; tests 137/0.
- 70BD/511F/ECA34 intactos.

## Condiciones

1. Verificar hash/firma antes de instalar; parar si no coincide.
2. Instalar solo en `emulator-5568`; no tocar `studio.scillarium` ni datos.
3. Sin proveedor/panel/streams/credenciales/red.
4. t108: labels exactos `Zoom, %` y `(búfer, volumen)`, orden Codecs, 8 filas REPRODUCCIÓN
   INFO/UNKNOWN no enfocables; mutación de buffer/toggle visible sin relanzar y persistente;
   UNKNOWN no editable; gate documentado, no inventado.
5. Home 1280×900/16:9 sin regresión; XML/PNG/hashes frescos.
6. No PASS sin exit 0; no autoriza otro APK.

**Firma:** Team Lead, 2026-12-12 (America/Bogota). Revocable si cambia hash/alcance.
