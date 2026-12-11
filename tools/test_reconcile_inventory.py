import io
import tempfile
import unittest
from pathlib import Path

import audit_pages
import reconcile_inventory as gen
from test_audit_pages import node, xml


def evidence(contents, scope="settings", ev_id="REA-1", viewport=1):
    analysis = audit_pages.analyze_xml(xml(contents), 100, 100, "studio.scillarium.ottnavigator")
    return {"ev_id": ev_id, "section": "player", "page_id": "buffer", "scope": scope, "viewport": viewport,
            "screen": {"width": 100, "height": 100}, "xml": ev_id + ".xml", "png": ev_id + ".png",
            "target_present": True, **analysis}


def audit(captures):
    settings = [c for c in captures if c["scope"] == "settings"]
    return {"session_id": "synthetic-unit-fixture", "apk": {"sha256": audit_pages.OFFICIAL_SHA256, "package": "studio.scillarium.ottnavigator"},
            "captures": captures, "pages": [{"scope": "settings", "section": "player", "page_id": "buffer", "viewport_count": len(settings),
                                            "groups_lower_bound": max(c["measurements"]["interaction_groups"] for c in settings),
                                            "groups_upper_bound": sum(c["measurements"]["interaction_groups"] for c in settings)}] if settings else []}


def key(field="a", name="af_mode"):
    return {"field": field, "key": name, "default": "false", "type": "bool", "classification": "PENDIENTE_RECONCILIACION_XML"}


