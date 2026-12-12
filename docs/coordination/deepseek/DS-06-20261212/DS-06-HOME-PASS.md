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

## Multirresolución (t85)

- **PASS_EQUIVALENT** en 640×450@80, 960×675@120, 1920×1350@240 y 2560×1800@320:
  `GEOMETRY_PASS`, 38/38 tags, `issues=[]`. Sonda 1920×1350@160 también PASS.
- **16:9** (1280×720, 1920×1080, 2560×1440, 3840×2160): **BLOCKED_NEEDS_NEW_REFERENCE**;
  el contrato rechaza otra relación de aspecto. La app ocupa toda la superficie y los 38 tags
  están presentes, pero no se extrapola el PASS.
- Falta capturar el Home del original 1.6.1 a 1280×720 (XML/PNG/hashes) para ampliar el contrato
  16:9; después se podrá ejecutar la verificación 16:9 sin cambiar la presentación.
- **t86 completada**: Home original capturado a **1280×720@160** (XML `48F14791…B0754`,
  PNG `E51182E1…33F06`), display restaurado a 1280×900@160, `studio.scillarium` intacto.
  Referencia en `docs/devices/emulator-ott33/t86-home-16x9/`.
- **t87 = FAIL_16X9**: contrato `tools/HOME-LAYOUT-CONTRACT-16x9.json`
  (`491F8688…AE54`, reference-mode PASS/38/[]) válido; el candidato 2777 falla en
  720p/1080p/1440p/2160p con 79–86 issues porque escala el layout 1280×900 en vez de usar la
  geometría 16:9 del original (rail pitch 50/iconos 36, main/secondary/clock/date medidos).
  No se declara PASS 16:9.
- **Reparación necesaria**: layout responsive 16:9 con la geometría medida de t86 sin romper
  el PASS 1280×900; después re-ejecutar t87 (o su reemplazo) en las cuatro superficies.
- **t87** no se reutiliza como PASS; el control 1280×900 permanece PASS.
- Evidencia: `docs/devices/emulator-ott33/t85-multires/` (64 archivos, matriz y hashes).

## Siguiente

1. Capturas multirresolución con superficies equivalentes; 16:9 → BLOCKED_NEEDS_NEW_REFERENCE si
   no hay referencia propia.
2. REA-0: estados/efectos/persistencia y reconciliación.
3. Después, paridad funcional/4K/Crystal/APE y certificación de dispositivos.
