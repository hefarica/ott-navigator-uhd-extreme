# t190 — Línea base en dispositivo del resaltado congelado (REPRO)

**Tarea:** t2 · **Rol:** device-evidence-engineer · **Intento:** 1 (`a2abf012-5349-40d8-ac39-3a5f0e9ddd22`)
**Fecha de captura válida:** 2026-12-12 23:33 (America/Bogota, UTC-5)
**Veredicto de la línea base:** **DEFECTO REPRODUCIDO** con correlación píxel + foco funcional en una toma auto-verificada. La secuencia DPAD multi-movimiento quedó **NOT COMPUTED** por interferencia medida de otro operador (ver `INTERFERENCE.md`), no por falta de método.

---

## 0. Confirmación exigida: el elemento realmente enfocado NO tiene ningún indicador

> En la toma válida, el nodo con `focused="true"` es **`Emisión en directo`**, y ese elemento **no dibuja absolutamente ningún indicador de foco**: icono y etiqueta en gris `#989898`, **0 píxeles** del color de foco (`#D7C49A`) dentro del contenido. Lo confirmé con recorte 4× (`probes/crop_tile.png`), no por percepción del preview. No existe "indicador correcto + doble indicador": existen **dos decoraciones estáticas** (relleno en Power, contorno en Reproduciendo) y **cero indicadores** sobre el foco real.

Corrección fail-honest registrada: en mi primera lectura del preview creí ver un contorno sobre el tile enfocado. **Era falso** — era el rectángulo del propio icono de TV. Queda declarado aquí porque una lectura de preview no es una medición.

---

## 1. Identidad del dispositivo y del binario (medida, no asumida)

| Dato | Valor | Comando |
|---|---|---|
| Serial | `192.168.1.2:5555` (transport_id 602) | `adb devices -l` |
| `ro.product.model` | `MiTV-AFMU1` | `getprop ro.product.model` |
| `ro.product.device` | `twilight` | `getprop ro.product.device` |
| Android / SDK | `14` / `34` | `getprop ro.build.version.release`, `…sdk` |
| Fingerprint | `Xiaomi/adastra/twilight:14/UKG3.250826.001/V816.0.12.0.UZFAATK:user/release-keys` | `getprop ro.build.fingerprint` |
| Pantalla | física `3840x2160`, **override `1920x1080`**, densidad `320` | `wm size; wm density` |
| Paquete | **`com.hfrc.ottnavigator.uhdextreme`** (confirmado por `pm list packages -3`) | — |
| versionName / versionCode | `0.1.0-phase1-base` / `1` | `dumpsys package …` |
| minSdk / targetSdk | `23` / `36` | `dumpsys package …` |
| APK instalada | `base.apk`, **12 767 383 B**, sha256 **`f87b0d481237e8a47a83dd6df6cff376e35d1181a1b5b7cb0d998ab9eec8d42f`** | `sha256sum` en dispositivo |

**Discrepancia declarada (no es un descuido, es un hecho):** `RESOURCE-LEASES.json` registra el candidato DS-06 como `apk_sha256 632DFE4F…23814C27`, `2 516 487 B`. La APK **instalada no es ese candidato**: es otro build, 12.7 MB. La línea base describe **lo que está instalado**, que es `f87b0d48…`. Si t4 instala otro APK, esta línea base deja de aplicar y debe re-medirse.

Nota menor de identidad: `adb devices -l` reporta `model:MiTV_AFMU1` (guion bajo) mientras `getprop ro.product.model` devuelve `MiTV-AFMU1` (guion). Se registran ambos crudos; no se normaliza ninguno.

---

## 2. Ruta reproducible (comandos exactos)

La app arranca en una superficie de banco de pruebas **`SPEC-INAPP-4K`** que **cicla sola** (observado: `480p4x3 SAR 0.888889` → `720p_SDR SAR 1`) y **no expone nodo enfocado**. Home se alcanza con el control `‹ Inicio` de esa superficie.

```bat
set ADB=C:\Android\platform-tools\adb.exe
set D=192.168.1.2:5555

:: 0) identidad
%ADB% -s %D% shell "getprop ro.build.version.release; getprop ro.product.model"
%ADB% -s %D% shell "dumpsys package com.hfrc.ottnavigator.uhdextreme" | findstr /C:"versionName" /C:"versionCode"

:: 1) llegar a Home (tap sobre el control '<  Inicio' de la superficie SPEC)
%ADB% -s %D% shell "input tap 180 1009"
::    Home confirmado cuando el dump contiene un nodo content-desc="Inicio" clickable=true

:: 2) capturar la toma de evidencia
%ADB% -s %D% shell "screencap -p /sdcard/shot.png; uiautomator dump /sdcard/dump.xml"
%ADB% -s %D% pull /sdcard/shot.png probes\probe_after_inicio.png
%ADB% -s %D% pull /sdcard/dump.xml  probes\probe_after_inicio.xml

:: 3) medir el PNG contra los colores del código
python tools\focus_probe.py probes
```

