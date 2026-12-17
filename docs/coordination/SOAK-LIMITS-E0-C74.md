# Límites de la evidencia concurrente e0c8a75 → c74a93d

Fecha de revisión: 2026-12-11. Alcance: lectura de documentos, CSV y XML publicados en GitHub. Esta revisión no ejecuta reproducción ni acredita una sesión nueva. REA-0 continúa OPEN, 0/3 dispositivos certificados y térmica UNKNOWN.

## Qué cambió

La [comparación de commits](https://github.com/hefarica/ott-navigator-uhd-extreme/compare/e0c8a75f712956eb17d9855baeb25aede31d82f3...c74a93d3e3dd2b4212530f517d196a9cc44ed7ba) contiene tres commits y cinco archivos de documentación/evidencia. README y QA_REPORT reclasifican los dropped de la sesión larga; PLAYBACK_TEST describe una repetición y dos intentos de AVD aislado. No cambian código ni STATE en este intervalo.

## Mediciones y límites

| Evidencia | Dato observable | Límite de la conclusión |
|---|---|---|
| [CSV de la sesión larga, corte e0](https://github.com/hefarica/ott-navigator-uhd-extreme/blob/e0c8a75f712956eb17d9855baeb25aede31d82f3/docs/devices/evidence/emulator-2h-soak-20261211.csv) | 11 muestras, 08:59:48–10:53:19; intervalo observado 113,509 min, hueco máximo 56,646 min; buffer 8.777–31.510 ms; RSS 141–156 MB; dropped final 12.654. | Las muestras no acreditan continuidad de 3 h 49 min ni ausencia de ANR durante intervalos no observados. |
| [Informe concurrente actualizado](https://github.com/hefarica/ott-navigator-uhd-extreme/blob/c74a93d3e3dd2b4212530f517d196a9cc44ed7ba/docs/PLAYBACK_TEST.md) y [XML de la sesión larga](https://github.com/hefarica/ott-navigator-uhd-extreme/blob/e0c8a75f712956eb17d9855baeb25aede31d82f3/docs/devices/evidence/emulator-ui-3h.xml) | El informe usa 12.819 dropped; el XML muestra 13.219. | Falta correlacionar 12.654 / 12.819 / 13.219 con su sesión, contador y momento de captura. No son intercambiables. |
| [CSV de la repetición](https://github.com/hefarica/ott-navigator-uhd-extreme/blob/c74a93d3e3dd2b4212530f517d196a9cc44ed7ba/docs/devices/evidence/emulator-clean-ucl-10min-20261211.csv) | 20 muestras, 10:57:17–11:06:58 (-05:00), 9,683 min; 11 PLAYING, 8 BUFFERING y 1 IDLE. Buffer 0–31.965 ms; RSS 117–233 MB; dropped 52→2.472. | Es otra secuencia temporal. Antes de las 10:58:50 ya constan 52, 153 y 265 dropped. No permite atribuir todos los descartes al input posterior. |
| [XML de la repetición](https://github.com/hefarica/ott-navigator-uhd-extreme/blob/c74a93d3e3dd2b4212530f517d196a9cc44ed7ba/docs/devices/evidence/emulator-ui-external-input.xml) | Estado BUFFERING, dropped 2.472 y campo bruto thermal=NONE. | El campo bruto no demuestra una medición térmica válida. Térmica permanece UNKNOWN. |

La afirmación de cinco `channel_up` a las 10:58:50–55 procede del informe concurrente. La repetición es posterior a la sesión larga: por orden temporal, ese input no explica causalmente los descartes de la sesión anterior. El cambio de etiqueta a INDETERMINADO puede expresar falta de evidencia, pero no demuestra que los descartes sean ajenos a la aplicación. Tampoco identifica quién originó el input.

El denominador de frames sigue pendiente; no se acredita un porcentaje ni el cumplimiento de dropped <0,5 %. Los intentos de AVD y la hipótesis de contención del host se conservan como declaraciones del otro árbol, sin adoptar una causa demostrada, un PASS ni una liberación efectiva de recursos. Los recibos de inicio/fin, continuidad, commit y hash del APK, correlación de contadores y denominador medido continúan solicitados en [la revisión de coordinación](https://github.com/hefarica/ott-navigator-uhd-extreme/pull/1#issuecomment-7626592055).
