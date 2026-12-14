"""Check Cristal 9.5.6 payload preservation. Verify APK signing separately with apksigner."""
import argparse
import hashlib
import json
import re
import struct
import sys
import zipfile
import zlib
from pathlib import Path

BASE_SHA256 = "a6d71b184e3d5e003e24694ca433730e550ac0791ca7650a1342a9363dc986d0"
ROOT = b"Lcom/hfrc/ottnavigator/uhdextreme/"
ADDED = "classes17.dex"
MUTABLE = {"classes2.dex", "classes13.dex"}
SIGNATURE = re.compile(r"META-INF/(?:MANIFEST\.MF|[^/]+\.(?:SF|RSA|DSA|EC))", re.I)


def check(ok, message):
    if not ok:
        raise ValueError(message)


def descriptors(data):
    """Resolve class_defs → type_ids → string_ids. A UI reference is not a definition."""
    check(len(data) >= 112 and re.fullmatch(rb"dex\n0(?:35|37|38|39|40)\x00", data[:8]), "DEX header")
    check(struct.unpack_from("<III", data, 32) == (len(data), 112, 0x12345678), "DEX layout")
    check(hashlib.sha1(data[32:]).digest() == data[12:32] and
          zlib.adler32(data[12:]) == struct.unpack_from("<I", data, 8)[0], "DEX checksum")

    def table(header, stride):
        count, offset = struct.unpack_from("<II", data, header)
        check(112 <= offset and offset + count * stride <= len(data), "DEX table")

        def read(i):
            check(i < count, "DEX index")
            return struct.unpack_from("<I", data, offset + i * stride)[0]

        return count, read

    _, string_data = table(56, 4)
    _, type_string = table(64, 4)
    count, class_type = table(96, 32)
    names = set()
    for i in range(count):
        start = string_data(type_string(class_type(i)))
        for _ in range(5):  # Skip the ULEB128 UTF-16 length. Compare raw MUTF-8 descriptors.
            check(start < len(data), "DEX string offset")
            start += 1
            if data[start - 1] < 128:
                break
        else:
            raise ValueError("DEX string length")
        name = data[start:data.index(b"\0", start)]
        check(name.startswith(b"L") and name.endswith(b";") and name not in names, "DEX class")
        names.add(name)
    return names


def payload(archive):
    names = archive.namelist()
    check(len(names) == len(set(names)), "duplicate ZIP entry")
    return {n for n in names if not SIGNATURE.fullmatch(n)}


def verify(previous, candidate):
    check(hashlib.sha256(previous.read_bytes()).hexdigest() == BASE_SHA256, "wrong 9.5.6 APK")
    seen, changed, ui = set(), [], 0
    with zipfile.ZipFile(previous) as base, zipfile.ZipFile(candidate) as new:
        entries = payload(base)
        check(ADDED not in entries and payload(new) == entries | {ADDED}, "payload entry mismatch")
        for name in sorted(entries):
            before, after = base.read(name), new.read(name)
            if before != after:
                check(name in MUTABLE, "changed protected file " + name)
                changed.append(name)
            if name.endswith(".dex"):
                classes = descriptors(before)
                seen.update(classes)
                views = {c for c in classes if c.startswith((ROOT + b"ui/", ROOT + b"MainActivity"))}
                ui += len(views)
                if before != after:
                    check(not views, "UI in changed DEX")
                    check(descriptors(after) == classes, "class membership changed in " + name)
        check(ui > 0 and changed, "missing UI baseline or playback changes")
        added = descriptors(new.read(ADDED))
        check(added and not seen.intersection(added), "empty or duplicate VPP classes")
        check(all(re.fullmatch(ROOT + rb"uhd/vpp/(?:[\w$-]+/)*[\w$-]+;", c) for c in added),
              "non-VPP class in added DEX")
    return dict(candidateSha256=hashlib.sha256(candidate.read_bytes()).hexdigest(),
                baseSha256=BASE_SHA256, preservedUiClasses=ui, changedDex=changed,
                addedVppClasses=len(added), unchangedFiles=len(entries) - len(changed))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("previous", type=Path)
    parser.add_argument("candidate", type=Path)
    args = parser.parse_args()
    try:
        print(json.dumps(verify(args.previous, args.candidate)))
        return 0
    except (ValueError, OSError, zipfile.BadZipFile, RuntimeError, zlib.error) as error:
        print("Rejected:", error, file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
