# REA: nextplayer (Media3/Compose reference; GPLv3)

- Requested URL: https://github.com/anilbeesetti/nextplayer
- Verified URL: same (resolved, public)
- Commit SHA: `593d9321d3972135a5e68b445572aa5d608e8933`
- Cloned: 2026-12-10 into `%TEMP%\ottnavigator-rea\nextplayer` (not vendored)
- What it is: a GPLv3 Android video player (Kotlin, Compose, Media3 ExoPlayer)
  for local/remote files; not an IPTV app.

Top-level layout: `app/`, `core/` (common/data/database/datastore/domain/ui),
`feature/player/`, `docs/`, `fastlane/`, `tools/`, `LICENSE`, `PLAYER_API.md`.

## (a) Surface/decoder initialisation and A/V-sync avoidance

- The ExoPlayer instance is built inside a `MediaSessionService`:
  `feature/player/src/main/java/dev/anilbeesetti/nextplayer/feature/player/service/PlayerService.kt:1106-1135`
  (`ExoPlayer.Builder` + renderers factory + track selector + media source
  factory + audio attributes; no explicit `LoadControl`).
- The video surface is Media3's Compose `PlayerSurface` with an explicit surface
  type: `feature/player/src/main/java/dev/anilbeesetti/nextplayer/feature/player/PlayerContentFrame.kt:79-96`
  uses `androidx.media3.ui.compose.PlayerSurface` with
  `SURFACE_TYPE_SURFACE_VIEW`, and reports the video rect on layout for PiP
  (`PlayerContentFrame.kt:81-90`). That is a clean Media3+Compose surface pattern
  worth reimplementing.
- A/V sync is delegated to ExoPlayer; the repo's distinguishing work is decoder
  recovery rather than clock handling: `PlayerService.kt:490-516` (`onPlayerError`)
  classifies decoder failure, primary-parser failure and FFmpeg-reader failure and
  calls `DecoderRecoveryManager` / `handleDecoderFailure`. Decoder state is
  published to the UI (`PlayerService.kt:503-515`).

## (b) RAM ceiling and buffer calculation

- No RAM-derived ceiling and no buffer configuration: the builder at
  `PlayerService.kt:1106-1135` sets renderers, track selector, media source
  factory, audio attributes and noisy-headset handling, but **never** calls
  `setLoadControl`/`DefaultLoadControl`/`setBufferDurationsMs`. A search for
  `LoadControl`/`setBufferDurationsMs` in `feature/player/src/main` finds no
  player-buffer configuration (only unrelated `ByteBuffer` test code elsewhere).
- Therefore: ExoPlayer defaults only; not a reference for the 2 GB budget policy.

## (c) D-pad focus and dialog-free error states

- TV focus exists in the app shell: Compose `FocusRequester` wiring in
  `app/src/main/java/dev/anilbeesetti/nextplayer/MainActivity.kt:287-335`,
  `navigation/TopLevelNavigation.kt:418-468`, `feature/more/screens/more/MoreScreen.kt:188-238`,
  with dedicated androidTest focus suites (`TvMediaFocusTest`, `TvSettingsFocusTest`,
  `TopLevelFabFocusTest`). It is a phone-first UI with TV focus support, not a
  remote-first TV layout.
- Errors are modal: `feature/player/.../ui/PlayerErrorDialogs.kt:15-40` uses a
  Compose `AlertDialog` for decoder-recovery confirmation, and
  `MediaPlayerScreen.kt:3` imports `Toast` for messages. So it does not meet the
  "no dialogs" requirement; the decoder recovery *state machine* is the useful
  part.

## (d) Licence of files that could be reused; GPL force

- `LICENSE:1-10` is GNU GPLv3 (35,823 bytes). Copying any file forces GPLv3 on
  the combined application and requires complete corresponding source.
- No permissive sub-licence was found for the player files; the `core` modules are
  covered by the same GPLv3 `LICENSE`.

## (e) What it does not contribute; why discarded

- GPLv3 blocks code reuse.
- It is a local-library player: no HLS/TS live playback, no IPTV zap model, no
  LAN fixtures, no memory budget. Its Media3 surface and decoder-recovery
  patterns are the only transferable behavior, and they must be reimplemented.
- Discarded as a code source; retained as a Media3 surface/compose and
  decoder-recovery reference.

## Evidence index

`PlayerService.kt:490-516,1106-1135`; `PlayerContentFrame.kt:79-96`;
`PlayerErrorDialogs.kt:15-40`; `MediaPlayerScreen.kt:3`;
`MainActivity.kt:287-335`; `TopLevelNavigation.kt:418-468`;
`MoreScreen.kt:188-238`; `LICENSE:1-10`.

