# Conviva QoE backend — `:qoe:conviva`

Status: implemented (t29). **Real-SDK verification is BLOCKED** until the proprietary Conviva
sensor AAR and a customer key are supplied by the operator; everything that can be proven without
them is implemented and unit-tested (30 tests).

## Isolation model (why this module compiles with no proprietary artifact)

- The module implements the SDK-free `:qoe:api` `QoeSink` contract; `ConvivaQoeSink` never imports
  a Conviva type.
- The proprietary sensor API is represented by a **compile-only stub** in
  `app/port/qoe/conviva/stubs/src/main/java/` (the proprietary sensor package, the same FQCNs and
  signatures the SDK adapter calls). A small Gradle task (`compileConvivaStub` + `convivaStubJar`)
  compiles it into `build/conviva-stub/conviva-sensor-stub.jar`, added ONLY to `compileOnly`.
  The stub classes are never packaged into the module AAR or the app APK (verified on the built
  module AAR: no Conviva classes present).
- `ConvivaSdkSensorAdapter` is the only class in the whole port that references the proprietary
  package. It is instantiated only after `ConvivaQoe.isSensorPresent()` reflectively confirms the
  real class is on the runtime classpath; the construction is wrapped in `catch (Throwable)` so a
  version/native mismatch auto-disables instead of crashing.
- The real AAR is picked up only from `app/port/qoe/conviva/libs/**/*.aar` (gitignored) and only
  when a file is present; the base flavor does not include `:qoe:conviva` at all (it is wired as
  `fullImplementation` in `:app`), and the full flavor builds with no AAR because of the stub.
- Isolation is enforced by `ConvivaIsolationTest`: no proprietary-package type reference exists outside
  this module; `:app` sources contain no Conviva type; the app wires the module only in the full
  flavor; the runtime loader reports the sensor absent in the AAR-less build.

Only module-local files may mention the proprietary package: the SDK adapter (imports), the
reflective loader FQCN string in `ConvivaQoe`, one diagnostic KDoc, and the `stubs/` tree.

## Activation rules and auto-disable

`ConvivaQoe.create(keyStore)` resolves, in order:

1. a non-blank value from the runtime encrypted store (`ConvivaKeyStore` interface — the app
   wiring supplies an `EncryptedSharedPreferences` implementation; the key is never logged or
   returned by this module);
2. otherwise `BuildConfig.CONVIVA_CUSTOMER_KEY`, fed at build time from `keystore.properties`
   (`CONVIVA_CUSTOMER_KEY`), looked up first in `app/port/keystore.properties` then in
   `app/port/qoe/conviva/keystore.properties`;
3. otherwise the module stays disabled and reports the missing-key reason.

Then the proprietary sensor class must be loadable. If any prerequisite is missing the
factory returns a `ConvivaQoeHandle` whose `sink` is `:qoe:api`'s `NoopSink` and whose
`diagnostics` says exactly what is missing:

```
enable = false
reason = "missing customer key: ...; Conviva sensor AAR not present: drop it into app/port/qoe/conviva/libs/*.aar"
keySource = missing | build-config | runtime-encrypted-store
customerKeyConfigured = false | true          (never the key itself)
sensorClassesPresent = false
```

Nothing is thrown in any of these paths, and the QoE dispatcher keeps a working sink. The same
applies when the AAR is present but initialization fails: reason
`Conviva SDK failed to initialize: <ExceptionClass>`.

## Event mapping

`ConvivaQoeSink` maps one QoE callback to one sensor call (verified call-by-call with
`FakeConvivaSensor` in `ConvivaQoeSinkTest`):

