"""Compare literal values in the trial workbook with the actual build inputs and output."""
import re
from verify import BASE_SHA256, check

SHEETS = {"Continuidad", "LABcandidato", "FPSauto"}
METRICS = ("provider_fps", "track_fps", "pts_observed_fps", "panel_hz")


def validate_plan(sheets, profiles, base_size, certificate):
    manifest = sheets["Continuidad"]
    check(manifest.get("C19") == BASE_SHA256 and manifest.get("E18") == base_size,
          "restoration copy differs from Continuidad")
    check(manifest.get("C25") == certificate, "certificate differs from Continuidad")
    for i, metric in enumerate(METRICS, 7):
        check(sheets["FPSauto"].get(f"B{i}") == metric, f"FPSauto B{i}")
    lab = sheets["LABcandidato"]
    check(len(profiles) == 36, "expected 3 x 12 LAB records")
    for i, p in enumerate(profiles, 7):
        check(p["targetMs"] % 1000 == 0, "expected whole seconds")
        row = (p["lab"], p["id"], p["genericSec"], p["requestedSec"], p["targetMs"] // 1000,
               p["startupMs"], p["resumeMs"], p["previous"], p["prefetch"], p["parallel"])
        for column, value in zip("BCDEFGHIJK", row):
            cell = f"{column}{i}"
            check(lab.get(cell) == value, "LABcandidato " + cell)
    # Reject an unexpected profile even after the footer containing totals.
    for cell, value in lab.items():
        if re.fullmatch(r"C[0-9]+", cell) and int(cell[1:]) > 42:
            check(value == "", "unexpected extra profile " + cell)


def validate_signed(sheets, stage, size, sha256):
    book = sheets["Continuidad"]
    row = {"C1": 20, "F6": 22}.get(stage)
    check(row is not None and book.get(f"B{row}") == stage, "unregistered trial")
    check(book.get(f"E{row}") == size and book.get(f"C{row + 1}") == sha256,
          "signed APK differs from the trial workbook")
    check(sha256 not in (BASE_SHA256, book.get("C23" if stage == "C1" else "C21")),
          "same APK registered for different trials")
