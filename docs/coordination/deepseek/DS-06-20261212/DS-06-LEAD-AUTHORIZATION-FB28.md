# DS-06 — autorización del Team Lead para FB28 (t112)

Fecha UTC: 2026-12-12. Autoriza: **Team Lead (DeepSeek)**. Alcance limitado: t112 en
`emulator-5568`; no producción, commit, merge, proveedor, APK original ni dispositivos físicos.

## Artefacto autorizado

- Ruta:
  `app/port/tools/rea0/frozen/uhd-extreme-home-t111-FB28554627990DF50B8567BF14F6701C120669E372DCF9D91F9C1CEE7FC94026.apk`
- Bytes: **2.546.297**
- SHA-256: **FB28554627990DF50B8567BF14F6701C120669E372DCF9D91F9C1CEE7FC94026**
- Firma v1/v2 true, 1 signer; tests 145/0.
- 2CEB/ECA34 intactos.

## Condiciones

1. Verificar hash/firma antes de instalar; parar si no coincide.
2. Instalar solo en `emulator-5568`; no tocar `studio.scillarium` ni datos.
3. Sin proveedor/panel/streams/credenciales/red.
4. t112: Ajustes→Datos del proveedor; labels/orden t58/t62; valores reales de IngestUiState
   sin baseUrl/username/password/externalPlaylist; UNKNOWN (API version) no enfocable; sin
   controles/gates inventados.
5. Home 1280×900/16:9 sin regresión; XML/PNG/hashes frescos.
6. No PASS sin exit 0; no autoriza otro APK.

**Firma:** Team Lead, 2026-12-12 (America/Bogota). Revocable si cambia hash/alcance.
