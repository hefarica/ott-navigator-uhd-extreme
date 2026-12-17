# REA: mpvNova (TV-first mpv-android fork)

- Requested URL: https://github.com/Laskco/mpvNova
- Verified URL: same (resolved, public)
- Commit SHA: `e37a94d477616e8a7d6cc9e6ee54c753ae8401ba`
- Cloned: 2026-12-10 into `%TEMP%\ottnavigator-rea\mpvNova` (not vendored)
- What it is: a TV/Google-TV/Fire-TV fork of mpv-android with a very large
  player UI (`app/src/main/java/app/mpvnova/player/`, ~370 Kotlin files) and
  prebuilt native libraries (`app/src/main/jniLibs/arm64-v8a/libmpv.so` etc.).

Top-level layout: `app/`, `native/`, `buildscripts/`, `config/`, `design/`,
`docs/`, `fastlane/`, `LICENSE`, `COPYING.GPLv3`, `README.md`.

## (a) Surface/decoder initialisation and A/V-sync avoidance

- Same `SurfaceView` + `SurfaceHolder.Callback` base as mpv-android, extended for TV:
  `app/src/main/java/app/mpvnova/player/BaseMPVView.kt:18` declares the class and
  `BaseMPVView.kt:119-143` handles `surfaceChanged/Created/Destroyed` with
  `mpvAttachSurface`.
- Decoder startup is a small state machine: `MPVViewConfig.kt:24-56` maps a
  startup decoder mode (AUTO_SAFE, HW+, HW, SW, GNEXT, GNEXT_DIRECT, Shield H10P,
  mpv.conf) to `vo`/`hwdec`; `MPVView.kt:147-153` sets `gpu-context=android`,
  `hwdec`, `ao=audiotrack,opensles` and `audio-set-media-role=yes`.
- It explicitly suppresses libmpv's own OSD to avoid overlay drift:
  `MPVView.kt:156-160` (`osd-on-seek=no`, `osd-bar=no`), and
  `MPVActivityControlsOverlay.kt:111` notes that overlay composition over
  `SurfaceView` drifts with Hi10p software decode — the UI keeps the video in the
  surface and the chrome in the app layer.
- A/V-sync policy is option-based: `video-sync` from preferences
  (`MPVView.kt:125`, modes listed in `MPVViewDefaults.kt:17-31`), and GPU-next
  render failures trigger decoder fallbacks: `GpuNextFallbackAction.kt:53-74`
  (retry with `mediacodec-copy`) and `MPVActivityObserverDispatch.kt:227-230`.
- Fire TV-specific: `FireTvVideoEdgeWorkaround.kt:6-38` applies a 16-row edge crop
  for HEVC + Dolby Vision UHD **only when `Build.MODEL` equals `AFTDCT31`**. This
  is a model-name quirk, which the team LAW forbids ("never a model-name ceiling;
  quirks only correct what the probe confirms"). Useful as an anti-pattern to
  reject, not to copy.

## (b) RAM ceiling and buffer calculation

- The cache bound is inherited as a constant from mpv-android:
  `MPVView.kt:161-164` ("Match upstream mpv-android's demuxer cache bounds") via
  `defaultDemuxerCacheBytes()`. It is not derived from device RAM or measured RSS.
- The UI exposes the four mpv knobs that matter for live TV: forward cache,
  backward cache, target seconds, stream buffer size and timeout, with explicit
  ranges (forward 8-512 MiB, back 0-128 MiB, cache-secs 1-600, stream buffer
  4-4096 KiB): `app/src/main/java/app/mpvnova/player/NetworkSettings.kt:28-42`.
  This is a *manual* budget, not a policy engine.

## (c) D-pad focus and dialog-free error states

- Strongest D-pad reference of the mpv family: dedicated files
  `MPVActivityDpadNavigation.kt:6-45` (UP/DOWN reveal controls and move selection;
  LEFT/RIGHT either forwarded to mpv input.conf or handled as a seek), plus
  `MPVActivityDpadSelection.kt`, `MPVActivityDpadSkipNavigation.kt`,
  `TvScrollbars.kt`, `TvSmoothScrollView.kt`, `TvNativeScrollbarRecyclerView.kt`.
  Focus is requested explicitly (`requestFirstControlFocusIfNeeded`,
  `MPVActivityDpadNavigation.kt:14`; `PreferenceActivity.kt:128`).
- Errors are toast/dialog based: `Toast` is used across the app (e.g.
  `app/src/main/java/app/mpvnova/player/preferences/ArchiveExportFlow.kt:148-161`)
  and `AlertDialog` for update/login/licence flows
  (`preferences/AppUpdateDialogs.kt:85-119`, `preferences/LicenseDialogs.kt:40-75`).
  So the "no dialogs" requirement is not met by this reference.

## (d) Licence of files that could be reused; GPL force

- `LICENSE:1-22` is MIT (Ilya Zhuravlev, sfan5, plus 2026 Laskco). App Kotlin files
  are MIT **as repository text**, but the distributed APK is not: the repo's own
  third-party notice states it explicitly — "Because the distributed APK bundles
  FFmpeg built with --enable-gpl --enable-version3 alongside GPL/LGPL native
  libraries, the combined mpvNova application is distributed under … GPL-3.0-or-later"
  (`app/src/main/assets/licenses/THIRD_PARTY_LICENSES.txt:1-14`; GPLv3 text in
  `app/src/main/assets/licenses/COPYING.GPLv3:1-...`).
- Therefore copying any of its code into a non-GPL app is not allowed. Even the
  MIT-surface files are entangled with GPL native libraries at distribution time.
- The only safe reuse is behavioral: the decoder-mode state machine and D-pad
  ordering, reimplemented for Media3.

## (e) What it does not contribute; why discarded

- GPLv3 combined distribution and ~370-file TV UI are far outside the team's
  vertical slice.
- The Fire TV edge crop is a model-name branch (`FireTvVideoEdgeWorkaround.kt:6-38`)
  that violates the "probe first, never a model-name ceiling" law; the correct
  equivalent is a capability/format probe, not `Build.MODEL`.
- No RAM/RSS budget policy: cache bounds are constants and manual settings.
- Discarded as a code source; retained as the best reference for D-pad ordering,
  decoder fallback and the anti-pattern list.

## Evidence index

`BaseMPVView.kt:18,119-143`; `MPVView.kt:125,147-166`;
`MPVViewConfig.kt:24-56`; `MPVViewDefaults.kt:17-31`;
`GpuNextFallbackAction.kt:53-74`; `MPVActivityObserverDispatch.kt:227-230`;
`MPVActivityControlsOverlay.kt:111`; `FireTvVideoEdgeWorkaround.kt:6-38`;
`NetworkSettings.kt:28-42`; `MPVActivityDpadNavigation.kt:6-45`;
`PreferenceActivity.kt:128`; `ArchiveExportFlow.kt:148-161`;
`AppUpdateDialogs.kt:85-119`; `LicenseDialogs.kt:40-75`;
`LICENSE:1-22`; `app/src/main/assets/licenses/THIRD_PARTY_LICENSES.txt:1-14`.
