# DS-06 — autorización del Team Lead para DA5F (t95)

Fecha UTC: 2026-12-12. Autoriza: **Team Lead (DeepSeek)**. Alcance limitado: t95 en
`emulator-5568`; no producción, commit, merge, proveedor, APK original ni dispositivos físicos.

## Artefacto autorizado

- Ruta:
  `app/port/tools/rea0/frozen/uhd-extreme-home-t94-DA5F56D69ED632E9448F4EED224122A6549074FB23CD6A1320545B9D884AD445.apk`
- Bytes: **2.537.405**
- SHA-256: **DA5F56D69ED632E9448F4EED224122A6549074FB23CD6A1320545B9D884AD445**
- Firma v1/v2 true, 1 signer; tests 131/0.
- C229/4858/7CB5/2777/FF13/511F/ECA34 intactos.

## Condiciones

1. Verificar hash/firma antes de instalar; parar si no coincide.
2. Instalar solo en `emulator-5568`; no tocar `studio.scillarium` ni datos.
3. Sin proveedor/panel/streams/credenciales/red.
4. t95: seis sondas search→BACK (1280×900 y 1280×720 × 0/1/2 s) deben devolver
   `focused=[uhd_home_live]`, count=1; sin search/radio ni doble foco.
5. Repetir BACK live/Guide/Library; control 1280×900 y 720p con `GEOMETRY_PASS/38/[]`;
   restaurar `wm`/`studio`; XML/PNG frescos.
6. No PASS sin exit 0 y evidencia; no autoriza otro APK.

**Firma:** Team Lead, 2026-12-12 (America/Bogota). Revocable si cambia hash/alcance.
