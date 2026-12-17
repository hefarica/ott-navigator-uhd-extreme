# G4 — camino de reproducción (playback path)

Fecha: **2026-12-10 (America/Bogota)**. Rama `fix/playback`. Serie de commits de G4:
`3aa055e` (forma real del panel), `46a2cfe` (datasource resiliente), `7676f74` (buffer,
conexión única y cola de cambios). Las líneas `archivo:línea` de este documento se refieren a
`7676f74`; si un commit posterior las mueve, se actualiza este documento en el mismo commit.

Este documento responde, con anclas verificables, qué abre una URL, qué ExoPlayer se construye,
qué LoadControl usa, qué ABR/track selector, qué datasource, qué pasa en 403/404/timeout, qué
libera la conexión previa con `max_connections=1`, qué falta y cómo fluye ingest→playback→service.

## 1. Flujo ingest → playback → service

| paso | archivo:línea | qué hace |
|---|---|---|
| 1. UI Live/EPG | `app/src/main/kotlin/.../ui/IngestScreen.kt:281` | botón **Play live** → `actions.ingestPlayLive(stream.streamId)` |
| 1b. Catch-up | `.../ui/IngestScreen.kt:291,327` | el botón **Catch-up** por listing llama `actions.ingestPlayCatchUp(streamId, listingId)` |
| 2. Activity | `.../MainActivity.kt:126,130` | acciones que piden al `IngestController` la URL/forma de reproducción |
| 3. Request | `.../ingest/IngestController.kt:251,267` | `liveRequest()` / `catchUpRequest()` construyen el `IngestPlaybackRequest` (URL + `StreamFormat`); sin credenciales en código |
| 4. PlayerEngine | `.../MainActivity.kt:296,317` → `.../ingest/IngestionPlayerEngine.kt:44` | `PlayerEngine.prepare(MediaSpec, profile)` del adaptador sobre el `PlaybackController` existente (un solo reproductor) |
| 5. Controller | `.../playback/PlaybackController.kt:239` (`playUrl`) → `:353` (`startPlayback`) | fija URL/formato, publica placeholder y encola el cambio |
| 6. Cola | `.../playback/PlaybackController.kt:134` + `.../playback/SerialSwitchQueue.kt:25` | un solo cambio en vuelo; zaps/recalidades rápidos se coalescen al último |
| 7. Aplicar | `.../playback/PlaybackController.kt:368` (`applyPlayback`) | `stop()` de la fuente anterior (`:373`), `setMediaSource` (`:377`), `prepare()` y `play()` |
| 8. Datasource | `.../playback/net/ResilientDataSource.kt:29` → `.../playback/net/ResilientHttpEngine.kt:46` | abre la URL con la política resiliente y el límite de conexión |
| 9. Service | `.../PlaybackService.kt:50,64` | crea el `PlaybackController` único en el servicio en primer plano; recibe `maxConnections` del panel (`IngestController.kt:96,109`) |

El servicio es el dueño del ciclo de vida del `ExoPlayer`; la actividad solo enlaza y muestra el
`PlayerView`. El catch-up no crea otro reproductor ni otro motor: usa el mismo adaptador
`PlayerEngine` y el mismo `PlaybackController`.

## 2. Qué abre la URL y qué ExoPlayer se construye

- Fuente: `PlaybackController.kt:394` (`buildMediaSource`). `.m3u8` → `HlsMediaSource.Factory`
  (`:396-398`); TS/MP4/desconocido → `ProgressiveMediaSource.Factory` (`:399-403`). Ambas reciben
  el `dataSourceFactory` de `:126`, que envuelve al datasource resiliente (`:117`).
- ExoPlayer: `PlaybackController.kt:136-141` — `ExoPlayer.Builder(context, ProbeRenderersFactory)`,
  `DefaultTrackSelector` (`:132`), `DefaultLoadControl` (`:138`), `setWakeMode(WAKE_MODE)`,
  `setHandleAudioBecomingNoisy`. Una única instancia; no hay pool de reproductores.
- Renderers de audio: `ProbeRenderersFactory` (`:556-600`) construye `DefaultAudioSink` con
  `AudioCapabilities` a partir de los encodings que el probe anunció (PCM siempre; AC3/E-AC3/Atmos
  solo si el sink los anunció). No se habilita tunneling ni `KEY_OPERATING_RATE` en ningún sitio.

## 3. LoadControl, buffer y pre-roll

- Números: `app/src/main/kotlin/.../playback/PlaybackBufferPlan.kt:30`
  (`PlaybackBufferPlan.forProfile`), consumidos en `PlaybackController.kt:415`
  (`buildLoadControl`).
- `minBufferMs` = `Mechanics.Budget.target_buffer_seconds_floor` (30 s).
- `maxBufferMs` = el resultado de `BudgetPolicy.bufferPlan` (intención 90 s, techo real por
  RAM/caché) acotado a `[floor, target_buffer_seconds_cap]`. En el perfil 2 GB el test obtiene
  **30 s** porque 32 MiB de caché a 24 Mbps dan ~11 s → suelo de 30 s
  (`PlaybackBufferPlanTest`); con un perfil 4 GB y 4 Mbps el cap de **90 s** se alcanza.
