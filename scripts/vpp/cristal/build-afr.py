"""Build an isolated Cristal refresh trial or verify a signed trial. Never installs it."""
import argparse
import copy
import json
import os
from pathlib import Path
import subprocess
import zipfile
import zlib

from build import artifact, run
import control
import verify
from verify import check

HERE = Path(__file__).resolve().parent
PLAYER_DEX = "classes13.dex"
SOURCES = ("AfrBridge", "SourceCadence", "AfrPolicy")
EXPECTED = {verify.ROOT + b"uhd/vpp/" + name.encode() + b";" for name in SOURCES}


def audit(previous, candidate, *, signed, sdk=None, payload_sha256=None):
    result = verify.verify(previous, candidate)
    check(result["changedDex"] == [PLAYER_DEX], "only the playback DEX may change")
    with zipfile.ZipFile(candidate) as trial:
        added = verify.descriptors(trial.read(verify.ADDED))
        check(added == EXPECTED, "expected only AfrBridge, SourceCadence and AfrPolicy")
    result["addedClasses"] = result.pop("addedVppClasses")
    result["payloadSha256"] = control.payload_digest(candidate)
    if payload_sha256 is not None:
        check(result["payloadSha256"] == payload_sha256.lower(), "different payload after signing")
    if signed:
        signer = (control.apksigner() if sdk is None else
                  sdk / "build-tools/36.0.0" / ("apksigner.bat" if os.name == "nt" else "apksigner"))
        cert = control.signer(signer, previous)
        check(control.signer(signer, candidate) == cert, "APK signer changed")
        result["signerV2Sha256"] = cert
    result["signed"] = signed
    return result


def compile_bridge(out, sdk, tools):
    android = sdk / "platforms/android-36/android.jar"
    deps = []
    for name in ("media3-common", "media3-exoplayer"):
        jar = out / (name + ".jar")
        with zipfile.ZipFile(artifact("androidx.media3", name, "1.8.1", "aar")) as aar:
            jar.write_bytes(aar.read("classes.jar"))
        deps.append(jar)
    classes, dex = out / "classes", out / "dex"
    classes.mkdir()
    dex.mkdir()
    cp = os.pathsep.join(map(str, [android, *deps]))
    run("javac", "--release", "8", "-proc:none", "-encoding", "UTF-8", "-classpath", cp,
        "-d", classes, *(HERE / (name + ".java") for name in SOURCES))
    files = sorted(classes.rglob("*.class"))
    check({b"L" + file.relative_to(classes).with_suffix("").as_posix().encode() + b";"
           for file in files} == EXPECTED, "unexpected AFR class files")
    classpath = [arg for dep in deps for arg in ("--classpath", dep)]
    run("java", "-cp", tools / "lib/d8.jar", "com.android.tools.r8.D8", "--min-api", "23",
        "--lib", android, *classpath, "--output", dex, *files)
    check(list(dex.glob("*.dex")) == [dex / "classes.dex"], "expected one AFR DEX")
    (dex / "classes.dex").rename(out / verify.ADDED)


def package(previous, out, tools):
    raw, aligned = out / "unsigned.apk", out / "aligned.apk"
    with zipfile.ZipFile(previous) as base, zipfile.ZipFile(raw, "x") as target:
        for item in base.infolist():
            if verify.SIGNATURE.fullmatch(item.filename):
                continue
            entry = copy.copy(item)
            entry.extra = b""
            data = (out / PLAYER_DEX).read_bytes() if item.filename == PLAYER_DEX else base.read(item)
            target.writestr(entry, data)
        extra = copy.copy(base.getinfo(PLAYER_DEX))
        extra.filename, extra.extra = verify.ADDED, b""
        target.writestr(extra, (out / verify.ADDED).read_bytes())
    align = tools / ("zipalign.exe" if os.name == "nt" else "zipalign")
    run(align, "-P", "16", "4", raw, aligned)
    run(align, "-c", "-P", "16", "4", aligned)
    return aligned


def build(previous, workbook, backup, out, sdk, trace=False):
    control.require_stage(workbook, previous, backup, "Preparar")
    control.require_afr(workbook, "Preparar")
    check(trace, "F1 is observation only. Active refresh requests are deferred to F6.")
    out.mkdir(mode=0o700, parents=True, exist_ok=True)
    check(not any(out.iterdir()), "choose an empty output directory")
    tools = sdk / "build-tools/36.0.0"
    lib = sdk / "cmdline-tools/latest/lib/external"
    jars = sorted(p for p in lib.rglob("*.jar") if
                  p.name.startswith(("dexlib2-", "guava-", "failureaccess-", "jsr305-")))
    run("java", "-Dfile.encoding=UTF-8", "-cp", os.pathsep.join(map(str, jars)),
        HERE / "IntegrateAfr.java", previous, out, *(["trace"] if trace else []))
    check(list(out.glob("*.dex")) == [out / PLAYER_DEX], "expected only the playback DEX")
    compile_bridge(out, sdk, tools)
    candidate = package(previous, out, tools)
    return dict(audit(previous, candidate, signed=False), unsigned=str(candidate))


def main():
    parser = argparse.ArgumentParser(description=__doc__, allow_abbrev=False)
    parser.add_argument("--previous", type=Path, required=True)
    for key in ("workbook", "backup", "out", "sdk", "verify"):
        parser.add_argument("--" + key, type=Path)
    parser.add_argument("--payload-sha256", help="Match the unsigned build digest in --verify mode")
    parser.add_argument("--trace", action="store_true", help="F1 observe only, retain original FPS")
    args = parser.parse_args()
    try:
        if args.verify:
            if args.out or args.backup or args.workbook or args.trace:
                parser.error("--verify does not build or accept build inputs")
            result = audit(args.previous, args.verify, signed=True, sdk=args.sdk,
                           payload_sha256=args.payload_sha256)
        else:
            if args.payload_sha256 or not all((args.workbook, args.backup, args.out, args.sdk)):
                parser.error("building requires --workbook, --backup, --out and --sdk")
            result = build(args.previous.resolve(), args.workbook.resolve(), args.backup.resolve(),
                           args.out.resolve(), args.sdk.resolve(), args.trace)
        print(json.dumps(result))
    except (OSError, ValueError, zipfile.BadZipFile, zlib.error, subprocess.SubprocessError) as exc:
        parser.exit(1, f"Rejected: {exc}\n")


if __name__ == "__main__":
    main()
