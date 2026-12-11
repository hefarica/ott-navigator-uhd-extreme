# PLAYBACK_TEST — primera reproducción real (emulador) — 2026-12-11

> **Alcance:** emulador Android genérico, NO los sticks. Este documento no convierte ninguna
> fila de Xiaomi/Fire TV en PASS. La app original (`studio.scillarium.ottnavigator`) también está
> instalada en el mismo emulador; puede haber interacción externa durante las pruebas.

## Entorno

| elemento | valor |
|---|---|
| dispositivo | `emulator-5568`, `sdk_gphone64_x86_64` |
| Android | 13 / API 33 (`userdebug`), ABI `x86_64` |
| RAM | 4 GB (`MemTotal 4007912 kB`) |
| GMS | presente (no es el target sin GMS) |
| APK | base **x86_64 debug** 12.317.207 B sha256 `1B2F37BE…DA9917F` (con el fix de datasource) |
| fixture | PC host `http://10.0.2.2:18080/live.ts` — H.264 Main 720p30 + AAC; servidor `tsClients` confirmado |
| comando | `adb shell am start -n com.hfrc.ottnavigator.uhdextreme/.MainActivity -e uhdextreme.test.url http://10.0.2.2:18080/live.ts` |

## Cold start (5 arranques, force-stop + `am start -W`)

`3911, 3648, 3648, 2526, 2851 ms` → mediana **3648 ms**, **0/5 < 2500 ms**.
Sin crash de la app, sin ANR de la app, sin diálogo de permisos inesperado. El `lastanr`
del sistema pertenece a `nexuslauncher`/gesture monitor, no a nuestra app. G2 sigue **FAIL**
en emulador por el objetivo de cold start.

## Primer frame TS y soak

- Inicio de actividad: `02:41:54.649`; servicio conectado `02:42:01.379`.
- Error transitorio del codec del emulador (`MediaCodec UNKNOWN_ERROR` en STARTING,
  `02:42:11`); tras el fallback, **PLAYING observado a las `02:43:11.586`** con
  `bufferMs=29286`, RSS **76 MB**, `droppedFrames=0`, `codecMime=video/avc`.
- Soak con muestreo cada 30 s (CSV `docs/devices/evidence/emulator-ts-soak-20261211.csv`):
  11 muestras entre `02:44` y `02:49:53`. Buffer osciló **14–30 s**; RSS **75–90 MB**;
  `droppedFrames` creció **50 → 245**; estado `PLAYING`/`BUFFERING`/`IDLE`; thermal `NONE`.
- A las `02:49:53` la app dejó de emitir `UHDSTATS` y el proceso desapareció; a las
  `02:51:54` el sistema arrancó la **app original** `studio.scillarium.ottnavigator`.
  No hay crash Java de nuestra app en `logcat -b crash`; la causa exacta de la salida
  queda **INDETERMINADA** (posible cierre por interacción con la app original/sistema).
- **No se alcanzaron** los umbrales de "perfecto": dropped creciente, buffer <30 s sostenido,
  y no hay 30 min/2 h. HLS, zap 50 y corte de red **no se ejecutaron**.

## Bug real encontrado y corregido

Antes del fix, cada reintento del datasource terminaba en
`ResilientHttpException: UNEXPECTED: cancelled` y el player quedaba en BUFFERING infinito.
Causa: `ResilientDataSource.close()` cancelaba el `ResilientHttpEngine`, pero Media3 reutiliza
la misma instancia de `DataSource` en el siguiente intento; el motor cancelado era terminal.
Fix `14e55a5`: **un engine nuevo por `open()`**; tras el fix el TS llegó a PLAYING y mantuvo
buffer/RSS estables durante la ventana medida. `:app:testBaseDebugUnitTest` y
`:app:assembleBaseDebug` verdes tras el cambio.

## Veredicto

**Emulador genérico: reproducción real conseguida y bug corregido; soak parcial inestable.**
Sticks Xiaomi/Fire TV: **INDETERMINADOS** (ADB Xiaomi offline, Fire TV ausente). No se reclama
G4/G5/G6 PASS; no se reclama 2 h; no se reclama el objetivo <4 s de primer frame (el PLAYING
observado fue ~69 s después del servicio, con un fallo transitorio de codec del emulador).
