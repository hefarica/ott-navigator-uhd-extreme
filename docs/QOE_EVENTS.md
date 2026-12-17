# QoE events — `:qoe:api`

Status: `:qoe:api` implemented (t18); `:qoe:otel` implemented (t22). The API module is pure
Kotlin/JVM: no Android, no external QoE SDK, no player types. The player-facing wiring
(`Player → QoeSink`) is a later task; nothing in this module imports the player.

## Contract

The QoE contract (prompt block):

> INTERFAZ (en `:core:qoe`, sin dependencias externas): QoeSink con métodos sin tipos de SDK:
> `onSessionStart(sessionId, contentMeta)` · `onPlaybackStart(variant, bitrateKbps)` ·
> `onVariantChanged(variant, bitrateKbps, reason)` · `onBufferLevel(ms)` · `onRebufferStart` ·
> `onRebufferEnd(ms)` · `onDroppedFrames(n)` · `onError(code, category, fatal)` ·
> `onSeek(fromMs, toMs)` · `onSessionEnd(reason, watchedMs)`.
> `contentMeta`: `assetName, isLive, durationMs, streamType, drmType`. Nunca URL con usuario y
> clave: se redacta antes de emitir.

The implementation lives in `:qoe:api` (the port's module name for the contract's `:core:qoe`).
The approved SDK-free types are: `sessionId: String`, `variant: String`, `bitrateKbps: Int`,
`ms`/`n`/`watchedMs`/`fromMs`/`toMs`: `Long`, `code`/`category`/`reason`: `String`,
`fatal`: `Boolean`, and `ContentMeta(assetName: String, isLive: Boolean, durationMs: Long,
streamType: String, drmType: String)`. No renames.

## Normative dispatcher values

| Constant | Value | Meaning |
|---|---|---|
| `QOE_QUEUE_CAPACITY` | `256` | Bounded dispatcher queue; full queue drops the oldest queued event. |
| `QOE_SINK_TIMEOUT_MS` | `250L` | Per-sink emission deadline; a slower call is cancelled and counted as a timeout. |

Both are **normative prompt-contract values, not tunables**: the public `QoeDispatcher`
constructor always uses them. There is no public API to change them.

## Event → fields → source → privacy

The "source callback" column names the real player signal the later `Player → QoeSink` wiring
(t23) translates; `:qoe:api` itself only defines the contract and the dispatcher.

| # | `QoeSink` callback | `QoeEvent` | Fields | Source player callback (t23 target) | Privacy treatment |
|---|---|---|---|---|---|
| 1 | `onSessionStart(sessionId, contentMeta)` | `SessionStart` | `sessionId`, `contentMeta` | Media3 `onMediaItemTransition` / session begin for the selected channel | `sessionId` is an app-generated opaque id, never a device id. `contentMeta.assetName` must come from `QoeRedactor.safeAssetName`; a URL is reduced to its last path segment. |
| 2 | `onPlaybackStart(variant, bitrateKbps)` | `PlaybackStart` | `variant`, `bitrateKbps` | first `STATE_READY` / first rendered frame | `variant` is a ladder label (`1080p50`, `720p25`); no URL. |
| 3 | `onVariantChanged(variant, bitrateKbps, reason)` | `VariantChanged` | `variant`, `bitrateKbps`, `reason` | `onTracksChanged` / selected-format change (`abr`, `manual`, `thermal`, `cap`) | `reason` is a fixed app label; never a URL. |
| 4 | `onBufferLevel(ms)` | `BufferLevel` | `ms` | periodic playback stats sample (buffered duration) | no identifier at all. |
| 5 | `onRebufferStart()` | `RebufferStart` | — | entering `STATE_BUFFERING` while the user expects playback | no payload. |
| 6 | `onRebufferEnd(ms)` | `RebufferEnd` | `ms` | leaving buffering (stall duration) | no identifier at all. |
| 7 | `onDroppedFrames(n)` | `DroppedFrames` | `n` | decoder dropped-frame counter delta | no identifier at all. |
| 8 | `onError(code, category, fatal)` | `Error` | `code`, `category`, `fatal` | `Player.Listener.onPlayerError` (`PlaybackException.errorCodeName` + error code family) | `code`/`category` are enum-like labels, no URL or device address. |
| 9 | `onSeek(fromMs, toMs)` | `Seek` | `fromMs`, `toMs` | `onPositionDiscontinuity(reason = SEEK)` | no identifier at all. |
| 10 | `onSessionEnd(reason, watchedMs)` | `SessionEnd` | `reason`, `watchedMs` | stop / zap / force-stop / fatal error | `reason` is a fixed app label (`zap`, `stop`, `error`, ...); no URL. |

