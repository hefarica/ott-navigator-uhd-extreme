"""Validate the Cristal trial workbook and local evidence. Never signs or installs an APK."""
import argparse
import datetime as dt
from decimal import Decimal, InvalidOperation
import hashlib
import json
import os
from pathlib import Path
import posixpath
import re
import runpy
import shutil
import subprocess
import zipfile
from xml.etree import ElementTree as ET
import zlib

import verify
from verify import BASE_SHA256, check

HERE = Path(__file__).resolve().parent
STAGES = ("Preparar", "Ensayar", "Aprobar")
REJECTED = {
    "f3a90b1e28fadce63940544c0e6cc7c9e41c845357fd69b0e1da5aceb8962b02",
    "5f2686dcf57339375ca7f1d589fdba8a83e2031be379655877cf40aaa0707add",
    "40e2f6dc48eac275f850eed77a7f39fab9369199feed37d1894a3e4f89627429",
}
MAIN = "{http://schemas.openxmlformats.org/spreadsheetml/2006/main}"
REL = "{http://schemas.openxmlformats.org/officeDocument/2006/relationships}"
PKG = "{http://schemas.openxmlformats.org/package/2006/relationships}"


def payload_digest(path):
    """Reviewed digest over entry names and uncompressed bytes, independent of signing."""
    with zipfile.ZipFile(path) as apk:
        entries = [(name, hashlib.sha256(apk.read(name)).hexdigest()) for name in sorted(verify.payload(apk))]
    return hashlib.sha256(json.dumps(entries, separators=(",", ":")).encode()).hexdigest()


def apksigner():
    name = "apksigner.bat" if os.name == "nt" else "apksigner"
    for key in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        if os.environ.get(key):
            root = Path(os.environ[key]) / "build-tools"
            for exe in sorted(root.glob("*/" + name), reverse=True):
                if exe.is_file():
                    return exe
    exe = shutil.which(name)
    check(exe, "apksigner required on PATH or under ANDROID_HOME")
    return Path(exe)


def signer(exe, path):
    result = subprocess.run([exe, "verify", "--verbose", "--print-certs", path.resolve()],
                            capture_output=True, text=True, errors="replace", timeout=60)
    output = result.stdout
    check(result.returncode == 0 and re.search(r"^Verified using v2 scheme [^\n]*: true$", output, re.M),
          "APK Signature Scheme v2 required")
    digests = re.findall(r"^Signer #\d+ certificate SHA-256 digest: ([a-fA-F0-9]{64})$", output, re.M)
    check(len(digests) == 1 and re.search(r"^Number of signers: 1$", output, re.M), "one signer required")
    return digests[0].lower()


def check_candidate(previous, candidate, sha, contract):
    digest = contract.get("candidatePayloadSha256")
    # A new signature must not rehabilitate the previously rejected VPP binary.
    check(digest not in {
        "c9b6fdc9dadc730e4fd02da1e50bf9c701c220f833f013103c5b302493187493",
        "afdf8fdccc948b62211ffe42d1be3e20d67d39f2153cd330c98e4967d30b6bd0",
    }, "rejected VPP payload")
    check(digest and digest == payload_digest(candidate), "unreviewed VPP payload")
    result = verify.verify(previous, candidate)
    check(result["candidateSha256"] == sha and set(result["changedDex"]) == verify.MUTABLE,
          "incomplete VPP integration")
    exe = apksigner()
    check(signer(exe, previous) == signer(exe, candidate), "APK signer changed")


def part(target):
    """Resolve an internal workbook relationship, including Excel's absolute form."""
    path = posixpath.normpath(posixpath.join("xl", target)).removeprefix("/")
    check(path.startswith("xl/") and "\\" not in target and ":" not in target, "external part")
    return path


def rich_text(element):
    # Do not include pronunciation annotations in shared strings.
    return "".join(node.text or "" for node in element.findall(MAIN+"t") +
                   element.findall(MAIN+"r/"+MAIN+"t"))


