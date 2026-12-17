"""t150 — derive HOME-LAYOUT-CONTRACT-16x9.json from the t86 original reference only.

Reads only docs/devices/emulator-ott33/t86-home-16x9/{home-1280x720.xml,
home-1280x720.png, manifest.json}. The candidate capture (t89/6843) is never opened.
Writes HOME-LAYOUT-CONTRACT-16x9.json next to this script.
"""
import hashlib
import io
import json
import os
import xml.etree.ElementTree as ET

REPO = r"C:\Users\HFRC\Documents\Craft Anything\ott-navigator-1-6-9-4-1\app\port"
DOCS = os.path.join(REPO, "docs")
OUT = os.path.join(DOCS, "coordination", "deepseek")
REF = os.path.join(DOCS, "devices", "emulator-ott33", "t86-home-16x9")
XML = os.path.join(REF, "home-1280x720.xml")
PNG = os.path.join(REF, "home-1280x720.png")
MANIFEST = os.path.join(REF, "manifest.json")
WIDTH, HEIGHT = 1280, 720
TARGET_RESOLUTIONS = [(1920, 1080), (2560, 1440), (3840, 2160)]


def sha256(path):
    return hashlib.sha256(open(path, "rb").read()).hexdigest()


def parse_bounds(text):
    inner = text.strip()[1:-1]
    left, right = inner.split("][")
    x0, y0 = (int(v) for v in left.split(","))
    x1, y1 = (int(v) for v in right.split(","))
    return [x0, y0, x1, y1]


def norm(bounds):
    x0, y0, x1, y1 = bounds
    return [round(x0 / WIDTH, 6), round(y0 / HEIGHT, 6),
            round(x1 / WIDTH, 6), round(y1 / HEIGHT, 6)]


def center(bounds):
    x0, y0, x1, y1 = bounds
    return [round((x0 + x1) / 2, 2), round((y0 + y1) / 2, 2)]


def center_norm(bounds):
    x0, y0, x1, y1 = bounds
    return [round(((x0 + x1) / 2) / WIDTH, 6), round(((y0 + y1) / 2) / HEIGHT, 6)]


def size(bounds):
    x0, y0, x1, y1 = bounds
    return [x1 - x0, y1 - y0]


def scaled(bounds, width, height):
    x0, y0, x1, y1 = bounds
    def r(value, axis):
        scaled_value = value / axis
        return int(scaled_value * (width if axis == WIDTH else height) + 0.5)
    return [r(x0, WIDTH), r(y0, HEIGHT), r(x1, WIDTH), r(y1, HEIGHT)]


def walk(node, chain, index):
    node.attrib["_chain"] = chain
    for child_index, child in enumerate(node):
        walk(child, chain + "/" + str(child_index), index)


def find(nodes, predicate):
    for node in nodes:
        if predicate(node):
            return node
    raise SystemExit("node not found")


