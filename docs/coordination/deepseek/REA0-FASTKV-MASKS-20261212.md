# REA-0 — Máscaras FastKV reconstruidas y decoder prf2 (t102)

Fecha: 2026-12-12 · APK oficial **1.7.6.1** (`studio.scillarium.ottnavigator`, versionCode 26110708),
SHA-256 **`407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570`**.
Análisis estático (`dexdump -d` + lectura de payloads en `classes4.dex`); **sin ejecutar la app, sin
UI, sin ADB, sin proveedor**. **REA-0 sigue ABIERTO.** Los valores del store se redactan.

Entregables: [`REA0-FASTKV-DECODER-20261212.py`](REA0-FASTKV-DECODER-20261212.py),
este MD y [`REA0-FASTKV-MASKS-20261212.tsv`](REA0-FASTKV-MASKS-20261212.tsv) +
[`REA0-FASTKV-MASKS-20261212.json`](REA0-FASTKV-MASKS-20261212.json) (hashes).

## 1. Las máscaras: 5 tablas, no 10 (corrección a t101)

t101 citó «10 tablas» porque `Lzl1.<clinit>` construye `Lt6(10)`. El `10` es el **selector de caso**
del lambda sintético `Lt6`; el caso 10 (pc `0x4b8`) es la rama que construye las máscaras, y esa
rama crea **cinco** `byte[]`:

| # | Máscara (hex) | Longitud | Payload en classes4.dex |
|---|---|---|---|
| 0 | `3725110468035144` | 8 | `0x0758f8` (array-data, size=8) |
| 1 | `78127f4b4f326a` | 7 | `0x075908` (size=7) |
| 2 | `3f5e7d6c7b7e7c3879` | 9 | `0x075918` (size=9) |
| 3 | `445a334f0806` | 6 | `0x07592c` (size=6) |
| 4 | `5badcafebeefbabe` | 8 | `0x07593c` (size=8) |

Evidencia: packed-switch de `Lt6.invoke()` en `0x07587c` (29 casos, first_key 0) →
**caso 10 → pc `0x4b8`**; la rama `0x4c0..0x4f6` crea los cinco arrays con `fill-array-data` y
devuelve el `[[B`. El payload se leyó del DEX en los offsets crudos indicados (no del texto
abreviado de dexdump). `Lt6` está en **classes4.dex** (no en classes3 como decía t101).

## 2. Transformación de claves (confirmada)

`Lnt0$c.a([B)[B` → `Lzl1.a([B)[B` (pc `0x208970`):

```
mask  = TABLES[ int(String.valueOf(len).hashCode()) % 5 ]
out[i]= in[i] ^ mask[ i % len(mask) ]          # XOR simétrico
```