def cells(sheet, strings):
    """Preserve text and numeric types. Unsupported cells cannot pass as literals."""
    result = {}
    for row in sheet.findall(MAIN+"sheetData/"+MAIN+"row"):
        for cell in row.findall(MAIN+"c"):
            address = cell.attrib["r"]
            check(re.fullmatch("[A-Z]{1,3}[1-9][0-9]*", address) and address not in result,
                  "duplicate or invalid cell")
            kind = cell.get("t", "n")
            raw = cell.findtext(MAIN+"v", "")
            value = None
            if cell.find(MAIN+"f") is None:
                if kind == "s":
                    check(raw.isdecimal() and int(raw) < len(strings), "bad shared string")
                    value = strings[int(raw)]
                elif kind == "inlineStr":
                    value = rich_text(cell.find(MAIN+"is"))
                elif kind == "str":
                    # Literal string cells only. An <f> above excludes cached formula values.
                    value = raw
                elif kind == "n":
                    value = Decimal(raw) if raw else ""
            result[address] = value
    return result


def read_workbook(path, wanted):
    with zipfile.ZipFile(path) as archive:
        names = archive.namelist()
        check(len(names) == len(set(names)) and
              sum(x.file_size for x in archive.infolist()) <= 96 * 1024**2, "invalid XLSX size or parts")

        def xml(name):
            raw = archive.read(name)
            check(b"<!DOCTYPE" not in raw.upper() and b"\0" not in raw, "unsupported XML")
            return ET.fromstring(raw)

        book = xml("xl/workbook.xml")
        rels, strings = {}, []
        for rel in xml("xl/_rels/workbook.xml.rels").findall(PKG+"Relationship"):
            key = rel.attrib["Id"]
            check(key not in rels, "duplicate relationship")
            rels[key] = rel
            if rel.get("Type", "").endswith("/sharedStrings"):
                check(rel.get("TargetMode", "Internal") == "Internal", "external strings")
                strings = [rich_text(x) for x in xml(part(rel.attrib["Target"])).findall(MAIN+"si")]
        result = {}
        for sheet in book.findall(MAIN+"sheets/"+MAIN+"sheet"):
            name = sheet.attrib["name"]
            if name in wanted:
                rel = rels[sheet.attrib[REL+"id"]]
                check(name not in result and rel.get("Type", "").endswith("/worksheet")
                      and rel.get("TargetMode", "Internal") == "Internal", "invalid worksheet")
                result[name] = cells(xml(part(rel.attrib["Target"])), strings)
        check(set(result) == wanted, "missing worksheet")
        return result


def grid(sheet, columns, size):
    """Reject unexpected rows, including attempts to append or skip a control."""
    check(size > 0 and columns and len(columns) == len(set(columns)), "empty or duplicate columns")
    for address, value in sheet.items():
        column, row = re.fullmatch("([A-Z]+)([0-9]+)", address).groups()
        if column in columns and int(row) >= 7 + size:
            check(value == "", "extra rows")
    rows = []
    for n in range(7, 7 + size):
        values = []
        for column in columns:
            addr = f"{column}{n}"
            value = sheet.get(addr)
            if isinstance(value, Decimal) and value.is_finite():
                value = format(value.normalize(), "f")
            check(isinstance(value, str) and value.strip(), "missing literal " + addr)
            values.append(value)
        rows.append(values)
    return rows


def evidence(text):
    if not isinstance(text, str):
        return False
    key = "".join(c for c in text.casefold() if c.isalnum())
    return len(key) >= 5 and key not in {
        "pendiente", "desconocido", "sindato", "sindatos", "sinevidencia", "noaplica",
        "nodisponible", "cumple", "aprobado", "falla", "false", "unknown", "porverificar",
    }


