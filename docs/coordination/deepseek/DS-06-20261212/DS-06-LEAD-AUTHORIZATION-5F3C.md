# DS-06 — autorización del Team Lead para 5F3C (t131)

Fecha UTC: 2026-12-12. Autoriza: **Team Lead (DeepSeek)**. Alcance limitado: t131 en
`emulator-5568`; no producción, commit, merge, proveedor, APK original ni dispositivos físicos.

## Artefacto autorizado

- Ruta:
  `app/port/tools/rea0/frozen/uhd-extreme-home-t130-5F3C27006D3FE8D40D42509D75B9763ADDF3CD4175E6C934D3D3D8AA8F73B82B.apk`
- Bytes: **2.553.800**
- SHA-256: **5F3C27006D3FE8D40D42509D75B9763ADDF3CD4175E6C934D3D3D8AA8F73B82B**
- Firma v1/v2 true, 1 signer; tests 170/0.
- 8992/ECA34 intactos.

## Condiciones

1. Verificar hash/firma antes de instalar; parar si no coincide.
2. Instalar solo en `emulator-5568`; no tocar `studio.scillarium` ni datos.
3. Sin proveedor/panel/streams/credenciales/red.
4. t131: capturar 1280×720 y reproducir diff; verificar reducción de glifos rail (slots 2/3/7),
   clock ~48×15, date ~160×23, tinta #9A/#72/#A2; 38 tags/bounds/HomeFocus y geometría sin
   regresión. La identidad de glifos 2/3/7 sigue siendo Material Icons: solo escala/tinta.
5. No PASS visual si quedan diferencias de identidad de glifo; documentarlas.
6. No autoriza otro APK.

**Firma:** Team Lead, 2026-12-12 (America/Bogota). Revocable si cambia hash/alcance.
