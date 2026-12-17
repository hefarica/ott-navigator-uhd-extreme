# REA: libmpv-android-video-build (native build recipe only)

- Requested URL: https://github.com/My-Responsitories/libmpv-android-video-build
- Verified URL: same (resolved, public)
- Commit SHA: `4e2908f8a55b3d98cf6a9dfdb9ebddfe35af9c11`
- Cloned: 2026-12-10 into `%TEMP%\ottnavigator-rea\libmpv-android-video-build`
  (not vendored)
- What it is: a build-script repository that cross-compiles libmpv + FFmpeg for
  Android; it is **not** a player application.

Top-level layout: `buildscripts/` (shell build recipes, patches, flavours),
`libmpv/src/main/java/dev/jdtech/mpv/MPVLib.kt` (JNI wrapper only),
`gradle/`, `build.gradle.kts`, `LICENSE`. No `AndroidManifest.xml`, no Activity,
no UI resources.

## (a) Surface/decoder initialisation and A/V-sync avoidance

- There is no surface or decoder initialisation code to study. The only Android
  API surface is the JNI wrapper: `libmpv/src/main/java/dev/jdtech/mpv/MPVLib.kt:10-15`
  loads `libmpv`/`player`, and `MPVLib.kt:17-21` declares `create/init/destroy/
  attachSurface/detachSurface`. The actual attach/detach semantics live in C code
  that is downloaded at build time, not in this repository.
- A/V-sync avoidance cannot be cited because the player loop is in mpv/libmpv, not
  here. The build enables MediaCodec hardware decode:
  `buildscripts/flavors/default.sh:55-57` (`--enable-jni`, `--enable-bsfs`,
  `--enable-mediacodec`), but no sync policy is expressed.
- Build facts worth keeping: FFmpeg 9.0.2, mpv 0.41.0, libass 0.17.5,
  libplacebo 7.360.1, NDK 29, CMake 4.1.2 (`buildscripts/include/depinfo.sh:5-20`);
  static libs (`default.sh:34-39`), and the FFmpeg build is
  `--disable-gpl --disable-nonfree --enable-version3` (`default.sh:31-33`).

## (b) RAM ceiling and buffer calculation

- None. A build recipe does not contain a buffer budget or RSS measurement. The
  only memory-adjacent knobs would be the libmpv defaults, which this repository
  does not set.

## (c) D-pad focus and dialog-free error states

- None: no UI, no key handling, no error presentation. The JNI wrapper exposes
  events/properties only (`MPVLib.kt:23-36`).

## (d) Licence of files that could be reused; GPL force

- `LICENSE:1-27` states: for the "default" and "full" flavours the MIT licence
  applies (Ilya Zhuravlev, sfan5); for the "encoders-gpl" flavour a GPLv3-or-later
  licence applies (Callum Moffat). The JNI wrapper file (`MPVLib.kt`) is therefore
  MIT in the default/full flavours and reusable with attribution.
- The produced libmpv binary is GPLv2+ (mpv) regardless of the wrapper licence;
  linking it into the app makes the distributed combined work GPL-encumbered.
  The `encoders-gpl` flavour is GPLv3+ by the repository's own terms.

## (e) What it does not contribute; why discarded

- No surface lifecycle, no decoder state machine, no buffer policy, no D-pad, no
  error UX — everything this task needs to compare is absent.
- It contributes only two things: (1) a reproducible native build recipe for
  libmpv (MIT wrapper, GPL runtime), and (2) the `--disable-gpl/--enable-version3`
  flag discipline that decides the licence of the produced native libraries.
- Discarded as a reference for surface/decoder/RAM/D-pad; retained only for the
  native build/licence map (useful to t14/t19/t21 if libmpv is ever built).

## Evidence index

`MPVLib.kt:10-36`; `buildscripts/include/depinfo.sh:5-20`;
`buildscripts/flavors/default.sh:26-57`; `LICENSE:1-27`.
