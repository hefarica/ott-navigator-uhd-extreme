# UI ACCEPTANCE — protocolo y estado

## Protocolo

1. Captura de referencia y UI dump del original 1.7.6.1 en la misma resolución.
2. Captura y UI dump de UHD Extreme, con las mismas barras del sistema ocultas.
3. Normalizar cada rect a porcentaje del área útil:
   `x% = (x - left) / width * 100`, `y% = (y - top) / height * 100`.
4. Comparar centros de tiles, rail, reloj y fila inferior. Tolerancia inicial: **1 punto
   porcentual**; desviaciones mayores se justifican y corrigen.
5. Verificar orden, jerarquía, textos, iconos, ausencia de solapamientos y estados de foco.
6. Recorrer con DPAD: Home→cada panel→BACK→Home; comprobar foco inicial/restaurado.
7. Repetir a 1280×720, 1920×1080, 2560×1440 y 3840×2160; sin deformar iconos/textos.
8. Adjuntar captura, XML, tabla de coordenadas, comando y fecha.

## Implementación normalizada

- `HomeLayout` calcula rail, reloj, tiles y accesos secundarios como fracción del área útil;
  `OriginalHome` consume esas fracciones (no dp fijos) y escala iconos/tipografía con la altura.
- Tests JVM `HomeLayoutTest`: **5/5**, cubriendo 1280×720, 1920×1080, 2560×1440, 3840×2160 y
  1280×900 (porcentajes, no solapamiento y escalado).
- Suite total del módulo `:app`: **112 tests, 0 fallos** (23 suites) tras el cambio.
- Build offline `assembleBaseDebug`/`assembleBaseRelease` **exit 0** (4m44s); no se instaló ni se capturó por el handoff.\n- **No hay captura/XML nuevo** de estas resoluciones porque el handoff REA0 prohíbe más ADB.
  La certificación visual multi-resolución sigue **PENDIENTE**.

## Estado actual (1280×900)

| Comprobación | Resultado |
|---|---|
| Rail ancho | 56/1280 = 4.375 %; objetivo 3.8 %; Δ0.575 ≤ 1 → PASA con nota |
| Reloj borde derecho | 1236/1280 = 96.56 %; objetivo 96.6 % → PASA |
| Centros principales | 42.85 / 52.19 / 61.6 %; objetivos 42.5 / 51.9 / 61.3 %; Δ≤0.35 → PASA |
| Centros secundarios | 45.0 / 51.9 / 58.8 % → PASA |
| Vertical grupo principal | centro ~48.6 %; objetivo ~47.5 %; Δ~1.1 → **REVISAR** |
| Fondo | jardín del APK; la captura del usuario muestra dunas → **PENDIENTE de decisión** |
| Foco/BACK | implementado; recorrido formal TV pendiente |
| 720p/1440p/2160p | no medido → **PENDIENTE** |

## Criterio de certificación

No se declara PASS visual completo hasta que las cuatro resoluciones y los recorridos de
foco/BACK estén medidos, con delta ≤1 punto o justificación aprobada. La captura aislada no
basta.
## Comparador offline (2026-12-11)

+
- `tools/rea0/ui_layout_compare.py` compara XML original/replica contra el contrato.
- Resultado con el dump réplica pre-normalización: Live/Guía/Biblioteca/Radio/Reloj PASS; **Buscar y Ajustes FAIL por −1.111 pp** (tolerancia 1.0).
- El código `HomeLayout` fija secundarios en 85.5 %, pero no hay dump posterior; **no se declara corregido**.
- Recibo: `docs/devices/evidence/ui-layout-compare-20261211.json`.