def validate(sheets, contract, stage):
    """Check immutable workbook areas against the reviewed contract, never cached formulas."""
    check(stage in STAGES and contract["inventory"], "invalid stage or inventory")
    rules = contract["rules"]
    check({r[1] for r in rules} == set(STAGES) and len({r[0] for r in rules}) == len(rules),
          "incomplete or duplicate rule IDs")
    matrix = sheets["Reglas"]
    check(grid(matrix, "BCDE", len(rules)) == rules, "missing or altered rules")
    for n, (key, required, _, _) in enumerate(rules, 7):
        state = matrix.get(f"F{n}")
        check(state in ("Cumple", "Falla", "Pendiente"), "invalid state " + key)
        if stage != "Preparar":
            check(state != "Falla", "failed trial " + key)
        if STAGES.index(required) <= STAGES.index(stage):
            check(state == "Cumple" and evidence(matrix.get(f"G{n}")), "unmet rule " + key)
    for name, spec in contract["inventory"].items():
        rows = grid(sheets[name], spec["columns"], spec["rows"])
        data = json.dumps(rows, ensure_ascii=False, separators=(",", ":")).encode()
        check(hashlib.sha256(data).hexdigest() == spec["sha256"], "altered inventory " + name)
    criteria = sheets["Criterios"]
    check(contract["inventory"]["Criterios"]["rows"] == 60, "expected 60 criteria")
    for number in range(1, 61):
        row = number + 6
        check(criteria.get(f"B{row}") == number, "wrong criterion ID")
        result = criteria.get(f"H{row}")
        check(result in ("Pendiente", "Cumple", "Falla"), "unknown result")
        if stage == "Aprobar":
            check(result == "Cumple" and evidence(criteria.get(f"I{row}")),
                  f"criterion {number} not demonstrated")
    trial = sheets["Ensayo"]
    check(trial["C8"] == contract["trialId"] and re.fullmatch(r"[\w.-]{2,64}", trial["C8"]),
          "wrong trial")
    check(trial["C9"] == contract["change"] and evidence(trial["C9"]) and trial["C10"] == 1,
          "one documented change required")
    return trial


def require_afr(workbook, stage):
    """Instrument first. The F1 workbook never authorizes activation of the F6 selector."""
    contract = json.loads((HERE / "control.json").read_bytes())
    sheets = read_workbook(workbook, {"ControlAFR", "Fases"})
    check(stage in ("Preparar", "Ensayar"), "release requires all nine phase receipts")
    for key, sheet in sheets.items():
        spec = contract["inventory"][key]
        rows = grid(sheet, spec["columns"], spec["rows"])
        raw = json.dumps(rows, ensure_ascii=False, separators=(",", ":")).encode()
        check(hashlib.sha256(raw).hexdigest() == spec["sha256"], "altered phase " + key)
    guard = sheets["ControlAFR"]
    check(sheets["Fases"]["F12"] == "Aplazado", "F6 cannot be active in F1")
    check(sheets["Fases"]["F7"] == "En preparación", "F1 is already closed")
    for row in range(7, 10 if stage == "Preparar" else 12):
        check(guard["F"+str(row)] == "Cumple" and evidence(guard.get("G"+str(row))),
              "unmet phase rule R0" + str(row - 6))
    return "F1"


def check_report(report, sha, modified, now):
    stamp = dt.datetime.fromisoformat(report["utc"].replace("Z", "+00:00"))
    check(stamp.utcoffset() == dt.timedelta(0) and modified <= stamp.timestamp() <= now,
          "stale or future R3 report")
    check(report["apkSha256"].lower() == sha and report["sourceFps"] == 50,
          "expected candidate and measured 50 fps source")
    summary = runpy.run_path(str(HERE.parent / "compare-live.py"))["summary"](report)
    check(summary["route"] == "ACTIVE" and summary["source"] in ("1280x720", "1920x1080")
          and summary["codec"] == "video/avc" and report.get("hdr") is False,
          "requires active 720p or 1080p SDR AVC")
    vpp = report.get("vpp") or {}
    gains = vpp.get("windowSamplesWithGain")
    check(vpp.get("rateOrigin") in ("FORMAT", "PTS") and isinstance(gains, list) and len(gains) == 3
          and all(type(n) is int and n > 0 for n in gains) and sum(gains) == vpp.get("samplesWithGain"),
          "VPP gain measurements required in all windows")
    check(all(type(vpp.get(key)) is int for key in ("run", "samples", "samplesWithGain",
                                                     "drawsWithGain", "bindFailures"))
          and 3 <= vpp["samplesWithGain"] <= vpp["samples"] and vpp["drawsWithGain"] > 0
          and vpp["bindFailures"] == 0 and all(type(w.get("run")) is int and w["run"] == vpp["run"]
                                               for w in report["windows"]),
          "missing or inactive VPP evidence for this run")
    first, last = vpp.get("firstSequence"), vpp.get("lastSequence")
    check(type(first) is int and type(last) is int and first > 0 and last-first+1 == vpp["samples"],
          "missing VPP samples")
    check(summary["layerHz"] == 50 and summary["decoderDropsBracketingByWindow"] == [0, 0, 0]
          and summary["over30ms"] == 0 and all(499 <= w["intervals"] <= 501 for w in report["windows"]),
          "failed 50 Hz cadence or decoder drops")


