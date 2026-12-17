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

## Panel real `line.mytvtvone.com` (emulador) — 2026-12-11

Tras corregir la política de cleartext (el panel es HTTP), el techo de 8 MiB (la lista real
son 26.525 canales / ~9,3 MB) y los tipos reales del panel (`category_ids` enteros,
`epg_channel_id`/`category_id` nulos, `tv_archive_duration` como string en 434 canales):

- **Login en la app**: HTTP 200, `auth=1`, **737 categorías**, **26.525 canales**, sesión
  guardada cifrada. Con `max_connections=1` las pruebas fueron serializadas.
- **Persistencia**: tras `am force-stop` + relanzar, la app **reconecta sola** con las
  credenciales cifradas y vuelve a 737/26.525 sin pulsar Connect (fix `13275e9`).
- **Primer frame de canal real**: `UHDSWITCH requested 03:32:40.326` → primer `PLAYING`
  observado `03:32:46.556` (**~6,2 s**; no cumple <4 s en emulador).
- **Soak 10 min** (CSV `docs/devices/evidence/emulator-real-ts-soak-20261211.csv`): buffer
  **~30 s** sostenido tras el arranque, RSS **134–160 MB**, **dropped 0**, thermal `NONE`,
  `video/avc`; 2 micro-BUFFERING al principio y recuperación. Sin crash/ANR de la app.
- **No ejecutado**: 30 min/2 h, M3U8 real, zap 50, corte de red, Fire TV/Xiaomi físico.
- **Intento de 30 min abortado por el emulador, no por la app**: `wlan0` se desconectó y
  reconectó a las `04:04:11`; el buffer quedó congelado en 6,5 s y el player siguió en
  BUFFERING sin errores de código. Se reanudará cuando la red del emulador sea estable.
- HTTPS del panel :25463 sigue **cerrado**; las credenciales viajan por HTTP porque el
  proveedor no ofrece HTTPS operativo (documentado como riesgo, cifradas en reposo).

## Sesión real >30 min con auto-recuperación (fix ENDED, 2026-12-11)

- Sesión `04:32 → 05:03` (≈31 min) del mismo canal real; el proveedor cerró el stream a las
  `04:46:41` (STATE_ENDED) y la app ejecutó **`switch result=live_ended_retry_1`**, volviendo
  a PLAYING sin crash ni diálogo. Fix `4b0a6f6` (solo URLs `/live/`; VOD/catch-up quedan ENDED).
- Muestras cada 30 s: buffer **~30 s** sostenido (única caída a 12,8 s en la reconexión),
  RSS **128–217 MB**, **dropped 0**, thermal `NONE`, `video/avc`; 0 crashes/ANR de la app.
- CSVs: `docs/devices/evidence/emulator-real-ended-retry-20261211.csv` (20 min) y
  `docs/devices/evidence/emulator-real-ts-30min-20261211.csv` (10 min de extensión).
- **Primer frame**: ~6,2 s en el arranque inicial (no cumple <4 s en emulador).
- **No ejecutado**: M3U8 real, zap 50, corte de red 10 s, 2 h, sticks físicos.

## M3U8 real (2026-12-11) — fix redirect y soak 10 min

- Primer intento: la app recibía **`FORBIDDEN (HTTP 403)`** en el datasource HLS, mientras el
  host con `curl -L` y los mismos headers obtenía **200 `application/x-mpegURL`** tras el 302
  al CDN tokenizado. Causa: Java seguía el 302 por su cuenta y perdía los headers custom.
- Fix **`3197863`**: `instanceFollowRedirects=false` y el engine sigue hasta 5 saltos 3xx
  manualmente, reaplicando User-Agent/Accept/headers y el permiso de conexión única.
- Tras el fix: **HLS real PLAYING**. Soak 10 min (CSV
  `docs/devices/evidence/emulator-real-hls-soak-20261211.csv`): buffer **22–35 s**, RSS
  **133–155 MB**, **dropped 0**, `video/avc`, dos micro-BUFFERING recuperados, 0 crashes/ANR.
- **Corte de red 10 s** (`svc wifi disable`→`enable`) durante HLS: siguió **PLAYING**, el
  buffer bajó de ~30 s a ~27 s y se recuperó a ~34 s, sin diálogo de error ni crash.
- Pendiente: M3U8 30 min, primer frame HLS medido con precisión, 2 h y sticks.
- Evidencia UI: `docs/devices/evidence/emulator-ui-hls-*.xml`.