La toma es **estable**: 4 muestras posteriores (+2, +15, +30, +60 s) devuelven un XML **byte-idéntico** (`18fcb8fc…`), es decir, la superficie Home no deriva por sí sola. Eso hace la toma repetible, y también acota lo que prueba (ver §5).

---

## 3. La toma de divergencia (evidencia primaria)

- **PNG:** `probes/probe_after_inicio.png` — 1 026 400 B, 1920×1080, sha256 **`b8b8a0bcd8af3d22f1d7290a85d038cc583e95710c9ec1ada32d905b18423dc0`**
- **XML:** `probes/probe_after_inicio.xml` — 17 282 B, sha256 **`18fcb8fc51771bfa479b8f36e1aeca6d8d7bf8eff7c3e07e0b179ceed1e922f0`**

### 3.1 Foco funcional (fuente: XML de uiautomator)

```
focused="true"  content-desc="Emisión en directo"  class=android.view.View
clickable=true  bounds=[726,390][906,599]
```
Es **el único** nodo con `focused="true"` en el árbol (48 nodos).

### 3.2 Resaltado visual (fuente: píxeles del PNG)

| Superficie | Qué dibuja | Medición |
|---|---|---|
| **Rail slot 6** (glifo *power* `\uE8AC`, `content-desc="Inicio"`), bounds `[0,446][85,542]` | **relleno** `#5C5D63` + glifo dorado `#D7C49A` | banda de relleno en columna x=8: **y 458…529**; 122 px dorados en el rail |
| **Tile enfocado** `Emisión en directo`, bounds `[726,390][906,599]` | **nada** | **0 px** de `#D7C49A` en el contenido (`content_gold_box = null`) |
| **`▣ Reproduciendo`**, bounds `[172,982][372,1020]` | **contorno** permanente `#807663` | bbox del contorno `[144,966][399,1035]`, **1 288 px** |

### 3.3 El relleno es matemáticamente `railSelected`, no una suposición

`OriginalLook.rail = 0xE635363D` compone sobre pantalla como `#32343A` (medido). `railSelected = 0x33FFFFFF` es blanco al 20 %:
`0x32·0.8 + 0xFF·0.2 = 0x5B/0x5C` → **`#5C5D63` medido**. La banda cae dentro de los bounds del slot 6. La atribución es aritmética, no interpretativa.

### 3.4 El relleno congelado es invisible para accesibilidad

El nodo del rail slot 6 expone `selected="false"` y `focused="false"` en el árbol de uiautomator, aunque en píxeles muestre relleno y glifo dorado. Es decir, el estado `selected` que pinta el relleno es **interno de la app y no se publica como estado de accesibilidad**. Consecuencia práctica: ninguna herramienta de accesibilidad, ningún lector de pantalla y ningún `dumpsys` pueden detectar este indicador; **solo los píxeles lo muestran**. Por eso la línea base de este defecto tiene que ser visual, y por eso el operador lo describió desde una foto.


---

## 4. Tabla movimiento → foco → resaltado

| # | keyevent | Nodo `focused="true"` | Resaltado visual observado | ¿Divergen? | Estado |
|---|---|---|---|---|---|
| 0 | *(ninguno)* | `Emisión en directo` `[726,390][906,599]` | relleno en slot 6 (Power) + contorno en Reproduciendo; **ninguno** sobre el foco | **SÍ** | **MEDIDO** |
| 1 | `KEYCODE_DPAD_LEFT` (21) | — | — | — | **NOT COMPUTED** |
| 2…24 | `UP/UP/UP/UP/UP/UP/UP/DOWN×6/RIGHT/RIGHT/DOWN/DOWN/LEFT/LEFT/UP/UP/RIGHT/RIGHT` | — | — | — | **NOT COMPUTED** |

**Razón medida del NOT COMPUTED (movimientos 1…24):** entre el paso 0 y el paso 1 el paquete fue **force-stopeado por un tercero** y relanzado. No hubo crash. Ver `INTERFERENCE.md` §1 con el log. Un evento DPAD enviado no es prueba de que el resaltado se movió; y aquí ni siquiera se puede afirmar que el foco se movió, porque el proceso murió antes de la captura.

---

## 5. Por qué esto demuestra el defecto y qué NO demuestra

**Demuestra (medido, una toma):** en un mismo instante, el foco funcional está en `Emisión en directo` mientras el único relleno de "selección" está en el slot de Power, y el elemento enfocado no tiene indicador. Foco funcional ≠ resaltado visual. Es exactamente el defecto reportado.

