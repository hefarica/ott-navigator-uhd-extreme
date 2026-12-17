# REA-0 — Preguntas para la captura de estados y efectos (t65)

Estas preguntas bloquean el paso de **candidato** a **reconciliado** para las claves del registro
1.7.6.1. Cada una indica qué evidencia la respondería y qué claves afecta. Sin esas respuestas no se
puede publicar un mapeo clave↔control ni un default/efecto observado.

Contexto: 285 claves · 94 con binding estático (6 candidatos propuestos, 88 sin etiqueta capturada) ·
191 sin binding · 0 `checkable`/`checked` en 256 observaciones · 4 de los 6 candidatos premium-locked.

## Q1 — ¿Hay perfil premium en ott33 para capturar las filas bloqueadas?

- **Bloquea:** `epg_reread`, `vod_reread`, `doh`, `proxy_url` muestran «Esta función requiere
  premium»; sin premium no se puede abrir el control ni observar su estado.
- **Evidencia que la responde:** captura XML+PNG de cada fila tras aplicar premium (o confirmación
  de que el perfil no permite premium y que esas 4 claves quedan **no probables** en esta fase).
- **Decisión necesaria:** ¿se captura con premium o se documentan como bloqueadas por licencia?

## Q2 — ¿Cómo se captura el estado de un control booleano si no hay nodos `checkable`?

- **Bloquea:** las 39 claves BOOLEAN de los bindings (y `doh`) no tienen hoy ninguna evidencia de
  estado: 0 `checkable` y 0 `checked` en las 256 observaciones. Un `menu_item_holder` clicable no
  expone el valor.
- **Evidencia que la responde (opciones):** (a) XML con `checkable=true`/`checked` en la fila o en
  su hijo; (b) par de capturas antes/después del tap con cambio visible de texto/icono; (c) dump de
  la preferencia (`run-as` o `adb pull` del XML de preferencias) antes y después, con el mismo
  `ev_id` de UI. Indique cuál es aceptable bajo la reserva de ott33.

## Q3 — Para las filas de intervalo (`INTEGER`): ¿qué abre la fila y dónde queda el valor?

- **Bloquea:** `live_reread` (HIGH) muestra el texto observado «20 horas»; falta saber si es el
  valor actual, un resumen o un placeholder, y qué opciones ofrece el picker.
- **Evidencia que la responde:** captura del picker abierto (lista de opciones y cuál está marcada),
  captura tras elegir otro valor y par de preferencias antes/después.
- **Afecta:** `live_reread`, y `epg_reread`/`vod_reread` si Q1 se resuelve.

## Q4 — Para `studio_cdc` (STRING): ¿qué abre «Ajustes de códecs» y qué valor deja?

- **Bloquea:** el candidato HIGH está sustentado por etiqueta + subtítulo «códec predeterminado del
  proveedor», pero no por el valor ni por la clave.
- **Evidencia que la responde:** captura del diálogo/picker abierto, opciones visibles, valor
  seleccionado y dump de la preferencia antes/después.

## Q5 — ¿Qué captura cubrirá las secciones de los 88 bindings sin etiqueta?

- **Bloquea:** 88 claves con binding no tienen fila capturada. Pista inferida: Reproductor 26 ·
  Tele-guía EPG 5 · Estilo visual 5 · Ajustes de listas 4 · Acceso y control parental 2 · General 2 ·
  Datos del proveedor 1 · Pantalla principal 1 · Biblioteca multimedia 1 · Proveedor 1 · sin pista 40.
- **Evidencia que la responde:** el plan de la siguiente ola con el orden de secciones y el
  compromiso de subpáginas/scrolls. Sin esas capturas, esas 88 siguen UNKNOWN.

## Q6 — ¿Cuál es el protocolo de efecto y persistencia por control?

- **Bloquea:** hoy hay 0 pruebas de efecto y 0 de persistencia. Un control solo debe pasar a
  «verificado» con cambio y restauración medidos.
- **Evidencia que la responde:** protocolo aceptado por el coordinador, p. ej.: valor inicial →
  cambio → captura → restauración → captura → force-stop/relanzar → comprobar persistencia; cada
  paso con `ev_id`, hash de XML/PNG y, si aplica, dump de preferencias. Indique quién opera y con
  qué reserva (ADB/UI del AVD).

## Q7 — Las 191 claves sin binding: ¿solo runtime o extracción estática v3?

- **Bloquea:** sin binding no hay etiqueta que comparar; no se les puede proponer candidato.
- **Evidencia que la responde:** decisión entre (a) reconciliarlas solo por runtime (par
  preferencia↔XML de la misma sesión), o (b) autorizar una extracción estática v3 que amplíe las 95
  definiciones. En ambos casos, ¿qué formato de evidencia se acepta?

## Q8 — ¿Se confirma que las 34 filas del índice no son controles?

- **Bloquea:** se excluyeron del cómputo (`indice/ajustes`, 2 viewports, 34 observaciones). Se usan
  solo como evidencia de nombres de sección (14/14 etiquetas).
- **Evidencia que la responde:** confirmación del criterio (fila de navegación a sección ≠ control de
  ajuste) o instrucción de contarlas de otro modo en el inventario publicado.

## Q9 — ¿Se acepta la regla de dos niveles para publicar el mapeo?

- **Regla propuesta:** **candidato** = identidad de etiqueta por recurso + texto capturado (con las
  señales convergentes de §1 del informe); **reconciliado** = candidato + cambio/estado y dump de la
  preferencia en la misma sesión.
- **Bloquea:** sin acuerdo, el inventario no puede publicar ni siquiera los 6 candidatos como
  candidatos, ni fijar el criterio para las 88 y las 191.
- **Evidencia que la responde:** aprobación explícita del criterio y de las etiquetas de estado
  (`PROPUESTA` / `PENDIENTE_EJECUCION` / `RECONCILIADA`).

## Q10 — `codec_exo_as` aparece en dos definiciones (95 definiciones / 94 claves): ¿cuál es la canónica?

- **Bloquea:** una clave con dos bindings (`BIND-…`) puede duplicar filas o confundir la evidencia.
- **Evidencia que la responde:** confirmación de que ambas definiciones son el mismo campo
  (`Lyy3;…`) o indicación de la que debe citarse. En este informe se agrupan bajo una fila de clave.
