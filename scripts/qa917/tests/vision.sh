#!/bin/bash
set -euo pipefail
test -f "$JSON_JAR"
q=$(cd "$(dirname "$0")/.." && pwd)
assets=$(realpath "$1")
out="$2"
mkdir -p "$out"
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options -cp "$JSON_JAR" -d "$out" "$q"/tests/advice/{SystemClock,PlaybackCoach,CoachOptions}.java "$q"/src/{Vision,VisualAdvice,VisualScript,Governor,Scene}.java "$q"/tests/VisionChecks.java "$assets/../Pins.java"
java -cp "$out:$JSON_JAR" cristal.krystal.VisionChecks "$assets"
