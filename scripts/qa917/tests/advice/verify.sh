#!/usr/bin/env bash
set -euo pipefail
: "${JSON_JAR:?org.json JVM jar}"
tests="$(cd "$(dirname "$0")" && pwd)"
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options -cp "$JSON_JAR" -d "$out" "$tests"/../../src/VisualAdvice.java "$tests"/*.java
java -cp "$out:$JSON_JAR" cristal.krystal.AdviceChecks
