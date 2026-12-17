# HDR / LCEVC / AI-SR feasibility: what is real and what is smoke

Status: **static audit**, no player code touched, no device claim. Base commit for every
`file:line` citation: **`fix/playback` @ `dae4e59`** (the commit this document is added on top of;
line numbers refer to that tree). Device truth for HDR passthrough / shader timing remains
**INDETERMINADO** until the Mi TV Stick 4K (or another target) is attached; the Fire TV and the
generic device are equally blocked at audit time.

Law applied throughout: **probe first, never a model-name ceiling**; 2 GB never 6K; no ML x4 on
2 GB; no tunnel default; **no fake HDR**.

## 0. Claims audited (input: `iptv-hdr-lcevc-pipeline` skill + project docs)

The skill asks a playlist to force a "quality pipeline" through VLC `#EXTVLCOPT:*`,
`#EXT-X-APE-HDR-DV` (5000 nits, BT.2020/PQ), LCEVC "Phase 4", and AI SR
(`RealESRGAN_x4Plus`, `RIFE_V4`). The project documents audited alongside:
`docs/AUDIT.md` (inventory, shaders "no conectado al player") and `docs/COMPATIBILITY.md`
(probe-gated capability table). This audit asks, for every claim: does Media3 understand it,
does the Android hardware expose it, and does *this app* expose/activate it today?

Method: source reading at `dae4e59`; byte scans of the APK and of every cached `androidx.media3`
AAR; the Android 36 SDK surface; the PHP playlist emitter; plus a new JUnit audit test proving
the vendor tags are inert (see §5). No code was changed to "make a claim true".

## 1. Feasibility matrix

Legend — **SÍ**: understood/exposed/active (with the stated precondition); **NO**: not
implemented/ignored (cannot be sold as an improvement); **FALSO**: the claim cannot be true in
this product as-is (it would require faking metadata or a runtime that does not exist);
**INDETERMINADO**: depends on device/vendor evidence we do not have; no claim is made.

