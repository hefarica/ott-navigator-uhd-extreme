# Vínculos estáticos de ajustes — ampliación v2

Fecha de sesión: 2026-12-11. APK SHA-256 `407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570`.

**95 definiciones, 94 claves únicas; 68 vínculos nuevos y los 27 de v1 reproducidos. 0 controles runtime verificados.** Son resultados del análisis de seis builders; no son conteos de páginas o controles visibles.

## Las dos prioridades resueltas

- `codec_exo_amf`: `Lh60.<init>` carga `Lyy3.r0` y construye el ajuste en `0xf4` con `Lq4(21)`. El callback carga `0x7f13010d` (`cfg_enable_resolution_fix`) en `0xc6`, llama `Context.getString` en `0xce`, concatena el literal ` (AmLogic)` mediante `String.concat` en `0xd4` y retorna en `0xd8`. Etiqueta española: **Activar corrección de resolución (AmLogic)**. Default registrado: `SDK_INT < 26 ? true : false`. No acredita que la corrección funcione o que la fila sea visible en este dispositivo.
- `studio_cdc`: `Lo4.invoke` carga `Lyy3.S3` en `0x4f` y construye `Lg80` en `0x81` con `Lab0(17)`. Ese callback carga `0x7f13064a` (`settings_codec`) en `0x17f`, llama `getString` en `0x187` y retorna en `0x18b`. Etiqueta española: **Ajustes de códecs**; default registrado `auto`. El contexto de builder es obligatorio porque la etiqueta puede repetirse.

## Alcance y controles del análisis

Se conservaron los flujos y máscaras verificados en v1. La única ampliación del resolutor es `String.concat` de un recurso ya demostrado con un literal constante. Se exige que todos los retornos normales analizados coincidan tanto en recurso como en sufijo. No se asocian claves por similitud de nombres.

Se reutilizan los builders de reproducción, códecs, HUD, vista previa y biblioteca previamente identificados, y se añade `Lo4.invoke`. No se hizo otro barrido amplio del APK ni se ejecutaron UI/ADB, proveedor, Gradle o Git. Se leyeron AGENTS, COORDINATION, DEEPSEEK-REQUEST y el registro operativo; el commit del árbol local no se inventa.

## Vínculos nuevos

