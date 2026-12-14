"""Build and verify an unsigned Cristal candidate from the exact 9.5.6 backup."""
import argparse
import copy
import hashlib
import json
import os
from pathlib import Path
import subprocess
import zipfile

import shader
import verify
import control

HERE = Path(__file__).resolve().parent
REPO = HERE.parents[2]
PACKAGE = Path("com/hfrc/ottnavigator/uhdextreme/uhd/vpp")
KOTLIN = REPO / "app/build/tmp/kotlin-classes/baseDebug"
CORE = REPO / "core/uhd/build/classes/kotlin/main"
PREFIXES = ("AmvecmProbe", "Mqf", "Cadence", "PlaybackCadence", "ChannelReference",
            "CrystalPolicy", "Signal", "Trial", "VppDecision", "VppMode", "VppQualityEngine")


def run(*args):
    subprocess.run([str(arg) for arg in args], check=True)


def artifact(group, name, version, ext):
    home = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle"))
    cache = home / "caches/modules-2/files-2.1" / group / name / version
    files = list(cache.glob(f"*/{name}-{version}.{ext}"))
    if len(files) != 1:
        raise ValueError(f"Expected one cached {name} {version} in {cache}")
    return files[0]


def bridge(out, sdk, tools, jars):
    android = sdk / "platforms/android-36/android.jar"
    deps = [CORE, artifact("org.jetbrains.kotlin", "kotlin-stdlib", "2.1.20", "jar")]
    deps.extend(jar for jar in jars if jar.name.startswith(("guava-", "failureaccess-")))
    for name in ("media3-common", "media3-exoplayer"):
        jar = out / (name + ".jar")
        with zipfile.ZipFile(artifact("androidx.media3", name, "1.8.1", "aar")) as aar:
            jar.write_bytes(aar.read("classes.jar"))
        deps.append(jar)

    classes = out / "classes"
    classes.mkdir()
    cp = os.pathsep.join(map(str, [android, KOTLIN, *deps]))
    run("javac", "--release", "8", "-proc:none", "-encoding", "UTF-8", "-classpath", cp,
        "-d", classes, HERE / "ChannelBridge.java", HERE / "SourceCadence.java")
    bundle = out / "vpp.jar"
    with zipfile.ZipFile(bundle, "w") as jar:
        for path in sorted(classes.rglob("*.class")):
            jar.write(path, path.relative_to(classes).as_posix())
        for prefix in PREFIXES:
            files = sorted((KOTLIN / PACKAGE).glob(prefix + "*.class"))
            if not files:
                raise ValueError(f"Missing {prefix} classes. Compile :app:compileBaseDebugKotlin first.")
            for path in files:
                jar.write(path, path.relative_to(KOTLIN).as_posix())

    dex = out / "dex"
    dex.mkdir()
    # Call the SDK's D8 entry point directly to avoid cmd.exe quoting and length limits.
    classpath = [arg for jar in deps for arg in ("--classpath", jar)]
    run("java", "-cp", tools / "lib/d8.jar", "com.android.tools.r8.D8", "--min-api", "23",
        "--lib", android, *classpath, "--output", dex, bundle)
    if sorted(p.name for p in dex.glob("*.dex")) != ["classes.dex"]:
        raise ValueError("Expected a single VPP DEX")
    (dex / "classes.dex").rename(out / verify.ADDED)


def package(previous, out, tools):
    raw = out / "unsigned.apk"
    aligned = out / "aligned.apk"
    with zipfile.ZipFile(previous) as base, zipfile.ZipFile(raw, "w") as target:
        for item in base.infolist():
            name = item.filename
            if verify.SIGNATURE.fullmatch(name):
                continue
            data = (out / name).read_bytes() if name in verify.MUTABLE else base.read(item)
            entry = copy.copy(item)
            entry.extra = b""  # Regenerate alignment after the two code changes.
            target.writestr(entry, data)
        extra = copy.copy(base.getinfo("classes13.dex"))
        extra.filename, extra.extra = verify.ADDED, b""
        target.writestr(extra, (out / verify.ADDED).read_bytes())
    align = tools / ("zipalign.exe" if os.name == "nt" else "zipalign")
    run(align, "-P", "16", "-f", "4", raw, aligned)
    run(align, "-c", "-P", "16", "4", aligned)
    result = verify.verify(previous, aligned)
    if set(result["changedDex"]) != verify.MUTABLE:
        raise ValueError("Incomplete integration")
    print(json.dumps(dict(result, unsigned=str(aligned))))


def build(previous, out, sdk, workbook, backup):
    control.require_stage(workbook, previous, backup, "Preparar")
    if hashlib.sha256(previous.read_bytes()).hexdigest() != verify.BASE_SHA256:
        raise ValueError("Expected the exact 9.5.6 backup")
    out.mkdir(mode=0o700, parents=True, exist_ok=True)
    if any(out.iterdir()):
        raise ValueError("Choose an empty output directory")
    tools = sdk / "build-tools/36.0.0"
    lib = sdk / "cmdline-tools/latest/lib/external"
    jars = sorted(p for p in lib.rglob("*.jar") if
                  p.name.startswith(("dexlib2-", "guava-", "failureaccess-", "jsr305-")))
    integrate = ["java", "-Dfile.encoding=UTF-8", "-cp", os.pathsep.join(map(str, jars)),
                 HERE / "Integrate.java", previous, out]
    run(*integrate)
    (out / "candidate.glsl").write_bytes(shader.adapt((out / "fragment.glsl").read_bytes()))
    run(*integrate, "apply")
    bridge(out, sdk, tools, jars)
    package(previous, out, tools)
    run("java", "-Dfile.encoding=UTF-8", "-cp", os.pathsep.join(map(str, jars)),
        HERE / "Audit.java", previous, out / "aligned.apk")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for key in ("previous", "out", "sdk", "workbook", "backup"):
        parser.add_argument("--" + key, type=Path, required=True)
    args = parser.parse_args()
    build(args.previous.resolve(), args.out.resolve(), args.sdk.resolve(),
          args.workbook.resolve(), args.backup.resolve())
