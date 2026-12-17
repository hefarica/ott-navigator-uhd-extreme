"""Validate the derived 16:9 contract against HomeTags semantics and the t86 XML bounds."""
import json
import io
import xml.etree.ElementTree as ET

REPO = r"C:\Users\HFRC\Documents\Craft Anything\ott-navigator-1-6-9-4-1\app\port"
DOCS = REPO + r"\docs"
CONTRACT = DOCS + r"\coordination\deepseek\HOME-LAYOUT-CONTRACT-16x9.json"
TOOLS = REPO + r"\tools\HOME-LAYOUT-CONTRACT-16x9.json"
XML = DOCS + r"\devices\emulator-ott33\t86-home-16x9\home-1280x720.xml"

EXPECTED_TAGS = (
    ["uhd_home_wallpaper", "uhd_home_rail"]
    + ["uhd_home_rail_slot_%d" % i for i in range(1, 8)]
    + ["uhd_home_rail_icon_%d" % i for i in range(1, 8)]
    + ["uhd_home_main_group", "uhd_home_secondary_group"]
    + ["uhd_home_" + a for a in ("live", "guide", "library", "search", "radio", "settings")]
    + ["uhd_home_%s_icon" % a for a in ("live", "guide", "library", "search", "radio",
                                        "settings")]
    + ["uhd_home_%s_label" % a for a in ("live", "guide", "library", "search", "radio",
                                         "settings")]
    + ["uhd_home_clock", "uhd_home_date"]
)

contract = json.load(io.open(CONTRACT, encoding="utf-8"))
elements = contract["elements"]
problems = []

if len(elements) != 38:
    problems.append("element count %d != 38" % len(elements))
tags = [e["candidate_test_tag"] for e in elements]
if sorted(tags) != sorted(EXPECTED_TAGS):
    problems.append("tag set mismatch: missing %s extra %s" % (
        sorted(set(EXPECTED_TAGS) - set(tags)), sorted(set(tags) - set(EXPECTED_TAGS))))
if len(set(tags)) != 38:
    problems.append("duplicate tags")
if contract["derivation"]["elements_unknown"] != 0:
    problems.append("unexpected unknown elements")

for element in elements:
    x0, y0, x1, y1 = element["bounds_px"]
    if not (0 <= x0 < x1 <= 1280 and 0 <= y0 < y1 <= 720):
        problems.append("%s bounds out of frame: %s" % (element["id"], element["bounds_px"]))
    expected_norm = [round(x0 / 1280, 6), round(y0 / 720, 6), round(x1 / 1280, 6),
                     round(y1 / 720, 6)]
    if expected_norm != element["bounds_normalized"]:
        problems.append("%s normalized mismatch" % element["id"])
    for key, (w, h) in {"1920x1080": (1920, 1080), "2560x1440": (2560, 1440),
                        "3840x2160": (3840, 2160)}.items():
        expected = [int(x0 / 1280 * w + 0.5), int(y0 / 720 * h + 0.5),
                    int(x1 / 1280 * w + 0.5), int(y1 / 720 * h + 0.5)]
        if expected != element["scaled_bounds"][key]:
            problems.append("%s scaled %s mismatch" % (element["id"], key))

# every element bound must exist verbatim in the t86 XML
tree = ET.parse(XML)
xml_bounds = {node.get("bounds") for node in tree.getroot().iter() if node.get("bounds")}
for element in elements:
    packed = "[%d,%d][%d,%d]" % tuple(element["bounds_px"])
    if packed not in xml_bounds:
        problems.append("%s bounds %s not present in XML" % (element["id"], packed))

# compare geometry with the pre-existing tools contract (same t86 reference), informational
tools = json.load(io.open(TOOLS, encoding="utf-8"))
tools_by_id = {}
for element in tools.get("elements", []):
    key = element.get("id") or ""
    if key:
        tools_by_id[key] = element
diffs = []
for element in elements:
    other = tools_by_id.get(element["id"])
    if other is None:
        continue
    if other.get("bounds_px") != element["bounds_px"]:
        diffs.append((element["id"], element["bounds_px"], other.get("bounds_px")))

print("problems:", problems or "none")
print("tools comparison: shared ids", sum(1 for e in elements if e["id"] in tools_by_id),
      "geometry diffs", len(diffs))
for diff in diffs[:10]:
    print("  diff", diff)
print("xml bounds unique:", len(xml_bounds))