- `bufferForPlaybackMs` y `bufferForPlaybackAfterRebufferMs` = `panicBufferSeconds` (**15 s**), que
  es el pre-roll de esta app.
- `targetBufferBytes` = byte count positivo explícito de `BudgetPolicy`; `-1` es imposible
  (`require` en `PlaybackBufferPlan.kt:37-46` y test `PlaybackBufferPlanTest` con perfil 2 GB).
- El buffer nunca usa memoria ilimitada: el techo de bytes es el caché del perfil (32/48/64 MiB).

## 4. ABR y selector de pistas

- Selector: `DefaultTrackSelector` (`PlaybackController.kt:132`) con adaptación por defecto de
  Media3. HLS puede cambiar de variante dentro de la misma sesión; no se abre una segunda conexión
  para un cambio de variante.
- Presets de calidad fijos: `applyPreset` (`PlaybackController.kt:429`) aplica
  `TrackSelectionParameters.setMaxVideoSize(ancho, alto)`; PROG_BLUE recorre la escalera por el
  `SerialSwitchQueue` (`:281`). No se toca `setMaxVideoBitrate` ni se recrea la fuente para un
  cambio de calidad.
- **Limitación IDR:** Media3 1.8.1 no expone API pública para pedir un IDR/keyframe ni para
  alinear un cambio de pista con una frontera IDR. Evidencia ejecutada: `javap` sobre
  `androidx.media3.exoplayer.ExoPlayer` y `...trackselection.DefaultTrackSelector` (AAR 1.8.1)
  no devuelve ningún miembro `IDR`/`idr`/`keyframe`/`KeyFrame`; la alineación vive en el
  `MediaCodecVideoRenderer` interno, fuera del contrato público. Mecanismo aplicado: cambio de
  selección de pista (no reapertura de conexión) + placeholder visible hasta el primer frame
  (`PlaybackController.kt:368-390`, `renderedFirstFrame=false` al solicitar) + cola serializada.
  Consecuencia honesta: puede verse un salto en la siguiente frontera de chunk/segmento; no se
  promete alineación IDR exacta.

## 5. Datasource resiliente: 403/404/4xx/5xx/timeout

Cadena: `PlaybackController.kt:117` crea `ResilientDataSource.Factory` con
`ResilientHttpEngine`; `ResilientDataSource.kt:29` abre y `:44` lee; el motor está en
`ResilientHttpEngine.kt:46` (`open`).

| caso | comportamiento | ancla |
|---|---|---|
| 2xx | devuelve cuerpo; `Content-Length`/`Content-Range` fijan longitud; `Range` soportado y, si el servidor ignora Range, se saltan bytes hasta la posición | `ResilientHttpEngine.kt:76-100`, `HttpConnectionOpener.kt:45-88` |
| **403** | hook inyectable `ForbiddenUrlResolver` puede rotar URL/token; si devuelve null o no hay hook, falla explícito | `ResilientHttpEngine.kt:93-101`, `UrlResilienceHooks.kt` |
| **404** | hook `NotFoundUrlResolver` re-resuelve; si no, falla explícito | `ResilientHttpEngine.kt:102-110` |
| otro 4xx | falla inmediato, sin retry | `ResilientHttpEngine.kt:120-122` |
| **5xx/timeout/red** | retry con backoff exponencial + jitter + techo derivados de `Mechanics.Buffering.retry_times`/`quick_switch` (`HttpRetryPolicy.kt`); `sleepBackoff` cancelable | `ResilientHttpEngine.kt:111-117,137-140,173-188` |
| cancelación | `cancel()` corta el sleep y cierra el socket; `close()` del datasource libera el permiso | `ResilientHttpEngine.kt:42,173-194`, `ResilientDataSource.kt:64-80` |

Hay hooks inyectables pero **no cableados a credenciales**: en `PlaybackController` los parámetros
`forbiddenUrlResolver`/`notFoundUrlResolver` son null por defecto. Rotar un token real requiere
una tarea de autenticación de panel; el datasource ya expone el punto de inyección y no guarda
credenciales. Ningún mensaje de error incluye la URL con credenciales (los errores solo llevan
tipo y código HTTP).

## 6. Conexión única (`max_connections = 1`)

- El panel declara `max_connections=1` (G3). `IngestController.kt:96,109` lo lee de `user_info` y
  lo publica en `IngestUiState.maxConnections`; `PlaybackService.kt:64-71` lo pasa al controller.
- `PlaybackController.kt:107` crea `SingleConnectionLimiter(maxConnections)`; cada
  `ResilientHttpEngine` recibe el limiter (`:117-123`) y adquiere un permiso antes de abrir
  (`ResilientHttpEngine.kt:51`), liberándolo al cerrar (`ResilientHttpConnection.close`,
  `SingleConnectionLimiter.kt:30,43`). Con 1 permiso, la segunda petición (otro segmento HLS,
  otro canal) espera.
