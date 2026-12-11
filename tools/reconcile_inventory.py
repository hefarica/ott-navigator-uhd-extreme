#!/usr/bin/env python3
"""Generate a partial, evidence-scoped 1.7.6.1 inventory without inventing key mappings."""
from __future__ import annotations

import argparse
import csv
import hashlib
import json
import re
import unicodedata
from collections import Counter, defaultdict
from pathlib import Path

import audit_pages

CATEGORIES = {"CONTROL", "ACTION", "MENU", "NAVIGATION", "HEADER", "TEXT", "CONTAINER", "DECORATION"}
FUNCTION_CATEGORIES = {"CONTROL", "ACTION"}
TEST_CATEGORIES = FUNCTION_CATEGORIES | {"MENU", "NAVIGATION"}


def read_tsv(path, required):
    path = Path(path)
    with path.open(encoding="utf-8-sig", newline="") as stream:
        reader = csv.DictReader(stream, delimiter="\t")
        if not required.issubset(reader.fieldnames or []):
            raise ValueError(f"{path}: missing columns {sorted(required - set(reader.fieldnames or []))}")
        rows = list(reader)
    if any(None in row for row in rows):
        raise ValueError(f"{path}: malformed TSV row")
    return rows


def text_index(labels):
    index = defaultdict(list)
    for row in labels:
        for language, field in (("default", "default_text"), ("es", "es_text")):
            if row[field]:
                index[unicodedata.normalize("NFC", row[field])].append({
                    "resource_id": row["resource_id"], "resource_name": row["resource_name"],
                    "language": language, "text": row[field]})
    return index


def rectangle_area(bounds, width, height):
    match = audit_pages.BOUNDS.fullmatch(bounds)
    if not match:
        return 0
    left, top, right, bottom = map(int, match.groups())
    return max(0, min(right, width) - max(left, 0)) * max(0, min(bottom, height) - max(top, 0))


def basic_category(capture, group, nodes):
    anchor = nodes[group["anchor"]]
    width, height = capture["screen"]["width"], capture["screen"]["height"]
    area_fraction = rectangle_area(anchor["bounds"], width, height) / (width * height)
    own_label = anchor["text"] or anchor["content_desc"]
    nested = [n for n in nodes.values() if n["node_path"].startswith(anchor["node_path"] + "/")
              and n["visible"] and (n["clickable"] or n["checkable"])]
    subtitle_nodes = [n for n in nodes.values() if n["node_path"].startswith(anchor["node_path"] + "/")
                      and n["visible"] and n["resource_id"].endswith("/bottom_sheet_subtitle_text") and n["text"]]
    if anchor["resource_id"].endswith("/menu_item_holder") and not anchor["enabled"] and subtitle_nodes and not nested and not anchor["checkable"]:
        return "HEADER", "XML_DISABLED_SUBTITLE", "Separador de sección: holder deshabilitado y bottom_sheet_subtitle_text sin descendientes interactivos"
    if area_fraction >= .75 and not own_label and (len(nested) > 1 or len(group["labels"]) > 2 or not group["labels"]):
        return "CONTAINER", "HEURISTICA_GEOMETRICA", "Área >=75% del raster sin etiqueta propia; no se cuenta como función"
    if any(nodes[path]["checkable"] for path in group["members"]):
        return "CONTROL", "XML", "Contiene nodo checkable"
    if anchor["class"].endswith(("EditText", "SeekBar", "Spinner", "Switch", "CheckBox", "RadioButton")):
        return "CONTROL", "XML", "Clase de control explícita"
    if anchor["class"].endswith(("Button", "ImageButton")):
        return "ACTION", "XML_TIPO_ACCION_DESCONOCIDA", "Acción visible; propósito no probado"
    return "CONTROL", "TIPO_UNKNOWN", "Fila interactiva; XML no distingue selector de entrada a subpágina"


def review_maps(audit, review):
    captures = {c["ev_id"]: c for c in audit["captures"]}
    exact, by_identity = {}, {}
    for row in review.get("classifications", []):
        ev_id, path = row["ev_id"], row["node_path"]
        if row.get("category") not in CATEGORIES or not row.get("reason", "").strip():
            raise ValueError("Reviewed classifications require a known category and a reason")
        if ev_id not in captures or captures[ev_id]["scope"] != "settings":
            raise ValueError("Review references an absent/non-settings capture")
        capture = captures[ev_id]
        node = next((n for n in capture["nodes"] if n["node_path"] == path), None)
        if not node or not node["visible"] or node["package"] != audit["apk"]["package"]:
            raise ValueError("Review references an absent, hidden or foreign-package node")
        if row["category"] in TEST_CATEGORIES and not (node["clickable"] or node["checkable"]):
            raise ValueError("Review cannot turn a noninteractive heading into an executable control")
        exact[(ev_id, path)] = row
        group = next((g for g in capture["groups"] if g["anchor"] == path), None)
        if group and group["strong_identity"]:
            key = (capture["section"], capture["page_id"], group["identity"])
            if key in by_identity and by_identity[key]["category"] != row["category"]:
                raise ValueError("Conflicting classifications for the same XML identity")
            by_identity[key] = row
    return exact, by_identity


