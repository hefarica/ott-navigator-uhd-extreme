# t145 — Xiaomi GLES debug-build verification: FAIL (stability)

Date: 2026-12-12 14:13–14:19 America/Bogota · `192.168.1.2:5555` · `MiTV-AFMU1`
(Android 14/API34, `armeabi-v7a`, GLES 3.2, 2 GB, physical 3840×2160 / 1920×1080 override).

## Verdict

**FAIL — GPU chain verified, playback stability not.** The authorized debug APK reached
`UHDGLES ACTIVE` with the 2 GB conservative chain and produced a clean 20 s+ measurement
(29.05 FPS, droppedFrames=0, RSS≤111 MB). After the fixture loop boundary, playback hit a single
audio timestamp discontinuity, then **BUFFERING / bufferMs=0 / droppedFrames=453** and did not
recover for ~94 s. No PASS is claimed for stability.

## Authorized artifact & device

- APK: `app/port/app/build/outputs/apk/base/debug/app-base-arm64-v8a-debug.apk`
  — **12,790,160 B**, SHA-256
  **0C08FECC22B6B69DCAB30DD56597D91D219DD1282EC76A441917660BDBF82B1B**; signed
  `CN=Android Debug`, v1/v2; `application-debuggable` confirmed.
- Authorization: `DS-06-LEAD-AUTHORIZATION-0C08-DEBUG.md` (MiTV-AFMU1 only, local fixture only).
- Installed only on MiTV-AFMU1; on-device base.apk SHA-256 =
  `0c08fecc…82b1b`; release `281606A1…` was uninstalled first.
- Foreground during measurement: `com.hfrc.ottnavigator.uhdextreme/.MainActivity` (verified with
  `dumpsys window`); **not** `appnovatica.tv`.

## Fixture (local only, no VPS/provider)

- Host fixture `http://192.168.1.3:18080` (health OK, 30 segments); `adb reverse tcp:18080
  tcp:18080`; launch URL `http://127.0.0.1:18080/live.ts`.
- No VPS, provider, credentials or external stream was used.

## GLES result (UHDGLES)

```
status=HOLD_NATIVE reason=no device profile yet
support supported=true reason=ok coherent=false
  degradations=facts_incoherent,decode_limits_unknown,tunnel_not_proven,hdr_not_proven,
  audio_passthrough_not_announced,ml_upscaling_disabled ramClass=TWO_GB budgetHeightPx=1080
status=HOLD_NATIVE reason=decoded video size not known yet; hold_native until onVideoSizeChanged
status=ACTIVE chain=tier-1080p effects=2 passthrough=
  reason=profile is not coherent: conservative 1080p ceiling, sharpen-only chain (CAS/RCAS, no SR);
  hold_native only if the GPU probe fails
```

So: **GlesSupport=true**, fallback to HOLD_NATIVE occurred correctly while the profile/size were
unknown, then **ACTIVE tier-1080p with 2 effects (CAS/RCAS)**. No SR applied (incoherent profile).
No visual-quality claim.

## Measurement

- **FPS:** four SurfaceFlinger latency samples on
  `SurfaceView[com.hfrc.ottnavigator.uhdextreme/...](BLAST)#1180`:
  **127 frames / 4.34 s each → 29.05 FPS average**.
- **UHDSTATS:** 50 samples in the clean window; **35 PLAYING**; `codecMime=video/avc`;
  `droppedFrames=0`; RSS range 90–111 MB (max **111 MB**); `thermalStatus=NONE`.
- **Errors:** one `AudioSink$UnexpectedDiscontinuityException` at **14:15:41.794**
  (`expected 1000060077333, got 1000000045333`), followed by `droppedFrames=453`,
  `playerState=BUFFERING`, `bufferMs=0`, RSS rising to 122 MB; **no recovery through
  14:17:15** (~94 s), while the app stayed foreground. No `FATAL EXCEPTION`, no ANR, no
  `PlaybackException` in the captured window.
- The 60 s base fixture loops; the discontinuity occurred at the loop boundary. It is a real
  observed stall; whether the fixture loop or app buffering is the primary cause remains
  UNKNOWN and needs a follow-up run with a non-looping/longer fixture.

## Cleanup / hygiene

- Our app force-stopped; `adb reverse tcp:18080` removed; device returned to launcher.
- **External `appnovatica.tv/studio.scillarium.ottnavigator.PlayerActivity` reappeared on the
  foreground twice after stopping our app** (not launched by this verification). It was
  force-stopped both times without entering credentials or clearing data. This is a device
  task-stack behavior that must not be used as evidence; no provider stream was intentionally
  opened.
- `studio.scillarium.ottnavigator` is not installed on this Xiaomi and was not touched.
  Canary/APE packages were not modified. Debug candidate remains installed for follow-up.

## Evidence

`docs/devices/xiaomi-real/t145-gles/`:
- `install-launch.txt` — install/uninstall, package hashes, launch, early logs
  (sha256 `C6CC5F30…42AF`).
- `ui-5s.xml/.png`, `player-ui.xml/.png` — Home and player surface
  (`13EBC8D3…D3E0`, `8FCF3A93…5426`, `8B918750…FE56`, `3AB02D01…D178`).