def require_stage(workbook, previous, backup, stage, candidate=None, report=None):
    """Raise ValueError on incomplete evidence. Passing Preparar does not release a build."""
    try:
        contract = json.loads((HERE / "control.json").read_bytes())
        sheets = read_workbook(workbook, {"Reglas", "Ensayo", *contract["inventory"]})
        trial = validate(sheets, contract, stage)
        check(previous.is_file() and backup.is_file() and not previous.samefile(backup)
              and backup.stat().st_mode & 0o222 == 0, "separate read-only backup required")
        for path, addr in ((previous, "C7"), (backup, "C11")):
            check(hashlib.sha256(path.read_bytes()).hexdigest() == trial[addr].lower() == BASE_SHA256,
                  "wrong baseline or backup " + addr)
        if "Preferencias" in contract["inventory"]:
            import arrays
            config = arrays.validate(arrays.parse(arrays.CONFIG.read_bytes()))
            normalized = arrays.CONFIG.read_text(encoding="utf-8").encode("utf-8")
            check(hashlib.sha256(normalized).hexdigest() == contract["configSha256"], "unreviewed JSON")
            check(arrays.JAVA.read_text(encoding="utf-8") == arrays.java_text(config), "stale Android catalog")
            arrays.check_book(config, workbook)
            for key, rows in arrays.extract(previous).items():
                check(config[key] == rows, "unexpected settings in APK " + key)
        sha = None
        if stage != "Preparar":
            check(candidate is not None and candidate.is_file(), "candidate required")
            sha = hashlib.sha256(candidate.read_bytes()).hexdigest()
            check(sha not in REJECTED and sha != BASE_SHA256 and sha == trial["C12"].lower(),
                  "rejected or mismatched candidate")
            check_candidate(previous, candidate, sha, contract)
        if stage == "Aprobar":
            check(report is not None and report.is_file(), "R3 report required")
            check_report(json.loads(report.read_bytes()), sha, candidate.stat().st_mtime,
                         dt.datetime.now(dt.timezone.utc).timestamp())
        return dict(stage=stage, trialId=trial["C8"], baseSha256=BASE_SHA256, candidateSha256=sha)
    except (OSError, KeyError, TypeError, IndexError, AttributeError, InvalidOperation, ET.ParseError,
            OverflowError, zipfile.BadZipFile, zlib.error, subprocess.SubprocessError, RuntimeError) as exc:
        raise ValueError("invalid workbook, APK or R3 evidence") from exc


def main():
    parser = argparse.ArgumentParser(description=__doc__, allow_abbrev=False)
    parser.add_argument("stage", choices=STAGES)
    for key in ("workbook", "previous", "backup", "candidate", "report"):
        parser.add_argument("--" + key, type=Path, required=key in ("workbook", "previous", "backup"))
    try:
        print(json.dumps(require_stage(**vars(parser.parse_args()))))
    except ValueError as exc:
        parser.exit(1, f"Rejected: {exc}\n")


if __name__ == "__main__":
    main()