def item_type(anchor, members, category):
    if any(n["checkable"] for n in members):
        return "CHECKABLE"
    for suffix, value in (("EditText", "TEXT_INPUT"), ("SeekBar", "RANGE"), ("Spinner", "SELECTOR"), ("Button", "BUTTON")):
        if anchor["class"].endswith(suffix):
            return value
    return "UNKNOWN" if category in TEST_CATEGORIES else anchor["class"].rsplit(".", 1)[-1]


def make_element(audit, capture, group, nodes, label_lookup, category, basis, reason):
    anchor = nodes[group["anchor"]]
    subtree = [n for n in nodes.values() if n["visible"] and n["package"] == audit["apk"]["package"] and
               (n["node_path"] == anchor["node_path"] or n["node_path"].startswith(anchor["node_path"] + "/"))]
    title_node = next((n for n in subtree if n["resource_id"].rsplit("/", 1)[-1] in audit_pages.TITLE_RESOURCE_NAMES and n["text"]), None)
    if not title_node:
        title_node = next((n for n in subtree if n["text"] or n["content_desc"]), anchor)
    title = title_node["text"] or title_node["content_desc"] or "SIN_ETIQUETA"
    members = [nodes[p] for p in group["members"]]
    observations = []
    for node in members:
        if node["checkable"]:
            observations.append({"ev_id": capture["ev_id"], "node_path": node["node_path"], "attribute": "checked", "value": node["checked"]})
        if node["class"].endswith("EditText"):
            observations.append({"ev_id": capture["ev_id"], "node_path": node["node_path"], "attribute": "text", "value": node["text"]})
    for node in subtree:
        if node["resource_id"].rsplit("/", 1)[-1] in audit_pages.VALUE_RESOURCE_NAMES and node["text"]:
            observations.append({"ev_id": capture["ev_id"], "node_path": node["node_path"], "attribute": "text", "value": node["text"]})
    matches = []
    for label in group["labels"]:
        matches.extend(label_lookup.get(unicodedata.normalize("NFC", label), []))
    matches = list({json.dumps(m, ensure_ascii=False, sort_keys=True): m for m in matches}.values())
    evidence = {"ev_id": capture["ev_id"], "xml": capture["xml"], "png": capture["png"], "node_path": anchor["node_path"],
                "assertions": {"class": anchor["class"], "resource_id": anchor["resource_id"], "enabled": anchor["enabled"],
                               "clickable": anchor["clickable"], "checkable": anchor["checkable"]}}
    label_attribute = "text" if title_node["text"] else "content_desc"
    if title_node[label_attribute]:
        evidence["supporting_nodes"] = [{"node_path": title_node["node_path"], "assertions": {label_attribute: title_node[label_attribute]}}]
    return {"section": capture["section"], "page_id": capture["page_id"], "category": category,
            "classification_basis": basis, "classification_reason": reason, "label": title,
            "type": item_type(anchor, members, category), "enabled": anchor["enabled"],
            "value_observed": observations, "default": "UNKNOWN", "effect": "UNKNOWN",
            "key_classification": "SIN_CLAVE", "key_reason": "Correspondencia con una clave no demostrada; no implica ausencia de almacenamiento",
            "provenance": "RUNTIME+STATIC" if matches else "RUNTIME", "static_label_matches": matches,
            "identity_ambiguous": not group["strong_identity"], "xml_identity": group["identity"],
            "evidence": evidence, "all_evidence": [evidence]}