| Directive / capability | Does Media3 / ExoPlayer understand it? | Does the Android hardware understand it? | Does the app expose it today? | Verdict | Evidence (file:line) |
|---|---|---|---|---|---|
| `#EXTVLCOPT:*` (network-caching, video filters, hw decode, `hdr-peak-luminance`…) | **No.** VLC/Kodi-only directive; no token for it in any vendored Media3 artifact (AAR byte scan, §5). Our M3U parser explicitly ignores comment lines. | **No.** Not a hardware signaling path at all. | **No.** `M3uParser` ignores every `#` line except `#EXTINF`; attributes are only parsed from `#EXTINF`. | **NO — ignored** | `core/net/.../M3uParser.kt:7`, `:36`, `:39`; `core/net/.../Models.kt:265-271` |
| `#EXT-X-APE-HDR-DV:PEAK_NITS=5000,...` (proprietary override) | **No.** Not a standard HLS tag; no token in Media3 1.8.1 (or any cached version). Media3 HLS parsing only understands the standard `EXT-X-*` set it implements. | **No.** The player cannot inject mastering-display metadata into a decoder; the stream's own container metadata is what the decoder/display sees. | **No.** No code reads the tag; the M3U parser drops it, and HLS playlists are handed to Media3 as opaque URLs (`HlsMediaSource`), which ignores unknown tags. | **FALSO — smoke** | `PlaybackController.kt:397` (HLS URL → `HlsMediaSource`); `M3uParser.kt:36`; §5 scans |
| `#EXT-X-APE-LCEVC-PHASE:4` / `#EXT-X-VNOVA-LCEVC:...` | **No.** No LCEVC token/class in any cached Media3 artifact (scan §5). LCEVC is MPEG-5 Part 2, not the VVC/H.266 chain implemented by `:module:vvc`. | **INDETERMINADO.** If a vendor ships an LCEVC decoder it would have to be discovered through a vendor-specific MediaCodec MIME; Android 36 `MediaFormat` has **no LCEVC key** (§5) and this app's probe only asks for H.264/HEVC/AV1/DV MIMEs. | **No.** No LCEVC code, dependency or probe path. | **FALSO as a directive; INDETERMINADO as hardware** | `DeviceFacts.kt:11-16` (only 4 video MIMEs); `AndroidCapabilityProbe.kt` probe rows; §5 |
| LCEVC MPEG-5 enhancement-layer decode (the actual codec, not the tag) | **No.** Media3 1.8.1 has no LCEVC parser/decoder integration (§5). | **INDETERMINADO.** Would require a vendor decoder + a custom extractor/decoder integration; nothing standard is exposed. Not validated on any target. | **No.** No dependency, no path, no probe evidence. | **NO (app); INDETERMINADO (hardware)** | `app/build.gradle.kts:160-163` (Media3 modules only); `docs/AUDIT.md:132` |
| H.264 / HEVC / AV1 base decode | **SÍ** (Media3 extractors/decoders). | **SÍ** if `MediaCodecList` reports a usable row (the probe reads it). | **SÍ** — Media3 is the only playback engine (`HlsMediaSource` / `ProgressiveMediaSource`). | **SÍ** | `PlaybackController.kt:377,397,404`; `AndroidCapabilityProbe.kt` decode rows |
| HDR10 passthrough (real, probe-gated) | **SÍ** — Media3 passes container colour metadata to the decoder/display; the app never rewrites it. | **Only if proven by the probe**: a usable `MediaCodecList` row with an HDR10/HDR10+ profile level **and** `display.isWideColorGamut` (API 24+). | **Exposed, not forced**: profile fields + settings gate + settings row; no code sets colour metadata on the player. | **SÍ — passthrough, conditioned on the probe** | `CompatibilityPolicy.kt:83-86`; `AndroidCapabilityProbe.kt:121,290-309`; `SettingsGate.kt:118`; `SettingsCatalog.kt:261-267`; `UhdApp.kt:508-509` |
| HLG passthrough | **SÍ** (Media3 handles the container/colour info). | **INDETERMINADO by design**: Android has no public `CodecProfileLevel` constant for HLG, so the probe deliberately leaves `hlg=false` and the gate disables it with a reason instead of inventing support. | **Exposed as a gate only**; today it will report "no codec row proved HLG". | **INDETERMINADO — no claim** | `AndroidCapabilityProbe.kt:248,291-295`; `CompatibilityPolicy.kt:85,205`; `SettingsGate.kt:119` |
| Dolby Vision passthrough | **SÍ** for the DV MIME (the probe reads `video/dolby-vision` rows). | **Only if** a DV profile row exists **and** the display is wide colour; the Fire TV quirk forces DV off. | **Exposed as a gate only**, with the Fire TV correction; never forced. | **SÍ — passthrough, conditioned on the probe (Fire TV: NO)** | `AndroidCapabilityProbe.kt:296,311-317`; `CompatibilityPolicy.kt:86,131-133`; `QuirkPolicy.kt:122-128`; `SettingsGate.kt:120-123`; `SettingsCatalog.kt:279-285` |
| Tone mapping (HDR→SDR control) | **No app-level control.** Media3 may let the platform/display tone-map; the app has no tone-map API/effect wired. | **INDETERMINADO** — depends on platform/display pipeline and stream metadata. | **No.** No tone-map code in `:app` (§5 grep: 0 hits for colour/effect forcing). | **NO in-app; INDETERMINADO platform; FALSO if sold as a feature** | `PlaybackController.kt:377-406` (source + prepare/play only); §5 grep |
| AI SR `RealESRGAN_x4Plus` | **No.** No ML runtime anywhere in the app; the APK has zero native libs and no model payloads (§5). | **No.** No inference path exists to run it; a 2 GB box is explicitly forbidden the x4 ML chain. | **No.** The only occurrences in the APK are the **denylist identifiers/reasons** (`real-esrgan-x4`, `ml_model_real_esrgan_x4`); the gate refuses it. | **FALSO — smoke** | `QuirkPolicy.kt:87,111,116,141`; `SettingsGate.kt:104-106`; APK scan §5 |
| AI interpolation `RIFE_V4` | **No.** No token/class/runtime in Media3 or the app. | **No.** Nothing to execute it. | **No.** | **FALSO — smoke** | §5 scans (the only case-insensitive byte hits are unrelated substrings such as `resetByteBufferIfEmpty`) |
| Anime4K / FSR / NIS shader chain (MIT) | **Media3 has effect primitives**, and `:module:shaders` builds the chain + frame-budget controller (43/0 tests). | **INDETERMINADO** — GLES 2.0+ required; frame-time headroom unmeasured (no device). | **No, not wired.** No `setVideoEffects` / `Media3EffectSwitcher` / `GlesEffectFactory` reference exists in `:app`; `setShaderChain` is a documented no-op. Assets are packaged, so the chain is *static-only*. | **NO today (static-only; needs wiring + frame budget)** | `IngestionPlayerEngine.kt:27,66-67`; `docs/AUDIT.md:132,193-194`; §5 grep (0 hits) |
| "5000 nits" | **No.** Not a standard tag; no code path can set peak luminance. | **No.** Peak luminance is a display capability; the app cannot force the panel to 5000 nits. | **No.** No constant or code for nits (the only 5000s in the tree are unrelated: 6K min width px and cache ms). | **FALSO — smoke** | §5 grep; `Mechanics.kt` (resolution_6k_min_px/cache ms) |
| BT.2020 / PQ forced on SDR streams | **No.** Media3 plays the stream's declared colour metadata; the app never calls `setColorInfo`/`KEY_COLOR_*` (0 hits). | **No.** Colour primaries/transfer are stream metadata, not a player override; forcing them would be exactly the fake-HDR the project forbids. | **No.** Probe only *reads* `wideColorGamut`; nothing writes colour metadata. | **NO / FALSO** | `AndroidCapabilityProbe.kt:121,182`; `CompatibilityPolicy.kt:83-86`; §5 grep |
| ML x4 chain on 2 GB | **SÍ** Media3 has no such chain; irrelevant. | **No** — not a hardware path. | **No.** 2 GB quirk forbids the x4 chain and `real-esrgan-x4`; gates report disabled with reasons. | **FALSO / NO** | `QuirkPolicy.kt:111-119,141`; `SettingsGate.kt:101-106` |
| `#EXTVLCOPT:avcodec-hw=any` / `#KODIPROP:*` (force hw decode / Kodi props) | **No** (VLC/Kodi-only). | **No** (hardware decode is chosen by Media3/MediaCodec, not by a playlist tag). | **No** — ignored like every other comment line. | **NO — ignored** | `M3uParser.kt:7,36`; §5 |

