# DS-06 — autorización del Team Lead para 4858 (t91)

Fecha UTC: 2026-12-12. Autoriza: **Team Lead (DeepSeek)**. Alcance limitado: t91 en
`emulator-5568`; no producción, commit, merge, proveedor, APK original ni dispositivos físicos.

## Artefacto autorizado

- Ruta:
  `app/port/tools/rea0/frozen/uhd-extreme-home-t90-48585F1D1AD6C023E93238F2C91DC8AFF3E65362BDABD9E631C97D6BBE32DA96.apk`
- Bytes: **2.537.846**
- SHA-256: **48585F1D1AD6C023E93238F2C91DC8AFF3E65362BDABD9E631C97D6BBE32DA96**
- Firma v1/v2 true, 1 signer; tests 131/0.
- 7CB5/2777/FF13/511F/ECA34 intactos.

## Condiciones

1. Verificar hash/firma antes de instalar; parar si no coincide.
2. Instalar solo en `emulator-5568`; no tocar `studio.scillarium` ni datos.
3. Sin proveedor/panel/streams/credenciales/red.
4. t91: enfocar `uhd_home_search`, BACK una vez; comprobar **un único** `uhd_home_live` a
   0/1/2 s (sin `uhd_home_search` ni doble foco); repetir BACK live/Guide/Library.
5. Control 1280×900 y 1280×720@160: `GEOMETRY_PASS`, 38/38, `issues=[]`; restaurar `wm`.
6. No PASS sin XML/PNG frescos y exit 0; no autoriza otro APK.

**Firma:** Team Lead, 2026-12-12 (America/Bogota). Revocable si cambia hash/alcance.
