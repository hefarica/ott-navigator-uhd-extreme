# t147 — Xiaomi GLES verification (non-looping fixture): PASS of the measured window

Date: 2026-12-12 14:31–14:36 America/Bogota · `192.168.1.2:5555` · `MiTV-AFMU1`
(Android 14/API34, `armeabi-v7a`, GLES 3.2, 2 GB, physical 3840×2160 / 1920×1080 override).
**PASS for the GPU/GLES chain and the measured ≥20 s window.** No visual-quality claim; t145
looping-fixture FAIL remains historical.

## Artifact / device

- Authorized debug APK `0C08FECC22B6B69DCAB30DD56597D91D219DD1282EC76A441917660BDBF82B1B`
  (12,790,160 B, signed `CN=Android Debug`, v1/v2; `application-debuggable`).
- Installed only on MiTV-AFMU1; on-device base.apk hash matched; foreground throughout the
  measurement = `com.hfrc.ottnavigator.uhdextreme/.MainActivity` (not `appnovatica.tv`).
- No VPS, provider, credentials, studio or Canary/APE change.

## Fixture (local, non-looping)

- 720p25 H.264/AAC MPEG-TS, **180.021333 s**, **38,062,480 B**, generated with the documented
  `ffmpeg` testsrc2 + 440 Hz command.
- Served at `http://127.0.0.1:18081/fixture-180s.ts` on the host; `adb reverse tcp:18081
  tcp:18081`; no loop and no provider. Temporary server stopped after the run.

## Results

- **UHDGLES:** `support supported=true reason=ok coherent=false` (2 GB conservative,
  budgetHeightPx=1080, degradations incl. facts_incoherent); `HOLD_NATIVE` while profile/size
  unknown; then **`ACTIVE chain=tier-1080p effects=2`** (CAS/RCAS, no SR) reason profile
  incoherent. Fallback path documented.
- **UHDSTATS:** 76 samples; **62 PLAYING** (~62 s > 20 s), 14 startup BUFFERING; `droppedFrames=0`;
  RSS max **108 MB** (82–108); `bufferMs` ~30–34 s; `codecMime=video/avc`; thermal `NONE`.
- **FPS:** four SurfaceFlinger samples, 127 frames / 5.04 s each → **25.01 FPS** (fixture 25 fps).
- **Errors:** no `AudioSink$UnexpectedDiscontinuityException`, no `ExoPlaybackException`, no
  `ConnectException`, no FATAL/ANR in the measured run. The t145 looping-fixture stall did not
  reproduce → **fixture-only resolution**.
- **No visual/SR claim:** chain is conservative 1080p sharpen-only; this is not a quality PASS.

## Build gates

- `:app:testBaseDebugUnitTest` exit **0** (BUILD SUCCESSFUL).
- `:app:assembleBaseRelease` exit **0** (BUILD SUCCESSFUL).
- (A first combined invocation hit a transient Gradle daemon disappearance; both required
  commands were rerun individually and passed; see `gradle.txt`.)

## Cleanup

- Our app force-stopped; `adb reverse tcp:18081` removed; temporary HTTP server (PID 40808)
  stopped; temp fixture directory removed; HOME launcher restored.
- External `appnovatica.tv` was force-stopped before the run; no provider stream opened by this
  run and no credentials/data touched.
- `studio.scillarium` is absent on this Xiaomi and untouched; Canary/APE not modified.
- Authorized debug APK remains installed for follow-up; no commit.

## Evidence

`docs/devices/xiaomi-real/t147-gles/`:
- `run.txt` (sha `227AA421…CB93E`), `ui-6s.xml` (`13EBC8D3…D3E0`), `ui-6s.png`
  (`362D0857…6ED9B`), `player-ui.xml` (`8B918750…FE56`), `player-ui.png`
  (`3C5E5C77…AF84C`).
- `uhd-logs.txt` (`420FC29A…035B`) — UHDGLES/UHDSTATS for the measured window.
- `sf-latency-1..4.txt` — FPS samples (25.01 FPS).
- `gradle.txt` (`35FD608F…73A0`) — final test/assemble exits.
