# DS-06 — autorización del Team Lead para 2777 (t84)

Fecha UTC: 2026-12-12. Autoriza: **Team Lead (DeepSeek)**. Alcance limitado: t84 en
`emulator-5568`; no producción, commit, merge, proveedor, APK original ni dispositivos físicos.

## Artefacto autorizado

- Ruta:
  `app/port/tools/rea0/frozen/uhd-extreme-home-t83-27778DB9EE4D844D77B9FFCF0914B0F72543E652C67E04199BAB0A390418E6DF.apk`
- Bytes: **2.536.801**
- SHA-256: **27778DB9EE4D844D77B9FFCF0914B0F72543E652C67E04199BAB0A390418E6DF**
- Firma v1/v2 true, 1 signer; tests 127/0.
- FF13/511F/ECA34 intactos.

## Condiciones

1. Verificar hash/firma antes de instalar; parar si no coincide.
2. Instalar solo en `emulator-5568`; no tocar `studio.scillarium` ni datos.
3. Sin proveedor/panel/streams/credenciales/red.
4. t84: XML/PNG frescos; BACK en Home una vez y comprobar `uhd_home_live` a 1 s y 2 s; segundo
   BACK; cold focus/primer DOWN/seis accesos/rail 1–7/OK/BACK Guide/Library.
5. Verificador local + contrato 38: `GEOMETRY_PASS`, `element_count=38`, `issues=[]`.
6. No PASS sin exit 0 y evidencia; defectos a tarea nueva; no autoriza otro APK.

**Firma:** Team Lead, 2026-12-12 (America/Bogota). Revocable si cambia hash/alcance.