## 2. "Compatible / ignored" is not "active"

A tag that a player **ignores** cannot improve picture quality. `#EXTVLCOPT` and the
`#EXT-X-APE-*` family are ignored end-to-end here:

- the M3U parser drops every `#` line that is not `#EXTINF` (`M3uParser.kt:36`) and the wire model
  has no HDR/LCEVC/AI field (`Models.kt:265-271`);
- HLS playlists are passed as URLs to Media3 (`PlaybackController.kt:397`), and Media3 has no
  token/class for those tags (scan §5), so it cannot map them to a feature;
- the app never writes colour metadata or enables an ML/effect path (0 grep hits, §5).

Therefore: **"the playlist does not crash" ≠ "the TV shows HDR"**. The audit test in §5 proves
the first part and the model's inertness; nothing proves or claims the second.

## 3. Explicit rejections

1. **Forcing HDR/DV metadata on SDR streams** — rejected. No code path exists, and adding one
   would violate "probe first / no fake HDR". A device would show an HDR badge on SDR content
   only by lying; the project will not do that.
2. **5000 nits on a 2 GB stick** — rejected. Not a tag, not a controllable display property, and
   the device class cannot sustain it. No code exists; none will be added.
3. **x4 ML chain / `real-esrgan-x4` on 2 GB** — rejected by policy, already enforced:
   `QuirkPolicy.ANY_2GB` forbids the model and the x4 chain (`QuirkPolicy.kt:111-119,141`), and
   the settings gate reports both disabled with reasons (`SettingsGate.kt:101-106`).
4. **Any tag the player ignores sold as an improvement** — rejected. `#EXTVLCOPT`,
   `#EXT-X-APE-HDR-DV`, `#EXT-X-APE-LCEVC-*`, `#EXT-X-APE-AI-PIPELINE`, `#KODIPROP` are inert
   here; claiming otherwise is smoke.
5. **LCEVC "Phase 4" as a shipped feature** — rejected as a claim. There is no LCEVC decoder
   path in the APK or Media3; if a vendor device later proves an LCEVC decoder, it would be a new
   probe + integration task, not a playlist tag.

## 4. What IS possible (and in what order)

### 4.1 HDR10 / Dolby Vision passthrough, only when the probe proves it

Already wired as **exposure**, not forcing:

1. probe reads `MediaCodecList` profile levels + `display.isWideColorGamut`
   (`AndroidCapabilityProbe.kt:121,290-317`);
2. `CompatibilityPolicy` sets `hdr10/hlg/dolbyVision` only from `wideColour && codec-row proof`,
   and quirks can only lower them (`CompatibilityPolicy.kt:83-86,131-133`);
3. `SettingsGate` shows the option disabled with a reason when unproven
   (`SettingsGate.kt:118-123`); `SettingsCatalog` renders the rows
   (`SettingsCatalog.kt:261-285`); `UhdApp` shows the resolved triple
   (`UhdApp.kt:508-509`).

