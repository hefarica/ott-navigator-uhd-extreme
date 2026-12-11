# Propuesta de vínculo entre ajustes y claves — 1.7.6.1

Fecha: 2026-12-11. APK SHA-256 `407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570`.

**27 definiciones de ajuste enlazadas a 26 claves únicas; 0 controles runtime acreditados por este análisis.** La clave `codec_exo_as` aparece en dos definiciones con la misma etiqueta. Esto no cuenta páginas ni controles visibles.

## Prueba del vínculo

Cada fila exige una referencia DEX real a `Lyy3`, el paso de esa referencia y el callback de etiqueta al mismo constructor `Lg80`, máscaras que conservan ambos argumentos y dependencias que dominan la construcción en el flujo normal. El callback se selecciona por su entero capturado, se sigue el `switch` y se comprueba que el recurso pasa a `Context.getString` y al retorno. No se asocian palabras parecidas.

El constructor conserva el callback del argumento 1 si no está puesto el bit `0x2`, y la preferencia del argumento 6 si no está puesto `0x80`. Guarda sus valores en `Lg80.b` y `Lg80.g`. Estos hechos se comprobaron contra bytes DEX específicos al generar el recibo.

Consumidor estático: `Lsw.invoke` lee `Lg80.b` en `0x117`, invoca el callback en `0x11b` y usa el texto al construir `Lob4` en `0x150`. Después lee `Lg80.g` en `0x153`, obtiene `Lyy3.G(Z)` en `0x157`, asigna el valor al mismo diálogo en `0x15b` y llama a su apertura en `0x165`. Es un camino de consumo del modelo de ajuste; no demuestra que se haya ejecutado para todas las filas.

## Mapeos propuestos

| binding_id | Etiqueta española | Clave | Default registrado | Alcance | Construcción |
|---|---|---|---|---|---|
| BIND-1761-001 | Códec | `codec` | `"auto"` | STATIC | `Lh60;.<init> @ 0x3b` |
| BIND-1761-002 | no recordar el último códec usado para reproducir un canal | `ign-l-codec` | `false` | STATIC | `Lh60;.<init> @ 0x76` |
| BIND-1761-003 | Usar decodificador de audio de software | `codec_exo_as` | `false` | STATIC | `Lh60;.<init> @ 0xb4` |
| BIND-1761-004 | Calidad del códec de hardware | `codec_exo_q` | `"auto"` | STATIC | `Lh60;.<init> @ 0xdb` |
| BIND-1761-005 | Selección de pista por bitrate | `codec_exo_btr` | `0` | STATIC | `Lh60;.<init> @ 0x119` |
| BIND-1761-006 | Túnel de pista multimedia directamente al dispositivo de salida | `codec_exo_tun` | `0` | STATIC | `Lh60;.<init> @ 0x161` |
| BIND-1761-007 | Calidad del códec VLC | `codec_vlc_q` | `{"if": "availableProcessors() < 8", "then": 1, "else": 2}` | CONDITIONAL | `Lh60;.<init> @ 0x1ab` |
| BIND-1761-008 | Reproductor externo | `external-player` | `null` | STATIC | `Lh60;.<init> @ 0x21c` |
| BIND-1761-009 | Seleccionar reproductor para la reproducción | `vod-play` | `"internal"` | STATIC | `Lr70;.invoke @ 0x4e6` |
| BIND-1761-010 | Tamaño del búfer de la biblioteca multimedia | `vodbuf` | `-1` | STATIC | `Lr70;.invoke @ 0x624` |
| BIND-1761-011 | Relación de aspecto | `player-resize-mode` | `{"dynamic_callback": "Lw63;([11])", "constructor_value": null}` | DYNAMIC_CALLBACK | `Lra0;.<init> @ 0x41` |
| BIND-1761-012 | Cambiar automáticamente la tasa de fotogramas para igualar el vídeo | `afr2` | `"no"` | STATIC | `Lra0;.<init> @ 0xdb` |
| BIND-1761-013 | Usar resolución de pantalla fija | `afrmd` | `""` | STATIC | `Lra0;.<init> @ 0x11b` |
| BIND-1761-014 | Resolución de pantalla con AFR | `afrr` | `""` | STATIC | `Lra0;.<init> @ 0x181` |
| BIND-1761-015 | Tratar 59,94 Hz como 60 Hz | `afr-twins` | `true` | STATIC | `Lra0;.<init> @ 0x1ba` |
| BIND-1761-016 | Usar decodificador de audio de software | `codec_exo_as` | `false` | STATIC | `Lra0;.<init> @ 0x431` |
| BIND-1761-017 | Tamaño del búfer de emisión | `player-buffer-size` | `0` | STATIC | `Lra0;.<init> @ 0x5b0` |
| BIND-1761-018 | Considerar el búfer prolongado como error de canal | `retry-buf` | `20` | STATIC | `Lra0;.<init> @ 0x648` |
| BIND-1761-019 | Atrás desde el reproductor | `pla-back-leaves` | `"stop"` | STATIC | `Lra0;.<init> @ 0x6f2` |
| BIND-1761-020 | Sonido con la pantalla apagada | `bg-audio` | `{"dynamic_callback": "Lm33;([17])", "constructor_value": false}` | DYNAMIC_CALLBACK | `Lra0;.<init> @ 0x747` |
| BIND-1761-021 | Selección de códecs para imagen en imagen | `pip-codec` | `"auto"` | STATIC | `Lra0;.<init> @ 0x7e7` |
| BIND-1761-022 | Temporizador de apagado | `player-auto-stop-live` | `-1` | STATIC | `Lra0;.<init> @ 0x848` |
| BIND-1761-023 | Ocultar la interfaz durante la reproducción en | `player-hide-ui` | `7` | STATIC | `Lsa0;.<init> @ 0xd7` |
| BIND-1761-024 | Tiempo para ocultar el menú | `player-hide-menu` | `-2` | STATIC | `Lsa0;.<init> @ 0x132` |
| BIND-1761-025 | Mostrar la hora actual mientras se ve el vídeo | `pla_time` | `"no"` | STATIC | `Lsa0;.<init> @ 0x170` |
| BIND-1761-026 | No mostrar el estado de búfer | `play-deny-buffer` | `false` | STATIC | `Lsa0;.<init> @ 0x225` |
| BIND-1761-027 | Códec de la vista previa | `prev_vc` | `"auto"` | STATIC | `Lx80;.<init> @ 0x55e` |

