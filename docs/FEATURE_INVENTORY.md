# FEATURE_INVENTORY — APK oficial 1.7.6.1

APK 1.7.6.1 · SHA256 `407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570` · sesión `rea0-20261211-ott33-1761`.

**REA-0 OPEN. Inventario limitado a las páginas realmente capturadas.** No acredita reproducción, persistencia ni certificación de dispositivos.

## Tres contadores separados

| medida | resultado | alcance |
|---|---|---|
| Páginas | 2 | 2 rutas de sección con evidencia parcial; 2 viewports. Cobertura completa de las 12 secciones no acreditada |
| Controles visibles catalogados | 17 filas: 7 controles/acciones + 10 menús/navegación | 0 identidades ambiguas; filas no equivalen a funciones globales distintas. Encabezados/contenedores separados |
| Nodos con flags interactivos (medida bruta) | 20–20 grupos; 20 observaciones | Incluye clickable en encabezados deshabilitados y capas de captura; se conserva sin alterar el XML. Cotas por scroll en PAGES_1761.md |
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
