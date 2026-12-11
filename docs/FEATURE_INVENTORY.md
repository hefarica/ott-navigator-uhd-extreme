# FEATURE_INVENTORY — APK oficial 1.7.6.1

**Corte provisional ampliado: 37 pares, 23 vistas de ajustes, 16 rutas (incluye índice). Dos de 12 secciones principales visitadas parcialmente; índice NO es tercera sección. 147 filas de presencia, 125 tipos genéricos pendientes de revisión. No son 147 funciones verificadas; cero correspondencias control-clave probadas.**

APK 1.7.6.1 · SHA256 `407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570` · sesión `rea0-20261211-ott33-1761`.

**REA-0 OPEN. Inventario limitado a las páginas realmente capturadas.** No acredita reproducción, persistencia ni certificación de dispositivos.

## Tres contadores separados

| medida | resultado | alcance |
|---|---|---|
| Páginas | 16 | 3 rutas de sección con evidencia parcial; 23 viewports. Cobertura completa de las 12 secciones no acreditada |
| Controles visibles catalogados | 147 filas: 137 controles/acciones + 10 menús/navegación | 16 identidades ambiguas; filas no equivalen a funciones globales distintas. Encabezados/contenedores separados |
| Nodos con flags interactivos (medida bruta) | 160–174 grupos; 256 observaciones | Incluye clickable en encabezados deshabilitados y capas de captura; se conserva sin alterar el XML. Cotas por scroll en PAGES_1761.md |
| Claves | 285 entradas; 285 cadenas distintas | Extracción estática de KEYS_1761.tsv; no es conteo de controles |

**Valor observado no garantiza default.** Los defaults y efectos permanecen UNKNOWN. Checked, texto de EditText y summary/value/subtitle son valores observados en XML. No se deducen valores de fábrica a partir de una instalación o captura.

RUNTIME+STATIC significa coincidencia exacta de texto (Unicode NFC) con una etiqueta del APK; no prueba la relación con una clave de preferencias. Todos los controles sin mapeo demostrado quedan SIN_CLAVE. INTERNA significa sin control asociado dentro del alcance capturado; no afirma ausencia de UI fuera de ese alcance.

La clasificación por geometría se señala como heurística. Las filas clicables genéricas conservan tipo UNKNOWN hasta revisar si son menús o ajustes. Un menu_item_holder deshabilitado con bottom_sheet_subtitle_text y sin hijos interactivos es encabezado; el enabled=true del texto hijo no lo convierte en función. No se propaga enabled del padre globalmente a todos los hijos. Encabezados, textos y contenedores se documentan sin sumarlos como funciones. Rutas PNG/XML relativas a docs/pages/1761/.

## Contrato histórico preservado

FeatureInventoryTest y FeatureInventory.kt conservan sus 14 pruebas sobre el prototipo: 5 pantallas, 14 secciones, 70 filas y 63 settings. No consumen este Markdown ni los nuevos XML. Esta tabla es un alcance distinto y no modifica ese contrato.

## Controles y acciones observados

