# PAGES_1761 — medición XML reproducible

**Corte provisional ampliado: 37 pares, 23 vistas de ajustes, 16 rutas (incluye índice). Dos de 12 secciones principales visitadas parcialmente; índice NO es tercera sección. 147 filas de presencia, 125 tipos genéricos pendientes de revisión. No son 147 funciones verificadas; cero correspondencias control-clave probadas.**

Sesión: `rea0-20261211-ott33-1761`. APK de referencia declarado: `407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570`.
SHA256 del manifest: `fa84cc7639304f380bd1c7d5810bb4ad8286a6127844a3b7a9ca8715dde16265`.

**Páginas de ajustes observadas: 16. Viewports/XML de ajustes: 23. Secciones principales visitadas parcialmente: 2 / 12; más índice.**
**Grupos de interacción por página, sumados: 160–174**; identidad entre viewports INDETERMINADA en las páginas señaladas.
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
| REA1761-preparacion-20_inicio | setup | preparacion | reanudacion | 1 | 13 | 0 | 0 | 13 | 13 | 13 | preparacion/20_inicio.xml | preparacion/20_inicio.png |
| REA1761-datos-del-proveedor-21_lista | settings | datos-del-proveedor | m3u | 1 | 4 | 0 | 0 | 4 | 4 | 4 | datos-del-proveedor/21_lista.xml | datos-del-proveedor/21_lista.png |
| REA1761-datos-del-proveedor-22_url_local | settings | datos-del-proveedor | m3u | 2 | 4 | 0 | 0 | 4 | 4 | 4 | datos-del-proveedor/22_url_local.xml | datos-del-proveedor/22_url_local.png |
| REA1761-preparacion-23_aplicar | setup | preparacion | importacion | 1 | 4 | 0 | 0 | 4 | 4 | 4 | preparacion/23_aplicar.xml | preparacion/23_aplicar.png |
| REA1761-datos-del-proveedor-24_confirmacion | settings | datos-del-proveedor | generico | 1 | 4 | 0 | 0 | 4 | 4 | 4 | datos-del-proveedor/24_confirmacion.xml | datos-del-proveedor/24_confirmacion.png |
| REA1761-preparacion-25_conectar | setup | preparacion | carga_local | 1 | 4 | 0 | 0 | 4 | 4 | 4 | preparacion/25_conectar.xml | preparacion/25_conectar.png |
| REA1761-preparacion-26_cerrar_importacion | setup | preparacion | inicio_con_lista | 1 | 6 | 0 | 0 | 6 | 6 | 6 | preparacion/26_cerrar_importacion.xml | preparacion/26_cerrar_importacion.png |
| REA1761-preparacion-27_inicio | setup | preparacion | inicio | 1 | 13 | 0 | 0 | 13 | 13 | 13 | preparacion/27_inicio.xml | preparacion/27_inicio.png |
| REA1761-indice-28_indice | settings | indice | ajustes | 1 | 17 | 0 | 0 | 17 | 17 | 17 | indice/28_indice.xml | indice/28_indice.png |
| REA1761-proveedor-29_proveedor | settings | proveedor | lista | 1 | 6 | 0 | 0 | 6 | 6 | 6 | proveedor/29_proveedor.xml | proveedor/29_proveedor.png |
| REA1761-proveedor-30_detalle | settings | proveedor | detalle | 1 | 8 | 0 | 0 | 8 | 8 | 8 | proveedor/30_detalle.xml | proveedor/30_detalle.png |
| REA1761-proveedor-31_propiedades | settings | proveedor | propiedades | 1 | 18 | 0 | 0 | 18 | 18 | 18 | proveedor/31_propiedades.xml | proveedor/31_propiedades.png |
| REA1761-proveedor-32_propiedades_vp02 | settings | proveedor | propiedades | 2 | 18 | 0 | 0 | 18 | 18 | 18 | proveedor/32_propiedades_vp02.xml | proveedor/32_propiedades_vp02.png |
| REA1761-proveedor-33_conexiones | settings | proveedor | conexiones_maximas | 1 | 21 | 0 | 0 | 21 | 21 | 21 | proveedor/33_conexiones.xml | proveedor/33_conexiones.png |
| REA1761-proveedor-34_conexiones_vp02 | settings | proveedor | conexiones_maximas | 2 | 21 | 0 | 0 | 21 | 21 | 21 | proveedor/34_conexiones_vp02.xml | proveedor/34_conexiones_vp02.png |
| REA1761-proveedor-35_cancelar_conexiones | settings | proveedor | propiedades | 3 | 18 | 0 | 0 | 18 | 18 | 18 | proveedor/35_cancelar_conexiones.xml | proveedor/35_cancelar_conexiones.png |
| REA1761-preparacion-36_retorno | setup | preparacion | retorno_ajustes | 1 | 13 | 0 | 0 | 13 | 13 | 13 | preparacion/36_retorno.xml | preparacion/36_retorno.png |
| REA1761-indice-37_indice | settings | indice | ajustes | 2 | 17 | 0 | 0 | 17 | 17 | 17 | indice/37_indice.xml | indice/37_indice.png |
| REA1761-datos-del-proveedor-38_datos | settings | datos-del-proveedor | ajustes | 1 | 7 | 0 | 0 | 7 | 7 | 7 | datos-del-proveedor/38_datos.xml | datos-del-proveedor/38_datos.png |
| REA1761-datos-del-proveedor-39_gestion | settings | datos-del-proveedor | gestion_canales | 1 | 7 | 0 | 0 | 7 | 7 | 7 | datos-del-proveedor/39_gestion.xml | datos-del-proveedor/39_gestion.png |
| REA1761-datos-del-proveedor-40_categorias | settings | datos-del-proveedor | categorias | 1 | 5 | 0 | 0 | 5 | 5 | 5 | datos-del-proveedor/40_categorias.xml | datos-del-proveedor/40_categorias.png |
| REA1761-preparacion-41_volver | setup | preparacion | navegacion | 1 | 7 | 0 | 0 | 7 | 7 | 7 | preparacion/41_volver.xml | preparacion/41_volver.png |
| REA1761-datos-del-proveedor-42_canales | settings | datos-del-proveedor | canales | 1 | 8 | 0 | 0 | 8 | 8 | 8 | datos-del-proveedor/42_canales.xml | datos-del-proveedor/42_canales.png |
| REA1761-datos-del-proveedor-43_volver_datos | settings | datos-del-proveedor | ajustes | 2 | 7 | 0 | 0 | 7 | 7 | 7 | datos-del-proveedor/43_volver_datos.xml | datos-del-proveedor/43_volver_datos.png |
| REA1761-datos-del-proveedor-44_actualizacion | settings | datos-del-proveedor | actualizacion | 1 | 14 | 0 | 0 | 14 | 14 | 14 | datos-del-proveedor/44_actualizacion.xml | datos-del-proveedor/44_actualizacion.png |
| REA1761-datos-del-proveedor-45_actualizacion_vp02 | settings | datos-del-proveedor | actualizacion | 2 | 14 | 0 | 0 | 14 | 14 | 14 | datos-del-proveedor/45_actualizacion_vp02.xml | datos-del-proveedor/45_actualizacion_vp02.png |
| REA1761-preparacion-46_volver | setup | preparacion | navegacion | 2 | 7 | 0 | 0 | 7 | 7 | 7 | preparacion/46_volver.xml | preparacion/46_volver.png |
| REA1761-datos-del-proveedor-47_procesamiento | settings | datos-del-proveedor | procesamiento | 1 | 12 | 0 | 0 | 12 | 12 | 12 | datos-del-proveedor/47_procesamiento.xml | datos-del-proveedor/47_procesamiento.png |
| REA1761-preparacion-48_volver | setup | preparacion | navegacion | 3 | 7 | 0 | 0 | 7 | 7 | 7 | preparacion/48_volver.xml | preparacion/48_volver.png |
| REA1761-datos-del-proveedor-49_red | settings | datos-del-proveedor | red | 1 | 6 | 0 | 0 | 6 | 6 | 6 | datos-del-proveedor/49_red.xml | datos-del-proveedor/49_red.png |
| REA1761-preparacion-50_volver_indice | setup | preparacion | navegacion | 4 | 17 | 0 | 0 | 17 | 17 | 17 | preparacion/50_volver_indice.xml | preparacion/50_volver_indice.png |