`QoeEvent` mirrors the interface one-to-one (`internal fun QoeSink.accept(event)` is the only
mapping). It exists so tests and fakes can assert one exact ordered sequence.

## Dispatch and timeout policy

- **Producers only enqueue.** `QoeDispatcher.dispatch(event)` never calls a sink and never waits
  for one. The only lock it takes is the tiny one that implements drop-oldest, and that lock is
  never held across a sink call.
- **Bounded queue of 256, drop-oldest.** When the queue is full the oldest queued event is
  discarded and `dropped` is incremented; the newest event is always kept.
- **One consumer thread** (`qoe-dispatcher`, daemon) drains the queue and fans each event out to
  every registered sink. `emitted` counts events dequeued and fanned out.
- **250 ms per sink.** Each sink call is submitted to a daemon worker only so the consumer can
  enforce the deadline with `Future.get(250 ms)`; a call that exceeds it is cancelled and
  `timeouts` is incremented, then the next sink still runs.
- **Failure isolation.** A sink that throws is caught, `failures` is incremented, and neither the
  player nor the other sinks see the exception.
- **Counters** are exposed as `QoeDispatchStats(emitted, dropped, timeouts, failures)`.
- **No sink present → `NoopSink`.** The registry is never empty, so the player has no null
  branch and no QoE feature flag to test.
- **Shutdown.** `close()` stops the consumer and the sink-call workers; it is idempotent.

## Privacy rules (enforced, not only documented)

- `ContentMeta` has exactly five fields: `assetName, isLive, durationMs, streamType, drmType`.
  There is no URL, MAC, IP or device-id field anywhere in `ContentMeta` or `QoeEvent`; a unit test
  reflects over every field name and fails on `url`/`uri`/`mac`/`ip`/`device`/`android`/`imei`/
  `serial`/`advertising`/`ssid`.
- `QoeRedactor.redactUrl` / `redactCredentials` remove the `user:password@` userinfo of every URL
  in a string and the common credential query parameters (`user`, `username`, `pass`, `password`,
  `token`, `auth`); `containsCredentials` reports whether anything is left to redact.
- `QoeRedactor.safeAssetName` is the only supported way to build `ContentMeta.assetName` from a
  URL: it returns the last path segment (or the host when the path is empty), never credentials
  and never the full URL.
- `sessionId` and every other string in the event model are app-generated labels (opaque, no
  device identifiers).
- A test dispatches a full session built from `http://alice:s3cret@…` and scans every delivered
  event string for `alice`, `s3cret`, `user:pass@`, `http://` and `https://`: none may appear.

## Registration (how a backend joins)

A backend module ships
`META-INF/services/com.hfrc.ottnavigator.uhdextreme.qoe.api.QoeSink` with its implementation's
binary name; `QoeSinkRegistry.discover()` finds it through `java.util.ServiceLoader`. No other
module imports the backend. Discovery failures are logged and leave a working registry (worst
case: `NoopSink`). The dispatcher-facing `:qoe:api` tests use
`QoeSinkRegistry.of(listOf(...))` with a `FakeSink` to assert exact sequences.