## Límites y uso con XML

- `bg-audio` tiene proveedor dinámico `Lm33([17])`; el `false` del constructor no es un default efectivo universal. `player-resize-mode` también tiene proveedor dinámico. `codec_vlc_q` depende del número de procesadores. Se mantienen esas expresiones y no se fabrican valores runtime.
- `external-player` tiene default constructor `null` y tipo lógico `NO_DECLARADO`; la existencia del control no autoriza a cambiar el tipo extraído.
- `codec_exo_amf` permanece sin etiqueta resuelta por este modelo; el callback fue identificado, pero no retornó un recurso resoluble en el análisis restringido. `studio_cdc` no estuvo en los cinco builders seleccionados. Ninguna de las dos se clasifica INTERNA o AUSENTE por ese motivo.
- Debe cruzarse cada definición con la captura/XML y el contexto de página de la misma sesión antes de elevar la procedencia a RUNTIME+STATIC. Una etiqueta repetida en distintas páginas no permite deducir identidad de control.
- Los números 0, -1, 20, 7 y -2 son valores de preferencia registrados; este recibo no asigna unidades ni traduce opciones sin una prueba adicional.
- La visibilidad puede depender de dispositivo, modo, licencia o estado. Tampoco se acredita el efecto funcional del ajuste.

## Artefactos y verificación

- `settings-bindings-proposal.tsv`: 27 filas de propuesta con clave, default, recurso, métodos y PC.
- `settings-bindings-proof.json`: instrucciones, argumento/variante, máscaras, trazas, consumidores y límites; SHA-256 `7a108ea448e9b30ddd500cbd5cc97a9591713555fca47f62fb306e0ec0fca6da`.
- `settings-bindings-receipt.json`: huellas de entrada, scripts, salidas y resultados.

Los SHA-256 de KEYS, LABELS y de sus dos scripts congelados se comprobaron y se mantuvieron sin cambios. No se escribieron archivos del repositorio ni se utilizó ADB.