def reconcile(audit, labels, keys, review=None):
    if any(not row.get("field") or not row.get("key") for row in keys):
        raise ValueError("An empty field/key is not a decoded preference")
    if len({row["field"] for row in keys}) != len(keys):
        raise ValueError("Duplicate registry fields: preserve the real extraction and resolve its identity first")
    label_lookup = text_index(labels)
    exact_review, identity_review = review_maps(audit, review or {})
    elements = {}
    for capture in audit["captures"]:
        if capture["scope"] != "settings":
            continue
        nodes = {n["node_path"]: n for n in capture["nodes"]}
        covered = set()
        candidates = []
        for group in capture["groups"]:
            anchor = nodes[group["anchor"]]
            if anchor["package"] != audit["apk"]["package"]:
                continue
            category, basis, reason = basic_category(capture, group, nodes)
            override = exact_review.get((capture["ev_id"], group["anchor"])) or identity_review.get((capture["section"], capture["page_id"], group["identity"]))
            if override:
                category, basis, reason = override["category"], "REVISION_EXPLICITA", override["reason"]
            candidates.append((group, category, basis, reason))
            if category != "CONTAINER":
                covered.update(n["node_path"] for n in nodes.values() if n["node_path"] == group["anchor"] or n["node_path"].startswith(group["anchor"] + "/"))
        for node in nodes.values():
            if not node["visible"] or node["package"] != audit["apk"]["package"] or node["node_path"] in covered:
                continue
            if node["clickable"] or node["checkable"]:
                continue  # already represented by its interaction group
            if not (node["text"] or node["content_desc"]):
                continue  # structural/decorative nodes remain in page-nodes.tsv
            identity = json.dumps([node["resource_id"], node["text"], node["content_desc"], node["class"]], ensure_ascii=False)
            group = {"anchor": node["node_path"], "members": [node["node_path"]], "identity": identity,
                     "labels": audit_pages.unique([node["text"], node["content_desc"]]),
                     "strong_identity": bool(node["resource_id"])}
            override = exact_review.get((capture["ev_id"], node["node_path"]))
            category = override["category"] if override else "TEXT"
            candidates.append((group, category, "REVISION_EXPLICITA" if override else "XML_NO_INTERACTIVO",
                               override["reason"] if override else "Texto/posible encabezado no interactivo; no se cuenta como función"))
        for group, category, basis, reason in candidates:
            element = make_element(audit, capture, group, nodes, label_lookup, category, basis, reason)
            identity = group["identity"] if group["strong_identity"] else f"{capture['ev_id']}:{group['anchor']}"
            key = json.dumps([capture["section"], capture["page_id"], category, identity], ensure_ascii=False)
            if key in elements:
                elements[key]["all_evidence"].append(element["evidence"])
                # Different observed values are retained and never promoted to a default.
                for observed in element["value_observed"]:
                    if observed not in elements[key]["value_observed"]:
                        elements[key]["value_observed"].append(observed)
            else:
                element["element_id"] = "REA1761-" + hashlib.sha256(key.encode()).hexdigest()[:12]
                elements[key] = element
    rows = list(elements.values())
    controls = [row for row in rows if row["category"] in FUNCTION_CATEGORIES]
    navigation = [row for row in rows if row["category"] in {"MENU", "NAVIGATION"}]
    tests = [{"function_id": row["element_id"], "description": row["label"], "category": row["category"],
              "claim_scope": "presence", "evidence": row["evidence"]} for row in rows if row["category"] in TEST_CATEGORIES]
    internal = [{**row, "classification": "INTERNA",
                 "reason": "Sin control asociado demostrado en las páginas capturadas de esta sesión; no prueba que la clave carezca de UI en páginas no recorridas"} for row in keys]
    settings_pages = [p for p in audit["pages"] if p["scope"] == "settings"]
    counts = {"settings_pages": len(settings_pages), "settings_sections": len({p["section"] for p in settings_pages}),
              "settings_viewports": sum(p["viewport_count"] for p in settings_pages),
              "visible_interactive_node_observations": sum(c["measurements"]["interactive_union"] for c in audit["captures"] if c["scope"] == "settings"),
              "interaction_groups_lower_bound": sum(p["groups_lower_bound"] for p in settings_pages),
              "interaction_groups_upper_bound": sum(p["groups_upper_bound"] for p in settings_pages),
              "function_control_rows": len(controls), "menu_navigation_rows": len(navigation),
              "catalogued_control_rows": len(controls) + len(navigation),
              "header_rows": sum(r["category"] == "HEADER" for r in rows),
              "container_rows": sum(r["category"] == "CONTAINER" for r in rows),
              "ambiguous_control_identity_rows": sum(r["identity_ambiguous"] for r in controls + navigation),
              "inventory_presence_tests": len(tests), "registry_entries": len(keys), "distinct_keys": len({k["key"] for k in keys}),
              "keys_with_proven_control_mapping": 0, "internal_in_captured_scope": len(internal),
              "controls_with_proven_key_mapping": 0,
              "unreviewed_generic_control_rows": sum(r["classification_basis"] == "TIPO_UNKNOWN" for r in controls)}
    return {"session_id": audit["session_id"], "apk": audit["apk"], "counts": counts, "elements": rows,
            "keys": internal, "functions": tests, "claim_scope": "presence", "gate": "OPEN",
            "effect_status": "UNKNOWN", "note": "Valor observado no garantiza default. Una prueba de presencia no prueba efecto funcional."}


