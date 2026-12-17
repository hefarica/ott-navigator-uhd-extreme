# REA-0 — Lectura read-only de prf2/blob2 y mapeo de claves (t100)

Fecha: 2026-12-12 05:56 America/Bogota · `emulator-5568` (AVD ott33, shell root) ·
`studio.scillarium.ottnavigator` **1.7.6.1** (26110708). **REA-0 sigue ABIERTO.**

Alcance: copia **solo lectura** de los 24 archivos no-XML inventariados en t99; decompresión
offline de los blobs zstd y análisis de estructura/claves. **No se lanzó la app**, no se cambió
ningún dato/ajuste, no se abrió proveedor/stream y **no se publican valores** de credenciales,
tokens, proveedor ni identificadores; solo estructura, nombres de clave REA-0, tamaños y hashes.

## Inventario y formatos

24 archivos copiados con `adb pull`; sus SHA-256 coinciden con t99.

| grupo | archivos | formato observado | resultado |
|---|---|---|---|
| WorkManager | `androidx.work.workdb`, `-wal`, `-shm` | SQLite + WAL/SHM | DB válida; esquema ya inventariado en t99; sin claves de ajustes |
| `blob2` | 13 archivos | **Zstandard frames** (`28 b5 2f fd`) | decompresión OK (18–411 B; total 2.189 B); payload **no** es protobuf/CBOR/JSON/SQLite |
| `blob2` | `id.bl` (621 B), `ttl2.bl` (0 B) | binario custom / vacío | sin claves literales; `ttl2` vacío |
| `prf2` | `prf2.kva`, `prf2.kvb` (4.096 B cada uno) | binario custom, **idénticos** (mismo SHA-256) | cabecera `09010040…`; sin claves literales de las 285; estructura no decodificada |
| sidecar | `1qxplah4ig5ap.vsc` (24 B) | `OVSC` v1 | cabecera/versión; sin claves de ajustes |
| tracer | `device_id.txt` (36 B) | texto | identificador **redactado**; sin clave de ajuste |
| profile flags | `profileInstalled` (24 B), `…lastUpdateTime.dat` (8 B) | binario de flags | sin claves; solo hash |

## Estructura de blob2 (zstd)

Los 13 frames zstd se descomprimieron con `zlib.zstdDecompressSync` (Node) **offline**, sin
ejecutar la app. Tamaños descomprimidos: 18, 28, 39, 59, 64, 91, 92, 173, 201, 221, 391, 401,
411 B (total **2.189 B**).

El payload descomprimido es un **formato binario custom**: no parsea como protobuf (fallos
`wire type`/`field 0`/`varint too long`), no parsea como CBOR (trailing no-cero), no es
JSON/SQLite/gzip/zip. No se dispone de esquema; por tanto no se pueden reconstruir pares
clave→valor ni tipos de ajuste. Se documenta como `STRUCTURE_UNKNOWN`.

### Coincidencias literales de claves (no confirmadas)

Se buscaron las 285 claves como bytes exactos (UTF-8/UTF-16) en el payload **descomprimido**.
Resultado conservador:

| token | archivo | contexto | estado |
|---|---|---|---|
| `recent` | `232.1` | token precedido por prefijo `0x06`; único candidato a clave serializada | **CANDIDATE_BYTES**, no confirmado; efecto/default UNKNOWN |
| `favorite` | `232.1` | aparece dentro de una cadena mayor (`…s`, p. ej. “favorites”), no token exacto | **SUBSTRING_NOT_KEY** |
| `sub` | `009.1`, `478.1` | 4 apariciones, todas dentro de cadenas mayores; no token exacto | **SUBSTRING_NOT_KEY** |

No se encontraron claves literales en `prf2.kva/kvb`, `id.bl`, `vod_sidecar` ni flags. **0 claves
confirmadas por estructura**; el candidato `recent` no se eleva a reconciliado.

## Mapa contra las 285 claves

- **285** filas evaluadas; **0** con clave serializada confirmada.
- **1 candidato literal:** `recent` (INTEGER en el registro; aquí solo token de bytes).
- **284/285** sin coincidencia exacta → `PERSISTENCE_UNKNOWN`.
- **0/285** con efecto o default observado. `observed_default`/efecto permanecen **UNKNOWN**;
  no se infiere ningún valor de los blobs.
- No se declara que `recent` sea una clave de ajuste activa: solo es un token con prefijo de
  longitud en un payload custom sin esquema.

## Seguridad y límites

- Copias de los 24 archivos en un directorio temporal **fuera del repositorio**; no se
  commitearon ni se publicaron contenidos. Los hashes sí se publican.
- No se imprimieron valores, cadenas arbitrarias, credenciales, tokens ni datos de proveedor;
  `device_id.txt` queda redactado y los payloads solo se describen por formato/estructura.
- El análisis es estático/offline: no demuestra efectos, defaults ni persistencia funcional del
  port. La falta de claves literales no prueba ausencia de claves (pueden estar cifradas,
  codificadas o comprimidas con otro esquema).
- **REA-0 no se cierra.**

## Entregables

- `REA0-PRF2-READONLY-20261212.tsv` — 313 filas: 24 archivos, 4 coincidencias literales y
  285 claves REA-0.
- `REA0-PRF2-READONLY-20261212.md` — este informe.
- `REA0-PRF2-READONLY-20261212.json` — hashes de archivos (crudos y descomprimidos) y de los
  entregables; sin valores.
