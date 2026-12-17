# REA: OwnTV (remote-first IPTV player, Compose for TV)

- Requested URL: https://github.com/ahXN00/OwnTV
- Verified URL: same (resolved, public)
- Commit SHA: `0288cca6775db98d57b3e055112e1f57a602009a`
- Cloned: 2026-12-10 into `%TEMP%\ottnavigator-rea\OwnTV` (not vendored)
- What it is: a GPLv3 Android-TV IPTV player (Kotlin, Compose for TV) with two
  engines: libmpv for full playback and ExoPlayer/Media3 for previews.

Top-level layout: `app/` (all Kotlin/Compose code), `baselineprofile/`, `docs/`,
`extras/`, `gradle/`, `tools/`, `LICENSE`, `README.md`.

## (a) Surface/decoder initialisation and A/V-sync avoidance

- mpv video is hosted by a Compose-interop `SurfaceView` with explicit callbacks:
  `app/src/main/java/tv/own/owntv/player/MpvVideoSurface.kt:29-59`
  (`surfaceCreated` → `player.attachSurface`, `surfaceChanged` → `setSurfaceSize`,
  `surfaceDestroyed` → `detachSurface`).
- It actively corrects display cadence instead of re-implementing A/V sync:
  `MpvVideoSurface.kt:38-45` asks the display for a refresh rate matching the
  video fps (with `seamlessOnly=false`, so a real TV mode switch is allowed) and
  re-applies it on every surface recreate (`MpvVideoSurface.kt:47-50`). It also
  documents that the decoder always fills the surface edge-to-edge and zoom is done
  by sizing the view (`MpvVideoSurface.kt:61-68`), which avoids surface resizes
  mid-playback.
- Engines are separated: libmpv for the full player, Media3 only for the fast Live
  preview and hero preview (`app/src/main/java/tv/own/owntv/di/PlayerModule.kt:10-25`).
  `PlayerModule.kt:12-13` registers a `PlayerDiagnostics` that tails the
  process's own logcat for MediaCodec/AudioTrack errors the engines can't expose —
  a behavioral idea worth reimplementing, not copying.

## (b) RAM ceiling and buffer calculation

- The app knows the low-RAM class: `app/src/main/java/tv/own/owntv/OwnTVApp.kt:184`
  reads `ActivityManager.isLowRamDevice`. It also frees the demuxer cache when the
  TV is switched off while playback is running
  (`app/src/main/java/tv/own/owntv/MainActivity.kt:127`).
- Live buffering is a named policy object (`tv.own.owntv.core.settings.LiveBuffer`)
  used from settings/UI: `SettingsViewModel.kt:941,948`,
  `VideoPlayerSettingsScreen.kt:1086` (mentions `targetBufferBytes` as the binding
  cap on 4K feeds), `:1111-1112` (preroll choices), `:1553-1554` (custom latency
  min/max). **Limitation:** the definition of `LiveBuffer` is not present in the
  checked-out tree (the `core` package contains only `i18n/` in this clone), so
  the actual byte formula cannot be cited; only its call sites and the
  `isLowRamDevice` signal are evidence.
- Result: a useful signal (`isLowRamDevice`, cache release on TV-off) but no
  citable formula such as "PSS budget -> buffer bytes".

## (c) D-pad focus and dialog-free error states

- Focus is Compose-for-TV native: `FocusRequester` everywhere (e.g.
  `features/epg/EpgScreen.kt:935-961` handles DPAD center/left/right/up/down;
  `features/customize/CustomizeScreen.kt:698-699` adds an `onPreviewKeyEvent`
  `upTo` helper), plus `ui/components/FocusTrap.kt`, `ui/components/DpadLeftPress.kt`,
  `ui/components/GridFocus.kt`.
- Errors are rendered as text, not modal dialogs: semantic failure reasons are
  mapped in `ui/components/PlayerFailureText.kt:7-9` and rendered by the player
  HUD (`player/PlayerHud.kt:63` imports the same `displayText`). Diagnostic
  capture is a logcat tailer (`di/PlayerModule.kt:12-13`) rather than an error
  dialog. (Settings/update/login flows elsewhere do use dialogs; the *playback*
  failure path is the dialog-free part.)
- This is the closest reference to the team's remote-first, dialog-free intent.

## (d) Licence of files that could be reused; GPL force

- `LICENSE:1-10` is GNU GPLv3 (35,149 bytes). The whole repository is GPLv3;
  Kotlin files carry no separate permissive header. **Copying any code forces
  GPLv3 on our combined app and requires complete corresponding source.**
- The only reusable outputs are behavioral patterns (focus graph, diagnostic
  tailer, surface handshake), which must be reimplemented. If any file is copied,
  the app must be GPLv3-compatible; that conflicts with shipping a closed vertical
  slice unless the team accepts GPL.

## (e) What it does not contribute; why discarded

- GPLv3 blocks code reuse for a non-GPL app.
- The buffer policy object's implementation is absent from this clone
  (`core/` has only `i18n/`), so it cannot be cited as a formula even if the
  licence were acceptable.
- Scope is a full IPTV app with guide/EPG/recording/multiview — far larger than
  the vertical slice; its engine split (mpv + Media3) is not our target (Media3
  only), so only patterns transfer.

## Evidence index

`MpvVideoSurface.kt:29-68`; `di/PlayerModule.kt:10-25`;
`OwnTVApp.kt:184`; `MainActivity.kt:127`; `SettingsViewModel.kt:941,948`;
`VideoPlayerSettingsScreen.kt:1086,1111-1112,1553-1554`;
`EpgScreen.kt:935-961`; `CustomizeScreen.kt:698-699`;
`PlayerFailureText.kt:7-9`; `PlayerHud.kt:63`; `LICENSE:1-10`.

