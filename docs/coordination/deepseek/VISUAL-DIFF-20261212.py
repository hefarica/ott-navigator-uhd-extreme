"""t128 v3 — final region/element visual diff with full-resolution boxes."""
import hashlib
import io
import json
import os

import numpy as np
from PIL import Image, ImageDraw

REPO = r"C:\Users\HFRC\Documents\Craft Anything\ott-navigator-1-6-9-4-1\app\port"
DOCS = os.path.join(REPO, "docs")
OUT = os.path.join(DOCS, "coordination", "deepseek")
EMU = os.path.join(DOCS, "devices", "emulator-ott33")
ORIG = os.path.join(EMU, "t86-home-16x9", "home-1280x720.png")
CAND = os.path.join(EMU, "t89-16x9", "h720-1280x720", "home.png")

REGIONS = {
    "rail": (0, 0, 48, 720),
    "clock_date": (1000, 25, 1255, 100),
    "main_tiles": (490, 275, 840, 395),
    "secondary": (545, 550, 790, 635),
    "bg_left_sample": (60, 120, 380, 600),
    "bg_top_sample": (100, 0, 640, 180),
    "bg_bottom_right_sample": (900, 560, 1260, 700),
}
UI_BOXES = ["rail", "clock_date", "main_tiles", "secondary"]
ELEMENTS = {
    "main_tile1_emision": (500, 275, 590, 395),
    "main_tile2_guia": (615, 275, 710, 395),
    "main_tile3_biblioteca": (735, 275, 835, 395),
    "sec_buscar": (552, 550, 602, 635),
    "sec_radio": (626, 550, 702, 635),
    "sec_ajustes": (725, 550, 780, 635),
    "clock": (1040, 30, 1250, 66),
    "date": (1000, 66, 1250, 100),
    "rail_icon1": (0, 14, 48, 44), "rail_icon2": (0, 60, 48, 98),
    "rail_icon3": (0, 110, 48, 148), "rail_icon4": (0, 160, 48, 200),
    "rail_icon5": (0, 208, 48, 248), "rail_icon6": (0, 260, 48, 298),
    "rail_icon7": (0, 310, 48, 348),
}


def sha256(path):
    return hashlib.sha256(open(path, "rb").read()).hexdigest()


def load(path):
    return np.asarray(Image.open(path).convert("RGB"), dtype=np.float32)


def lum(rgb):
    return 0.299 * rgb[:, :, 0] + 0.587 * rgb[:, :, 1] + 0.114 * rgb[:, :, 2]


def ssim_gray(a, b, window=8):
    c1, c2 = (0.01 * 255) ** 2, (0.03 * 255) ** 2
    values = []
    for y in range(0, a.shape[0] - window + 1, window):
        for x in range(0, a.shape[1] - window + 1, window):
            pa = a[y:y + window, x:x + window].ravel()
            pb = b[y:y + window, x:x + window].ravel()
            ma, mb = pa.mean(), pb.mean()
            va, vb = pa.var(), pb.var()
            cov = ((pa - ma) * (pb - mb)).mean()
            values.append(((2 * ma * mb + c1) * (2 * cov + c2)) /
                          ((ma ** 2 + mb ** 2 + c1) * (va + vb + c2)))
    return float(np.mean(values)) if values else float("nan")


def hist_corr(a, b):
    ha, _ = np.histogram(a, bins=64, range=(0, 255))
    hb, _ = np.histogram(b, bins=64, range=(0, 255))
    ha, hb = ha.astype(float), hb.astype(float)
    if ha.std() == 0 or hb.std() == 0:
        return float("nan")
    return float(np.corrcoef(ha, hb)[0, 1])


def runs(profile, min_value):
    count, inside = 0, False
    for value in profile:
        if value > min_value and not inside:
            count += 1
            inside = True
        elif value <= min_value:
            inside = False
    return count


def ink_of(gray):
    threshold = max(60.0, float(np.median(gray)) + 45.0)
    return gray > threshold, threshold


def describe(mask, gray):
    if mask.sum() == 0:
        return None
    ys, xs = np.nonzero(mask)
    bbox = [int(xs.min()), int(ys.min()), int(xs.max()), int(ys.max())]
    width, height = bbox[2] - bbox[0] + 1, bbox[3] - bbox[1] + 1
    row_profile = mask.sum(axis=1)
    gaps, start = [], None
    for index, value in enumerate(row_profile):
        if value == 0 and start is None:
            start = index
        elif value > 0 and start is not None:
            gaps.append((index - start, start, index))
            start = None
    split = None
    if gaps:
        length, gap_start, gap_end = max(gaps)
        if length >= 4 and gap_start > 5:
            split = gap_end
    return {
        "bbox": bbox, "width": width, "height": height,
        "ink_pixels": int(mask.sum()),
        "fill_ratio": round(float(mask.sum()) / (width * height), 3),
        "mean_gray": round(float(gray[mask].mean()), 1),
        "row_runs": runs(row_profile, max(2, int(0.04 * width))),
        "text_split_y": None if split is None else int(split),
        "icon_bbox": None if split is None else [bbox[0], bbox[1], bbox[2],
                                                 min(bbox[3], split - 1)],
        "text_bbox": None if split is None else [bbox[0], split, bbox[2], bbox[3]],
    }


