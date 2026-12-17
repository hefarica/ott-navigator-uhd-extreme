# ADR-0001 · Sucesión de coordinación e integración

**Estado:** ACEPTADO
**Fecha:** 2026-12-13
**Reemplaza a:** ADR-0001-SUCCESSION-PROPOSAL.md

## Contexto

`AGENTS.md` reserva commits e integración de `fix/playback` al coordinador
(ChatGPT/root). En sesiones sin coordinador, trabajo verificado —tests verdes,
build limpio, verificación independiente— queda sin integrar indefinidamente.
Una regla que se detiene por ausencia de una persona no es control de calidad:
es un single point of failure.

Ya se usó de facto para `42ef5f4` sin autorización formal.

## Decisión

### D1 · Autoridad de sucesión

Si el coordinador no responde en 48 h, el owner del producto asume autoridad
de integración.

### D2 · Requisitos mínimos de integración bajo sucesión

Todas obligatorias, sin excepción:

1. Verificación independiente registrada (no el mismo agente que implementa).
2. Suite verde en el commit candidato.
3. Build limpio reproducible con exit 0 en worktree limpio.
4. Registro de decisión firmado con SHA del parche y del árbol base.
5. `UhdReceipt` cuando la tarea toque vídeo, geometría o color.

### D3 · Gates abiertos

Los gates t8/t9/t10/t21/t38/t74/t80/t103 y REA-0 **no bloquean** la integración
de fixes verificados. Bloquean únicamente el cierre del goal.

### D4 · Reversión

El coordinador puede revertir cualquier integración hecha bajo sucesión con un
solo commit y sin justificación previa.

### D5 · Autorización anticipada

Quedan pre-autorizadas, al pasar sus criterios: `t161`, `t162`, `t166` y, desde
2026-12-13, `t163`–`t199`.
Son aditivas y no tocan `fix/playback` salvo en sus rutas de playback/UHD declaradas.

La preautorización exige, por bloque:
- tests verdes y build reproducible;
- recibo `UhdReceipt` cuando toque vídeo/geometría/color;
- commit separado por frente (HDR, recibo, fallback, túnel, export, cadena);
- ningún FAIL/BLOCKED se commitea como si fuera PASS.

## Consecuencias

- El proyecto deja de detenerse por ausencia de una persona.
- Aumenta la superficie de reversión; se compensa con D2.4 (SHA obligatorio).
- La autorización de D5 caduca si el coordinador objeta antes del merge.

## Reversión de este ADR

Un commit que lo pase a SUPERSEDED. Las integraciones ya hechas no se ven
afectadas.
