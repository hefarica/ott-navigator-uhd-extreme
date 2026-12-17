# T69 — repair de la verificación t60 (Home icons)

Fecha: **2026-12-12** (America/Bogota). Base UI: t57 iconos + t63 foco/DPAD/BACK en el árbol de
trabajo. t69 **no cambia código de producto**; repara las dos causas del BLOCKED de t60 y deja el
candidato firmado congelado para t70.

## Findings de t60 y resolución

### BLOCKER-TOOL — verifier ausente: RESUELTO

- Restaurado en la ruta documentada:
  `app/port/tools/verify-home-layout.py`
  SHA-256 `2FD1F424E351B98C1744B2621D7D7713B134BD4C8D06046644C9DD1DF67E0207`.
- Contrato Visual SSOT correcto (38 `elements`) copiado a:
  `app/port/tools/HOME-LAYOUT-CONTRACT.json`
  SHA-256 `E47B7C7747DBAA90EB9116F1BB9F10C04913176A395C7A81A50714BB829E2625`.
  El `docs/HOME-LAYOUT-CONTRACT.json` del repo es otro contrato para
  `ui_layout_compare.py` (schema `elements.primary/secondary`); **no** debe usarse con este
  verifier.
- `tools/rea0/capture_candidate.ps1` ya no depende de `Downloads`: sus defaults son
  `tools/HOME-LAYOUT-CONTRACT.json` y `tools/verify-home-layout.py`; `OutDir` default
  `docs/devices/emulator-ott33/t60-retry`.
- Prueba negativa ejecutada: con el XML ECA34 (sin iconos) el verifier devuelve exit 1,
  `GEOMETRY_FAIL`, `uhd_home_rail_icon_1: expected one node; found 0`. La herramienta funciona y
  sigue detectando el defecto original; no se ha convertido en un PASS artificial.

### BLOCKER-AUTH — enmienda DS-06 para 9674: PREPARADA, PENDIENTE DE FIRMA DEL LEAD

`docs/coordination/deepseek/DS-06-20261212/DS-06-AMENDMENT-9674.md` queda reescrita como enmienda
**propuesta** con:

- pin exacto 9674 (2.531.201 B, SHA-256 `9674052D…7469A02`), instalación solo en `emulator-5568`;
- comando exacto de captura/verificación y valores esperados (38 elementos, 13 iconos, seis
  acciones, siete rail slots, ratio cuadrado, `GEOMETRY_PASS`, `issues=[]`);
- bloque de autorización con dos casillas y línea de firma del Lead.

**No se auto-firma**: sin la firma del Lead, t60 sigue BLOCKED por diseño DS-06. No se instaló
nada, no se abrió proveedor/stream, y el emulador conserva ECA34. Tampoco se produjeron XML/PNG
nuevos: hacerlo exigiría la instalación no autorizada.

## Comando y valores esperados para el retry t60

```powershell
# autorización + emulador reservado
$env:UHD_UI_AUTHORIZED="1"
pwsh -NoProfile -File tools/rea0/capture_candidate.ps1 `
  -Serial emulator-5568 `
  -Apk app/port/tools/rea0/frozen/uhd-extreme-home-icons-9674052D...apk

# o verificación directa del XML fresco
python tools/verify-home-layout.py --mode candidate `
  --contract tools/HOME-LAYOUT-CONTRACT.json `
  --xml docs/devices/emulator-ott33/t60-retry/uhd-home.xml
```

Esperado: exit 0, `"status": "GEOMETRY_PASS"`, `element_count: 38`, `issues: []`; 13 iconos
(7 rail + 6 acciones) con padre rail_slot_N / acción, cuadrados dentro de
`policy.square_icon_ratio_tolerance`; 6 labels de acción; 7 rail slots; sin cabecera técnica
antigua. Cualquier `GEOMETRY_FAIL`/`UNKNOWN` vuelve al Lead con XML/PNG y SHA-256 frescos; no se
declara PASS.

## Candidato t69 congelado

El árbol UI actual es el de t63 (HomeFocusPolicy + iconos t57), release firmado:

- `app/port/app/build/outputs/apk/base/release/app-base-x86_64-release.apk`
  **2.533.976 B**, SHA-256 `DC9CDA28DDAA28F26808590DA08D8A28CF8546B54847382F50B29801515DDFB1`.
- `apksigner verify`: exit 0, v1 true, v2 true, 1 signer.
- Freeze t69: `app/port/tools/rea0/frozen/uhd-extreme-home-quality-DC9CDA28...apk` (mismo hash) y
  `SHA256SUMS.txt`.
- El pin de t60 sigue siendo **9674** (2.531.201 B), no este DC9C; DC9C es el candidato t69/t63
  para t70.

## Verificación local

- `:app:testBaseDebugUnitTest`: **127/0** (>=116).
- `:app:assembleBaseRelease`: BUILD SUCCESSFUL.
- `apksigner verify`: exit 0 (v1/v2).
- ECA34 intacto: 2.531.175 B `ECA34B2F…6895`.
- No se toca player/core/proveedor/APE/studio.scillarium.

## Estado

- BLOCKER-TOOL **resuelto** (verifier/contract local, comando y expectativas documentadas).
- BLOCKER-AUTH **no resuelto por app-engineer**: requiere firma escrita del Lead en la enmienda;
  no se puede autoautorizar. Sin ella, t60 no se instala ni se reclama PASS. t70 puede verificar
  el candidato DC9C y el tooling, pero la captura t60 de 9674 sigue bloqueada.