def element_metrics(orig, cand, box):
    x0, y0, x1, y1 = box
    a_rgb, b_rgb = orig[y0:y1, x0:x1], cand[y0:y1, x0:x1]
    ga, gb = lum(a_rgb), lum(b_rgb)
    ia, ta = ink_of(ga)
    ib, tb = ink_of(gb)
    inter = np.logical_and(ia, ib).sum()
    union = np.logical_or(ia, ib).sum()
    def mean_rgb(mask, rgb):
        return None if mask.sum() == 0 else [round(float(v), 1) for v in rgb[mask].mean(axis=0)]
    return {
        "box": list(box), "threshold": [round(ta, 1), round(tb, 1)],
        "mae": round(float(np.abs(ga - gb).mean()), 2),
        "ink_iou": round(float(inter) / union, 3) if union else 0.0,
        "ink_rgb_orig": mean_rgb(ia, a_rgb), "ink_rgb_cand": mean_rgb(ib, b_rgb),
        "orig": describe(ia, ga), "cand": describe(ib, gb),
    }


def region_metrics(orig, cand, box):
    x0, y0, x1, y1 = box
    a, b = orig[y0:y1, x0:x1], cand[y0:y1, x0:x1]
    ga, gb = lum(a), lum(b)
    ia, ta = ink_of(ga)
    ib, tb = ink_of(gb)
    inter = np.logical_and(ia, ib).sum()
    union = np.logical_or(ia, ib).sum()
    def centroid(mask):
        ys, xs = np.nonzero(mask)
        return [round(float(xs.mean()), 1), round(float(ys.mean()), 1)] if len(xs) else None
    ca, cb = centroid(ia), centroid(ib)
    union_mask = np.logical_or(ia, ib)
    return {
        "box": list(box),
        "mae": round(float(np.abs(a - b).mean()), 2),
        "fg_mae": round(float(np.abs(ga - gb)[union_mask].mean()), 2) if union_mask.any() else None,
        "union_ink_pixels": int(union_mask.sum()),
        "rmse": round(float(np.sqrt(((a - b) ** 2).mean())), 2),
        "ssim": round(ssim_gray(ga, gb), 4),
        "hist_corr": round(hist_corr(ga, gb), 4),
        "mean_rgb_orig": [round(float(v), 1) for v in a.reshape(-1, 3).mean(axis=0)],
        "mean_rgb_cand": [round(float(v), 1) for v in b.reshape(-1, 3).mean(axis=0)],
        "threshold": [round(ta, 1), round(tb, 1)],
        "ink_pixels_orig": int(ia.sum()), "ink_pixels_cand": int(ib.sum()),
        "ink_iou": round(float(inter) / union, 3) if union else 0.0,
        "ink_centroid_orig": ca, "ink_centroid_cand": cb,
        "ink_centroid_delta_px": None if not ca or not cb else
        [round(cb[0] - ca[0], 1), round(cb[1] - ca[1], 1)],
        "ink_mean_gray_orig": round(float(ga[ia].mean()), 1) if ia.any() else None,
        "ink_mean_gray_cand": round(float(gb[ib].mean()), 1) if ib.any() else None,
        "ink_rgb_orig": ([round(float(v), 1) for v in a[ia].mean(axis=0)]
                         if ia.any() else None),
        "ink_rgb_cand": ([round(float(v), 1) for v in b[ib].mean(axis=0)]
                         if ib.any() else None),
    }


