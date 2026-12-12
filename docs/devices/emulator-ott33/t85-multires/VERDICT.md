# VERDICT t85 — Home multirresolución y límite 16:9

Fecha: 2026-12-12 (America/Bogota) · Dispositivo: `emulator-5568` (AVD ott33, API 33, x86_64) ·
APK: **2777** (2.536.801 B, SHA-256 `27778DB9EE4D844D77B9FFCF0914B0F72543E652C67E04199BAB0A390418E6DF`) ·
Contrato: `tools/HOME-LAYOUT-CONTRACT.json` (referencia 1280×900, aspect 1,422222).

## Resultado

| superficie | resolución @ densidad | viewport XML | PNG | aspect | Δ vs 1280×900 | tags | verificador | veredicto |
|---|---|---|---|---|---|---|---|---|
| equivalente ½ | 640×450 @80 | 640×450 | 640×450 | 1,422222 | 0 | 38/38 | GEOMETRY_PASS | **PASS_EQUIVALENT** |
| equivalente ¾ | 960×675 @120 | 960×675 | 960×675 | 1,422222 | 0 | 38/38 | GEOMETRY_PASS | **PASS_EQUIVALENT** |
| equivalente ×1,5 | 1920×1350 @240 | 1920×1350 | 1920×1350 | 1,422222 | 0 | 38/38 | GEOMETRY_PASS | **PASS_EQUIVALENT** |
| equivalente ×2 | 2560×1800 @320 | 2560×1800 | 2560×1800 | 1,422222 | 0 | 38/38 | GEOMETRY_PASS | **PASS_EQUIVALENT** |
| equivalente, densidad fija (sonda) | 1920×1350 @160 | 1920×1350 | 1920×1350 | 1,422222 | 0 | 38/38 | GEOMETRY_PASS | **PROBE_GEOMETRY_PASS** |
| 720p (16:9) | 1280×720 @160 | 1280×720 | 1280×720 | 1,777778 | 0,25 | 38/38 | BLOCKED | **BLOCKED_NEEDS_NEW_REFERENCE** |
| 1080p (16:9) | 1920×1080 @240 | 1920×1080 | 1920×1080 | 1,777778 | 0,25 | 38/38 | BLOCKED | **BLOCKED_NEEDS_NEW_REFERENCE** |
| 1440p (16:9) | 2560×1440 @320 | 2560×1440 | 2560×1440 | 1,777778 | 0,25 | 38/38 | BLOCKED | **BLOCKED_NEEDS_NEW_REFERENCE** |
| 2160p (16:9) | 3840×2160 @480 | 3840×2160 | 3840×2160 | 1,777778 | 0,25 | 38/38 | BLOCKED | **BLOCKED_NEEDS_NEW_REFERENCE** |
| control de restauración | 1280×900 @160 | 1280×900 | 1280×900 | 1,422222 | 0 | 38/38 | GEOMETRY_PASS | **PASS_REFERENCE_RESTORED** |

- **Superficies equivalentes (mismo aspect 64:45): PASS_EQUIVALENT.** `GEOMETRY_PASS`,
  `element_count=38`, `issues=[]` en 640×450, 960×675, 1920×1350 y 2560×1800 con densidad
  escalada (dp viewport constante 1280×900), y también en la sonda 1920×1350 con densidad fija
  160 (el layout escala proporcionalmente en píxeles; no depende del escalado de densidad).
- **16:9: BLOCKED_NEEDS_NEW_REFERENCE.** El contrato rechaza explícitamente otra relación de
  aspecto (`policy.different_aspect = BLOCKED_NEEDS_NEW_REFERENCE`; razón exacta del verificador:
  `different aspect ratio: new runtime reference needed`, exit 2). No se declara PASS en 720p,
  1080p, 1440p ni 2160p. Se capturaron XML/PNG/hashes y los **38/38 tags** siguen presentes en las
  cuatro superficies, con el foco en `uhd_home_live`, pero la geometría no es comparable contra la
  referencia 1280×900.
- **Límite 16:9 observado:** en las cuatro superficies 16:9 la app ocupa la superficie completa
  (`[0,0][W,H]`, sin letterboxing visible en el viewport XML). El límite es **contractual**: no hay
  referencia 16:9 propia, así que no se extrapola el PASS de 1280×900.

