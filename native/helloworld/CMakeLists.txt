# Minimal CMake project used to prove the NDK CMake toolchain + Ninja chain
# and, since the native-packaging task, the per-ABI .so split in :app.
# It is a smoke library, not a player engine; replace it with the real FFmpeg/mpv
# component when that task lands.
#
# Configure with the NDK toolchain file produced by the NDK:
#   cmake -S <this dir> -B build -G Ninja `
#         -DCMAKE_TOOLCHAIN_FILE=<NDK>/build/cmake/android.toolchain.cmake `
#         -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-21
#
# app/port/native/build-helloworld.ps1 -UseCMake does exactly that.

cmake_minimum_required(VERSION 3.22.1)
project(helloworld C)

add_library(hello SHARED jni/hello.c)
set_target_properties(hello PROPERTIES OUTPUT_NAME hello)

# Honest reported toolchain facts, so a build log proves which compiler and
# which ABI the artifact came from.
message(STATUS "hello: CMAKE_C_COMPILER      = ${CMAKE_C_COMPILER}")
message(STATUS "hello: CMAKE_C_COMPILER_ID   = ${CMAKE_C_COMPILER_ID} ${CMAKE_C_COMPILER_VERSION}")
message(STATUS "hello: ANDROID_ABI           = ${ANDROID_ABI}")
message(STATUS "hello: ANDROID_PLATFORM      = ${ANDROID_PLATFORM}")
message(STATUS "hello: CMAKE_GENERATOR       = ${CMAKE_GENERATOR}")