def main():
    orig, cand = load(ORIG), load(CAND)
    assert orig.shape == cand.shape == (720, 1280, 3)
    go, gc = lum(orig), lum(cand)
    result = {
        "task": "t128",
        "inputs": {
            "original": {"path": ORIG, "sha256": sha256(ORIG), "size": os.path.getsize(ORIG)},
            "candidate": {"path": CAND, "sha256": sha256(CAND), "size": os.path.getsize(CAND)},
            "shape": [1280, 720],
        },
        "global": {
            "mae": round(float(np.abs(orig - cand).mean()), 2),
            "rmse": round(float(np.sqrt(((orig - cand) ** 2).mean())), 2),
            "ssim_gray": round(ssim_gray(go, gc), 4),
            "hist_corr_gray": round(hist_corr(go, gc), 4),
            "mean_rgb_orig": [round(float(v), 1) for v in orig.reshape(-1, 3).mean(axis=0)],
            "mean_rgb_cand": [round(float(v), 1) for v in cand.reshape(-1, 3).mean(axis=0)],
        },
        "regions": {name: region_metrics(orig, cand, box) for name, box in REGIONS.items()},
        "elements": {name: element_metrics(orig, cand, box) for name, box in ELEMENTS.items()},
    }
    mask = np.ones(orig.shape[:2], dtype=bool)
    for name in UI_BOXES:
        x0, y0, x1, y1 = REGIONS[name]
        mask[y0:y1, x0:x1] = False
    a_bg, b_bg = go[mask], gc[mask]
    result["background_outside_ui"] = {
        "pixels": int(mask.sum()),
        "share_of_frame": round(float(mask.mean()), 3),
        "mae": round(float(np.abs(a_bg - b_bg).mean()), 2),
        "rmse": round(float(np.sqrt(((a_bg - b_bg) ** 2).mean())), 2),
        "mean_gray_orig": round(float(a_bg.mean()), 1),
        "mean_gray_cand": round(float(b_bg.mean()), 1),
        "p99_gray_cand": round(float(np.percentile(b_bg, 99)), 1),
    }

    diff = np.clip(np.abs(go - gc) * 6.0, 0, 255).astype(np.uint8)
    panel = np.zeros((720, 3840, 3), dtype=np.uint8)
    panel[:, 0:1280] = orig.astype(np.uint8)
    panel[:, 1280:2560] = cand.astype(np.uint8)
    panel[:, 2560:3840] = np.stack([diff] * 3, axis=2)
    image = Image.fromarray(panel)
    draw = ImageDraw.Draw(image)
    for index, label in enumerate(["ORIGINAL 1280x720", "CANDIDATE 1280x720", "|DIFF| x6"]):
        draw.text((10 + index * 1280, 4), label, fill=(0, 255, 0))
    for name, (x0, y0, x1, y1) in REGIONS.items():
        color = (0, 255, 255) if name in UI_BOXES else (255, 128, 0)
        for offset in (0, 1280, 2560):
            draw.rectangle([offset + x0, y0, offset + x1, y1], outline=color, width=2)
    for name, (x0, y0, x1, y1) in ELEMENTS.items():
        for offset in (0, 1280, 2560):
            draw.rectangle([offset + x0, y0, offset + x1, y1], outline=(255, 0, 255), width=1)
    panel_path = os.path.join(OUT, "VISUAL-DIFF-20261212.png")
    image.save(panel_path)

    crops = [("rail", (0, 0, 64, 400)), ("clock_date", (1000, 25, 1255, 100)),
             ("main_tiles", (490, 275, 840, 395)), ("secondary", (545, 550, 790, 635))]
    parts = []
    for name, (x0, y0, x1, y1) in crops:
        width, height = (x1 - x0) * 2, (y1 - y0) * 2
        a = Image.fromarray(orig[y0:y1, x0:x1].astype(np.uint8)).resize((width, height),
                                                                       Image.NEAREST)
        b = Image.fromarray(cand[y0:y1, x0:x1].astype(np.uint8)).resize((width, height),
                                                                       Image.NEAREST)
        strip = Image.new("RGB", (width, height * 2 + 20), (0, 0, 0))
        strip.paste(a, (0, 20))
        strip.paste(b, (0, height + 20))
        d = ImageDraw.Draw(strip)
        d.text((2, 3), "%s  original(top)/candidate(bottom) x2" % name, fill=(0, 255, 0))
        parts.append(strip)
    total_width = sum(p.width for p in parts) + 10 * (len(parts) - 1)
    zoom = Image.new("RGB", (total_width, max(p.height for p in parts)), (0, 0, 0))
    offset = 0
    for part in parts:
        zoom.paste(part, (offset, 0))
        offset += part.width + 10
    zoom_path = os.path.join(OUT, "VISUAL-DIFF-20261212-zoom.png")
    zoom.save(zoom_path)

    result["artifacts"] = {"diff_png": panel_path, "diff_png_sha256": sha256(panel_path),
                           "zoom_png": zoom_path, "zoom_png_sha256": sha256(zoom_path)}
    with io.open(os.path.join(OUT, "VISUAL-DIFF-20261212.json"), "w", encoding="utf-8") as fh:
        json.dump(result, fh, ensure_ascii=False, indent=1)
    print("ok")
    print(json.dumps(result["background_outside_ui"], ensure_ascii=False))
    for name, e in result["elements"].items():
        o, c = e["orig"], e["cand"]
        def short(x):
            return "none" if not x else "ink=%d %dx%d fill=%.2f gray=%.0f rows=%d" % (
                x["ink_pixels"], x["width"], x["height"], x["fill_ratio"], x["mean_gray"],
                x["row_runs"])
        print("%-22s iou=%.3f | orig %s | cand %s" % (name, e["ink_iou"], short(o), short(c)))


if __name__ == "__main__":
    main()