## Conteo por página

| ámbito | sección | página | viewports | grupos distintos | identidad sin resolver | evidencia |
|---|---|---|---:|---:|---:|---|
| setup | setup | original_inicio | 1 | 9 | 0 | REA1761-setup-03_original_inicio |
| setup | setup | playlist | 1 | 5 | 0 | REA1761-setup-04_playlist |
| setup | setup | playlist_es | 1 | 5 | 0 | REA1761-setup-05_playlist_es |
| settings | proveedor | anadir | 1 | 13 | 0 | REA1761-proveedor-01_anadir |
| settings | datos-del-proveedor | xtream_codes | 1 | 7 | 0 | REA1761-datos-del-proveedor-01_xtream_codes |
| setup | setup | proveedores | 1 | 12 | 0 | REA1761-setup-11_proveedores |
| setup | preparacion | reanudacion | 1 | 13 | 0 | REA1761-preparacion-20_inicio |
| settings | datos-del-proveedor | m3u | 2 | 4–6 (INDETERMINADO) | 3 | REA1761-datos-del-proveedor-21_lista, REA1761-datos-del-proveedor-22_url_local |
| setup | preparacion | importacion | 1 | 4 | 0 | REA1761-preparacion-23_aplicar |
| settings | datos-del-proveedor | generico | 1 | 4 | 0 | REA1761-datos-del-proveedor-24_confirmacion |
| setup | preparacion | carga_local | 1 | 4 | 0 | REA1761-preparacion-25_conectar |
| setup | preparacion | inicio_con_lista | 1 | 6 | 0 | REA1761-preparacion-26_cerrar_importacion |
| setup | preparacion | inicio | 1 | 13 | 0 | REA1761-preparacion-27_inicio |
| settings | indice | ajustes | 2 | 17–19 (INDETERMINADO) | 4 | REA1761-indice-28_indice, REA1761-indice-37_indice |
| settings | proveedor | lista | 1 | 6 | 0 | REA1761-proveedor-29_proveedor |
| settings | proveedor | detalle | 1 | 8 | 0 | REA1761-proveedor-30_detalle |
| settings | proveedor | propiedades | 3 | 21–25 (INDETERMINADO) | 4 | REA1761-proveedor-31_propiedades, REA1761-proveedor-32_propiedades_vp02, REA1761-proveedor-35_cancelar_conexiones |
| settings | proveedor | conexiones_maximas | 2 | 21–23 (INDETERMINADO) | 2 | REA1761-proveedor-33_conexiones, REA1761-proveedor-34_conexiones_vp02 |
| setup | preparacion | retorno_ajustes | 1 | 13 | 0 | REA1761-preparacion-36_retorno |
| settings | datos-del-proveedor | ajustes | 2 | 7–9 (INDETERMINADO) | 4 | REA1761-datos-del-proveedor-38_datos, REA1761-datos-del-proveedor-43_volver_datos |
| settings | datos-del-proveedor | gestion_canales | 1 | 7 | 0 | REA1761-datos-del-proveedor-39_gestion |
| settings | datos-del-proveedor | categorias | 1 | 5 | 0 | REA1761-datos-del-proveedor-40_categorias |
| setup | preparacion | navegacion | 4 | 26–33 (INDETERMINADO) | 7 | REA1761-preparacion-41_volver, REA1761-preparacion-46_volver, REA1761-preparacion-48_volver, REA1761-preparacion-50_volver_indice |
| settings | datos-del-proveedor | canales | 1 | 8 | 0 | REA1761-datos-del-proveedor-42_canales |
| settings | datos-del-proveedor | actualizacion | 2 | 14–16 (INDETERMINADO) | 4 | REA1761-datos-del-proveedor-44_actualizacion, REA1761-datos-del-proveedor-45_actualizacion_vp02 |
| settings | datos-del-proveedor | procesamiento | 1 | 12 | 0 | REA1761-datos-del-proveedor-47_procesamiento |
| settings | datos-del-proveedor | red | 1 | 6 | 0 | REA1761-datos-del-proveedor-49_red |

Ningún contador constituye prueba de efectos, reproducción, persistencia, login o certificación de un dispositivo. RUNTIME aquí significa presencia y estado observados en el XML del APK indicado.
