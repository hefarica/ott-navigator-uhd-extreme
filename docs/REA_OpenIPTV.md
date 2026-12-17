# REA: OpenIPTV (requested candidate failed; verified alternative analysed)

- Requested URL: https://github.com/Waldidilydodo/OpenIPTV
- **Exact failure** (git 2.53.0, `--depth 1`):
  `Cloning into '...\OpenIPTV'...`
  `remote: Repository not found.`
  `fatal: repository 'https://github.com/Waldidilydodo/OpenIPTV/' not found`
  (exit 128). The repository does not exist publicly; no content was invented.
- Verified alternative (used for this analysis):
  https://github.com/Hunter-Clipper/OpenIPTV — commit
  `e29cc8ce10459ed83dc55866156f9140ffbf9b24`, cloned 2026-12-10 into
  `%TEMP%\ottnavigator-rea\OpenIPTV-alt-hunter` (not vendored). It is a
  GPLv3, ad-free IPTV player for Android / Android TV / Fire TV, Flutter UI with
  a native Kotlin Media3 engine.
- Another search hit, `shayanline/OpenIPTV`, is a web/Tauri build (TypeScript/
  WASM, `platforms/`, `wasm/`) and was **not** used because the Hunter-Clipper
  repo is the Android-native implementation.

Top-level layout of the alternative: `lib/` (Dart UI), `android/` (Kotlin native
engine + Flutter host), `ios/`, `macos/`, `packages/`, `tools/`, `docs/`,
`LICENSE` (GPLv3).

## (a) Surface/decoder initialisation and A/V-sync avoidance

- The native engine is Media3/ExoPlayer, and the repo documents why it moved off
  mpv: mpv's hardware decoder was repeatedly resetting on a low-end Android TV
  device with a real IPTV stream (`android/app/src/main/kotlin/com/openiptv/app/NativeVideoPlayer.kt:41-46`).
- Surface choice is deliberate: a `TextureRegistry.SurfaceTexture` + `Surface`
  rather than a `SurfaceProducer`, because Android 10+'s ImageReader-backed
  producer ignores the decoder crop rectangle and padded TV buffers produced a
  green border (`NativeVideoPlayer.kt:66-73`). Output routing picks car screen,
  claimed SurfaceView layer, or the Flutter texture
  (`NativeVideoPlayer.kt:75-83,122-142`); `exoPlayer.setVideoSurface` is called
  on route changes (`NativeVideoPlayer.kt:80-86,136-142`).
- A/V-sync avoidance is engineering, not a single setting: frame-rate probing and
  matching live in `FrameRateProbe.kt`, `FrameRateMatcher.kt`, `FrameCadence.kt`
  (the latter documents that ExoPlayer snaps frame releases and that the picture is
  drawn into a Flutter texture, so ExoPlayer's own frame-rate strategy is not
  enough: `FrameRateMatcher.kt:22`); audio delay is applied by a custom
  `AudioDelayProcessor` (`AudioDelayProcessor.kt:81-94`). A `VideoDiagnostics`
  listener watches decoder initialisation (`NativeVideoPlayer.kt:279-300`).

## (b) RAM ceiling and buffer calculation

- Buffer presets are user-facing, not RAM-derived: `BufferPreset`
  (`lib/core/services/buffer_preset.dart:13-38`) defines FAST/BALANCED/SMOOTH by
  watchdog freeze/connect limits (4 s/8 s, 7 s/11 s, 12 s/16 s). The native
  engine maps the preset to `DefaultLoadControl` parameters
  (`NativeVideoPlayer.kt:110-113,331-347`) and has separate multi-view tile
  bounds (8-15 s: `NativeVideoPlayer.kt:54-56`).
- There is **no** `ActivityManager`/`isLowRamDevice` memory tier; the app does not
  derive a byte budget from RAM. It is still useful as a mapping from a preset
  name to concrete LoadControl values.

## (c) D-pad focus and dialog-free error states

- Flutter TV focus system: `lib/shared/widgets/tv_focusable.dart:17-34` defines
  one focus style for the whole TV UI; `tv_keep_focus.dart`,
  `tv_nav_rail_focus.dart`. Native side handles long-press keys
  (`android/.../MainActivity.kt:175-180`).
- Errors are mapped to friendly text rather than modal dialogs:
  `lib/shared/utils/friendly_error.dart:15-29` canonicalises timeouts/HTTP/auth
  failures, rendered by `lib/shared/widgets/error_state_view.dart` and
  `friendly_error_widget.dart`. This is a good behavioral reference for
  "error states without dialogs".

## (d) Licence of files that could be reused; GPL force

- `LICENSE:1-10` is GNU GPLv3 (35,823 bytes). Dart files carry explicit SPDX
  headers, e.g. `lib/core/services/buffer_preset.dart:1-4`
  (`SPDX-License-Identifier: GPL-3.0-only`).
- Copying any of it forces GPLv3 on the combined app and complete corresponding
  source. Behavioral reimplementation only.

## (e) What it does not contribute; why discarded

- GPLv3 blocks code reuse.
- Flutter + platform-channel architecture is not our Kotlin/Compose media slice;
  porting it would add a whole UI framework.
- No RAM-derived ceiling: buffers are presets and watchdog timeouts, not a
  2 GB-class budget; useful only as evidence that a small live buffer (seconds)
  is the right default for live TV and that `SurfaceTexture` crop handling matters
  on TV chips.
- Discarded as code; retained for the SurfaceTexture/crop insight, the
  LoadControl preset mapping and the user-facing error wording approach.

## Evidence index

`NativeVideoPlayer.kt:41-46,54-56,66-83,110-113,122-142,279-300,331-347`;
`FrameRateMatcher.kt:22`; `AudioDelayProcessor.kt:81-94`;
`lib/core/services/buffer_preset.dart:13-38`;
`lib/shared/widgets/tv_focusable.dart:17-34`;
`lib/shared/utils/friendly_error.dart:15-29`; `LICENSE:1-10`.

