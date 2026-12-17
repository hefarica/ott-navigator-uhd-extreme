# VISUAL SSOT — OTT Navigator 1.7.6.1

Referencia obligatoria: `studio.scillarium.ottnavigator` **1.7.6.1 (26110708)**, captura de
Héctor Fabio Riascos Castro y UI dump del emulador `emulator-5568` (1280×900 de área útil).

## Reglas

1. No se sustituye el home por dashboard, tarjetas comerciales, cuadrículas modernas,
   carruseles ni una interfaz genérica de Android TV.
2. Fondo paisajístico a pantalla completa, rail vertical izquierdo, reloj/fecha arriba a la
   derecha, tres accesos principales centrados y tres secundarios abajo.
3. Sin publicidad, mensajes comerciales ni elementos técnicos permanentes sobre el home.
4. La técnica (MAXQ, Crystal, APE, 4K) vive en módulos internos, ajustes avanzados y OSD
   opcional; no altera la composición base.
5. Recursos de fondo/fuentes/iconos: propios o autorizados. La comparación geométrica se hace
   independientemente del fondo.

## Recursos extraídos del APK de referencia

| Recurso | Origen | Uso actual |
|---|---|---|
| Fondo 1920×1080 | `cache/image_cache/...` del original | `res/drawable-nodpi/ott_wallpaper.jpg` |
| Fira Sans Condensed regular/semibold | `res/wB.ttf`, `res/_Y.ttf` | `res/font/fira_condensed_*.ttf` |
| Material Design Icons | `assets/materialdesignicons-webfont.ttf` | `res/font/mdi.ttf` |
| Iconos | glifos MDI: F349, F7F3, F503, F333, F439, F493, F425 | rail, tiles y filas |
| Logo | no se usa en el home | — |

## Geometría medida del original (1280×900)

| Elemento | Centro/posición original | % del ancho/alto |
|---|---|---|
| Rail | x 0–56 | 0–4.375 % |
| Reloj/fecha | borde derecho 1236; top 32–108 | 96.56 %; 3.56–12 % |
| Emisión en directo | centro x 544; etiqueta y 430–482 | 42.5 %; 47.8–53.6 % |
| Guía de TV | centro x 664 | 51.9 % |
| Biblioteca | centro x 784 | 61.25 % |
| Buscar | centro x 576; etiqueta y 768–806 | 45.0 %; 85.3–89.6 % |
| Radio | centro x 664 | 51.9 % |
| Ajustes | centro x 752 | 58.75 % |

La especificación fija como objetivo: rail **0–3.8 %**, reloj al **96.6 %**, tiles
**42.5 / 51.9 / 61.3 %** y fila inferior **45.0 / 51.9 / 58.8 %**, con tolerancia inicial de
**1 punto porcentual** en superficies equivalentes.

## Estado de la réplica

- Implementada: home, rail, reloj/fecha, tres tiles, fila inferior, panel Ajustes con sus
  filas, Live con proveedor/categorías/canales, Guía, Biblioteca, Radio, Buscar, Proveedor,
  Acerca y player.
- **Geometría normalizada:** `ui/HomeLayout.kt` usa fracciones del área útil y escala
  iconos/tipografía por altura; tests JVM 5/5 en 720p/1080p/1440p/2160p. La captura visual
  multi-resolución sigue pendiente de una ventana de dispositivo.
- Captura release: `docs/devices/evidence/replica-home-release-20261211.png`.
- Referencia: `docs/devices/evidence/original-home-20261211.png`.
- Desviaciones conocidas y abiertas: rail 4.375 % vs 3.8 % (Δ0.575, dentro de tolerancia);
  centro vertical del grupo de tiles ~48.6 % vs ~47.5 % (a revisar en la próxima medición
  multi-resolución); fondo actual es el jardín del APK, no las dunas de la captura.
- No se declara fidelidad completa: faltan submenús funcionales y pruebas 720p/1440p/2160p.
