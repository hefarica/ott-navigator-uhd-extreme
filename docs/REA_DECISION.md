# REA decision — where each behaviour comes from, licences, rejects

Source of this decision: the nine t16 analyses and the licence table in this folder
(`REA_mpv-android.md`, `REA_mpvNova.md`, `REA_libmpv-android-video-build.md`,
`REA_OwnTV.md`, `REA_open-tv.md`, `REA_ultra-tv.md`, `REA_OpenIPTV.md`,
`REA_nextplayer.md`, `REA_just-player-pro.md`, `REA_LICENSES.md`). Every reference
below is cited to a file and line range in a clone pinned at the SHA shown. The rule
is **behaviour-only**: no external code is copied into this repository; the surface,
buffer, focus and error patterns are reimplemented in our own Kotlin/Media3 code.

Pinned SHAs used throughout:

| repo | pinned commit |
|---|---|
| mpv-android | `2353421a51399e751780e90ef594dd72f781ef26` |
| mpvNova | `e37a94d477616e8a7d6cc9e6ee54c753ae8401ba` |
| libmpv-android-video-build | `4e2908f8a55b3d98cf6a9dfdb9ebddfe35af9c11` |
| OwnTV | `0288cca6775db98d57b3e055112e1f57a602009a` |
| open-tv (Fred TV) | `1bfa78a181166025a6b977d783f895e819ff720f` |
| ultra-tv | `75667e20275950aaeaa6fd1369151aa854b2a6a8` |
| OpenIPTV (alternative) | `e29cc8ce10459ed83dc55866156f9140ffbf9b24` |
| nextplayer | `593d9321d3972135a5e68b445572aa5d608e8933` |
| just-player-pro | `a2338878da254d009fc15f54c7e62e71f6a62565` |

Constraints this decision must respect: both sticks are 2 GB (Mi TV Stick 4K,
Android 11/API 30, Amlogic S905Y4; Fire TV Stick 4K AFTKA, Fire OS 7/API 28, no
GMS); the base flavor must stay free of mpv/Conviva/NDK; probe first, never a
model-name ceiling; quirks only where the probe confirms; 2 GB never 6K; no tunnel
default; no claim without device execution (there are no device results in this
artifact).

## 1. "De dónde cojo cada cosa"

### 1.1 Surface/decoder initialisation and A/V sync

| item | reference | concrete files/paths (pinned) | taken behaviourally | rejected and why |
|---|---|---|---|---|
| Media3 video surface | nextplayer@`593d9321` | `feature/player/src/main/java/dev/anilbeesetti/nextplayer/feature/player/PlayerContentFrame.kt:79-96`; `.../service/PlayerService.kt:1106-1135` | One `androidx.media3.ui.compose.PlayerSurface` with `SURFACE_TYPE_SURFACE_VIEW`, sized by the composable, video rect reported on layout for PiP; Media3 owns the clock, no custom A/V loop. | Phone-first UI; GPLv3 code not copied. |
| Surface attach/detach ordering | mpv-android@`2353421a` | `app/src/main/java/is/xyz/mpv/BaseMPVView.kt:79-107` | Lifecycle checklist only: attach before loadfile/commands, set size on `surfaceChanged`, on destroy disable video output then detach — mirrored for Media3 `setVideoSurface(null)` ordering. | libmpv-specific calls (`vo=null`, `force-window`) are not applicable to Media3. |
| Surface recreate handling (TV) | mpvNova@`e37a94d4` | `app/src/main/java/app/mpvnova/player/BaseMPVView.kt:119-143` | Re-assert state after surface recreation; keep one video layer and put chrome in the app layer (`MPVActivityControlsOverlay.kt:111` documents overlay drift). | `FireTvVideoEdgeWorkaround.kt:6-38` gate on `Build.MODEL="AFTDCT31"` is **rejected** — model-name quirk, forbidden by our law. |
| Crop/padding awareness | OpenIPTV@`e29cc8ce` | `android/app/src/main/kotlin/com/openiptv/app/NativeVideoPlayer.kt:66-73` | Note that decoder-padded buffers (e.g. 1920x1088) need crop/transform handling; with Media3+SurfaceView this is handled by the player view, so no Flutter texture path is adopted. | Flutter `SurfaceTexture` plumbing and `setExternalSurface` routing are framework-specific; rejected. |
| A/V-sync hacks | OpenIPTV@`e29cc8ce` | `FrameRateProbe.kt`, `FrameRateMatcher.kt:22`, `FrameCadence.kt` | Optional, **probe-gated** display-rate hint: only if the capability probe confirms a display mode/API that supports it; otherwise Media3 default. | Frame-rate forcing on a fixed TV panel is rejected unless the probe confirms support; no blanket "match frame rate" default. |