def cell(value):
    return str(value).replace("|", "\\|").replace("\n", " ")


def table(headers, rows):
    return "\n".join(["| " + " | ".join(headers) + " |", "|" + "---|" * len(headers)] +
                     ["| " + " | ".join(cell(v) for v in row) + " |" for row in rows])


def observed(row):
    return "; ".join(f"{v['attribute']}={json.dumps(v['value'], ensure_ascii=False)}" for v in row["value_observed"]) or "UNKNOWN"


def evidence(row):
    return "; ".join(f"{e['ev_id']} · [XML](pages/1761/{e['xml']}) · [PNG](pages/1761/{e['png']}) · `{e['node_path']}`" for e in row["all_evidence"])


def report_header(data, title):
    c = data["counts"]
    return [f"# {title}", "", f"APK 1.7.6.1 · SHA256 `{data['apk']['sha256']}` · sesión `{data['session_id']}`.", "",
            "**REA-0 OPEN. Inventario limitado a las páginas realmente capturadas.** No acredita reproducción, persistencia ni certificación de dispositivos.", "",
            "## Tres contadores separados", "",
            table(["medida", "resultado", "alcance"], [
                ["Páginas", c["settings_pages"], f"{c['settings_sections']} rutas de sección con evidencia parcial; {c['settings_viewports']} viewports. Cobertura completa de las 12 secciones no acreditada"],
                ["Controles visibles catalogados", f"{c['catalogued_control_rows']} filas: {c['function_control_rows']} controles/acciones + {c['menu_navigation_rows']} menús/navegación", f"{c['ambiguous_control_identity_rows']} identidades ambiguas; filas no equivalen a funciones globales distintas. Encabezados/contenedores separados"],
                ["Nodos con flags interactivos (medida bruta)", f"{c['interaction_groups_lower_bound']}–{c['interaction_groups_upper_bound']} grupos; {c['visible_interactive_node_observations']} observaciones", "Incluye clickable en encabezados deshabilitados y capas de captura; se conserva sin alterar el XML. Cotas por scroll en PAGES_1761.md"],
                ["Claves", f"{c['registry_entries']} entradas; {c['distinct_keys']} cadenas distintas", "Extracción estática de KEYS_1761.tsv; no es conteo de controles"]]), "",
            "**Valor observado no garantiza default.** Los defaults y efectos permanecen UNKNOWN. Checked, texto de EditText y summary/value/subtitle son valores observados en XML. No se deducen valores de fábrica a partir de una instalación o captura.", "",
            "RUNTIME+STATIC significa coincidencia exacta de texto (Unicode NFC) con una etiqueta del APK; no prueba la relación con una clave de preferencias. Todos los controles sin mapeo demostrado quedan SIN_CLAVE. INTERNA significa sin control asociado dentro del alcance capturado; no afirma ausencia de UI fuera de ese alcance.", "",
            "La clasificación por geometría se señala como heurística. Las filas clicables genéricas conservan tipo UNKNOWN hasta revisar si son menús o ajustes. Un menu_item_holder deshabilitado con bottom_sheet_subtitle_text y sin hijos interactivos es encabezado; el enabled=true del texto hijo no lo convierte en función. No se propaga enabled del padre globalmente a todos los hijos. Encabezados, textos y contenedores se documentan sin sumarlos como funciones. Rutas PNG/XML relativas a docs/pages/1761/.", ""]


