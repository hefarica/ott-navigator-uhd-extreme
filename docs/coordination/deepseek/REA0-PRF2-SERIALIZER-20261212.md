# REA-0 — Reverse estático del serializador prf2/blob2/OVSC (t101)

Fecha: 2026-12-12 · APK oficial **1.7.6.1** `studio.scillarium.ottnavigator` (versionCode 26110708),
SHA-256 **`407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570`** (re-verificado).
Solo análisis estático: `dexdump -d` sobre los cuatro DEX del APK; **sin ejecutar la app, sin UI,
sin ADB, sin proveedor**. No se publican valores, claves ni bytes de datos. **REA-0 sigue ABIERTO.**

Matriz: [`REA0-PRF2-SERIALIZER-20261212.tsv`](REA0-PRF2-SERIALIZER-20261212.tsv) — 314 filas
(29 SCHEMA + 285 KEY) × 16 columnas, con clase/método/pc/dex/hash por elemento.

## 0. Artefacto y evidencia

| DEX | SHA-256 | Uso |
|---|---|---|
| classes.dex | `84ced4d9…cbc01` | zstd-jni 1.5.7-4, ProfileInstaller |
| classes2.dex | `ff8452a9…efde8` | sin hallazgos |
| classes3.dex | `cc8c9f25…5549d` | **FastKV** (`Lbm1;`, `Lpm1;`, `Lxl1;`, `Lzl1;`, `Lnt0$c;`) |
| classes4.dex | `d03a490f…5fc78` | **cache blob2** (`Lf6;`, `Lwq;`) y **OVSC** (`Luz4$b;`, `Luz4$c;`) |

## 1. prf2.kva / prf2.kvb — FastKV (store de ajustes)

**Librería:** FastKV (log tag `"FastKV"`; archivos `.kva`/`.kvb`/`.kvc`/`.tmp`). Evidencia:
`Lpm1;->b(Lbm1;MappedByteBuffer;MappedByteBuffer;I)V` usa `Log.e("FastKV", …)`.

**Construcción real en la app** (`Lnt0` → settings store), pc `0x17a1f0`–`0x17a296`:
`new File(context.getFilesDir(), "prf2")` → `Lbm1$a("<path>")` (campo `a`=path, `b`="prf2") →
`Lbm1.<init>(path+"prf2", "prf2", listeners=null, transformer=Lnt0$c, mode=0)`.
El nombre de archivo final es `prf2` + `.kva`/`.kvb` (sufijos `.kva`/`.kvb` en `Lpm1;->h`).

### 1.1 Cabecera (12 bytes, little-endian)

| Offset | Tipo | Significado | Evidencia |
|---|---|---|---|
| 0 | u32 | `dataLength \| 0x40000000` (bit30 = transformador presente) | `Lbm1;->n()V` pc `0x209d3e`; `Lbm1;->a(...)` pc `0x209d3e` |
| 4 | u64 | checksum = XOR acumulado de los bytes codificados | `Lbm1;->l(MappedByteBuffer;)V` pc `0x20a57e`; `Lbm1;->n()` pc `0x20a698` |
| 12 | — | inicio de datos (`DATA_START = 12`) | `Lpm1;->n(Lbm1;)V` pc `0x20ba94` (`const/16 12`) |

El header observado en t100 (`09 01 00 40 …`) es el entero little-endian **`0x40000109`**:
bit30 puesto (transformador activo) y **265 bytes de datos**. Coherente con un store con pocas
entradas y el resto del archivo (4096 B) a cero.

### 1.2 Entrada

`[varint keyLen][type byte][key bytes XOR][value]`

- `keyLen` + tipo: `Lbm1;->r(BILjava/lang/String;)Z` pc `0x209432`–`0x209488`.
- tipo: `Lxl1;->j(B)V`; ladder de tipos 6..11 en `Lbm1;->a(...)` pc `0x209c46` y
  `Lpm1;->q(String,[BB)I` pc `0x2095c8`. **6 = String** (wrapper `Lhd0;`), **7 = byte[]**
  (`Lzc0;`), **8..11** = otros tipos (mapeo exacto **UNKNOWN**).
- valor: wrappers `Lhd0;`/`Lzc0;`/`Lgd0;` en `0x209c58`..`0x209c7e`.
- **transformación de la clave**: si `Lbm1.d != null`, `keyBytes = Lyl1.a(key.getBytes(UTF_8))`.
  El transformador real es `Lnt0$c` (implementa `Lyl1;`), que delega en `Lzl1;->a([B)[B`
  (pc `0x208970`):

```
mask = tablas[ String.valueOf(len).hashCode() % tablas.length ]
out[i] = in[i] ^ mask[i % mask.length]
```

  Las tablas son un `Lo94` lazy construido con `Lt6(10)` (10 tablas) en `Lzl1.<clinit>`
  (pc `0x2089e4`). Su contenido se construye en runtime → **UNKNOWN** (no está literal en el DEX).

### 1.3 Commit y tolerancia a fallo