What is missing is **device proof of passthrough itself** (decoder accepts the stream, display
switches mode). Measurement plan on the Xiaomi (MiTV-AFMU1, API 30), once ADB is reachable:
run `scripts/device/probe.ps1`, then play an HDR10 and a DV sample, and record
(a) the probe's `wideColorGamut` + codec rows, (b) `logcat` for the selected decoder MIME and
colour transfer, (c) whether the TV/AVR switches its HDR badge. Until then the state is
**INDETERMINADO** — never PASS.

### 4.2 CAS / RCAS / Anime4K / FSR / NIS shaders (MIT) — only after wiring

The chain exists and is tested (`:module:shaders`, 43/0) but is **not connected** to the player:
`setShaderChain` is a no-op (`IngestionPlayerEngine.kt:66-67`) and `:app` never calls
`setVideoEffects`. Minimal order to make it real:

1. wire `Media3EffectSwitcher` (or an equivalent sink) into `PlaybackController` so a selected
   chain calls `ExoPlayer.setVideoEffects` with the factory's ordered list, under the existing
   GLES/API guard;
2. gate the setting by the profile: 2 GB → CAS+RCAS only (no x4 chain, no ML), per
   `QuirkPolicy.ANY_2GB`; never enable it when the probe refused the capability;
3. run the `FrameBudgetController` around real frame times (window 120, p95 = 0.95, budget = 0.9 ×
   nominal interval; `Mechanics.Shader`) and auto-revert the last pass on a breach;
4. measure on the Xiaomi: p95 frame time and dropped frames with/without each pass; only then
   claim a visual improvement. This is **BLOCKED** until a device and the wiring exist.

### 4.3 What cannot be improved here

LCEVC (no decoder path), AI SR/RIFE (no runtime, forbidden on 2 GB), 5000 nits and forced
BT.2020/PQ (would be fake HDR) are out. They are not "pending features"; they are rejected.

## 5. Static evidence (added/executed in this audit)

### 5.1 New parser test (committed with this document)

`core/net/src/test/kotlin/com/hfrc/ottnavigator/uhdextreme/net/HdrTagAuditTest.kt` (3 tests)
parses an M3U containing all vendor directives (`#EXT-X-APE-HDR-DV`, `#EXT-X-APE-LCEVC-PHASE`,
`#EXT-X-VNOVA-LCEVC`, `#EXT-X-APE-AI-PIPELINE`, `#EXTVLCOPT:*`, `#KODIPROP:*`) and asserts:

- the playlist parses without crashing; the entry keeps its real name/URL/`#EXTINF` attributes;
- the wire model has no HDR/LCEVC/AI/nits/tone/ESRGAN/RIFE field (Java reflection over
  `M3uEntry`), and `toString()` leaks none of the tag values;
- a playlist with only tags parses to zero entries; tags between `#EXTINF` and its URL do not
  detach the URL.

Command: `pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":core:net:cleanTest :core:net:test"`
→ **BUILD SUCCESSFUL**, `:core:net` 50 tests / 0 failures (XML `2026-12-11 00:57:55`), including
the 3 audit tests.

### 5.2 Media3 artifacts do not understand the vendor tags

Byte scan (case-insensitive) of `classes.jar` inside **every cached `androidx.media3` AAR**
(1.4.1 … 1.8.1, the version the app builds with — `app/build.gradle.kts:160-163`) for
`lcevc|real[-_]?esrgan|ape-hdr|ape-lcevc|extvlcopt|rife|peak_nits|smpte2084`:
**NONE**. Media3 cannot map any of these directives to behaviour.

### 5.3 Android 36 SDK surface

`javap -classpath $ANDROID_HOME/platforms/android-36/android.jar android.media.MediaFormat`
→ no `LCEVC` key (the SDK exposes `COLOR_*` keys/constants for format description, but no
player-side LCEVC or "force HDR" switch).

### 5.4 APK scan (base debug, 15,788,171 B, built 2026-12-11 00:53)

`app/build/outputs/apk/base/debug/app-base-arm64-v8a-debug.apk`, scanning every `.dex`
(SHA-256 `2672fcd9aa5904a3e7a9827808a432949fd4eab54b66db61d59fd6fdef716104`):

- `lcevc` → **0 hits**; `extvlcopt` / `ape-hdr` / `ape-lcevc` / `ape-ai` → **0 hits**;
- `real-esrgan` / `REAL_ESRGAN` → only the **denylist** strings
  (`ML_MODEL_REAL_ESRGAN_X4`, `ml_model_real_esrgan_x4`, `real-esrgan-x4 is forbidden on this
  device`) — i.e. the identifier of a **refused** model, not a model or runtime;
