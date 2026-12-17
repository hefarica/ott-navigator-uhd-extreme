/*
 * Trivial NDK "hello world" shared library.
 *
 * Its only purpose is to prove that the NDK clang toolchain on this host can
 * produce a loadable Android .so for a given ABI. It contains no application
 * logic and is NOT linked into :app (the app module has no externalNativeBuild).
 *
 * Built by app/port/native/build-helloworld.ps1 for arm64-v8a and x86_64.
 */

#include <stddef.h>

int hello_world_add(int a, int b) {
    return a + b;
}

const char* hello_world_abi(void) {
#if defined(__aarch64__)
    return "arm64-v8a";
#elif defined(__x86_64__)
    return "x86_64";
#elif defined(__arm__)
    return "armeabi-v7a";
#elif defined(__i386__)
    return "x86";
#else
    return "unknown";
#endif
}

/* Exported so `llvm-nm -D` can show a stable symbol per ABI. */
int hello_world_marker = 42;