## OpenTelemetry backend (`:qoe:otel`)

Status: implemented (t22). The module is an Android library only because `:app` links it; it has
no Android/player import and depends only on `:qoe:api` and the OpenTelemetry SDK.

### Span model

Every `QoeSink` callback maps to exactly one span. The long `media.session` span runs from
`onSessionStart` to `onSessionEnd`; every other callback is a short `media.segment` span parented
to the active session, discriminated by the project-local `media.event` attribute.

**All attribute names below are project-local**: they are not a claim of conformance to any
stable OpenTelemetry semantic convention (no semconv artifact is used or referenced).

| Callback | Span name | `media.event` | `media.*` attributes |
|---|---|---|---|
| `onSessionStart(sessionId, contentMeta)` | `media.session` (started) | — | `media.session.id`, `media.asset.name`, `media.stream.type`, `media.asset.live`, `media.asset.duration.ms`, `media.drm.type` |
| `onPlaybackStart(variant, bitrateKbps)` | `media.segment` | `playback.start` | `media.variant`, `media.bitrate.kbps` |
| `onVariantChanged(variant, bitrateKbps, reason)` | `media.segment` | `variant.changed` | `media.variant`, `media.bitrate.kbps`, `media.variant.reason` |
| `onBufferLevel(ms)` | `media.segment` | `buffer.level` | `media.buffer.ms` |
| `onRebufferStart()` | `media.segment` | `rebuffer.start` | `media.rebuffered` (`true` on the segment; the session span records the flag too) |
| `onRebufferEnd(ms)` | `media.segment` | `rebuffer.end` | `media.rebuffer.ms` |
| `onDroppedFrames(n)` | `media.segment` | `dropped.frames` | `media.dropped.frames` (per event; the session span records the total) |
| `onError(code, category, fatal)` | `media.segment` | `error` | `media.error.code`, `media.error.category`, `media.error.fatal`; the session span gets `StatusCode.ERROR` |
| `onSeek(fromMs, toMs)` | `media.segment` | `seek` | `media.seek.from`, `media.seek.to` |
| `onSessionEnd(reason, watchedMs)` | `media.session` (ended) | — | `media.watched.ms`, `media.session.end.reason`, `media.rebuffered`, `media.rebuffer.ms`, `media.dropped.frames`, plus the last `media.error.code/category/fatal` |

Privacy: `OtelQoeSink` re-applies `QoeRedactor.safeAssetName` to every string attribute
(session id, asset name, variant, reason, error code/category, end reason), so a URL with
`user:password@` becomes its last path segment and can never reach the collector. A test injects
`http://alice:s3cret@…` into every string field and asserts no credential and no `http(s)://`
appears in any exported attribute.

### Sampling (`ErrorSink`)

- error sessions (any `onError`, fatal or not): **100%** exported;
- successful sessions: `successfulSessionSampleRatio` (default **10%**), deterministic from a
  SHA-256 of the session id (`SessionSampler`), so the decision is stable across restarts and
  test runs;
- a session is decided at `onSessionEnd` and replayed as a unit; the `SessionStart` event is
  pinned so buffer overflow can never drop the session span (the oldest other event is dropped
  instead);
- counters: `ErrorSinkStats(exportedSessions, droppedSessions, overflowEvents, unbufferedEvents)`.

### Export: config, batching, failure isolation

`OtelConfig` carries `endpoint`, `headers`, `serviceName`, `batchSize`, `scheduleDelayMs`,
`exporterTimeoutMs`, `queueCapacity`, `successfulSessionSampleRatio` and
`maxBufferedEventsPerSession`; validation rejects a non-http(s) endpoint, a ratio outside
`0.0..1.0`, non-positive batch/timeout values and an empty service name. No credential is
compiled into the module.

