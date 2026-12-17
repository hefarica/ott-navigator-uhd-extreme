#!/usr/bin/env bash
set -euo pipefail
# OUT is the already signed candidate directory. No Android device is involved.
: "${AND:?original APK}" "${APKTOOL:?apktool.jar}" "${SIGNER:?apksigner classpath}" "${CP:?dexlib2 classpath}"
out="$(realpath "${1:?build output}")"
cd "$(dirname "$0")/.."
file="$out/Cristal-Voraz-x6-90512-Lab.apk"
java -cp "$SIGNER" com.android.apksigner.ApkSignerTool verify --verbose --print-certs "$file"
java -cp "$CP" tooling/Links.java "$file"
work="$(mktemp -d "$out/verification-XXXXXXXX")"
java -jar "$APKTOOL" d -s -p "$work/framework" -o "$work/decoded" "$file"
python3 -B audit.py "$AND" "$file" "$work/decoded"
mkdir "$work/jvm"
java -m jdk.compiler/com.sun.tools.javac.Main -d "$work/jvm" "$out/derived/Catalog.java" \
    src/{Control,Segments,Serial,Raw,Store}.java pruebas/*.java
for run in 1 2 3
do
    timeout 60 java -Xmx32m -cp "$work/jvm" cristal.voraz.Bench | tee "$work/banco-$run.log"
done
timeout 120 java -Xmx32m -cp "$work/jvm" cristal.voraz.Capacity | tee "$work/capacidad.log"
timeout 50 java -Xmx32m -cp "$work/jvm" cristal.voraz.Loop >"$work/bucle.csv"
printf 'PASS %s\n' "$work"
