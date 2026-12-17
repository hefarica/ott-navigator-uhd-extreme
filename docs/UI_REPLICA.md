# UI REPLICA — OTT Navigator 1.7.6.1

Fecha: 2026-12-11. Fuente: APK instalado `studio.scillarium.ottnavigator`
(`/data/app/.../base.apk`, versión `1.7.6.1`) en `emulator-5568` y capturas/UI dump del
mismo. El APK no se versiona; los recursos usados se documentan abajo.

## Qué se ha replicado

- Home completo: rail lateral de 56 dp, fondo fotográfico, reloj/fecha arriba a la derecha,
  tres tiles centrales (Emisión en directo, Guía de TV, Biblioteca multimedia) y fila inferior
  (Buscar, Emisoras de radio, Ajustes). Geometría medida de UI dump: tiles a 120 dp, fila
  inferior y 87 %, panel de Ajustes a la derecha con contenido indentado 240 dp.
- Tipografía **Fira Sans Condensed** (regular y semibold) del APK original.
- Iconos **Material Design Icons** del APK original; glifos usados: magnify F349,
  television-classic F7F3, television-guide F503, library-music F333, radio F439,
  settings F493, power F425, más los de filas y paneles.
- Fondo **1920×1080** extraído de `cache/image_cache/...` del original; se usa como
  `res/drawable-nodpi/ott_wallpaper.jpg`.
- Paneles: Ajustes con las filas del original (Proveedor, Datos del proveedor, Pantalla
  principal, Estilo visual, Ajustes de listas, Reproductor, Controles, Tele-guía EPG,
  Biblioteca multimedia, Grabaciones premium, Acceso y control parental, General, Premium,
  Acerca de la aplicación); Live con proveedor/categorías/canales y reproducción real;
  Buscar; Guía; Biblioteca; Radio; Acerca; player con video, reloj y controles.
- Pantalla completa inmersiva (sin status/navigation bars) y fondo sin atenuación adicional.

## Evidencia visual

- Original: `docs/devices/evidence/original-home-20261211.png`,
  `original-live-20261211.png`, `original-settings-20261211.png`.
- Réplica: `docs/devices/evidence/replica-home-final2-20261211.png`,
  `replica-settings-20261211b.png`, `replica-live-channels2-20261211.png`,
  `replica-player-20261211.png`.
- UI dumps comparables en los mismos directorios.

## Pendiente para "copia exacta" y premium

- Submenús de Ajustes: Datos del proveedor, Pantalla principal, Estilo visual, Ajustes de
  listas, Reproductor, Controles, General, Premium y parental todavía no replican su pantalla
  original; hoy abren/omiten acciones.
- Biblioteca y Radio son shells sin datos VOD/radio del proveedor; el original tiene sus
  listas y metadatos.
- Selector de fondo/estilo (el original rota fondos; aquí se usa el capturado).
- Navegación D-pad fina, foco inicial, atajos y reproducción en vivo con overlay original.
- Canales 4K: el catálogo real ya se carga y el probe limita por dispositivo; falta el filtro
  y la curación premium solicitada.
- "Shopping": el término del usuario no está definido; no se ha inventado un módulo. Hay que
  aclarar si es tienda de suscripciones, escaparate de contenidos o un acceso superior.

## Recursos/licencias

- Fira Sans Condensed: SIL Open Font License 1.1; texto extraído del APK en
  `docs/devices/evidence/FIRA_SANS_OFL.txt`.
- Material Design Icons: Apache License 2.0 (font del APK original).
- Fondo: recurso del APK original, usado solo para paridad visual en este build privado.
- Código de la réplica: Kotlin/Compose propio; no se copió código del APK, solo geometría,
  recursos visuales y comportamiento observable.
