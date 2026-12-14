"""Validate the reviewed 9.5.6 configuration and generate the isolated F6 catalog.

The exported record arrays are projections. No headers, URLs or provider settings are copied.
"""
import argparse
from collections import Counter
import hashlib
import json
import math
from pathlib import Path
import re
from zipfile import ZipFile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
CONFIG = HERE / "Configuracion-Cristal-9.5.6.json"
JAVA = HERE / "f6/RefreshCatalog.java"


def require(value, message):
    if not value:
        raise ValueError(message)


def distinct(pairs):
    require(len(dict(pairs)) == len(pairs), "duplicate JSON property")
    return dict(pairs)


def invalid(_):
    raise ValueError("non-finite value")


def finite(token):
    val = float(token)
    require(math.isfinite(val), "number outside range")
    return val


def parse(data):
    return json.loads(data, object_pairs_hook=distinct, parse_constant=invalid, parse_float=finite)


def count(value, totals):
    if isinstance(value, dict):
        for child in value.values():
            count(child, totals)
    elif isinstance(value, list):
        totals["arrays"] += 1
        for child in value:
            count(child, totals)
    else:
        totals["values"] += 1


def extract(apk):
    """Build the same whitelisted projection on a private backup and on a signed candidate."""
    labs, profiles, files = [], [], []
    with ZipFile(apk) as z:
        entries = [p for p in z.namelist() if p.endswith(".json")]
        require(len(entries) == len(set(entries)), "duplicate JSON assets")
        for name in sorted(entries):
            data = z.read(name)
            obj = parse(data)
            totals = dict(arrays=0, values=0)
            count(obj, totals)
            digest = hashlib.sha256(data).hexdigest()
            files.append(dict(path=name, sha256=digest, **totals))
            if not re.fullmatch(r"assets/lab-[012]\.json", name):
                continue
            lab = int(name[-6])
            labs.append(dict(lab=lab, asset=name, version=obj["_meta"]["version"],
                             originalSourceValues=obj["_meta"].get("source_values"), **totals))
            for key, p in sorted(obj["profiles"].items()):
                s, b, c = p["settings"], p["buffer_policy"], p.get("crystal", {})
                q, scale = p["source_truth"], p["output_scale"]
                require(key == p["id"], "profile mismatch")
                require(q["measured"] is False, "new measurement needs a separate review")
                profiles.append(dict(lab=lab, id=key, input=scale["real_source_px"], canvas=scale["canvas_px"],
                    declaredFps=q["declared_fps"], settingFps=s.get("fps"), measured=False,
                    targetMs=b["effective"]["target_ms"], effectiveSec=s["bufferEffectiveSec"],
                    requestedSec=s["bufferTargetSec"], bufferSec=s["bufferSeconds"],
                    startupMs=b["policy"]["startup_ms"], resumeMs=b["policy"]["resume_ms"],
                    phaseMilli=c.get("phaseMilli"), sharpnessMilli=c.get("sharpnessMilli"),
                    stableFrames=c.get("stableFrames"), readMs=c.get("readMs"), warmReadMs=c.get("warmReadMs")))
    return dict(labs=labs, profiles=profiles, files=files)


def keyed(rows, key):
    by = {r[key]: r for r in rows}
    require(len(by) == len(rows), "duplicate " + key)
    return by