- Antes de abrir el siguiente canal/variante, `applyPlayback` hace `exoPlayer.stop()`
  (`PlaybackController.kt:373`) para liberar la fuente/conexión anterior; después aplica la nueva.
  La `SerialSwitchQueue` (`:134`) garantiza que no hay dos mutaciones de player en vuelo.
- Pruebas: `SingleConnectionLimiterTest` (un permiso, contador activo nunca >1) y
  `ResilientHttpEngineTest."single connection limiter keeps one live HTTP handler"` (dos hilos,
  servidor local, máximo de handlers vivos = 1).

## 7. Calidad/variante: cola y 20 cambios

- `SerialSwitchQueue` (`SerialSwitchQueue.kt:14,25`) mantiene un solo cambio activo y coalesce los
  pendientes al último. `PlaybackController` la usa para fuentes (`:353`) y calidad (`:281`).
- Placeholder: `startPlayback` publica `renderedFirstFrame=false` antes de encolar
  (`PlaybackController.kt:353-366`) y la UI pinta el placeholder hasta que
  `onRenderedFirstFrame` lo pone a true (`:200-207`); no hay pantalla negra sin overlay.
- Prueba de 20 cambios: `SerialSwitchQueueTest` — con ejecutor en cola, 20 envíos rápidos producen
  solo 2 acciones (la primera y la última), `maxLive == 1`, `lastApplied == switch-19`; con
  ejecutor síncrono los 20 se ejecutan en orden y nunca solapados.
- No se reabre una segunda conexión para un cambio de calidad: es un cambio de
  `TrackSelectionParameters` sobre la sesión existente.

## 8. Media3: versión anterior → nueva

- Antes: **1.4.1**; ahora: **1.8.1** (`app/build.gradle.kts:160-163`).
- Por qué 1.8.1: es la última estable con `minSdk 21`. Intento real de la última estable
  **1.11.1**: falló en `:app:processBaseDebugMainManifest` con
  `uses-sdk:minSdkVersion 21 cannot be smaller than version 23 declared in library
  androidx.media3:media3-exoplayer-hls:1.11.1`. Las notas oficiales de Media3 confirman que
  **1.9.0** subió `minSdk` a 23; por tanto 1.8.1 es la más nueva compatible con el `minSdk 21` del
  producto. El código existente compila sin cambios de API con 1.8.1 y las suites siguen verdes.

## 9. Qué falta / límites honestos

1. **Runtime de dispositivo:** este documento prueba la lógica con tests locales; primer frame y
   soak de 30 min en el dispositivo corresponden a otra puerta (G4-bis) y quedan **INDETERMINADOS**
   en este commit. No se reclama PASS de dispositivo.
2. **Re-token 403 / re-resolve 404 reales:** los hooks existen y están probados con servidor local,
   pero la app no tiene todavía la fuente de token/re-resolución del panel real; se inyectan null.
3. **Retry en mitad del cuerpo:** los reintentos se hacen al abrir/renovar la petición (incluido
   timeout de cabeceras). Una caída del socket a mitad de cuerpo se propaga como error de lectura
   y la gestiona la política de errores de Media3; no se reanuda automáticamente con Range.
4. **IDR:** sin API pública en Media3 1.8.1 (ver §4); alineación solo por chunk/segmento + placeholder.
5. **HLS con `max_connections=1`:** serializar todos los segmentos/playlist puede reducir el
   throughput frente a un panel que permita más conexiones; es lo correcto para este proveedor.
6. **Panel real:** el contrato se probó con fixtures sintéticas y con la forma observada en G3
   (`category_ids`, `is_adult`, `custom_sid: null`, soportada en `:core:net` con tests); no hay
   credenciales reales en el repo.

## 10. Verificación ejecutada (2026-12-10)

Serializado con `app/port/scripts/gradle_locked.ps1`:

| comando/tarea | resultado |
|---|---|
| `:core:net:testDebugUnitTest` | **47 tests, 0 fallos** (incluye 3 de forma real: `category_ids`/`is_adult`/`custom_sid:null` y rechazos de tipo/extra) |
| `:app:testBaseDebugUnitTest` | **78 tests, 0 fallos** (25 nuevos: retry/clasificación 6, limiter 3, engine local 11, buffer 3, switch queue 2) |
| `:app:assembleBaseDebug` | BUILD SUCCESSFUL; `app-base-arm64-v8a-debug.apk` 15.788.171 B, sha256 `30DBE7BC04A5F406CCFB00CA6F2672D6316D1743D29FC2EDDD30BA4363FB3182` |
| `:app:assembleFullDebug` | BUILD SUCCESSFUL; `app-full-arm64-v8a-debug.apk` 15.797.546 B, sha256 `555A9CCB79AD1A9ADF160976875A9BE5A6F37533F7A5C656521E798EE3BE8F0D` |

El APK creció respecto a 1.4.1 porque Media3 1.8.1 empaqueta más clases; el gate de tamaño de
release sigue siendo la puerta G1/G7 y no se ve afectado por este cambio de debug.
