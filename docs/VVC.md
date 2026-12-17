# VVC on Android: what actually exists upstream, and what this project builds

Status: **host-side build evidence only.** No device has decoded anything described here.
Device evidence for this project is BLOCKED (Mi TV Stick 4K: ADB 5555 closed; Fire TV Stick 4K:
not on the LAN). Written 2026-12-10 on this host.

---

## 1. The brief asked for `--enable-libvvdec`. That option does not exist.

The t19 brief was "cross-compile FFmpeg n7.1.x with `--enable-libvvdec`". That is not possible,
and it is not a build failure — the option has never existed in any FFmpeg release.

Three independent fetches of FFmpeg's own `configure`, counted with
`([regex]::Matches($text,'vvdec')).Count` / `'libvvenc'`:

| Source | `configure` size | `libvvenc` occurrences | **`vvdec` occurrences** |
|---|---|---|---|
| `https://raw.githubusercontent.com/FFmpeg/FFmpeg/n7.1.6/configure` | 288,485 B | 7 | **0** |
| `https://raw.githubusercontent.com/FFmpeg/FFmpeg/n9.1/configure` | 307,824 B | 7 | **0** |
| `https://raw.githubusercontent.com/FFmpeg/FFmpeg/master/configure` | 312,201 B | 7 | **0** |
| local `ffmpeg-7.1.6.tar.xz` `configure` (SHA-256 `D1406DEA…` verified) | 288,485 B | 7 | **0** |

So n7.1.x, n8.x, n9.x **and** master are all in the same state. FFmpeg only ever grew
`--enable-libvvenc` — the **encoder** wrapper, needing vvenc ≥ 1.6.1 — never a decoder wrapper.
The vvdec project ships `pkgconfig/libvvdec.pc.in` (exactly the naming the flag implies), so the
integration was planned, but no FFmpeg tree contains it; searching vvdec's own tree for
"ffmpeg" returns nothing.

FFmpeg's own rejection of the option, captured verbatim by
`tools/native/build_ffmpeg.ps1` into `native/evidence/ffmpeg-7.1.6-libvvdec-unsupported.txt`:

```
Unknown option "--enable-libvvdec".
See .../sources/ffmpeg-7.1.6/configure --help for available options.
```

**Decision (captain, 2026-12-10):** record the clause as upstream-impossible, do **not**
hand-write a 400-700 line decoder wrapper, and build the VVC decode path FFmpeg actually has.

## 2. What FFmpeg 7.1.6 does have for VVC

Grep of `configure` and `libavcodec/` in the hash-verified tarball:

| Piece | Where | This build |
|---|---|---|
| native VVC decoder (`vvc`) | `libavcodec/vvc/`, selects `cabac cbs_h266 golomb videodsp` | **enabled** (`--enable-decoder=vvc`) |
| VVC parser | `libavcodec/vvc_parser.c` | **enabled** (`--enable-parser=vvc`) |
| `vvc_mp4toannexb` BSF | `libavcodec/bsf/…` | **enabled** |
| `vvc_metadata` BSF | `libavcodec/bsf/h266_metadata.c` | **enabled** |
| VVC in MP4 (muxer) | `libavformat/vvc.c` + `movenc.c` (`vvcC`, `vvc1`/`vvi1`) | available (used for the fixture) |
| `vvc_qsv_decoder` | hardware, Intel QSV | disabled (irrelevant on these sticks) |
| `libvvenc` encoder | encoder, needs vvenc | **not** enabled (out of scope) |

So VVC **is** decodable in this FFmpeg — with FFmpeg's own decoder, not through vvdec. That is
what a player would use, and it is what t27 targets (`SOFTWARE = mpv + FFmpeg native VVC`).

## 3. What this project builds

### vvdec 3.3.0 — shared library, build evidence only

Produced by `app/port/tools/native/build_vvdec.ps1`.

