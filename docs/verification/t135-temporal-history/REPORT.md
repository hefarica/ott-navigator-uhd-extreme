# REPORT t135 — Verificación del prototipo temporal clean-room (t134): **PASS de evidencia**

Fecha: 2026-12-12 (America/Bogota) · sin UI/ADB/proveedor · solo benchmark numpy local.

## Resultado: **PASS de la verificación; el prototipo sigue FAIL/BLOCKED**

El benchmark de t134 es reproducible byte a byte, el digest coincide, las métricas sostienen el
veredicto negativo y no hay integración. **No se convierte el FAIL en PASS**: el prototipo no
mejora al baseline espacial justo y su coste 4K es inviable.

| criterio | resultado | evidencia |
|---|---|---|
| Benchmark reproducible y limpio de S-Lab | **PASS** | 2 runs byte-idénticos y al JSON entregado (`783d6cc0…`); digest `fecfe6c6…cf9fa`; imports solo stdlib+numpy; sin `.pth/.pt/checkpoint`; MIT; sin red |
| Métricas y límites verificados; sin claim no medido | **PASS** | full 30,6348 vs baseline justo 32,1098 dB (Δ **−1,4751**), varianza temporal **−44,7 %** (peor), post-cut **−1,3957**, coste **4.205,261 ms/frame** 4K; MD declara FAIL/BLOCKED, synthetic-only y lower bound |
| Sin integración APK/Crystal/Canary/player/APE/studio | **PASS** | `git diff --name-only` vacío; solo untracked `tools/ape/*` y evidencia; sin app/Crystal/Canary/player/APE producción/studio; sin commits |
| PASS/FAIL con evidencia | **PASS** | informe, JSON, logs, clean-room, límites y hay una discrepancia de tamaño del MD documentada |

## Reproducción

- `python crystal_temporal_history_prototype.py --out run1.json` → exit 0.
- Segunda ejecución → exit 0; `run1.json`, `run2.json` y el JSON entregado son **byte-idénticos**
  (26.470 B, sha256 `783D6CC0…DDEB`).
- Digest determinista `fecfe6c669620c0033888a8f1552f0bec8d1affcc46fa8224d42bce1776cf9fa`.
- Tiempos: default benchmark ≈16 s por run en este host (no se usa para la decisión).

## Métricas (reproducidas)

- Raw baseline: **27,9539 dB**.
- Baseline espacial justo (3×3): **32,1098 dB**, varianza temporal del error 5,89e-4.
- Full history (motion+confidence+reset): **30,6348 dB**, varianza 8,53e-4, reset en frame 32.
- Δ vs baseline justo: **−1,4751 dB**; reducción de varianza **−44,7358 %** (empeora); post-cut
  **−1,3957 dB**; mejor ablación (motion sin confidence) 32,0166 dB → **−0,0932 dB**.
- Coste 4K lower bound: **4.205,261 ms/frame**; verdict `synthetic_quality=FAIL`,
  `on_device_realtime_2160p=BLOCKED`, `overall=FAIL/BLOCKED`.

## Clean-room

`clean-room.json`: imports `__future__, argparse, dataclasses, hashlib, json, math, numpy,
platform, sys, time`; **solo numpy + stdlib**; ningún `.pth/.pt/.ckpt/.onnx/.safetensors` en
`tools/ape`; ninguna importación de red/torch/tensorflow; flags del JSON
`s_lab_code_or_weights_used=false`, `s_lab_repository_executed=false`; SPDX MIT. No se ejecutó el
repo S-Lab ni se descargó nada.

## Integración

- `git diff --name-only`: **vacío** (0 archivos tracked modificados).
- `git status -uall`: solo `tools/ape/*` y la evidencia t135 sin trackear; sin cambios en
  `app/`, Crystal, Canary, player, APE de producción ni studio. Sin commits.

## Límites y discrepancia de procedencia

- El MD declara: synthetic-only (traslación global entera, ruido gaussiano, un corte duro), coste
  4K lower bound, no integración, no S-Lab code/weights. No hay claim de mejora real ni on-device.
- **Discrepancia menor**: t134 reporta `CRYSTAL_TEMPORAL_HISTORY.md` = 11.553 B; el archivo actual
  es **11.580 B** (sha256 `68AC7D79…D6413`). El resumen de t134 no citó el hash del MD; el contenido
  conserva el veredicto FAIL/BLOCKED y los límites. Se documenta como posible edición posterior al
  resumen, no como cambio de veredicto. Prototipo (32.806 B, `EBFB177B…`) y métricas
  (26.470 B, `783D6CC0…`) sí coinciden con sus bytes citados.

## Evidencia

`app/port/docs/verification/t135-temporal-history/`:
`run1.json`, `run2.json`, `run1.log`, `run2.log`, `compare.json`, `clean-room.json`,
`limits-claims.txt`, `no-integration.txt`, `md-size-discrepancy.txt`, `REPORT.md`,
`summary-final.json`, `EVIDENCE-SHA256.txt`.

## Límites

- Sin ejecución en dispositivo, APK, Crystal/Canary/player/APE/studio.
- El benchmark es sintético; no mide video real ni calidad perceptual.
- No se integra nada; el veredicto del prototipo es **FAIL/BLOCKED**.
