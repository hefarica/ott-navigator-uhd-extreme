# DS-06 — autorización del Team Lead para 3AE0 (t120)

Fecha UTC: 2026-12-12. Autoriza: **Team Lead (DeepSeek)**. Alcance limitado: t120 en
`emulator-5568`; no producción, commit, merge, proveedor, APK original ni dispositivos físicos.

## Artefacto autorizado

- Ruta:
  `app/port/tools/rea0/frozen/uhd-extreme-home-t119-3AE097A7F3B15B2FF5374E6949D8041A891F44B6E2D8A9B36D13F3F1EC93A7AC.apk`
- Bytes: **2.551.284**
- SHA-256: **3AE097A7F3B15B2FF5374E6949D8041A891F44B6E2D8A9B36D13F3F1EC93A7AC**
- Firma v1/v2 true, 1 signer; tests 156/0.
- FCD8/ECA34 intactos.

## Condiciones

1. Verificar hash/firma antes de instalar; parar si no coincide.
2. Instalar solo en `emulator-5568`; no tocar `studio.scillarium` ni datos.
3. Sin proveedor/panel/streams/credenciales/red.
4. t120: `pip=false` bloquea PiP manual y al salir del Home; `pip=true` + perfil allowPip +
   playback activo permite; perfil sin PiP y playback inactivo bloquean; razones distintas.
5. Home 1280×900/16:9 sin regresión; XML/PNG/hashes frescos.
6. No PASS sin exit 0; no autoriza otro APK.

**Firma:** Team Lead, 2026-12-12 (America/Bogota). Revocable si cambia hash/alcance.