class InventoryReconciliationTest(unittest.TestCase):
    def test_disabled_clickable_menu_header_with_enabled_text_child_is_not_a_feature(self):
        content = node(resource_id="studio.scillarium.ottnavigator:id/menu_item_holder", clickable=True, enabled=False, bounds="[0,0][100,35]",
                       children=node(text="AJUSTES EXTENDIDOS", resource_id="studio.scillarium.ottnavigator:id/bottom_sheet_subtitle_text", enabled=True, bounds="[0,5][100,30]"))
        result = gen.reconcile(audit([evidence(content)]), [], [key()])
        self.assertEqual(result["counts"]["function_control_rows"], 0)
        self.assertEqual(result["counts"]["header_rows"], 1)
        self.assertEqual(result["elements"][0]["category"], "HEADER")
        self.assertFalse(result["elements"][0]["enabled"])
        self.assertEqual(result["functions"], [])

    def test_disabled_holder_does_not_hide_an_independently_interactive_child(self):
        content = node(resource_id="studio.scillarium.ottnavigator:id/menu_item_holder", clickable=True, enabled=False,
                       children=node(text="Section", resource_id="studio.scillarium.ottnavigator:id/bottom_sheet_subtitle_text", enabled=True, bounds="[0,0][100,20]")
                       + node(text="Child action", resource_id="app:id/action", clickable=True, enabled=True, bounds="[0,30][100,60]"))
        result = gen.reconcile(audit([evidence(content)]), [], [key()])
        self.assertTrue(any(r["label"] == "Child action" and r["enabled"] for r in result["elements"]))
        self.assertEqual(result["counts"]["header_rows"], 0)

    def test_field_value_is_observed_and_not_part_of_identity_or_default(self):
        def field(value):
            return node(resource_id="app:id/provider_edit_server", clickable=True, bounds="[0,0][100,50]",
                        children=node(text="API version", resource_id="app:id/field_title", bounds="[0,0][90,20]")
                        + node(text=value, resource_id="app:id/field_value", bounds="[0,20][90,40]"))
        first = evidence(field("v2"))
        second = evidence(field("v1"), ev_id="REA-2", viewport=2)
        result = gen.reconcile(audit([first, second]), [], [key()])
        self.assertEqual(result["counts"]["function_control_rows"], 1)
        row = result["elements"][0]
        self.assertEqual(row["default"], "UNKNOWN")
        self.assertEqual([(v["ev_id"], v["value"]) for v in row["value_observed"]], [("REA-1", "v2"), ("REA-2", "v1")])

    def test_full_screen_click_catcher_and_disabled_heading_are_not_features(self):
        content = node(clickable=True, children=node(text="Sección", resource_id="app:id/heading", enabled=False, bounds="[0,0][90,10]")
                       + node(text="Audio", resource_id="app:id/audio", clickable=True, bounds="[0,20][90,40]")
                       + node(text="Vídeo", resource_id="app:id/video", clickable=True, bounds="[0,50][90,70]"))
        result = gen.reconcile(audit([evidence(content)]), [], [key()])
        self.assertEqual(result["counts"]["function_control_rows"], 2)
        self.assertEqual(len(result["functions"]), 2)
        self.assertEqual(sum(r["category"] == "CONTAINER" for r in result["elements"]), 1)
        self.assertEqual(next(r["category"] for r in result["elements"] if r["label"] == "Sección" and r["category"] != "CONTAINER"), "TEXT")

    def test_checked_state_is_observed_value_never_factory_default(self):
        content = node(clickable=True, bounds="[0,0][100,40]", children=
                       node(text="AFR", resource_id="android:id/title", bounds="[0,0][70,30]") +
                       node(resource_id="android:id/checkbox", checkable=True, checked=False, bounds="[75,0][95,30]"))
        result = gen.reconcile(audit([evidence(content)]), [], [key()])
        rows = [r for r in result["elements"] if r["category"] == "CONTROL"]
        self.assertEqual(len(rows), 1)
        self.assertEqual(rows[0]["value_observed"][0]["value"], False)
        self.assertEqual(rows[0]["default"], "UNKNOWN")
        self.assertEqual(rows[0]["effect"], "UNKNOWN")

    def test_text_match_is_static_label_evidence_not_a_key_mapping(self):
        capture = evidence(node(text="AFR", resource_id="app:id/afr", clickable=True, bounds="[0,0][90,30]"))
        labels = [{"resource_id": "0x7f000001", "resource_name": "af_mode", "default_text": "AFR", "es_text": "AFR", "origin": "STATIC"},
                  {"resource_id": "0x7f000002", "resource_name": "duplicate_label", "default_text": "AFR", "es_text": "", "origin": "STATIC"}]
        result = gen.reconcile(audit([capture]), labels, [key()])
        row = result["elements"][0]
        self.assertEqual(row["provenance"], "RUNTIME+STATIC")
        self.assertEqual(len(row["static_label_matches"]), 3)
        self.assertEqual(row["key_classification"], "SIN_CLAVE")
        self.assertEqual(result["keys"][0]["classification"], "INTERNA")
        self.assertEqual(result["counts"]["keys_with_proven_control_mapping"], 0)

    def test_setup_and_headers_do_not_create_inventory_rows(self):
        capture = evidence(node(text="Setup", clickable=True), scope="setup")
        result = gen.reconcile(audit([capture]), [], [key()])
        self.assertEqual(result["counts"]["settings_pages"], 0)
        self.assertEqual(result["functions"], [])
        self.assertEqual(result["gate"], "OPEN")

    def test_menu_review_is_separate_and_propagates_to_same_identity_after_scroll(self):
        first = evidence(node(text="Audio", resource_id="app:id/audio", clickable=True, bounds="[0,0][90,30]"))
        second = evidence(node(text="Audio", resource_id="app:id/audio", clickable=True, bounds="[0,40][90,70]"), ev_id="REA-2", viewport=2)
        review = {"classifications": [{"ev_id": "REA-1", "node_path": "/hierarchy/node[1]", "category": "MENU", "reason": "Navegación observada al submenú Audio"}]}
        result = gen.reconcile(audit([first, second]), [], [key()], review)
        self.assertEqual(result["counts"]["function_control_rows"], 0)
        self.assertEqual(result["counts"]["menu_navigation_rows"], 1)
        self.assertEqual(len(result["functions"]), 1)
        self.assertEqual(len(result["elements"][0]["all_evidence"]), 2)

    def test_review_cannot_promote_disabled_heading_into_feature(self):
        capture = evidence(node(text="Audio", resource_id="app:id/heading", enabled=False))
        review = {"classifications": [{"ev_id": "REA-1", "node_path": "/hierarchy/node[1]", "category": "CONTROL", "reason": "Unsupported promotion"}]}
        with self.assertRaisesRegex(ValueError, "noninteractive heading"):
            gen.reconcile(audit([capture]), [], [key()], review)

    def test_registry_counts_are_real_without_forcing_275(self):
        result = gen.reconcile(audit([evidence(node(text="Audio", clickable=True))]), [], [key("a", "one"), key("b", "two"), key("c", "two")])
        self.assertEqual(result["counts"]["registry_entries"], 3)
        self.assertEqual(result["counts"]["distinct_keys"], 2)
        with self.assertRaisesRegex(ValueError, "Duplicate registry"):
            gen.reconcile(audit([]), [], [key("a"), key("a")])

    def test_generated_presence_test_checks_child_label_as_well_as_clickable_row(self):
        capture = evidence(node(clickable=True, bounds="[0,0][100,30]", children=node(text="Audio", resource_id="android:id/title", bounds="[0,0][80,30]")))
        source = audit([capture])
        result = gen.reconcile(source, [], [key()])
        suite = audit_pages.inventory_suite(source, result)
        self.assertEqual(suite.countTestCases(), 1)
        self.assertTrue(unittest.TextTestRunner(stream=io.StringIO()).run(suite).wasSuccessful())
        result["functions"][0]["evidence"]["supporting_nodes"][0]["assertions"]["text"] = "Wrong label"
        suite = audit_pages.inventory_suite(source, result)
        self.assertFalse(unittest.TextTestRunner(stream=io.StringIO()).run(suite).wasSuccessful())

    def test_reports_preserve_unknown_defaults_effects_and_do_not_modify_source_files(self):
        result = gen.reconcile(audit([evidence(node(text="Audio", resource_id="app:id/audio", clickable=True, bounds="[0,0][90,30]"))]), [], [key()])
        with tempfile.TemporaryDirectory() as folder:
            gen.write_reports(result, folder, {"keys": "fixture"})
            inventory = (Path(folder) / "FEATURE_INVENTORY.md").read_text(encoding="utf-8")
            self.assertIn("Valor observado no garantiza default", inventory)
            self.assertIn("PRESENTE_SIN_PROBAR", inventory)
            self.assertIn("FeatureInventoryTest", inventory)
            self.assertNotIn("VERIFICADO", inventory)
            self.assertEqual(len(list(Path(folder).iterdir())), 4)


if __name__ == "__main__":
    unittest.main(verbosity=2)
