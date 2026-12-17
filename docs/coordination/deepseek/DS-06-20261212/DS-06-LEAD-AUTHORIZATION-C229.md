# DS-06 — autorización del Team Lead para C229 (t93)

Fecha UTC: 2026-12-12. Autoriza: **Team Lead (DeepSeek)**. Alcance limitado: t93 en
`emulator-5568`; no producción, commit, merge, proveedor, APK original ni dispositivos físicos.

## Artefacto autorizado

- Ruta:
  `app/port/tools/rea0/frozen/uhd-extreme-home-t92-C2290E3600300627835DE9FCDA8838F6384E37BB89C47EF7356EA1CA6BD8A7A6.apk`
- Bytes: **2.537.124**
- SHA-256: **C2290E3600300627835DE9FCDA8838F6384E37BB89C47EF7356EA1CA6BD8A7A6**
- Firma v1/v2 true, 1 signer; tests 131/0.
- 4858/7CB5/2777/FF13/511F/ECA34 intactos.

## Condiciones

1. Verificar hash/firma antes de instalar; parar si no coincide.
2. Instalar solo en `emulator-5568`; no tocar `studio.scillarium` ni datos.
3. Sin proveedor/panel/streams/credenciales/red.
4. t93: seis sondas search→BACK (1280×900 y 1280×720 × 0/1/2 s) deben devolver
   `focused=[uhd_home_live]`, count=1; sin search/radio ni doble foco.
5. Repetir BACK live/Guide/Library; control 1280×900 y 720p con `GEOMETRY_PASS/38/[]`;
   restaurar `wm` y `studio`.
6. No PASS sin XML/PNG frescos y exit 0; no autoriza otro APK.

**Firma:** Team Lead, 2026-12-12 (America/Bogota). Revocable si cambia hash/alcance.