Decision: base flavor uses Media3 alone (`:player:media3`), one SurfaceView surface,
Media3 clock; no mpv `video-sync` options and no custom A/V clock are imported.

### 1.2 RAM ceilings and buffer math

| item | reference | concrete files/paths (pinned) | taken behaviourally | rejected and why |
|---|---|---|---|---|
| Live buffer class | just-player-pro@`a2338878` | `app/src/main/java/com/brouken/player/BufferProfile.java:18-111` | A distinct LIVE class with seconds-level bounds — the tier declares 5 s min / 15 s max / 4 s back / 16 MB target (`BufferProfile.java:33`); live detected by scheme/`.m3u8` (`:100-111`). | Device tiers keyed to `totalMem` 4.5/6.5 GB (`:20-21,66-73`) are **rejected**: both sticks would always fall into LOW (30 s/120 s), wrong for live IPTV. |
| Rebuffer patience | just-player-pro@`a2338878` | `app/src/main/java/com/brouken/player/engine/PatientLoadControl.java:13-40` | After a rebuffer, wait for a patience-adjusted buffered amount instead of the default threshold; log what was held. | Wrapping `LoadControl` verbatim is not copied; the behaviour is reimplemented against Media3 `LoadControl`. |
| Low-RAM signal | OwnTV@`0288cca6` | `app/src/main/java/tv/own/owntv/OwnTVApp.kt:184`; `MainActivity.kt:127` | Feed `ActivityManager.isLowRamDevice` into the budget policy; release the demuxer/cache when the TV/activity goes away. | GPLv3 code not copied; `LiveBuffer` implementation is absent from the clone, so its byte formula is not used. |
| Preset → LoadControl mapping | OpenIPTV@`e29cc8ce` | `lib/core/services/buffer_preset.dart:13-38`; `NativeVideoPlayer.kt:331-347` | Map a small set of named presets (fast/balanced/smooth) to `min/max/beforeFirstPlay/afterRebuffer` values plus watchdog freeze/connect limits. | Presets are not RAM-derived; the app's policy must derive the class from the probe, not only from user preference. |
| Fixed cache bound | mpv-android@`2353421a` | `app/src/main/java/is/xyz/mpv/MPVView.kt:102-105` | Upper bound reference for any mpv path: 64 MiB (API >= 27) / 32 MiB. | Rejected as policy: a constant is not a 2 GB-class budget. |
| No policy | nextplayer@`593d9321` | `PlayerService.kt:1106-1135` (builder without `LoadControl`) | Nothing taken. | Rejected: ExoPlayer defaults only; no budget reference. |

Decision: `:core:compat` computes the budget from probe data (RAM class, thermal,
display, codec support): live buffer in seconds (seconds, not tens of seconds) and
`LoadControl` bytes derived from the measured class; 2 GB targets cap at 1080p30 and
never 6K; the base APK sets no tunneled playback; RSS < 350 MB is measured by the
t5 harness, not assumed here.

### 1.3 D-pad focus

