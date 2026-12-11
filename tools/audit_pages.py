#!/usr/bin/env python3
"""Reproducible UIAutomator evidence measurements. No Android/device mutations."""
from __future__ import annotations

import argparse
import csv
import hashlib
import json
import re
import struct
import sys
import unittest
import xml.etree.ElementTree as ET
from collections import Counter, defaultdict
from pathlib import Path

OFFICIAL_SHA256 = "407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570"
BOUNDS = re.compile(r"^\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]$")
PNG = b"\x89PNG\r\n\x1a\n"
TITLE_RESOURCE_NAMES = {"title", "preference_title", "text1", "field_title", "bottom_sheet_item_text"}
VALUE_RESOURCE_NAMES = {"summary", "value", "subtitle", "text2", "field_value"}
DESCRIPTION_RESOURCE_NAMES = {"bottom_sheet_item_description"}


def sha256(data):
    return hashlib.sha256(data).hexdigest()


def unique(items):
    return list(dict.fromkeys(x for x in items if x))


def visible_bounds(value, width, height):
    match = BOUNDS.fullmatch(value or "")
    if not match:
        return False
    left, top, right, bottom = map(int, match.groups())
    return min(right, width) > max(left, 0) and min(bottom, height) > max(top, 0)


def analyze_xml(data, width, height, package):
    """Counts raw nodes exactly, then separately groups a row's unlabelled checkbox."""
    if b"<!DOCTYPE" in data.upper() or b"<!ENTITY" in data.upper():
        raise ValueError("DTD/entities are not UIAutomator evidence")
    root = ET.fromstring(data)
    if root.tag != "hierarchy":
        raise ValueError("Expected UIAutomator <hierarchy>")
    nodes = []

    def visit(element, path, parent, ancestors_visible):
        attrs = element.attrib
        declared_visible = ancestors_visible and attrs.get("visible-to-user", "true") != "false"
        node = {"node_path": path, "parent": parent,
                "text": attrs.get("text", ""), "content_desc": attrs.get("content-desc", ""),
                "resource_id": attrs.get("resource-id", ""), "class": attrs.get("class", ""),
                "package": attrs.get("package", ""), "bounds": attrs.get("bounds", ""),
                "clickable": attrs.get("clickable") == "true",
                "checkable": attrs.get("checkable") == "true",
                "checked": attrs.get("checked") == "true",
                "enabled": attrs.get("enabled") == "true",
                "visible": declared_visible and visible_bounds(attrs.get("bounds"), width, height)}
        index = len(nodes)
        nodes.append(node)
        for child_index, child in enumerate(element):
            if child.tag == "node":
                visit(child, f"{path}/node[{child_index + 1}]", index, declared_visible)

    for index, child in enumerate(root):
        if child.tag == "node":
            visit(child, f"/hierarchy/node[{index + 1}]", None, True)
    interactive = [i for i, node in enumerate(nodes)
                   if node["visible"] and (node["clickable"] or node["checkable"])]
    interactive_set = set(interactive)
    members = {i: [i] for i in interactive}
    # This normalization is exposed separately from exact raw-node measurements.
    # One clickable row + one nested unlabelled checkbox represents one interaction
    # group. Distinct labelled child actions and rows with multiple checkboxes stay separate.
    for child in interactive:
        n = nodes[child]
        if not n["checkable"] or n["text"] or n["content_desc"]:
            continue
        parent = n["parent"]
        while parent is not None and parent not in interactive_set:
            parent = nodes[parent]["parent"]
        if parent is None or not nodes[parent]["clickable"]:
            continue
        descendants = [i for i in interactive
                       if nodes[i]["node_path"].startswith(nodes[parent]["node_path"] + "/")]
        if descendants == [child]:
            members[parent].append(child)
            members.pop(child, None)

    groups = []
    for anchor, member_indices in members.items():
        prefix = nodes[anchor]["node_path"] + "/"
        subtree = [n for n in nodes if n["visible"] and
                   (n["node_path"] == nodes[anchor]["node_path"] or n["node_path"].startswith(prefix))]
        labels = unique(value for n in subtree for value in (n["text"], n["content_desc"]))
        ids = unique(n["resource_id"] for n in subtree)
        title_nodes = [n for n in subtree if n["resource_id"].rsplit("/", 1)[-1] in TITLE_RESOURCE_NAMES
                       and (n["text"] or n["content_desc"])]
        stable_label_nodes = title_nodes or [n for n in subtree if n["resource_id"].rsplit("/", 1)[-1] not in VALUE_RESOURCE_NAMES | DESCRIPTION_RESOURCE_NAMES]
        identity_labels = unique(value for n in stable_label_nodes for value in (n["text"], n["content_desc"]))
        identity = json.dumps([ids, identity_labels, nodes[anchor]["class"]], ensure_ascii=False, separators=(",", ":"))
        groups.append({"anchor": nodes[anchor]["node_path"], "members": [nodes[i]["node_path"] for i in member_indices],
                       "labels": labels, "identity_labels": identity_labels, "resource_ids": ids, "identity": identity,
                       "strong_identity": bool(ids and identity_labels),
                       "normalization": "clickable_row_with_unlabelled_checkbox" if len(member_indices) > 1 else "node"})
    duplicates = Counter(g["identity"] for g in groups)
    for group in groups:
        group["ambiguous_in_viewport"] = duplicates[group["identity"]] > 1
        group["strong_identity"] &= not group["ambiguous_in_viewport"]
    visible = [n for n in nodes if n["visible"]]
    measurements = {
        "nodes": len(nodes), "visible_nodes": len(visible),
        "clickable": sum(n["clickable"] for n in visible),
        "checkable": sum(n["checkable"] for n in visible),
        "clickable_and_checkable": sum(n["clickable"] and n["checkable"] for n in visible),
        "interactive_union": len(interactive), "interaction_groups": len(groups),
        "app_interactive_union": sum(n["package"] == package for n in visible if n["clickable"] or n["checkable"]),
        "disabled_interactive": sum(not n["enabled"] for n in visible if n["clickable"] or n["checkable"]),
        "anonymous_or_ambiguous_groups": sum(not g["strong_identity"] for g in groups),
    }
    return {"measurements": measurements, "nodes": nodes, "groups": groups}


