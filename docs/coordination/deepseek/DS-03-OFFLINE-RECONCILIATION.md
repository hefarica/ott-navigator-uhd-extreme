# DS-03 — Reconciliación estática REA-0 (offline)

Fecha: 2026-12-11/12. **No se usó ADB, ni ott33, ni el proveedor.** Este documento verifica
archivos ya entregados; no convierte claves en controles ni estática en efecto.

## 1. Identidad del APK

| Comprobación | Resultado |
|---|---|
| Archivo | `%USERPROFILE%\.uhd\original\ott-original-base.apk` |
| SHA-256 medido | `407D4CBB28325E4980071C17E03810EBDBE90E4331D9AD1E72FBA97108F27570` |
| SHA-256 declarado por REA-0 | `407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570` |
| Coincidencia | **SÍ** (mismo hash, mayúsculas/minúsculas irrelevantes) |

## 2. Claves (KEYS_1761.tsv)

Comando: `Import-Csv docs/KEYS_1761.tsv -Delimiter "\t"`.

| Medida | Resultado |
|---|---|
| Filas de datos | **285** |
| Claves distintas | **285** |
| Duplicados | **0** |
| Claves vacías | **0** |
| Defaults vacíos | **0** |
| `classification` | **285 / 285 = PENDIENTE_RECONCILIACION_XML** |
| `default_scope` STATIC | 267 |
| `default_scope` DYNAMIC_CALLBACK | 16 |
| `default_scope` CONDITIONAL | 2 |
| SHA-256 del TSV | `F23AEDB8F690BFDF62DA9D706D9FECF814DC7A7C1A4FDC61775AF6D131E21CB8` |

**Lectura correcta:** 285 claves extraídas, **0 claves reconciliadas con un control XML** en
esta entrega. No son 285 funciones ni 285 controles.

## 3. Etiquetas (LABELS_ES_EN.tsv)

| Medida | Resultado |
|---|---|
| Filas de datos | **1.713** |
| `origin` | 1.713 `RECURSO` |
| `es_text` vacío | 97 |
| `default_text` vacío | 1 |
| SHA-256 | `D670C2DBF64A463A1CF864F022921B18E06EF04AC1F659D2EE1CB301802FED1C` |

No se deduce un control por etiqueta. Las 97 sin español siguen siendo configuraciones
presentes con texto default; no se inventan traducciones.

## 4. Páginas / controles / XML

De `PAGES_1761.md` y `FEATURE_INVENTORY.md`:

- Páginas de ajustes observadas: **2 / 12**.
- Viewports/XML de ajustes: **2**.
- Grupos de interacción: **20**; filas catalogadas: **17** (7 controles/acciones + 10
  menús/navegación).
- Cobertura completa de las 12 secciones: **NO acreditada**.
- SHA-256 `PAGES_1761.md`: `F2998078946E45599D997EED0131C3941756914CA8D125C23E72F04AD30FCD5B`.

## 5. Settings tree / inventario

- `SETTINGS_TREE_1761.md` 328 líneas; separa controles, menús, encabezados y contenedores.
  SHA-256 `64CD56FA0F45D4241104775509B03D760A39E5AB8FAC9CCA65C3CA6D4665B534`.
- `FEATURE_INVENTORY.md` SHA-256
  `53DEE8DCE49BA4BD7ED30A9A7147EDE228FB770ADC1A92FE002B0C9421334FED`;
  `DELTA_1694_1761.md` SHA-256
  `5DEB2FF561527FBCAB3340CD1EDC2CE6BF21BEA6A66314BB03FE7121D3AE17F4`.
- `DELTA_1694_1761.md`: 9 grupos, 0 VERIFICADO runtime, 7 PRESENTE_SIN_PROBAR, 2
  NO_CONCLUYENTE; no es un cierre.

## 6. Geometría del Home (último XML disponible antes del handoff)

Comparación `original-home-20261211.xml` vs `replica-home-final-20261211.xml`, mismos 1280×900:

| Elemento | Δ centro X | Δ centro Y | Observación |
|---|---:|---:|---|
| Guía de TV | +0.31 pp | +0.78 pp | dentro de 1 pp |
| Buscar | 0.00 pp | −1.11 pp | Y fuera de tolerancia por 0.11 pp |
| Ajustes | +0.04 pp | −1.11 pp | Y fuera de tolerancia por 0.11 pp |
| Reloj (borde derecho) | orig 1236 / rep 1236 | top 32 / 32 | alineado; ancho distinto |
| Emisión / Biblioteca | UNKNOWN en este dump | UNKNOWN | el texto multilínea no coincide por igualdad exacta |

**Limitación:** el XML réplica es anterior a los últimos ajustes de tipografía; no hay dump
posterior porque el handoff prohibió más ADB. Por tanto no se declara PASS visual; se requiere
un dump final en la próxima ventana autorizada. El contrato exige tolerancia de 1 pp; Buscar y
Ajustes quedan a 1.11 pp en este XML y deben corregirse/medirse.

## 7. Contratos JSON

`HOME-LAYOUT-CONTRACT.json` parsea correctamente:
`contract=ott-navigator-uhd-extreme-home`, versión 1, 3 tiles primarios y 3 secundarios.
No se valida contra más resoluciones sin UI.

## 8. Estado

- **REA-0: OPEN.** No se cierra.
- **APK original identificado:** sí.
- **285 claves únicas:** sí; **0 reconciliadas con control**: sí.
- **2/12 páginas:** sí; sin cobertura completa.
- **UI:** réplica implementada; aceptación multi-resolución y dump final pendientes.
- **Runtime:** 0 ejecuciones nuevas; sin acceso a ott33 tras el ACK.

## Reproducción

```powershell
Get-FileHash "$env:USERPROFILE\.uhd\original\ott-original-base.apk" -Algorithm SHA256
$keys = Import-Csv app\port\docs\KEYS_1761.tsv -Delimiter "`t"
$keys.Count; ($keys.key | Sort-Object -Unique).Count
$keys | Group-Object classification | Select-Object Name,Count
$keys | Group-Object default_scope | Select-Object Name,Count
$labels = Import-Csv app\port\docs\LABELS_ES_EN.tsv -Delimiter "`t"
$labels.Count; ($labels | Where-Object { [string]::IsNullOrEmpty($_.es_text) }).Count
```
