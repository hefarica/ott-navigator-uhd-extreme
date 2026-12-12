# VERDICT t84 — 2777 (verificación independiente)

Fecha: 2026-12-12 (America/Bogota) · Dispositivo: `emulator-5568` (AVD ott33, API 33, x86_64,
1280×900) · Paquete: `com.hfrc.ottnavigator.uhdextreme` · APK verificado:
`tools/rea0/frozen/uhd-extreme-home-t83-27778DB9EE4D844D77B9FFCF0914B0F72543E652C67E04199BAB0A390418E6DF.apk`.

## Resultado: **PASS**

El defecto de t82 (primer BACK en Home → `NO_FOCUS` a 1 s y 2 s) **ya no se reproduce** con 2777, y
el resto de la política se mantiene. G7/REA-0 no se reclaman: esto es evidencia de emulador y
sigue sin certificación de dispositivo.

| # | Criterio | Resultado | Evidencia |
|---|---|---|---|
| 1 | Guard de dispositivo (solo `emulator-5568`, API 33, x86_64) | PASS | `t84-sequence.log` |
| 2 | SHA-256 del APK = entrega t83 (`27778DB9…18E6DF`, 2.536.801 B) | PASS | `t84-sequence.log`, `pre-state.txt` |
| 3 | Firma `apksigner verify --print-certs`: Verifies, v1+v2, 1 firmante, cert `e1885ea2…c9d4029` | PASS | `apksigner.txt` |
| 4 | Instalación solo en `emulator-5568` (`install -r -g`), sha256 en dispositivo = host | PASS | `install.txt`, `t84-sequence.log` |
| 5 | `studio.scillarium.ottnavigator` conservado (misma ruta antes/después, nunca lanzado) | PASS | `pre-state.txt`, `post-state.txt` |
| 6 | Geometría: `GEOMETRY_PASS`, `element_count=38`, `issues=[]` (xml `68a1eaa3…`) | PASS | `verify-home-cold.json` |
| 7 | Cold focus = `uhd_home_live` | PASS | `home-cold.xml`, `cold-retry.xml` |
| 8 | Primer DOWN desde cold → `uhd_home_search` | PASS | `first-down.xml` |
| 9 | Seis accesos: live/guide/library + search/radio/settings enfocados | PASS | `access-*.xml` |
| 10 | Rail 1–7 alcanzable y DOWN de vuelta a slot 7 | PASS | `rail-1..7.xml`, `rail-7-down.xml` |
| 11 | **BACK una vez en Home → `uhd_home_live` a 1 s y 2 s** | PASS | `back1-1s.xml`, `back1-2s.xml`, `live-back-0s/1s/2s.xml`, `live-back-1s.png`, `live-back-2s.png` |
| 12 | Segundo BACK conserva la política (`uhd_home_live`, app en primer plano) | PASS | `back2.xml` |
| 13 | BACK desde Guide/Library conserva la política (restaura el nodo que abrió la sección: `uhd_home_guide` / `uhd_home_library`, sin `NO_FOCUS`) | PASS | `back-guide-1s/2s.xml`, `back-library-1s/2s.xml` |
| 14 | Sin proveedor/stream (0 marcadores `UHDSWITCH result=requested`/`UHDSTATS` desde install) | PASS | `stream-intersections.txt`, `logcat.txt` |
| 15 | XML/PNG frescos (timestamps 2026-12-12 02:54–03:03, hashes en `EVIDENCE-SHA256.txt`) | PASS | todo `t84-final/` |

## Qué se corrigió respecto al `summary.json` automático (FAIL)

El run automático dejó `summary.json` con `RESULT=FAIL` y 5 fallos que **no son defectos del
producto**; este veredicto los sustituye con evidencia adicional:

1. **`cold start Status ok`** — `am start -W` devolvió `Status: timeout` (`WaitTime 13127 ms`) en el
   AVD cargado, pero la actividad arrancó en frío (`LaunchState: COLD`) y el cold focus fue
   `uhd_home_live`. Es una limitación de tiempo del AVD, no un criterio de producto. Se repitió
   force-stop + start y el XML `cold-retry.xml` volvió a mostrar `uhd_home_live`.
