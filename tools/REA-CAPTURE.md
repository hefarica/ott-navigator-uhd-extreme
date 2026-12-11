# REA-0: medición de páginas por UIAutomator

`audit_pages.py` es solo un analizador de evidencia. No ejecuta ADB, cambia ajustes, descarga archivos ni prueba reproducción. Usa únicamente la biblioteca estándar de Python 3.10 o posterior. No reemplaza ni modifica `FeatureInventoryTest`.

## Manifest adoptado

Guardar como `docs/pages/1761/manifest.json`. Las rutas PNG/XML son relativas a esa carpeta; no se aceptan rutas que escapen de ella.

```json
{
  "schema_version": 1,
  "session_id": "rea0-20261211-ott33-1761",
  "apk": {
    "package": "studio.scillarium.ottnavigator",
    "version_name": "1.7.6.1",
    "sha256": "407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570"
  },
  "captures": [
    {
      "ev_id": "REA1761-0001",
      "section": "player",
      "page_id": "buffer",
      "title": "Título observado, opcional",
      "viewport": 1,
      "scope": "settings",
      "captured_at": "2026-12-11T12:00:00Z",
      "screen": {"width": 2560, "height": 1800},
      "xml_capture": {
        "device_path": "/sdcard/rea-1796980800000000000.xml",
        "dump_stdout": "UI hierchary dumped to: /sdcard/rea-1796980800000000000.xml",
        "dump_returncode": 0,
        "unique_path": true
      },
      "xml": "player/01_buffer.xml",
      "png": "player/01_buffer.png",
      "xml_sha256": "HASH_REAL_DEL_XML",
      "png_sha256": "HASH_REAL_DEL_PNG"
    }
  ]
}
```

El ejemplo no es evidencia: deben sustituirse fecha, nombres, dimensiones y hashes por salidas de la captura real. `commands`, `events` y `notes` opcionales se preservan en `pages-metrics.json`. `scope=setup` separa onboarding, permisos y proveedor de las páginas de ajustes. `viewport` cambia al desplazarse dentro de una página; `page_id` cambia únicamente al navegar a otra página o diálogo que se haya decidido inventariar como subpágina. No asignar otro `page_id` por cada scroll.

## Ejecución

```bash
python tools/audit_pages.py docs/pages/1761/manifest.json --out docs
python -m unittest discover -s tools -p 'test_audit_pages.py' -v
```

Para ejecutar las pruebas antes de integrar, desde esta carpeta: `python -m unittest -v test_audit_pages.py`.

Salidas: `PAGES_1761.md`, `pages-metrics.json` y `page-nodes.tsv`. Todas las métricas se recalculan de XML cuyos hashes coinciden con el manifest; las dimensiones se contrastan con el IHDR del PNG. No se acepta una extracción vacía como aprobación. `page-nodes.tsv` incluye todos los nodos y sus atributos visibles, no solo los interactivos.

## Qué mide y qué no

Los conteos primarios por viewport son clicables, checkables, intersección y unión de ambos conjuntos. Un nodo con ambas propiedades solo aparece una vez en la unión. Se considera visible si tiene área positiva dentro del raster y ni él ni sus ancestros declaran `visible-to-user=false`. Se incluyen controles deshabilitados cuando conservan sus banderas. Esto no demuestra oclusión, respuesta al clic ni cambio funcional.

Se mantiene un contador separado de grupos de interacción. Una fila clicable y su único descendiente interactivo checkbox sin etiqueta propia forman un grupo; los miembros originales se conservan. Un checkbox con etiqueta propia o varias acciones interiores permanece separado. Es una normalización determinista, no una inferencia de función del producto.

Al unir scrolls, se usa resource-id + etiquetas + clase y se rechazan identidades repetidas dentro del mismo viewport. Los diálogos pueden reutilizar `android:id/title`, tener opciones sin ID o mostrar idénticas etiquetas: el analizador no les inventa identidad. Si la identidad no permite un total exacto entre viewports, publica cotas y `INDETERMINADO`. Las páginas y la jerarquía se declaran en la ruta de navegación; un XML por sí solo no demuestra que se hayan visitado todas las subpáginas. El informe cuenta únicamente rutas con evidencia validada.