| | |
|---|---|
| version | **3.3.0** (`v3.3.0`, commit `fa9cc9ddea5fa714641cc24b5904b69512f7e218`) |
| source | `https://github.com/fraunhoferhhi/vvdec/archive/refs/tags/v3.3.0.tar.gz` |
| SHA-256 | `8B09DBD3E3EA76972A6A2FB59E96B81A9C953F414E69F8A1B5A23EECA5BC2600` (1,585,435 B) |
| upstream checksum | none published for GitHub tag archives → the SHA-256 is pinned from the verified fetch, and the tag's commit id is recorded as the second anchor |
| build | NDK r27d clang 18.0.4, CMake 3.31.6 + Ninja 1.13.2, MSYS2, `BUILD_SHARED_LIBS=ON`, `VVDEC_LIBRARY_ONLY=ON`, `ANDROID_STL=c++_shared`, API 21 |
| installed | `build/<abi>/lib/libvvdec.so` (+ `include/vvdec/`, `lib/pkgconfig/libvvdec.pc`, `licenses/vvdec/`) |

**It is not linked into FFmpeg or mpv, and it is not packaged into the APK.** It exists because
the deliverable asked for the vvdec half of a decode chain to be built from source and proven;
shipping an unreferenced 2 MB `.so` into the APK would be dead weight. Artifacts:
`native/evidence/vvdec-3.3.0-symbols.txt`.

### FFmpeg 7.1.6 — shared libraries per ABI

Produced by `app/port/tools/native/build_ffmpeg.ps1`.