- `OtlpHttpSpanExporter` serializes the batch to OTLP/HTTP JSON (resource `service.name`, scope
  name/version, spans with ids/kind/start/end/attributes/status) on the calling thread and POSTs
  it on a single daemon thread through `java.net.HttpURLConnection` with the configured
  connect/read timeout. `export()` returns an unfinished `CompletableResultCode` immediately, so
  a slow endpoint never blocks the caller; a refused/slow endpoint completes the result as failed
  and increments `OtlpExporterStats(failures)`. Tests cover refused, silent and real local
  collector endpoints.
- `BatchingSpanProcessor` imposes a bounded span queue (drop-oldest, counted), batches up to
  `batchSize` within `scheduleDelayMs`, exports on one daemon thread (`qoe-otel-batch`) and
  counts `exportedSpans/batches/failedExports/droppedSpans`. `onEnd` never blocks; an exporter
  exception is logged and counted, never thrown. It deliberately replaces the SDK's
  `BatchSpanProcessor` because that builder takes `java.time.Duration`, absent below Android API
  26 without desugaring, while the app floor is API 21.
- `OtelQoe.open(config)` wires exporter → processor → `SdkTracerProvider` → `OtelQoeSink` →
  `ErrorSink` and returns a closable handle. The app wiring task owns the lifecycle; there is no
  `ServiceLoader` registration because an unconfigured OTel sink must not activate itself.

### Dependency / licence note

`io.opentelemetry:opentelemetry-api`, `opentelemetry-sdk-trace` and `opentelemetry-sdk-common`
**1.43.0**, Apache-2.0 (`opentelemetry-api-incubator` **1.43.0-alpha**, also Apache-2.0, arrives as
the SDK trace module's runtime transitive). Deliberately not `opentelemetry-exporter-otlp` (it
would pull OkHttp/grpc transports and several MB); the OTLP/HTTP JSON writer is module-local and
adds no dependency. Runtime classpath is therefore kotlin-stdlib + the five OTel jars only; the
base debug APK grows from ~11.1 MB to 11.79 MB per ABI after D8 (well under the 45 MiB gate).

### Verification

```
.\app\port\gradlew.bat -p app\port :qoe:otel:testDebugUnitTest
```

Coverage: `OtelQoeSinkTest` (one test per callback + session attributes + redaction),
`ErrorSinkTest` (deterministic sampler, 100% errors, 10% success, overflow, unbuffered),
`BatchingSpanProcessorTest` (batch by size, non-blocking onEnd, failure tolerance, drop-oldest),
`OtlpHttpSpanExporterTest` (OTLP JSON shape, real local collector POST, refused endpoint,
silent-endpoint timeout) and `OtelModuleContractTest` (no Android/player imports, OTel-only
dependencies, `OtelQoeSink`/`ErrorSink` implement `QoeSink`, config validation).

## Verification

```
.\app\port\gradlew.bat -p app\port :qoe:api:test
```

Coverage of the contract acceptance criteria:

| Criterion | Test |
|---|---|
| ten callbacks, exact signature/types | `QoeApiContractTest.QoeSink declares exactly the ten prompt callbacks with SDK-free parameter types` |
| five-field `ContentMeta` | `QoeApiContractTest.ContentMeta carries only the five permitted metadata fields` |
| no Android/SDK dependency | `QoeApiContractTest.the module sources never reference Android classes`, `…has no Android SDK` |
| ServiceLoader discovery + `NoopSink` fallback | `QoeSinkRegistryTest` |
| per-sink isolation | `QoeSinkRegistryTest` + `QoeDispatcherTest.a broken sink cannot prevent another sink from receiving the event` |
| 256 / drop-oldest / 250 ms / counters | `QoeDispatcherTest` (ordering, producer non-blocking, timeout, drop-oldest, counters, one consumer thread) |
| one test per callback | `QoeCallbacksTest` (ten tests) |
| redaction + no credentials in events | `QoeRedactorTest` |
| exact full-session sequence | `QoeSessionSequenceTest` |
