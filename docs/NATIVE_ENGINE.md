# Native engine: libmpv is UNAVAILABLE on this host

Status: **no `libmpv.so` exists. Nothing is shipped. No device result is claimed.**
Written 2026-12-10 after t21 was closed by the captain as "libmpv unavailable on this host".
Companion document: [`VVC.md`](VVC.md) (the FFmpeg 7.1.6 VVC chain, which IS built and verified).

This file records three things so a future attempt does not start from zero:

1. the dependency chain that **does** build reproducibly, with hashes and commands,
2. exactly where mpv 0.38.0 fails and why,
3. the concrete recipe to resume.

---

## 1. What WAS built and verified

All of it is real, on this host, from hash-pinned sources, cross-compiled with **NDK 27.3.13750724
(r27d, clang 18.0.4)**, CMake 3.31.6 + Ninja 1.13.2, driven by **meson 1.9.2** and **MSYS2
20260927** (with MinGW-w64 gcc 16.2.0 as the *build-machine* compiler). Target ABI in every row:
`arm64-v8a`, `android-21`. `x86_64` uses the same scripts with `-Abi x86_64`.

| Library | Version | Source (pinned) | Source sha256 | Built artifact (arm64-v8a) |
|---|---|---|---|---|
| Lua | **5.2.4** | `https://www.lua.org/ftp/lua-5.2.4.tar.gz` (252,651 B) | `B9E2E4AAD6789B3B63A056D442F7B39F0ECFCA3AE0F1FC0AE4E9614401B69F4B` | `liblua5.2.so` **241,816 B** sha256 `BCF7E6DFC8B9A161268FB5EB081C5F94877B141EB9FC13C50E449E9A28786C0B` + headers + `lua5.2.pc` |
| libplacebo | **6.338.2** | `https://github.com/haasn/libplacebo/archive/refs/tags/v6.338.2.tar.gz` (841,168 B) | `2F1E624E09D72A8C9DB70F910F7560E764A1C126DAE42ACC5B3BCEF836A7AEC6` | `libplacebo.so` + headers + `libplacebo.pc` installed into `build/arm64-v8a` |
| fast_float (libplacebo header dep) | **6.1.6** | `https://github.com/fastfloat/fast_float/archive/refs/tags/v6.1.6.tar.gz` (101,727 B) | `4458AAE4B0EB55717968EDDA42987CABF5F7FC737AEE8FEDE87A70035DBA9AB0` | header-only, consumed via the 3rdparty layout below |
| freetype | **2.13.3** | `https://download.savannah.gnu.org/releases/freetype/freetype-2.13.3.tar.xz` (2,617,564 B) | `0550350666D427C74DAEB85D5AC7BB353ACBA5F76956395995311A9C6F063289` | `libfreetype.so` + `freetype2.pc` |
| fribidi | **1.0.15** | `https://github.com/fribidi/fribidi/releases/download/v1.0.15/fribidi-1.0.15.tar.xz` (1,166,860 B) | `0BBC7FF633BFA208AE32D7E369CF5A7D20D5D2557A0B067C9AA98BCBF9967587` | `libfribidi.so` + `fribidi.pc` |
| harfbuzz | **8.3.0** | `https://github.com/harfbuzz/harfbuzz/releases/download/8.3.0/harfbuzz-8.3.0.tar.xz` (19,000,808 B) | `109501EAEB8BDE3EADB25FAB4164E993FBACE29C3D775BCAA1C1E58E2F15F847` | `libharfbuzz.so` + `harfbuzz.pc` |
| libass | **0.17.3** | `https://github.com/libass/libass/releases/download/0.17.3/libass-0.17.3.tar.xz` (442,744 B) | `EAE425DA50F0015C21F7B3A9C7262A910F0218AF469E22E2931462FED3C50959` | `libass.so` + `libass.pc` |
| FFmpeg (from t19) | **7.1.6** | `https://ffmpeg.org/releases/ffmpeg-7.1.6.tar.xz` (11,104,116 B) | `D1406DEA139DBA8B99409D78222272FE25FE30CC5DAD7E11C70874F45E4ED17F` | `libavcodec` **12,510,072 B** sha256 `1DEF0E3FE052E8588D183E2F75CB6A0E9730001DF690240F8EDEA830EA53496F`, `libavformat`, `libavutil`, `libswscale`, `libswresample`, `libavfilter` — see `VVC.md` |
| mpv (the one that fails) | **0.38.0** | `https://github.com/mpv-player/mpv/archive/refs/tags/v0.38.0.tar.gz` (3,419,741 B) | `86D9EF40B6058732F67B46D0BBDA24A074FAE860B3EAAE05BAB3145041303066` | **none** — compiles, does not link (§2) |

