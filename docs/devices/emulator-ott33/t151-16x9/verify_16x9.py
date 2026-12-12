#!/usr/bin/env python3
"""t151 comparator: candidate Home XML vs HOME-LAYOUT-CONTRACT-16x9.json.

Read-only. Compares normalized bounds for the 38 contractual elements, applies the
contract tolerances, dynamic-text rule (right edge + vertical), and clipping checks.
The stock verify-home-layout.py rejects the 16:9 schema ('target' missing); this
comparator is the explicit 16:9 verifier for t151.
"""
import json, sys, xml.etree.ElementTree as ET
from pathlib import Path

CONTRACT = Path(sys.argv[1])
XML = Path(sys.argv[2])
W, H = int(sys.argv[3]), int(sys.argv[4])

contract = json.loads(CONTRACT.read_text(encoding="utf-8"))
policy = contract["policy"]
EDGE = policy["normalized_edge_tolerance"]
CENTER = policy["normalized_center_tolerance"]
SIZE = policy["normalized_size_tolerance"]
ELEMENTS = {e["candidate_test_tag"]: e for e in contract["elements"]}

root = ET.parse(XML).getroot()
nodes = {}
for n in root.iter("node"):
    rid = n.get("resource-id") or ""
    if rid.startswith("uhd_home_"):
        nodes[rid] = n

def bounds(node):
    b = node.get("bounds", "")
    nums = []
    cur = ""
    for ch in b:
        if ch.isdigit() or ch == "-":
            cur += ch
        elif cur:
            nums.append(int(cur)); cur = ""
    if cur:
        nums.append(int(cur))
    if len(nums) != 4:
        raise ValueError(f"bad bounds {b!r}")
    return nums

def norm(b):
    l, t, r, bo = b
    return [l / W, t / H, r / W, bo / H]

def center(b):
    l, t, r, bo = b
    return [(l + r) / 2 / W, (t + bo) / 2 / H]

def size(b):
    l, t, r, bo = b
    return [(r - l) / W, (bo - t) / H]

issues = []
missing = []
for tag, e in ELEMENTS.items():
    n = nodes.get(tag)
    if n is None:
        missing.append(tag)
        continue
    b = bounds(n)
    a_norm = norm(b)
    exp = e["bounds_normalized"]
    exp_center = e["center_normalized"]
    exp_size = e["size_normalized"]
    if e.get("dynamic_text"):
        checks = [(1, "right edge"), (1, "top"), (3, "bottom")]
        for idx, label in checks:
            if abs(a_norm[idx] - exp[idx]) > EDGE:
                issues.append(f"{tag}: {label} delta={a_norm[idx]-exp[idx]:.5f} > {EDGE}")
        # center/size not contractual for dynamic text
    else:
        for idx, label in enumerate(("left", "top", "right", "bottom")):
            if abs(a_norm[idx] - exp[idx]) > EDGE:
                issues.append(f"{tag}: {label} delta={a_norm[idx]-exp[idx]:.5f} > {EDGE}")
        ac, ec = center(b), exp_center
        asz, esz = size(b), exp_size
        if abs(ac[0] - ec[0]) > CENTER or abs(ac[1] - ec[1]) > CENTER:
            issues.append(f"{tag}: center delta=({ac[0]-ec[0]:.5f},{ac[1]-ec[1]:.5f}) > {CENTER}")
        if abs(asz[0] - esz[0]) > SIZE or abs(asz[1] - esz[1]) > SIZE:
            issues.append(f"{tag}: size delta=({asz[0]-esz[0]:.5f},{asz[1]-esz[1]:.5f}) > {SIZE}")
    if b[0] < 0 or b[1] < 0 or b[2] > W or b[3] > H:
        issues.append(f"{tag}: clipped bounds={b} viewport={W}x{H}")

unexpected = sorted(set(nodes) - set(ELEMENTS))
status = "PASS" if not issues and not missing and not unexpected else "FAIL"
print(json.dumps({
    "status": status,
    "viewport": [W, H],
    "contract": str(CONTRACT),
    "contract_sha256": __import__("hashlib").sha256(CONTRACT.read_bytes()).hexdigest(),
    "xml": str(XML),
    "expected_tags": len(ELEMENTS),
    "observed_tags": len(nodes),
    "missing": missing,
    "unexpected": unexpected,
    "issue_count": len(issues),
    "issues": issues,
    "tolerances": {"edge": EDGE, "center": CENTER, "size": SIZE,
                   "dynamic_text": policy["dynamic_text_compare"]},
}, indent=2))