| item | reference | concrete files/paths (pinned) | taken behaviourally | rejected and why |
|---|---|---|---|---|
| TV D-pad state machine | mpvNova@`e37a94d4` | `app/src/main/java/app/mpvnova/player/MPVActivityDpadNavigation.kt:6-45`; `MPVActivityDpadSelection.kt`; `MPVActivityDpadSkipNavigation.kt` | UP/DOWN reveal the control bar and move the selection index; LEFT/RIGHT are either forwarded to the engine's seek keys or handled as a seek depending on a user flag; explicit first-control focus. | Its ~370-file UI and dialog chrome are not adopted; only ordering/behaviour. |
| Compose focus graph | OwnTV@`0288cca6` | `features/epg/EpgScreen.kt:935-961`; `features/customize/CustomizeScreen.kt:698-699`; `ui/components/FocusTrap.kt`, `DpadLeftPress.kt` | `FocusRequester` graph, `onPreviewKeyEvent` `upTo` helper for row/list navigation, focus trap for overlays, DPAD center/back handling. | GPLv3 code not copied; full EPG/customize UI out of scope. |
| Focus restoration | nextplayer@`593d9321` | `app/src/main/java/dev/anilbeesetti/nextplayer/MainActivity.kt:287-335`; `navigation/TopLevelNavigation.kt:418-468` | Restore focus to a remembered target when returning to a top-level screen. | Phone-first navigation graph not adopted. |
| WebView bridge | ultra-tv@`75667e20` | `android-app/android/app/src/main/java/com/ultratv/tv/MainActivity.java:126-138` (key map) and `:140-150` (dispatch to JS) | Only the idea that remote keys should be translated into the UI's own focus actions. | Rejected: no Compose/Leanback focus; keys are forwarded to JavaScript. |
| No TV focus | just-player-pro@`a2338878` | (search found no `KEYCODE_DPAD`/`onKeyDown` in player sources outside the file chooser) | Nothing. | Rejected: relies on Media3 controller focus, not a TV-grade focus system. |

### 1.4 Error states without dialogs

| item | reference | concrete files/paths (pinned) | taken behaviourally | rejected and why |
|---|---|---|---|---|
| Inline failure text | OwnTV@`0288cca6` | `ui/components/PlayerFailureText.kt:7-9`; `player/PlayerHud.kt:63` | Map a semantic failure reason to a localized inline message rendered in the player HUD; no modal. | GPLv3 code not copied. |
| Diagnostics capture | OwnTV@`0288cca6` | `di/PlayerModule.kt:12-13` (`PlayerDiagnostics`) | Tail the process's own logcat for MediaCodec/AudioTrack errors the engine cannot expose, and surface them as diagnostic detail (redacted). | Whole diagnostics implementation not copied. |
| Canonical error mapping | OpenIPTV@`e29cc8ce` | `lib/shared/utils/friendly_error.dart:15-29`; `lib/shared/widgets/error_state_view.dart` | One canonical mapping for timeout / HTTP status / auth / malformed URL, reused by every screen; inline error state view. | Flutter widget tree not adopted. |
| Modal errors (reject) | mpv-android@`2353421a`; mpvNova@`e37a94d4`; nextplayer@`593d9321`; just-player-pro@`a2338878` | `MPVActivity.kt:977,1044-1047,1215`; `ArchiveExportFlow.kt:148-161`; `PlayerErrorDialogs.kt:15-40`; `PlaybackError.java:16-28` | Nothing. | Rejected: toasts/`AlertDialog` are exactly the pattern the team forbids for playback errors. |

Decision: playback failures render as an inline HUD state with a canonical message
and an optional diagnostics view; no dialog/toast for playback errors. Settings and
licence dialogs are outside this rule.

### 1.5 Dual-engine fallback

| item | reference | concrete files/paths (pinned) | taken behaviourally | rejected and why |
|---|---|---|---|---|
| Shared surface across engines | just-player-pro@`a2338878` | `app/src/main/java/com/brouken/player/engine/EngineUi.java:10-28`; `Media3EngineUi.java:162-172`; `MpvEngineUi.java:154-157`; `README.md:1-12` | Behaviour: engines render into one view whose surface size is set from the decoded format, so an engine switch does not resize the UI. | Unconditional switching is not adopted: it can hide decoder failures and must never become an engine/tunnel default. The Captain decision below permits exactly one gated fallback in the full flavor. |
| Decoder recovery within one engine | nextplayer@`593d9321` | `feature/player/.../service/PlayerService.kt:490-516` | Classify failure (decoder vs parser vs FFmpeg reader), retry once with software/another decoder, publish recovery state to UI; the classification feeds the consecutive-fatal counter below (network failures never count). | AlertDialog recovery UI rejected (`PlayerErrorDialogs.kt:15-40`); only the state machine is taken. |
| Single-step hwdec fallback | mpvNova@`e37a94d4` | `app/src/main/java/app/mpvnova/player/GpuNextFallbackAction.kt:53-74` | One-step `mediacodec` → `mediacodec-copy` retry on render failure (probe-gated), not a loop. | `Build.MODEL` gating rejected; this stays an in-engine retry, not an engine swap. |