`libplacebo` was built **without any graphics API** (`opengl: disabled`, `vulkan: disabled`), which
its own configure reports as *"Building without any graphics API"*. That decision is the direct
cause of the failure in §2 and must be reversed to resume.

### Reproducible commands

```powershell
# cwd = workspace root; one ABI per invocation (PowerShell binds "a,b" as one string under -File)

# 1) toolchain gate (must be exit 0 before anything else)
powershell -ExecutionPolicy Bypass -File app/port/tools/native/check_env.ps1 -Strict

# 2) FFmpeg 7.1.6 with the native VVC decoder (t19) - produces build/<abi>/lib/libav*.so + .pc
powershell -ExecutionPolicy Bypass -File app/port/tools/native/build_ffmpeg.ps1 -Abi arm64-v8a

# 3) the font/GPU chain + mpv (t21) - Lua, libplacebo, freetype, fribidi, harfbuzz, libass, then mpv
powershell -ExecutionPolicy Bypass -File app/port/tools/native/build_mpv.ps1 -Abi arm64-v8a
#    exits 1 at the mpv link step; everything before it installs into build/arm64-v8a
```

Both scripts re-hash every archive on every run and stop before extraction on a mismatch; a cached
archive is reused but never trusted unverified. Outputs live under `app/port/native/build/<abi>/`
(git-ignored); sources under `app/port/native/sources/` (git-ignored).

### Windows traps that had to be fixed (keep them in any future attempt)

| Trap | Symptom | Fix already in `build_mpv.ps1` |
|---|---|---|
| Repository path contains a space (`Craft Anything`) | meson/clang split pkg-config output on the space | `C:\vvcchain` directory junction; all staged `.pc` files carry `C:/vvcchain/...` prefixes |
| MSYS2 `pkg-config` rejects forward-slash `C:/...` values | "Package not found" under meson | `PKG_CONFIG_LIBDIR` passed in POSIX `/c/...` form |
| Cygwin gcc cannot run from Windows Python (needs `msys-2.0.dll`) | meson silently keeps **MSVC** for the build machine → `C1083: cannot open include file 'strings.h'` | meson `--native-file` with `C:/msys64/mingw64/bin/{gcc,g++,ar,strip}.exe` + `C:\msys64\mingw64\bin` on `PATH` |
| MinGW `bin` on PATH shadows Windows `tar` with MSYS `tar` | `tar: Cannot connect to C: resolve failed` | extraction uses `$env:SystemRoot\System32\tar.exe` |
| Backslashes inside mpv's embedded `CONFIGURATION` string | `error: \U used with no following hex digits` in `player/main.c` / `player/command.c` | `--cross-file` / `--native-file` (and all dir/prefix args) passed **forward-slashed** |
| `#include <lua.h>` vs staged `includedir=<prefix>/include` | `fatal error: 'lua.h' file not found` | Lua headers also copied to `<prefix>/include/` |
| Stale meson build dir after a cross-file change | `ninja: error: rebuilding 'build.ninja': subcommand failed` | wipe `build/<abi>/work/<dep>` before reconfiguring |
| libplacebo needs `fast_float` and only looks in a sibling tree | `static_assert(!is_fp, "<fast_float/fast_float.h> is required")` | fast_float extracted to `sources/libplacebo-6.338.2/3rdparty/fast_float/include` |

---

## 2. What FAILED and why

mpv 0.38.0 **configures and compiles every object** against the t19 FFmpeg + Lua + libplacebo +
libass. The build dies at the final link:

```
FAILED: libmpv.so
ld.lld: error: undefined symbol: ra_is_gl
ld.lld: error: undefined symbol: ra_gl_get
ld.lld: error: undefined symbol: gl_check_extension
ld.lld: error: undefined symbol: eglGetCurrentContext
ld.lld: error: undefined symbol: eglGetCurrentDisplay
ld.lld: error: undefined symbol: eglQueryString
ld.lld: error: undefined symbol: eglGetProcAddress
ld.lld: error: undefined symbol: ra_create_wrapped_tex
clang: error: linker command failed with exit code 1
```