- `rife` → no real hit; case-insensitive byte matching only finds unrelated substrings such as
  `resetByteBufferIfEmpty` (false positive);
- payload check: **no** `.onnx/.tflite/.param/.bin` model files (the only `.bin` is
  `DebugProbesKt.bin`, 1,738 B, Kotlin coroutines debug probes); **zero** native libs under
  `lib/` in the base APK; no ML runtime dependency in any `build.gradle.kts`.
- the packaged shader assets (`assets/shaders/anime4k|fsr|cas|nis|mpv`, 32 entries) are present,
  but no `:app` code references the effect factory (§5.5) — assets alone are not a pipeline.

### 5.5 No forcing path in `:app`

Grep over `app/src/main` for `setColorInfo|KEY_COLOR_|COLOR_TRANSFER|COLOR_STANDARD|setVideoEffects|Media3EffectSwitcher|GlesEffectFactory`:
**0 hits**. `PlaybackController` only builds the source and calls
`setMediaSource/prepare/play` (`PlaybackController.kt:377-406`); HDR/DV gating lives purely in
the probe/profile/settings layer.

### 5.6 Server does not emit HDR/tag metadata

`server/src/PlaylistBuilder.php:33,150,158` emits only `#EXTM3U` and standard `#EXTINF` lines
(`tvg-id/tvg-name/tvg-logo/group-title`); `Router.php:20,52,61` returns `#EXTM3U` for empty
playlists. Targeted grep of `server/src`, `server/public`, `server/tests` for
`EXTVLC|APE-HDR|APE-LCEVC|APE-AI|LCEVC|RealESRGAN|RIFE|PEAK_NITS|smpte2084|bt2020nc|hdr-peak|tone-mapping`:
**0 hits** (the only earlier matches were `JSON_UNESCAPED_*` flags, an unrelated word).

### 5.7 Repository evidence of the shader gap

`docs/AUDIT.md:132` ("assets GLSL + política; no conectado al player"),
`docs/AUDIT.md:193-194` ("Shaders no conectados al player … `IngestionPlayerEngine.kt:67`"),
matching the code at `IngestionPlayerEngine.kt:27,66-67`.

## 6. What is missing for a real improvement

| Improvement | What is missing | Blocked by |
|---|---|---|
| HDR10/DV passthrough proven on the Xiaomi | on-device probe + HDR/DV sample playback evidence (decoder + display mode) | no reachable ADB target at audit time → INDETERMINADO |
| HLG support | a public Android signal the probe can trust (none exists) → keep disabled with the reason | platform limitation |
| Shader chain (CAS/RCAS/Anime4K/FSR/NIS) active | player wiring + profile gating + frame-budget measurement | code wiring (not started) + device timing |
| LCEVC | a vendor LCEVC decoder + Media3 integration + probe MIME; `#EXT-X-APE-LCEVC-*` alone does nothing | unavailable/uncertain hardware path |
| AI SR / RIFE | a non-existent runtime and models; forbidden on 2 GB | rejected by policy |
| 5000 nits / forced BT.2020/PQ | would be fake HDR | rejected by project law |

## Appendix: how to reproduce this audit

```powershell
# 1) parser inertness test (also proves no crash / no activation)
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":core:net:cleanTest :core:net:test"

# 2) Media3 tag scan (expect NONE for lcevc|real-esrgan|ape-hdr|extvlcopt|rife|peak_nits|smpte2084)
python - <<'PY'  # scan %USERPROFILE%\.gradle\caches\modules-2\files-2.1\androidx.media3\**\*.aar classes.jar
...
PY

# 3) APK scan (expect: lcevc/extvlcopt/ape-* absent; real-esrgan only in denylist strings; no models/libs)
python - <<'PY'  # scan app/port/app/build/outputs/apk/base/debug/app-base-arm64-v8a-debug.apk .dex files
...
PY

# 4) SDK surface: no LCEVC key
javap -classpath "$env:ANDROID_HOME\platforms\android-36\android.jar" android.media.MediaFormat | Select-String LCEVC

# 5) server emitter: only #EXTM3U/#EXTINF
Select-String -Path app/port/server/src/PlaylistBuilder.php,app/port/server/src/Router.php -Pattern '#EXT'
```

Audit base: `fix/playback` @ `dae4e59`; this document and the new test are committed together as
`docs: hdr lcevc feasibility and rejection matrix`. No player, player-module or server code was
modified for this audit.
