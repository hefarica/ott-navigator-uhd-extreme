# ADR-0001 — Sucesión de integración (PROPUESTA, no vigente)

Estado: **SUPERSEDIDO** por [docs/adr/ADR-0001-SUCCESSION.md](../../adr/ADR-0001-SUCCESSION.md). No modifica `AGENTS.md` por sí mismo; la ADR aceptada es la que rige.

## Contexto

`AGENTS.md` reserva la integración de `fix/playback` al coordinador. Cuando ese
coordinador no responde, trabajo verificado (tests verdes, build limpio, verificación
independiente) queda sin poder integrarse. Un proceso que se detiene por ausencia de una
persona es un single point of failure, no un control de calidad.

## Decisión propuesta

1. Si el coordinador no responde en **48 h**, el owner del producto asume la autoridad
   de integración.
2. La integración bajo sucesión exige, como mínimo:
   - verificación independiente del cambio (p. ej. t157);
   - tests verdes y build limpio reproducible;
   - registro de decisión con SHA del commit y del APK;
   - diff y archivos modificados;
   - evidencia de no regresión y limitaciones.
3. Los gates abiertos (**t8/t9/t10/t21/t38/t74/t80/t103**) **no bloquean la integración
   de fixes verificados**; bloquean únicamente el cierre del goal/certificación final.
4. El coordinador puede revertir cualquier integración hecha bajo sucesión con **un
   commit**, sin discusión.
5. Un FAIL/BLOCKED no entra en HEAD; se archiva como patch con condiciones, no se
   commitea “para no perderlo”.

## Consecuencias

- Convierte una dependencia personal en un procedimiento auditable.
- No relaja tests, no salta gates de dispositivo, no autoriza copiar código.
- Requiere que el owner firme esta ADR y que el coordinador la acepte o la revierta.

## Aplicación inmediata

- t153 ya está integrado en `1157012`.
- t156 queda **archivado, no merge**, hasta t158.
- t158 (túnel/overlay 4K) se ejecuta como diagnóstico, sin integración.
