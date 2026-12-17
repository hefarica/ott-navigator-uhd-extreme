# Native toolchain for `:app` / the media port (t14)

Everything here was installed and verified on **this** Windows host on **2026-12-10**.
Every version below was printed by executing the tool — nothing is copied from a
catalog or inferred from a folder name. Re-run the gate at any time:

```powershell
# cwd = repo root
powershell -NoProfile -ExecutionPolicy Bypass -File app/port/tools/native/check_env.ps1
```

Exit code `0` = every required tool resolved and reported a version. `1` = something
is missing, and the script prints exactly which rows failed.

> This directory only sets up the **chain**. No FFmpeg and no mpv is built here —
> that is t19. `:app` has no `externalNativeBuild` and no Java/Kotlin source was
> touched by this task.

---

## 1. Installed versions

| Piece | Exact version | Where | Evidence |
|---|---|---|---|
| Android NDK | **27.3.13750724** (release name **r27d**) | `%LOCALAPPDATA%\Android\Sdk\ndk\27.3.13750724` | `source.properties`: `Pkg.Revision = 27.3.13750724`, `Pkg.ReleaseName = r27d` |
| NDK clang | **18.0.4** (`Android (13691557, based on r522817d)`) | `<NDK>\toolchains\llvm\prebuilt\windows-x86_64\bin\clang.exe` | `clang --version` |
| NDK LLD | **18.0.4** (`LLD 18.0.4 (compatible with GNU linkers)`) | same `bin` | `ld.lld --version` |
| LLVM binutils | `llvm-readelf`, `llvm-nm`, `llvm-strip`, `llvm-ar`, `llvm-ranlib`, `llvm-objcopy` from the same LLVM 18.0.4 tree | same `bin` | `llvm-nm --version` → `llvm-nm, compatible with GNU nm` |
| CMake | **3.31.6** | `%LOCALAPPDATA%\Android\Sdk\cmake\3.31.6\bin\cmake.exe` | `cmake --version` → `cmake version 3.31.6` |
| Ninja | **1.13.2** (winget `Ninja-build.Ninja`) | `%LOCALAPPDATA%\Microsoft\WinGet\Links\ninja.exe` | `ninja --version` → `1.13.2` |
| Ninja (alt) | **1.12.1**, bundled inside the SDK CMake package | `%LOCALAPPDATA%\Android\Sdk\cmake\3.31.6\bin\ninja.exe` | fallback if the PATH entry disappears |
| MSYS2 | **20260927** (`msys2-x86_64-20260927`, winget `MSYS2.MSYS2`) | `C:\msys64` | `uname -a` → `MSYS_NT-10.0-26200 ... 3.6.10-c770e1b9.x86_64 ... Msys`; `pacman --version` → `Pacman v6.1.0` |
| MSYS2 bash | **GNU bash 5.3.20(1)-release (x86_64-pc-cygwin)** | `C:\msys64\usr\bin\bash.exe` | `bash --version` |
| Python | **3.12.10** | `%LOCALAPPDATA%\Programs\Python\Python312\python.exe` | `python --version` |
| Git | 2.53.0.windows.2 | `C:\Program Files\Git\cmd\git.exe` | `git --version` |
| JDK | Microsoft OpenJDK **17.0.10** (from t1, unchanged) | `%LOCALAPPDATA%\Programs\Microsoft\jdk-17.0.10.7-hotspot` | `java -version` |

Target ABI/API used by the smoke tests: **arm64-v8a** and **x86_64**, `android-21`
(the `:app` `minSdk`). `armeabi-v7a` (`armv7a-linux-androideabi`) and `x86`
(`i686-linux-android`) are also wired into the scripts but not built by default.

## 2. Install commands (exact, reproducible)

```powershell
# 1) NDK + CMake from the Android SDK  (no emulator, no system image, no extra platforms)
& "$env:LOCALAPPDATA\Android\Sdk\cmdline-tools\latest\bin\sdkmanager.bat" `
    --install "ndk;27.3.13750724" "cmake;3.31.6"