**Demuestra (estático, con cita):** el relleno **no puede** seguir al foco por construcción, porque está atado a la *selección de panel*, no al foco:

- `OriginalHome.kt:509` — `selected = selected == slot.third` (slot 6 → `HomePanel.HOME`)
- `OriginalHome.kt:590-596` — `when { selected -> OriginalLook.railSelected; focused -> Color.White.copy(alpha = 0.10f); else -> Color.Transparent }`
- `OriginalHome.kt:626` — glifo `accentBright` si `selected || focused`
- `OriginalHome.kt:994` — `MiniPlaying`: `border(1.dp, OriginalLook.accent)` **sin ninguna condición de foco**
- `OriginalHome.kt:161-162` — `panel` y `selectedRail` nacen en `HomePanel.HOME`

**NO demuestra:** que el relleno persista a lo largo de N movimientos reales. Esa parte es **NOT COMPUTED** y es precisamente lo que debe medir t5 con ventana exclusiva. Tampoco mide tiempos de transición (objetivo 80-120 ms): eso pertenece a t5, no a t2.

---

## 6. Artefactos y validez

| Archivo | sha256 | Validez |
|---|---|---|
| `probes/probe_after_inicio.png` | `b8b8a0bc…423dc0` | **VÁLIDO** — toma de divergencia |
| `probes/probe_after_inicio.xml` | `18fcb8fc…e922f0` | **VÁLIDO** — foco funcional |
| `probes/home_persist_{2,15,30,60}.xml` | `18fcb8fc…e922f0` (los 4) | **VÁLIDO** — estabilidad de la superficie a +2/15/30/60 s |
| `probes/crop_rail.png`, `crop_tile.png`, `crop_playing.png` | — | **VÁLIDO** — recortes 4× de la toma válida (soporte visual) |
| `shots/shot_000.png` | `0247f54a…` | **INVÁLIDO** — Prime Video en primer plano (interferencia) |
| `shots/shot_001.png` | `da0de9a0…` | **INVÁLIDO** — launcher de Android TV (interferencia) |
| `dumps/dump_001.xml` | `23baf535…` | **INVÁLIDO** — launcher, 70 nodos |
| `shots/shot_002…010.png` | `fd158591…` (idénticos) | **INVÁLIDO** — superficie `SPEC-INAPP-4K`, sin foco |
| `shots/shot_011…024.png` | `a2895b1f…` (idénticos) | **INVÁLIDO** — superficie `SPEC-INAPP-4K`, sin foco |
| `dumps/dump_002…024.xml` | `7164dda8…` (idénticos) | **INVÁLIDO** — 0 nodos enfocados |
| `steps.tsv` | `3b33359c…` | Registro del run 1 (inválido, se conserva como traza) |
| `steps_guarded.tsv` | `9d8d519b…` | Registro del run 3, abortado en el gate de preámbulo |
| `tools/focus_probe.py` | — | Detector píxel (reusable por t5) |
| `tools/dpad_capture.ps1`, `tools/dpad_capture_guarded.ps1` | — | Drivers; el *guarded* contiene el gate pid/sha256/superficie |

Los frames inválidos **se conservan**, no se borran: son la prueba de la interferencia y permiten auditar por qué se descartaron.

---

## 7. Receta para re-ejecutar con ventana exclusiva (heredable a t5)

1. Confirmar que la APK instalada sigue siendo `f87b0d48…`. Si cambió, esta línea base no aplica.
2. `input tap 180 1009` → confirmar Home por presencia de `content-desc="Inicio"` clickable.
3. Por cada movimiento: `input keyevent <21|22|19|20>` → esperar ≥380 ms → `screencap` + `uiautomator dump` en **una sola invocación** `adb shell`.
4. Extraer de cada XML el nodo `focused="true"`; de cada PNG, la banda de relleno en x=8 y el bbox dorado del contenido con `tools/focus_probe.py`.
5. Descartar el paso si cambió el pid del paquete, si cambió `wm size`/`wm density`, o si el dump no contiene el rail.

**No se envió ningún keyevent sin captura, y no se envió ningún `input` a ciegas tras detectar a otro operador.** El último tap a ciegas (180,1009) ocurrió a las 23:39 y cayó en Prime Video; se reporta como efecto colateral medido, no como parte del método.

---

## 8. Limitaciones declaradas

1. La secuencia DPAD multi-movimiento es **NOT COMPUTED** (interferencia medida, §4).
2. No se midió tiempo de transición ni cobertura de superficies: **fuera de alcance de t2**.
3. Una sola toma válida de la superficie Home: alcanza para probar divergencia, **no** para estadística de persistencia.
4. No se abrió ningún stream del proveedor (`new_streams_allowed=false` respetado); no se reinició el dispositivo; no se usó `adb kill-server`; no se instaló ni desinstaló nada.

