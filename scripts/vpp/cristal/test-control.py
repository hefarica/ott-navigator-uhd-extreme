"""Offline checks of the workbook and trial gates. No Android device or private APK needed."""
from copy import deepcopy
from decimal import Decimal
import hashlib
import json
from pathlib import Path
from subprocess import CompletedProcess
import tempfile
import unittest
from unittest.mock import patch
from xml.etree import ElementTree as ET
import zipfile

import control


def fixture():
    rules = [[str(i), stage, "Control", "Exigencia"] for i, stage in enumerate(control.STAGES)]
    digest = hashlib.sha256('[["M01","Menú","1"]]'.encode()).hexdigest()
    contract = dict(trialId="A1", change="Ganancia VPP", rules=rules,
                    inventory={"Motores": dict(columns=["B", "C", "D"], rows=1, sha256=digest)})
    matrix = {}
    for i, row in enumerate(rules, 7):
        for col, value in zip("BCDEFG", row + ["Cumple", f"Captura {i}"]):
            matrix[f"{col}{i}"] = value
    trial = dict(C7=control.BASE_SHA256, C8="A1", C9="Ganancia VPP", C10=Decimal(1),
                 C11=control.BASE_SHA256)
    criteria = {}
    for i in range(1, 61):
        criteria.update({f"B{i+6}": Decimal(i), f"H{i+6}": "Cumple", f"I{i+6}": f"Medición {i}"})
    raw = json.dumps([[str(i)] for i in range(1, 61)], separators=(",", ":"))
    contract["inventory"]["Criterios"] = dict(columns=["B"], rows=60,
                                             sha256=hashlib.sha256(raw.encode()).hexdigest())
    return dict(Reglas=matrix, Ensayo=trial, Criterios=criteria,
                Motores=dict(B7="M01", C7="Menú", D7=Decimal("1.0"))), contract