def safe_evidence_path(base, value):
    path = (base / value).resolve()
    if not path.is_relative_to(base.resolve()) or not path.is_file():
        raise ValueError(f"Missing evidence or path outside manifest directory: {value}")
    return path


def load_audit(manifest_path):
    manifest_path = Path(manifest_path)
    raw = manifest_path.read_bytes()
    manifest = json.loads(raw)
    if manifest.get("schema_version") != 1:
        raise ValueError("Expected schema_version=1")
    apk = manifest["apk"]
    if apk["package"] != "studio.scillarium.ottnavigator" or apk["version_name"] != "1.7.6.1":
        raise ValueError("This audit requires the declared original OTT Navigator 1.7.6.1")
    if apk["sha256"].lower() != OFFICIAL_SHA256:
        raise ValueError("APK SHA256 differs from the verified standalone reference")
    if not manifest.get("session_id") or not manifest.get("captures"):
        raise ValueError("Nonempty session and captures are mandatory")
    base = manifest_path.parent
    captures, seen, viewport_keys, device_xml_paths = [], set(), set(), set()
    for capture in manifest["captures"]:
        for field in ("ev_id", "section", "page_id", "viewport", "captured_at", "xml", "png", "xml_sha256", "png_sha256", "screen", "scope"):
            if field not in capture:
                raise ValueError(f"Capture is missing {field}")
        ev_id = capture["ev_id"]
        if not ev_id or ev_id in seen:
            raise ValueError(f"Duplicate or empty ev_id: {ev_id}")
        seen.add(ev_id)
        key = (capture["section"], capture["page_id"], capture["viewport"])
        if key in viewport_keys:
            raise ValueError(f"Duplicate page/viewport: {key}")
        viewport_keys.add(key)
        if capture["scope"] not in {"settings", "setup"}:
            raise ValueError("Capture scope must be settings or setup")
        receipt = capture.get("xml_capture")
        if capture["scope"] == "settings":
            if not isinstance(receipt, dict):
                raise ValueError(f"Settings capture lacks a fresh XML dump receipt: {ev_id}")
            device_path = receipt.get("device_path", "")
            stdout = receipt.get("dump_stdout", "")
            if receipt.get("unique_path") is not True or receipt.get("dump_returncode") != 0:
                raise ValueError(f"Unsuccessful/non-unique XML dump receipt: {ev_id}")
            if not re.fullmatch(r"/sdcard/rea-\d+\.xml", device_path):
                raise ValueError(f"XML dump path must be unique /sdcard/rea-<integer>.xml: {ev_id}")
            if "ERROR" in stdout.upper() or not re.search(r"dumped to:\s*" + re.escape(device_path) + r"(?:\s|$)", stdout):
                raise ValueError(f"XML dump did not confirm its exact fresh path: {ev_id}")
            if device_path in device_xml_paths:
                raise ValueError(f"Reused device XML dump path: {device_path}")
            device_xml_paths.add(device_path)
        elif isinstance(receipt, dict) and receipt.get("device_path"):
            if receipt["device_path"] in device_xml_paths:
                raise ValueError(f"Reused device XML dump path: {receipt['device_path']}")
            device_xml_paths.add(receipt["device_path"])
        payloads = {}
        for extension in ("xml", "png"):
            data = safe_evidence_path(base, capture[extension]).read_bytes()
            if sha256(data) != capture[extension + "_sha256"].lower():
                raise ValueError(f"SHA256 mismatch: {capture[extension]}")
            payloads[extension] = data
        png = payloads["png"]
        if len(png) < 24 or not png.startswith(PNG) or png[12:16] != b"IHDR":
            raise ValueError(f"Not a PNG: {capture['png']}")
        width, height = struct.unpack(">II", png[16:24])
        if (width, height) != (capture["screen"]["width"], capture["screen"]["height"]):
            raise ValueError(f"PNG dimensions differ from manifest: {ev_id}")
        analysis = analyze_xml(payloads["xml"], width, height, apk["package"])
        packages = sorted({n["package"] for n in analysis["nodes"] if n["visible"] and n["package"]})
        target_present = apk["package"] in packages
        if capture["scope"] == "settings" and not target_present:
            raise ValueError(f"Settings evidence does not contain the target app: {ev_id}; observed packages={packages}")
        captures.append({**capture, **analysis, "observed_packages": packages, "target_present": target_present})
    pages = defaultdict(list)
    for capture in captures:
        pages[(capture["scope"], capture["section"], capture["page_id"])].append(capture)
    page_rows = []
    for (scope, section, page_id), viewports in pages.items():
        strong = {g["identity"] for c in viewports for g in c["groups"] if g["strong_identity"]}
        uncertain = [g for c in viewports for g in c["groups"] if not g["strong_identity"]]
        # A single viewport needs no cross-viewport identity inference.
        exact = len(viewports[0]["groups"]) if len(viewports) == 1 else len(strong) if not uncertain else None
        lower = max(len(strong), max(c["measurements"]["interaction_groups"] for c in viewports))
        upper = len(strong) + len(uncertain)
        page_rows.append({"scope": scope, "section": section, "page_id": page_id,
                          "viewport_count": len(viewports), "ev_ids": [c["ev_id"] for c in viewports],
                          "interaction_groups_exact": exact,
                          "groups_lower_bound": exact if exact is not None else lower,
                          "groups_upper_bound": exact if exact is not None else upper,
                          "unresolved_identity_observations": len(uncertain) if len(viewports) > 1 else 0})
    return {"manifest_sha256": sha256(raw), "session_id": manifest["session_id"], "apk": apk,
            "manifest_path": str(manifest_path.resolve()), "captures": captures, "pages": page_rows}


