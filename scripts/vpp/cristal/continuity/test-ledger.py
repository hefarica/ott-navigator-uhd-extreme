"""Non-regression checks without a private APK or workbook."""
from pathlib import Path
import sys
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
from ledger import BASE_SHA256, METRICS, validate_plan, validate_signed


class TrialControlTest(unittest.TestCase):
    def setUp(self):
        self.profiles = []
        lab = {}
        for i in range(36):
            p = dict(lab=i // 12, id="P" + str((i % 12) / 2), genericSec=8, requestedSec=33,
                     targetMs=27000, startupMs=1500, resumeMs=3000, previous=6, prefetch=5, parallel=1)
            self.profiles.append(p)
            for col, value in zip("BCDEFGHIJK", (p["lab"], p["id"], 8, 33, 27, 1500, 3000, 6, 5, 1)):
                lab[f"{col}{i+7}"] = value
        self.book = {"Continuidad": dict(C19=BASE_SHA256, E18=10, C25="cert", B20="C1", B22="F6",
                                        E20=11, E22=12, C21="1"*64, C23="2"*64),
                     "LABcandidato": lab, "FPSauto": {f"B{i}": v for i, v in enumerate(METRICS, 7)}}

    def test_plan(self):
        validate_plan(self.book, self.profiles, 10, "cert")
        for sheet, cell, bad in (("LABcandidato", "J42", 7), ("LABcandidato", "K7", 2),
                                 ("LABcandidato", "C49", "P6"), ("LABcandidato", "D14", None),
                                 ("Continuidad", "C19", "3"*64), ("FPSauto", "B10", "track_fps")):
            with self.subTest(cell=cell):
                actual = dict(self.book)
                actual[sheet] = {**actual[sheet], cell: bad}
                with self.assertRaises(ValueError):
                    validate_plan(actual, self.profiles, 10, "cert")

    def test_signed_copy(self):
        validate_signed(self.book, "C1", 11, "1"*64)
        validate_signed(self.book, "F6", 12, "2"*64)
        for stage, size, digest in (("F2", 11, "1"*64), ("C1", 11, "2"*64), ("F6", 11, "2"*64)):
            with self.assertRaises(ValueError):
                validate_signed(self.book, stage, size, digest)


if __name__ == "__main__":
    unittest.main()
