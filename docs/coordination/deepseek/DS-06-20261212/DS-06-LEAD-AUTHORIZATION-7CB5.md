# DS-06 — autorización del Team Lead para 7CB5 (t89)

Fecha UTC: 2026-12-12. Autoriza: **Team Lead (DeepSeek)**. Alcance limitado: t89 en
`emulator-5568`; no producción, commit, merge, proveedor, APK original ni dispositivos físicos.

## Artefacto autorizado

- Ruta:
  `app/port/tools/rea0/frozen/uhd-extreme-home-t88-7CB565C0EB728FD81B27A0AA18E6CF8AC7140C7EB29260C77393EEB1DB8D29AB.apk`
- Bytes: **2.536.981**
- SHA-256: **7CB565C0EB728FD81B27A0AA18E6CF8AC7140C7EB29260C77393EEB1DB8D29AB**
- Firma v1/v2 true, 1 signer; tests 131/0.
- 2777/FF13/511F/ECA34 intactos.

## Condiciones

1. Verificar hash/firma antes de instalar; parar si no coincide.
2. Instalar solo en `emulator-5568`; no tocar `studio.scillarium` ni datos.
3. Sin proveedor/panel/streams/credenciales/red.
4. t89: contra `tools/HOME-LAYOUT-CONTRACT-16x9.json` (`491F8688…AE54`), capturar XML/PNG en
   1280×720@160, 1920×1080@240, 2560×1440@320 y 3840×2160@480; exigir `GEOMETRY_PASS`,
   `element_count=38`, `issues=[]` y 38/38 tags.
5. Control 1280×900@160: `GEOMETRY_PASS/38/[]`; restaurar `wm size/density`.
6. DPAD/BACK/foco deben conservarse; no PASS sin evidencia fresca.
7. No autoriza publicar ni otro APK.

**Firma:** Team Lead, 2026-12-12 (America/Bogota). Revocable si cambia hash/alcance.
