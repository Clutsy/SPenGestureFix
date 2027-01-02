#!/usr/bin/env python3
"""Build the embedded Air Command wheel theme pack for SPGF.

The input is a folder of third-party Air Command theme APKs (one APK per
theme, often grouped in family sub-folders).  Every APK only overrides two
drawables of Samsung's Air Command window:

  * res/drawable-*/airbutton_global_bg.png     - the fan artwork
  * res/drawable-*/airbutton_global_center.png - the center close button

The script extracts those two files, keeps the highest-density variant,
deduplicates identical artwork across themes, recompresses everything to
small lossy WebP (420 px backgrounds, 192 px center buttons) and writes
app/src/main/assets/wheel_themes/index.json plus the image files.

Usage:
    python scripts/build_wheel_themes.py ["C:\\path\\to\\AirCommand Themes"]
"""

from __future__ import annotations

import hashlib
import io
import json
import os
import re
import shutil
import sys
import zipfile
from collections import Counter

import numpy as np
from PIL import Image

PROJECT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT_DIR = os.path.join(PROJECT, "app", "src", "main", "assets", "wheel_themes")
DEFAULT_THEMES_DIR = r"C:\Users\Privato\Desktop\AirCommand Themes"

# Compression settings: tuned to keep the whole 229-theme pack around 3 MB
# while staying sharp at the 196dp wheel window on xxhdpi screens.
BG_MAX_SIDE = 420
BG_QUALITY = 68
CENTER_MAX_SIDE = 192
CENTER_QUALITY = 72
ALPHA_QUALITY = 50
WEBP_METHOD = 6

# Wheel geometry in the original 588 px (196 dp) theme canvas.  The center
# button sits at (285, 310) px; the action arc runs from 159° to -8° at a
# radius of 200 px, matching the authentic Air Command button stops.
CANVAS_PX = 588.0
CENTER_PX = (285.0, 310.0)
RING_RADIUS_PX = 200.0
FIRST_ANGLE_DEG = 159.0
LAST_ANGLE_DEG = -8.0

DENSITY_RANK = (("xxhdpi", 5), ("480dpi", 5), ("xhdpi", 4), ("hdpi", 3), ("mdpi", 2))

CATEGORY_ORDER = ["Note 2 & 3", "Cut-Out", "Note Series", "Sibinn", "Note 4 & DN4"]


def category_for(rel_path: str) -> str:
    parts = rel_path.replace("\\", "/").split("/")
    top = parts[0]
    if top.startswith("NOTE 4"):
        return "Note 4 & DN4"
    if len(parts) > 2:
        sub = parts[1]
        if sub == "Cut-Out Series":
            return "Cut-Out"
        if sub == "Note Series":
            return "Note Series"
        if sub.startswith("Sibinn"):
            return "Sibinn"
        if sub == "Tablet":
            return "Tablet"
    return "Note 2 & 3"


def load_apk_drawables(path: str) -> dict[str, bytes]:
    """Return the highest-density copy of every airbutton drawable in the APK."""
    result: dict[str, tuple[int, bytes]] = {}
    with zipfile.ZipFile(path) as apk:
        for name in apk.namelist():
            if "/airbutton_global_" not in name or not name.lower().endswith(".png"):
                continue
            base = os.path.basename(name)
            rank = 0
            if "drawable/" in name:
                rank = 6
            else:
                for density, weight in DENSITY_RANK:
                    if density in name:
                        rank = weight
                        break
            if base not in result or rank > result[base][0]:
                result[base] = (rank, apk.read(name))
    return {k: v[1] for k, v in result.items()}


def display_name_for(file_name: str) -> str:
    base = file_name[:-4] if file_name.lower().endswith(".apk") else file_name
    base = re.sub(r"-(signed|sibinn)$", "", base, flags=re.IGNORECASE)
    base = base.replace("_", " ").strip()
    return base or file_name


def slugify(value: str) -> str:
    slug = re.sub(r"[^a-z0-9]+", "_", value.lower()).strip("_")
    return slug or "theme"


def alpha_at(alpha: np.ndarray, x588: float, y588: float) -> int:
    h, w = alpha.shape
    x = int(round(x588 * w / CANVAS_PX))
    y = int(round(y588 * h / CANVAS_PX))
    if 0 <= x < w and 0 <= y < h:
        return int(alpha[y, x])
    return 0