| ID | sección / página | control | tipo / base | estado | clave | efecto | ev_id | test ejecutable |
|---|---|---|---|---|---|---|---|---|
| REA1761-14f460063fd4 | proveedor / anadir | Cargar una copia de seguridad de la configuración hecha previamente | UNKNOWN / REVISION_EXPLICITA | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-01_anadir | test_REA1761_14f460063fd4 |
| REA1761-56dd77e0f871 | proveedor / anadir | Lista de reproducción desde archivo | UNKNOWN / REVISION_EXPLICITA | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-01_anadir | test_REA1761_56dd77e0f871 |
| REA1761-2f42c614d2e8 | datos-del-proveedor / xtream_codes | Dirección URL | UNKNOWN / REVISION_EXPLICITA | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-01_xtream_codes | test_REA1761_2f42c614d2e8 |
| REA1761-17825cdc443c | datos-del-proveedor / xtream_codes | Usuario | UNKNOWN / REVISION_EXPLICITA | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-01_xtream_codes | test_REA1761_17825cdc443c |
| REA1761-3e25f6c1cf7e | datos-del-proveedor / xtream_codes | Contraseña | UNKNOWN / REVISION_EXPLICITA | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-01_xtream_codes | test_REA1761_3e25f6c1cf7e |
| REA1761-ebf4bf7f3f35 | datos-del-proveedor / xtream_codes | API version | UNKNOWN / REVISION_EXPLICITA | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-01_xtream_codes | test_REA1761_ebf4bf7f3f35 |
| REA1761-cc47219df45f | datos-del-proveedor / xtream_codes | Conectar | BUTTON / REVISION_EXPLICITA | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-01_xtream_codes | test_REA1761_cc47219df45f |
| REA1761-43ab6252e4bf | datos-del-proveedor / m3u | SIN_ETIQUETA | TEXT_INPUT / XML | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-21_lista | test_REA1761_43ab6252e4bf |
| REA1761-974e61619fd4 | datos-del-proveedor / m3u | APLICAR | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-21_lista, REA1761-datos-del-proveedor-22_url_local | test_REA1761_974e61619fd4 |
| REA1761-169267b6da5e | datos-del-proveedor / m3u | VOLVER | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-21_lista, REA1761-datos-del-proveedor-22_url_local | test_REA1761_169267b6da5e |
| REA1761-476f1ae1c7c0 | datos-del-proveedor / m3u | SIN_ETIQUETA | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-21_lista | test_REA1761_476f1ae1c7c0 |
| REA1761-f02aeb2cf216 | datos-del-proveedor / m3u | http://10.0.2.2:18761/v3-20261211T230000Z/rea0-v2.m3u | TEXT_INPUT / XML | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-22_url_local | test_REA1761_f02aeb2cf216 |
| REA1761-b1ac7d001c2a | datos-del-proveedor / m3u | SIN_ETIQUETA | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-22_url_local | test_REA1761_b1ac7d001c2a |
| REA1761-0f3bce76110d | datos-del-proveedor / generico | Dirección URL | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-24_confirmacion | test_REA1761_0f3bce76110d |
| REA1761-6d2db1cc185b | datos-del-proveedor / generico | Conectar | BUTTON / XML_TIPO_ACCION_DESCONOCIDA | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-24_confirmacion | test_REA1761_6d2db1cc185b |
| REA1761-126dc59e281c | datos-del-proveedor / generico | Volver | BUTTON / XML_TIPO_ACCION_DESCONOCIDA | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-24_confirmacion | test_REA1761_126dc59e281c |
| REA1761-f7e900d92da1 | datos-del-proveedor / generico | Ayuda | BUTTON / XML_TIPO_ACCION_DESCONOCIDA | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-24_confirmacion | test_REA1761_f7e900d92da1 |
| REA1761-ee52ae8d556b | indice / ajustes | Ajustes | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-indice-28_indice, REA1761-indice-37_indice | test_REA1761_ee52ae8d556b |
| REA1761-a679914fd39f | indice / ajustes | SIN_ETIQUETA | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-indice-28_indice | test_REA1761_a679914fd39f |
| REA1761-c2cc34a0b17b | indice / ajustes | Proveedor | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-indice-28_indice, REA1761-indice-37_indice | test_REA1761_c2cc34a0b17b |
| REA1761-e499a7421123 | indice / ajustes | Datos del proveedor | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-indice-28_indice, REA1761-indice-37_indice | test_REA1761_e499a7421123 |
| REA1761-e9fef0805dfd | indice / ajustes | Pantalla principal | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-indice-28_indice, REA1761-indice-37_indice | test_REA1761_e9fef0805dfd |
| REA1761-edc46e554bbe | indice / ajustes | Estilo visual | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-indice-28_indice, REA1761-indice-37_indice | test_REA1761_edc46e554bbe |
| REA1761-0ec1a0fd389e | indice / ajustes | Ajustes de listas | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-indice-28_indice, REA1761-indice-37_indice | test_REA1761_0ec1a0fd389e |
| REA1761-e7d08d1502f0 | indice / ajustes | Reproductor | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-indice-28_indice, REA1761-indice-37_indice | test_REA1761_e7d08d1502f0 |
| REA1761-d4ca964748ef | indice / ajustes | Controles | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-indice-28_indice, REA1761-indice-37_indice | test_REA1761_d4ca964748ef |
| REA1761-636180503be9 | indice / ajustes | Tele-guía EPG | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-indice-28_indice, REA1761-indice-37_indice | test_REA1761_636180503be9 |
| REA1761-3d7be6ee1676 | indice / ajustes | Biblioteca multimedia | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-indice-28_indice, REA1761-indice-37_indice | test_REA1761_3d7be6ee1676 |
| REA1761-ca78e0998def | indice / ajustes | Grabaciones | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-indice-28_indice, REA1761-indice-37_indice | test_REA1761_ca78e0998def |
| REA1761-d56d108221dc | indice / ajustes | Acceso y control parental | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-indice-28_indice, REA1761-indice-37_indice | test_REA1761_d56d108221dc |
| REA1761-b50232f30b76 | indice / ajustes | General | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-indice-28_indice, REA1761-indice-37_indice | test_REA1761_b50232f30b76 |
| REA1761-b97f32ec5a18 | indice / ajustes | Premium | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-indice-28_indice, REA1761-indice-37_indice | test_REA1761_b97f32ec5a18 |
| REA1761-a816ed6aed00 | indice / ajustes | Acerca de la aplicación | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-indice-28_indice, REA1761-indice-37_indice | test_REA1761_a816ed6aed00 |
| REA1761-7e91ef967755 | proveedor / lista | SIN_ETIQUETA | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-29_proveedor | test_REA1761_7e91ef967755 |
| REA1761-eda5911131ec | proveedor / lista | SIN_ETIQUETA | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-29_proveedor | test_REA1761_eda5911131ec |
| REA1761-2839474998dd | proveedor / lista | SIN_ETIQUETA | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-29_proveedor | test_REA1761_2839474998dd |
| REA1761-d7600aa4b438 | proveedor / lista | SIN_ETIQUETA | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-29_proveedor | test_REA1761_d7600aa4b438 |
| REA1761-830d13ba2090 | proveedor / lista | Añadir proveedor | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-29_proveedor | test_REA1761_830d13ba2090 |
| REA1761-a6e8439ed129 | proveedor / lista | 1 10.0.2.2 | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-29_proveedor | test_REA1761_a6e8439ed129 |
| REA1761-52d6b9d8e7fe | proveedor / detalle | Editar | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-30_detalle | test_REA1761_52d6b9d8e7fe |
| REA1761-e1ff923b2b44 | proveedor / detalle | Propiedades del proveedor | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-30_detalle | test_REA1761_e1ff923b2b44 |
| REA1761-86987c86f00f | proveedor / detalle | Renombrar | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-30_detalle | test_REA1761_86987c86f00f |
| REA1761-258b001084f0 | proveedor / detalle | Recargar datos | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-30_detalle | test_REA1761_258b001084f0 |
| REA1761-83d2dba7c4ff | proveedor / detalle | Desactivar | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-30_detalle | test_REA1761_83d2dba7c4ff |
| REA1761-5c5dc9617b81 | proveedor / detalle | Eliminar | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-30_detalle | test_REA1761_5c5dc9617b81 |
| REA1761-7728baeee274 | proveedor / detalle | 1 10.0.2.2 | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-30_detalle | test_REA1761_7728baeee274 |
| REA1761-11dd46e6011d | proveedor / propiedades | Propiedades del proveedor | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-31_propiedades, REA1761-proveedor-32_propiedades_vp02, REA1761-proveedor-35_cancelar_conexiones | test_REA1761_11dd46e6011d |
| REA1761-3feec2505dae | proveedor / propiedades | Ajustes de códecs | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-31_propiedades, REA1761-proveedor-35_cancelar_conexiones | test_REA1761_3feec2505dae |
| REA1761-8d745b3e5863 | proveedor / propiedades | No mostrar el estado de caducidad | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-31_propiedades, REA1761-proveedor-35_cancelar_conexiones | test_REA1761_8d745b3e5863 |
| REA1761-dd26218c26b7 | proveedor / propiedades | Actualizar solo manualmente | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-31_propiedades, REA1761-proveedor-35_cancelar_conexiones | test_REA1761_dd26218c26b7 |
| REA1761-eb974c9f8cc2 | proveedor / propiedades | Recargar datos (Proveedor - Todos los canales) | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-31_propiedades, REA1761-proveedor-35_cancelar_conexiones | test_REA1761_eb974c9f8cc2 |
| REA1761-9fb2561b4116 | proveedor / propiedades | No se permite editar este elemento | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-31_propiedades, REA1761-proveedor-32_propiedades_vp02, REA1761-proveedor-35_cancelar_conexiones | test_REA1761_9fb2561b4116 |
| REA1761-0f904846572a | proveedor / propiedades | Emisión en directo | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-31_propiedades, REA1761-proveedor-32_propiedades_vp02, REA1761-proveedor-35_cancelar_conexiones | test_REA1761_0f904846572a |
| REA1761-7cce2994da96 | proveedor / propiedades | Eliminar algunas categorías de los datos del proveedor (Emisión en directo) | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-31_propiedades, REA1761-proveedor-32_propiedades_vp02, REA1761-proveedor-35_cancelar_conexiones | test_REA1761_7cce2994da96 |
| REA1761-21faa7c2ec22 | proveedor / propiedades | Renombrar categorías de los datos del proveedor (Emisión en directo) | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-31_propiedades, REA1761-proveedor-32_propiedades_vp02, REA1761-proveedor-35_cancelar_conexiones | test_REA1761_21faa7c2ec22 |
| REA1761-18531dfd2ac6 | proveedor / propiedades | Biblioteca multimedia | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-31_propiedades, REA1761-proveedor-32_propiedades_vp02, REA1761-proveedor-35_cancelar_conexiones | test_REA1761_18531dfd2ac6 |
| REA1761-e849cb8a46e0 | proveedor / propiedades | Catchup days | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-31_propiedades, REA1761-proveedor-32_propiedades_vp02, REA1761-proveedor-35_cancelar_conexiones | test_REA1761_e849cb8a46e0 |
| REA1761-96be139b7c85 | proveedor / propiedades | Catchup type | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-31_propiedades, REA1761-proveedor-32_propiedades_vp02, REA1761-proveedor-35_cancelar_conexiones | test_REA1761_96be139b7c85 |
| REA1761-9f3126c14b45 | proveedor / propiedades | HTTP User Agent (API) | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-31_propiedades, REA1761-proveedor-35_cancelar_conexiones | test_REA1761_9f3126c14b45 |
| REA1761-e6481002fdfb | proveedor / propiedades | Esta función requiere premium | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-32_propiedades_vp02 | test_REA1761_e6481002fdfb |
| REA1761-c9354a918742 | proveedor / propiedades | HTTP User Agent (API) | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-32_propiedades_vp02 | test_REA1761_c9354a918742 |
| REA1761-0c074c76ef58 | proveedor / propiedades | HTTP User Agent (Content) | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-32_propiedades_vp02 | test_REA1761_0c074c76ef58 |
| REA1761-bff739d6a516 | proveedor / propiedades | HTTP Referer | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-32_propiedades_vp02 | test_REA1761_bff739d6a516 |
| REA1761-6fc83d78d9a5 | proveedor / propiedades | Conexiones máximas permitidas | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-32_propiedades_vp02 | test_REA1761_6fc83d78d9a5 |
| REA1761-e1317dd1e66e | proveedor / conexiones_maximas | 1 | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-33_conexiones | test_REA1761_e1317dd1e66e |
| REA1761-6822d6dd1b11 | proveedor / conexiones_maximas | 2 | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-33_conexiones, REA1761-proveedor-34_conexiones_vp02 | test_REA1761_6822d6dd1b11 |
| REA1761-e3d09a8f0d96 | proveedor / conexiones_maximas | 3 | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-33_conexiones, REA1761-proveedor-34_conexiones_vp02 | test_REA1761_e3d09a8f0d96 |
| REA1761-8660eb42e15d | proveedor / conexiones_maximas | 4 | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-33_conexiones, REA1761-proveedor-34_conexiones_vp02 | test_REA1761_8660eb42e15d |
| REA1761-24f076576884 | proveedor / conexiones_maximas | 5 | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-33_conexiones, REA1761-proveedor-34_conexiones_vp02 | test_REA1761_24f076576884 |
| REA1761-4fffb3365c26 | proveedor / conexiones_maximas | 6 | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-33_conexiones, REA1761-proveedor-34_conexiones_vp02 | test_REA1761_4fffb3365c26 |
| REA1761-a8bb918710f1 | proveedor / conexiones_maximas | 7 | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-33_conexiones, REA1761-proveedor-34_conexiones_vp02 | test_REA1761_a8bb918710f1 |
| REA1761-9e6f31cc3560 | proveedor / conexiones_maximas | 8 | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-33_conexiones, REA1761-proveedor-34_conexiones_vp02 | test_REA1761_9e6f31cc3560 |
| REA1761-92f8f2d80566 | proveedor / conexiones_maximas | 9 | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-33_conexiones, REA1761-proveedor-34_conexiones_vp02 | test_REA1761_92f8f2d80566 |
| REA1761-f776a330f81f | proveedor / conexiones_maximas | 10 | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-33_conexiones, REA1761-proveedor-34_conexiones_vp02 | test_REA1761_f776a330f81f |
| REA1761-d8a335a8e398 | proveedor / conexiones_maximas | 11 | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-33_conexiones, REA1761-proveedor-34_conexiones_vp02 | test_REA1761_d8a335a8e398 |
| REA1761-9d360e5608ac | proveedor / conexiones_maximas | 12 | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-33_conexiones, REA1761-proveedor-34_conexiones_vp02 | test_REA1761_9d360e5608ac |
| REA1761-85117cfb9325 | proveedor / conexiones_maximas | 13 | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-33_conexiones, REA1761-proveedor-34_conexiones_vp02 | test_REA1761_85117cfb9325 |
| REA1761-3552e0a5cfd6 | proveedor / conexiones_maximas | 14 | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-33_conexiones, REA1761-proveedor-34_conexiones_vp02 | test_REA1761_3552e0a5cfd6 |
| REA1761-592e0b5b3fd0 | proveedor / conexiones_maximas | 15 | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-33_conexiones, REA1761-proveedor-34_conexiones_vp02 | test_REA1761_592e0b5b3fd0 |
| REA1761-779ff28adc29 | proveedor / conexiones_maximas | 16 | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-33_conexiones, REA1761-proveedor-34_conexiones_vp02 | test_REA1761_779ff28adc29 |
| REA1761-8bc6fed699d1 | proveedor / conexiones_maximas | 17 | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-33_conexiones, REA1761-proveedor-34_conexiones_vp02 | test_REA1761_8bc6fed699d1 |
| REA1761-496100203484 | proveedor / conexiones_maximas | 18 | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-33_conexiones, REA1761-proveedor-34_conexiones_vp02 | test_REA1761_496100203484 |
| REA1761-ca7573e62363 | proveedor / conexiones_maximas | 19 | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-33_conexiones, REA1761-proveedor-34_conexiones_vp02 | test_REA1761_ca7573e62363 |
| REA1761-ac0bcee8332d | proveedor / conexiones_maximas | Conexiones máximas permitidas | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-33_conexiones, REA1761-proveedor-34_conexiones_vp02 | test_REA1761_ac0bcee8332d |
| REA1761-dec974842109 | proveedor / conexiones_maximas | 20 | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-34_conexiones_vp02 | test_REA1761_dec974842109 |
| REA1761-47a503275d99 | indice / ajustes | SIN_ETIQUETA | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-indice-37_indice | test_REA1761_47a503275d99 |
| REA1761-327415ccd676 | datos-del-proveedor / ajustes | Datos del proveedor | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-38_datos, REA1761-datos-del-proveedor-43_volver_datos | test_REA1761_327415ccd676 |
| REA1761-592427c84fb4 | datos-del-proveedor / ajustes | SIN_ETIQUETA | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-38_datos | test_REA1761_592427c84fb4 |
| REA1761-9235031b4763 | datos-del-proveedor / ajustes | Gestionar canales | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-38_datos, REA1761-datos-del-proveedor-43_volver_datos | test_REA1761_9235031b4763 |
| REA1761-ff8fc24df020 | datos-del-proveedor / ajustes | Actualización de listas | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-38_datos, REA1761-datos-del-proveedor-43_volver_datos | test_REA1761_ff8fc24df020 |
| REA1761-7c6ae324fee6 | datos-del-proveedor / ajustes | Procesamiento de canales | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-38_datos, REA1761-datos-del-proveedor-43_volver_datos | test_REA1761_7c6ae324fee6 |
| REA1761-2b88dd7edc45 | datos-del-proveedor / ajustes | Red | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-38_datos, REA1761-datos-del-proveedor-43_volver_datos | test_REA1761_2b88dd7edc45 |
| REA1761-01deb71ad74b | datos-del-proveedor / gestion_canales | Categorías | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-39_gestion | test_REA1761_01deb71ad74b |
| REA1761-507604976053 | datos-del-proveedor / gestion_canales | Canales | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-39_gestion | test_REA1761_507604976053 |
| REA1761-6df7b75816f5 | datos-del-proveedor / gestion_canales | Eliminar datos que no se usan actualmente | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-39_gestion | test_REA1761_6df7b75816f5 |
| REA1761-51db554683c8 | datos-del-proveedor / gestion_canales | Restaurar al estado original (Todos los canales) | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-39_gestion | test_REA1761_51db554683c8 |
| REA1761-95928f6889fc | datos-del-proveedor / gestion_canales | Gestionar canales | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-39_gestion | test_REA1761_95928f6889fc |
| REA1761-764457eb92c0 | datos-del-proveedor / categorias | Todo | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-40_categorias | test_REA1761_764457eb92c0 |
| REA1761-1680ba4616b6 | datos-del-proveedor / categorias | Mostrar en las listas | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-40_categorias | test_REA1761_1680ba4616b6 |
| REA1761-043ee9d45365 | datos-del-proveedor / categorias | Filtros: oculto | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-40_categorias | test_REA1761_043ee9d45365 |
| REA1761-54c82fa78c98 | datos-del-proveedor / categorias | Categorías | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-40_categorias | test_REA1761_54c82fa78c98 |
| REA1761-03841243660c | datos-del-proveedor / canales | Todos los canales | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-42_canales | test_REA1761_03841243660c |
| REA1761-8ae85306c753 | datos-del-proveedor / canales | Filtrar por categorías | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-42_canales | test_REA1761_8ae85306c753 |
| REA1761-4787594e9fed | datos-del-proveedor / canales | Mostrar en las listas | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-42_canales | test_REA1761_4787594e9fed |
| REA1761-bae2e961ef4e | datos-del-proveedor / canales | Filtros: oculto | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-42_canales | test_REA1761_bae2e961ef4e |
| REA1761-67b53ce102fd | datos-del-proveedor / canales | Filtros: acceso restringido | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-42_canales | test_REA1761_67b53ce102fd |
| REA1761-a41d00caaefe | datos-del-proveedor / canales | Favoritos | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-42_canales | test_REA1761_a41d00caaefe |
| REA1761-bff8c83e6682 | datos-del-proveedor / canales | Canales | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-42_canales | test_REA1761_bff8c83e6682 |
| REA1761-9c876aa134c2 | datos-del-proveedor / ajustes | SIN_ETIQUETA | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-43_volver_datos | test_REA1761_9c876aa134c2 |
| REA1761-89babc6454f5 | datos-del-proveedor / actualizacion | Datos del proveedor | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-44_actualizacion, REA1761-datos-del-proveedor-45_actualizacion_vp02 | test_REA1761_89babc6454f5 |
| REA1761-8117c504b75b | datos-del-proveedor / actualizacion | SIN_ETIQUETA | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-44_actualizacion | test_REA1761_8117c504b75b |
| REA1761-d67b2b706ec9 | datos-del-proveedor / actualizacion | Lista de canales: actualizar cada | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-44_actualizacion, REA1761-datos-del-proveedor-45_actualizacion_vp02 | test_REA1761_d67b2b706ec9 |
| REA1761-4e758e1e1387 | datos-del-proveedor / actualizacion | EPG: actualizar cada | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-44_actualizacion, REA1761-datos-del-proveedor-45_actualizacion_vp02 | test_REA1761_4e758e1e1387 |
| REA1761-9cbfbdaabad0 | datos-del-proveedor / actualizacion | Biblioteca multimedia: actualizar cada | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-44_actualizacion, REA1761-datos-del-proveedor-45_actualizacion_vp02 | test_REA1761_9cbfbdaabad0 |
| REA1761-6bfe97c98721 | datos-del-proveedor / actualizacion | Listas de canales | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-44_actualizacion, REA1761-datos-del-proveedor-45_actualizacion_vp02 | test_REA1761_6bfe97c98721 |
| REA1761-97c1664df658 | datos-del-proveedor / actualizacion | Tele-guía EPG | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-44_actualizacion, REA1761-datos-del-proveedor-45_actualizacion_vp02 | test_REA1761_97c1664df658 |
| REA1761-5518f0dcee21 | datos-del-proveedor / actualizacion | Biblioteca multimedia | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-44_actualizacion, REA1761-datos-del-proveedor-45_actualizacion_vp02 | test_REA1761_5518f0dcee21 |
| REA1761-98bb5039b24c | datos-del-proveedor / actualizacion | Verificar la disponibilidad de la red antes de actualizar datos de los proveedores | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-44_actualizacion, REA1761-datos-del-proveedor-45_actualizacion_vp02 | test_REA1761_98bb5039b24c |
| REA1761-bb8258c2a473 | datos-del-proveedor / actualizacion | Esperar a que la conexión de red esté activa | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-44_actualizacion, REA1761-datos-del-proveedor-45_actualizacion_vp02 | test_REA1761_bb8258c2a473 |
| REA1761-14c36c48003b | datos-del-proveedor / actualizacion | La aplicación debe asegurarse de que la VPN configurada en el sistema esté conectada al iniciarse | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-44_actualizacion, REA1761-datos-del-proveedor-45_actualizacion_vp02 | test_REA1761_14c36c48003b |
| REA1761-dbbf725edf79 | datos-del-proveedor / actualizacion | SIN_ETIQUETA | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-45_actualizacion_vp02 | test_REA1761_dbbf725edf79 |
| REA1761-3ff8d1412a5f | datos-del-proveedor / procesamiento | Eliminar canales SD | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-47_procesamiento | test_REA1761_3ff8d1412a5f |
| REA1761-32050b9a1afd | datos-del-proveedor / procesamiento | Eliminar canales SD si se detecta mayor calidad | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-47_procesamiento | test_REA1761_32050b9a1afd |
| REA1761-78a0eef118f8 | datos-del-proveedor / procesamiento | Eliminar canales de otra zona horaria | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-47_procesamiento | test_REA1761_78a0eef118f8 |
| REA1761-ae1aee9a3717 | datos-del-proveedor / procesamiento | Ocultar canales de eventos vacíos | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-47_procesamiento | test_REA1761_ae1aee9a3717 |
| REA1761-a9b608c3e724 | datos-del-proveedor / procesamiento | Eliminar canales duplicados (con el mismo nombre) | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-47_procesamiento | test_REA1761_a9b608c3e724 |
| REA1761-3eb9022d2132 | datos-del-proveedor / procesamiento | Eliminar canales cuyo nombre empiece o termine por | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-47_procesamiento | test_REA1761_3eb9022d2132 |
| REA1761-573e48e6bc99 | datos-del-proveedor / procesamiento | Renombrar canales por el inicio o el final del nombre | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-47_procesamiento | test_REA1761_573e48e6bc99 |
| REA1761-73192a9dd993 | datos-del-proveedor / procesamiento | Eliminar el país del nombre del canal | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-47_procesamiento | test_REA1761_73192a9dd993 |
| REA1761-6e2da9f2933f | datos-del-proveedor / procesamiento | Canales duplicados | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-47_procesamiento | test_REA1761_6e2da9f2933f |
| REA1761-1423f0e701a6 | datos-del-proveedor / procesamiento | Datos del proveedor | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-47_procesamiento | test_REA1761_1423f0e701a6 |
| REA1761-62b5d7aaaa9e | datos-del-proveedor / procesamiento | SIN_ETIQUETA | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-47_procesamiento | test_REA1761_62b5d7aaaa9e |
| REA1761-6116573a4267 | datos-del-proveedor / red | HTTP User-Agent | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-49_red | test_REA1761_6116573a4267 |
| REA1761-46e4c66e770e | datos-del-proveedor / red | Servidor proxy | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-49_red | test_REA1761_46e4c66e770e |
| REA1761-3f2c15d40137 | datos-del-proveedor / red | Usar DNS sobre HTTPS | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-49_red | test_REA1761_3f2c15d40137 |
| REA1761-c831d610abb5 | datos-del-proveedor / red | Datos del proveedor | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-49_red | test_REA1761_c831d610abb5 |
| REA1761-b596c14ec94b | datos-del-proveedor / red | SIN_ETIQUETA | UNKNOWN / TIPO_UNKNOWN | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-49_red | test_REA1761_b596c14ec94b |

