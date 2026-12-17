# REA: just-player-pro (dual-engine Media3+mpv; GPLv3)

- Requested URL: https://github.com/Zain-Imam/just-player-pro
- Verified URL: same (resolved, public)
- Commit SHA: `a2338878da254d009fc15f54c7e62e71f6a62565`
- Cloned: 2026-12-10 into `%TEMP%\ottnavigator-rea\just-player-pro` (not vendored)
- What it is: a GPLv3 Android player bundling **two engines** — Media3/ExoPlayer
  and a full mpv build — and switching between them; touch and remote support.
- README: `README.md:1-12` states "Media3/ExoPlayer and a full build of mpv ship
  inside one app, and the player moves between them on its own", and "driven by a
  finger … or by a D-pad".

Top-level layout: `app/` (Java player + `engine/`, `mpv/`), `android-file-chooser/`,
`doubletapplayerview/`, `licenses/`, `docs/`, `tools/`, `LICENSE`,
`THIRD-PARTY-NOTICES.md`.

## (a) Surface/decoder initialisation and A/V-sync avoidance

- Two engine UIs implement one interface (`app/src/main/java/com/brouken/player/engine/EngineUi.java:10-28`):
  `Media3EngineUi` and `MpvEngineUi`. Both size the *same* view surface from the
  decoded format instead of letting the decoder own scaling:
  `engine/Media3EngineUi.java:162-172` and `engine/MpvEngineUi.java:154-157`
  call `playerView.getVideoSurfaceView()` and adjust the `SurfaceView` holder
  (`setFixedSize` / `setSizeFromLayout`). That is a useful cross-engine "one
  surface, engine swaps content" idea.
- Engine swap is handled in `app/src/main/java/com/brouken/player/PlayerActivity.java`
  and `engine/SessionPlayer.java`; A/V sync is each engine's own (Media3 clock or
  mpv clock). No shared sync algorithm is implemented by the app, so nothing can
  be cited as a custom sync policy.
- The MPV path is a full `MpvPlayer` (`app/src/main/java/com/brouken/player/mpv/MpvPlayer.java`)
  with JNI; Media3 path uses `CustomPlayerView` (`app/src/main/java/com/brouken/player/CustomPlayerView.java`).

## (b) RAM ceiling and buffer calculation

- This is the only repo in the set with an explicit memory-tiered buffer policy:
  `app/src/main/java/com/brouken/player/BufferProfile.java:18-48` defines tiers
  with `(minBufferMs, maxBufferMs, backBufferMs, targetBufferMb)`:
  LOW 30 s/120 s/30 s/64 MB, BALANCED 50 s/300 s/75 s/192 MB,
  HIGH 60 s/600 s/150 s/384 MB, BATTERY_SAVER 20 s/60 s/15 s/24 MB,
  LIVE 5 s/15 s/4 s/16 MB.
- Tier selection reads `ActivityManager.MemoryInfo.totalMem`:
  `BufferProfile.java:50-64` (MiB) and `:66-73` — below 4,500 MB is LOW, below
  6,500 MB BALANCED, else HIGH. Battery saver is separate (`:75-98`), and
  `looksLive()` detects rtmp/rtsp/udp/srt/`.m3u8` (`:100-111`).
- Reboot protection for live: `engine/PatientLoadControl.java:13-40` wraps the
  default `LoadControl` and, after a rebuffer, requires a patience-adjusted amount
  of buffered media before resuming (`goalUs`), logging how much it held.
- Assessment for our targets: the memory tiers are calibrated for 4.5 GB+ devices;
  a 2 GB stick would always fall in LOW (30 s min / 120 s max), which is wrong for
  live IPTV. The LIVE tier (5 s/15 s/4 s/16 MB) is the useful piece: it shows a
  live class must be selected by stream type/capability, not by device memory
  alone. This directly supports "2 GB never 6K" and a seconds-level live buffer.

## (c) D-pad focus and dialog-free error states

- No custom D-pad key handling was found in the player sources: a search for
  `KEYCODE_DPAD|onKeyDown|dispatchKeyEvent` in `app/src/main/java/com/brouken/player`
  finds only the bundled `android-file-chooser` library (`keyListener.java:47-89`),
  not the player. The player relies on Media3 `PlayerView` controller focus
  (DPAD default focus traversal), which is not a TV-grade focus system.
- Errors are modal dialogs: `app/src/main/java/com/brouken/player/PlaybackError.java:16-28`
  builds an `AlertDialog` with OK / error-code / share buttons and explicitly
  focuses the positive button via `Utils.showFocused(...)`. So it fails the
  "error states without dialogs" requirement.

## (d) Licence of files that could be reused; GPL force

- `LICENSE:1-10` is GNU GPLv3 (35,823 bytes).
- `licenses/` contains the per-component notices: `GPL-2.0.txt` (mpv/libmpv),
  `MIT-libmpv-android.txt`, `MIT-DoubleTapPlayerView.txt`, `LGPL-2.1.txt`,
  `ISC-libass.txt`, `Apache-2.0.txt`, `Apache-2.0-with-LLVM-exception-libcxx.txt`.
  The MIT wrapper and DoubleTapPlayerView parts are permissively licensed and
  reusable with notices; the combined app remains GPLv3.
- Copying player code forces GPLv3 on the combined work and complete source
  disclosure. `THIRD-PARTY-NOTICES.md` documents the aggregation.

## (e) What it does not contribute; why discarded

- GPLv3 blocks code reuse.
- Two engines is exactly the complexity the team excluded ("no tunnel default",
  Media3 vertical slice); an engine-swap player would hide decoder failures that
  a probe-driven policy must surface.
- Its memory tiers are device-RAM tiers, not a 2 GB-class live budget; only the
  LIVE tier and `PatientLoadControl` behavior are retained.
- Error UX is modal. Discarded as code; retained for the live-buffer and
  rebuffer-patience behavior.

## Evidence index

`EngineUi.java:10-28`; `Media3EngineUi.java:162-172`; `MpvEngineUi.java:154-157`;
`BufferProfile.java:18-111`; `PatientLoadControl.java:13-40`;
`PlaybackError.java:16-28`; `README.md:1-12`; `LICENSE:1-10`;
`licenses/GPL-2.0.txt`, `licenses/MIT-libmpv-android.txt`,
`licenses/MIT-DoubleTapPlayerView.txt`, `licenses/LGPL-2.1.txt`,
`licenses/ISC-libass.txt`, `THIRD-PARTY-NOTICES.md`.