El total por página suma también sus controles repetidos de navegación. No representa funciones globales distintas. `app_interactive_union` separa los nodos del paquete app de los nodos del sistema, teclado y selectores externos. Conviene revisar estos casos antes de generar el inventario funcional.

Una captura `scope=settings` debe contener nodos visibles del paquete `studio.scillarium.ottnavigator`. Si solo contiene UHD Extreme, un ANR de System UI u otra app, el analizador falla. Puede conservarse como `scope=setup`, sin sumarla a los contadores de ajustes. `observed_packages` y `target_present` siempre se recalculan del XML y no se confían a lo que afirme el manifest. Encontrar el paquete objetivo valida la pertenencia, no demuestra que la página sea un ajuste ni que el recorrido esté completo.

`scope=settings` exige además `xml_capture`: ruta Android única `/sdcard/rea-<entero>.xml`, `unique_path=true`, `dump_returncode=0` y stdout que confirme `dumped to:` seguido de esa misma ruta. Se rechazan ERROR, rutas repetidas y confirmaciones de otra ruta. Esto evita aceptar el XML anterior cuando `uiautomator` devuelve exit 0 pero falla al obtener un estado idle. El collector debe leer esa ruta única y borrar únicamente su temporal. Las capturas setup antiguas no ganan validez funcional por conservarse como antecedentes. Ejecutar el inventario sin filas produce error; cero tests no constituye PASS.

## Un test ejecutable por fila del inventario

El mecanismo opcional ejecuta una prueba de **presencia de evidencia** por fila revisada; no convierte presencia en efecto funcional:

```json
{
  "functions": [
    {
      "function_id": "BUF-001",
      "description": "Ejemplo; sustituir por control observado",
      "claim_scope": "presence",
      "evidence": {
        "ev_id": "REA1761-0001",
        "node_path": "/hierarchy/node[1]/node[2]",
        "assertions": {"text": "Etiqueta exacta observada", "enabled": true}
      }
    }
  ]
}
```

```bash
python tools/audit_pages.py docs/pages/1761/manifest.json --out docs --inventory docs/rea-runtime-inventory.json
```

Cada ID produce un `unittest` independiente. Exige al menos una aserción revisada de texto, ID, clase o estado y falla si el nodo no es visible. No soporta declarar `claim_scope=functional_effect`: efectos, persistencia, audio, AFR y otras funciones requieren su propia ejecución runtime y evidencia anterior/posterior. Los tests del analizador son fixtures sintéticos y deben publicarse separados de los resultados de las pruebas sobre el APK.

No se fuerza ningún conteo de claves ni de controles a 275. Este analizador tampoco mide claves; ese contador procede de la extracción estática.

## Generar árbol e inventario reconciliados

```bash
python tools/reconcile_inventory.py --metrics docs/pages-metrics.json --labels docs/LABELS_ES_EN.tsv --keys docs/KEYS_1761.tsv --out docs
python -m unittest discover -s tools -p 'test_*inventory.py' -v
```

`reconcile_inventory.py` vuelve a verificar la evidencia contra el manifest y rechaza métricas desactualizadas. Los encabezados de LABELS son `resource_id, resource_name, default_text, es_text, origin`. Los de KEYS deben incluir `field, key, default, type`; conserva las demás columnas.

Produce `SETTINGS_TREE_1761.md`, `FEATURE_INVENTORY.md`, `rea-runtime-inventory.json` y `keys-reconciliation.tsv`. No sobrescribe KEYS_1761.tsv. Debe preservarse el inventario histórico del prototipo antes de sustituir FEATURE_INVENTORY.md. Los resultados permanecen OPEN: generar documentación no demuestra recorrido completo ni efectos.

El título se asocia a etiquetas estáticas solo por coincidencia Unicode NFC exacta, sin buscar nombres parecidos. Las coincidencias duplicadas se muestran como candidatas, sin elegir una arbitrariamente. No se infiere un vínculo clave/control porque el nombre de una clave se parezca a una etiqueta. Las claves sin prueba de vínculo se clasifican INTERNA únicamente dentro del alcance capturado; cada control queda SIN_CLAVE hasta demostrar su asociación.