---

## 9. Proveniencia del binario base (declaración exigida por el capitán, 2026-12-12)

Decisión vinculante del capitán: **el binario que gobierna t5 es la APK firmada que produzca t4**. La `f87b0d48…` instalada es la referencia **"antes" (estado roto)**, no el objeto de la certificación. El candidato DS-06 `632DFE4F…` **no aplica** a esta misión.

La comparación antes/después **cruza por definición un cambio de binario**. Se declaran los dos SHA-256:

| Rol | sha256 | Bytes | Variante | ABI |
|---|---|---|---|---|
| **ANTES** (estado roto, esta línea base) | `f87b0d481237e8a47a83dd6df6cff376e35d1181a1b5b7cb0d998ab9eec8d42f` | 12 767 383 | `baseDebug` | `armeabi-v7a` |
| **DESPUÉS** (objeto de certificación) | *pendiente — lo produce t4* | — | — | — |

### 9.1 Proveniencia a ARTEFACTO: **VERIFICADA** (identidad de bytes)

La APK instalada es **byte-idéntica** a un artefacto de build local:

- Archivo: `app/port/app/build/outputs/apk/base/debug/app-base-armeabi-v7a-debug.apk`
- sha256 `f87b0d481237e8a47a83dd6df6cff376e35d1181a1b5b7cb0d998ab9eec8d42f`, 12 767 383 B → **coincide exactamente** con el `sha256sum` extraído del dispositivo.
- `output-metadata.json` del mismo directorio: `applicationId com.hfrc.ottnavigator.uhdextreme`, `variantName baseDebug`, filtro ABI `armeabi-v7a`, `versionCode 1`, `versionName 0.1.0-phase1-base` → **coincide** con `dumpsys package` en el dispositivo.
- Cronología: artefactos con mtime `23:22:57`; `lastUpdateTime` del dispositivo `23:23:24` (27 s después).

Conclusión: el binario instalado **es** ese artefacto. No es una suposición por tamaño ni por versionName: es igualdad de SHA-256.

### 9.2 Proveniencia a ÁRBOL DE CÓDIGO: **NO VERIFICADA** — y hay una contradicción medida

No existe registro de build que ligue el APK a un commit. Y la evidencia medida **excluye** el HEAD actual como origen del build:

- `app/port` es repositorio git, rama `fix/playback`.
- `HEAD = 2d4c4a5d3fab759e118142b930ae7125f6662b35`, commit **2026-12-12T23:26:04** (`docs(adr): extend D5 to t180-t191`).
- El APK se construyó a las **23:22:57**: **3 min 7 s ANTES** del commit HEAD.
- El árbol de trabajo tiene **56 archivos sucios**.

Por tanto el árbol fuente exacto que produjo `f87b0d48…` **no es reconstruible** desde el estado actual del workspace. Se declara **NO VERIFICADA** y no se rellena el hueco con una suposición. Consecuencia para t5: la comparación antes/después **no puede atribuir la diferencia a un único cambio de código**, porque el "antes" no está anclado a un árbol. Solo puede atribuirse a "otro binario", que es justo lo que se certifica.

### 9.3 ABI: el dispositivo es de 32 bits — hallazgo accionable para t4

```
ro.product.cpu.abi        = armeabi-v7a
ro.product.cpu.abilist    = armeabi-v7a,armeabi
ro.product.cpu.abilist64  = (vacío)
```

El MiTV-AFMU1 tiene userspace **solo 32 bits**. La variante instalada y correcta es **`armeabi-v7a`**. Implicación medida:

> Si t4 produce únicamente el split `arm64-v8a` (o un APK sin `armeabi-v7a`), la instalación en este dispositivo **fallará por ABIs no coincidentes**. t4 debe entregar el split `armeabi-v7a` o un APK universal.

Y como el "antes" es `baseDebug` y el "después" será presumiblemente `release`, la comparación cruza **también tipo de build** (debug 12.77 MB → release ≈2.59 MB). Se declara para que nadie atribuya al foco lo que es empaquetado.

### 9.4 Prueba dura de identidad obligatoria en t5 (nueva)

No se confiará en `versionName`. Tras instalar:

```bat
%ADB% -s %D% shell "pm path com.hfrc.ottnavigator.uhdextreme"
%ADB% -s %D% pull <base.apk del dispositivo> installed-base.apk
certutil -hashfile installed-base.apk SHA256
```

El sha256 del APK **realmente instalado** debe ser **EXACTAMENTE** el del artefacto firmado de t4. Si no coincide, **t5 es INVÁLIDO** aunque todo se vea bien en pantalla. Esta comprobación se registra junto a los gates de ventana.

