import io
import json
import struct
import tempfile
import unittest
import xml.etree.ElementTree as ET
import zlib
from pathlib import Path

import audit_pages as audit


def node(text="", resource_id="", bounds="[0,0][100,100]", clickable=False,
         checkable=False, checked=False, enabled=True, children="", **extra):
    attrs = {"text": text, "resource-id": resource_id, "bounds": bounds,
             "clickable": str(clickable).lower(), "checkable": str(checkable).lower(),
             "checked": str(checked).lower(), "enabled": str(enabled).lower(),
             "class": "android.widget.FrameLayout", "package": "studio.scillarium.ottnavigator", **extra}
    element = ET.Element("node", attrs)
    if children:
        for child in ET.fromstring("<root>" + children + "</root>"):
            element.append(child)
    return ET.tostring(element, encoding="unicode")


def xml(content):
    return ("<?xml version='1.0' encoding='UTF-8'?><hierarchy rotation='0'>" + content + "</hierarchy>").encode()


def png(width=100, height=100):
    def chunk(kind, payload):
        return struct.pack(">I", len(payload)) + kind + payload + struct.pack(">I", zlib.crc32(kind + payload))
    raw = b"".join(b"\x00" + b"\x00\x00\x00" * width for _ in range(height))
    return audit.PNG + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(raw)) + chunk(b"IEND", b"")


class XmlMeasurementTest(unittest.TestCase):
    def analyze(self, contents):
        return audit.analyze_xml(xml(contents), 100, 100, "studio.scillarium.ottnavigator")

    def test_clickable_checkable_same_node_is_one_union_member(self):
        data = self.analyze(node(text="AFR", clickable=True, checkable=True))
        self.assertEqual(data["measurements"]["clickable"], 1)
        self.assertEqual(data["measurements"]["checkable"], 1)
        self.assertEqual(data["measurements"]["clickable_and_checkable"], 1)
        self.assertEqual(data["measurements"]["interactive_union"], 1)

    def test_checkbox_in_clickable_row_does_not_inflate_interaction_group(self):
        checkbox = node(resource_id="android:id/checkbox", bounds="[75,0][95,30]", checkable=True)
        label = node(text="Subtítulos", resource_id="android:id/title", bounds="[0,0][70,30]")
        data = self.analyze(node(clickable=True, children=label + checkbox))
        self.assertEqual(data["measurements"]["interactive_union"], 2)
        self.assertEqual(data["measurements"]["interaction_groups"], 1)
        self.assertEqual(len(data["groups"][0]["members"]), 2)
        self.assertIn("Subtítulos", data["groups"][0]["labels"])

    def test_distinct_labelled_child_action_is_preserved(self):
        data = self.analyze(node(text="Canal", clickable=True,
                                 children=node(text="Favorito", clickable=True, checkable=True)))
        self.assertEqual(data["measurements"]["interaction_groups"], 2)

    def test_outside_zero_area_and_hidden_ancestor_excluded(self):
        data = self.analyze(node(text="outside", bounds="[100,0][150,20]", clickable=True)
                            + node(text="zero", bounds="[1,1][1,9]", checkable=True)
                            + node(children=node(text="hidden-child", clickable=True), **{"visible-to-user": "false"})
                            + node(text="partial", bounds="[-10,0][5,20]", clickable=True, enabled=False))
        self.assertEqual(data["measurements"]["interactive_union"], 1)
        self.assertEqual(data["measurements"]["disabled_interactive"], 1)

    def test_malformed_xml_fails_instead_of_producing_zero_controls(self):
        with self.assertRaises(ET.ParseError):
            audit.analyze_xml(b"<hierarchy><node></hierarchy>", 100, 100, "app")

    def test_entities_are_not_accepted_as_measurements(self):
        with self.assertRaises(ValueError):
            audit.analyze_xml(b'<!DOCTYPE hierarchy [<!ENTITY a "x">]><hierarchy/>', 100, 100, "app")


class ManifestEvidenceTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.base = Path(self.temp.name)
        self.manifest = {"schema_version": 1, "session_id": "unit-fixture-not-runtime",
                         "apk": {"package": "studio.scillarium.ottnavigator", "version_name": "1.7.6.1", "sha256": audit.OFFICIAL_SHA256},
                         "captures": []}

    def tearDown(self):
        self.temp.cleanup()

    def capture(self, viewport, contents):
        stem = f"view-{viewport}"
        payload = xml(contents)
        raster = png()
        (self.base / (stem + ".xml")).write_bytes(payload)
        (self.base / (stem + ".png")).write_bytes(raster)
        self.manifest["captures"].append({"ev_id": stem, "section": "player", "page_id": "buffer", "viewport": viewport,
                                         "captured_at": "2026-12-11T12:00:00Z", "xml": stem + ".xml", "png": stem + ".png",
                                         "xml_sha256": audit.sha256(payload), "png_sha256": audit.sha256(raster),
                                         "screen": {"width": 100, "height": 100}, "scope": "settings",
                                         "xml_capture": {"device_path": f"/sdcard/rea-{viewport}.xml", "unique_path": True,
                                                         "dump_returncode": 0, "dump_stdout": f"UI hierchary dumped to: /sdcard/rea-{viewport}.xml"}})

    def load(self):
        path = self.base / "manifest.json"
        path.write_text(json.dumps(self.manifest), encoding="utf-8")
        return audit.load_audit(path)

    def test_same_control_across_scrolled_viewports_counted_once(self):
        self.capture(1, node(text="Buffer", resource_id="app:id/buffer", bounds="[0,20][100,50]", clickable=True))
        self.capture(2, node(text="Buffer", resource_id="app:id/buffer", bounds="[0,0][100,30]", clickable=True)
                     + node(text="Audio", resource_id="app:id/audio", bounds="[0,40][100,70]", clickable=True))
        result = self.load()
        self.assertEqual(len(result["pages"]), 1)
        self.assertEqual(result["pages"][0]["viewport_count"], 2)
        self.assertEqual(result["pages"][0]["interaction_groups_exact"], 2)
        self.assertEqual(sum(c["measurements"]["interactive_union"] for c in result["captures"]), 3)

    def test_anonymous_controls_across_viewports_remain_indeterminate(self):
        self.capture(1, node(text="Más", clickable=True))
        self.capture(2, node(text="Más", clickable=True))
        page = self.load()["pages"][0]
        self.assertIsNone(page["interaction_groups_exact"])
        self.assertEqual((page["groups_lower_bound"], page["groups_upper_bound"]), (1, 2))

    def test_summary_value_change_does_not_create_a_second_control(self):
        def preference(value):
            return node(clickable=True, children=node(text="Buffer", resource_id="android:id/title", bounds="[0,0][90,20]")
                        + node(text=value, resource_id="android:id/summary", bounds="[0,20][90,40]"))
        self.capture(1, preference("5 s"))
        self.capture(2, preference("10 s"))
        result = self.load()
        self.assertEqual(result["pages"][0]["interaction_groups_exact"], 1)
        self.assertIn("5 s", result["captures"][0]["groups"][0]["labels"])
        self.assertIn("10 s", result["captures"][1]["groups"][0]["labels"])

    def test_repeated_generic_resource_id_and_label_are_ambiguous(self):
        same = node(text="Activar", resource_id="android:id/title", clickable=True)
        self.capture(1, same + same)
        self.capture(2, same)
        page = self.load()["pages"][0]
        self.assertIsNone(page["interaction_groups_exact"])
        self.assertGreaterEqual(page["groups_upper_bound"], 2)

    def test_tampered_xml_rejected_by_hash_before_counting(self):
        self.capture(1, node(text="Original", clickable=True))
        (self.base / "view-1.xml").write_bytes(xml(node(text="Changed", clickable=True)))
        with self.assertRaisesRegex(ValueError, "SHA256 mismatch"):
            self.load()

    def test_png_dimensions_must_match_screen_coordinates(self):
        self.capture(1, node(clickable=True))
        self.manifest["captures"][0]["screen"]["width"] = 99
        with self.assertRaisesRegex(ValueError, "dimensions"):
            self.load()

    def test_settings_without_fresh_dump_receipt_are_rejected(self):
        self.capture(1, node(text="Buffer", clickable=True))
        self.manifest["captures"][0].pop("xml_capture")
        with self.assertRaisesRegex(ValueError, "lacks a fresh XML"):
            self.load()

    def test_exit_zero_plus_error_does_not_validate_a_stale_xml(self):
        self.capture(1, node(text="Old XML remains", clickable=True))
        self.manifest["captures"][0]["xml_capture"]["dump_stdout"] = "ERROR: could not get idle state"
        with self.assertRaisesRegex(ValueError, "did not confirm its exact fresh path"):
            self.load()

    def test_stdout_confirming_different_dump_path_is_rejected(self):
        self.capture(1, node(text="Buffer", clickable=True))
        self.manifest["captures"][0]["xml_capture"]["dump_stdout"] = "UI hierchary dumped to: /sdcard/rea-100.xml"
        with self.assertRaisesRegex(ValueError, "did not confirm its exact fresh path"):
            self.load()

    def test_reusing_device_dump_path_across_captures_is_rejected(self):
        self.capture(1, node(text="Buffer", clickable=True))
        self.capture(2, node(text="Audio", clickable=True))
        self.manifest["captures"][1]["xml_capture"] = dict(self.manifest["captures"][0]["xml_capture"])
        with self.assertRaisesRegex(ValueError, "Reused device XML"):
            self.load()

    def test_empty_capture_set_is_not_a_passing_zero_page_audit(self):
        with self.assertRaisesRegex(ValueError, "Nonempty"):
            self.load()

    def test_other_app_is_rejected_as_settings_evidence(self):
        self.capture(1, node(text="Otra app", clickable=True, package="com.hfrc.ottnavigator.uhdextreme"))
        with self.assertRaisesRegex(ValueError, "does not contain the target app"):
            self.load()

    def test_system_setup_is_preserved_without_becoming_settings(self):
        self.capture(1, node(text="System UI isn't responding", clickable=True, package="android"))
        self.manifest["captures"][0]["scope"] = "setup"
        self.manifest["captures"][0]["target_present"] = True
        result = self.load()
        self.assertFalse(result["captures"][0]["target_present"])
        self.assertEqual(result["captures"][0]["observed_packages"], ["android"])
        self.assertIn("Páginas de ajustes observadas: 0", audit.render_report(result))
        with self.assertRaisesRegex(ValueError, "Empty inventory"):
            audit.inventory_suite(result, {"functions": []})

    def test_one_test_per_inventory_row_presence_not_effect(self):
        self.capture(1, node(text="Buffer", resource_id="app:id/buffer", clickable=True))
        result = self.load()
        row = {"function_id": "BUF-001", "claim_scope": "presence",
               "evidence": {"ev_id": "view-1", "node_path": "/hierarchy/node[1]", "assertions": {"text": "Buffer", "clickable": True}}}
        suite = audit.inventory_suite(result, {"functions": [row]})
        self.assertEqual(suite.countTestCases(), 1)
        self.assertTrue(unittest.TextTestRunner(stream=io.StringIO()).run(suite).wasSuccessful())
        row["claim_scope"] = "functional_effect"
        suite = audit.inventory_suite(result, {"functions": [row]})
        self.assertFalse(unittest.TextTestRunner(stream=io.StringIO()).run(suite).wasSuccessful())

    def test_incidental_setup_cannot_satisfy_a_feature_inventory_row(self):
        self.capture(1, node(text="Buffer", resource_id="app:id/buffer", clickable=True))
        self.manifest["captures"][0]["scope"] = "setup"
        result = self.load()
        row = {"function_id": "BUF-001", "claim_scope": "presence",
               "evidence": {"ev_id": "view-1", "node_path": "/hierarchy/node[1]", "assertions": {"text": "Buffer"}}}
        suite = audit.inventory_suite(result, {"functions": [row]})
        self.assertFalse(unittest.TextTestRunner(stream=io.StringIO()).run(suite).wasSuccessful())


if __name__ == "__main__":
    unittest.main(verbosity=2)
