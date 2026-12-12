# VERDICT t89 — Home 16:9 responsive (APK 7CB5)

Fecha: 2026-12-12 (America/Bogota) · Dispositivo: `emulator-5568` (AVD ott33, API 33, x86_64) ·
APK verificado: **7CB5** (2.536.981 B, SHA-256 `7CB565C0EB728FD81B27A0AA18E6CF8AC7140C7EB29260C77393EEB1DB8D29AB`) ·
Contrato: `tools/HOME-LAYOUT-CONTRACT-16x9.json` (SHA-256 `491F8688…AE54`, referencia t86 1280×720).

## Resultado: **PASS** de la aceptación t89

El APK responsive 7CB5 reproduce la geometría 16:9 medida en las **cuatro** superficies y mantiene el
control 1280×900. Verificado contra el contrato medido, con XML/PNG frescos, hash/firma y
autorización DS-06.

| superficie | wm size / density | viewport XML | PNG | tags | verificador | issues | veredicto |
|---|---|---|---|---|---|---|---|
| 720p | Override 1280×720 / density 160 | 1280×720 | 1280×720 | 38/38 | GEOMETRY_PASS | 0 | **PASS_16X9** |
| 1080p | Override 1920×1080 / density 240 | 1920×1080 | 1920×1080 | 38/38 | GEOMETRY_PASS | 0 | **PASS_16X9** |
| 1440p | Override 2560×1440 / density 320 | 2560×1440 | 2560×1440 | 38/38 | GEOMETRY_PASS | 0 | **PASS_16X9** |
| 2160p | Override 3840×2160 / density 480 | 3840×2160 | 3840×2160 | 38/38 | GEOMETRY_PASS | 0 | **PASS_16X9** |
| control | Physical 1280×900 / density 160 | 1280×900 | 1280×900 | 38/38 | GEOMETRY_PASS | 0 | **PASS_CONTROL** |

- `element_count=38` e `issues=[]` en las cinco superficies; 38/38 `candidate_test_tag` presentes.
- El control 1280×900 sigue idéntico a t84 (contrato original, `GEOMETRY_PASS/38/[]`).
- 7CB5 respecto a 2777: el fallo t87 de 79–86 issues queda cerrado en las cuatro resoluciones 16:9.

## Hash, firma y autorización

- SHA-256 del APK: `7CB565C0…D29AB` = entrega t88; `apksigner verify --print-certs -v` exit 0:
  `Verifies`, v1/v2 true, 1 firmante, cert `e1885ea2…c9d4029` (continuidad con el release).
- DS-06 authorization: `docs/coordination/deepseek/DS-06-20261212/DS-06-LEAD-AUTHORIZATION-7CB5.md`,
  SHA-256 `B3E16E15…9F1D`; nombra el hash 7CB5 y `emulator-5568`.
- `adb install -r -g` exit 0; sha256 en dispositivo = host
  (`7cb565c0…d29ab`); sin instalar nada más.

## Integridad / límites de dispositivo

- `studio.scillarium.ottnavigator`: misma ruta antes/después; **nunca lanzado**.
- Sin proveedor/stream: 0 marcadores `UHDSWITCH result=requested`/`UHDSTATS` en `logcat.txt`.
- `wm size`/`wm density` restaurados: Physical 1280×900 / density 160 (verificado al final).
- APK en dispositivo al final = 7CB5; las cuatro resoluciones 16:9 fueron soportadas por el AVD,
  incluida 3840×2160@480.

## Observación extra (no forma parte de la aceptación t89)

Se añadieron comprobaciones de foco/DPAD/BACK porque la autorización DS-06 pide conservarlas:

- **Desde live** (estado del PASS t84): BACK → `uhd_home_live` a 1 s (A/back1), segundo BACK → live
  (A/back2). Correcto y sin regresión.
- **Desde search** (DOWN desde cold, luego BACK): a 1 s sigue `uhd_home_search`; a 2 s aparecen
  `uhd_home_live`+`uhd_home_search`; a 5 s vuelve a `uhd_home_search` (B/*). Es un borde de foco
  ya presente en el código de BACK/HomeFocusPolicy, que t88 **no** modificó (diff de t88:
  solo `railTopInset`/`railGap` en `OriginalHome.kt` y geometría en `HomeLayout.kt`; la rama
  1280×900 queda intacta). No es una regresión de t88 y no está en la aceptación de t89.
- **Recomendación**: abrir tarea aparte para el BACK-from-search
  (`requestHomeFocus(INITIAL)` no estabiliza el foco cuando el nodo enfocado es `search`); no se
  declara PASS de ese borde ni se usa para t89.

## Evidencia y hashes

Directorio: `app/port/docs/devices/emulator-ott33/t89-16x9/`
(`<superficie>/home.xml`, `home.png`, `verify.json`, `meta.json`, `wm-size.txt`, `wm-density.txt`;
`control-1280x900/`, `extra-focus/`, `matrix.json`, `summary.json` crudo del harness,
`summary-final.json`, `apksigner.txt`, `authorization.txt`, `install.txt`, `logcat.txt`,
`t89-sequence.log`, `EVIDENCE-SHA256.txt`).

| fichero | sha256 |
|---|---|
| `tools/HOME-LAYOUT-CONTRACT-16x9.json` | `491F8688F971E226FA1E8C1B64262E8CFC5F16BC63F3852D656747220122AE54` |
| `apksigner.txt` | ver `EVIDENCE-SHA256.txt` |
| `h720-1280x720/home.xml` | ver `EVIDENCE-SHA256.txt` |
| `h720-1280x720/home.png` | ver `EVIDENCE-SHA256.txt` |
| `h1080-1920x1080/home.xml` | ver `EVIDENCE-SHA256.txt` |
| `h1440-2560x1440/home.xml` | ver `EVIDENCE-SHA256.txt` |
| `h2160-3840x2160/home.xml` | ver `EVIDENCE-SHA256.txt` |
| `control-1280x900/verify.json` | ver `EVIDENCE-SHA256.txt` |
| `matrix.json` | ver `EVIDENCE-SHA256.txt` |

## Límites

- Solo `emulator-5568` (API 33 x86_64); no es evidencia de Mi TV, Fire TV ni genérico.
- Geometría XML/semántica; no se compara apariencia PNG.
- 2160p capturado en AVD; no acredita GPU/códec real.
- REA-0 sigue OPEN; este PASS cubre la geometría Home 16:9 de 7CB5, no certificación de dispositivo.
- Sin commits (según `AGENTS.md`); contrato/evidencia quedan en el árbol para revisión.
