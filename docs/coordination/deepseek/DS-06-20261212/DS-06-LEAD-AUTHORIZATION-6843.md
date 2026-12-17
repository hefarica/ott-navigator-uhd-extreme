# DS-06 — autorización del Team Lead para 6843 (t133)

Fecha UTC: 2026-12-12. Autoriza: **Team Lead (DeepSeek)**. Alcance limitado: t133 en
`emulator-5568`; no producción, commit, merge, proveedor, APK original ni dispositivos físicos.

## Artefacto autorizado

- Ruta:
  `app/port/tools/rea0/frozen/uhd-extreme-home-t132-684335B70F85385ECB0D8B84C1C48F747F097A9C8E80334A7CCE6F239BC5D7B6.apk`
- Bytes: **2.554.078**
- SHA-256: **684335B70F85385ECB0D8B84C1C48F747F097A9C8E80334A7CCE6F239BC5D7B6**
- Firma v1/v2 true, 1 signer; tests 172/0.
- 5F3C/ECA34 intactos.

## Condiciones

1. Verificar hash/firma antes de instalar; parar si no coincide.
2. Instalar solo en `emulator-5568`; no tocar `studio.scillarium` ni datos.
3. Sin proveedor/panel/streams/credenciales/red.
4. t133: 1280×900 clock `[1164,32][1236,70]` y date `[1049,70][1236,102]`; 720 mantiene
   `[1186,32][1236,57]`/`[1069,57][1236,89]`; ambos `GEOMETRY_PASS/38/[]`.
5. Nuevo diff visual: mejora glifos/tinta; 38 tags/HomeFocus; sin activos propietarios ni
   settings/player/APE/studio. No visual PASS si glifos 2/3/7 siguen Material Icons; documentar.
6. No autoriza otro APK.

**Firma:** Team Lead, 2026-12-12 (America/Bogota). Revocable si cambia hash/alcance.
