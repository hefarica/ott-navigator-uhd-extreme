# REA: open-tv (candidate "opentv" — verified mismatch, desktop app)

- Requested URL: https://github.com/Fredolx/open-tv
- Verified URL: same (resolved, public) — but it is **not an Android app**
- Commit SHA: `1bfa78a181166025a6b977d783f895e819ff720f`
- Cloned: 2026-12-10 into `%TEMP%\ottnavigator-rea\open-tv` (not vendored)
- What it actually is: "Fred TV (Formerly Open TV)", a Tauri v2 desktop
  application (Angular/TypeScript frontend + Rust backend) that plays IPTV by
  spawning an **external mpv binary**. README badges list Windows/macOS/Linux
  (Microsoft Store, Flathub, AUR, App Store).

**Verification result:** the candidate resolves but does not match the intended
"opentv" Android reference. Measured facts: zero `.kt`/`.java`/`AndroidManifest.xml`
files in the clone; top-level tree is `src/` (Angular), `src-tauri/` (Rust),
`flatpak/`, `screenshots/`, `src-tauri/src/mpv.rs` contains
`const MPV_BIN_NAME: &str = "mpv"` (`src-tauri/src/mpv.rs:36`). A GitHub search
during verification also shows an Android-TV Kotlin project
`opentvproject/opentv` (222 stars); it is a *different* repository and was not
substituted because the requested candidate did resolve. The mismatch is recorded
here rather than silently changing targets.

Top-level layout: `src/` Angular app, `src-tauri/` Rust commands, `flatpak/`,
`Dockerfile`, `package.json`, `LICENSE`.

## (a) Surface/decoder initialisation and A/V-sync avoidance

- None in-process. Playback is delegated to the system `mpv` executable
  (`src-tauri/src/mpv.rs:36`, `src-tauri/src/lib.rs:222`), so there is no Android
  `Surface`, `MediaCodec`, or decoder ownership in this repository.
- A/V sync is whatever the external mpv does; the app exposes raw mpv parameters
  as a free-text field (`src/app/models/settings.ts:4` `mpv_params`;
  `src/app/settings/settings.component.ts:153-155` trims/stores it), i.e. user
  enters `--flag=value` strings manually.

## (b) RAM ceiling and buffer calculation

- No memory budget or buffer policy exists: the app does not own a player buffer.
  Its only tuning surface is the free-text `mpv_params` string above, so cache
  sizing is delegated to the user and to mpv defaults. Nothing can be cited as a
  RAM ceiling.

## (c) D-pad focus and dialog-free error states

- Desktop keyboard handling only: arrow keys are registered as Angular keyboard
  shortcuts (`src/app/home/home.component.ts:404-427` for ArrowLeft/Right/Up/Down)
  and a raw `document:keydown` listener handles Escape
  (`home.component.ts:602-603`). There is no Android focus system.
- Error handling is not an Android UI concern here; nothing reusable for TV focus.

## (d) Licence of files that could be reused; GPL force

- `LICENSE:1-10` is GNU GPL **version 2** (18,431 bytes; no "or later" grant
  visible in the licence header). Copying any code forces GPLv2 terms, and
  GPLv2-only code is not combinable with GPLv3 code. Some earlier project files
  may be MIT/Apache, but the repository licence governs the whole work.
- No file from this repo is proposed for reuse.

## (e) What it does not contribute; why discarded

- It is a desktop Tauri application; it has no Android surface/decoder/D-pad
  behavior to study. It cannot inform Media3 surface ownership or TV focus.
- Its only transferable ideas are negative examples: exposing raw `mpv_params` as
  user text is a support burden and cannot be a probe-driven capability policy.
- Discarded for surface/decoder/RAM/D-pad. The mismatch is recorded so the team
  does not treat "open-tv" as an Android reference.

## Evidence index

`src-tauri/src/mpv.rs:36`; `src-tauri/src/lib.rs:222`;
`src/app/models/settings.ts:4`;
`src/app/settings/settings.component.ts:153-155`;
`src/app/home/home.component.ts:404-427,602-603`;
`LICENSE:1-10`; measured absence: 0 `.kt`/`.java`/`AndroidManifest.xml` files.

