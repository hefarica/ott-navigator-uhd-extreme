# DS-06 — autorización del Team Lead para 1CED (t123)

Fecha UTC: 2026-12-12. Autoriza: **Team Lead (DeepSeek)**. Alcance limitado: t123 en
`emulator-5568`; no producción, commit, merge, proveedor, APK original ni dispositivos físicos.

## Artefacto autorizado

- Ruta:
  `app/port/tools/rea0/frozen/uhd-extreme-home-t122-1CED8B14808952B83AEE2777F53CBD303A5F3FCA59612CFEB375EA9B39D41936.apk`
- Bytes: **2.551.638**
- SHA-256: **1CED8B14808952B83AEE2777F53CBD303A5F3FCA59612CFEB375EA9B39D41936**
- Firma v1/v2 true, 1 signer; tests 160/0.
- 3AE0/ECA34 intactos.

## Condiciones

1. Verificar hash/firma antes de instalar; parar si no coincide.
2. Instalar solo en `emulator-5568`; no tocar `studio.scillarium` ni datos.
3. Sin proveedor/panel/streams/credenciales/red.
4. t123: `show_numbers=true` muestra prefijo `num` real en Live y Search; false lo oculta y
   conserva el nombre; cambio visible al alternar/recomponer; no se infiere calidad.
5. Home 1280×900/16:9 sin regresión; XML/PNG/hashes frescos.
6. No PASS sin exit 0; no autoriza otro APK.

**Firma:** Team Lead, 2026-12-12 (America/Bogota). Revocable si cambia hash/alcance.
