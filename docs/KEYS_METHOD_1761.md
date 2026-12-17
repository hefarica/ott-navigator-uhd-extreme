# REA-0 — claves y etiquetas del APK oficial 1.7.6.1

## Artefacto y alcance

Sesión del 11 de diciembre de 2026. Fuente: `official-standalone.apk`, package
`studio.scillarium.ottnavigator`, versionName `1.7.6.1`, versionCode `26110708`.
SHA-256: `407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570`.
El APK permanece fuera del repositorio; la ficha de firma/origen está en
[REA_SOURCE.md](REA_SOURCE.md).

Esta es extracción estática del artefacto identificado. No demuestra que una
preferencia tenga un control visible, que un cambio funcione en reproducción
ni que el valor declarado sea el valor efectivo de una instalación existente.

## R0.3 — adaptación verificable al binario real

El barrido de las definiciones de clase de los cuatro DEX no encuentra `Lcg/k4;`
ni `Ljc/a;`. No hay una implementación de `jc.a.a(long)` que se pueda atribuir a
este APK. El registro real identificado es `Lyy3;` en `classes3.dex`: 285 campos
con flag `ENUM` cuyo tipo es `Lyy3;`, inicializados en `yy3.<clinit>`.

El nombre `tools/decode_k4.py` conserva la ruta solicitada; el programa declara
la adaptación y rechaza un APK cuyo hash no coincida. Extrae 285 pares únicos
campo/clave y los ordinales 0–284. Los 275 del prompt eran una expectativa;
no son el conteo de este binario. No se ha demostrado cuáles serían las diez
entradas de diferencia frente a otro registro sin comparar aquel artefacto.

### Transformación exacta

Los nombres y las claves se obtienen de helpers de `classes4.dex` con firma
`a(int): String`. Cada helper contiene cuatro tablas estáticas:

| Campo | Tipo | Significado |
|---|---|---|
| `a` | `char[]` | Caracteres cifrados concatenados |
| `b` | `int[]` | Offset inicial de cada cadena |
| `c` | `int[]` | Longitud de cada cadena |
| `d` | `byte[]` | Máscara propia del helper |

La máscara adicional está en `assets/strings_index.dat`, de 256 bytes,
SHA-256 `62d05cbb7b6ee7b185b9e26ad99996d2d5f3b1d1797877a7d9b4fea44b6fc946`.
El bytecode `v64.d(int)` devuelve `asset[index & 255] & 255`; `v64.c(Context)`
comprueba que el asset tenga 256 bytes. El extractor lee esos mismos bytes del
ZIP y aplica esa validación sin cargar Android ni código nativo.

Para el helper `h`, la cadena de índice `i` y el carácter `j`:

```text
r = j % periodo_h
caracter = char16(
    a_h[b_h[i] + j]
    XOR (d_h[r] & 255)
    XOR strings_index[M_h[r] & 255]
)
```

`periodo_h` y la transformación del índice `M_h` se extraen del bytecode de cada
helper. No se fija una máscara universal. Por ejemplo, `a21.a` usa periodo 7 e
índice `r`; `z01.a` usa periodo 5 e índice `r + 1`. Los helpers alcanzados en esta
extracción tienen periodos 4, 5, 6, 7 u 8. No existen pares de `long` cifrado en
esta implementación: el argumento es un índice entero en las tablas.

El programa interpreta las operaciones DEX necesarias y contrasta cada cadena
con una segunda reconstrucción por tablas y XOR. La ejecución registrada hizo
3.245 contrastes coincidentes, incluyendo el escenario base y las cuatro
combinaciones de ramas de defaults. Los parámetros de cada helper, offsets,
longitudes de código y hashes de métodos están en
[evidence/rea0/key-methods.json](evidence/rea0/key-methods.json).

Frida no se utilizó ni es necesario para esta extracción. El APK no se parcheó,
no se volvió a firmar y no se ejecutó ninguna función de licencia.

## Defaults, tipos y límites

[KEYS_1761.tsv](KEYS_1761.tsv) contiene 285 registros. El constructor permite
valores declarados String, Integer o Boolean, además de un callback. Las
máscaras de parámetros Kotlin se aplican antes de registrar cada default.

| Tipo lógico declarado por el constructor | Registros |
|---|---:|
| BOOLEAN | 94 |
| INTEGER | 51 |
| STRING | 122 |
| NO_DECLARADO | 18 |

`NO_DECLARADO` significa que los campos String/Integer/Boolean son null; no
significa que haya fallado el descifrado de la clave. `yy3.F()` lee mediante
`SharedPreferences.getString`, por lo que la columna `storage_read_type` es
`STRING_NULLABLE`. Los consumidores disponen de conversiones a booleano,
número y lista; no se asigna un tipo lógico a partir del nombre de una clave.

El getter de default `yy3.D()` comprueba, en orden, un mapa de overrides, el
callback `g`, Integer, Boolean y finalmente String nullable. Por tanto:

- 267 filas tienen un valor de constructor resuelto estáticamente, incluidos
  valores null explícitos.
- 16 filas declaran un callback de default. La columna `default` registra su
  expresión y el valor de constructor; no presenta este último como el valor
  efectivo del callback. No se evaluaron condiciones de dispositivo o cuenta.
- Dos defaults dependen de condiciones explícitas del bytecode:
  `codec_exo_amf` es `SDK_INT < 26`; `codec_vlc_q` es 1 con menos de ocho
  procesadores disponibles y 2 con ocho o más.

Las 74 referencias a IDs de acciones se resolvieron comprobando que
`z03.getId()` lee el campo `b` asignado por su constructor. No se conservaron
como defaults dinámicos llamadas que en este APK son accesos constantes.

La clasificación inicial de cada clave es `PENDIENTE_RECONCILIACION_XML`.
La reconciliación de R0.5 debe asociarla mediante evidencia concreta o marcarla
`INTERNA` con el alcance de la búsqueda; la ausencia en páginas capturadas no
prueba que ninguna pantalla pueda exponerla.

## R0.4 — etiquetas default frente a español

`tools/extract_labels_1761.py` interpreta directamente `resources.arsc`:
string pools, paquetes y entradas String de configuraciones default y `es`
exactas. No convierte la salida de PowerShell ni sustituye caracteres Unicode
inválidos. Se mantienen el resource-id, el nombre y los dos textos; no se
infiere que cada recurso sea una opción del menú.

[LABELS_ES_EN.tsv](LABELS_ES_EN.tsv) tiene 1.713 recursos: 1.616 con ambas
configuraciones y 97 sin configuración `es`; no hay recursos exclusivos de `es`.
La presencia se cuenta por entrada del recurso, incluso si su texto es vacío.
Las otras variantes de región/script no se mezclan con `es`.

## Reproducción y evidencia de esta sesión

Desde la raíz del repositorio, con el APK fuera del árbol:

```powershell
python -X utf8 tools/decode_k4.py <ruta-al-apk> --output docs/KEYS_1761.tsv --receipt docs/evidence/rea0/keys-receipt.json
python -X utf8 tools/extract_labels_1761.py <ruta-al-apk> --output docs/LABELS_ES_EN.tsv --receipt docs/evidence/rea0/labels-receipt.json
```

Los recibos registran UTC, hash del APK, hash del script, contadores y hash de
salida. Los comandos se ejecutaron con salida 0 en esta sesión. No se borró ni
modificó `FeatureInventoryTest` para producir estos entregables.

Tres medidas siguen separadas: **285 claves**, **1.713 recursos de texto** y
**controles/páginas derivados del XML runtime**. Esta extracción no cierra por
sí sola el gate REA-0.
