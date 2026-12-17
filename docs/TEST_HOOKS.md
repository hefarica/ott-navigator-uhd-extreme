# App test hooks and the device-harness contract

This file documents the `:app` side of the contract in
[`scripts/device/README.md`](../scripts/device/README.md) section 2, plus the commands used to
verify it without a device. Everything here is debug-only: release builds ignore the extras and
merge no debug receiver.

## 1. Launch extras (deterministic cold start)

```
adb shell am start -W -n com.hfrc.ottnavigator.uhdextreme/.MainActivity \
  -e uhdextreme.test.url http://192.168.1.3:18080/live.ts
```

```
adb shell am start -W -n com.hfrc.ottnavigator.uhdextreme/.MainActivity \
  -e uhdextreme.test.channels fixture-30
```

- `uhdextreme.test.url` — play that URL as soon as the probe resolves and the foreground service
  is bound; the format is inferred from the suffix (`.m3u8` → HLS, `.ts` → progressive TS). No
  manual navigation.
- `uhdextreme.test.channels=fixture-30` — seed the deterministic 30-channel list (odd channels
  progressive TS, even channels HLS, all on the harness host) and start channel 1.
- Unknown channel-directory names still resolve to `fixture-30`; the app never silently ignores a
  channel extra and never invents a second list.

## 2. `UHDSTATS {json}` contract

While a playback session is active (IDLE after a stop excluded) the app logs one line per second:

```
I/UHDSTATS: {"droppedFrames":0,"thermalStatus":"NONE","bufferMs":1200,"playerState":"READY","rssMb":210,"rung":0,"codecMime":"video/avc"}
```

Key order is fixed; the line is a single JSON object (no newline, no nested object). The soak
script takes the last `UHDSTATS` line and parses the first `{...}` match. `rssMb` is the process
`totalPss` in MiB (`Debug.getMemoryInfo` on API 23+, ActivityManager on 21-22).

## 3. Key map (30-switch zap and quality cycle)

| Key code | KeyEvent | App action |
|---|---|---|
| `166` | `KEYCODE_CHANNEL_UP` | next channel in `fixture-30`, wraps 30 → 1 |
| `167` | `KEYCODE_CHANNEL_DOWN` | previous channel, wraps 1 → 30 |
| `186` | `KEYCODE_PROG_BLUE` | cycle the fixed quality presets (ceiling / 1080p / 720p as the budget allows) |
| `7` .. `16` | `KEYCODE_0` .. `KEYCODE_9` | append one digit to the direct-entry buffer |
| `23` | `KEYCODE_DPAD_CENTER` | commit the direct-entry buffer as a channel number |

The map is handled in `MainActivity.dispatchKeyEvent` only while a test-channel list is seeded
(`uhdextreme.test.channels` or a `zap` broadcast), so normal D-pad UI navigation is untouched.
Every switch result is logged under the `UHDSWITCH` tag; the log text deliberately avoids the
zap gate's forbidden tokens (`session…evict`, `evicted`, `PlaybackException`, `ERROR_CODE_`) on
successful switches.

## 4. Broadcast alternative (debug builds only)

```
adb shell am broadcast -a com.hfrc.ottnavigator.uhdextreme.DEBUG_COMMAND --es cmd play \
  --es url http://192.168.1.3:18080/live.m3u8 --es format hls

adb shell am broadcast -a com.hfrc.ottnavigator.uhdextreme.DEBUG_COMMAND --es cmd zap
adb shell am broadcast -a com.hfrc.ottnavigator.uhdextreme.DEBUG_COMMAND --es cmd quit
```

`cmd=play` needs a non-blank `url`; `format` is `ts` or `hls` and is inferred from the URL when
omitted. An unrecognised command is ignored. The receiver is declared only in
`src/debug/AndroidManifest.xml`, so the release APK has no exported test surface.

`com.hfrc.ottnavigator.uhdextreme.TEST_SNAPSHOT` rewrites the deterministic settings snapshot on
demand (the same file the harness hashes).

