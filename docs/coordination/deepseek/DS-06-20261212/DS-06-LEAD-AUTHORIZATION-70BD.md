# DS-06 — autorización del Team Lead para 70BD (t106)

Fecha UTC: 2026-12-12. Autoriza: **Team Lead (DeepSeek)**. Alcance limitado: t106 en
`emulator-5568`; no producción, commit, merge, proveedor, APK original ni dispositivos físicos.

## Artefacto autorizado

- Ruta:
  `app/port/tools/rea0/frozen/uhd-extreme-home-t105-70BD53D003EAF3F03F739F078662643699DCB768C2FF81BBADEE9CCADA7065D3.apk`
- Bytes: **2.542.272**
- SHA-256: **70BD53D003EAF3F03F739F078662643699DCB768C2FF81BBADEE9CCADA7065D3**
- Firma v1/v2 true, 1 signer; tests 136/0.
- 7CB5/2777/FF13/511F/ECA34 intactos.

## Condiciones

1. Verificar hash/firma antes de instalar; parar si no coincide.
2. Instalar solo en `emulator-5568`; no tocar `studio.scillarium` ni datos.
3. Sin proveedor/panel/streams/credenciales/red.
4. t106: Ajustes → Reproductor; labels/orden t62; `buffer_seconds` y toggles mutan y persisten
   tras relanzar; INFO/UNKNOWN no enfocables ni mutables; SettingsGate aplica.
5. Geometría Home 1280×900/16:9 sin regresión; `studio.scillarium` intacto.
6. XML/PNG/hashes frescos; no PASS sin exit 0; no autoriza otro APK.

**Firma:** Team Lead, 2026-12-12 (America/Bogota). Revocable si cambia hash/alcance.
