"""Synthetic APKs for the structural gate. None are runnable Android apps."""
import hashlib
import struct
import tempfile
import unittest
import warnings
import zipfile
import zlib
from pathlib import Path
from unittest.mock import patch

import verify


def dex(*classes, marker=0):
    # Minimal little-endian DEX tables with one type and one string per class.
    n = len(classes)
    buf = bytearray(112 + 40 * n)
    buf[:8] = b"dex\n035\0"
    struct.pack_into("<IIII", buf, 56, n, 112, n, 112 + 4 * n)
    struct.pack_into("<II", buf, 96, n, 112 + 8 * n)
    for i, name in enumerate(classes):
        struct.pack_into("<I", buf, 112 + 4 * i, len(buf))
        struct.pack_into("<I", buf, 112 + 4 * (n + i), i)
        struct.pack_into("<II", buf, 112 + 8 * n + 32 * i, i, marker)
        full = verify.ROOT + name.encode() + b";"
        buf.extend(bytes([len(full)]) + full + b"\0")
    struct.pack_into("<III", buf, 32, len(buf), 112, 0x12345678)
    buf[12:32] = hashlib.sha1(buf[32:]).digest()
    struct.pack_into("<I", buf, 8, zlib.adler32(buf[12:]))
    return bytes(buf)


def write(path, items):
    with zipfile.ZipFile(path, "w") as apk:
        for name, data in items.items():
            apk.writestr(name, data)


class GateTests(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.old, self.new = (Path(temp.name) / f for f in ("old.apk", "new.apk"))
        self.base = {"classes4.dex": dex("ui/CrystalTvKt", "ui/LabActivity", "MainActivity"),
                     "classes2.dex": dex("module/shaders/EasuProgram"),
                     "classes13.dex": dex("playback/PlaybackController"),
                     "assets/a": b"a", "res/raw/b": b"b", "AndroidManifest.xml": b"x",
                     "META-INF/a.version": b"1", "META-INF/CERT.SF": b"old"}
        self.candidate = {**self.base, "classes13.dex": dex("playback/PlaybackController", marker=1),
                          "classes17.dex": dex("uhd/vpp/Probe", "uhd/vpp/Probe$Inner"),
                          "META-INF/CERT.SF": b"new"}

    def run_gate(self):
        write(self.old, self.base)
        write(self.new, self.candidate)
        with patch.object(verify, "BASE_SHA256", hashlib.sha256(self.old.read_bytes()).hexdigest()):
            return verify.verify(self.old, self.new)

    def test_changes_confined_to_expected_files(self):
        result = self.run_gate()
        self.assertEqual(result["preservedUiClasses"], 3)
        self.assertEqual(result["addedVppClasses"], 2)
        self.assertEqual(result["changedDex"], ["classes13.dex"])

    def test_protected_entries(self):
        for name in ("classes4.dex", "AndroidManifest.xml", "assets/a", "res/raw/b",
                     "META-INF/a.version", "classes18.dex", "assets/test.SF"):
            with self.subTest(name), patch.dict(self.candidate, {name: b"changed"}):
                with self.assertRaises(ValueError):
                    self.run_gate()
        for name in ("classes17.dex", "assets/a"):
            with patch.dict(self.candidate):
                del self.candidate[name]
                with self.assertRaises(ValueError):
                    self.run_gate()

    def test_bad_dex_or_namespace(self):
        for name, data in (("classes17.dex", dex("ui/Lookalike")),
                           ("classes17.dex", dex("uhd/vpp2/Other")),
                           ("classes17.dex", dex("uhd/vpp/X")[:-1]),
                           ("classes2.dex", dex("module/shaders/Other"))):
            with self.subTest(name), patch.dict(self.candidate, {name: data}):
                with self.assertRaises(ValueError):
                    self.run_gate()

    def test_ui_cannot_share_rewritten_dex(self):
        self.base["classes2.dex"] = dex("ui/LabActivity")
        self.candidate["classes2.dex"] = dex("ui/LabActivity", marker=1)
        with self.assertRaisesRegex(ValueError, "UI"):
            self.run_gate()

    def test_wrong_base_and_duplicate_entry(self):
        write(self.old, self.base)
        with self.assertRaisesRegex(ValueError, "wrong"):
            verify.verify(self.old, self.new)
        write(self.new, self.candidate)
        with warnings.catch_warnings(), zipfile.ZipFile(self.new, "a") as apk:
            warnings.simplefilter("ignore", UserWarning)
            apk.writestr("assets/a", b"a")
        with patch.object(verify, "BASE_SHA256", hashlib.sha256(self.old.read_bytes()).hexdigest()):
            with self.assertRaisesRegex(ValueError, "duplicate"):
                verify.verify(self.old, self.new)


if __name__ == "__main__":
    unittest.main()
