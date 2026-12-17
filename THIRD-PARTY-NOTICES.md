# Third-party notices

This file must ship with any APK that contains the corresponding component. The full
license texts are in `LICENSES/` in this repository.

| Component | Use | License | Full text / notice |
|---|---|---|---|
| Fira Sans Condensed | UI typography | SIL Open Font License 1.1 | `LICENSES/FiraSans-OFL-1.1.txt`; font name reserved: “Fira Sans” |
| Material Design Icons | UI glyphs | Apache License 2.0 | `LICENSES/Apache-2.0.txt`; attribution to Material Design Icons / Google |
| AndroidX Media3 | playback | Apache License 2.0 | `LICENSES/Apache-2.0.txt`; AndroidX/Google notices |
| Anime4K shader assets | optional GLSL | MIT (see asset) | `LICENSES/Anime4K-LICENSE.txt` |
| FidelityFX CAS/RCAS | GLSL sharpening | MIT (see asset) | `LICENSES/CAS-LICENSE.txt`, `LICENSES/FSR-LICENSE.txt` |
| NVIDIA NIS | optional GLSL | MIT (see asset) | `LICENSES/NVIDIA-NIS-LICENSE.txt` |
| UHD Extreme own shaders | GLSL | MIT (see asset) | `LICENSES/UHD-Extreme-Shaders-LICENSE.txt` |

## Assets that are not third-party-licensed

- `docs/devices/evidence/original-wallpaper.jpg` is extracted from the original
  OTT Navigator APK cache. It is used only for private visual-parity builds. It is
  **not** redistributable under the project license; a public `base` build must use a
  generated/owned background. See `docs/REPLICA-SCOPE.md`.
- OTT Navigator name, trade dress and original UI captures remain the property of
  their owner; no affiliation or endorsement is claimed.

## Native engines

- FFmpeg, libmpv and their dependencies are **not packaged in the current base APK**.
  If a future `full` build packages them, the APK becomes a combined LGPL/GPL work and
  must ship the corresponding source, build scripts and notices. See
  `docs/REA_LICENSES.md`.

## Distribution checklist

1. Keep `LICENSES/` and this file in the APK assets or distribution bundle.
2. Replace the extracted wallpaper in any public `base` build.
3. If `full` packages GPL/LGPL native code, publish the corresponding source and
   notices before distribution.
