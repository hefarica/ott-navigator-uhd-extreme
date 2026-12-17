#!/usr/bin/env bash
# Build everything and sign the release APK.
# Requires: a JDK 17, the Android SDK (platform 36 + build-tools), and the Gradle wrapper.
# The wrapper is generated once with:  gradle wrapper --gradle-version 8.11.1
set -euo pipefail
cd "$(dirname "$0")/.."

if [ ! -x ./gradlew ]; then
  echo "gradlew is missing. Install Gradle, then run: gradle wrapper --gradle-version 8.11.1" >&2
  exit 2
fi

./gradlew testDebugUnitTest
./gradlew assembleRelease
mkdir -p dist
find app/build/outputs/apk/release -name '*.apk' -exec cp {} dist/ \;
ls -l dist
