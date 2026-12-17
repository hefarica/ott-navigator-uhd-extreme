#!/usr/bin/env bash
# Android NDK environment for MSYS2 (and any POSIX-ish shell on this host).
#
#   source app/port/native/ndk-env.sh [abi] [api-level]
#
# Defaults: abi=arm64-v8a, api-level=21 (the :app minSdk).
#
# Why this file exists
# --------------------
# The Android SDK ships the NDK as a WINDOWS toolchain
# (<NDK>/toolchains/llvm/prebuilt/windows-x86_64). MSYS2's bash is a Cygwin
# process: it understands /c/... paths for its own utilities, but every
# compiler invocation must use paths the Windows clang.exe can open. This script
# exports the NDK in both worlds and puts the toolchain first on PATH, which is
# exactly what FFmpeg/mpv `configure` needs when it is driven from MSYS2.
#
# It deliberately does NOT touch MSYSTEM, PATH ordering of /usr/bin, or pacman
# state: the job is only to make the NDK visible.
#
# After sourcing you get: NDK, ANDROID_API, TARGET, TOOLCHAIN, CC, CXX, AR,
# RANLIB, STRIP, NM, READELF, CFLAGS, LDFLAGS, ANDROID_ABI, plus
# `android_abi_host()` which prints the clang --target triple.

ndk_env_die() { echo "ndk-env: $*" >&2; return 1; }

# ---------------------------------------------------------------- locate the SDK
_ndk_env_sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
if [ -z "${_ndk_env_sdk}" ] && [ -n "${LOCALAPPDATA:-}" ]; then
    _ndk_env_sdk="${LOCALAPPDATA}\\Android\\Sdk"
fi
[ -n "${_ndk_env_sdk}" ] || ndk_env_die 'ANDROID_HOME/ANDROID_SDK_ROOT not set and LOCALAPPDATA unknown'

# Convert a Windows path to the /c/... form MSYS2 tools understand.
_ndk_env_win_to_posix() {
    case "$1" in
        [A-Za-z]:[\\/]*) printf '/%s/%s\n' \
            "$(printf '%s' "${1%%:*}" | tr 'A-Z' 'a-z')" \
            "$(printf '%s' "${1#*:}" | sed -e 's#^[\\/]*##' -e 's#\\\\#/#g' -e 's#\\#/#g')" ;;
        *) printf '%s\n' "$1" ;;
    esac
}

_ndk_env_sdk_posix="$(_ndk_env_win_to_posix "${_ndk_env_sdk}")"
[ -d "${_ndk_env_sdk_posix}/ndk" ] || ndk_env_die "no NDK under ${_ndk_env_sdk_posix}/ndk (run sdkmanager --install 'ndk;27.3.13750724')"

# ---------------------------------------------------------------- pick the NDK
if [ -n "${NDK:-}" ] && [ -d "${NDK}" ]; then
    _ndk_env_root="${NDK}"
else
    # Newest r27.x installed, else newest overall. `sort -V` is GNU sort (MSYS2).
    _ndk_env_pick="$(ls -1 "${_ndk_env_sdk_posix}/ndk" 2>/dev/null | grep '^27\.' | sort -V | tail -n 1)"
    if [ -z "${_ndk_env_pick}" ]; then
        _ndk_env_pick="$(ls -1 "${_ndk_env_sdk_posix}/ndk" 2>/dev/null | sort -V | tail -n 1)"
    fi
    [ -n "${_ndk_env_pick}" ] || ndk_env_die "no NDK version directory under ${_ndk_env_sdk_posix}/ndk"
    _ndk_env_root="${_ndk_env_sdk_posix}/ndk/${_ndk_env_pick}"
fi
[ -d "${_ndk_env_root}/toolchains/llvm/prebuilt/windows-x86_64" ] \
    || ndk_env_die "unexpected NDK layout: ${_ndk_env_root}"

# ---------------------------------------------------------------- abi/api
ANDROID_ABI="${1:-${ANDROID_ABI:-arm64-v8a}}"
ANDROID_API="${2:-${ANDROID_API:-21}}"

case "${ANDROID_ABI}" in
    arm64-v8a)   _ndk_env_arch=aarch64 ;;
    armeabi-v7a) _ndk_env_arch=armv7a  ;;
    x86_64)      _ndk_env_arch=x86_64  ;;
    x86)         _ndk_env_arch=i686    ;;
    *) ndk_env_die "unsupported ABI '${ANDROID_ABI}' (arm64-v8a|armeabi-v7a|x86_64|x86)"; return 1 ;;
esac
TARGET="${_ndk_env_arch}-linux-android${ANDROID_API}"

# ---------------------------------------------------------------- export
export NDK="${_ndk_env_root}"
export ANDROID_NDK_ROOT="${_ndk_env_root}"
export ANDROID_NDK_HOME="${_ndk_env_root}"
export ANDROID_ABI ANDROID_API TARGET
export TOOLCHAIN="${_ndk_env_root}/toolchains/llvm/prebuilt/windows-x86_64"

export CC="${TOOLCHAIN}/bin/clang"
export CXX="${TOOLCHAIN}/bin/clang++"
export AR="${TOOLCHAIN}/bin/llvm-ar"
export RANLIB="${TOOLCHAIN}/bin/llvm-ranlib"
export STRIP="${TOOLCHAIN}/bin/llvm-strip"
export NM="${TOOLCHAIN}/bin/llvm-nm"
export OBJCOPY="${TOOLCHAIN}/bin/llvm-objcopy"
export READELF="${TOOLCHAIN}/bin/llvm-readelf"
export LD="${TOOLCHAIN}/bin/ld.lld"

# Everything that drives clang must see the triple: FFmpeg's configure honours
# CFLAGS/CPPFLAGS, and --target keeps clang from defaulting to the host.
_c_common="-target ${TARGET} -fPIC -D__ANDROID_API__=${ANDROID_API} -O2"
export CFLAGS="${_c_common}"
export CPPFLAGS="-D__ANDROID_API__=${ANDROID_API}"
export CXXFLAGS="${_c_common}"
export LDFLAGS="-fuse-ld=lld -Wl,--build-id=sha1"

# Toolchain first so `clang`, `ar`, `ranlib`, ... resolve to the NDK copies.
case ":${PATH}:" in
    *":${TOOLCHAIN}/bin:"*) : ;;
    *) export PATH="${TOOLCHAIN}/bin:${PATH}" ;;
esac

unset _ndk_env_sdk _ndk_env_sdk_posix _ndk_env_pick _ndk_env_arch _c_common

android_abi_host() { "${CC}" --target="${ANDROID_API}" -dumpmachine; }

if [ "${NDK_ENV_QUIET:-0}" != "1" ]; then
    printf 'ndk-env: NDK        = %s\n' "${NDK}"
    printf 'ndk-env: ABI/API    = %s / android-%s\n' "${ANDROID_ABI}" "${ANDROID_API}"
    printf 'ndk-env: TARGET     = %s\n' "${TARGET}"
    printf 'ndk-env: CC         = %s\n' "${CC}"
    printf 'ndk-env: clang      = %s\n' "$("${CC}" --version 2>/dev/null | head -n 1)"
fi
