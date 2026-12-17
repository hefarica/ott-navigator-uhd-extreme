# REA-0 — Cobertura de las 12 secciones (2026-12-11)

APK: 1.7.6.1 / `407d4cbb…f27570`. Fuente: `PAGES_1761.md`, `SETTINGS_TREE_1761.md`,
`KEYS_1761.tsv`. **REA-0 OPEN.** Esta tabla no cuenta encabezados como funciones.

| # | Sección | Página observada | Pagina capturada | Controles/acciones | Claves reconciliadas | Estado |
|---:|---|---|---|---:|---:|---|
| 1 | Proveedor | `proveedor/anadir` | Sí (XML+PNG) | 13 filas (incluye menús/encabezados) | 0 | PARCIAL |
| 2 | Datos del proveedor | `datos-del-proveedor/xtream_codes` | Sí (XML+PNG) | 7 filas | 0 | PARCIAL |
| 3 | Pantalla principal | — | No | 0 | 0 | FALTA_CAPTURA |
| 4 | Estilo visual | — | No | 0 | 0 | FALTA_CAPTURA |
| 5 | Ajustes de listas | — | No | 0 | 0 | FALTA_CAPTURA |
| 6 | Reproductor | — | No | 0 | 0 | FALTA_CAPTURA |
| 7 | Controles | — | No | 0 | 0 | FALTA_CAPTURA |
| 8 | Tele-guía EPG | — | No | 0 | 0 | FALTA_CAPTURA |
| 9 | Biblioteca multimedia | — | No | 0 | 0 | FALTA_CAPTURA |
| 10 | Grabaciones | — | No | 0 | 0 | FALTA_CAPTURA |
| 11 | Acceso y control parental | — | No | 0 | 0 | FALTA_CAPTURA |
| 12 | General | — | No | 0 | 0 | FALTA_CAPTURA |
| — | Premium | — | No | 0 | 0 | FALTA_CAPTURA |
| — | Acerca de la aplicación | — | No | 0 | 0 | FALTA_CAPTURA |

## Totales

- Secciones con captura: **2 / 12** (más sus subpáginas observadas).
- Filas visibles catalogadas: **17** (7 controles/acciones + 10 menús/navegación) — no 285.
- Claves: **285**; todas `PENDIENTE_RECONCILIACION_XML`; **0** con control demostrado.
- Defaults/efectos/persistencia: **UNKNOWN**.
- Tests de efecto runtime: **0**.

## Lo que falta para cerrar cada sección

1. Captura PNG + XML de la página y sus subpáginas, con paquete
   `studio.scillarium.ottnavigator` y recibo de dump.
2. Por cada control: etiqueta, tipo, valor observado, default, efecto, persistencia y
   `ev_id` de ejecución.
3. Mapeo clave ↔ control solo con evidencia; las etiquetas no bastan.
4. Prueba de cambio y restauración; captura antes/después.

No se marca ninguna sección como FUNCIONAL_VERIFICADA con nombres de menú o recursos.
