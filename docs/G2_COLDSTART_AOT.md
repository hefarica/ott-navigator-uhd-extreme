# G2 — protocolo de cold start (AOT vs producto)

Fecha: 2026-12-13. Este documento define la medición; no declara PASS.

## Dato del dispositivo que decide

```
pm.dexopt.install     = speed-profile
pm.dexopt.bg-dexopt   = speed-profile
paquete              = arm: [status=verify] [reason=cmdline]
```

- `speed-profile` es el estado de instalación normal del Xiaomi; **`speed` completo
  no es el default**.
- El paquete medido está en `verify`: sin AOT forzado, el cold start observado es
  **~2,95 s, 0/5 < 2,5 s**.
- Por eso `t173` es **`MEASURED_WITH_AOT`**: 15/15 tras
  `cmd package compile -m speed -f`, pero **cold start de producto FAIL**.

## Definición de “cold start”

Proceso muerto (`am force-stop`) **y ART en el estado de instalación**, no “ART
tibio”. Antes de cada rama:

```
adb shell cmd package compile -m verify -f com.hfrc.ottnavigator.uhdextreme
```

Luego 15 lanzamientos consecutivos, sin calentamiento intermedio; cada muestra se
registra.

## Ramas obligatorias de t175

| Rama | Comando | Qué representa |
|---|---|---|
| `verify` | `cmd package compile -m verify -f <pkg>` | instalación limpia / usuario sideloaded |
| `speed-profile` | `cmd package compile -m speed-profile -f <pkg>` | estado normal de una instalación (`pm.dexopt.install`) |
| `speed` | `cmd package compile -m speed -f <pkg>` | extremo optimista, no el caso típico |

Cada rama: 15 muestras individuales, crash buffer vacío, sin ANR, mismo APK/sha,
y delta de `/data` + duración de compilación. Sin las tres ramas no hay veredicto.

## Regla de producto

El AOT **no cierra** el cold start de producto: lo aplaza. Un PASS con `speed` solo
puede ser `PROTOCOL_REQUIRED`, no PASS de instalación normal. Si se adopta AOT, debe
constar en:

1. instrucciones de instalación;
2. criterio de aceptación (“cold start medido tras AOT”);
3. recibo (`aot_state: speed | speed-profile | verify`).

`t174` aún no incluye `aot_state`; se añadirá solo si t175 acepta el protocolo.

## Resultado t175 — **REJECT del protocolo AOT**

Medición independiente en MiTV-AFMU1 (API34), mismo APK debug
`a7952b69…94f4c9` (12.801.714 B), reset `-m verify -f` antes de cada rama y 15
lanzamientos por rama:

| rama | compile | estado final | 15 marcas | <2500 ms |
|---|---|---|---|---:|
| verify | reset | `status=verify reason=cmdline` | 1475–1523 | **15/15** |
| speed-profile | Success, 1370 ms | `status=verify reason=cmdline` | 1482–1538 | **15/15** |
| speed | Success, 2201 ms | `status=verify reason=cmdline` | 1477–1545 | **15/15** |

- 45/45 <2500 ms; crash buffer vacío; `lastanr` no nombra el paquete.
- Los comandos `compile` devuelven `Success` pero el estado dexopt **sigue verify**: el AOT no
  se materializa en este paquete. Las tres ramas rinden igual, incluida verify.
- El baseline de t173 (~2,95 s, **0/5**) **no se reproduce**: verify da **15/15** y ~1,5 s.
- Por tanto se **rechaza** el AOT como evidencia de mejora de producto y no se acepta el PASS de
  t173; el cold start ya pasa sin AOT efectivo. No aplica `PROTOCOL_REQUIRED` (no solo speed pasa);
  lo rechazado es la atribución AOT y el baseline declarado.

Evidencia: `docs/devices/xiaomi-real/t175-aot-coldstart/`.

## t183 — PASS de cold start sin AOT

La verificación independiente aceptó:

- debug `a7952b69…`: verify **15/15** (1655–1753 ms); speed **15/15** (max 1782 ms), dexopt sigue `verify`.
- release no debuggable `e0b3b18f…`: verify **15/15** (645–790 ms).
- crash/ANR limpios; tests **331/0**.
- **AOT_UNAVAILABLE**; `compile` Success no materializa speed/speed-profile.
- **t173 0/5 / ~2,95 s no reproducido**; causa NO CONCLUYENTE.
- Veredicto: **REJECT AOT; cold start PASS sin AOT** en este Xiaomi. El “FAIL 2,95 s” de t173 queda
  como histórico, no como estado vigente. No se declara AOT, 4K, HDR ni calidad visual.

Evidencia: `docs/devices/xiaomi-real/t183-coldstart-verify/`.
