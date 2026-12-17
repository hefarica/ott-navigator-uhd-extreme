# UNRESOLVED — valores estimados y `@Ignore` (2026-12-11)

El contrato numérico `app/mechanics.json` tiene **184 valores**. La matriz de tests
marca **26 valores como no confirmados** (fuente vacía) y `MechanicsGoldenTest` los
ignora con `@Ignore("design choice: no counterpart in the original APK")`. No son
fallos de build: son decisiones de diseño/estimaciones que no se pueden confirmar
contra el APK original porque ese artefacto no está disponible en el repo.

**Estado: ESTIMADO.** No se usan como PASS de compatibilidad ni como techo por nombre
de modelo; cualquier ajuste en dispositivo debe salir de la sonda.

## Valores ESTIMADOS (26, fuente vacía en `mechanics.json`)

| grupo | valores |
|---|---|
| `ladder` | `multi_rung_1..5`, `chain_1080`, `chain_1440`, `chain_2160`, `chain_6k`, `bitrate_600p`, `bitrate_800p`, `bitrate_1100p`, `bitrate_1500p`, `bitrate_1800p`, `bitrate_2200p`, `bitrate_max` |
| `devices` | `device_profile_0..4` |
| `guide` | `guide_hours`, `guide_transparency` |
| `library` | `channels_rendered`, `epg_span` |
| `settings` | `secret_mask_length` |

- Los 26 están excluidos de la aserción golden (26 `skipped`) y se cuentan como
  `unconfirmed` en `docs/PORT_MAP.md`.
- Para confirmarlos contra el original hace falta el **APK original** de OTT Navigator
  (o una captura de su comportamiento); no se inventan valores.
- Mientras sigan ESTIMADOS, no se declaran como soporte real ni se usan para bloquear
  ajustes que la sonda declare soportados.

## Otras incógnitas abiertas

- `docs/HDR_LCEVC_FEASIBILITY.md`: HDR10/HLG/DV passthrough solo si la sonda lo declara;
  LCEVC/hardware y rendimiento de shaders quedan INDETERMINADOS sin dispositivo.
- `docs/NATIVE_ENGINE.md`: libmpv no linkea en este host; VVC SOFTWARE/Lua real BLOCKED.
- `docs/CONVIVA.md`: SDK real BLOCKED (AAR + clave).
- `docs/PHP.md`: equivalencia real con el panel BLOCKED (sin fixtures reales).
