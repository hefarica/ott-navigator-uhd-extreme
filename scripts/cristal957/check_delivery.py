"""Cross-check one signed release and private acceptance files, without opening any channel."""
import argparse
from collections import Counter
from decimal import Decimal
import gzip
import hashlib
import json
from pathlib import Path
import sys
import zipfile

from prepare import BOOK

CATALOGS = ("APE", "OMEGA", "Fusión", "TOMA")
APP = "com.hfrc.ottnavigator.cristal957"
PREVIOUS = "com.hfrc.ottnavigator.uhdextreme"
TOMA = "488fef17f3030a8898ac0fe4c0d6897afce46c5ed34e9a47c3ed122f4efe6493"
IDS = tuple("P" + str(k) + suffix for k in range(6) for suffix in ("", ".5"))


def require(valid, label):
    if not valid:
        raise ValueError(label)


def paths(value, path=""):
    if isinstance(value, dict):
        for key, child in value.items():
            yield from paths(child, path + "." + key if path else key)
    elif isinstance(value, list):
        if not value:
            yield path + "[]"
        for child in value:
            yield from paths(child, path + "[]")
    else:
        yield path


def row(table, index, columns, expected):
    for col, value in zip(columns, expected, strict=True):
        address = col + str(index)
        require(table.get(address) == value, "inconsistent " + address)


def check_tables(apk, sheets, receipts):
    totals = []
    with zipfile.ZipFile(apk) as package:
        for i, name in enumerate(CATALOGS):
            blob = package.read(f"assets/lab-{i}.json")
            digest = hashlib.sha256(blob).hexdigest()
            if i == 3:
                require(digest == TOMA and gzip.decompress(package.read("assets/toma-backup.gz")) == blob,
                        "embedded TOMA backup")
            row(sheets["Sellos"], 7+i, "BC", (name, digest))
            require(receipts["catalogos"][i] == dict(nombre=name, sha256=digest, perfiles_resueltos=12),
                    "catalog identity")
            profiles = json.loads(blob)["profiles"]
            require(set(profiles) == set(IDS), "profile set")
            totals.append(Counter(path for p in profiles.values() for path in paths(p)))
            for j, key in enumerate(IDS):
                p = profiles[key]
                require(key == p["id"], "profile identity")
                limits = p["buffer_policy"]
                e, policy = limits["effective"], limits["policy"]
                values = (name, key, e["target_s"], policy["startup_ms"], policy["resume_ms"],
                          e["prefetch_segments"], e["parallel_downloads"], *p["output_scale"]["canvas_px"],
                          len(p["image_engine"].get("requested_stages", ())),
                          p.get("crystal", {}).get("stableFrames", "N/D"))
                row(sheets["LAB"], 7+12*i+j, "BCDEFGHIJKL", values)
    fields = sorted(set().union(*totals))
    for r, path in enumerate(fields, 7):
        row(sheets["Campos"], r, "BCDEF", [path] + [counts[path] for counts in totals])
        require(sheets["Campos"].get("G"+str(r)) and sheets["Campos"].get("H"+str(r)), "undocumented path")
    require(not sheets["Campos"].get("B"+str(7+len(fields))) and not sheets["LAB"].get("B55"), "extra rows")
    receipts = receipts.get("antecedente_90507", receipts)
    require(receipts["decision"] == "PENDIENTE" and len(receipts["pasadas"]) == 2, "missing bench status")
    n = 0
    for label, run in zip(("I", "II"), receipts["pasadas"], strict=True):
        require((run["pasada"], run["manual"], run["automatico"]) == (label, "P4", "P5"), "profile transition")
        require(run["cumple_avance"] is False and any(s["posicion_ms"] <= 30000 for s in run["muestras"]),
                "failed playback gate must be disclosed")
        counts = Counter()
        for w in run["ventanas"]:
            g = w["generation"]
            counts[g] += 1
            require(w["dna_sha256"] == TOMA and w["dna_estado"] == "DNA_OK" and w["ts_serial"]
                    and w["parallel_limit"] == 1 and w["window_ms"] >= 10000 and w["window"] == counts[g],
                    "invalid TS receipt")
            fps = {1: "25", 2: "29,97", 3: "50"}[g]
            def number(key, places):
                return Decimal(str(round(w[key], places))) if w.get(key) is not None else "N/D"
            row(sheets["Ventanas"], 7+n, "BCDEFGHIJK",
                (label+" · "+fps, w["window"], w["window_ms"], w["profile"], w["pressure_level"],
                 number("pts_fps", 4), w["window_drops"], w["scheduled_intervals"],
                 number("scheduled_p95_ms", 3), w.get("scheduled_gt30ms", "N/D")))
            n += 1
        require(all(counts[g] >= 3 for g in (1, 2, 3)), "less than three windows")
    require(not sheets["Ventanas"].get("B"+str(7+n)), "extra window")
    return len(fields), n


