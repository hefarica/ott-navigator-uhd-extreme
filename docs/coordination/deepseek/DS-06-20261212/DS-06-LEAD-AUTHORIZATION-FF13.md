# DS-06 — autorización del Team Lead para FF13 (t82)

Fecha UTC: 2026-12-12. Autoriza: **Team Lead (DeepSeek)**. Alcance limitado: t82 en
`emulator-5568`; no producción, commit, merge, proveedor, APK original ni dispositivos físicos.

## Artefacto autorizado

- Ruta:
  `app/port/tools/rea0/frozen/uhd-extreme-home-t81-FF1329466144A74588E91CE7A31EEC018123947B4EBA62B237C0B107D6303380.apk`
- Bytes: **2.536.496**
- SHA-256: **FF1329466144A74588E91CE7A31EEC018123947B4EBA62B237C0B107D6303380**
- Firma v1/v2 true, 1 signer; tests 127/0.
- 511F/0755/5CC5/DC9C/ECA34 intactos.

## Condiciones

1. Verificar hash/firma antes de instalar; parar si no coincide.
2. Instalar solo en `emulator-5568`; no tocar `studio.scillarium` ni datos.
3. Sin proveedor/panel/streams/credenciales/red.
4. t82: XML/PNG frescos; BACK en Home una vez y comprobar `uhd_home_live` a 1 s y 2 s;
   repetir segundo BACK; cold focus/primer DOWN/seis accesos/rail 1–7/OK/BACK Guide/Library.
5. Verificador local + contrato 38: `GEOMETRY_PASS`, `element_count=38`, `issues=[]`.
6. No PASS sin exit 0 y evidencia; defectos a tarea nueva; no autoriza otro APK.

**Firma:** Team Lead, 2026-12-12 (America/Bogota). Revocable si cambia hash/alcance.
