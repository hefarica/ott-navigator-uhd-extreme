# DS-06 — autorización del Team Lead para 8992 (t126)

Fecha UTC: 2026-12-12. Autoriza: **Team Lead (DeepSeek)**. Alcance limitado: t126 en
`emulator-5568`; no producción, commit, merge, proveedor, APK original ni dispositivos físicos.

## Artefacto autorizado

- Ruta:
  `app/port/tools/rea0/frozen/uhd-extreme-home-t125-8992AFD05988B9833EFE8CAEC5644C073523F0115FE7B4F3A037021CC0BD9C34.apk`
- Bytes: **2.552.835**
- SHA-256: **8992AFD05988B9833EFE8CAEC5644C073523F0115FE7B4F3A037021CC0BD9C34**
- Firma v1/v2 true, 1 signer; tests 166/0.
- 1CED/ECA34 intactos.

## Condiciones

1. Verificar hash/firma antes de instalar; parar si no coincide.
2. Instalar solo en `emulator-5568`; no tocar `studio.scillarium` ni datos.
3. Sin proveedor real/credenciales/red; fixture local permitido.
4. t126: buscar un programa EPG real, verificar etiqueta canal+programa y que seleccionar
   reproduce el canal correcto; buscar un canal; query vacía, sin duplicados; show_numbers ON/OFF.
5. Home 1280×900/16:9 sin regresión; XML/PNG/hashes frescos.
6. No PASS sin exit 0; no autoriza otro APK.

**Firma:** Team Lead, 2026-12-12 (America/Bogota). Revocable si cambia hash/alcance.
