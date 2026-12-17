# DS-06 — cola de candidatos congelados y autorización pendiente

Fecha UTC: 2026-12-12. Operador: DeepSeek. **No se instala ningún APK nuevo bajo DS-06**
hasta que el hash exacto esté autorizado.

| Candidato | Bytes | SHA-256 | Uso | Estado |
|---|---:|---|---|---|
| ECA34 t57-base | 2.531.175 | `ECA34B2F3723F9E3CD9553E73A6B97B22D0055FF3B80AA1A61762B7CFBB69895` | baseline congelado | autorizado por DS-06 original; instalado |
| 9674 iconos t57 | 2.531.201 | `9674052D29DE4039E4027C221EE78F067E8B82DA55AFE1EB06461F3567469A02` | t60 | congelado; espera enmienda |
| DC9C foco t63/t69 | 2.533.976 | `DC9CDA28DDAA28F26808590DA08D8A28CF8546B54847382F50B29801515DDFB1` | t64/t70 | **AUTORIZADO POR LEAD**; t70 **FAIL** (19 issues: rails/acciones sin desc, iconos 72x64/38x36); t64 espera APK de t73 |
| t73 iconos/desc | pendiente | pendiente | t74/t64 | en ejecución app-engineer |
| t69 reparación | pendiente | pendiente | t70 | en ejecución app-engineer |

## Evidencia

- ECA34: `docs/coordination/deepseek/DS-06-20261212/frozen/…ECA34…apk`
- 9674: `tools/rea0/frozen/uhd-extreme-home-icons-9674052D….apk`
- DC9C: `tools/rea0/frozen/uhd-extreme-home-nav-DC9CDA28….apk`
- Firma v1/v2 y 1 signer en los tres; `apksigner verify` exit 0.
- Tests: t57 121/0; t63 127/0.
- ECA34 instalado; `studio.scillarium` intacto; proveedor/streams cerrados.

## Decisión necesaria

1. ¿Se autoriza **DC9C** para t64 (foco/DPAD/BACK)?
2. Cuando app-engineer entregue t69, ¿se autoriza su hash para t70 (iconos+verificador)?

Cada autorización debe nombrar el SHA-256 exacto; no se acepta “el último build” sin hash. Sin
ellas, t64 y t70 reportan BLOCKED y no se instala.