**Captain decision (2026-12-10), overriding the REA recommendation.**

1. **Base flavor:** Media3 only. One probe-gated decoder retry (hardware → software/copy).
   No engine switching is possible because `:player:mpv` is not linked in the base flavor.
2. **Full flavor:** Media3 remains the primary engine. After
   `Mechanics.Player.engine_fallback_failures` (3) **consecutive fatal** playback failures —
   decoder/parser/engine-level, **not network** — the selector may fall back **once** to the
   explicit **user-selected/authorized** mpv engine.
   The fallback emits a visible non-blocking notice and a log record.
   The consecutive counter resets on a clean sample.
   There is **no tunnel default**, **no engine default at cold start** (the
   selector starts on the primary; mpv is used only when the user selected/authorized it or
   the gated fallback fires) and **no silent loops** (one fallback per counter run;
   `reset()` is the only way back to the primary).
3. **Consistency with the implementing tasks:** this matches `docs/MODULES.md` §"Player
   engine contract" (t17 `PlayerEngineSelector`: deterministic candidate order, move to the
   next candidate after `Mechanics.Player.engine_fallback_failures` consecutive failures,
   success resets the counter but does not move back, `reset()` returns to primary),
   `Mechanics.Player.engine_fallback_failures = 3` (`docs/PORT_MAP.md`), t21 `:player:mpv`
   (the full-only engine the selector can land on) and the t33 audit. The count is the
   frozen mechanics value, not a new constant.
4. **REA finding retained as a recommendation:** the analysis preferred no automatic
   switching (simpler surface ownership, fewer hidden failures). The Captain overrode it to
   match the product spec (Media3 primary + libmpv/FFmpeg fallback after 3 consecutive
   failures, approved plan §2.3) because the safeguards keep it deterministic and visible:
   base stays Media3-only, full fallback requires user authorization and three consecutive
   fatal failures, a visible notice + log are mandatory, the counter resets on a clean
   sample, and cold-start/tunnel defaults and loops are forbidden.
5. **Licence unaffected:** the fallback does not change §2.3. The full flavor's GPL
   obligations and the "if proprietary distribution is required, the full flavor is not
   shipped" rule stand.

Decision (final): base = Media3 only with one probe-gated decoder retry; full = Media3
primary with the gated one-time mpv fallback above. This supersedes the earlier blanket
rejection of engine switching for the full flavor.

### 1.6 EPG/ingestion UX

| item | reference | concrete files/paths (pinned) | taken behaviourally | rejected and why |
|---|---|---|---|---|
| Source-type model | OwnTV@`0288cca6` | `app/src/main/java/tv/own/owntv/di/AppModule.kt:153-163` (EPG repository + `stalkerAuth`, `stalkerClient`, `xtreamClient`) | Model the provider as source types (M3U, Xtream, Stalker) with EPG sources attached per provider, and surface EPG status per source. | Code is GPLv3; no copy. Server-side Xtream contract belongs to t24, the app ingestion to t32. |
| EPG messaging | OwnTV@`0288cca6` | `features/epg/EpgScreen.kt:91-105` (message/match-summary text mapping) | Distinguish "no playlist", "no data", "all matched", "mismatched ids", "catch-up unavailable" as inline messages rather than generic failures. | Full EPG screen not adopted. |
| Remote setup flow | OwnTV@`0288cca6` | `features/setup/RemoteSetupScreen.kt:1-30` | Remote-first setup with focus restoration on entry. | GPLv3 code not copied. |
| Desktop/WebView ingestion | open-tv@`1bfa78a1`; ultra-tv@`75667e20` | open-tv `src/app/setup/setup.component.ts:36-37`; ultra-tv `ExternalPlayerPlugin.java:14-26` | Nothing. | Rejected: no Android ingestion/EPG code; ultra-tv delegates playback and has no in-app source model to reuse. |

Decision: UX behaviour only (source types, EPG status wording, remote-first setup);
the actual Xtream/M3U/XMLTV client contract is designed in t24/t32, not imported.

### 1.7 Licence-sensitive code

