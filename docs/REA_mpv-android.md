# REA: mpv-android (surface/decoder reference)

- Requested URL: https://github.com/mpv-android/mpv-android
- Verified URL: same (resolved, public)
- Commit SHA: `2353421a51399e751780e90ef594dd72f781ef26`
- Cloned: 2026-12-10 into `%TEMP%\ottnavigator-rea\mpv-android` (outside the repo, not vendored)
- What it is: Android app around libmpv; MIT app code, GPL libmpv runtime.

Top-level layout: `app/` (Kotlin/Java UI, `is.xyz.mpv`), `buildscripts/` (NDK
build of mpv/FFmpeg), `docs/`, `fastlane/`, `gradle/`, `LICENSE`, `README.md`.

## (a) Surface/decoder initialisation and A/V-sync avoidance

- The video host is a `SurfaceView` implementing `SurfaceHolder.Callback`:
  `app/src/main/java/is/xyz/mpv/BaseMPVView.kt:11` and the three callbacks at
  `BaseMPVView.kt:79-107`. `surfaceCreated` calls `MPVLib.attachSurface` and sets
  `force-window=yes` (`BaseMPVView.kt:83-87`); `surfaceChanged` pushes
  `android-surface-size` (`BaseMPVView.kt:79-81`); `surfaceDestroyed` sets
  `vo=null`, disables `force-window`, then detaches (`BaseMPVView.kt:98-106`).
- Decoder selection is an mpv option set at init, not an Android `MediaCodec`
  wrapper: `hwdec` and `hwdec-codecs` at `app/src/main/java/is/xyz/mpv/MPVView.kt:94-95`,
  `gpu-context=android`/`opengl-es=yes` at `MPVView.kt:92-93`, and a runtime
  `cycle-values hwdec ...` at `MPVView.kt:349`.
- A/V sync is delegated to libmpv's internal clock; the app only chooses the
  `video-sync` mode from preferences (`MPVView.kt:78-79`), audio output
  `ao=audiotrack,opensles` and Android media role (`MPVView.kt:96-97`). It avoids
  owning a frame queue: no `MediaCodec`/`SurfaceTexture` pipeline exists in the app.

## (b) RAM ceiling and buffer calculation

- There is a single fixed demuxer cache bound, chosen only by API level, not by
  device RAM: 64 MiB forward/back on API >= 27 (`O_MR1`), else 32 MiB
  (`MPVView.kt:102-105`). No `ActivityManager`/`isLowRamDevice` query and no
  measured-RSS feedback exist in the repo. This is a hard-coded ceiling, not a
  derived budget.

## (c) D-pad focus and dialog-free error states

- D-pad is translated into mpv input names: `KeyMapping.kt:21-24` maps
  DPAD_UP/DOWN/LEFT/RIGHT to `UP/DOWN/LEFT/RIGHT`; `MPVActivity.dispatchKeyEvent`
  forwards keys (`app/src/main/java/is/xyz/mpv/MPVActivity.kt:796-809`) and
  handles D-pad seek/menu branches at `MPVActivity.kt:868-905`. There is no
  focus-based TV surface: it is a gesture/touch-first player that forwards keys.
- Errors are **not** dialog-free: `showToast` (`MPVActivity.kt:1044-1047`) and
  `AlertDialog.Builder` for playback/file errors (`MPVActivity.kt:977`,
  `MPVActivity.kt:1215`) plus `FilePickerActivity.kt:148`. This is a discard
  reason for the team's "error states without dialogs" requirement.

## (d) Licence of files that could be reused; GPL force

- `LICENSE:1-21` is the MIT text (copyright 2016 Ilya Zhuravlev, sfan5). The Kotlin
  files named above are MIT and could be reused **only** with the MIT notice.
- The app bundles libmpv/mpv (built from mpv and FFmpeg by `buildscripts/`):
  FFmpeg is pinned at `n9.1` (`buildscripts/include/depinfo.sh:45`) and mpv is
  fetched from `mpv-player/mpv` (`buildscripts/include/ci.sh:65-68`). libmpv/mpv is
  GPLv2+; therefore **the shipped combined APK is GPL-encumbered even though the
  app code is MIT**. Any reuse of the surface lifecycle must respect that.
- No GPL file is proposed for copy into our app; the useful part (surface lifecycle
  order, option names) is reimplementable from behavior.

## (e) What it does not contribute; why discarded

- No capability probe and no RAM/thermal budget policy; cache is a fixed 64/32 MiB
  constant (`MPVView.kt:102-105`), which cannot satisfy "2 GB never 6K" and
  "RSS < 350 MB" as derived policy.
- Touch-first UI with modal error dialogs, not a remote-first focus system.
- The player engine is libmpv, not Media3; adopting it would import the whole GPL
  runtime. The team's vertical slice is Media3-based, so only the *behavioral*
  surface lifecycle pattern is retained, not code.

## Evidence index

`BaseMPVView.kt:11,79-107`; `MPVView.kt:78-97,102-105,349`;
`KeyMapping.kt:21-24`; `MPVActivity.kt:796-809,868-905,977,1044-1047,1215`;
`LICENSE:1-21`; `buildscripts/include/depinfo.sh:45`;
`buildscripts/include/ci.sh:65-68`.