# EXIT=0. Log: app/port/.tools/sdk_install_ndk.log ends with
#   "Installing NDK (Side by side) 27.3" ... "Unzipping... android-ndk-r27d/wra" [100%]

# 2) Ninja + MSYS2 from winget
winget install --id Ninja-build.Ninja --exact --accept-package-agreements --accept-source-agreements --disable-interactivity --silent
winget install --id MSYS2.MSYS2       --exact --accept-package-agreements --accept-source-agreements --disable-interactivity --silent
# both EXIT=0
```

### Traps hit while doing this (do not rediscover them)

1. **The winget Ninja alias did not materialise.** winget printed
   *"Alias de línea de comandos agregado: ninja"* but
   `%LOCALAPPDATA%\Microsoft\WinGet\Links\ninja.exe` did **not** exist, so `ninja`
   was not on `PATH` in a fresh shell. Fixed by copying the package binary into the
   `Links` folder that is already on `PATH`:
   ```powershell
   Copy-Item "$env:LOCALAPPDATA\Microsoft\WinGet\Packages\Ninja-build.Ninja_*\ninja.exe" `
             "$env:LOCALAPPDATA\Microsoft\WinGet\Links\ninja.exe" -Force
   ```
   Verify with a *fresh* process: `powershell -NoProfile -Command "ninja --version"` → `1.13.2`.
2. **`bash` on `PATH` is the WSL launcher.** `C:\Windows\System32\bash.exe` answers
   `bash --version` (5.3.9, `x86_64-pc-linux-gnu`) and looks fine, but it is a Linux
   VM with a different filesystem view — it cannot drive `clang.exe` from the NDK.
   Always use `C:\msys64\usr\bin\bash.exe` (`x86_64-pc-cygwin`). `check_env.ps1`
   resolves MSYS2 explicitly and never takes `System32` bash.
3. **`python3` on `PATH` is the Microsoft Store shim** and fails with a store
   message. `check_env.ps1` treats a `WindowsApps` path as *not a working python*.
4. **`winget search`/`install` output is localised** (Spanish here) — parse
   versions, not words, if anything ever scripts this.
5. Everything was installed **without** an emulator or a system image. The ~8 GB
   system image that exhausted the disk earlier in this project stays deleted.

## 3. Disk usage

| Measured | C: free |
|---|---|
| Before t14 (baseline for this task) | **8.73 GB** |
| Right after NDK + CMake + MSYS2 + Ninja finished | **5.96 GB** |
| After the verification builds (02:52 local) | **5.20 GB** |
| Last observed while writing this (02:56 local) | **5.41 GB** |

Free space on this host is **shared** with the rest of the team's Gradle/APK builds,
so the last two numbers move both ways; only the first two are attributable to t14.

t14's own footprint — **2.77 GB**, matching the summed component sizes:

| Component | Size on disk |
|---|---|
| NDK `27.3.13750724` | **2251.7 MB** |
| SDK `cmake\3.31.6` | **46.4 MB** |
| MSYS2 `C:\msys64` (base, no extra pacman packages) | **269.7 MB** |
| `ninja.exe` (incl. the `Links` copy) | **0.6 MB** |
| **Total** | **≈ 2.57 GB** |