| item | reference | decision |
|---|---|---|
| Any file from a GPL repo | all except ultra-tv (MIT) and the MIT parts listed in §2 | **No reuse.** Behavioural reimplementation only. |
| libmpv/mpv/FFmpeg native build | libmpv-android-video-build@`4e2908f8`; mpvNova@`e37a94d4` | Full flavor only; GPL obligations in §2. Base flavor never links it. |
| MIT/android-file-chooser, DoubleTapPlayerView, MPVLib wrapper | just-player-pro@`a2338878` (`licenses/MIT-libmpv-android.txt`, `licenses/MIT-DoubleTapPlayerView.txt`); libmpv-android-video-build@`4e2908f8` (`LICENSE:1-27`) | Not needed today; if ever used, keep notices. No GPL force. |
| ultra-tv Android shell | ultra-tv@`75667e20` (`LICENSE:1-19`, MIT) | MIT; usable with attribution, but its playback is external so not used for surface/decoder. |

## 2. Licence map

### 2.1 Per repository (from the licence files, not memory)

| repo@SHA | licence file(s) | licence found | files considered for reuse | GPL force |
|---|---|---|---|---|
| mpv-android@`2353421a` | `LICENSE` | MIT app | `BaseMPVView.kt`, `MPVView.kt`, `KeyMapping.kt` (behaviour only) | app MIT; runtime libmpv GPLv2+ if bundled |
| mpvNova@`e37a94d4` | `LICENSE`, `COPYING.GPLv3`, `assets/licenses/THIRD_PARTY_LICENSES.txt` | app MIT; **combined APK GPL-3.0-or-later** | none copied | yes (GPLv3+) |
| libmpv-android-video-build@`4e2908f8` | `LICENSE` | MIT default/full; GPLv3+ encoders-gpl | build recipe only | produced libmpv GPLv2+ |
| OwnTV@`0288cca6` | `LICENSE` | GPLv3 | none copied | yes (GPLv3) |
| open-tv@`1bfa78a1` | `LICENSE` | GPLv2 (no "or later" seen) | none copied | yes (GPLv2-only) |
| ultra-tv@`75667e20` | `LICENSE` | MIT | none copied (external playback) | no |
| OpenIPTV@`e29cc8ce` | `LICENSE`, SPDX headers | GPLv3 | none copied | yes (GPLv3) |
| nextplayer@`593d9321` | `LICENSE` | GPLv3 | none copied | yes (GPLv3) |
| just-player-pro@`a2338878` | `LICENSE`, `licenses/*` | GPLv3 combined; MIT libmpv-android wrapper + DoubleTapPlayerView; LGPL-2.1; ISC libass; Apache/LLVM | none copied | yes (GPLv3) |

### 2.2 Per reused file

**Reused files: none.** Every item in §1 is a behaviour description with a
file:line citation; no source line was copied into this repository. The t16
spot-check (no code fences, no code-like indented declarations) and the repository
`git status` (only `docs/REA_*.md` added) support that.

If a specific file were ever reused, the licence matrix above decides it: MIT files
(mpv-android app, ultra-tv shell, MPVLib wrapper, DoubleTapPlayerView) require only
their notice; GPLv2/GPLv3 files force the combined work to that GPL version and
require source disclosure, which is incompatible with a proprietary distribution.

### 2.3 GPL decision: base flavor vs full flavor

The build wiring is already split (`app/port/app/build.gradle.kts:24-41,92-110`;
`settings.gradle.kts:31-49`): `base` links only common modules (Media3, AndroidX,
Compose, Kotlin, security-crypto — all Apache-2.0), while `full` adds `:player:mpv`
(libmpv) and `:qoe:conviva`. `docs/BUILD.md:397-398,436-437` records that the base
runtime graph has zero matches for `player:mpv`/`qoe:conviva`.

- **Base flavor (shipping candidate):** no GPL code; dependency licences are
  Apache-2.0 (AndroidX, Compose, Media3, Kotlin, security-crypto). Distribution with
  the Apache notices is compatible with proprietary distribution. This is the build
  the device acceptance uses (`app-base-<abi>-debug.apk`; release unsigned per ABI
  for the size gate only).
- **Full flavor (libmpv, internal only for now):** `:player:mpv` links libmpv, which
  is GPLv2+; if FFmpeg is built with `--enable-gpl`/`--enable-version3` the combined
  binary is effectively GPLv3 (mpvNova's own notice shows this:
  `THIRD_PARTY_LICENSES.txt:1-14`). Shipping it means the whole combined APK is a
  GPL work: complete corresponding source (mpv/FFmpeg exact versions + build
  scripts + local modifications) must be provided, no additional restrictions may
  be imposed, and the source offer must be valid (GPLv2 §3 / GPLv3 §6).