- `String.valueOf(len).hashCode()` = hashCode del texto decimal de la longitud (p. ej. len 4 →
  `"4"` → 52 → 52 % 5 = 2 → máscara #2).
- Instancias reales: `Lnt0` construye el store con `transformer = Lnt0$c` (pc `0x17a1f0`).
- El transformador también ofusca `int`/`long` (`Lyl1.b(I)I`, `Lyl1.c(J)J`), no solo claves.

## 3. Cabecera y entradas

| Elemento | Formato | Evidencia |
|---|---|---|
| Cabecera | 12 B: `u32 dataLen \| 0x40000000`, `u64 checksum XOR`, datos desde 12 | `Lbm1.n()` pc `0x209d3e`; `Lpm1.n(Bm1)` pc `0x20ba94` |
| Entrada | `[type:1][keyLen:1][clave XOR][valor]` | `Bm1.r(B,I,String)` pc `0x209432` |
| Checksum | XOR de los bytes codificados | `Lbm1.n()` pc `0x209a98`/`0x209d3e` |

Header observado en t100: `09 01 00 40 …` → `0x40000109` = **265 B de datos** con bit30
(transformador activo).

## 4. Mapa de tipos (corregido y ampliado)

| Código | Tipo | Evidencia |
|---|---|---|
| 1 | boolean | `putBoolean` pc `0x208b88` (`const 1`) + `Lxl1.j(B)` |
| 2 | int | `putInt` pc `0x208d6c` (`const 2`) + `Lxl1.l(I)` |
| 3 | float | `putFloat` pc `0x208c54` (`const 3`) + `floatToRawIntBits` + `l(I)` |
| 4 | long | `putLong` pc `0x208e7c` (`const 4`) + `Lxl1.n(IJ)` |
| 5 | (no observado) | reservado; **UNKNOWN** |
| 6 / 9 | String (clave larga / corta) | `putString` const 6 pc `0x209020`; `Bm1.a` 6→`Lhd0` pc `0x209c58`; remapeo 6→9 en `Bm1.q` pc `0x2095a8` |
| 7 / 10 | byte[] | `Bm1.a` 7→`Lzc0` pc `0x209c6c`; remapeo 7→10 pc `0x2095ae` |
| 8 / 11 | StringSet | `putStringSet` pc `0x20915e`; remapeo 8→11 pc `0x2095b4` |

El remapeo +3 ocurre cuando la clave es «corta» (`Bm1.q`, pc `0x20958e`–`0x2095b4`): los códigos
6/7/8 se guardan como 9/10/11.

## 5. Decoder

`REA0-FASTKV-DECODER-20261212.py` (Python 3, sin dependencias):

```bash
python REA0-FASTKV-DECODER-20261212.py --selftest
python REA0-FASTKV-DECODER-20261212.py --store prf2.kva --json prf2.kva.json
```

- Lee cabecera, valida tamaño, recorre entradas, aplica XOR y decodifica tipos.
- **Redacta** valores: `byte[]` solo publica longitud + sha256; `StringSet` solo el número.
- `--selftest` construye un store sintético con el mismo algoritmo, lo decodifica, verifica el
  checksum y comprueba un control negativo con máscaras erróneas:
  **SELFTEST OK** (6 entradas, checksum verificado, control negativo correcto).

## 6. Aplicación al store real: BLOQUEADO

No se pudo aplicar al `prf2.kva/kvb` de t100 porque **los bytes no se conservaron**:

- t100 copió los 24 archivos con `adb pull`, calculó tamaño/SHA-256 y **eliminó las copias
  temporales** («Copias temporales eliminadas; no se publicaron valores»); sus JSON/TSV solo
  contienen metadatos (tamaño, sha256, estado), **no bytes**.
- La partición de datos del AVD está en `disk.dataPartition.path = <temp>`; el archivo temporal se
  perdió en la limpieza de espacio. Barrido offline:
  - `userdata-qemu.img.qcow2` (1.864.105.984 B): 0 apariciones de la cabecera `09 01 00 40` y
    0 coincidencias del sha256 `1649F693…` de `prf2.kva`;
  - `userdata-qemu.img` (6.488.064 B) y `snapshots/default_boot/ram.img` (2.147.549.184 B):
    0 apariciones;
  - ningún fichero de 4096 B con esa cabecera en Temp/Downloads/Documents.
- La tarea prohíbe ADB, así que no se puede volver a copiar el archivo.

**Ruta de reanudación (una orden):** cuando el coordinador aporte los dos ficheros de 4096 B
(`prf2.kva`, `prf2.kvb`) o habilite una copia read-only, ejecutar:

```bash
python REA0-FASTKV-DECODER-20261212.py --store prf2.kva --json prf2.kva.json
```

El decoder verificará el checksum y la cabecera (265 B) y, si las claves decodificadas coinciden
con el registro de 285, se podrá pasar de `UNKNOWN` a evidencia. **Hoy: 0/285 claves decodificadas,
0 defaults, 0 efectos.**

## 7. Límites

- Sin ejecución: no se ha abierto el store real; el decoder se validó solo con el self-test.
- Las longitudes de valor para String/byte[]/StringSet (4 B en claves cortas, 2 B en largas) son
  **INFERRED** del bytecode (`Bm1.q`), no de un store real.
- El tipo 5 y el encoding exacto de StringSet quedan **UNKNOWN**.
- Sin cambios en código, `STATE` (hash `135aee1e…`), `LEASE`, manifiestos ni documentos ajenos.
- **REA-0 no está cerrado**: 0 efectos, 0 persistencia, 0 defaults medidos.

## 8. Evidencia

| Elemento | Valor |
|---|---|
| APK | `407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570` |
| classes4.dex | `d03a490f12bf869a384c078679c7e5ccdd77ad4bc46d2970962774fe4795fc78` |
| classes3.dex | `cc8c9f25bc365cf34c154a66e02caac4e1b2a8d13a52000b0774dd009c75549d` |
| Máscaras (payloads) | classes4.dex `0x0758f8`, `0x075908`, `0x075918`, `0x07592c`, `0x07593c` |
| Caso 10 | classes4.dex `0x07587c` (payload) → pc `0x4b8` (rama) |
| Transformación | classes3.dex `Lzl1.a` pc `0x208970` |
| Tipos | classes3.dex `Bm1.put*` y `Bm1.q` (pcs citados arriba) |
| Store prf2.kva (t100) | 4096 B, sha256 `1649F6934087581DB6764D8716AB6C3EBB37B7BED6021B29D67098F32A1FBB58` |