def classify_and_light(bg: Image.Image, has_center: bool) -> tuple[str, bool]:
    """Return (mode, light).

    mode:
      plain   - clean fan artwork plus a separate center-button image
      outline - transparent fan artwork with no center image (icons on top)
      baked   - artwork with icons/center already painted in (disc buttons)
    light is True when the fan is bright enough to need dark icons.
    """
    if has_center:
        return "plain", is_light_fan(bg)
    alpha = np.asarray(bg)[:, :, 3]
    cx, cy = CENTER_PX
    opaque = 0
    total = 0
    for radius in (150.0, 235.0):
        for ang in (170, 150, 130, 110, 90, 70, 50, 30, 10, -10):
            theta = np.radians(ang)
            total += 1
            if alpha_at(alpha, cx + radius * np.cos(theta), cy - radius * np.sin(theta)) > 40:
                opaque += 1
    if opaque / max(total, 1) < 0.35:
        return "outline", False
    return "baked", False


def is_light_fan(bg: Image.Image) -> bool:
    """Average luminance of the pixels the action icons sit on."""
    arr = np.asarray(bg).astype(np.float32)
    h, w = arr.shape[:2]
    cx, cy = CENTER_PX
    colors = []
    for index in range(5):
        ang = np.radians(FIRST_ANGLE_DEG + (LAST_ANGLE_DEG - FIRST_ANGLE_DEG) * index / 4.0)
        px = (cx + RING_RADIUS_PX * np.cos(ang)) * w / CANVAS_PX
        py = (cy - RING_RADIUS_PX * np.sin(ang)) * h / CANVAS_PX
        x0, x1 = max(0, int(px - 32)), min(w, int(px + 32))
        y0, y1 = max(0, int(py - 32)), min(h, int(py + 32))
        patch = arr[y0:y1, x0:x1]
        if patch.size:
            mask = patch[:, :, 3] > 128
            if mask.any():
                colors.append(patch[mask][:, :3])
    if colors:
        rgb = np.concatenate(colors, axis=0)
        if len(rgb) >= 400:
            lum = (0.2126 * rgb[:, 0] + 0.7152 * rgb[:, 1] + 0.0722 * rgb[:, 2]).mean()
            return bool(lum > 140.0)
    visible = arr[:, :, 3] > 128
    if not visible.any():
        return False
    rgb = arr[visible][:, :3]
    lum = (0.2126 * rgb[:, 0] + 0.7152 * rgb[:, 1] + 0.0722 * rgb[:, 2]).mean()
    return bool(lum > 140.0)


def encode_webp(image: Image.Image, max_side: int, quality: int) -> bytes:
    side = max(image.size)
    if side > max_side:
        scale = max_side / side
        size = (max(1, round(image.size[0] * scale)), max(1, round(image.size[1] * scale)))
        image = image.resize(size, Image.LANCZOS)
    buffer = io.BytesIO()
    image.save(buffer, "WEBP", quality=quality, method=WEBP_METHOD, alpha_quality=ALPHA_QUALITY)
    return buffer.getvalue()


