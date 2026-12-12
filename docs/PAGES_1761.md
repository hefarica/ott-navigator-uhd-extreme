# PAGES_1761 — medición XML reproducible

Sesión: `rea0-20261211-ott33-1761`. APK de referencia declarado: `407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570`.
SHA256 del manifest: `435420701a0a3bd01d1b5c4e0f2d62ac922e1f3e76e082f7fe9b54b401242371`.

**Páginas de ajustes observadas: 2. Viewports/XML de ajustes: 2. Secciones observadas: 2 / 12 solicitadas.**
**Grupos de interacción por página, sumados: 20**.
**Claves: este informe no las mide.** El número procede exclusivamente de KEYS_1761.tsv y su extracción estática independiente.

## Método y alcance

Los contadores primarios son nodos del XML con `clickable=true`, `checkable=true` y su unión. Un nodo con ambos atributos cuenta una sola vez en la unión. Se incluyen controles deshabilitados si conservan esos atributos. Se excluyen nodos sin rectángulo válido, sin intersección de área positiva con el raster o con `visible-to-user=false` en ellos o un ancestro. La intersección no demuestra ausencia de oclusión ni funcionamiento.

Los grupos de interacción se informan aparte: se agrupa una fila clicable con su único descendiente interactivo checkable sin etiqueta propia. No se suman fila y checkbox como dos controles lógicos. Los demás nodos mantienen grupo propio. Cada grupo conserva los nodos que originaron la normalización en pages-metrics.json.

Esta medida bruta conserva clickable=true incluso en encabezados deshabilitados o capas click_catcher. No equivale a funciones del producto. SETTINGS_TREE_1761.md separa controles catalogados, menús/navegación, encabezados y contenedores mediante su revisión semántica documentada.

Entre viewports de una misma página se deduplican solamente identidades con resource-id, etiquetas y clase idénticos, no repetidas dentro de un viewport. Se prioriza title/preference_title/text1/field_title/bottom_sheet_item_text; summary/value/subtitle/text2/field_value y bottom_sheet_item_description no forman identidad cuando sus IDs distinguen valores/descripciones de etiquetas. Los valores completos se preservan. Los elementos anónimos o ambiguos mantienen cotas, sin forzar un total. Las páginas son rutas de navegación declaradas por `section/page_id`, respaldadas por XML; su jerarquía no puede descubrirse solo desde un XML. Se cuentan solo rutas con al menos un par PNG/XML cuyo hash se verificó. Setup se mantiene separado. Completar 12 nombres de sección no demuestra que se recorrieran todas las subpáginas.

Las filas settings requieren al menos un nodo visible cuyo paquete sea `studio.scillarium.ottnavigator`; una pantalla de otra app o del sistema sin el paquete objetivo produce error. Setup puede contener pantallas incidentales del sistema y no suma páginas de ajustes. Los paquetes observados se recalculan desde XML, aunque el manifest declare otros valores.

Cada XML de settings exige un recibo de dump a una ruta /sdcard/rea-<entero>.xml distinta: exit 0, unique_path=true y confirmación exacta de esa ruta en stdout, sin ERROR. Un exit 0 con XML anterior o salida de error no satisface el protocolo de captura aunque coincida su SHA256.

## Conteo por XML / viewport

Las rutas PNG/XML son relativas al directorio del manifest.

| ev_id | ámbito | sección | página | viewport | clicables | checkables | ambos | unión | grupos | unión del paquete app | XML | PNG |
|---|---|---|---|---:|---:|---:|---:|---:|---:|---:|---|---|
| REA1761-setup-03_original_inicio | setup | setup | original_inicio | 1 | 9 | 0 | 0 | 9 | 9 | 9 | setup/03_original_inicio.xml | setup/03_original_inicio.png |
| REA1761-setup-04_playlist | setup | setup | playlist | 1 | 5 | 0 | 0 | 5 | 5 | 5 | setup/04_playlist.xml | setup/04_playlist.png |
| REA1761-setup-05_playlist_es | setup | setup | playlist_es | 1 | 5 | 0 | 0 | 5 | 5 | 5 | setup/05_playlist_es.xml | setup/05_playlist_es.png |
| REA1761-proveedor-01_anadir | settings | proveedor | anadir | 1 | 13 | 0 | 0 | 13 | 13 | 13 | proveedor/01_anadir.xml | proveedor/01_anadir.png |
| REA1761-datos-del-proveedor-01_xtream_codes | settings | datos-del-proveedor | xtream_codes | 1 | 7 | 0 | 0 | 7 | 7 | 7 | datos-del-proveedor/01_xtream_codes.xml | datos-del-proveedor/01_xtream_codes.png |
| REA1761-setup-11_proveedores | setup | setup | proveedores | 1 | 12 | 0 | 0 | 12 | 12 | 12 | setup/11_proveedores.xml | setup/11_proveedores.png |

## Conteo por página

| ámbito | sección | página | viewports | grupos distintos | identidad sin resolver | evidencia |
|---|---|---|---:|---:|---:|---|
| setup | setup | original_inicio | 1 | 9 | 0 | REA1761-setup-03_original_inicio |
| setup | setup | playlist | 1 | 5 | 0 | REA1761-setup-04_playlist |
| setup | setup | playlist_es | 1 | 5 | 0 | REA1761-setup-05_playlist_es |
| settings | proveedor | anadir | 1 | 13 | 0 | REA1761-proveedor-01_anadir |
| settings | datos-del-proveedor | xtream_codes | 1 | 7 | 0 | REA1761-datos-del-proveedor-01_xtream_codes |
| setup | setup | proveedores | 1 | 12 | 0 | REA1761-setup-11_proveedores |

Ningún contador constituye prueba de efectos, reproducción, persistencia, login o certificación de un dispositivo. RUNTIME aquí significa presencia y estado observados en el XML del APK indicado.