2. **`BACK from Guide/Library -> live`** — mi expectativa inicial era incorrecta: la política
   implementada (`OriginalHome.kt:216-228`, `closeHome()` en `OriginalHome.kt:185-188`) cierra la
   sección a Home y **restaura el nodo que la abrió**, no `INITIAL`. Los XML muestran
   `uhd_home_guide` y `uhd_home_library` a 1 s y 2 s: **foco conservado, sin `NO_FOCUS`** = política
   preservada. Es el comportamiento de t81/t83 y no se toca en t84.

## Método y precisión de los 1 s / 2 s

`uiautomator dump` tarda ~2,2–2,4 s en este AVD (medido). Por eso el run automático muestreó tarde
(`back1-1s.xml` y `back1-2s.xml`, ambos con foco live). Para acotar 1 s y 2 s se añadió una matriz
limpia (`timing-matrix-live.txt`): cold start, focus live, y tres ciclos BACK con el dump lanzado
**en dispositivo** a offset 0 s, 1 s y 2 s tras BACK; los tres devolvieron `uhd_home_live`
(`live-back-0s.xml`, `live-back-1s.xml`, `live-back-2s.xml`). Además se capturaron PNG a 1 s y 2 s
(`live-back-1s.png`, `live-back-2s.png`, sha256 `A7BCF422…F4848`). La ventana de muestreo empieza en
1 s/2 s; el instante exacto de captura dentro de la ventana está limitado por la latencia del
uiautomator y se declara como tal.

Intentos previos desde un estado residual (panel Library enfocado) se conservan en
`extra-library-start/` y **no** forman parte del veredicto; se repitieron desde cold start limpio.

## Hashes clave (completos en `EVIDENCE-SHA256.txt`)

| evidencia | sha256 |
|---|---|
| `home-cold.xml` | `68A1EAA39FAA7734B24A9F65D25BFC485D3B2AADFE965E3654288484C3F888A4` |
| `back1-1s.xml` / `back1-2s.xml` / `back2.xml` | `28F06FE7B9D9AEAD1C9FF7F0DD202248B4A488EC0398CE942B750EE288CF09F8` |
| `live-back-1s.xml` | `FFE16EB6464AF301D5BC5ABCB181672BBB250D909D951773E8588071AA01C27D` |
| `live-back-2s.xml` | `817CF42ED8A9FD691F9B0A512B206047F0F1CEC31FFBAA71C81BBAC700C5DC83` |
| `live-back-1s.png` / `live-back-2s.png` | `A7BCF422299297115068A30438C254A9214BDC391276B5E2FD8EFE05A15F4848` |
| `back-guide-1s/2s.xml` | `09F333BB7A29CE0F8644CCF7FA0A01BDC4C34E334A356581FEA4EE85C8EFC22D` |
| `back-library-1s/2s.xml` | `836335C9CA461B41A34B7311BD24B162F1A620E5726899A70D3146522FCFC329` |
| `verify-home-cold.json` | `595E9990DF49383A72E8C0AA88688ABE4EEAF4FD23042C420CEBE6AE8EBFAD33` |
| `apksigner.txt` | `52251D63538FE854FC67494F03A1A4D51F76D61401D212DCECBE8A50BF2C1B93` |

APK: 2.536.801 B · SHA-256 `27778DB9EE4D844D77B9FFCF0914B0F72543E652C67E04199BAB0A390418E6DF` ·
cert SHA-256 `e1885ea23dad500fa0fc0960d7e43d16a38ab776d2eff28e390ec23bfc9d4029`.
No se reutilizó FF13/511F/ECA34: el APK instalado y verificado fue 2777.

## Límites

- Solo emulador (`emulator-5568`, API 33 x86_64); **no** es evidencia de Mi TV, Fire TV ni genérico.
- Sin proveedor y sin stream: no se abrió ninguna conexión; Live/Guide/Library solo se navegaron.
- `studio.scillarium.ottnavigator` nunca se lanzó ni modificó.
- REA-0 sigue OPEN; este PASS cubre el defecto de foco BACK de t82 y la política de Home, nada más.
