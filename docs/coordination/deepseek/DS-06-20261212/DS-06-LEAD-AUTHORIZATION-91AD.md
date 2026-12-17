# DS-06 — autorización del Team Lead para 91AD (t154)

Fecha UTC: 2026-12-12. Autoriza: **Team Lead (DeepSeek)**. Alcance limitado: t154 en
`emulator-5568`; no producción, no commit, no proveedor.

## Artefacto autorizado

- Ruta:
  `app/port/tools/rea0/frozen/uhd-extreme-home-t153-91ADD8736D0AA22285CD7241F6700E701356B8CE74182DCA4635F865F81F413C.apk`
- Bytes: **2.566.985**
- SHA-256: **91ADD8736D0AA22285CD7241F6700E701356B8CE74182DCA4635F865F81F413C**
- Firma v1/v2 true, 1 signer; tests 197/0.
- AE2A/ECA34 intactos.

## Condiciones

1. Verificar hash/firma antes de instalar; parar si no coincide.
2. Instalar solo en `emulator-5568`; no tocar `studio.scillarium` ni datos.
3. Sin proveedor/red/VPS.
4. t154: capturar 720×1280? No: 1280×720, 1280×900, 1920×1080, 2560×1440 y 3840×2160;
   comprobar reloj completo `HH:mm`, fecha completa con mes, cajas exactas, 38 tags,
   HomeFocus/DPAD/BACK y geometría 1280×900/16:9 sin regresión.
5. Evidencia XML/PNG fresca; no declarar PASS visual global ni calidad de glifos.
6. No autoriza otro APK.

**Firma:** Team Lead, 2026-12-12 (America/Bogota). Revocable si cambia hash/alcance.