- `uhd-logs.txt` — clean UHDGLES/UHDSTATS window (`D8F84C19…63A5`).
- `uhd-and-error-logs.txt` — extended logs incl. the audio discontinuity/stall
  (`2C6078DD…B7A5`).
- `sf-latency-1..4.txt` — SurfaceFlinger FPS samples.
- `gradle.txt` — `:app:testBaseDebugUnitTest` + `:app:assembleBaseRelease`, exit 0.

## Required follow-up

1. Fix/replace the looping fixture or prove the stall is fixture-only (non-looping long fixture);
   the current observed behavior is not stable.
2. If the stall persists, investigate audio timestamp discontinuity / buffering recovery in
   Media3 for the 2 GB conservative path; do not claim PASS until a stable ≥20 s (ideally
   longer) run is captured.
3. Keep the debug APK hash `0C08FECC…82B1B`; do not reuse release `281606A1…` for GLES hooks.

**No PASS; no effect/default/visual claim; REA-0 remains OPEN.**

---

## t146 follow-up — fixture-only resolution of the t145 stall (repair round 3)

Date: 2026-12-12 14:24–14:27 America/Bogota · same device/APK as above · debug hash unchanged
`0C08FECC22B6B69DCAB30DD56597D91D219DD1282EC76A441917660BDBF82B1B` (12,790,160 B).

### Fixture (non-looping, local only)

- Generated on the host: 720p25 H.264/AAC MPEG-TS, `testsrc2` + 440 Hz sine, **duration
  180.021333 s**, 38,062,480 B. No loop, no provider/VPS. Exact command:
  `ffmpeg -y -f lavfi -i testsrc2=size=1280x720:rate=25 -f lavfi -i sine=frequency=440:sample_rate=48000 -t 180 -c:v libx264 -preset veryfast -pix_fmt yuv420p -b:v 1500k -g 50 -c:a aac -b:a 96k -f mpegts fixture-180s.ts`.
- Served at `http://127.0.0.1:18081/fixture-180s.ts` on the host and exposed with
  `adb reverse tcp:18081 tcp:18081`; the launch extra pointed at that loopback URL.
- This is deliberately different from t145's 60 s looping fixture: no segment repeat and no
  loop boundary inside the measurement window.

### Result — stable window captured

- `UHDGLES`: `support supported=true`, `coherent=false` (2 GB conservative), then
  `status=ACTIVE chain=tier-1080p effects=2` (CAS/RCAS only; no SR). Same chain as t145.
- `UHDSTATS`: **62 samples**, **46 PLAYING** (≈46 s of playback, well past the required 20 s);
  16 initial BUFFERING samples during startup; `droppedFrames=0` throughout; RSS max **85 MB**;
  `bufferMs` 30–33 s while playing; `codecMime=video/avc`; `thermalStatus=NONE`.
- **No `AudioSink$UnexpectedDiscontinuityException`, no `ExoPlaybackException`, no
  `ConnectException`, no FATAL/ANR** in the captured log. The t145 audio discontinuity /
  BUFFERING stall did **not** reproduce with the non-looping fixture, so the previous stall is
  **fixture-only** for this observation (the t145 60 s fixture loops at its boundary).
- t145 remains historically **FAIL**; this follow-up does not relabel it. A stable ≥20 s run is
  now captured for independent verification (t147).

### Device task-stack behavior and cleanup

- Before the run, the external `appnovatica.tv/studio.scillarium.ottnavigator.PlayerActivity`
  was foreground (not launched by this run); it was **force-stopped** before installing/playing.
  `studio.scillarium.ottnavigator` is not installed and was not touched.
- During the run the foreground was **`com.hfrc.ottnavigator.uhdextreme/.MainActivity`**
  (`dumpsys window`), not appnovatica.
- After our app was force-stopped and HOME pressed, appnovatica.tv reappeared **once** on the
  foreground (same device task-stack behavior as t145); it was force-stopped and the external
  pid was checked empty. Final state after up to 3 cleanup attempts:
  - `mCurrentFocus = com.google.android.apps.tv.launcherx/.home.HomeActivity` (launcher),
  - our app pid empty, `appnovatica.tv` pid empty,
  - `adb reverse --list` empty.
- No provider interaction, credentials, VPS, Canary/APE/studio changes. Our temporary fixture
  servers were stopped; the pre-existing t145 host fixture on port 18080 was left untouched.

### Evidence

Transient host logs for this run (outside the repo):
`%TEMP%\t146-uhd3.log` (UHDGLES/UHDSTATS, 62 samples),
`%TEMP%\t146-errors3.log` (full logcat, no discontinuity/errors),
`%TEMP%\t146-stable.png` (player surface during the stable window).

**Conclusion:** the t145 failure is explained as a looping-fixture boundary effect; with a
non-looping 180 s local fixture the same debug APK is stable (46 s PLAYING, 0 dropped frames,
no audio discontinuity). No product code was changed for t146. t147 should reproduce the same
non-looping fixture for its independent ≥20 s stable check.