def md(value):
    return str(value).replace("|", "\\|").replace("\n", " ")


def render_report(audit):
    pages = [p for p in audit["pages"] if p["scope"] == "settings"]
    captures = [c for c in audit["captures"] if c["scope"] == "settings"]
    sections = sorted({p["section"] for p in pages})
    exact = all(p["interaction_groups_exact"] is not None for p in pages)
    low = sum(p["groups_lower_bound"] for p in pages)
    high = sum(p["groups_upper_bound"] for p in pages)
    lines = ["# PAGES_1761 — medición XML reproducible", "",
             f"Sesión: `{audit['session_id']}`. APK de referencia declarado: `{audit['apk']['sha256']}`.",
             f"SHA256 del manifest: `{audit['manifest_sha256']}`.", "",
             f"**Páginas de ajustes observadas: {len(pages)}. Viewports/XML de ajustes: {len(captures)}. Secciones observadas: {len(sections)} / 12 solicitadas.**",
             f"**Grupos de interacción por página, sumados: {low if exact else str(low) + '–' + str(high)}**" + ("." if exact else "; identidad entre viewports INDETERMINADA en las páginas señaladas."),
             "**Claves: este informe no las mide.** El número procede exclusivamente de KEYS_1761.tsv y su extracción estática independiente.", "",
             "## Método y alcance", "",
             "Los contadores primarios son nodos del XML con `clickable=true`, `checkable=true` y su unión. Un nodo con ambos atributos cuenta una sola vez en la unión. Se incluyen controles deshabilitados si conservan esos atributos. Se excluyen nodos sin rectángulo válido, sin intersección de área positiva con el raster o con `visible-to-user=false` en ellos o un ancestro. La intersección no demuestra ausencia de oclusión ni funcionamiento.", "",
             "Los grupos de interacción se informan aparte: se agrupa una fila clicable con su único descendiente interactivo checkable sin etiqueta propia. No se suman fila y checkbox como dos controles lógicos. Los demás nodos mantienen grupo propio. Cada grupo conserva los nodos que originaron la normalización en pages-metrics.json.", "",
             "Esta medida bruta conserva clickable=true incluso en encabezados deshabilitados o capas click_catcher. No equivale a funciones del producto. SETTINGS_TREE_1761.md separa controles catalogados, menús/navegación, encabezados y contenedores mediante su revisión semántica documentada.", "",
             "Entre viewports de una misma página se deduplican solamente identidades con resource-id, etiquetas y clase idénticos, no repetidas dentro de un viewport. Se prioriza title/preference_title/text1/field_title/bottom_sheet_item_text; summary/value/subtitle/text2/field_value y bottom_sheet_item_description no forman identidad cuando sus IDs distinguen valores/descripciones de etiquetas. Los valores completos se preservan. Los elementos anónimos o ambiguos mantienen cotas, sin forzar un total. Las páginas son rutas de navegación declaradas por `section/page_id`, respaldadas por XML; su jerarquía no puede descubrirse solo desde un XML. Se cuentan solo rutas con al menos un par PNG/XML cuyo hash se verificó. Setup se mantiene separado. Completar 12 nombres de sección no demuestra que se recorrieran todas las subpáginas.", "",
             "Las filas settings requieren al menos un nodo visible cuyo paquete sea `studio.scillarium.ottnavigator`; una pantalla de otra app o del sistema sin el paquete objetivo produce error. Setup puede contener pantallas incidentales del sistema y no suma páginas de ajustes. Los paquetes observados se recalculan desde XML, aunque el manifest declare otros valores.", "",
             "Cada XML de settings exige un recibo de dump a una ruta /sdcard/rea-<entero>.xml distinta: exit 0, unique_path=true y confirmación exacta de esa ruta en stdout, sin ERROR. Un exit 0 con XML anterior o salida de error no satisface el protocolo de captura aunque coincida su SHA256.", "",
             "## Conteo por XML / viewport", "",
             "Las rutas PNG/XML son relativas al directorio del manifest.", "",
             "| ev_id | ámbito | sección | página | viewport | clicables | checkables | ambos | unión | grupos | unión del paquete app | XML | PNG |",
             "|---|---|---|---|---:|---:|---:|---:|---:|---:|---:|---|---|"]
    for capture in audit["captures"]:
        m = capture["measurements"]
        lines.append("| " + " | ".join(md(v) for v in [capture["ev_id"], capture["scope"], capture["section"], capture["page_id"], capture["viewport"], m["clickable"], m["checkable"], m["clickable_and_checkable"], m["interactive_union"], m["interaction_groups"], m["app_interactive_union"], capture["xml"], capture["png"]]) + " |")
    lines += ["", "## Conteo por página", "", "| ámbito | sección | página | viewports | grupos distintos | identidad sin resolver | evidencia |", "|---|---|---|---:|---:|---:|---|"]
    for page in audit["pages"]:
        count = page["interaction_groups_exact"]
        if count is None:
            count = f"{page['groups_lower_bound']}–{page['groups_upper_bound']} (INDETERMINADO)"
        lines.append("| " + " | ".join(md(v) for v in [page["scope"], page["section"], page["page_id"], page["viewport_count"], count, page["unresolved_identity_observations"], ", ".join(page["ev_ids"])]) + " |")
    lines += ["", "Ningún contador constituye prueba de efectos, reproducción, persistencia, login o certificación de un dispositivo. RUNTIME aquí significa presencia y estado observados en el XML del APK indicado.", ""]
    return "\n".join(lines)


