# DS-03 — Comparador UI offline (recibo)

Herramienta: `app/port/tools/rea0/ui_layout_compare.py` (Python 3, sin ADB/red).
Entradas: UI dumps `uiautomator` del original y de la réplica + `HOME-LAYOUT-CONTRACT.json`.
Salida: JSON con centros normalizados, deltas y estado PASS/FAIL por elemento.

## Comando ejecutado

```powershell
python app\port\tools\rea0\ui_layout_compare.py `
  --original  app\port\docs\devices\evidence\original-home-20261211.xml `
  --replica   app\port\docs\devices\evidence\replica-home-final-20261211.xml `
  --contract  app\port\docs\HOME-LAYOUT-CONTRACT.json `
  --out       app\port\docs\devices\evidence\ui-layout-compare-20261211.json
```

## Resultado (1280×900, tolerancia 1.0 pp)

| Elemento | ΔX pp | ΔY pp | Estado |
|---|---:|---:|---|
| Emisión en directo | +0.352 | +0.722 | PASS |
| Guía de TV | +0.312 | +0.778 | PASS |
| Biblioteca multimedia | +0.352 | +0.722 | PASS |
| Buscar | 0.000 | **−1.111** | **FAIL** |
| Emisoras de radio | +0.039 | −0.222 | PASS |
| Ajustes | +0.039 | **−1.111** | **FAIL** |
| Reloj (borde derecho) | — | — | PASS |

Salida global: **FAIL** (2 elementos fuera de tolerancia por 0.111 pp). Recibo:
`docs/devices/evidence/ui-layout-compare-20261211.json`.

## Lectura correcta

- El dump réplica usado es **anterior** al `HomeLayout` normalizado; el nuevo código coloca
  los secundarios en `85.5 %`, que debería corregir el −1.111 pp. **No se ha capturado un dump
  posterior**, así que no se declara corregido.
- El comparador exige etiqueta exacta normalizada; si un texto multilínea no coincide, devuelve
  UNKNOWN, no PASS.
- No sustituye la captura visual ni la prueba de foco; mide solo geometría de etiquetas.

## Reproducción del fallo/pass

El script devuelve exit 0 solo si todos los elementos medidos pasan; exit 1 si hay FAIL. Es
adecuado para CI de laboratorio una vez existan dumps de las cuatro resoluciones.