def main():
    tree = ET.parse(XML)
    root = tree.getroot()
    nodes = []
    walk(root, "", 0)
    for node in root.iter():
        nodes.append(node)

    def by_rid(rid):
        return find(nodes, lambda n: (n.get("resource-id") or "").endswith("/" + rid))

    def holders_under(container_rid):
        container = by_rid(container_rid)
        found = []
        for node in container.iter():
            if (node.get("resource-id") or "").endswith("/item_holder"):
                found.append(node)
        return found

    def child_by_rid(holder, rid):
        for node in holder.iter():
            if (node.get("resource-id") or "").endswith("/" + rid):
                return node
        return None

    wallpaper = by_rid("app_wallpaper")
    side_menu = by_rid("side_menu")
    rail_buttons = [child for child in side_menu if child.get("clickable") == "true"]
    rail_icons = []
    for button in rail_buttons:
        rail_icons.append(child_by_rid(button, "menu_button_icon"))
    main_group = by_rid("home_grid")
    secondary_group = by_rid("home_btm_grid")
    main_holders = holders_under("home_grid")
    secondary_holders = holders_under("home_btm_grid")
    clock = by_rid("home_time")
    date = by_rid("home_date")

    assert len(rail_buttons) == 7, len(rail_buttons)
    assert len(rail_icons) == 7, len(rail_icons)
    assert len(main_holders) == 3, len(main_holders)
    assert len(secondary_holders) == 3, len(secondary_holders)

    main_tags = ["live", "guide", "library"]
    secondary_tags = ["search", "radio", "settings"]

    elements = []

    def add(element_id, tag, role, node, label=None, dynamic_text=False):
        bounds = parse_bounds(node.get("bounds"))
        normalized = norm(bounds)
        elements.append({
            "id": element_id,
            "candidate_test_tag": tag,
            "role": role,
            "source_node": (node.get("resource-id") or "").split("/")[-1]
                           or node.get("class", "").split(".")[-1],
            "node_path": node.get("_chain"),
            "bounds_px": bounds,
            "bounds_normalized": normalized,
            "center_px": center(bounds),
            "center_normalized": center_norm(bounds),
            "size_px": size(bounds),
            "size_normalized": [round(normalized[2] - normalized[0], 6),
                                round(normalized[3] - normalized[1], 6)],
            "aspect_ratio": round(size(bounds)[0] / size(bounds)[1], 6),
            "state": "MEASURED",
            "observed_text": label,
            "dynamic_text": dynamic_text,
            "scaled_bounds": {"%dx%d" % (w, h): scaled(bounds, w, h)
                              for w, h in TARGET_RESOLUTIONS},
        })

    add("wallpaper", "uhd_home_wallpaper", "background", wallpaper)
    add("rail", "uhd_home_rail", "container", side_menu)
    for index, button in enumerate(rail_buttons, start=1):
        add("rail_slot_%d" % index, "uhd_home_rail_slot_%d" % index, "interactive",
            button)
    for index, icon in enumerate(rail_icons, start=1):
        add("rail_icon_%d" % index, "uhd_home_rail_icon_%d" % index, "icon", icon)
    add("main_group", "uhd_home_main_group", "container", main_group)
    add("secondary_group", "uhd_home_secondary_group", "container", secondary_group)
    for tag, holder in zip(main_tags, main_holders):
        title = child_by_rid(holder, "item_title")
        icon = child_by_rid(holder, "item_icon")
        add(tag, "uhd_home_" + tag, "interactive", holder)
        add(tag + "_icon", "uhd_home_" + tag + "_icon", "icon", icon)
        add(tag + "_label", "uhd_home_" + tag + "_label", "label", title,
            label=title.get("text"), dynamic_text=False)
    for tag, holder in zip(secondary_tags, secondary_holders):
        title = child_by_rid(holder, "item_title")
        icon = child_by_rid(holder, "item_icon")
        add(tag, "uhd_home_" + tag, "interactive", holder)
        add(tag + "_icon", "uhd_home_" + tag + "_icon", "icon", icon)
        add(tag + "_label", "uhd_home_" + tag + "_label", "label", title,
            label=title.get("text"), dynamic_text=False)
    add("clock", "uhd_home_clock", "text", clock, label=clock.get("text"),
        dynamic_text=True)
    add("date", "uhd_home_date", "text", date, label=date.get("text"),
        dynamic_text=True)

    assert len(elements) == 38, len(elements)
    ids = [element["id"] for element in elements]
    tags = [element["candidate_test_tag"] for element in elements]
    assert len(set(ids)) == 38 and len(set(tags)) == 38

    main_pitch = (parse_bounds(main_holders[1].get("bounds"))[0] -
                  parse_bounds(main_holders[0].get("bounds"))[0])
    secondary_pitch = (parse_bounds(secondary_holders[1].get("bounds"))[0] -
                       parse_bounds(secondary_holders[0].get("bounds"))[0])
    rail_pitch = (parse_bounds(rail_buttons[1].get("bounds"))[1] -
                  parse_bounds(rail_buttons[0].get("bounds"))[1])
    main_icon = size(parse_bounds(child_by_rid(main_holders[0], "item_icon").get("bounds")))
    secondary_icon = size(parse_bounds(child_by_rid(secondary_holders[0], "item_icon")
                                       .get("bounds")))
    main_label = size(parse_bounds(child_by_rid(main_holders[0], "item_title").get("bounds")))
    secondary_label = size(parse_bounds(child_by_rid(secondary_holders[0], "item_title")
                                        .get("bounds")))
    main_group_bounds = parse_bounds(main_group.get("bounds"))
    secondary_group_bounds = parse_bounds(secondary_group.get("bounds"))
    rail_bounds = parse_bounds(side_menu.get("bounds"))

    manifest = json.load(io.open(MANIFEST, encoding="utf-8"))
    contract = {
        "schema_version": 1,
        "kind": "HOME-LAYOUT-CONTRACT-16x9",
        "state": "REFERENCE_MEASURED_16X9",
        "generated_by": "t150 (compat-engineer / DeepSeek)",
        "source": {
            "package": manifest["package"],
            "versionName": manifest["versionName"],
            "versionCode": manifest["versionCode"],
            "apk_sha256": "407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570",
            "reference_dir": "docs/devices/emulator-ott33/t86-home-16x9",
            "xml_path": "docs/devices/emulator-ott33/t86-home-16x9/home-1280x720.xml",
            "xml_sha256": sha256(XML),
            "png_path": "docs/devices/emulator-ott33/t86-home-16x9/home-1280x720.png",
            "png_sha256": sha256(PNG),
            "manifest_sha256": sha256(MANIFEST),
            "captured_at": manifest["captured_at"],
            "device": manifest["device"],
            "density": manifest["density"],
            "viewport_px": [WIDTH, HEIGHT],
            "aspect": "16:9",
            "pairing": "fresh_xml_then_screenshot_non_atomic",
        },
        "derivation": {
            "method": "uiautomator XML node bounds parsed with ElementTree; each element mapped "
                      "to one XML node by resource-id and parent chain; normalized = px / "
                      "(1280,720); no pixel measurement, no interpolation, no candidate data",
            "sources_used": ["home-1280x720.xml", "home-1280x720.png (identity only)",
                             "manifest.json"],
            "candidate_used": False,
            "candidate_note": "the t89/6843 candidate and its captures were never opened",
            "elements_total": len(elements),
            "elements_measured": len(elements),
            "elements_unknown": 0,
            "unknown_elements": [],
            "unknown_note": "all 38 contract tags are exposed by the t86 XML; no UNKNOWN needed",
        },
        "policy": {
            "normalized_edge_tolerance": 0.01,
            "normalized_center_tolerance": 0.005,
            "normalized_size_tolerance": 0.01,
            "same_aspect_relative_tolerance": 0.005,
            "square_icon_ratio_tolerance": 0.02,
            "primary_secondary_icon_ratio_relative_tolerance": 0.05,
            "rounding_at_target": "nearest integer, ties away from zero",
            "dynamic_text_compare": "right edge and vertical bounds only; text width and the "
                                    "clock/date glyphs are not part of the contract",
            "different_aspect": "BLOCKED_NEEDS_NEW_REFERENCE",
            "tolerance_note": "engineering tolerances chosen to absorb XML integer rounding and "
                              "density scaling; they are not observed factory constants",
        },
        "invariants": {
            "rail_width_px": rail_bounds[2] - rail_bounds[0],
            "rail_fraction": round((rail_bounds[2] - rail_bounds[0]) / WIDTH, 6),
            "rail_slot_pitch_px": rail_pitch,
            "rail_icon_size_px": size(parse_bounds(rail_icons[0].get("bounds")))[0],
            "content_center_x_px": (rail_bounds[2] + WIDTH) / 2,
            "main_group_center_px": center(main_group_bounds),
            "secondary_group_center_px": center(secondary_group_bounds),
            "main_group_center_normalized": center_norm(main_group_bounds),
            "secondary_group_center_normalized": center_norm(secondary_group_bounds),
            "main_tile_pitch_px": main_pitch,
            "secondary_tile_pitch_px": secondary_pitch,
            "primary_icon_size_px": main_icon,
            "secondary_icon_size_px": secondary_icon,
            "primary_label_size_px": main_label,
            "secondary_label_size_px": secondary_label,
            "primary_to_secondary_icon_ratio": round(main_icon[0] / secondary_icon[0], 6),
            "clock_right_margin_px": WIDTH - parse_bounds(clock.get("bounds"))[2],
            "main_label_count": 3,
            "secondary_label_count": 3,
            "rail_slots": 7,
            "visible_technical_header": False,
        },
        "scaling": {
            "targets": ["%dx%d" % (w, h) for w, h in TARGET_RESOLUTIONS],
            "formula": "px = round(normalized * axis); axis = target width for x, target height "
                       "for y; ties away from zero",
            "tolerance_px": {"%dx%d" % (w, h): [round(0.01 * w, 2), round(0.01 * h, 2)]
                             for w, h in TARGET_RESOLUTIONS},
            "scope": "same-aspect 16:9 only; different aspect ratios require a new reference",
        },
        "elements": elements,
        "limits": [
            "single reference session (t86, 1280x720, density 160); no other viewport measured",
            "XML bounds are integer pixels at density 160; sub-pixel layout is not observable",
            "clock/date text is dynamic; only geometry is contractual",
            "the reference background is black; colors, focus rings, icon glyphs and fonts are "
            "out of scope for this geometry contract",
            "tolerances are engineering choices, not factory constants",
        ],
    }
    out_path = os.path.join(OUT, "HOME-LAYOUT-CONTRACT-16x9.json")
    with io.open(out_path, "w", encoding="utf-8") as fh:
        json.dump(contract, fh, ensure_ascii=False, indent=1)
    print("written", out_path, os.path.getsize(out_path), sha256(out_path))
    print("elements", len(elements), "unknown", len(contract["derivation"]["unknown_elements"]))


if __name__ == "__main__":
    main()