def write_reports(data, out_dir, provenance):
    out = Path(out_dir)
    out.mkdir(parents=True, exist_ok=True)
    tree = report_header(data, "SETTINGS_TREE_1761 — árbol observado y reconciliación")
    tree += ["## Elementos observados", "", table(
        ["ID", "sección / página", "categoría / base", "elemento", "tipo", "enabled", "valor observado", "default", "efecto", "clave", "procedencia", "etiqueta estática", "prueba"],
        [[r["element_id"], f"{r['section']} / {r['page_id']}", f"{r['category']} / {r['classification_basis']}", r["label"], r["type"], r["enabled"], observed(r), r["default"], r["effect"], r["key_classification"], r["provenance"],
          "; ".join(f"{m['resource_name']} ({m['language']})" for m in r["static_label_matches"]) or "SIN_COINCIDENCIA", evidence(r)] for r in data["elements"]]), "",
        "Los nodos estructurales sin etiqueta y todos los atributos originales se conservan en page-nodes.tsv; no se convierten en funciones por ser ViewGroups.", "",
        "## Claves sin correspondencia de control demostrada", "",
        "Clasificación de alcance: INFERIDO. Las cadenas, tipos y defaults de esta tabla son evidencia STATIC del TSV; no se han observado como defaults runtime. Los defaults dinámicos conservan su expresión original.", "",
        table(["campo", "clave", "default estático", "tipo", "clasificación", "motivo", "origen estático"],
              [[r["field"], r["key"], r["default"], r["type"], r["classification"], r["reason"], f"{r.get('dex', 'KEYS_1761.tsv')}:{r.get('pc', '')}"] for r in data["keys"]]), ""]
    (out / "SETTINGS_TREE_1761.md").write_text("\n".join(tree), encoding="utf-8")
    inventory = report_header(data, "FEATURE_INVENTORY — APK oficial 1.7.6.1")
    inventory += ["## Contrato histórico preservado", "",
                  "FeatureInventoryTest y FeatureInventory.kt conservan sus 14 pruebas sobre el prototipo: 5 pantallas, 14 secciones, 70 filas y 63 settings. No consumen este Markdown ni los nuevos XML. Esta tabla es un alcance distinto y no modifica ese contrato.", ""]
    for title, categories in (("Controles y acciones observados", FUNCTION_CATEGORIES), ("Menús y navegación — separados del conteo funcional", {"MENU", "NAVIGATION"})):
        rows = [r for r in data["elements"] if r["category"] in categories]
        inventory += [f"## {title}", "", table(
            ["ID", "sección / página", "control", "tipo / base", "estado", "clave", "efecto", "ev_id", "test ejecutable"],
            [[r["element_id"], f"{r['section']} / {r['page_id']}", r["label"], f"{r['type']} / {r['classification_basis']}", "PRESENTE_SIN_PROBAR" if r["enabled"] else "PRESENTE_DESHABILITADO_SIN_PROBAR", "SIN_CLAVE", "UNKNOWN", ", ".join(e["ev_id"] for e in r["all_evidence"]), "test_" + re.sub(r"[^A-Za-z0-9_]", "_", r["element_id"])] for r in rows]), ""]
    inventory += ["## Ejecución de pruebas de presencia", "", "```bash", "python tools/audit_pages.py docs/pages/1761/manifest.json --out docs --inventory docs/rea-runtime-inventory.json", "```", "",
                  "Cada fila de las dos tablas tiene un test de presencia y atributos del XML. El generador no los ha ejecutado: el resultado debe registrarse desde la salida del comando. El éxito no prueba efecto funcional. Un inventario vacío falla como gate; no produce una aprobación artificial.", ""]
    (out / "FEATURE_INVENTORY.md").write_text("\n".join(inventory), encoding="utf-8")
    (out / "rea-runtime-inventory.json").write_text(json.dumps({**data, "source_provenance": provenance}, ensure_ascii=False, indent=2), encoding="utf-8")
    with (out / "keys-reconciliation.tsv").open("w", encoding="utf-8", newline="") as stream:
        fields = list(data["keys"][0]) if data["keys"] else ["field", "key", "classification", "reason"]
        writer = csv.DictWriter(stream, fields, delimiter="\t")
        writer.writeheader()
        writer.writerows(data["keys"])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--metrics", required=True)
    parser.add_argument("--labels", required=True)
    parser.add_argument("--keys", required=True)
    parser.add_argument("--review")
    parser.add_argument("--out", required=True)
    args = parser.parse_args()
    metrics = json.loads(Path(args.metrics).read_text(encoding="utf-8"))
    audit = audit_pages.load_audit(metrics["manifest_path"])
    if audit != metrics:
        raise ValueError("pages-metrics.json is stale or changed; regenerate from the manifest before reconciling")
    labels = read_tsv(args.labels, {"resource_id", "resource_name", "default_text", "es_text", "origin"})
    keys = read_tsv(args.keys, {"field", "key", "default", "type"})
    review = json.loads(Path(args.review).read_text(encoding="utf-8")) if args.review else {}
    result = reconcile(audit, labels, keys, review)
    provenance = {str(path): hashlib.sha256(Path(path).read_bytes()).hexdigest() for path in [args.metrics, args.labels, args.keys] + ([args.review] if args.review else [])}
    write_reports(result, args.out, provenance)
    print(json.dumps({"session_id": result["session_id"], "gate": result["gate"], **result["counts"]}))


if __name__ == "__main__":
    main()