def main() -> int:
    themes_dir = sys.argv[1] if len(sys.argv) > 1 else DEFAULT_THEMES_DIR
    if not os.path.isdir(themes_dir):
        print(f"Theme folder not found: {themes_dir}")
        return 1

    apk_paths = []
    for folder, _dirs, files in os.walk(themes_dir):
        for file in sorted(files):
            if file.lower().endswith(".apk"):
                apk_paths.append(os.path.join(folder, file))
    apk_paths.sort()
    print(f"Found {len(apk_paths)} theme APKs in {themes_dir}")

    if os.path.isdir(OUT_DIR):
        for name in os.listdir(OUT_DIR):
            if name.startswith(("bg_", "center_")) and name.endswith(".webp") or name == "index.json":
                os.remove(os.path.join(OUT_DIR, name))
    else:
        os.makedirs(OUT_DIR, exist_ok=True)

    saved_bg: dict[str, str] = {}
    saved_center: dict[str, str] = {}
    entries: list[dict] = []
    used_ids: set[str] = set()
    name_counts = Counter()

    raw_entries: list[dict] = []
    skipped: list[str] = []

    for path in apk_paths:
        rel = os.path.relpath(path, themes_dir).replace("\\", "/")
        file_name = os.path.basename(path)
        try:
            drawables = load_apk_drawables(path)
            bg_bytes = drawables.get("airbutton_global_bg.png")
            if bg_bytes is None:
                skipped.append(f"{rel} (no background drawable)")
                continue
            bg = Image.open(io.BytesIO(bg_bytes)).convert("RGBA")

            center_file: str | None = None
            center_bytes = drawables.get("airbutton_global_center.png")
            has_center = False
            if center_bytes:
                center_img = Image.open(io.BytesIO(center_bytes)).convert("RGBA")
                if np.asarray(center_img)[:, :, 3].max() > 24:
                    has_center = True
                    center_hash = hashlib.md5(center_bytes).hexdigest()[:10]
                    center_file = saved_center.get(center_hash)
                    if center_file is None:
                        payload = encode_webp(center_img, CENTER_MAX_SIDE, CENTER_QUALITY)
                        center_file = f"center_{center_hash}.webp"
                        with open(os.path.join(OUT_DIR, center_file), "wb") as out:
                            out.write(payload)
                        saved_center[center_hash] = center_file

            bg_hash = hashlib.md5(bg_bytes).hexdigest()[:10]
            bg_file = saved_bg.get(bg_hash)
            if bg_file is None:
                payload = encode_webp(bg, BG_MAX_SIDE, BG_QUALITY)
                bg_file = f"bg_{bg_hash}.webp"
                with open(os.path.join(OUT_DIR, bg_file), "wb") as out:
                    out.write(payload)
                saved_bg[bg_hash] = bg_file

            mode, light = classify_and_light(bg, has_center)
            name = display_name_for(file_name)
            category = category_for(rel)
            name_counts[name] += 1
            raw_entries.append({
                "id_base": slugify(name),
                "name": name,
                "category": category,
                "mode": mode,
                "bg": bg_file,
                "center": center_file,
                "light": light,
            })
        except Exception as exc:  # noqa: BLE001 - keep going, report the bad APK
            skipped.append(f"{rel} ({exc})")

    # Disambiguate duplicated display names (for example Carbon appears both
    # in the main folder and in the Cut-Out series).
    for entry in raw_entries:
        name = entry["name"]
        if name_counts[name] > 1:
            entry["name"] = f"{name} ({entry['category']})"

    category_rank = {cat: index for index, cat in enumerate(CATEGORY_ORDER)}
    raw_entries.sort(key=lambda e: (category_rank.get(e["category"], 99), e["category"], e["name"].lower()))

    for entry in raw_entries:
        theme_id = entry["id_base"]
        if theme_id in used_ids:
            theme_id = slugify(entry["name"])
        suffix = 2
        base_id = theme_id
        while theme_id in used_ids:
            theme_id = f"{base_id}_{suffix}"
            suffix += 1
        used_ids.add(theme_id)
        entries.append({
            "id": theme_id,
            "name": entry["name"],
            "cat": entry["category"],
            "mode": entry["mode"],
            "bg": entry["bg"],
            "center": entry["center"],
            "light": entry["light"],
        })

    index_path = os.path.join(OUT_DIR, "index.json")
    with open(index_path, "w", encoding="utf-8", newline="\n") as out:
        json.dump(entries, out, ensure_ascii=False, separators=(",", ":"))
        out.write("\n")

    total_bytes = sum(
        os.path.getsize(os.path.join(OUT_DIR, f))
        for f in os.listdir(OUT_DIR)
    )
    mode_counts = Counter(e["mode"] for e in entries)
    cat_counts = Counter(e["cat"] for e in entries)
    light_count = sum(1 for e in entries if e["light"])
    print(f"Wrote {len(entries)} themes -> {os.path.relpath(OUT_DIR, PROJECT)}")
    print(f"  backgrounds: {len(saved_bg)} unique, center buttons: {len(saved_center)} unique")
    print(f"  modes: {dict(mode_counts)}  light fans: {light_count}")
    print(f"  categories: {dict(cat_counts)}")
    print(f"  total size: {total_bytes / 1e6:.2f} MB ({len(os.listdir(OUT_DIR))} files)")
    for line in skipped:
        print(f"  skipped: {line}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
