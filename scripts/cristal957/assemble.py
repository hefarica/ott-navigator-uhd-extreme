"""Combine the prepared Cristal application engines with the complete 9.5.7 Android release."""
from pathlib import Path
import gzip
import argparse, copy, hashlib, json, os, re, subprocess, sys, zipfile
from prepare import BOOK
from reader_abi import verify_transport
HERE=Path(__file__).resolve().parent
APP="com.hfrc.ottnavigator.cristal957"
def check_conf(ok,why):
    if not ok: raise ValueError(why)

def assemble(work,release,out,dna):
    contract=dna.read_bytes()
    check_conf(hashlib.sha256(contract).hexdigest()=="488fef17f3030a8898ac0fe4c0d6897afce46c5ed34e9a47c3ed122f4efe6493","TOMA input")
    out.mkdir(exist_ok=False)
    sys.path.insert(0,str(work/"scripts/vpp/cristal"))
    import verify,control
    record=json.loads((work/"inputs.json").read_bytes())
    player=work/"player/aligned.apk"
    check_conf(record["workbook"]==BOOK and record["prior"]==verify.BASE_SHA256 and
               record["payloadSha256"]==control.payload_digest(player),"unverified inputs")
    sdk=Path(os.environ["ANDROID_HOME"])
    tools=sdk/"build-tools/36.0.0"
    ext=".exe" if os.name=="nt" else ""
    info=subprocess.check_output([tools/("aapt2"+ext),"dump","badging",release]).decode("utf8")
    for s in ("name='"+APP+"'","versionCode='90511'","versionName='9.5.7'","Cristal 9.5.7",
              "leanback-launchable-activity", "armeabi-v7a","arm64-v8a","x86_64"):
        check_conf(s in info,s)
    check_conf("application-debuggable" not in info and "uses-split" not in info,"release required")
    lib=sdk/"cmdline-tools/latest/lib/external"
    jars=sorted(p for p in lib.rglob("*.jar") if p.name.startswith(("dexlib2-","guava-","failureaccess-","jsr305-")))
    subprocess.run(["java","-Xmx1g","-cp",os.pathsep.join(map(str,jars)),HERE/"Link.java",player,release,out],check=True)
    raw=out/"raw.apk"
    changes={p.name:p.read_bytes() for p in out.glob("classes*.dex")}
    with zipfile.ZipFile(release) as source,zipfile.ZipFile(player) as pinned,zipfile.ZipFile(raw,"x") as z:
        for i in range(3):
            n=f"assets/lab-{i}.json"
            changes[n]=pinned.read(n)
        z.writestr("assets/lab-3.json",contract,compress_type=zipfile.ZIP_DEFLATED)
        z.writestr("assets/toma-backup.gz",gzip.compress(contract,mtime=0))
        for info in source.infolist():
            n=info.filename
            if verify.SIGNATURE.fullmatch(n) or n.startswith("assets/dexopt/"):
                continue
            entry=copy.copy(info)
            entry.extra=b""
            z.writestr(entry,changes.pop(n) if n in changes else source.read(n))
        for n,data in changes.items():
            check_conf(n.endswith(".dex"),"missing LAB")
            z.writestr(n,data,compress_type=zipfile.ZIP_DEFLATED)
    aligned=out/"aligned.apk"
    subprocess.run([tools/("zipalign"+ext),"-P","16","4",raw,aligned],check=True)
    subprocess.run([tools/("zipalign"+ext),"-c","-P","16","4",aligned],check=True)
    classes=set()
    with zipfile.ZipFile(aligned) as apk,zipfile.ZipFile(player) as prior:
        check_conf(apk.read("assets/lab-3.json")==contract and gzip.decompress(apk.read("assets/toma-backup.gz"))==contract,"TOMA backup")
        overlay=apk.read("assets/contours.json")
        overlay_sha=hashlib.sha256(overlay).hexdigest()
        check_conf(overlay_sha=="0f37b7cbd01d78003959729e7458e00b0d840c4d7c56631a6b3ebdb30cb11ddb","contour seal")
        doc=json.loads(overlay)
        check_conf(doc["baseSha256"]==hashlib.sha256(contract).hexdigest() and
                   [p["id"] for p in doc["profiles"]]==["P"+str(i/2).removesuffix(".0") for i in range(12)],
                   "contour profile mapping")
        record.update(contourSha256=overlay_sha)
        dexes=[apk.read(n) for n in apk.namelist() if n.endswith(".dex")]
        master=apk.read("assets/quality-master.json")
        ref=HERE.parents[1]/"app/src/test/resources/quality-master.json"
        check_conf(json.loads(master)==json.loads(ref.read_bytes()),"different decision catalog")
        record.update(apeMaster=json.loads(master)["integrity"]["self_sha256"])
        # APE is local. Do not remove the user's independent optional assistant.
        check_conf(not any(b"/ape/ott/brain/advice" in d for d in dexes),"unexpected APE endpoint")
        for token in (b"api.telegram.org",b"getUpdates",b"chat_id",b"lab-feedback",b"/chat/completions",
                      b"Activar consultas de calidad al LLM",b"Enviar avisos por Telegram"):
            check_conf(any(token in d for d in dexes),"missing assistant feature "+str(token))
        for mark in (b"ape_advice_digest",b"ape_video_frozen",b"ape.brain.facts/1",
                     b"BUFFERING_STALL",b"grain_live_execution_verified",b"uniform float uContour",b"contour_delta",b"contour-sdr-v1",
                     b"cristal-live-silence",b"contour_draws",b"grain_design_class",
                     b"grain_track_verdict",overlay_sha.encode()):
            check_conf(any(mark in d for d in dexes),"missing packaged component "+str(mark))
        check_conf(apk.testzip() is None and len(apk.namelist())==len(set(apk.namelist())),"invalid ZIP")
        for n in apk.namelist():
            if re.fullmatch("classes[0-9]*[.]dex",n):
                entries=verify.descriptors(apk.read(n))
                check_conf(not entries.intersection(classes),"duplicate classes")
                classes.update(entries)
        names=sorted(x.decode() for x in classes if x.startswith(verify.ROOT))
        old=set()
        for n in prior.namelist():
            if n.endswith(".dex"):
                old.update(c for c in verify.descriptors(prior.read(n)) if c.startswith(verify.ROOT))
        # Release uses a different D8 synthetic layout. Compare all source definitions,
        # including generated R names, except the debug-only broadcast receiver.
        receiver={verify.ROOT+b"debug/DebugCommandReceiver"+suffix for suffix in (b";",b"$Companion;")}
        generated={c for c in old-classes if b"$$ExternalSynthetic" in c}
        missing=old-classes-generated-receiver
        check_conf(not missing and all(b"$$ExternalSynthetic" in c for c in generated) and receiver.issubset(old) and not receiver.intersection(classes),
                   "source definition drift "+str(sorted(missing)[:4]))
        record.update(omittedDebugClasses=len(receiver),regeneratedHelpers=len(generated))
    verify_transport(aligned)
    record.update(applicationId=APP, versionName="9.5.7",versionCode=90511,media3="1.11.1",
                  unsignedSha256=hashlib.sha256(aligned.read_bytes()).hexdigest(),deviceTested=False,
                  finalPayload=control.payload_digest(aligned),classes=len(classes),appClasses=len(names))
    (out/"result.json").write_text(json.dumps(record,indent=2),encoding="utf8")
    print("validated",len(classes),len(names),record["finalPayload"])

if __name__=="__main__":
    ap=argparse.ArgumentParser()
    for k in ("work","release","out","dna"):
        ap.add_argument("--"+k,type=Path,required=True)
    assemble(**vars(ap.parse_args()))
