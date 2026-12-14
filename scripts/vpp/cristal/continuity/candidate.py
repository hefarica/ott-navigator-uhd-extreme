"""Private build only. Never signs, installs, or changes any device configuration."""
from pathlib import Path
import argparse
import copy
import hashlib
import json
import os
import sys
import zipfile

HERE=Path(__file__).resolve().parent
sys.path.insert(0,str(HERE.parent))
import profiles
import control
import verify
import arrays
import ledger
from build import run, artifact
from verify import check

DEX="classes13.dex"
CERT="1935b44070faa3a59386ebe3c83aeedf5b834d4b0bd4bed0c256439adc08faf2"
PACKAGE="com.hfrc.ottnavigator.uhdextreme"
ROOT=PACKAGE+".playback"


def stubs(root):
    """Only javac sees these declarations. Patch.java resolves calls against actual production DEX."""
    root.mkdir()
    def declare(namespace,cls,source):
        path=root/(cls+".java")
        path.write_text("package "+namespace+";\n"+source, encoding="utf-8")
        return path
    methods=[]
    for type_, keys in [
        ("boolean","Active Released LiveStream ReturnPending RenderedFirstFrame HasPlayed"),
        ("String","ErrorMessage CurrentUrl"),
        ("long","ReturnEpoch PlaybackGeneration ServiceWaitUntil"),
        ("android.content.Context","Context"),("android.os.Handler","MainHandler"),
        ("LiveEdgeClock","EdgeClock"), (ROOT+".net.SingleConnectionLimiter","ConnectionLimiter"),
        (PACKAGE+".player.StreamFormat","CurrentFormat")]:
        for name in keys.split():
            methods.append(f"public static native {type_} access$get{name}$p(PlaybackController c);")
    declare(ROOT,"PlaybackController","""public class PlaybackController {
        public native androidx.media3.exoplayer.ExoPlayer getExoPlayer();
        public static native long access$bufferMs(PlaybackController c);
        public static native void access$setPendingRetry$p(PlaybackController c,Runnable r);
        public static native void access$warmReturn(PlaybackController c,String url,long generation,long ticket);
        public static native void access$installReturn(PlaybackController c,String url,long generation,
            com.hfrc.ottnavigator.uhdextreme.playback.net.LiveHandoff h);
        public static native void access$invalidateReturn(PlaybackController c);
        public static native void access$publish(PlaybackController c);
        """+"\n".join(methods)+"}")
    declare(ROOT+".net","LiveHandoff","public class LiveHandoff { public native void close(); }")
    declare(ROOT+".net","SingleConnectionLimiter","public class SingleConnectionLimiter { public native int getActive(); }")
    declare(ROOT,"LiveEdgeClock","public class LiveEdgeClock { public native Long getSubmittedUs(); }")
    declare(ROOT,"LiveCandidate","public class LiveCandidate { public native boolean ready(Long pts); }")
    declare(PACKAGE+".player","StreamFormat","public enum StreamFormat { MPEG_TS }")
    declare(PACKAGE+".net","JsonValue","""public class JsonValue {
        public static class Obj extends JsonValue { public native java.util.Map getFields(); }
        public static class Str extends JsonValue { public native String getValue(); }
        public static class Num extends JsonValue { public native String getRaw(); }
    }""")
    return sorted(root.glob("*.java"))


def compile_dex(out,sdk,tools,stage):
    android=sdk/"platforms/android-36/android.jar"
    deps=[]
    for name in ("media3-common","media3-exoplayer","media3-ui"):
        jar=out/(name+".jar")
        with zipfile.ZipFile(artifact("androidx.media3",name,"1.8.1","aar")) as aar:
            jar.write_bytes(aar.read("classes.jar"))
        deps.append(jar)
    api,classes,dex=out/"api",out/"classes",out/"dex"
    for directory in (api,classes,dex):
        directory.mkdir()
    def compile_to(dest,sources):
        run("javac","--release","8","-proc:none","-encoding","UTF-8","-classpath",
            os.pathsep.join(map(str,[android,*deps])),"-d",dest,*sources)
    compile_to(api,stubs(out/"decl"))
    deps.append(api)
    sources=[HERE/"Continuity.java",HERE/"LiveBridge.java"]
    if stage=="F4":
        sources.extend([HERE/"Pressure.java",HERE/"GpuBridge.java"])
    if stage=="F6":
        sources.extend([HERE/"RefreshHost.java",HERE/"Rates.java",HERE/"XtreamHints.java",HERE/"SignalWindow.java"])

    compile_to(classes,sources)
    run("java","-cp",tools/"lib/d8.jar","com.android.tools.r8.D8","--min-api","23","--lib",android,
        *(i for dep in deps for i in ("--classpath",dep)),"--output",dex,*sorted(classes.rglob("*.class")))
    check(list(dex.glob("*.dex"))==[dex/"classes.dex"],"need exactly one DEX")
    (dex/"classes.dex").rename(out/verify.ADDED)


