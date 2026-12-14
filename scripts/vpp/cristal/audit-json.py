"""Audit tracked JSON from a Git worktree. Counts refer to files, not individual tokens.

Run from the checkout, optionally with file/directory paths relative to the current directory.
Exit status: 0 clean, 1 findings, 2 unavailable inventory or empty selection.
"""
import argparse
from collections import Counter
import json
import math
import os
from pathlib import Path
import re
import subprocess
import sys


CATEGORIES = ("documentation_evidence", "runtime", "tool")
COUNTS = ("files", "metadata", "configs", "problemFiles", "invalid", "duplicateKeys",
          "nonFinite", "bom", "unreadable", "redactedPaths")
HISTORY = {"docs", "doc", "documentation", "evidence", "evidencias", "reports", "receipts",
           "outputs", "archive", "history", "historical", "captures", "traces", "measurements"}
TOOLS = {"scripts", "tools", "test", "tests", "androidtest", "fixtures", ".github", "buildsrc"}
SENSITIVE = re.compile(
    r"secret|token|password|passwd|credential|cookie|private|sensitive|auth|keystore|service.account|"
    r"google.services|session|account|profile|playlist|subscriber|customer|device.id|user|"
    r"api.?key|access.?key|https?|(?:\d{1,3}\.){3}\d{1,3}|\d{9}|[a-f0-9]{16}|[a-z0-9]{32}",
    re.I)


def classify(path):
    dirs = set(x.lower() for x in path.parts[:-1])
    words = set(re.split("[^a-z0-9]+", path.stem.lower()))
    metadata = bool(words & {"metadata", "meta", "manifest"} or
                    "metadata" in path.stem.lower() or "metadata" in dirs)
    config = bool((dirs | words) & {"config", "configs", "configuration", "settings", "preferences"})
    # A historical copy of settings or an Android build manifest is evidence, never runtime input.
    if dirs & HISTORY or words & {"receipt", "report", "evidence", "snapshot", "recibo", "medicion"}:
        return CATEGORIES[0], metadata, False
    if dirs & TOOLS:
        return "tool", metadata, config
    if dirs & {"assets", "runtime", "res", "raw"} or config:
        return "runtime", metadata, config
    return "tool", metadata, False


def public_name(path):
    name = path.as_posix()
    if (path.is_absolute() or any(p.startswith(".") for p in path.parts)
            or not re.fullmatch(r"[a-zA-Z0-9_./-]{1,200}", name) or SENSITIVE.search(name)):
        return None
    return name


def inspect_bytes(raw):
    issues = set()
    if raw.startswith((b"\xef\xbb\xbf", b"\xff\xfe", b"\xfe\xff", b"\x00\x00\xfe\xff")):
        issues.add("bom")

    def pairs(items):
        if len({k for k, _ in items}) != len(items):
            issues.add("duplicateKeys")

    def number(token):
        if not math.isfinite(float(token)):
            issues.add("nonFinite")

    try:
        json.loads(raw.decode("utf-8-sig"), object_pairs_hook=pairs, parse_int=lambda _: 0,
                   parse_float=number, parse_constant=number)
    except (ValueError, RecursionError):
        issues.add("invalid")
    return issues


def tracked(requested):
    def git(*args):
        return subprocess.run(["git", *args], stdout=subprocess.PIPE, stderr=subprocess.DEVNULL,
                              check=True).stdout.decode("utf-8")

    root = Path(git("rev-parse", "--show-toplevel").rstrip("\r\n")).resolve()
    selected = {Path(os.path.abspath(p)) for p in requested}
    names = git("-C", str(root), "ls-files", "-z", "--", "*.json").split("\0")
    for name in sorted(set(names) - {""}):
        path = Path(name)
        file = root / path
        if selected and file not in selected and selected.isdisjoint(file.parents):
            continue
        try:
            # Refuse symlinks and junctions that might pull private, untracked data into the scan.
            if file.resolve() != file or not file.is_file():
                raise OSError
            issues = inspect_bytes(file.read_bytes())
        except (OSError, RuntimeError):
            issues = {"unreadable"}
        yield path, issues


def aggregate(rows):
    counts = {category: Counter() for category in CATEGORIES}
    problems = []
    for path, issues in rows:
        category, metadata, config = classify(path)
        c = counts[category]
        c.update(files=1, metadata=int(metadata), configs=int(config))
        if issues:
            c.update(issues)
            c["problemFiles"] += 1
            name = public_name(path)
            if name:
                problems.append(dict(path=name, category=category, issues=sorted(issues)))
            else:
                c["redactedPaths"] += 1

    def record(c):
        return {key: c[key] for key in COUNTS}

    return dict(summary=[record(sum(counts.values(), Counter()))],
                categories=[dict(category=k, **record(v)) for k, v in counts.items()],
                problems=problems)


def self_test():
    rows = [("docs/config/settings.json", b'{"x":[{"foo":1,"foo":2}]}'),
            ("app/src/main/assets/config/metadata.json", b'\xef\xbb\xbf[NaN,Infinity,-Infinity]'),
            ("tools/secret.json", b'{invalid'), ("scripts/test.json", b'[1e999]'),
            ("outputs/output-metadata.json", b'{"a":1}')]
    result = aggregate((Path(k), inspect_bytes(v)) for k, v in rows)
    totals = result["summary"][0]
    if (tuple(totals[k] for k in COUNTS) != (5, 2, 1, 4, 1, 1, 2, 1, 0, 1)
            or [r["files"] for r in result["categories"]] != [2, 1, 2]
            or any(public_name(Path(x)) for x in ("../a.json", "a@b.json", "keys/token.json",
                                                 "http://example.invalid/key.json"))
            or "secret" in json.dumps(result)):
        raise ValueError


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--self-test", action="store_true")
    parser.add_argument("paths", nargs="*")
    args = parser.parse_args()
    try:
        if args.self_test:
            self_test()
            print(json.dumps({"selfTest": [{"passed": True}]}))
            return 0
        result = aggregate(tracked(args.paths))
    except (ValueError, OSError, subprocess.SubprocessError):
        print(json.dumps({"errors": [{"code": "SELF_TEST" if args.self_test else "INVENTORY"}]}))
        return 2
    print(json.dumps(result, ensure_ascii=True))
    totals = result["summary"][0]
    return int(totals["problemFiles"] > 0) if totals["files"] else 2


if __name__ == "__main__":
    sys.exit(main())
