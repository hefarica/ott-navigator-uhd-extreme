# REA licence table and GPL obligations

All licences below were read from the cloned repository's own licence files at the
pinned commit — not from memory. Clones live outside the repo in
`%TEMP%\ottnavigator-rea\`; no external code was added to this project.

## Repos and licences (verified)

| repo | pinned commit | licence file(s) | licence found | what it covers | reuse consequence |
|---|---|---|---|---|---|
| mpv-android | `2353421a51399e751780e90ef594dd72f781ef26` | `LICENSE` | MIT (app) | `app/` Kotlin/Java | MIT notice required; shipped APK carries GPL libmpv |
| mpvNova | `e37a94d477616e8a7d6cc9e6ee54c753ae8401ba` | `LICENSE`, `COPYING.GPLv3`, `app/src/main/assets/licenses/THIRD_PARTY_LICENSES.txt` | app MIT; **combined APK GPL-3.0-or-later** | APK includes FFmpeg `--enable-gpl --enable-version3` + libmpv GPL-2.0-or-later | copying any code forces GPLv3+ |
| libmpv-android-video-build | `4e2908f8a55b3d98cf6a9dfdb9ebddfe35af9c11` | `LICENSE` | MIT for default/full; GPLv3+ for encoders-gpl | build scripts + JNI wrapper | MIT wrapper reusable with notice; built libmpv is GPLv2+ |
| OwnTV | `0288cca6775db98d57b3e055112e1f57a602009a` | `LICENSE` | GPLv3 | whole repo | copying forces GPLv3 |
| open-tv (Fred TV) | `1bfa78a181166025a6b977d783f895e819ff720f` | `LICENSE` | GPLv2 (no "or later" grant seen) | whole repo | copying forces GPLv2; GPLv2-only is not combinable with GPLv3 code |
| ultra-tv | `75667e20275950aaeaa6fd1369151aa854b2a6a8` | `LICENSE` | MIT | whole repo | attribution only |
| OpenIPTV (alt: Hunter-Clipper) | `e29cc8ce10459ed83dc55866156f9140ffbf9b24` | `LICENSE`, SPDX headers | GPLv3 | whole repo; Dart files carry `SPDX-License-Identifier: GPL-3.0-only` | copying forces GPLv3 |
| nextplayer | `593d9321d3972135a5e68b445572aa5d608e8933` | `LICENSE` | GPLv3 | whole repo | copying forces GPLv3 |
| just-player-pro | `a2338878da254d009fc15f54c7e62e71f6a62565` | `LICENSE` + `licenses/*` | GPLv3 (combined); MIT for libmpv-android wrapper and DoubleTapPlayerView; LGPL-2.1; ISC (libass); Apache-2.0/LLVM | app + native aggregation | copying forces GPLv3; MIT parts keep notices |

The requested `OpenIPTV` URL (`Waldidilydodo/OpenIPTV`) does not exist (git exit
128, "Repository not found"); the table uses the verified Hunter-Clipper
alternative recorded in `REA_OpenIPTV.md`.

## GPL obligations that follow (behavior only — nothing is copied)

1. **libmpv/mpv is GPLv2+.** Bundling it (as mpv-android and mpvNova do) makes the
   distributed APK a combined GPL work: complete corresponding source, build
   scripts, and licence notices must be provided, and no further restrictions may
   be added. The app's own MIT code does not remove that obligation.
2. **GPLv3 code** (OwnTV, OpenIPTV, nextplayer, just-player-pro, mpvNova's combined
   APK) forces GPLv3 (or later where stated) on any combined work that copies or
   links it, with source disclosure. Copying a snippet into our app would relicense
   the app.
3. **GPLv2-only code** (open-tv, if the licence is not "or later") is incompatible
   with GPLv3 code; it cannot be mixed into a GPLv3 work. Avoid both.
4. **MIT/Apache/ISC/LGPL** parts (mpv-android app code, ultra-tv, MPVLib wrapper,
   DoubleTapPlayerView, libass) require only their notices; LGPL parts additionally
   require relinkability if modified. MIT is one-way compatible with GPL, so an MIT
   file can be merged into a GPLv3 project, not the reverse.
5. **Team decision for this port:** reimplement behavior, do not copy. If the team
   ever ships libmpv (full flavor), the release must be treated as GPL and the
   corresponding-source obligation appears in the release checklist.

## Why this matters to the Android slice

The team LAW says "no GMS artifact" and "probe first"; it does not say GPL. This
analysis exists so that any future import of player code is a deliberate licensing
decision, not an accident. The surface, buffer, D-pad and error patterns recorded in
the nine `REA_*.md` files are described behaviorally, with file:line evidence, so
they can be reimplemented in our own Media3 code without copying.