class GateTests(unittest.TestCase):
    def test_cannot_repeat_failed_trial_or_approve_unverified_criteria(self):
        sheets, contract = fixture()
        with patch.dict(sheets["Reglas"], F9="Falla"), self.assertRaises(ValueError):
            control.validate(sheets, contract, "Ensayar")
        for row in (7, 35, 66):
            for col, value in (("H", "Falla"), ("H", "Pendiente"), ("I", "")):
                with patch.dict(sheets["Criterios"], {col+str(row): value}), self.assertRaises(ValueError):
                    control.validate(sheets, contract, "Aprobar")

    def test_xml_parts_and_literal_cells(self):
        for name in ("worksheets/sheet1.xml", "/xl/worksheets/sheet1.xml"):
            self.assertEqual(control.part(name), "xl/worksheets/sheet1.xml")
        for name in ("../sheet1.xml", "/tmp/sheet1.xml", "https://invalid.example/x"):
            with self.assertRaises(ValueError):
                control.part(name)
        sheet = ET.fromstring(f'''<worksheet xmlns="{control.MAIN[1:-1]}">
          <sheetData><row r="7"><c r="B7" t="s"><v>0</v></c>
          <c r="C7" t="inlineStr"><is><r><t>Menú</t></r></is></c>
          <c r="D7"><v>1</v></c><c r="E7" t="s"><f>1+1</f><v>0</v></c>
          </row></sheetData></worksheet>''')
        result = control.cells(sheet, ["M01"])
        self.assertEqual(result, dict(B7="M01", C7="Menú", D7=1, E7=None))
        with self.assertRaises(ValueError):
            control.grid(result, "BCDE", 1)

    def test_cumulative_stages(self):
        sheets, contract = fixture()
        for stage in control.STAGES:
            control.validate(sheets, contract, stage)
        sheets["Reglas"]["F9"] = "Pendiente"
        control.validate(sheets, contract, "Ensayar")
        with self.assertRaises(ValueError):
            control.validate(sheets, contract, "Aprobar")
        sheets["Reglas"]["F8"] = "Falla"
        control.validate(sheets, contract, "Preparar")
        with self.assertRaises(ValueError):
            control.validate(sheets, contract, "Ensayar")

    def test_no_edits_omissions_or_placeholders(self):
        sheets, contract = fixture()
        for name, addr, value in (("Motores", "B7", ""), ("Motores", "C7", "Otro"),
                                  ("Motores", "B8", "M02"), ("Reglas", "B8", "0"),
                                  ("Reglas", "B10", "X"), ("Reglas", "E8", "Editada"),
                                  ("Reglas", "F7", None), ("Reglas", "F7", "Omitir"),
                                  ("Reglas", "G7", "Sin evidencia"), ("Reglas", "G7", " "),
                                  ("Ensayo", "C8", "A2"), ("Ensayo", "C9", "Otro cambio"),
                                  ("Ensayo", "C10", 0), ("Ensayo", "C10", "1"), ("Ensayo", "C10", 2)):
            with self.subTest(name=name, addr=addr, value=value), patch.dict(sheets[name], {addr: value}):
                with self.assertRaises(ValueError):
                    control.validate(sheets, contract, "Preparar")

    def test_backup_and_candidate(self):
        with tempfile.TemporaryDirectory() as name:
            root = Path(name)
            previous, backup, candidate = [root / n for n in ("base", "backup", "candidate")]
            previous.write_bytes(b"base")
            backup.write_bytes(b"base")
            candidate.write_bytes(b"candidate")
            with patch.object(control, "HERE", root), patch.object(
                    control, "BASE_SHA256", hashlib.sha256(b"base").hexdigest()):
                sheets, contract = fixture()
                (root / "control.json").write_text(json.dumps(contract))
                with patch.object(control, "read_workbook", return_value=sheets):
                    for path in (previous, backup):
                        with self.assertRaises(ValueError):
                            control.require_stage(None, previous, path, "Preparar")
                    backup.chmod(0o444)
                    try:
                        control.require_stage(None, previous, backup, "Preparar")
                        with self.assertRaises(ValueError):
                            control.require_stage(None, previous, backup, "Ensayar", candidate)
                        sha = hashlib.sha256(b"candidate").hexdigest()
                        sheets["Ensayo"]["C12"] = sha
                        with patch.object(control, "check_candidate") as audit:
                            control.require_stage(None, previous, backup, "Ensayar", candidate)
                            audit.assert_called_once_with(previous, candidate, sha, contract)
                            with self.assertRaises(ValueError):
                                control.require_stage(None, previous, backup, "Aprobar", candidate)
                            with patch.object(control, "REJECTED", {sha}), self.assertRaises(ValueError):
                                control.require_stage(None, previous, backup, "Ensayar", candidate)
                    finally:
                        backup.chmod(0o644)

    def test_payload_pins_content_independently_of_signature_and_order(self):
        with tempfile.TemporaryDirectory() as name:
            path = Path(name) / "candidate"
            def write(entries):
                with zipfile.ZipFile(path, "w") as archive:
                    for key, data in entries:
                        archive.writestr(key, data)
                return control.payload_digest(path)
            digest = write([("z", b"z"), ("a", b"a"), ("META-INF/CERT.SF", b"one")])
            self.assertEqual(digest, write([("a", b"a"), ("z", b"z"), ("META-INF/CERT.RSA", b"two")]))
            self.assertNotEqual(digest, write([("a", b"changed"), ("z", b"z")]))
            self.assertNotEqual(digest, write([("b", b"a"), ("z", b"z")]))

    def test_unsigned_multiple_signers_or_wrong_signer_blocked(self):
        output = ("Verified using v2 scheme (APK Signature Scheme v2): true\n"
                  "Number of signers: 1\nSigner #1 certificate SHA-256 digest: " + "a"*64 + "\n")
        result = CompletedProcess([], 0, output, "")
        with patch.object(control.subprocess, "run", return_value=result) as run:
            self.assertEqual(control.signer("apksigner", Path("test")), "a"*64)
            for code, data in ((1, output), (0, output.replace("true", "false")),
                               (0, output.replace("signers: 1", "signers: 2")), (0, output+output)):
                run.return_value = CompletedProcess([], code, data, "")
                with self.assertRaises(ValueError):
                    control.signer("apksigner", Path("test"))
        valid = dict(candidatePayloadSha256="a"*64)
        info = dict(candidateSha256="b"*64, changedDex=["classes2.dex", "classes13.dex"])
        with patch.object(control, "payload_digest", return_value="a"*64), \
                patch.object(control.verify, "verify", return_value=info), \
                patch.object(control, "apksigner"), patch.object(control, "signer", return_value="same") as cert:
            control.check_candidate(None, None, "b"*64, valid)
            for contract in ({}, {"candidatePayloadSha256": "c"*64}):
                with self.assertRaises(ValueError):
                    control.check_candidate(None, None, "b"*64, contract)
            with patch.dict(info, changedDex=["classes2.dex"]), self.assertRaises(ValueError):
                control.check_candidate(None, None, "b"*64, valid)
            cert.side_effect = ["same", "different"]
            with self.assertRaises(ValueError):
                control.check_candidate(None, None, "b"*64, valid)

    def test_fresh_complete_candidate_report_only(self):
        base = dict(utc="1970-01-01T00:00:01+00:00", apkSha256="a"*64, sourceFps=50,
                    hdr=False, vpp=dict(samples=4, samplesWithGain=3, drawsWithGain=90, bindFailures=0,
                                       run=42, rateOrigin="FORMAT", windowSamplesWithGain=[1, 1, 1],
                                       firstSequence=5, lastSequence=8),
                    overlapping=True, windows=[], observations=[])
        for i in range(1, 4):
            t = i * 10**10
            base["observations"].append(dict(atNs=t, dst=[0, 0, 3840, 2160], hz="50.00"))
            base["windows"].append(dict(
                startNs=t, endNs=t+10**10, intervals=500, over30ms=0,
                intervalMs=dict.fromkeys(("min", "p50", "p95", "max"), 20),
                states=["PLAYING"], source=["1280x720"], codec=["video/avc"], surface=["3840x2160"],
                thermal=["NONE"], run=42, route=["ACTIVE"], countersBracketing={"decoderDrops": 0}))
        control.check_report(base, "a"*64, 0, 2)
        for change in (dict(samples=2), dict(samplesWithGain=2), dict(samplesWithGain=5),
                       dict(windowSamplesWithGain=[1, 2, 0]), dict(windowSamplesWithGain=[2, 1, 1]),
                       dict(lastSequence=9), dict(firstSequence=None),
                       dict(rateOrigin="UNKNOWN"), dict(windowSamplesWithGain=[1, 2]),
                       dict(drawsWithGain=0), dict(bindFailures=1), dict(bindFailures=False), dict(run=43)):
            with self.subTest(change=change), patch.dict(base["vpp"], change), self.assertRaises(ValueError):
                control.check_report(base, "a"*64, 0, 2)
        for change in (dict(route=["NATIVE_DIRECT"]), dict(codec=["video/hevc"]), dict(source=["3840x2160"])):
            data = deepcopy(base)
            for window in data["windows"]:
                window.update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                control.check_report(data, "a"*64, 0, 2)
        for where, change in (("", dict(utc="1970-01-01T00:00:03Z")), ("", dict(utc="1969-12-31T23:59:59Z")),
                              ("", dict(apkSha256="b"*64)), ("", dict(sourceFps=25)),
                              ("", dict(hdr=True)), ("", dict(hdr=None)), ("", dict(vpp={})),
                              ("windows", dict(run=43)),
                              ("", dict(windows=base["windows"][:2])), ("observations", dict(hz=60)),
                              ("windows", dict(intervals=498)), ("windows", dict(states=["BUFFERING"])),
                              ("windows", dict(countersBracketing={"decoderDrops": 1})),
                              ("windows", dict(countersBracketing={})),
                              ("windows", dict(over30ms=1, intervalMs=dict(min=20, p50=20, p95=20, max=40)))):
            data = deepcopy(base)
            (data[where][0] if where else data).update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                control.check_report(data, "a"*64, 0, 2)


if __name__ == "__main__":
    unittest.main()
