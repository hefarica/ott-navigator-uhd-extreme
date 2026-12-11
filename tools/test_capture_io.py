"""Offline regressions: subprocess.run is replaced; no ADB/device/network is used."""
import contextlib
import io
import json
import runpy
import struct
import subprocess
import sys
import tempfile
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path
from unittest.mock import patch

import rea_capture_io as guards

TOOLS = Path(__file__).resolve().parent
COLLECTOR = TOOLS / "capture_1761.py"
if not COLLECTOR.exists():
    COLLECTOR = TOOLS / "capture_1761.proposed.py"


def fixture_xml(private_value="Sin definir"):
    root = ET.Element("hierarchy", rotation="0")
    wrapper = ET.SubElement(root, "node", {"package": "studio.scillarium.ottnavigator", "bounds": "[0,0][100,100]"})
    ET.SubElement(wrapper, "node", {"package": "studio.scillarium.ottnavigator", "text": "Safe target", "bounds": "[0,0][100,40]", "clickable": "true", "enabled": "true"})
    field = ET.SubElement(wrapper, "node")
    ET.SubElement(field, "node", {"text": "Usuario", "resource-id": "app:id/field_title"})
    ET.SubElement(field, "node", {"text": private_value, "resource-id": "app:id/field_value"})
    return ET.tostring(root, encoding="utf-8")


class CollectorIntegrationOfflineTest(unittest.TestCase):
    def simulate(self, folder, xml_bytes, bad_dump=False, extra_args=None):
        calls = []
        def fake_run(command, **_kwargs):
            self.assertEqual(command[:3], ["FAKE_ADB_NO_DEVICE", "-s", "emulator-5568"])
            args = command[3:]
            calls.append(args)
            if args == ["emu", "avd", "name"]:
                output = b"ott33\nOK\n"
            elif args == ["shell", "getprop", "sys.boot_completed"]:
                output = b"1\n"
            elif args[:3] == ["shell", "uiautomator", "dump"]:
                output = ("ERROR: could not get idle state\n" if bad_dump else "") + "UI hierchary dumped to: " + args[3]
                output = output.encode()
            elif args[:2] == ["exec-out", "cat"]:
                output = xml_bytes
            elif args[:2] == ["shell", "rm"] or args[:2] == ["shell", "input"]:
                output = b""
            elif args == ["exec-out", "screencap", "-p"]:
                output = b"\x89PNG\r\n\x1a\n" + struct.pack(">I", 13) + b"IHDR" + struct.pack(">II", 100, 100)
            else:
                raise AssertionError("Unexpected simulated command")
            return subprocess.CompletedProcess(command, 0, output, b"")
        argv = [str(COLLECTOR), "provider", "menu", "01_case", "--adb", "FAKE_ADB_NO_DEVICE", "--repo", str(folder), "--select-text", "Safe target", *(extra_args or [])]
        try:
            with patch.object(sys, "argv", argv), patch("subprocess.run", side_effect=fake_run), patch("time.sleep"), contextlib.redirect_stdout(io.StringIO()):
                runpy.run_path(str(COLLECTOR), run_name="__main__")
        finally:
            self.calls = calls

    def test_private_pre_action_xml_is_not_persisted_and_no_input_is_sent(self):
        with tempfile.TemporaryDirectory() as folder:
            with self.assertRaisesRegex(ValueError, "Private provider field"):
                self.simulate(folder, fixture_xml("private-fixture-user"))
            self.assertFalse(any(Path(folder).rglob("*.xml")))
            self.assertFalse(any(Path(folder).rglob("*.png")))
            self.assertFalse(any(Path(folder).rglob("manifest.json")))
            self.assertFalse(any(command[:2] == ["shell", "input"] for command in self.calls))

    def test_exit_zero_with_error_dump_stops_before_reading_stale_xml(self):
        with tempfile.TemporaryDirectory() as folder:
            with self.assertRaisesRegex(ValueError, "exact fresh XML path"):
                self.simulate(folder, fixture_xml(), bad_dump=True)
            self.assertFalse(any(command[:2] == ["exec-out", "cat"] for command in self.calls))
            self.assertFalse(any(Path(folder).rglob("*.xml")))

    def test_safe_capture_records_redacted_text_and_nonatomic_pairing(self):
        with tempfile.TemporaryDirectory() as folder:
            self.simulate(folder, fixture_xml(), extra_args=["--text", "private-fixture-input"])
            manifest_path = Path(folder) / "docs/pages/1761/manifest.json"
            raw = manifest_path.read_text(encoding="utf-8")
            self.assertNotIn("private-fixture-input", raw)
            self.assertIn("[TEXT_INPUT_REDACTED]", raw)
            entry = json.loads(raw)["captures"][0]
            self.assertEqual(entry["capture_pairing"]["method"], "fresh_xml_then_screenshot_non_atomic")
            self.assertTrue(entry["selection"]["xml_capture"]["unique_path"])
            self.assertIn("rea_capture_io.py", entry["collector_helpers_sha256"])
            last_dump = max(i for i, command in enumerate(self.calls) if command[:3] == ["shell", "uiautomator", "dump"])
            screenshot = next(i for i, command in enumerate(self.calls) if command == ["exec-out", "screencap", "-p"])
            self.assertLess(last_dump, screenshot)


