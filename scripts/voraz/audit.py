"""Offline audit of the Android package and every TOMA leaf. No credentials, host or device."""
import argparse, gzip, json, re, zipfile, xml.etree.ElementTree as ET
from pathlib import Path
from catalog import IDS, MIN, TARGET, VOLUME, PIN, DNA, check, sha
from build import NEW, OLD

def audit(base, apk, decoded):
    check(sha(base.read_bytes())==PIN,"baseline")
    with zipfile.ZipFile(base) as source, zipfile.ZipFile(apk) as candidate:
        raw=candidate.read('assets/lab-3.json')
        prior=source.read('assets/lab-3.json')
        check(sha(prior)==DNA and gzip.decompress(candidate.read('assets/toma-backup.gz'))==raw,"backup")
        old=json.loads(prior)
        d=json.loads(raw)
        contour=json.loads(source.read("assets/contours.json"))
        contour["baseSha256"]=sha(raw)
        check(json.loads(candidate.read("assets/contours.json"))==contour,"visual delta")
        for name in ["classes.dex","classes2.dex","classes3.dex"]:
            check(candidate.read(name)==source.read(name),name)
        check(sha(raw).encode() in candidate.read("classes4.dex") and
              sha(raw).encode() in candidate.read("classes6.dex"),"consumers")
    check(list(d["profiles"])==IDS,"order")
    n=old["_meta"]["network_pressure"]
    check(n=={k:v for k,v in d["_meta"]["network_pressure"].items() if k!="burst"},"ladder")
    check(n["down_hold_s"]==12 and n["max_sockets_per_host"]==4 and n["ts_force_serial"],"pressure")
    n["burst"]=dict(schema="cristal.voraz/1",level=5,parallel=4,prefetch_mul=6,abr_up_margin=0,
        change_variant=False,refill_s=6,sample_ms=1000,steady_margin=.25,stop_at_target=True,
        until_target_only=True,serial_ts=True,write_parallel=1)
    for i,key in enumerate(IDS):
        row=old["profiles"][key]
        goal=TARGET[i]
        b=row["buffer_policy"]
        e=b["effective"]
        check((goal,2*goal,MIN[i]*1000,1500,3000)==(e["target_s"]*6,e["max_ms"]*.006,e["min_ms"],
            b["policy"]["startup_ms"],b["policy"]["resume_ms"]),key)
        check(abs(row["source_truth"]["declared_bitrate_mbps"]*goal/8-VOLUME[i])<1e-6,"volume")
        # Complete structural equality below rejects any other field change.
        for value,paths in [
          (goal,["buffer_policy.effective.target_s","buffer_policy.policy.cap_s","buffer_policy.declared.target_s",
                 "settings.bufferTargetSec","settings.bufferEffectiveSec","prefetch_config.buffer_target_seconds"]),
          (goal*1000,["buffer_policy.effective.target_ms","settings.buffer_total_ms"]),
          (goal*2,["buffer_policy.declared.max_sec","settings.bufferMaxSec","hlsjs.maxMaxBufferLength"]),
          (goal*2000,["buffer_policy.effective.max_ms","buffer_policy.effective.exo_max_ms"])]:
            for path in paths:
                node=row
                *pieces,last=path.split(".")
                for k in pieces:node=node[k]
                check(last in node,path)
                node[last]=value
        check(row==d["profiles"][key],key)
        print(key,"PASS",goal,2*goal,MIN[i],VOLUME[i])
    check(d==old,"unintended changes")
    manifest=ET.parse(decoded/"AndroidManifest.xml").getroot()
    a="{http://schemas.android.com/apk/res/android}"
    check(manifest.get("package")==NEW and OLD not in ET.tostring(manifest,encoding='unicode'),"id")
    check(any(k.get(a+"name")=="android.intent.category.LEANBACK_LAUNCHER" for k in manifest.iter("category")),"tv")
    check(all(o.get(a+"authorities","").startswith(NEW+".") for o in manifest.iter("provider")),"providers")
    label=ET.parse(decoded/"res/values/strings.xml").find('.//string[@name="app_name"]').text
    check(label=="Cristal x6 QA" and re.search(r'(?m)^\s*versionCode: 90512\s*$',(decoded/"apktool.yml").read_text()),"version")
    print("PASS",NEW,90512,label,"LEANBACK")
    print("PASS SHA-256",sha(apk.read_bytes()))
    print("PASS DNA",sha(raw))
    print("PASS baseline, 12 full paths, N0-N5, visual settings, backup, providers and package")
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for key in ("baseline","candidate","decoded"):p.add_argument(key,type=Path)
    args=p.parse_args()
    audit(args.baseline,args.candidate,args.decoded)