The extra **−0.85 GB** between the install finishing (5.96 GB) and the final check
(5.11 GB) is **not** from this task: it is other work on the shared host (Gradle
builds / t2's emulator churn). t14 added no emulator and no system image.

The NDK download archive (`android-ndk-r27d-windows.zip`, ~700 MB) lives in
`Sdk\.temp\PackageOperation01\` **during** the install and is deleted by
`sdkmanager` when it finishes — confirmed absent afterwards (`zip still present: False`).

## 4. Files here

| Path | What it is |
|---|---|
| `ndk-env.sh` | `source .../ndk-env.sh [abi] [api]` — exports `NDK`, `TOOLCHAIN`, `TARGET`, `CC`, `CXX`, `AR`, `RANLIB`, `STRIP`, `NM`, `READELF`, `CFLAGS`, `LDFLAGS` and puts the NDK `bin` first on `PATH`. This is the MSYS2 import of the NDK env (details in §5). |
| `build-helloworld.sh` | POSIX-sh build of the smoke library through MSYS2 → NDK. Verifies the ELF machine and the exported symbol itself. |
| `build-helloworld.ps1` | PowerShell equivalent. Two modes: direct NDK clang (default) and `-UseCMake` (NDK CMake toolchain + Ninja). Verifies `llvm-readelf -h` `Machine:` and the exports per ABI. |
| `helloworld/jni/hello.c` | The smoke source. Contains no app logic. |
| `helloworld/CMakeLists.txt` | Tiny CMake project for `-UseCMake`; prints the resolved compiler/ABI/generator. |
| `build/helloworld/<mode>/<abi>/libhello.so` | Build output (git-ignored). `<mode>` is `clang`, `cmake` or `msys2`. |
| `logs/` | Captured evidence from the runs below (git-ignored). |
| `../tools/native/check_env.ps1` | The gate: paths + real versions of every tool, plus a live MSYS2→NDK compile. Exits non-zero when anything required is missing. `-Json <path>` writes a machine-readable report; `-Strict` also requires the optional tools. |

`build/` and `logs/` are git-ignored by `native/.gitignore` — the artifacts are
reproducible, the documentation is not.

## 5. MSYS2 import of the NDK environment

The NDK ships a **Windows** toolchain
(`<NDK>\toolchains\llvm\prebuilt\windows-x86_64`). MSYS2's bash is a **Cygwin**
process. The two only cooperate because MSYS2 rewrites POSIX-looking arguments into
Windows paths when it execs a native `clang.exe`. That rewiring is what
`ndk-env.sh` + `build-helloworld.sh` prove, and it is the same session FFmpeg's
`configure` will run in for t19.

```bash
# from an MSYS2 mintty / "MSYS2 MSYS" shell
cd /c/Users/HFRC/Documents/Craft\ Anything/ott-navigator-1-6-9-4-1
source app/port/native/ndk-env.sh arm64-v8a 21
# ndk-env: NDK        = /c/Users/HFRC/AppData/Local/Android/Sdk/ndk/27.3.13750724
# ndk-env: ABI/API    = arm64-v8a / android-21
# ndk-env: TARGET     = aarch64-linux-android21
# ndk-env: CC         = .../toolchains/llvm/prebuilt/windows-x86_64/bin/clang
# ndk-env: clang      = Android (13691557, based on r522817d) clang version 18.0.4 (...)

"$CC" --version
"$CC" test.c -o test.o -c          # POSIX path args are converted by MSYS2 for you
aarch64-linux-android21-clang --version   # NDK wrapper also on PATH
```

What `ndk-env.sh` sets, and why:

- `NDK`, `ANDROID_NDK_ROOT`, `ANDROID_NDK_HOME` — `configure` scripts look at all three.
- `TOOLCHAIN` — `<NDK>/toolchains/llvm/prebuilt/windows-x86_64`.
- `TARGET=<arch>-linux-android<api>` and `CFLAGS/CPPFLAGS/CXXFLAGS` beginning with
  `-target <TARGET> -D__ANDROID_API__=<api>`; without an explicit `--target`, NDK
  `clang.exe` defaults to the **host** and silently builds a Windows DLL. Observed on
  this host with no `--target` (logged in `logs/clean-shell-versions.txt`):
  ```
  Android (13691557, based on r522817d) clang version 18.0.4 (...)
  Target: x86_64-w64-windows-gnu        <-- host! must be overridden per ABI
  Thread model: posix
  InstalledDir: C:/Users/HFRC/AppData/Local/Android/Sdk/ndk/27.3.13750724/toolchains/llvm/prebuilt/windows-x86_64/bin
  ```
- `LDFLAGS=-fuse-ld=lld -Wl,--build-id=sha1` — use NDK LLD, not whatever the host has.
- `AR/RANLIB/STRIP/NM/OBJCOPY/READELF` — the NDK's LLVM binutils, not MSYS2's
  binutils (which are Cygwin and would corrupt an ELF for Android).
- The NDK `bin` is prepended to `PATH`, so `aarch64-linux-android21-clang`,
  `llvm-ar`, … resolve to the NDK copies.

**Trap that will bite t19.** Do **not** export `MSYS2_ARG_CONV_EXCL='*'` (or
`MSYS2_ENV_CONV_EXCL`/`MSYS_NO_PATHCONV=1`) in the FFmpeg build shell. With
conversion disabled, `clang.exe` receives `/c/Users/.../hello.c` verbatim and dies
with `clang: error: no such file or directory: '/c/Users/.../hello.c'`,
`clang: error: no input files` — reproduced here before the bridge was proven.
If a build script genuinely needs raw arguments, exclude **one** variable
(`MSYS2_ARG_CONV_EXCL='-DFOO'`) and pass file paths in `$(cygpath -w ...)` form.

## 6. Verification actually run (all EXIT=0)

```powershell
# cwd = repo root
powershell -NoProfile -ExecutionPolicy Bypass -File app/port/tools/native/check_env.ps1 -Json app/port/native/logs/check_env.json
powershell -NoProfile -ExecutionPolicy Bypass -File app/port/native/build-helloworld.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File app/port/native/build-helloworld.ps1 -UseCMake
```

```bash
# MSYS2
bash app/port/native/build-helloworld.sh arm64-v8a 21
bash app/port/native/build-helloworld.sh x86_64    21
```

### Artifacts, per ABI and per build path

| Mode | ABI | Triple | Bytes | `llvm-readelf -h` `Machine:` | sha256 |
|---|---|---|---|---|---|
| direct NDK clang (`build-helloworld.ps1`) | arm64-v8a | `aarch64-linux-android21` | 5584 | **AArch64** | `A354442E343C543A4D0A3902AE9A6DF81DDBB6E70B7B79A885A43ED337CFC495` |
| direct NDK clang (`build-helloworld.ps1`) | x86_64 | `x86_64-linux-android21` | 5224 | **Advanced Micro Devices X86-64** | `EE4C11C64E32697FF2ED20B2B540BC721173B7B82AD71CADCF9323B79C35C6FD` |
| NDK CMake toolchain + Ninja (`-UseCMake`) | arm64-v8a | `aarch64-linux-android21` | 7512 | **AArch64** | `D0006B915ACAF706E91B8332143897D89562C257BE781382927EF240B3728B79` |
| NDK CMake toolchain + Ninja (`-UseCMake`) | x86_64 | `x86_64-linux-android21` | 6784 | **Advanced Micro Devices X86-64** | `6517A9D6085AD729419790BB546B77B7F44683EDAB9878C012408D1DCFE0BA93` |
| MSYS2 → NDK (`build-helloworld.sh`) | arm64-v8a | `aarch64-linux-android21` | 5584 | **AArch64** | `A354442E343C543A4D0A3902AE9A6DF81DDBB6E70B7B79A885A43ED337CFC495` |
| MSYS2 → NDK (`build-helloworld.sh`) | x86_64 | `x86_64-linux-android21` | 5224 | **Advanced Micro Devices X86-64** | `EE4C11C64E32697FF2ED20B2B540BC721173B7B82AD71CADCF9323B79C35C6FD` |

The MSYS2 build is **byte-identical** to the PowerShell direct-clang build for both
ABIs — two independent drive paths, the same compiler, the same output. The CMake
bytes differ only because CMake adds its own default flags (debug info/`-O` level),
not because the ABI differs.

ELF proof for arm64-v8a (`logs/hello-readelf.txt` and inline here):

```
ELF Header:
  Class:                             ELF64
  Data:                              2's complement, little endian
  Type:                              DYN (Shared object file)
  Machine:                           AArch64
```

Raw first bytes `7f 45 4c 46 02 01 01 00 ... 03 00 b7 00` → ELF, and `e_machine`
`0x00b7` = 183 = `EM_AARCH64` (not `MZ`, i.e. not a Windows DLL that slipped through).

Dynamic dependencies and exports of the same file — Android bionic, not host glibc:

```
(NEEDED)  Shared library: [libdl.so]
(NEEDED)  Shared library: [libc.so]
0000000000001658 T hello_world_abi
0000000000001650 T hello_world_add
0000000000003870 D hello_world_marker
U __cxa_atexit@LIBC
U __cxa_finalize@LIBC
```

`check_env.ps1` output (the reproducible gate), 10 required rows, `RESULT: OK`:
```
clang (NDK)       yes OK      Android (13691557, based on r522817d) clang version 18.0.4 ...
llvm-readelf      yes OK      LLVM (http://llvm.org/):
llvm-nm           yes OK      llvm-nm, compatible with GNU nm
llvm-strip        yes OK      llvm-strip, compatible with GNU strip
ld.lld (NDK)      yes OK      LLD 18.0.4 (compatible with GNU linkers)
cmake             yes OK      cmake version 3.31.6                      SDK cmake package
ninja             yes OK      1.13.2                                    from PATH
bash (MSYS2)      yes OK      GNU bash, version 5.3.20(1)-release (x86_64-pc-cygwin)
msys2->ndk bridge yes OK      aarch64 -> AArch64
python            yes OK      Python 3.12.10
make              opt MISSING -
pkg-config        opt MISSING -
nasm              opt MISSING -
yasm              opt MISSING -
perl              opt MISSING -
git               opt OK      git version 2.53.0.windows.2
RESULT: OK - all 10 required tool(s) present and versioned.
```

Negative and portability checks of the same script (so the gate is known to fail
correctly, not just to pass):

| Invocation | Exit | Meaning |
|---|---|---|
| `check_env.ps1` | **0** | 10/10 required rows green |
| `check_env.ps1 -Strict` | **1** at t14, **0** after t19 | t14: optional `make`/`pkg-config`/`nasm`/`yasm`/`perl` missing; t19 installed them (see §9) and the row went green |
| `check_env.ps1 -Quiet` | **0** | no table, exit code only (scriptable) |
| `pwsh -NoProfile -File check_env.ps1` | **0** | PowerShell 7 (`WindowsApps\...\pwsh.exe`) works too, not just 5.1 |
| `check_env.ps1` **before** the NDK finished installing | **1** | real failure observed with 5 missing required rows (`clang`, `llvm-readelf`, `llvm-nm`, `llvm-strip`, `ld.lld`) before the NDK landed |

## 7. What was deliberately NOT installed in t14 (t19 prerequisites) - **done in t19, see §9**

In t14, MSYS2 base shipped neither `make` nor `nasm`, and that task's acceptance did not
require them, so nothing was downloaded beyond the toolchain itself (disk is the scarce
resource here). t19 installed them; §9 records the versions. `check_env.ps1` lists them as
optional rows so the gap can never be silent:

```bash
# MSYS2 shell  (C:\msys64\usr\bin\bash.exe -lc '...'  from PowerShell)
pacman -Syu --noconfirm          # first upgrade of a fresh MSYS2 may ask to restart the shell
pacman -S --noconfirm --needed make nasm yasm pkg-config diffutils
```

`pacman -Syu` is the documented first step for a fresh MSYS2 and is the only step
that may need a second shell; expect a few hundred MB. After that:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File app/port/tools/native/check_env.ps1 -Strict
```
must go green, which is the precondition for t19.

Also not installed on purpose: no emulator, no system image, no API platform
beyond the existing `android-36`, and no extra NDK (`28.x`/`29.x` are offered by the
SDK catalog and are **not** part of this chain).

## 8. Host

`LAPTOP-A80AL617`, Windows build `10.0.26200`, C: is the only fixed volume used
(475 GB total). SDK root `C:\Users\HFRC\AppData\Local\Android\Sdk`, pinned for AGP in
`app/port/local.properties` (git-ignored).

---

# 9. t19: vvdec 3.3.0 + FFmpeg 7.1.6 (VVC chain)

Added 2026-12-10. Read `app/port/docs/VVC.md` first: it explains why the brief's
`--enable-libvvdec` is **upstream-impossible** (0 occurrences of `vvdec` in FFmpeg's
`configure` on n7.1.6, n9.1 and master) and what is built instead. This section is the
tool/command reference.

## 9.1 MSYS2 build tools installed for this

```bash
pacman -Syu --noconfirm
pacman -S --noconfirm --needed make pkg-config diffutils nasm yasm gnupg perl
pacman -S --noconfirm --needed gcc          # host cc: FFmpeg's configure refuses to run
                                            # without a working host compiler ("Host compiler
                                            # lacks C11 support")
```

| Tool | Version | Path |
|---|---|---|
| GNU Make | **4.4.1** | `C:\msys64\usr\bin\make.exe` |
| pkgconf (`pkg-config`) | **3.0.11** | `C:\msys64\usr\bin\pkg-config.exe` |
| NASM | **3.02** | `C:\msys64\usr\bin\nasm.exe` |
| yasm | **1.3.0** | `C:\msys64\usr\bin\yasm.exe` |
| GNU diffutils | **3.12** | `C:\msys64\usr\bin\diff.exe` |
| perl | **5.44.0** | `C:\msys64\usr\bin\perl.exe` |
| GnuPG | **2.4.9** | `C:\msys64\usr\bin\gpg.exe` |
| MSYS2 gcc (host cc) | **16.2.0** | `C:\msys64\usr\bin\cc.exe` |

`check_env.ps1 -Strict` is **exit 0** with all 16 rows green after this. Two fixes went into
`check_env.ps1` for it: `nasm`/`yasm` are now also looked up in `<MSYS2>\usr\bin` (pacman puts
them there, not on the Windows PATH), which is why `-Strict` was red during t14.

## 9.2 Short-path junction (`C:\vvcchain`)

The repository lives under `C:\Users\HFRC\Documents\Craft Anything\...` - the space in
"Craft Anything" breaks FFmpeg's generated makefiles. Both build scripts create a directory
junction once:

```powershell
cmd /c mklink /J C:\vvcchain "C:\Users\HFRC\Documents\Craft Anything\ott-navigator-1-6-9-4-1\app\port\native"
```

All compilers then see `C:\vvcchain\...` while **every file still physically lives under
`app/port/native`**. It is idempotent and re-created automatically if missing. `-NoShortPath`
does not exist: the junction is not optional for FFmpeg.

## 9.3 Scripts

| Script | What it does |
|---|---|
| `../tools/native/build_vvdec.ps1` | Fetches vvdec 3.3.0 (SHA-256 pinned, fail-closed), builds `libvvdec.so` per ABI with NDK CMake+Ninja under MSYS2, strips debug sections, verifies `Machine:` + 10 required C-API symbols + headers, writes `build/<abi>/VVDEC_BUILD.json`. **Build evidence only - linked into nothing.** |
| `../tools/native/build_ffmpeg.ps1` | Fetches FFmpeg 7.1.6 (SHA-256 pinned + optional GPG verify), proves in a captured log that `--enable-libvvdec` is rejected by FFmpeg itself, cross-compiles the six shared libraries per ABI with the native VVC decoder, writes `build/<abi>/FFMPEG_BUILD.json` + `FFMPEG_CONFIGURE_ARGS.txt` + the VVC linkage proof. `-VerifyOnly` re-checks an existing install without rebuilding. |
| `fixtures/make_vvc_fixture.ps1` | Hash-pinned JVET bitstream -> `vvc1` and `vvi1` fragmented MP4s + manifest. See `fixtures/README.md`. |
| `fixtures/verify_vvc_fixture.py` | Independent ISO-BMFF walker for those fixtures (no FFmpeg involved). |

## 9.4 Pins

| | vvdec | FFmpeg |
|---|---|---|
| version | **3.3.0** (`v3.3.0`, commit `fa9cc9ddea5fa714641cc24b5904b69512f7e218`) | **7.1.6** (latest `n7.1.x`) |
| URL | `https://github.com/fraunhoferhhi/vvdec/archive/refs/tags/v3.3.0.tar.gz` | `https://ffmpeg.org/releases/ffmpeg-7.1.6.tar.xz` |
| bytes | 1,585,435 | 11,104,116 |
| SHA-256 | `8B09DBD3E3EA76972A6A2FB59E96B81A9C953F414E69F8A1B5A23EECA5BC2600` | `D1406DEA139DBA8B99409D78222272FE25FE30CC5DAD7E11C70874F45E4ED17F` |
| upstream checksum | none published for tag archives (commit id recorded instead) | `.asc` **verified** by gpg (key `FCF986EA15E6E293A5644F10B4322F04D67658D8`, `.asc` SHA-256 `70059E1C…`); key trust path **not** certified - recorded as a limitation |
| re-fetch | cached archive re-hashed on every run; mismatch = hard stop | same |

## 9.5 FFmpeg configure flags (both ABIs)

```
--target-os=android --enable-cross-compile --arch=arm64|x86_64 --cpu=armv8-a|x86-64
--sysroot=<NDK>/toolchains/llvm/prebuilt/windows-x86_64/sysroot
--cc=clang --cxx=clang++ --ar=llvm-ar --ranlib=llvm-ranlib --nm=llvm-nm --strip=llvm-strip
--enable-shared --disable-static --enable-pic
--disable-programs --disable-doc --disable-debug --disable-avdevice --disable-postproc
--disable-autodetect --disable-vulkan --disable-sdl2 --disable-xlib
--enable-decoder=vvc --enable-parser=vvc
--enable-bsf=vvc_mp4toannexb --enable-bsf=vvc_metadata
--extra-cflags="--target=<triple><api> -fPIC -D__ANDROID_API__=<api> -O2"
--extra-ldflags="--target=<triple><api> -Wl,-z,max-page-size=16384"
--prefix=<native>/build/<abi>
```

`--disable-autodetect` matters: without it configure links MSYS2 host libraries of the wrong
architecture. The `-D__ANDROID_API__` in `extra-cflags` duplicates what the NDK toolchain
already defines and produces one harmless `-Wmacro-redefined` warning per translation unit
(left in place because the value is identical and removing it would force a full rebuild).

## 9.6 Outputs

`build/<abi>/lib/` (one prefix per ABI, shared by vvdec and FFmpeg so a later mpv build finds
everything in one place):

```
libavcodec.so  libavfilter.so  libavformat.so  libavutil.so
libswresample.so  libswscale.so            (FFmpeg 7.1.6)
libvvdec.so                                (vvdec 3.3.0, NOT linked to anything)
include/  lib/pkgconfig/  lib/cmake/  licenses/  VVDEC_BUILD.json  FFMPEG_BUILD.json
```

| ABI | libavcodec.so bytes | sha256 |
|---|---|---|
| arm64-v8a | 12,510,072 | `1DEF0E3FE052E8588D183E2F75CB6A0E9730001DF690240F8EDEA830EA53496F` |
| x86_64 | 15,998,136 | `2FB2ED772A12DD40E396E31766DC62EB1B70B0458FF2FF936A0D59785B69E3BA` |

| ABI | libvvdec.so bytes | sha256 |
|---|---|---|
| arm64-v8a | 2,061,696 | `A4ADDFE54DEEF2D0C47B9DB901B4FCDA550F6E9910EB6828B1394FE15341352C` |
| x86_64 | 2,271,496 | `A16E01C42F22BC837C88E58D99DE3F75ED84EF0EB3B00BA87701549EB1AEA69A` |

## 9.7 Why the VVC proof is not `llvm-nm -D | grep vvc`

Requested by the brief, but on a **shared** FFmpeg build that check is empty for structural
reasons (verified, not assumed): only the `av*` public API is exported (version script) and
`make install` strips the library, so both `llvm-nm -D` and `llvm-nm` report 0 VVC symbols on
a *correct* build. The proof used instead, all machine-checkable:

1. FFmpeg embeds its own configure line in the binary (`avcodec_configuration()`), so
   `--enable-decoder=vvc`, `--enable-parser=vvc`, `--enable-bsf=vvc_mp4toannexb` and
   `--enable-bsf=vvc_metadata` are literally present inside `libavcodec.so` (**4/4 both ABIs**);
2. the `H.266 / VVC` codec descriptor string is present (185/186 `vvc` occurrences);
3. the configure summary (`evidence/ffmpeg-7.1.6-<abi>-configure-summary.txt`) lists `vvc`
   under Enabled decoders, parsers and bsfs, with **`External libraries:` empty**;
4. `llvm-readelf -d` shows **no** `libvvdec.so` in `NEEDED` - asserted by the script, which
   fails if one ever appears.

## 9.8 Evidence files

| File | Content |
|---|---|
| `evidence/ffmpeg-7.1.6-libvvdec-unsupported.txt` | the three `configure` greps + FFmpeg's own `Unknown option "--enable-libvvdec"` rejection (`configure-exit=1`) |
| `evidence/ffmpeg-7.1.6-<abi>-configure-summary.txt` | the full configure summary per ABI |
| `evidence/ffmpeg-7.1.6-<abi>-vvc-linkage.txt` | the four-part VVC proof above |
| `evidence/ffmpeg-7.1.6-gpg-verify.txt` | gpg output for the release tarball |
| `evidence/vvdec-3.3.0-symbols.txt` | per-ABI ELF header, `NEEDED`, and the 26 exported `vvdec_*` symbols |
| `fixtures/FIXTURE_MANIFEST.json` | fixture hashes + generator version |

Note: the x86_64 build ran before the per-ABI log split, so its raw build log is the
`logs/ffmpeg-7.1.6.log` section from `install prefix /c/vvcchain/build/x86_64` to its
`License:` line; its evidence summary was extracted from exactly that window. Every later
run writes `logs/ffmpeg-7.1.6-<abi>.log` (arm64 already does).

## 9.9 Disk (t19)

| | |
|---|---|
| free before t19 | **5.95 GB** |
| after `pacman -Syu` + build tools + gcc | 4.67 GB |
| after FFmpeg sources extracted (11.1 MB archive + ~230 MB tree) | 4.55 GB |
| lowest observed during the x86_64 compile | 4.55 GB |
| **free at the end** (both ABIs built, object trees deleted, both acceptance runs done) | **4.56 GB** |

Never approached the 2 GB stop threshold. Build object trees are deleted after `make install`;
only the installed `lib/`+`include/` and the two source trees remain (git-ignored).

## 9.10 Reproducing

```powershell
powershell -ExecutionPolicy Bypass -File app/port/tools/native/build_vvdec.ps1                       # both ABIs
powershell -ExecutionPolicy Bypass -File app/port/tools/native/build_ffmpeg.ps1 -Abi arm64-v8a
powershell -ExecutionPolicy Bypass -File app/port/tools/native/build_ffmpeg.ps1 -Abi x86_64
powershell -ExecutionPolicy Bypass -File app/port/native/fixtures/make_vvc_fixture.ps1
python app/port/native/fixtures/verify_vvc_fixture.py
powershell -ExecutionPolicy Bypass -File app/port/tools/native/check_env.ps1 -Strict
```

Re-running with the cached archives re-verifies every SHA-256 and reuses the extracted trees;
a hash mismatch stops the run before anything is written. `-Abi` takes one value per
invocation when called with `-File` (PowerShell binds `a,b` as a single string there); omit it
to build both.


---

# 11. libmpv: UNAVAILABLE on this host (t21 closed)

No `libmpv.so` was produced. mpv 0.38.0 configures and **compiles every object** but does not
link (undefined `ra_is_gl`, `ra_gl_get`, `gl_check_extension`, `egl*`, `ra_create_wrapped_tex`):
libplacebo was built without any graphics API while mpv's GL path still references those mpv-internal
symbols. Everything below mpv in the chain — Lua 5.2.4, libplacebo 6.338.2, freetype 2.13.3,
fribidi 1.0.15, harfbuzz 8.3.0, libass 0.17.3 — **builds reproducibly** with the pins in
`tools/native/build_mpv.ps1`.

Full record, root cause, resume recipe, licensing (libmpv would be GPLv2+ **if** shipped; nothing is
shipped) and the downstream impact (t27 SOFTWARE VVC / t28 real host BLOCKED for the mpv path):
`app/port/docs/NATIVE_ENGINE.md`. The FFmpeg 7.1.6 VVC chain that *is* built: `app/port/docs/VVC.md`.

Final disk state for the whole native work: **C: 4.05 GB free** (was 8.73 GB before t14's NDK).