**Root cause, confirmed from the logs.** libplacebo was configured with
`-Dopengl=disabled -Dvulkan=disabled` and reports *"Building without any graphics API"*. mpv was
configured with `-Dgl=disabled -Dplain-gl=disabled -Degl=disabled -Degl-android=disabled
-Dvulkan=disabled`, yet mpv's `vo_gpu_next` path still **references** `ra_gl` / `ra_create_wrapped_tex`
(the renderer-abstraction layer) and the EGL entry points. Those definitions are mpv-internal and
are only compiled when a GL/EGL context backend is enabled, so they are simply absent from the
object set. Adding `-lEGL -lGLESv2` cannot fix this: the linker would find `egl*` in the NDK stubs,
but **`ra_is_gl`, `ra_gl_get`, `gl_check_extension` and `ra_create_wrapped_tex` are mpv's own
symbols** and no external library defines them.

In short: the failure is a *configuration inconsistency* (graphics API disabled on both sides while
the windowing path still references it), not a missing dependency and not a Windows problem.

---

## 3. Resume recipe (not attempted here)

1. **Rebuild libplacebo with its OpenGL backend enabled** — the NDK sysroot provides EGL/GLES
   headers and stub libraries for API 21+. Drop `-Dopengl=disabled` (and keep or drop
   `-Dvulkan=disabled`; Vulkan additionally needs a `vk.xml` registry, which the NDK does **not**
   ship, so a Vulkan path requires a pinned Vulkan-Headers source).
2. **Use mpv-android's default GL/EGL recipe** (`mpv.sh`): `-Dlibmpv=true -Dcplayer=false
   -Diconv=disabled`, Lua enabled, and **leave `gl`/`egl` at their defaults (auto)** instead of
   forcing them off. mpv-android is the reference implementation for exactly this target pair.
3. **Link against the platform GL/EGL stubs**: `--extra-libs=-lEGL -lGLESv2` (this becomes
   meaningful once step 1/2 make the `ra_gl` objects part of the build).
4. **Keep every Windows fix from §1** — the mingw64 native file, forward-slash `--cross-file` /
   `--native-file` and dir arguments, `System32\tar.exe`, `C:\vvcchain` junction, `.pc` POSIX form
   for `PKG_CONFIG_LIBDIR`, wiping stale meson dirs, the `lua.h` include copy and the
   `3rdparty/fast_float` layout. Each of those cost a full attempt to find.
5. Re-run `build_mpv.ps1 -Abi arm64-v8a`, then `-Abi x86_64`.

A cheaper alternative, if a GL-capable libplacebo proves troublesome: build mpv with
`-Dgl=disabled` **and** make sure no `vo_gpu_next`/`ra_gl` sources are referenced (mpv 0.38 has no
plain `vo_gpu` any more, so this likely means dropping video output entirely — which is not
acceptable for this product and was explicitly rejected).

---

## 4. Licensing

- `libmpv` / `mpv` is **GPLv2-or-later** (`license: ['GPL2+', 'LGPL2.1+']`, `gpl` option default
  `true`). Shipping it would make the **full flavor** GPLv2+ and would oblige us to provide the
  complete corresponding source, including our build scripts and any local patches.
- Chain licences, for the record: libplacebo **LGPL-2.1+**, freetype **FTL/GPLv2**, fribidi
  **LGPL-2.1+**, harfbuzz **MIT**, libass **ISC**, Lua **MIT**, fast_float **Apache-2.0/MIT**,
  FFmpeg 7.1.6 **LGPL-2.1+** (this build disables GPL components).
- **Nothing is shipped today.** There is no `libmpv.so` in any APK, so the GPLv2+ obligation is not
  triggered. `:player:mpv` still contains only the placeholder (`MpvPlayerModule`), `:app` links it
  as `fullImplementation` only, and **Media3 remains the sole playback engine**.

## 5. What this means downstream

- **No `libmpv.so` was produced. No `llvm-nm -D` Lua proof exists. No JNI bridge, no `MpvEngine`, no
  `jniLibs`, no `:player:mpv` Gradle gate result.** None of those are claimed anywhere.
- **t27 (SOFTWARE VVC) is BLOCKED for the mpv path** — the SOFTWARE rung would need an mpv/FFmpeg
  engine. It has been re-scoped to not depend on t21; FFmpeg's native VVC decoder (built in t19,
  see `VVC.md`) remains the only available software decode path.
- **t28 (real host / Lua module host) is BLOCKED for the same reason** — Lua is embedded in mpv, and
  mpv does not link here.
- Device evidence was, and remains, **BLOCKED**: no ADB device is reachable (Mi TV Stick 4K has
  5555 closed, the Fire TV Stick 4K is not on the LAN). Nothing in this document is an on-device
  claim.