## G5 — 50 zaps reales (2026-12-11)

- 50 `stream_id` reales del panel; cada switch se envió al receiver debug explícito
  (`DEBUG_COMMAND --es cmd play --es format ts`) con 1,2 s de separación, serializado por
  `SerialSwitchQueue`, `max_connections=1`.
- Resultado: **50/50 `UHDSWITCH requested reason=url format=MPEG_TS`**, **0** errores 403/404/
  timeout, **0** crashes, proceso vivo; sesión de panel intacta (`connected: 737/26.525`).
- Tras estabilizar, el canal final volvió a **PLAYING** (buffer ~19 s, RSS 145 MB, dropped 0).
- **20 cambios de calidad/variante**: comando debug `quality` (equivalente a PROG_BLUE) 20
  veces sobre el canal real; **20/20 `UHDSWITCH switch result=quality`** alternando
  `rung=0 ceiling 1920x1080@30` y `rung=1 720p`; el stream siguió **PLAYING** (buffer ~30 s,
  RSS 137 MB, dropped 0), sin crash. No se capturó pantalla por cada cambio ni se midió audio;
  no es conmutación de variante HLS con IDR (Media3 1.8.1 no expone IDR).
- **No verificado**: captura visual/audio por cambio individual y los 50 zaps + 20 cambios en
  los sticks físicos.
- Log: `docs/devices/evidence/emulator-zap50-20261211.txt` y
  `docs/devices/evidence/emulator-quality20-20261211.txt`; IDs:
  `docs/devices/evidence/real-zap50-channels.txt`; UI:
  `docs/devices/evidence/emulator-ui-zap50.xml`; screenshot:
  `docs/devices/evidence/emulator-quality20.png`.

## Soak largo >3 h en emulador (2026-12-11) — duración registrada, dropped INDETERMINADO

- Proceso `13767` desde `07:04:19` hasta `10:53:34` (**≈3 h 49 min**) en PLAYING, con buffer
  **24–31 s**, RSS **146–156 MB**, thermal `NONE`, **0 crashes/ANR** de la app.
- `droppedFrames` acumulado 12.819, PERO la repetición limpia posterior (proceso `14679`,
  10:56–11:06) recibió **5 `channel_up` externos en 5 s** (`10:58:50–55`, canales 2→6,
  HLS/TS alternos) y el player quedó BUFFERING. Ese input no es de la app; **el dropped de la
  sesión larga no se puede atribuir a la app: INDETERMINADO, no FAIL**.
- Por tanto: duración >2 h y estabilidad básica registradas, pero el criterio
  `dropped <0,5 %` queda **INDETERMINADO** hasta una sesión aislada (segundo AVD sin
  interacción o stick físico).
- CSV: `docs/devices/evidence/emulator-2h-soak-20261211.csv` (sesión larga) y
  `docs/devices/evidence/emulator-clean-ucl-10min-20261211.csv` (contaminada); UI:
  `emulator-ui-3h.xml`, `emulator-ui-external-input.xml`.

### Intentos de AVD aislado (2026-12-11)

- Primer intento: el AVD exigió **7.372,80 MB** de userdata con **6,95 GB** libres;
  `dataPartition.size=2G`, `-partition-size 2000`, `-data` de 2 GB y `-no-window` no
  completaron el boot (`bind: not connected`, adb offline).
- Segundo intento: se liberaron caché Gradle y `build/` (**disco 9,90 GB**) y el AVD
  **sí arrancó**, headless y con ventana. Se instaló el debug APK y se lanzó el HLS real por
  extra de test: `UHDSWITCH requested format=HLS`, pero quedó en **BUFFERING** (buffer
  creciendo 5–15 s, **dropped 0**, RSS ~80 MB), sin llegar a PLAYING.
- Causa probable: **dos emuladores compitiendo** en el mismo host y AVD de **2 GB** (el
  sistema reporta `TWO_GB`); el emulador principal sí reproduce. No es una muestra válida de
  G4.
- AVD y procesos eliminados; disco recuperado a **9,89 GB**. Se borraron caché Gradle y
  `build/` (los APK quedan en `dist/`); un build local futuro requiere re-descarga.
- **Conclusión**: sin host exclusivo (un solo emulador) o stick físico, dropped/2 h siguen
  **INDETERMINADOS**; no se marca PASS.

