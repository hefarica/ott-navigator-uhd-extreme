#!/usr/bin/env bash
# Builds app/port/native/helloworld/jni/hello.c through the MSYS2 -> NDK bridge.
#
#   app/port/native/build-helloworld.sh [abi] [api-level]
#
# Purpose: prove that an MSYS2 bash session on this Windows host can drive the
# NDK toolchain (the same session FFmpeg/mpv `configure` will run in for t19),
# independently of the PowerShell path used by build-helloworld.ps1.
#
# Writes to app/port/native/build/helloworld/msys2/<abi>/libhello.so.

set -eu

abi="${1:-arm64-v8a}"
api="${2:-21}"
here="$(cd "$(dirname "$0")" && pwd)"

# shellcheck source=/dev/null
. "${here}/ndk-env.sh" "${abi}" "${api}"

src="${here}/helloworld/jni/hello.c"
outdir="${here}/build/helloworld/msys2/${abi}"
out="${outdir}/libhello.so"
mkdir -p "${outdir}"
rm -f "${out}"

echo "== compiling ${abi} (api ${api}) with ${CC} =="
"${CC}" "--target=${TARGET}" -shared -fPIC -O2 -o "${out}" "${src}"

if [ ! -f "${out}" ]; then
    echo "FAIL: ${out} was not produced" >&2
    exit 1
fi

echo "== artifact =="
echo "path  : ${out}"
echo "bytes : $(wc -c < "${out}" | tr -d ' ')"
echo "sha256: $(sha256sum "${out}" | awk '{print toupper($1)}')"

hdr="$("${READELF}" -h "${out}")"
machine="$(printf '%s\n' "${hdr}" | sed -n 's/^[[:space:]]*Machine:[[:space:]]*//p' | head -n 1)"
echo "machine: ${machine}"

echo "== dynamic exports =="
"${NM}" -D --defined-only "${out}" | sed 's/^/  /'

case "${abi}" in
    arm64-v8a)    expect='AArch64' ;;
    x86_64)       expect='Advanced Micro Devices X86-64' ;;
    armeabi-v7a)  expect='ARM' ;;
    x86)          expect='Intel 80386' ;;
    *)            expect='' ;;
esac

case "${machine}" in
    *"${expect}"*) echo "OK: ${abi} ELF machine '${machine}' matches '${expect}'" ;;
    *) echo "FAIL: ${abi} ELF machine '${machine}' does not match '${expect}'" >&2; exit 1 ;;
esac

case "$("${NM}" -D --defined-only "${out}")" in
    *hello_world_add*) echo 'OK: hello_world_add exported' ;;
    *) echo 'FAIL: hello_world_add not exported' >&2; exit 1 ;;
esac

echo "OK: msys2->ndk bridge built and verified ${abi}"