## Menús y navegación — separados del conteo funcional

| ID | sección / página | control | tipo / base | estado | clave | efecto | ev_id | test ejecutable |
|---|---|---|---|---|---|---|---|---|
| REA1761-b93481510b65 | proveedor / anadir | Añadir proveedor | UNKNOWN / REVISION_EXPLICITA | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-01_anadir | test_REA1761_b93481510b65 |
| REA1761-fdca1c57b9c7 | proveedor / anadir | Lista de reproducción | UNKNOWN / REVISION_EXPLICITA | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-01_anadir | test_REA1761_fdca1c57b9c7 |
| REA1761-eaff38acea26 | proveedor / anadir | Xtream Codes | UNKNOWN / REVISION_EXPLICITA | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-01_anadir | test_REA1761_eaff38acea26 |
| REA1761-eabb9028ec29 | proveedor / anadir | MAC Portal | UNKNOWN / REVISION_EXPLICITA | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-01_anadir | test_REA1761_eabb9028ec29 |
| REA1761-9dd562f4f785 | proveedor / anadir | Stalker Portal | UNKNOWN / REVISION_EXPLICITA | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-01_anadir | test_REA1761_9dd562f4f785 |
| REA1761-edba8112da9c | proveedor / anadir | Plantillas comunes cercanas (idioma y región) | UNKNOWN / REVISION_EXPLICITA | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-01_anadir | test_REA1761_edba8112da9c |
| REA1761-e499a06040b1 | proveedor / anadir | Cesbo Astra | UNKNOWN / REVISION_EXPLICITA | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-01_anadir | test_REA1761_e499a06040b1 |
| REA1761-1aa617f04a4f | proveedor / anadir | Ayuda | UNKNOWN / REVISION_EXPLICITA | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-proveedor-01_anadir | test_REA1761_1aa617f04a4f |
| REA1761-fd0ed32e4e16 | datos-del-proveedor / xtream_codes | Volver | BUTTON / REVISION_EXPLICITA | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-01_xtream_codes | test_REA1761_fd0ed32e4e16 |
| REA1761-bb49230603ab | datos-del-proveedor / xtream_codes | Ayuda | BUTTON / REVISION_EXPLICITA | PRESENTE_SIN_PROBAR | SIN_CLAVE | UNKNOWN | REA1761-datos-del-proveedor-01_xtream_codes | test_REA1761_bb49230603ab |

## Ejecución de pruebas de presencia

```bash
python tools/audit_pages.py docs/pages/1761/manifest.json --out docs --inventory docs/rea-runtime-inventory.json
```

Cada fila de las dos tablas tiene un test de presencia y atributos del XML. El generador no los ha ejecutado: el resultado debe registrarse desde la salida del comando. El éxito no prueba efecto funcional. Un inventario vacío falla como gate; no produce una aprobación artificial.