- **Conviva conflict:** `:qoe:conviva` is a closed commercial SDK. A GPL libmpv
  combined with a closed Conviva SDK cannot be distributed under proprietary terms.
  Therefore: if proprietary distribution is required, the full flavor is not shipped.
  Either the full flavor stays internal/never distributed, or Conviva is
  removed/replaced and the GPL source-offer obligation is accepted.
- **Source offer mechanics:** the repository itself is the source home. For any
  distributed full-flavor binary, ship or offer the complete corresponding source
  for libmpv/FFmpeg at the pinned versions plus the build scripts and modifications
  used, alongside the licence texts; keep the offer valid for the required period.

Decision: ship base; treat full as non-distributed until a licence decision
(remove Conviva or accept GPL distribution). No GPL code is present in the repo
today (`:player:mpv` is a placeholder per `docs/BUILD.md:397-398`).

## 3. Checklist against t16 (verified)

| # | doc | exists | URL | SHA match | (a)-(e) | code fences | code-like lines |
|---|---|---|---|---|---|---|---|
| 1 | `REA_mpv-android.md` | yes | yes | yes | 5/5 | 0 | 0 |
| 2 | `REA_mpvNova.md` | yes | yes | yes | 5/5 | 0 | 0 |
| 3 | `REA_libmpv-android-video-build.md` | yes | yes | yes | 5/5 | 0 | 0 |
| 4 | `REA_OwnTV.md` | yes | yes | yes | 5/5 | 0 | 0 |
| 5 | `REA_open-tv.md` | yes | yes | yes | 5/5 | 0 | 0 |
| 6 | `REA_ultra-tv.md` | yes | yes | yes | 5/5 | 0 | 0 |
| 7 | `REA_OpenIPTV.md` | yes | yes | yes | 5/5 | 0 | 0 |
| 8 | `REA_nextplayer.md` | yes | yes | yes | 5/5 | 0 | 0 |
| 9 | `REA_just-player-pro.md` | yes | yes | yes | 5/5 | 0 | 0 |

Result: 9/9 docs exist with the expected URL and exact 40-hex SHA, all five required
questions, no fenced code and no code-like indented declarations. `REA_LICENSES.md`
has 9 repository rows plus the GPL-obligations section. No cloned repository exists
inside the workspace (clones are under `%TEMP%\ottnavigator-rea`); `git status` in
`app/port` lists only the new `docs/REA_*.md` files.

Unresolved / alternative repos (from t16, unchanged):

- **OpenIPTV** requested `https://github.com/Waldidilydodo/OpenIPTV` does not exist
  (git exit 128, "remote: Repository not found."); the analysis uses the verified
  alternative `Hunter-Clipper/OpenIPTV`@`e29cc8ce10459ed83dc55866156f9140ffbf9b24`.
- **open-tv** (`Fredolx/open-tv`@`1bfa78a1`) resolves but is a desktop Tauri app
  (0 `.kt`/`.java`/`AndroidManifest.xml` files, external mpv binary); it is recorded
  as a mismatch with the intended "opentv" Android reference and contributes nothing
  to surface/decoder/buffer/D-pad decisions.

Known limitations recorded honestly: OwnTV's `LiveBuffer` implementation is absent
from the clone (only call sites are citable); mpv-android's GPL build flags are not
spelled out in its build scripts (the GPL runtime comes from libmpv itself);
mpvNova's Fire TV crop is a model-name branch and is therefore explicitly rejected.

Citation scope: every repository citation above comes from a clone pinned at the
SHA in the table at the top of this file and is present in the matching t16 doc (spot-checked by string search).
The build/readiness files cited in §2.3 (`app/port/app/build.gradle.kts`,
`settings.gradle.kts`, `docs/BUILD.md`, `docs/devices/README.md`) are outside the
nine t16 docs by design; they are cited only for the flavor split and the blocked
device status, not as reference-repo evidence.

No device claims: this artifact contains no install, playback, RSS, ANR or zapping
result. Device criteria remain BLOCKED per `docs/devices/README.md` until an ADB
target exists.