def check_device(sheets, receipts, digest):
    """Validate the observed Xiaomi run separately from historical emulator diagnostics."""
    require(receipts["versionCode"] == 90508 and receipts["decision"] == "PENDIENTE",
            "live stability is not certified")
    require(receipts["antecedente_90507"]["apk_sha256"] ==
            "0b0aaacf2be148855342619bd31558057014046e5ee5e582c8d0c0e377f81edc", "bench provenance")
    checks = receipts["xiaomi"]["captures"]
    require(len(checks) == 3, "expected two captures before the cut and one after it")
    n = 0
    for label, capture in zip(("A", "B", "C"), checks, strict=True):
        require(capture["apk_sha256"] == digest and capture["package"] == APP and
                capture["versionCode"] == 90508 and capture["user"] == 0 and
                capture["audio"] == [True, True] and capture["continuous"] and
                not capture["overlap_gaps"] and len(capture["app_windows"]) >= 3 and
                len(capture["windows"]) == 3, "unverified device window")
        for w in capture["app_windows"]:
            require(w["dna_sha256"] == TOMA and w["dna_estado"] == "DNA_OK" and
                    w["profile"] == "P4" and w["ts_serial"] and w["parallel_limit"] == 1
                    and w["http_bodies_peak"] == 1 and w["window_ms"] >= 10000, "live TS receipt")
        for j, w in enumerate(capture["windows"], 1):
            require(w["window"] == j and w["states"] == ["PLAYING"] and
                    9900 <= w["duration_ms"] <= 10100 and w["stats_delta"]["audioFrames"] > 0
                    and w["stats_delta"]["decoderDrops"] == 0 and w["drops"] == 0
                    and w["generations"] == [3 if label == "C" else 1], "capture timeline")
            row(sheets["Sesiones"], 16+n, "BCDEFGHIJK",
                ("90508 " + label, j, w["source"][0], w["hwc"][0], round(float(w["panel_hz"][0])),
                 w["intervals"], Decimal(str(w["interval_ms"]["p95"])),
                 Decimal(str(round(w["interval_ms"]["max"], 3))), w["intervals_gt30ms"], w["buffer_ms"]["min"]))
            n += 1
    from datetime import datetime
    spans = []
    changes = []
    for stamp, state, *_ in receipts["xiaomi"]["states"]:
        if not changes or changes[-1][1] != state:
            changes.append((datetime.strptime(stamp, "%H:%M:%S.%f"), state))
    for (a, x), (b, y) in zip(changes[1:], changes[2:]):
        if x == "BUFFERING" and y == "PLAYING":
            spans.append(round((b - a).total_seconds() * 1000))
    require(spans == [17682, 3412, 2272], "missing rebuffer events")
    for i, span in enumerate(spans):
        row(sheets["Sesiones"], 28+i, "F", [span])
    return n


def main(args):
    sys.path.insert(0, str(args.work / "scripts/vpp/cristal"))
    import control
    import verify
    report = json.loads(args.report.read_bytes())
    receipts = json.loads(args.receipts.read_bytes())
    require(report["prior"] == verify.BASE_SHA256 and report["workbook"] == BOOK
            and report["applicationId"] == APP and report["versionCode"] in (90507, 90508) and report["versionName"] == "9.5.7",
            "wrong baseline or build")
    if report["versionCode"] == 90508:
        from reader_abi import verify_transport
        verify_transport(args.apk)
    require(control.payload_digest(args.apk) == report["finalPayload"], "build payload")
    signer = control.signer(control.apksigner(), args.apk)
    require(signer == control.signer(control.apksigner(), args.previous)
            and hashlib.sha256(args.previous.read_bytes()).hexdigest() == verify.BASE_SHA256, "return copy")
    sha = hashlib.sha256(args.apk.read_bytes()).hexdigest()
    require((sha, signer, APP, verify.BASE_SHA256) ==
            (receipts["apk_sha256"], receipts["certificado_v2_sha256"], receipts["paquete"], receipts["respaldo_sha256"]),
            "receipt identity")
    names = {"Entrega", "Sellos", "LAB", "Campos", "Controles", "Fases", "Ventanas", "Banco",
             "Implementado", "Parcial", "Faltante", "Cobertura", "Seleccion", "Transporte"}
    if report["versionCode"] == 90508:
        names.add("Sesiones")
    book = control.read_workbook(args.workbook, names)
    for r, value in enumerate((APP, sha, signer, args.apk.stat().st_size, PREVIOUS, verify.BASE_SHA256, BOOK, TOMA), 8):
        row(book["Entrega"], r, "C", [value])
    fields, windows = check_tables(args.apk, book, receipts)
    live = check_device(book, receipts, sha) if report["versionCode"] == 90508 else 0
    print(f"v2 OK | {sha} | 48 LAB | {fields} paths | {windows} bench | {live} Xiaomi | acceptance PENDING")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    for field in ("work", "previous", "apk", "workbook", "receipts", "report"):
        parser.add_argument("--"+field, type=Path, required=True)
    main(parser.parse_args())