| QoE callback | Sensor call | Arguments |
|---|---|---|
| `onSessionStart(sessionId, contentMeta)` | `createSession` | `sessionId`, `ConvivaContent(assetName, isLive, durationMs, streamType, drmType)` -> SDK `ContentMetadata`, `CustomerKey` |
| `onPlaybackStart(variant, bitrateKbps)` | `reportPlaybackStarted` | `variant`, `bitrateKbps` |
| `onVariantChanged(variant, bitrateKbps, reason)` | `reportVariantChanged` | `variant`, `bitrateKbps`, `reason` |
| `onBufferLevel(ms)` | `reportBufferLevel` | `ms` |
| `onRebufferStart()` | `reportRebufferStarted` | — |
| `onRebufferEnd(ms)` | `reportRebufferEnded` | `ms` |
| `onDroppedFrames(n)` | `reportDroppedFrames` | `n` |
| `onError(code, category, fatal=true)` | `reportPlaybackFailed` | message containing code/category, `ConvivaError(code, category, fatal)` -> SDK `ErrorMetadata` |
| `onError(code, category, fatal=false)` | `reportError` | `code`, `category`, `false` |
| `onSeek(fromMs, toMs)` | `reportSeek` | `fromMs`, `toMs` |
| `onSessionEnd(reason, watchedMs)` | `reportPlaybackEnded` | `reason`, `watchedMs` |
| `close()` | `release` | — (idempotent) |

Any `Throwable` from the sensor is caught, counted in `failureCount` and logged at FINE; it never
reaches the player or the dispatcher, and later calls still go through.

## Privacy

Every string handed to the sensor (session id, asset name, variant, reason, error code/category,
end reason, stream/drm type) goes through `QoeRedactor.safeAssetName`, so a URL carrying
`user:password@` becomes its last path segment and credentials never leave the process. A test
feeds `http://alice:s3cret@…` into every string field and asserts the fake sensor never sees a
credential or an `http(s)://` string. The customer key is used only for `CustomerKey`; it is never
logged, never put in diagnostics and never committed.

## Real-SDK verification: BLOCKED

Blocked on two operator-supplied artifacts (this is the exact resume step):

1. the proprietary Conviva Android **sensor AAR** (this repository has none). Put it in
   `app/port/qoe/conviva/libs/` (gitignored: `libs/.gitignore` ignores `*.aar`);
2. a Conviva **customer key**. Put `CONVIVA_CUSTOMER_KEY=<key>` in
   `app/port/keystore.properties` (gitignored) or inject it at runtime through a
   `ConvivaKeyStore` backed by the app's encrypted store.

Then:

```
.\app\port\gradlew.bat -p app\port :app:assembleFullDebug
```

and align the stub signatures with the real AAR's sensor API if the supplied SDK
version differs (the adapter is the only file to touch). Without both artifacts the module stays
auto-disabled; no device claim is made. Real Conviva ingestion (collector round-trip, dashboard
session) remains unverified and must not be reported as PASS.

## Verification (what is proven now)

```
.\app\port\gradlew.bat -p app\port :qoe:conviva:testDebugUnitTest
```

- `ConvivaQoeSinkTest` (14): one test per callback + exact full lifecycle order + credential
  redaction + throwing-sensor isolation + idempotent close.
- `ConvivaAutoDisableTest` (11): production create without AAR/key, disabled NoopSink accepts all
  callbacks, runtime-store override, BuildConfig override, runtime-store precedence, blank store
  value, bad-AAR initialization failure, no committed key + gitignore proof, AAR-from-libs proof,
  idempotent handle close, sensor absence.
- `ConvivaIsolationTest` (5): no proprietary type reference outside the module, contained
  references inside, `:app` has no Conviva type and full-flavor-only wiring, loader guard, and
  `:qoe:api` as the only project dependency.
- Build evidence: `:qoe:conviva:assembleDebug` (AAR contains no Conviva classes) and
  `:app:assembleFullDebug` (full flavor builds with no AAR present).

The only non-module *source* file that mentions the bare proprietary package token is the OTel
module's contract test, which lists it as a forbidden token — no type reference, no import and no
class. A strict grep for a proprietary-package type reference outside this module returns nothing.
