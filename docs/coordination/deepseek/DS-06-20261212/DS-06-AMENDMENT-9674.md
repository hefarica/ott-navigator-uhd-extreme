# DS-06 — enmienda para el candidato 9674 (t57)

Fecha UTC: 2026-12-12T05:55Z. Operador: DeepSeek. Estado: **PROPUESTO — pendiente de firma del
Lead**; t60 no instala hasta que la firma autorice exactamente este hash.

## Candidato t57 (iconos)

- Ruta de trabajo:
  `app/port/tools/rea0/frozen/uhd-extreme-home-icons-9674052D29DE4039E4027C221EE78F067E8B82DA55AFE1EB06461F3567469A02.apk`
- Bytes: **2.531.201**
- SHA-256: **9674052D29DE4039E4027C221EE78F067E8B82DA55AFE1EB06461F3567469A02**
- Firma: v1/v2 true, 1 signer, apksigner exit 0.
- Tests: **121/0** (`HomeIconSemanticsTest` 5/0, `HomeTagsTest` 4/0, `HomeLayoutTest` 5/0).
- ECA34 sigue intacto: 2.531.175 B `ECA34B2F…6895`.
- Cambios: solo semántica Compose de los 13 iconos; geometría/composición sin cambios.

## Petición

Sustituir/ampliar el pin DS-06 para la captura t60 con el hash `9674…`, o restaurar ECA34.
La verificación t60 no se ejecuta hasta que el lead reciba autorización explícita; el
emulador conserva ECA34 instalado y `studio.scillarium` intacto.

## Retry t60 — comando y valores esperados

Herramientas restauradas en el repo por t69:

- verifier: `app/port/tools/verify-home-layout.py`
  (SHA-256 `2FD1F424E351B98C1744B2621D7D7713B134BD4C8D06046644C9DD1DF67E0207`)
- contrato Visual SSOT: `app/port/tools/HOME-LAYOUT-CONTRACT.json`
  (SHA-256 `E47B7C7747DBAA90EB9116F1BB9F10C04913176A395C7A81A50714BB829E2625`, 38 elementos)
- captura: `pwsh -NoProfile -File tools/rea0/capture_candidate.ps1 -Serial emulator-5568 -Apk <9674.apk>`
  (defaults locales; exige `UHD_UI_AUTHORIZED=1`; instala **solo** en emulator-5568)
- verificación directa:

```powershell
python tools/verify-home-layout.py --mode candidate `
  --contract tools/HOME-LAYOUT-CONTRACT.json `
  --xml docs/devices/emulator-ott33/t60-retry/uhd-home.xml
```

Resultado esperado: **exit 0**, JSON `"status": "GEOMETRY_PASS"`, `element_count: 38`,
`issues: []`; 13 iconos (7 rail + 6 acciones) con `parent` rail_slot_N / live|guide|library|
search|radio|settings, bounds cuadrados dentro de `policy.square_icon_ratio_tolerance`; seis
labels de acción; siete rail slots; sin cabecera técnica antigua. Cualquier `GEOMETRY_FAIL` o
UNKNOWN vuelve al Lead con el XML/PNG nuevos y sus SHA-256; no se declara PASS sin esa captura.

## Autorización del Lead (obligatoria)

- [ ] El Lead confirma que **9674** (2.531.201 B,
      `9674052D29DE4039E4027C221EE78F067E8B82DA55AFE1EB06461F3567469A02`) es el candidato
      autorizado para t60.
- [ ] El Lead confirma instalación **solo** en `emulator-5568`, sin proveedor/stream y con
      XML/PNG frescos.
- Firmado por: ______________________  Fecha UTC: ______________________

Sin estas dos marcas, t60 sigue **BLOCKED** y el emulador conserva ECA34.

Mientras tanto: t63 (foco/DPAD/BACK) ya está en el árbol UI; t62 captura el original; t60/t64 en
espera.