def validate(cfg):
    require(cfg["schema"] == 1 and all(isinstance(v, list) for k,v in cfg.items() if k != "schema"),
            "collections must be arrays")
    settings = keyed(cfg["settings"], "id")
    menu = keyed(cfg["player"], "position")
    require(len(settings) == 39 and set(menu) == set(range(1,48)), "incomplete catalog")
    require(set(keyed(cfg["criteria"], "id")) == set(range(1,61)), "balance coverage")
    require(Counter(x["kind"] for x in menu.values()) ==
            dict(TOGGLE=2, CHOICE=2, UNKNOWN=32, NAV=6, INFO=5), "unexpected menu change")
    for key, s in settings.items():
        require(isinstance(s["values"], list) and isinstance(s["default"], str), "setting type")
        if s["kind"] == "TOGGLE":
            require(s["values"] == ["true","false"], "Boolean storage is text")
        if s["kind"] in ("TOGGLE", "CHOICE"):
            require(s["default"] in s["values"] and len(set(s["values"])) == len(s["values"]), "choice")
        require(s["playerRows"] == [i for i, r in menu.items() if r["key"] == key], "reverse link")
    for row in menu.values():
        key = row["key"]
        if key is not None:
            require(key in settings and all(row[k] == settings[key][k] for k in ("default","values","kind")),
                    "menu or storage mismatch")
        else:
            require(row["kind"] in ("NAV","UNKNOWN"), "unbound active setting")
    require(settings["operating_rate"]["default"] == "false", "operating_rate must stay off")
    require([s["id"] for s in cfg["policies"]] == ["OFF","EXACT","MULTIPLE","SCALE","FIXED"], "policies")
    require([x["id"] for x in cfg["bindings"]] == ["MASTER","POLICY","TWINS","WIDTH","HEIGHT","FIXED","EXCLUDE"],
            "settings contract")
    require(cfg["bindings"][0]["name"] == menu[28]["key"] == "auto_frame_rate", "wrong master")
    keyed(cfg["bindings"], "name")
    require([s["default"] for s in cfg["bindings"]][:3] == [settings["auto_frame_rate"]["default"],"MULTIPLE","true"],
            "invalid initial selection")
    require([x["id"] for x in cfg["more"]] == ["resolution","twins","exclude","modes"], "submenus")
    require([x["position"] for x in cfg["player"]] == list(range(1,48)), "player row moved")
    require([r["position"] for r in cfg["actions"]] == [28,29,30], "wrong row")
    require({p["lab"] for p in cfg["labs"]} == {0,1,2} and len(cfg["profiles"]) == 36, "labs")
    keys = [("P%d" % i) + suffix for i in range(6) for suffix in ("", ".5")]
    groups = {}
    for lab in range(3):
        source = keyed([p for p in cfg["profiles"] if p["lab"] == lab],"id")
        require(set(source) == set(keys), "missing profile")
        for key, p in source.items():
            require(p["measured"] is False and p["settingFps"] in (None, p["declaredFps"]), "invalid FPS source")
            require(p["targetMs"] == p["effectiveSec"]*1000 and 0 < p["startupMs"] <= p["targetMs"]
                    and 0 < p["resumeMs"] <= p["targetMs"], "buffer units or bounds")
            for parameter, minimum, maximum in (("phaseMilli",0,500),("sharpnessMilli",160,300),
                    ("stableFrames",120,480),("readMs",4500,6500),("warmReadMs",6500,10000)):
                if lab == 1:
                    require(type(p[parameter]) == int and minimum <= p[parameter] <= maximum, parameter)
                else:
                    require(p[parameter] is None, "unexpected crystal override")
            common = [p[k] for k in ("input","canvas","declaredFps","targetMs","startupMs","resumeMs")]
            require(groups.setdefault(key,common) == common, "labs diverge at " + key)
    require(len(keyed(cfg["files"], "path")) == 6, "unexpected asset count")
    require(len(cfg["evidence"]) == 1 and cfg["evidence"][0]["lab1"] ==
            keyed(cfg["files"],"path")["assets/lab-1.json"]["sha256"], "PDF asset differs")
    require(len(keyed(cfg["parity"],"id")) >= 12, "missing OTT options")
    require(all(0 < r["numerator"] and 0 < r["denominator"] for r in cfg["rates"]), "rate")
    require([r["numerator"] for r in cfg["rates"] if r["required"]] == [24000,25,50,60000], "F6 rates")
    sources = keyed(cfg["sources"],"id")
    require(all(p["source"] in sources for p in cfg["parity"]), "missing source")
    return cfg