def write_outputs(audit, out_dir):
    out_dir = Path(out_dir)
    out_dir.mkdir(parents=True, exist_ok=True)
    (out_dir / "PAGES_1761.md").write_text(render_report(audit), encoding="utf-8")
    (out_dir / "pages-metrics.json").write_text(json.dumps(audit, ensure_ascii=False, indent=2), encoding="utf-8")
    fields = ["ev_id", "node_path", "text", "content_desc", "resource_id", "class", "package", "bounds", "visible", "clickable", "checkable", "checked", "enabled"]
    with (out_dir / "page-nodes.tsv").open("w", encoding="utf-8", newline="") as stream:
        writer = csv.DictWriter(stream, fields, delimiter="\t", extrasaction="ignore")
        writer.writeheader()
        for capture in audit["captures"]:
            for node in capture["nodes"]:
                writer.writerow({"ev_id": capture["ev_id"], **node})


def inventory_suite(audit, inventory):
    """One executable evidence-presence test per reviewed inventory row, no fake effects."""
    captures = {c["ev_id"]: c for c in audit["captures"]}
    class InventoryEvidence(unittest.TestCase):
        pass
    seen = set()
    for row in inventory["functions"]:
        function_id = row["function_id"]
        name = "test_" + re.sub(r"[^A-Za-z0-9_]", "_", function_id)
        if not function_id or name in seen:
            raise ValueError("Inventory function IDs must be unique and nonempty")
        seen.add(name)
        def check(self, row=row):
            self.assertEqual(row.get("claim_scope"), "presence", "Evidence tests support presence only; effects require a separate runtime test")
            proof = row["evidence"]
            self.assertIn(proof["ev_id"], captures)
            capture = captures[proof["ev_id"]]
            self.assertEqual(capture["scope"], "settings", "Setup and incidental screens do not satisfy a settings inventory row")
            self.assertTrue(capture["target_present"])
            nodes = {n["node_path"]: n for n in capture["nodes"]}
            for node_proof in [proof, *proof.get("supporting_nodes", [])]:
                self.assertIn(node_proof["node_path"], nodes)
                node = nodes[node_proof["node_path"]]
                self.assertTrue(node["visible"], "Inventory control is not visible in the cited XML")
                self.assertEqual(node["package"], audit["apk"]["package"], "A system/other-app node is not a control of the audited app")
                self.assertTrue(node_proof.get("assertions"), "Each row needs a reviewed label/id/state assertion")
                for key, expected in node_proof["assertions"].items():
                    self.assertIn(key, {"text", "content_desc", "resource_id", "class", "clickable", "checkable", "enabled", "checked"})
                    self.assertEqual(node[key], expected, f"{row['function_id']}: {key}")
        setattr(InventoryEvidence, name, check)
    if not seen:
        raise ValueError("Empty inventory is not a passing gate")
    return unittest.defaultTestLoader.loadTestsFromTestCase(InventoryEvidence)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("manifest")
    parser.add_argument("--out", required=True)
    parser.add_argument("--inventory", help="Reviewed JSON inventory; execute one evidence-presence test per row")
    args = parser.parse_args()
    audit = load_audit(args.manifest)
    write_outputs(audit, args.out)
    print(json.dumps({"session_id": audit["session_id"], "captures": len(audit["captures"]), "pages": len(audit["pages"]), "manifest_sha256": audit["manifest_sha256"]}))
    if args.inventory:
        inventory = json.loads(Path(args.inventory).read_text(encoding="utf-8"))
        result = unittest.TextTestRunner(verbosity=2).run(inventory_suite(audit, inventory))
        return 0 if result.wasSuccessful() else 1
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except (ValueError, KeyError, OSError, ET.ParseError) as exc:
        print(f"REA EVIDENCE ERROR: {exc}", file=sys.stderr)
        sys.exit(2)
