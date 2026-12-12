# DS-06 — Home PASS en emulador 1280×900 (t84)

Fecha: 2026-12-12. Candidato: `27778DB9EE4D844D77B9FFCF0914B0F72543E652C67E04199BAB0A390418E6DF`
(2.536.801 B, firmado v1/v2). Dispositivo: `emulator-5568`, AVD ott33, API 33 x86_64,
**1280×900**.

## Resultado

`t84` = **PASS** de la política Home en emulador:

- `GEOMETRY_PASS`, `element_count=38`, `issues=[]`.
- Cold focus `uhd_home_live`; primer DOWN → `uhd_home_search`.
- Seis accesos y rail 1–7 alcanzables.
- **BACK una vez en Home → `uhd_home_live` a 1 s y 2 s.**
- Segundo BACK conserva la política; BACK desde Guide/Library restaura el nodo invocador.
- Sin proveedor/stream; `studio.scillarium` intacto.

Evidencia: `docs/devices/emulator-ott33/t84-final/` (VERDICT.md, summary-final.json,
EVIDENCE-SHA256.txt, XML/PNG/JSON). Copia compartida en
`...\deepseek\DS-06-20261212\t84-verification\`.

## Alcance y límites

- **No** es certificación de dispositivo: 0/3 sticks (Xiaomi/Fire TV/genérico).
- **No** cierra REA-0: 12/12 secciones nominales, pero estados/efectos/persistencia y
  reconciliación clave↔control siguen pendientes.
- **No** cubre 16:9/720p/1080p/1440p/2160p: la referencia es 1280×900; otra relación de aspecto
  requiere referencia nueva y no puede declararse PASS por extrapolación.
- El primer pase automático de t84 falló por timeout de `am start -W` y una expectativa errónea
  de BACK; el veredicto PASS se basa en la matriz limpia documentada por build-engineer.

## Siguiente

1. Capturas multirresolución con superficies equivalentes; 16:9 → BLOCKED_NEEDS_NEW_REFERENCE si
   no hay referencia propia.
2. REA-0: estados/efectos/persistencia y reconciliación.
3. Después, paridad funcional/4K/Crystal/APE y certificación de dispositivos.