## 5. Settings persistence the harness hashes

| Path | Writer | Notes |
|---|---|---|
| `shared_prefs/uhd_settings.xml` | `SettingsStore` | deterministic keys; written only when a value changes |
| `shared_prefs/uhd_profile_encrypted.xml` | `EncryptedProfileStoreImpl` (API 23+) | AES-256-GCM values; rewritten only when the stable facts fingerprint changes |
| `shared_prefs/uhd_profile_fallback.xml` | `EncryptedProfileStoreImpl` (API 21-22) | plain private file; the UI shows the visible "encryption unavailable" flag |
| `files/datastore/test-settings.json` | `SettingsStore` | deterministic JSON, same content as below |
| `files/test-settings.json` | `SettingsStore` | `{"probeVersion":…,"values":{…}}`, sorted keys, no timestamps and no per-launch capability verdict |

The snapshot excludes volatile readings (temperature, available RAM), so a force-stop/relaunch
cycle produces byte-identical files for `settings-integrity.ps1`.

## 6. Executed tests: JUnit gate + runtime self-check

`:app` declares `testImplementation("junit:junit:4.13.2")` and the pure half of the slice has a
JUnit suite under `app/src/test/kotlin` (gating refusals, stale-true sanitize, Xiaomi
KEY_OPERATING_RATE/tunnel refusal, 30-channel zap wrap/direct entry, UHDSTATS JSON shape, 90 s
step-down + recovery, profile fingerprint volatility, key map). Run it through the serialized
Gradle entry point on this shared workspace, because concurrent Gradle builds corrupt the Kotlin
incremental caches:

```
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":app:testBaseDebugUnitTest"
```

`SelfCheckInvariantsTest` keeps the runtime [SelfCheck](file:///C:/Users/HFRC/Documents/Craft%20Anything/ott-navigator-1-6-9-4-1/app/port/app/src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/SelfCheck.kt)
invariants in that gate. The same checks also run automatically on a debuggable launch (Device
profile tab, `UHDSELFCHECK` log tag, never `UHDSTATS` whose parser expects JSON), and can be run
standalone against the debug classes:

```
java -cp "app\port\app\build\tmp\kotlin-classes\baseDebug;app\port\core\player\build\libs\player-0.1.0-phase1.jar;app\port\core\mechanics\build\libs\mechanics-0.1.0-phase1.jar;app\port\core\compat\build\libs\compat-0.1.0-phase1.jar;app\port\.tools\kotlinc\lib\kotlin-stdlib.jar" com.hfrc.ottnavigator.uhdextreme.SelfCheck
```

The self-check covers, among others: every refused capability cannot be switched on through
`SettingsModel` (the mutating gating proof), a stale persisted `true` is forced off, the
Xiaomi quirk refuses `KEY_OPERATING_RATE` and tunneling, the 30-channel zap wraps and direct entry
commits, the quality ladder stays under the budget ceiling, `UHDSTATS` JSON shape, the 90 s SEVERE
step-down and clean-window recovery, and the profile codec fingerprint's volatility rules.

Device execution of these behaviours is separate: it remains BLOCKED while no ADB target is
available (see `docs/devices/xiaomi-mitv-4k/summary.md`).

## 7. Build verification commands

On the shared AgentTeams workspace, serialize Gradle with `app/port/scripts/gradle_locked.ps1`
(concurrent builds corrupt the Kotlin caches):

```
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":app:assembleBaseDebug :app:testBaseDebugUnitTest"
.\app\port\gradlew.bat -p app\port :app:assembleBaseDebug
.\app\port\gradlew.bat -p app\port :app:testBaseDebugUnitTest
aapt2 dump badging app\port\app\build\outputs\apk\base\debug\app-base-arm64-v8a-debug.apk
.\app\port\gradlew.bat -p app\port :app:dependencies --configuration baseDebugRuntimeClasspath
```