def inspect(previous,apk,patches,stage="C1"):
    with zipfile.ZipFile(previous) as base, zipfile.ZipFile(apk) as trial:
        before,after=verify.payload(base),verify.payload(trial)
        check(before | {verify.ADDED} == after and verify.ADDED not in before,"unexpected files")
        diff={n for n in before if base.read(n)!=trial.read(n)}
        mutable={DEX,"classes2.dex"} if stage in ("F4","F6") else {DEX}
        check(diff=={*mutable,*patches},"unexpected payload change")
        for name, data in patches.items():
            check(trial.read(name)==data,name)
        for n in mutable:
            check(verify.descriptors(base.read(n))==verify.descriptors(trial.read(n)),"lost original code")
        added=verify.descriptors(trial.read(verify.ADDED))
        allowed=tuple(verify.ROOT+b"playback/"+prefix for prefix in (b"LiveBridge",b"Continuity"))
        if stage=="F4":
            allowed+=(verify.ROOT+b"playback/Pressure",verify.ROOT+b"playback/GpuBridge")
        if stage=="F6":
            allowed+=(verify.ROOT+b"playback/RefreshHost",verify.ROOT+b"playback/XtreamHints",verify.ROOT+b"playback/Rates",verify.ROOT+b"playback/SignalWindow")
        check(all(n.startswith(allowed) for n in added) and all(p+b";" in added for p in allowed if not p.endswith(b"/")),"unexpected classes")
        for n in before:
            if n.endswith(".dex"):
                check(not added.intersection(verify.descriptors(base.read(n))),"duplicate classes")
    return dict(changed=sorted(diff),addedClasses=len(added),payloadSha256=control.payload_digest(apk))


def build(previous,out,sdk,stage,patches):
    out.mkdir(parents=True,exist_ok=False)
    tools=sdk/"build-tools/36.0.0"
    compile_dex(out,sdk,tools,stage)
    lib=sdk/"cmdline-tools/latest/lib/external"
    jars=sorted(p for p in lib.rglob("*.jar") if p.name.startswith(("dexlib2-","guava-","failureaccess-","jsr305-")))
    run("java","-Dfile.encoding=UTF-8","-cp",os.pathsep.join(map(str,jars)),HERE/"Patch.java",previous,out,stage)
    raw,aligned=out/"unsigned.apk",out/"aligned.apk"
    with zipfile.ZipFile(previous) as base,zipfile.ZipFile(raw,"x") as z:
        for info in base.infolist():
            n=info.filename
            if verify.SIGNATURE.fullmatch(n):
                continue
            entry=copy.copy(info)
            entry.extra=b""
            z.writestr(entry,(out/n).read_bytes() if n==DEX or (stage in ("F4","F6") and n=="classes2.dex") else patches.get(n,base.read(n)))
        extra=copy.copy(base.getinfo(DEX))
        extra.filename,extra.extra=verify.ADDED,b""
        z.writestr(extra,(out/verify.ADDED).read_bytes())
    align=tools/("zipalign.exe" if os.name=="nt" else "zipalign")
    run(align,"-P","16","4",raw,aligned)
    run(align,"-c","-P","16","4",aligned)
    return aligned


def main():
    ap=argparse.ArgumentParser(description=__doc__)
    for key in ("previous","backup","workbook","sdk","out"):
        ap.add_argument("--"+key,required=True,type=Path)
    ap.add_argument("--stage",choices=("C1","F2","F4","F6"),required=True)
    ap.add_argument("--signed",type=Path)
    a=ap.parse_args()
    control.require_stage(a.workbook,a.previous,a.backup,"Preparar")
    arrays.check_book(arrays.parse(arrays.CONFIG.read_bytes()),a.workbook)
    patches,record=profiles.project(a.previous)
    sheets=control.read_workbook(a.workbook,ledger.SHEETS)
    ledger.validate_plan(sheets,record["profiles"],a.previous.stat().st_size,CERT)
    if a.signed:
        check(a.stage in ("C1","F6"),"F2 and F4 remain lab builds")
        tool=a.sdk/"build-tools/36.0.0"/("apksigner.bat" if os.name=="nt" else "apksigner")
        check(control.signer(tool,a.previous)==control.signer(tool,a.signed)==CERT,"unexpected signer")
        check(control.payload_digest(a.signed)==control.payload_digest(a.out/"aligned.apk"),"signed payload mismatch")
        target=a.signed
        ledger.validate_signed(sheets,a.stage,target.stat().st_size,hashlib.sha256(target.read_bytes()).hexdigest())
    else:
        target=build(a.previous,a.out,a.sdk,a.stage,patches)
    result=inspect(a.previous,target,patches,a.stage)
    result.update(stage=a.stage,deviceTested=False,signed=bool(a.signed),
                  workbookSha256=hashlib.sha256(a.workbook.read_bytes()).hexdigest(),
                  apkSha256=hashlib.sha256(target.read_bytes()).hexdigest())
    (a.out/"report.json").write_text(json.dumps(dict(**result,**record),indent=2),encoding="utf-8")
    print(json.dumps(result))


if __name__=="__main__":
    main()