| | |
|---|---|
| version | **7.1.6** (latest `n7.1.x`, released 2026-12-01) |
| source | `https://ffmpeg.org/releases/ffmpeg-7.1.6.tar.xz` |
| SHA-256 | `D1406DEA139DBA8B99409D78222272FE25FE30CC5DAD7E11C70874F45E4ED17F` (11,104,116 B) |
| signature | `.asc` **verified** by GnuPG: "Firma correcta", key `FFmpeg release signing key <ffmpeg-devel@ffmpeg.org>`, fingerprint `FCF986EA15E6E293A5644F10B4322F04D67658D8` |
| **limitation** | the key was fetched from `hkps://keyserver.ubuntu.com`; gpg reports *"the key's User ID is not certified with a trusted signature"*, i.e. no web-of-trust path was verified here. The cryptographic signature check is real; the trust chain is not. |
| build | NDK r27d clang 18.0.4, `--target-os=android --enable-cross-compile`, `--sysroot=<NDK>/…/sysroot`, MSYS2 + `make -j8`, host `cc` = MSYS2 gcc 16.2.0 (needed only for configure's host-compiler probes) |
| enabled | `--enable-shared --disable-static --enable-pic --disable-programs --disable-doc --disable-debug --disable-avdevice --disable-postproc --disable-autodetect --disable-vulkan --disable-sdl2 --disable-xlib` + `--enable-decoder=vvc --enable-parser=vvc --enable-bsf=vvc_mp4toannexb --enable-bsf=vvc_metadata` |
| extra flags | `--extra-cflags="--target=<triple><api> -fPIC -D__ANDROID_API__=<api> -O2"`, `--extra-ldflags="--target=… -Wl,-z,max-page-size=16384"` (16 KiB page alignment for API 35+) |

`--disable-autodetect` is deliberate: without it configure would pick up MSYS2 host libraries and
link the wrong architecture.

Below: per-ABI artifacts and the machine-checkable VVC proof (figures regenerated by the last
successful run of each ABI — see `native/build/<abi>/FFMPEG_BUILD.json` for the authoritative copy).

| ABI | libavcodec.so | sha256 | bytes | VVC proof |
|---|---|---|---|---|
| arm64-v8a | `build/arm64-v8a/lib/libavcodec.so` | `1DEF0E3FE052E8588D183E2F75CB6A0E9730001DF690240F8EDEA830EA53496F` | 12,510,072 | 4/4 configure flags embedded, `H.266 / VVC` descriptor present |
| x86_64 | `build/x86_64/lib/libavcodec.so` | `2FB2ED772A12DD40E396E31766DC62EB1B70B0458FF2FF936A0D59785B69E3BA` | 15,998,136 | 4/4 configure flags embedded, `H.266 / VVC` descriptor present |

All six required shared libraries are present and carry the right ELF machine per ABI
(`AArch64` / `Advanced Micro Devices X86-64`):

| ABI | libavcodec | libavfilter | libavformat | libavutil | libswresample | libswscale |
|---|---|---|---|---|---|---|
| arm64-v8a | 12,510,072 | 3,920,728 | 2,547,432 | 723,056 | 97,896 | 762,400 |
| x86_64 | 15,998,136 | 4,905,992 | 2,627,320 | 908,272 | 137,296 | 1,042,648 |

(byte sizes; per-file SHA-256 and the full flag list: `native/build/<abi>/FFMPEG_BUILD.json`)

The task brief said "libswfilter"; that library has never existed in FFmpeg - the filter
library is **libavfilter**, which is what is built and verified here.

### Why the proof is "configure flags inside the .so", not `llvm-nm | grep vvc`

The brief asked for `llvm-nm -D` on libavcodec to show the vvdec/VVC linkage. On a **shared**
FFmpeg that check is empty for a structural reason, and this was verified, not assumed:

- `llvm-nm -D --defined-only libavcodec.so | grep vvc` → **0** (only `av*` public API is exported;
  FFmpeg hides internals with its version script),
- `llvm-nm libavcodec.so | grep ff_vvc` → **0** too, because `make install` strips the library.

The decisive, self-contained proof is that FFmpeg bakes its own `./configure` line into the
binary (`avcodec_configuration()` returns `FFMPEG_CONFIGURATION`). On the built artifact:

```
--enable-decoder=vvc            1 hit inside libavcodec.so
--enable-parser=vvc             1 hit
--enable-bsf=vvc_mp4toannexb    1 hit
--enable-bsf=vvc_metadata       1 hit
'H.266 / VVC'                   1 hit (the decoder's codec descriptor long name)
```

Plus, from the configure summary (`native/evidence/ffmpeg-7.1.6-<abi>-configure-summary.txt`):

```
Enabled decoders:      … vvc
Enabled parsers:       … vvc
Enabled bsfs:          … vvc_metadata
                       … vvc_mp4toannexb
External libraries:    (empty - nothing external is linked, so certainly not a libvvdec)
```

And `llvm-readelf -d libavcodec.so` lists **no** `libvvdec.so` in `NEEDED` — the decoder is
FFmpeg's own. That negative result is asserted by the script: if a `libvvdec` dependency ever
appeared, the build would fail.

## 4. The fixture

`app/port/native/fixtures/` holds one JVET conformance VVC bitstream and two hand-checked
fragmented-MP4 wrappers of it (`vvc1` and `vvi1` sample entries), each hash-pinned, with an
independent ISO-BMFF verifier. Details and the exact hashes: `native/fixtures/README.md` and
`native/fixtures/FIXTURE_MANIFEST.json`.

## 5. Disk

| | |
|---|---|
| free before t19 (after t14) | **5.95 GB** |
| after `pacman -Syu` + make/pkgconf/nasm/yasm/diffutils/perl/gnupg + gcc (host cc) | 4.67 GB |
| FFmpeg sources (11.1 MB archive + ~230 MB extracted) | 4.55 GB |
| peak during the FFmpeg x86_64 compile (work tree + install) | 4.55 GB |
| free at the end of t19 (both ABIs built, object trees cleaned, acceptance runs done) | **4.56 GB** |

Nothing outside `app/port/native` and `app/port/tools/native` is used for sources or build output.
Sources and build trees are git-ignored; the pins live in the scripts and in `native/README.md`.

## 6. What is NOT claimed

- No decode was executed anywhere. Host FFmpeg 8.0.1 demuxes the fixtures, but running the
  Android libraries requires a device, and there is none.
- No runtime behaviour, performance, or thermal result is claimed for VVC playback.
- The `vvcC` field layout used by the fixture verifier is cross-checked against FFmpeg's own
  writer, not against a certified ISO/IEC 14496-15 test suite.
- PSSH/DRM, VVC hardware decode (no such block on S905Y4 or the Fire TV SoC), and VVC in HLS are
  out of scope here.

---

# Append 2026-12-10 (t27): `:module:vvc` - detection, SOFTWARE verdict, fixture validation

This section is the implementation record for `:module:vvc`. It adds the runtime side to the
build-verification story in sections 1-6 above.

## 1. Detection matrix (facts only, never a model name)

| Probe input | Where it comes from | Verdict |
|---|---|---|
| mime `video/vvc` | `MediaCodecList(ALL_CODECS)` -> `MediaCodecInfo.supportedTypes` | a decoder is "declared" |
| hardware vs software | `MediaCodecInfo.isHardwareAccelerated` | chooses the rung |
| declared bounds | `MediaCodecInfo.getCapabilitiesForType(...).videoCapabilities` (wrapped in try/catch) | becomes `maxWidth/maxHeight/maxFps`; **null when the codec does not declare them** |
| device model | **never read** | no model ceiling exists in this code path |
| API level | `Build.VERSION.SDK_INT < LOLLIPOP` guard | no probe, no crash, reported as "no decoder declared" |

`VvcCapability(hw, sw, maxWidth, maxHeight, maxFps, degradation, reason)` is the exposed verdict.
The probe is injectable (`VvcProbe`), so every test drives it with fixed facts and never touches
`MediaCodecList`.

## 2. HW / SW verdicts

- **HW VVC**: available only when a decoder declares `video/vvc` **and**
  `isHardwareAccelerated == true`; its declared bounds are the ceiling. No hardware VVC decoder is
  known on either target stick (S905Y4 / Fire TV SoC), and none is claimed here - the probe decides.
- **SOFTWARE VVC**: requires the full-flavor mpv + FFmpeg native-VVC engine to be packaged. **It is
  not, on this host.** t21 closed with libmpv unavailable: the whole dependency chain builds
  (Lua 5.2.4, libplacebo 6.338.2, freetype 2.13.3, fribidi 1.0.15, harfbuzz 8.3.0, libass 0.17.3),
  mpv 0.38.0 compiles, and the final link fails on mpv-internal GL symbols
  (`ra_is_gl`, `ra_gl_get`, `gl_check_extension`, `egl*`, `ra_create_wrapped_tex`) because
  libplacebo was built without any graphics API. Full record: `docs/NATIVE_ENGINE.md`.
  Therefore `nativeSoftwarePathPresent = false` in the shipped wiring, and the module reports
  **UNAVAILABLE** with that exact reason - including in the full flavor, not just the base one.
- **Base flavor**: additionally reports that it ships no native media engine.
- **If SOFTWARE were available** it would be capped at **1080p30** (`VvcSoftwareCap`), with the
  visible sentence "VVC is decoding in software (mpv + FFmpeg native VVC): limited to 1080p30;
  higher resolutions fall back to H.264/HEVC." and the quirk/evidence id **`vvc-sw-1080p30`** for
  `docs/DEVICE_QUIRKS.md`. The cap is a ceiling, never a device claim.

## 3. Visible degradation, never a silent failure

The unavailable/limited verdict travels to the UI through `ModuleAvailability.reason` and
`ModuleState.reason` (both mandatory when unavailable/disabled) and through
`VvcModule.capability`. The `:core:compat` integration point is **not** edited by this task: the
verdict is exposed as the string the profile/UI consumes (`ModuleAvailabilityFact(reason)` in
`DeviceProfile.moduleStates`), which is exactly the seam compat-engineer owns.

## 4. Container support (validated structurally, not decoded)

`VvcFixtureTest` walks the ISO-BMFF boxes of the t19 fixtures itself:

| Fixture | sha256 | Structural assertion |
|---|---|---|
| `native/fixtures/fmp4/vvc-8b400-vvc1.mp4` | `B9C0E0C510244CAD6866B3C324C8BDB909CC0619C8E4C94BAE5B6F134AF59A38` | `ftyp`, `moov` + `mvex` (fragmented), **2 `moof`**, `stsd` sample entry **`vvc1`** and a **`vvcC`** configuration box |
| `native/fixtures/fmp4/vvc-8b400-vvi1.mp4` | `26CCF77C7C406AC7A11B8D993F51DF4F76AF9587D3E7DA2B16AA52A7065D7C1C` | sample entry **`vvi1`** (in-band parameter sets) |

**Decoding is not performed by any test** - it is a device measurement and stays **BLOCKED** (no
ADB device: Mi TV Stick 4K has 5555 closed, Fire TV Stick 4K is not on the LAN).

## 5. Device step (BLOCKED)

When a device is reachable: install the full-flavor APK, and only if a hardware `video/vvc` decoder
is declared may VVC be offered; otherwise the module stays unavailable with its reason. The decode
smoke test uses the fixture above (`ffmpeg`/mpv on device) and must record frames decoded, RSS and
thermal status. None of that has been executed.

## 6. Tests

```
.\app\port\gradlew.bat -p app\port :module:vvc:testDebugUnitTest   -> exit 0
```