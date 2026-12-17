# DS-06 — autorización del Team Lead para FCD8 (t118)

Fecha UTC: 2026-12-12. Autoriza: **Team Lead (DeepSeek)**. Alcance limitado: t118 en
`emulator-5568`; no producción, commit, merge, proveedor, APK original ni dispositivos físicos.

## Artefacto autorizado

- Ruta:
  `app/port/tools/rea0/frozen/uhd-extreme-home-t117-FCD8BDB4ED13B8B8650A225967A5EEC3632CD467FF30AAFD83E195BAEFE83678.apk`
- Bytes: **2.550.682**
- SHA-256: **FCD8BDB4ED13B8B8650A225967A5EEC3632CD467FF30AAFD83E195BAEFE83678**
- Firma v1/v2 true, 1 signer; tests 152/0.
- ADCD/ECA34 intactos.

## Condiciones

1. Verificar hash/firma antes de instalar; parar si no coincide.
2. Instalar solo en `emulator-5568`; no tocar `studio.scillarium` ni datos.
3. Sin proveedor/panel/streams/credenciales/red.
4. t118: verificar que `buffer_seconds` persistido 30/60/90 llega al `maxBufferMs` del
   `DefaultLoadControl` antes del arranque del servicio; inválido/UNKNOWN conserva default;
   floor/cap y bytes positivos; contrato Media3 (tunnel/passthrough) intacto.
5. Home 1280×900/16:9 sin regresión; XML/PNG/hashes frescos.
6. No PASS sin exit 0; no autoriza otro APK.

**Firma:** Team Lead, 2026-12-12 (America/Bogota). Revocable si cambia hash/alcance.