class ManifestAndPrivacyTest(unittest.TestCase):
    def initial(self):
        return {"schema_version": 1, "session_id": "offline-test", "apk": {"sha256": "fixture"}, "captures": []}

    def test_replace_failure_preserves_previous_manifest_bytes(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "manifest.json"
            initial = self.initial()
            guards.append_manifest_atomic(path, {"ev_id": "first"}, initial)
            previous = path.read_bytes()
            with patch.object(guards.os, "replace", side_effect=OSError("simulated replacement failure")):
                with self.assertRaises(OSError):
                    guards.append_manifest_atomic(path, {"ev_id": "second"}, initial)
            self.assertEqual(path.read_bytes(), previous)
            self.assertEqual([p.name for p in Path(folder).iterdir()], ["manifest.json"])

    def test_existing_append_lock_refuses_second_writer_without_claiming_device_lock(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "manifest.json"
            lock = path.with_name(path.name + ".append.lock")
            lock.write_text("another file writer")
            with self.assertRaises(FileExistsError):
                guards.append_manifest_atomic(path, {"ev_id": "second"}, self.initial())
            self.assertEqual(lock.read_text(), "another file writer")
            self.assertFalse(path.exists())

    def test_duplicate_capture_and_wrong_session_leave_manifest_unchanged(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "manifest.json"
            initial = self.initial()
            guards.append_manifest_atomic(path, {"ev_id": "first"}, initial)
            previous = path.read_bytes()
            with self.assertRaisesRegex(ValueError, "Duplicate ev_id"):
                guards.append_manifest_atomic(path, {"ev_id": "first"}, initial)
            self.assertEqual(path.read_bytes(), previous)
            other_session = {**initial, "session_id": "another-session"}
            with self.assertRaisesRegex(ValueError, "different schema/session/APK"):
                guards.append_manifest_atomic(path, {"ev_id": "second"}, other_session)
            self.assertEqual(path.read_bytes(), previous)

    def test_exclusive_write_preserves_existing_evidence(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "01_case.before.xml"
            guards.write_new(path, b"original evidence")
            with self.assertRaises(FileExistsError):
                guards.write_new(path, b"replacement")
            self.assertEqual(path.read_bytes(), b"original evidence")

    def test_privacy_covers_content_description_and_password_nodes(self):
        for attrs in ({"content-desc": "http://example.test/list?token=private-fixture"}, {"text": "***", "password": "true"}):
            with self.subTest(attributes=list(attrs)):
                tree = ET.Element("hierarchy")
                ET.SubElement(tree, "node", attrs)
                with self.assertRaisesRegex(ValueError, "capture refused"):
                    guards.ensure_privacy(tree)


if __name__ == "__main__":
    unittest.main(verbosity=2)
