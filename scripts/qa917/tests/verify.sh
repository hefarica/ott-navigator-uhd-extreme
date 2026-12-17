#!/usr/bin/env bash
set -euo pipefail
: "${A:?Reference 90511 APK}" "${AND:?Voraz 90512 APK}" "${CP:?baksmali classpath}" "${APKTOOL:?apktool jar}"
v="$(cd "$(dirname "$0")/.." && pwd)"
out="$(realpath "${1:?Directory of compile.py}")"
inputs="$(realpath "${2:?Mesa benchmark workspace}")"
target="$(realpath -m "${3:?New check directory}")"
mkdir "$target"; cd "$target"
export PYTHONDONTWRITEBYTECODE=1 OPENBLAS_NUM_THREADS=1
apk="$out/Cristal-921-APE-90521-Lab.apk"
python3 "$v/benchmark/verify.py" "$apk" "$inputs"
python3 "$v/benchmark/reserva.py"
mkdir jvm
java -m jdk.compiler/com.sun.tools.javac.Main -d jvm "$v"/src/{DeviceCosts,Governor,Scene}.java "$v/tests/Checks.java" "$out/Pins.java"
java -cp jvm cristal.krystal.Checks "$out/qa917/policy.lut"
python3 - <<'PY'
import csv
rows=list(csv.DictReader(open('termica.csv')))
assert sum(int(r['respeta_tope']) for r in rows if int(r['estado'])>=4)==9
mem=[r for r in csv.DictReader(open('reserva.csv')) if r['estado_inicial']=='retorno-memoria' and r['tope_alcanzado']=='1' and r['reserva_ms']=='465']
assert len(mem)==12 and all(r['acepta']=='1' for r in mem)
print('OPEN inherited 465 ms resume under byte limit in 12 profile cases')
PY
