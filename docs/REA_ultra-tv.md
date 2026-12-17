# REA: ultra-tv (MIT, multi-platform IPTV; Android is a WebView shell)

- Requested URL: https://github.com/vantaflow/ultra-tv
- Verified URL: same (resolved, public)
- Commit SHA: `75667e20275950aaeaa6fd1369151aa854b2a6a8`
- Cloned: 2026-12-10 into `%TEMP%\ottnavigator-rea\ultra-tv` (not vendored)
- What it is: an MIT IPTV client with several platform shells
  (`android-app/` Capacitor/Flutter-WebView, `tizen/`, `webos/`, `web/`,
  `electron/`, `android-native/`), sharing a web UI.

Top-level layout: `android-app/` (Capacitor Android project under
`android-app/android/`), `android-native/`, `web/`, `tizen/`, `webos/`,
`electron/`, `site/`, `cloudflare-config/`, `docs/`, `LICENSE` (MIT).

## (a) Surface/decoder initialisation and A/V-sync avoidance

- The Android shell owns no decoder: `android-app/android/app/src/main/java/com/ultratv/tv/MainActivity.java`
  is a WebView/Capacitor host, and playback of codecs the WebView cannot decode
  is handed to an external player. `ExternalPlayerPlugin.java:14-26` documents
  three modes: VLC intent (`org.videolan.vlc`), ExoPlayer-based viewers
  ("Just Player, Next Player, MX Player"), or the system chooser; the VLC intent
  assembly is at `ExternalPlayerPlugin.java:28-45`.
- Consequence: there is no `SurfaceView`, `MediaCodec`, or libmpv code in the
  Android shell. A/V sync is delegated entirely to whichever external player the
  user has installed; the app cannot make claims about it.

## (b) RAM ceiling and buffer calculation

- None in the Android layer: no `DefaultLoadControl`, no `setBufferDurationsMs`,
  no memory query in the shell (only a manifest comment about detecting
  VLC/ExoPlayer packages: `android-app/android/app/src/main/AndroidManifest.xml:14`).
  Buffer behavior belongs to the external player, outside this repo.

## (c) D-pad focus and dialog-free error states

- D-pad is remapped into web actions: `MainActivity.java:126-138` maps
  DPAD_UP/DOWN/LEFT/RIGHT and CENTER/ENTER to strings ("up", "down", "left",
  "right", "enter"), BACK/MENU similarly; `:140-150` dispatches a JS call and a
  synthetic KeyboardEvent to the web UI. Raw key codes are also forwarded
  (`MainActivity.java:118-124`).
- Focus and error UI live in the web layer (TypeScript); nothing in the Android
  shell provides Compose/Leanback focus or dialog-free error surfaces. The pattern
  (bridge D-pad into the UI's own focus model) is reusable, but the code is not.

## (d) Licence of files that could be reused; GPL force

- `LICENSE:1-19` is the MIT licence ("Copyright (c) 2026 Ultra TV contributors").
  The Android shell files are MIT and could be reused with attribution.
- No GPL obligations from this repository itself. However, the external players it
  launches may be GPL (VLC, mpv-based), which is a distribution question for
  those apps, not for our binary.

## (e) What it does not contribute; why discarded

- No in-app surface/decoder ownership, therefore no Media3 surface lifecycle or
  A/V-sync evidence for our vertical slice.
- No RAM/buffer policy.
- Playback is external-app hand-off; our acceptance criteria require playback
  evidence from **our** process (RSS, crash buffer, zapping), which this design
  cannot produce.
- Discarded as a player reference; retained only as an example of the
  external-player intent contract and D-pad-to-UI bridging (behavioral).

## Evidence index

`android-app/android/app/src/main/java/com/ultratv/tv/MainActivity.java:118-150`;
`.../ExternalPlayerPlugin.java:14-45`;
`android-app/android/app/src/main/AndroidManifest.xml:14`;
`LICENSE:1-19`; measured absence: no ExoPlayer/Media3/SurfaceView in the shell.
