# DS-06 — autorización del Team Lead para AE2A (t140)

Fecha UTC: 2026-12-12. Autoriza: **Team Lead (DeepSeek)**. Alcance limitado: t140 en
`emulator-5568`; no producción, commit, merge, proveedor, APK original.

## Artefacto autorizado

- Ruta:
  `app/port/tools/rea0/frozen/uhd-extreme-home-t139-AE2A4687FCEA8C94D5D3E30428086E42F50837231449F3824D3F11237CA70E64.apk`
- Bytes: **2.555.712**
- SHA-256: **AE2A4687FCEA8C94D5D3E30428086E42F50837231449F3824D3F11237CA70E64**
- Firma v1/v2 true, 1 signer; tests 176/0.
- 6843/ECA34 intactos.

## Condiciones

1. Verificar hash/firma antes de instalar; parar si no coincide.
2. Instalar solo en `emulator-5568`; no tocar `studio.scillarium` ni datos.
3. Sin proveedor real/credenciales/red; fixture local permitido.
4. t140: cargar fixture con categoría Radio; solo emisoras Radio, show_numbers ON/OFF,
   selección reproduce streamId correcto, vacío sin Radio, geometría/HomeFocus.
5. No PASS sin exit 0; no autoriza otro APK.

**Firma:** Team Lead, 2026-12-12 (America/Bogota). Revocable si cambia hash/alcance.
