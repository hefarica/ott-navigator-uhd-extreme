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