def compare_code(cfg, source):
    # Check the public catalog contracts, not a particular device's preferences.
    text = (source/"settings/SettingsCatalog.kt").read_text(encoding="utf-8")
    entries = re.findall(r'\bid\s*=\s*(?:"([^"]+)"|SettingsGate\.([A-Z_0-9]+)),\s*label\s*=\s*"([^"]+)",'
                         r'\s*section\s*=\s*\w+,\s*kind\s*=\s*SettingKind\.(\w+),', text)
    expected = [(s["id"],s["label"],s["kind"]) for s in cfg["settings"]]
    require([(a or b.lower(),label,kind) for a,b,label,kind in entries] == expected,"Kotlin SettingsCatalog")
    ui = (source/"ui/ReproductorCatalog.kt").read_text(encoding="utf-8")
    rows = re.findall(r'ReproductorRow\(\s*"([^"]+)",\s*ReproductorRowKind\.(\w+)'
                      r'(?:,\s*(?:subpage\s*=\s*)?"([^"]+)")?',ui)
    require(rows == [(r["label"], r["kind"], r["target"] or r["key"] or "") for r in cfg["player"]],
            "Kotlin ReproductorCatalog")


def java_text(cfg):
    def emit(strings):
        return ", ".join(json.dumps(t,ensure_ascii=False) for t in strings)
    def group(name, items):
        return '    static final String[] ' + name + ' = {' + emit(items) + '};\n'
    out = """package com.hfrc.ottnavigator.uhdextreme.uhd.vpp;

// Generated by arrays.py from Configuracion-Cristal-9.5.6.json. Never a source of live fps.
final class RefreshCatalog {
    private RefreshCatalog() {}
"""
    out += group("KEYS", [r["name"] for r in cfg["bindings"]])
    out += group("POLICIES", [r["id"] for r in cfg["policies"]])
    out += group("LABELS", [r["label"] for r in cfg["policies"]])
    out += group("DEFAULTS", [r["default"] for r in cfg["bindings"]])
    out += group("ROWS", [cfg["player"][r["position"]-1]["label"] for r in cfg["actions"]])
    out += group("OPTIONS", [r["label"] for r in cfg["more"]])
    out += '    static final int[] ROW_IDS = {' + ', '.join(str(r["position"]) for r in cfg["actions"]) + '};\n'
    return out + "}\n"


def check_book(cfg, workbook):
    import control
    def string(x):
        return str(int(x)) if type(x) == float and x.is_integer() else str(x)
    sheets = control.read_workbook(workbook, {"Perfiles","Criterios","Preferencias","Reproductor","OriginalAFR"})
    for sheet, rows, fields in [
        ("Criterios", cfg["criteria"], {"B":"id","D":"name","E":"status"}),
        ("Preferencias",cfg["settings"],{"B":"id","E":"default"}),
        ("Reproductor", cfg["player"],{"B":"position","D":"label","E":"kind"}),
        ("OriginalAFR",cfg["parity"],{"B":"id","C":"option","F":"lab"})]:
        for n, row in enumerate(rows, 7):
            for col, field in fields.items():
                require(string(sheets[sheet][col+str(n)]) == string(row[field]), sheet+" "+col+str(n))
    for n, row in enumerate(sorted(cfg["profiles"],key=lambda r:([1,2,0].index(r["lab"]), r["id"])),7):
        for col, k in (("C","id"),("E","input"),("F","canvas"),("G","declaredFps"),("H","targetMs"),
                       ("I","startupMs"),("J","resumeMs")):
            val = row[k]
            if type(val) == list: val = "×".join(map(str,val))
            require(string(sheets["Perfiles"][col+str(n)]) == string(val),"Perfiles "+col+str(n))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk",type=Path,action="append",default=[])
    parser.add_argument("--workbook",type=Path)
    parser.add_argument("--source",type=Path,default=ROOT/"app/src/main/kotlin/com/hfrc/ottnavigator/uhdextreme")
    parser.add_argument("--generate",action="store_true")
    args = parser.parse_args()
    config = validate(parse(CONFIG.read_bytes()))
    compare_code(config,args.source)
    if args.generate:
        JAVA.write_bytes(java_text(config).encode("utf-8"))
    require(JAVA.read_text(encoding="utf-8")==java_text(config),"stale Java catalog")
    if args.workbook:
        check_book(config,args.workbook)
    for apk in args.apk:
        for key, rows in extract(apk).items():
            require(config[key]==rows, "unexpected change to "+key)
    print("Aligned: 39 settings, 47 player rows, 3 labs, 36 profiles, 60 criteria. APKs checked:", len(args.apk))