**Valor observado no garantiza default.** Los valores checked, EditText y summary/value/subtitle se documentan aparte. Defaults y efectos siguen UNKNOWN. No se interpretan valores observados como valores de fábrica. Los defaults estáticos del registro permanecen en la tabla de claves con su procedencia y expresiones dinámicas.

Los contenedores clicables grandes se excluyen del conteo funcional mediante una regla geométrica explícita y revisable. Encabezados y otros textos sin acción quedan en el árbol. Las filas clicables genéricas conservan tipo UNKNOWN: el XML no siempre diferencia un selector de una entrada a submenú. Para una navegación efectivamente observada, puede pasarse `--review docs/rea-review.json`:

```json
{
  "classifications": [
    {
      "ev_id": "REA1761-0001",
      "node_path": "/hierarchy/node[1]/node[2]",
      "category": "MENU",
      "reason": "Subpágina Audio abierta durante el recorrido; documentar ev_id destino"
    }
  ]
}
```

Categorías permitidas: CONTROL, ACTION, MENU, NAVIGATION, HEADER, TEXT, CONTAINER, DECORATION. La revisión no puede convertir un texto no interactivo en un control ejecutable. Las revisiones de identidad fuerte se propagan a sus capturas posteriores. Menús/navegación quedan separados del conteo de funciones pero reciben sus propios tests de presencia. Las etiquetas hijas de una fila se verifican mediante `supporting_nodes`, además del nodo clicable principal.

Para deduplicar scrolls, el analizador da prioridad a los IDs title/preference_title/text1 y excluye los IDs summary/value/subtitle/text2 de la identidad cuando son distinguibles. Así un cambio de valor no inventa un segundo control; el valor de ambas capturas sigue conservado.

La integración con los XML reales amplía estas reglas a `field_title`, `bottom_sheet_item_text` y `field_value`. Los `field_value` se guardan como valores observados con ev_id y node_path; no se convierten en defaults. `bottom_sheet_item_description` permanece como descripción, separada de la identidad, sin interpretarla como configuración actual.

Caso comprobado en el XML de Añadir proveedor: los separadores SERVIDOR MIDDLEWARE GENÉRICO y AJUSTES EXTENDIDOS usan `menu_item_holder` con clickable=true y enabled=false, y un hijo `bottom_sheet_subtitle_text` no interactivo con enabled=true. El generador los clasifica HEADER y no como funciones. La regla es acotada a esa estructura; no propaga indiscriminadamente el enabled de un contenedor a todos sus hijos. Un hijo con acción independiente sigue representado.

`rea-review.json` contiene la revisión semántica de las dos páginas observadas (Añadir proveedor y formulario Xtream Codes), con categorías y motivos por ev_id/node_path. Se aplica con `--review docs/rea-review.json` una vez copiado allí. En ese alcance los 20 nodos con flags interactivos se desglosan en 7 controles/acciones, 10 menús/navegación, 2 encabezados deshabilitados y 1 click_catcher. El título no interactivo Xtream Codes añade otro encabezado al árbol, sin alterar ese conteo bruto. Esta revisión no demuestra efectos, navegación efectiva de cada entrada, login ni importación de listas.

## Contrato Kotlin existente, leído sin modificar

En `rea0-audit-20261211`, FeatureInventoryTest.kt (blob `1a306a6410572e91cf46946d13b8f30ff98d54f6`) consume únicamente el objeto FeatureInventory compilado desde el archivo de pruebas FeatureInventory.kt (blob `b877b18e3953efb959d8c2f5c99d9fd1d59da031`). No lee Markdown, XML ni JSON. Sus 14 pruebas preservan 5 pantallas, 14 secciones, 70 filas, 63 settings y sus tipos/defaults. El comentario del propio test distingue forma de comportamiento.

Ninguno de estos scripts modifica esos dos archivos ni relaja sus aserciones. Esta inspección no es una nueva ejecución del gate Kotlin; su 14/14 debe acreditarse con la salida de Gradle de la sesión. El generador tools/gen_inventory.py se menciona en comentarios históricos, pero no existe en el árbol de esa rama consultado.