`Lbm1;->n()V`: calcula el XOR de los bytes, escribe `putInt(0, len|flag)` y `putLong(4, checksum)`
en **ambos** buffers (`u` y `v`), y el byte de estado; `Lpm1;->b(...)` copia A→B si difieren;
`Lpm1;->c(Lbm1;)V` borra `.kvc`/`.tmp`; la compactación usa `temp_` + nombre (pc `0x20bb4e`).

## 2. blob2 — caché en disco con frames Zstandard

- Directorio `blob2/` creado en `Lf6;->invoke()` pc `0x06e3f8` (classes4): `new File(base,"blob2")`
  + `mkdirs()` + `Lwq(File, Z)` guardado en `Lnt0.g`.
- `Lwq` es una caché con journal (`RandomAccessFile`, `TreeMap[]`, `BitSet`; `d(I,[B)J` escribe,
  `g(I,String)[B` lee) — classes3.
- Los 13 blobs son **frames Zstandard** (`28 B5 2F FD`), con zstd-jni **1.5.7-4** embarcado en
  classes.dex (`com.github.luben.zstd.*`). El payload descomprimido (18–411 B) es binario custom:
  no protobuf/CBOR/JSON/SQLite (t100). **El serializador del payload es UNKNOWN**: no se localizó
  ningún call-site de zstd fuera de la propia librería en los cuatro DEX.

## 3. OVSC v1 — sidecar `.vsc`

**Lector:** `Luz4$b;->a(Ljava/io/File;JIZ)Luz4;` (classes4, pc `0x18b504`).
**Escritor:** `Luz4$c;->c(Ljava/io/File;J)Z` (classes4, pc `0x18bcd4`).

### 3.1 Cabecera (24 bytes, big-endian vía `ByteBuffer`)

| Offset | Tipo | Valor/validación | Evidencia |
|---|---|---|---|
| 0 | u32 | **`0x4F565343` = "OVSC"** (getInt(0) debe coincidir) | lector `0x18b5c2`; escritor `0x18bcd4` |
| 4 | u32 | **1** (versión) | lector `0x18b5d6`; escritor `putInt(1)` |
| 8 | u64 | timestamp/identidad (comparado con el parámetro J) | lector `0x18b5e4`; escritor `putLong(v15)` |
| 16 | u32 | campo `l` (getInt(16) == v22) | lector `0x18b5f8`; escritor `putInt(Luz4$c.l)` |
| 20 | u32 | **count** (0..256; 24+24*count ≤ tamaño) | lector `0x18b60e`; escritor `putInt(size)` |

### 3.2 Entradas (24 bytes cada una)

`24 + 24*i`: **u32 a** (`+0`), **u32 b** (`+4`), **u64 len** (`+8`), **u64 offset** (`+16`).
Evidencia: lector `0x18b644`–`0x18b67c`; escritor `0x18bd30`–`0x18bd54` (mismo orden).

El `.vsc` de **24 B** observado en t100 es exactamente la cabecera con `count = 0` (lista vacía).

## 4. Flags de perfil

`profileInstalled` (24 B) y `…lastUpdateTime.dat` (8 B) **no son ajustes de la app**: proceden de
**AndroidX ProfileInstaller** (literal `profileinstaller_profileWrittenFor_lastUpdateTime.dat` en
classes.dex, pc `0x747107`). Quedan fuera del mapa de 285 claves.

## 5. Relación con las 285 claves

- **No hay tag/field ids**: FastKV indexa por **clave string**; no existe tabla de tags numéricos
  que mapear. El "tag id" para las 285 claves es `NONE`.
- La clave se guarda **XOR-transformada** (`Lzl1.a`) y solo si se escribió; las 285 claves del
  registro son candidatas, pero el store observado no contiene sus literales (t100), coherente con
  la transformación XOR y con que la mayoría de ajustes estén en default.
- **0/285 claves confirmadas** en el store; **0 defaults, 0 efectos**. Las 285 filas KEY del TSV
  quedan `UNKNOWN` con su campo/dex/pc como evidencia de registro.

## 6. Límites

- Sin ejecución: no se ha leído el store en runtime ni se han descompuesto claves con las máscaras
  (las 10 tablas de `Lzl1.a` se construyen en runtime, contenido **UNKNOWN**).
- No se publican bytes ni valores; los hashes de los DEX y del APK quedan citados.
- El mapeo tipo↔valor 8..11 y el serializador del payload blob2 quedan **UNKNOWN**.
- Sin cambios en código, `STATE` (hash `135aee1e…`), `LEASE`, manifiestos ni documentos ajenos.
- **REA-0 no está cerrado**: 0 efectos, 0 persistencia, 0 defaults medidos.

## 7. Reproducción

```bash
dexdump -d classes3.dex > classes3.dump.txt   # FastKV: Lbm1/Lpm1/Lxl1/Lzl1/Lnt0$c
dexdump -d classes4.dex > classes4.dump.txt   # blob2 (Lf6/Lwq) y OVSC (Luz4$b/Luz4$c)
# localizar literales: prf2, .kva, .kvb, blob2, .vsc
# leer cabeceras/entradas en los pc citados (tabla del TSV)
```