| ID | Etiqueta española | Clave | Default registrado | Alcance | Constructor |
|---|---|---|---|---|---|
| BIND-1761-028 | Activar corrección de resolución (AmLogic) | `codec_exo_amf` | `{"if": "SDK_INT < 26", "then": true, "else": false}` | CONDITIONAL | `Lh60;.<init> @ 0xf4` |
| BIND-1761-029 | Ajustes de códecs | `studio_cdc` | `"auto"` | STATIC | `Lo4;.invoke @ 0x81` |
| BIND-1761-030 | Asignar numeración automática a los canales favoritos | `anumfav` | `false` | STATIC | `Lx80;.<init> @ 0x361` |
| BIND-1761-031 | Preguntar al salir de la reproducción de vídeo archivado | `arc-ask` | `false` | STATIC | `Lra0;.<init> @ 0x4c7` |
| BIND-1761-032 | Reabrir el flujo si se pausa un tiempo | `arch_reunp` | `0` | STATIC | `Lra0;.<init> @ 0x515` |
| BIND-1761-033 | Reabrir automáticamente el archivo al reanudar el flujo en directo | `arch_unp` | `true` | STATIC | `Lra0;.<init> @ 0x52d` |
| BIND-1761-034 | Eliminar canales rotos del cambio rápido | `ban-bad-ch` | `60` | STATIC | `Lra0;.<init> @ 0x5f3` |
| BIND-1761-035 | Mostrar pantalla negra al cambiar de canal | `bl_ch_sw` | `false` | STATIC | `Lra0;.<init> @ 0x864` |
| BIND-1761-036 | Mostrar el nombre del canal más grande que el EPG | `cat-sz` | `0` | STATIC | `Lx80;.<init> @ 0x2f1` |
| BIND-1761-037 | Categoría 18+ | `cat18` | `0` | STATIC | `Lr70;.invoke @ 0x6b9` |
| BIND-1761-038 | Los elementos favoritos deben aparecer primero | `ch-ft` | `true` | STATIC | `Lx80;.<init> @ 0x1f9` |
| BIND-1761-039 | Ordenar canales por | `ch-sort` | `"freq"` | STATIC | `Lx80;.<init> @ 0x187` |
| BIND-1761-040 | Mostrar números de canal | `ch_numb` | `0` | STATIC | `Lx80;.<init> @ 0x2ac` |
| BIND-1761-041 | Mostrar categorías de canales | `child-cat` | `false` | STATIC | `Lr70;.invoke @ 0x795` |
| BIND-1761-042 | No mostrar imagen del póster | `desc-npst` | `false` | STATIC | `Lx80;.<init> @ 0x47e` |
| BIND-1761-043 | Velocidad de desplazamiento para descripciones largas | `desc-scrl` | `70` | STATIC | `Lx80;.<init> @ 0x4b8` |
| BIND-1761-044 | Transparencia del fondo | `desc-tr` | `0` | STATIC | `Lx80;.<init> @ 0x401` |
| BIND-1761-045 | Iniciar la vista previa del vídeo solo al hacer clic. El segundo clic iniciará la reproducción del canal en pantalla completa. | `desc2cl` | `false` | STATIC | `Lx80;.<init> @ 0x530` |
| BIND-1761-046 | Buscar fuentes UPnP/DLNA en la red local | `dnla` | `true` | STATIC | `Lr70;.invoke @ 0x554` |
| BIND-1761-047 | Usar DNS sobre HTTPS | `doh` | `false` | STATIC | `Lr70;.invoke @ 0x343` |
| BIND-1761-048 | EPG: actualizar cada | `epg_reread` | `18` | STATIC | `Lr70;.invoke @ 0x13c` |
| BIND-1761-049 | No cambiar automáticamente a otra fuente en caso de error. | `fold_dupmn` | `false` | STATIC | `Lra0;.<init> @ 0x612` |
| BIND-1761-050 | Mantener la visualización de información mientras el menú está abierto | `hud-km` | `true` | STATIC | `Lsa0;.<init> @ 0x9e` |
| BIND-1761-051 | Estilo de la interfaz del reproductor | `hud-type` | `{"dynamic_callback": "Ldb3;([10])", "constructor_value": 9}` | DYNAMIC_CALLBACK | `Lsa0;.<init> @ 0x3f` |
| BIND-1761-052 | Estilo visual del menú | `hud_menu_t` | `{"dynamic_callback": "Lt33;([14])", "constructor_value": "grid"}` | DYNAMIC_CALLBACK | `Lsa0;.<init> @ 0x84` |
| BIND-1761-053 | Mostrar un marcador si se reproduce un vídeo grabado | `hud_tsmrk` | `true` | STATIC | `Lsa0;.<init> @ 0x26d` |
| BIND-1761-054 | Activar método de rebobinado más lento (ofrece más compatibilidad) | `jmps` | `true` | STATIC | `Lra0;.<init> @ 0x542` |
| BIND-1761-055 | Permitir mostrar la descripción en las listas | `list-s-d` | `true` | STATIC | `Lx80;.<init> @ 0x3d6` |
| BIND-1761-056 | Retardo antes del cambio rápido de canal | `live-quick-switch-delay` | `2000` | STATIC | `Lra0;.<init> @ 0x815` |
| BIND-1761-057 | Lista de canales: actualizar cada | `live_reread` | `20` | STATIC | `Lr70;.invoke @ 0xfa` |
| BIND-1761-058 | Usar la posición del canal en la categoría como número de canal | `loc-chn` | `false` | STATIC | `Lx80;.<init> @ 0x338` |
| BIND-1761-059 | Tamaño máximo permitido del archivo de lista de reproducción | `m3umb` | `150` | STATIC | `Lr70;.invoke @ 0x3ca` |
| BIND-1761-060 | Ajuste manual fino del volumen de audio (limitado por el volumen del sistema) | `man_vol` | `false` | STATIC | `Lra0;.<init> @ 0x413` |
| BIND-1761-061 | Cuántos programas siguientes mostrar en la descripción del canal | `next_n_desc` | `2` | STATIC | `Lx80;.<init> @ 0x463` |
| BIND-1761-062 | Ofrecer ir a la última posición vista | `off-seek-last` | `true` | STATIC | `Lra0;.<init> @ 0x4b3` |
| BIND-1761-063 | Cuántos programas anteriores mostrar en la descripción del canal | `pev_n_desc` | `-1` | STATIC | `Lx80;.<init> @ 0x431` |
| BIND-1761-064 | Posición de la imagen en imagen | `pip-pos` | `"br"` | STATIC | `Lra0;.<init> @ 0x77b` |
| BIND-1761-065 | Tamaño de la imagen en imagen | `pip-size` | `40` | STATIC | `Lra0;.<init> @ 0x7b3` |
| BIND-1761-066 | Reloj grande | `pla_clhg` | `false` | STATIC | `Lsa0;.<init> @ 0x1b9` |
| BIND-1761-067 | Mostrar segundos | `pla_times` | `false` | STATIC | `Lsa0;.<init> @ 0x192` |
| BIND-1761-068 | No mostrar la visualización de información al actualizarse una emisión | `play-deny-hudupd` | `false` | STATIC | `Lsa0;.<init> @ 0x23a` |
| BIND-1761-069 | No mostrar el estado del flujo | `play-deny-status` | `false` | STATIC | `Lsa0;.<init> @ 0x24f` |
| BIND-1761-070 | Dónde mostrar el estado (búfer, volumen) | `plstpos` | `"ctr"` | STATIC | `Lsa0;.<init> @ 0x20a` |
| BIND-1761-071 | Mostrar la vista previa del vídeo seleccionado en la descripción | `pre_v` | `false` | STATIC | `Lx80;.<init> @ 0x512` |
| BIND-1761-072 | Activar sonido en la vista previa del vídeo en la descripción | `pre_vid_snd` | `false` | STATIC | `Lx80;.<init> @ 0x5c6` |
| BIND-1761-073 | Permitir mostrar la vista previa del vídeo mientras se reproduce otro vídeo | `pre_vid_wp` | `false` | STATIC | `Lx80;.<init> @ 0x584` |
| BIND-1761-074 | Retardo antes de actuar | `prev_dl` | `200` | STATIC | `Lx80;.<init> @ 0x5f8` |
| BIND-1761-075 | Mostrar el nombre del proveedor en el nombre del canal al usar varios proveedores | `prov-ch-n` | `true` | STATIC | `Lx80;.<init> @ 0x2cc` |
| BIND-1761-076 | Mostrar cambio rápido entre proveedores activos | `prov_qs` | `true` | STATIC | `Lr70;.invoke @ 0x430` |
| BIND-1761-077 | Servidor proxy | `proxy_url` | `null` | STATIC | `Lr70;.invoke @ 0x314` |
| BIND-1761-078 | Reutilizar la caché para un inicio rápido de la aplicación desde el lanzamiento anterior (puede funcionar incorrectamente con algunos proveedores) | `qs_cache` | `true` | STATIC | `Lr70;.invoke @ 0x255` |
| BIND-1761-079 | Permitir cambiar el orden de las categorías del sistema | `reorallcat` | `false` | STATIC | `Lx80;.<init> @ 0x226` |
| BIND-1761-080 | Veces que reintentar la carga del vídeo cuando se produce un error | `retry` | `"3"` | STATIC | `Lra0;.<init> @ 0x5cf` |
| BIND-1761-081 | Retardo antes de reintentar reabrir la transmisión tras un error | `retry-ms` | `500` | STATIC | `Lra0;.<init> @ 0x66f` |
| BIND-1761-082 | Velocidad de retroceso | `seek-step` | `20` | STATIC | `Lra0;.<init> @ 0x49b` |
| BIND-1761-083 | Mostrar calidad del flujo | `stream_q` | `"hd"` | STATIC | `Lsa0;.<init> @ 0x102` |
| BIND-1761-084 | Tecnología de flujo (si está disponible) | `stream_tech` | `"auto"` | STATIC | `Lr70;.invoke @ 0x39d` |
| BIND-1761-085 | Dimensiones de la ventana maximizada | `studio-max` | `80` | STATIC | `Lo4;.invoke @ 0xb3` |
| BIND-1761-086 | Mostrar subtítulos | `sub` | `0` | STATIC | `Lra0;.<init> @ 0x2cd` |
| BIND-1761-087 | Mostrar descripción más grande con vista previa | `tv-guide-big-pr` | `false` | STATIC | `Lx80;.<init> @ 0x6c7` |
| BIND-1761-088 | Descripción del programa en la parrilla | `tv-guide-desc` | `"top"` | STATIC | `Lx80;.<init> @ 0x6b2` |
| BIND-1761-089 | Transparencia del fondo | `tv-guide-trans` | `60` | STATIC | `Lx80;.<init> @ 0x682` |
| BIND-1761-090 | Debe usarse siempre que sea posible | `tvg-p` | `false` | STATIC | `Lx80;.<init> @ 0x653` |
| BIND-1761-091 | Efecto de vídeo | `vid-eff` | `"no"` | STATIC | `Lra0;.<init> @ 0x263` |
| BIND-1761-092 | Ocultar las líneas superior e inferior del vídeo (en píxeles) | `video-cutout` | `"0"` | STATIC | `Lh60;.<init> @ 0x1dd` |
| BIND-1761-093 | Zoom, % | `vidzoom` | `100` | STATIC | `Lra0;.<init> @ 0x62` |
| BIND-1761-094 | Biblioteca multimedia: actualizar cada | `vod_reread` | `24` | STATIC | `Lr70;.invoke @ 0x16d` |
| BIND-1761-095 | Permitir certificados SSL no válidos | `w_bad_ssl` | `{"dynamic_callback": "Ljb3;([6])", "constructor_value": false}` | DYNAMIC_CALLBACK | `Lr70;.invoke @ 0x370` |

## Límites

- Las cuatro salidas v1 y KEYS/LABELS/scripts congelados se mantienen byte por byte. V2 añade salidas separadas.
- Los defaults conservan alcance STATIC, CONDITIONAL o DYNAMIC_CALLBACK. Los valores del constructor no sustituyen un proveedor dinámico ni acreditan el valor de fábrica observado.
- Las 8 definiciones que el modelo restringido no resuelve quedan descritas en el JSON; no se fuerzan a una etiqueta, INTERNA o AUSENTE.
- Las claves fuera de estos builders siguen fuera del alcance: no se deduce que carezcan de UI.
- Para reconciliar RUNTIME+STATIC hacen falta XML/captura de la misma sesión y contexto de página, especialmente si se repiten etiquetas. No se declara efecto funcional ni cierre de REA-0.

## Artefactos

- `settings-bindings-proposal-v2.tsv`: tabla completa acumulativa, con `introduced_in`, recurso y sufijo separados.
- `settings-bindings-proof-v2.json`: recibos por vínculo; SHA-256 `37600d75d10d24e52155e0cb04170f5e1faab44096ebe64810fef0d3629cd6d3`.
- `settings-bindings-receipt-v2.json`: hashes, contexto leído, recuentos y validaciones.