## Acción solicitada (coordinación)

Se necesita **una referencia 16:9 del original** (`studio.scillarium.ottnavigator`, Home) para
juzgar 720p/1080p/1440p/2160p: captura fresca XML+PNG+hashes a 1280×720 (y opcionalmente 1920×1080)
en una sesión del coordinador, ampliando el contrato con `source.viewport_px = [1280,720]` y sus
`bounds_px`. Con esa referencia, t85-bis puede comparar geometría 16:9; sin ella, el estado correcto
es BLOCKED_NEEDS_NEW_REFERENCE (no PASS).

## Integridad y estado del dispositivo

- APK en dispositivo al inicio y al final: `27778db9…18e6df` (idéntico al host; no se instaló nada en t85).
- `studio.scillarium.ottnavigator`: misma ruta antes/después; **nunca lanzado**.
- Sin proveedor/stream: 0 marcadores `UHDSWITCH result=requested`/`UHDSTATS` en `logcat.txt`.
- `wm size`/`wm density` restaurados: `Physical size: 1280x900`, `Physical density: 160`
  (control de restauración con GEOMETRY_PASS/38/[]).
- Todas las resoluciones solicitadas fueron soportadas por el AVD, incluida 3840×2160 @480
  (captura más lenta, sin error). No hubo resolución no soportada que documentar.

## Método

Para cada superficie: `wm size WxH` + `wm density D` (densidad escalada para mantener el viewport
en dp 1280×900 en las equivalentes; 1280×720 dp en las 16:9), force-stop + cold start, espera,
`uiautomator dump` + `screencap`, verificación con
`verify-home-layout.py --mode candidate --contract tools/HOME-LAYOUT-CONTRACT.json`. El verificador
deriva el viewport del XML y bloquea aspectos distintos con tolerancia relativa 0,005; las
equivalentes se comparan con tolerancias normalizadas 0,01.

## Evidencia y hashes

Directorio: `app/port/docs/devices/emulator-ott33/t85-multires/`
(`<superficie>/home.xml`, `home.png`, `verify.json`, `meta.json`, `wm-size.txt`, `wm-density.txt`;
`t85-matrix.json`, `summary.json`, `logcat.txt`, `EVIDENCE-SHA256.txt` con los 63 ficheros).

| fichero | sha256 |
|---|---|
| `eq-1920x1350/home.xml` | `9EEF206EFDDFBB765CB185644E918AB4B7B1C4347B678AC5065B4D39410F76F5` |
| `eq-1920x1350/home.png` | `95FAA11D6F9AA083116E46DEB5C22D44616AC6FF132C501B3BDC0F46729DBAED` |
| `hd-1280x720/home.xml` | `9E54A73D78E6207FB941F0740E31DDD8419A16C8EB4BF537655803F74298B645` |
| `hd-1280x720/home.png` | `B834953DEBE395B0394667B1ECB8B10115DB76D2B794CA27C510BDA8A3B91E4D` |
| `uhd-3840x2160/home.xml` | `287FECE4FB25AC8619BA9271423692025C4A24166E61AF3D377B0F25CEBEBC20` |
| `reference-restore-1280x900/home.xml` | `6F7785D61F98FCBFBC7E88D6C8E34FE670D13D71E5D710219E7353877AAA3558` |
| `t85-matrix.json` | `1ED7CEE5E544085396CB792650960A3E8475035AE9DC7E7D64A36C062A2386EC` |
| `summary.json` | `1AD98A68BAA8D88B587B6F8CFC8B4E5E53A82971028EB4FC5EC3489FC5848298` |

## Límites

- Solo `emulator-5568` (API 33 x86_64); no es evidencia de Mi TV, Fire TV ni genérico.
- No se comparó apariencia PNG (solo dimensiones/hash); la geometría es XML/semántica.
- 2160p se capturó en el AVD pero no acredita capacidad de decodificación/GPU de un dispositivo real.
- REA-0 sigue OPEN; este documento no cambia el gate ni certifica dispositivo.
- Sin commits (según `AGENTS.md`); evidencia copiada a la bandeja compartida del coordinador.
