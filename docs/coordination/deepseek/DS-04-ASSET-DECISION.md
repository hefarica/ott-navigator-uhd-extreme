# DS-04 — decisión de activos para el candidato Home

Fecha: 2026-12-12. Fuente: `VISUAL-SSOT.md §1` (activos propios o autorizados; no copiar
tipografías, fondos, iconos ni marcas del original). Estado: **propuesta; no implementada**.

## Situación actual

La réplica usa tres activos extraídos del APK de referencia:

| Archivo actual | Origen | Licencia/procedencia | Problema |
|---|---|---|---|
| `res/font/fira_condensed_regular.ttf` | APK original | Fira OFL 1.1 | Copiado del APK; el contrato nuevo exige activo propio/autorizado |
| `res/font/fira_condensed_semibold.ttf` | APK original | Fira OFL 1.1 | ídem |
| `res/font/mdi.ttf` | APK original | Material Design Icons Apache-2.0 | ídem |
| `res/drawable-nodpi/ott_wallpaper.jpg` | caché del APK | recurso del editor | ídem |

Aunque Fira y MDI tengan licencias abiertas, la **procedencia es el APK** y el contrato prohíbe
su copia. Se requiere decisión del coordinador antes de implementar.

## Opción A — recomendada para desbloquear el candidato

- **Tipografía:** `FontFamily.SansSerif` del sistema Android (Roboto), sin archivo empaquetado;
  o `sans-serif-condensed` si la API de Compose lo permite. Cero activo copiado.
- **Iconos:** 13 vectores propios (7 rail + 6 accesos) dibujados con paths simples y
  `ImageVector`/XML; formas funcionales, sin copiar MDI. Nombres accesibles localizados.
- **Fondo:** gradiente/abstracto generado con Compose (`Brush`/Canvas), sin imagen de terceros;
  o imagen CC0 con atribución registrada.
- **Geometría:** exactamente 48 rail, 360×148 central, 72×72 iconos, 264×78 inferior,
  38×38 iconos, etiquetas 112×52/84×38, reloj margen 44.
- **Tags:** los 38 `uhd_home_*` del contrato + `testTagsAsResourceId`.
- Ventaja: elimina el bloqueo de licencia de inmediato; desventaja: la apariencia no será
  idéntica al APK (el contrato acepta activos propios y compara geometría, no píxeles).

## Opción B — activos abiertos independientes con procedencia separada

- **Roboto Condensed** (Apache-2.0) desde el repositorio oficial de Google Fonts/Android,
  registrando URL, commit, SHA-256 y licencia.
- **Material Symbols/Icons** (Apache-2.0) desde el paquete oficial, no extraídos del APK.
- **Fondo** CC0/Unsplash con licencia y atribución, o gradiente propio.
- Ventaja: aspecto más cercano (condensada); desventaja: nueva dependencia/activo y hay que
  verificar licencia, ABI (no aplica a fuente), tamaño APK y registro de procedencia.

## Opción C — autorización escrita de los activos actuales

- El titular de derechos autoriza por escrito usar Fira/MDI/fondo del APK en este proyecto.
- Sin esa autorización, no se puede presentar el candidato como conforme a `VISUAL-SSOT §1`.
- No basta una licencia OFL/Apache genérica: el contrato prohíbe la **copia desde el original**.

## Impacto técnico

- Sustituir fuentes e iconos no cambia la sesión de playback, `UiActions` ni `AppUiState`.
- Cambian tamaños/medidas de texto: hay que reajustar cajas 112×52/84×38 y volver a medir con
  `verify-home-layout.py --mode candidate`.
- El fondo generado no se compara píxel a píxel; la geometría sí.
- Sin tags y sin activos independientes, el candidate seguirá en `GEOMETRY_FAIL`.

## Decisión solicitada

1. **A** (rápida, sin activos copiados), **B** (abiertos con procedencia) o **C** (autorización
   escrita).
2. Autorización para implementar la Home candidata después de elegir, con gate REA-0 abierto y
   sin tocar el player/APE.

No se ha modificado código ni se ha eliminado ningún activo en esta entrega.
