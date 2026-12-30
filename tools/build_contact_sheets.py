#!/usr/bin/env python3
"""T-206 / T-505 QA contact sheets and gate crops.

Input : the artifacts written by QaCalibrationHarnessTest (exports/<id>.jpg, previews/<id>.png,
        manifest.csv), pulled from the emulator to artifacts/qa/qa (or any directory given).
Output: docs/qa/evidence/kalibrasi/ with
        - contact-sheet-ekspor.jpg, contact-sheet-pratinjau.jpg
        - contact-sheet-chat.jpg   (longest side 1280 px + JPEG quality 70 simulation)
        - contact-sheet-crop6.jpg  (6% cropped from every edge of the export)
        - 100-*.jpg review crops at 100% scale (no resampling) for legibility gates.

Only synthetic "CONTOH" documents from testdata/samples are involved.
"""
from __future__ import annotations

import argparse
import shutil
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
DEFAULT_SRC = ROOT / "artifacts" / "qa" / "qa"
DEFAULT_OUT = ROOT / "docs" / "qa" / "evidence" / "kalibrasi"

BG = (238, 240, 242)
CARD_BG = (32, 34, 38)
LABEL = (20, 24, 28)


def label_font(size: int = 18):
    for name in ("arial.ttf", "DejaVuSans.ttf", "segoeui.ttf"):
        try:
            return ImageFont.truetype(name, size)
        except OSError:
            continue
    return ImageFont.load_default()


def build_chat_sim(export_path: Path, out_path: Path) -> Image.Image:
    """Simulate chat-app compression: longest side 1280 px, JPEG quality 70."""
    with Image.open(export_path) as im:
        im = im.convert("RGB")
        longest = max(im.size)
        if longest > 1280:
            scale = 1280 / longest
            im = im.resize((max(1, round(im.width * scale)), max(1, round(im.height * scale))), Image.LANCZOS)
        im.save(out_path, "JPEG", quality=70, optimize=True)
    with Image.open(out_path) as check:
        return check.convert("RGB")


def crop6(export_path: Path) -> Image.Image:
    """Crop 6% from each edge, as an attacker would to remove the ribbon."""
    with Image.open(export_path) as im:
        im = im.convert("RGB")
        dx = round(im.width * 0.06)
        dy = round(im.height * 0.06)
        return im.crop((dx, dy, im.width - dx, im.height - dy))


def contact_sheet(items: list[tuple[str, Image.Image]], out_path: Path, title: str,
                  columns: int = 4, cell_w: int = 360, cell_h: int = 290) -> None:
    pad = 14
    label_h = 30
    header_h = 46
    rows = (len(items) + columns - 1) // columns
    width = columns * cell_w + (columns + 1) * pad
    height = header_h + rows * (cell_h + label_h + pad) + pad
    sheet = Image.new("RGB", (width, height), BG)
    draw = ImageDraw.Draw(sheet)
    font = label_font(18)
    title_font = label_font(24)
    draw.text((pad, 10), title, fill=LABEL, font=title_font)
    for index, (name, image) in enumerate(items):
        row, col = divmod(index, columns)
        x0 = pad + col * (cell_w + pad)
        y0 = header_h + row * (cell_h + label_h + pad)
        draw.rectangle((x0, y0, x0 + cell_w, y0 + cell_h), fill=CARD_BG)
        thumb = image.copy()
        thumb.thumbnail((cell_w - 8, cell_h - 8), Image.LANCZOS)
        ox = x0 + (cell_w - thumb.width) // 2
        oy = y0 + (cell_h - thumb.height) // 2
        sheet.paste(thumb, (ox, oy))
        draw.text((x0 + 4, y0 + cell_h + 4), name, fill=LABEL, font=font)
    sheet.save(out_path, "JPEG", quality=84, optimize=True)


def crop_region(image: Image.Image, box: tuple[float, float, float, float]) -> Image.Image:
    """Crop using fractions (left, top, right, bottom) of the image size."""
    l, t, r, b = box
    return image.crop((round(l * image.width), round(t * image.height),
                       round(r * image.width), round(b * image.height)))


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--src", type=Path, default=DEFAULT_SRC, help="directory with exports/ and previews/")
    parser.add_argument("--out", type=Path, default=DEFAULT_OUT, help="output directory for contact sheets")
    args = parser.parse_args()

    src: Path = args.src
    out: Path = args.out
    exports_dir = src / "exports"
    previews_dir = src / "previews"
    if not exports_dir.is_dir():
        raise SystemExit(f"exports not found: {exports_dir}")

    manifest = []
    for line in (src / "manifest.csv").read_text().splitlines()[1:]:
        parts = line.split(";")
        # id;sample;exportW;exportH;exportBytes;previewW;previewH (first two columns swapped order check)
        manifest.append(parts)
    ids = [parts[0] for parts in manifest]

    out.mkdir(parents=True, exist_ok=True)
    chat_dir = out.parent / "chat-sim-1280-q70"  # kept outside docs; regenerated for review crops
    chat_dir.mkdir(parents=True, exist_ok=True)

    export_items, preview_items, chat_items, crop_items = [], [], [], []
    chat_images: dict[str, Image.Image] = {}
    for case_id in ids:
        export_path = exports_dir / f"{case_id}.jpg"
        preview_path = previews_dir / f"{case_id}.png"
        with Image.open(export_path) as im:
            export_items.append((case_id, im.convert("RGB")))
        with Image.open(preview_path) as im:
            preview_items.append((case_id, im.convert("RGB")))
        chat_img = build_chat_sim(export_path, chat_dir / f"{case_id}.jpg")
        chat_images[case_id] = chat_img
        chat_items.append((case_id, chat_img))
        crop_items.append((case_id, crop6(export_path)))

    contact_sheet(export_items, out / "contact-sheet-ekspor.jpg",
                  "Contact sheet EKSPOR - JPEG kualitas 92, sisi terpanjang <= 4096 px (semua sampel sintetis)")
    contact_sheet(preview_items, out / "contact-sheet-pratinjau.jpg",
                  "Contact sheet PRATINJAU - sisi terpanjang <= 1600 px, renderer yang sama")
    contact_sheet(chat_items, out / "contact-sheet-chat.jpg",
                  "Simulasi kompresi chat - sisi terpanjang 1280 px + JPEG kualitas 70")
    contact_sheet(crop_items, out / "contact-sheet-crop6.jpg",
                  "Gerbang hardening - crop 6% dari setiap tepi (pita bingkai dibuang), kedua lapis harus tetap ada")

    # ---- 100% review crops (no resampling) used to judge the legibility gates manually ----
    def export(case_id: str) -> Image.Image:
        with Image.open(exports_dir / f"{case_id}.jpg") as im:
            return im.convert("RGB")

    def preview(case_id: str) -> Image.Image:
        with Image.open(previews_dir / f"{case_id}.png") as im:
            return im.convert("RGB")

    # KTP card area (key fields: NIK, Nama, TTL, Alamat) at 100% of export and preview.
    crop_region(export("ktp_contoh_jpg"), (0.05, 0.24, 0.95, 0.70)).save(out / "100-ktp-ekspor.jpg", quality=90)
    crop_region(preview("ktp_contoh_jpg"), (0.05, 0.24, 0.95, 0.70)).save(out / "100-ktp-pratinjau.png")
    # KK dense table at 100% of export.
    crop_region(export("kk_contoh_jpg"), (0.0, 0.05, 1.0, 0.56)).save(out / "100-kk-ekspor.jpg", quality=90)
    # White and dark documents, central band where the body text sits.
    crop_region(export("dokumen_putih_jpg"), (0.0, 0.22, 1.0, 0.72)).save(out / "100-dokumen-putih-ekspor.jpg", quality=90)
    crop_region(export("dokumen_gelap_jpg"), (0.0, 0.22, 1.0, 0.72)).save(out / "100-dokumen-gelap-ekspor.jpg", quality=90)
    # Long input (60 x W in both fields) and mixed punctuation.
    crop_region(export("panjang_60W_ktp"), (0.0, 0.20, 1.0, 0.80)).save(out / "100-panjang-60W-ekspor.jpg", quality=90)
    crop_region(export("tanda_baca_kk"), (0.0, 0.05, 1.0, 0.62)).save(out / "100-tanda-baca-ekspor.jpg", quality=90)
    # Chat-compressed (1280 px, q70) KTP and KK key areas at 100% of the compressed file.
    crop_region(chat_images["ktp_contoh_jpg"], (0.05, 0.24, 0.95, 0.70)).save(out / "100-chat-ktp.jpg", quality=92)
    crop_region(chat_images["kk_contoh_jpg"], (0.0, 0.05, 1.0, 0.56)).save(out / "100-chat-kk.jpg", quality=92)
    # EXIF 90 and transparent PNG full export (to confirm upright/white background).
    export("exif_rot90_jpg").resize((600, 450), Image.LANCZOS).save(out / "ringkas-exif-rot90.jpg", quality=88)
    export("transparan_png").resize((450, 600), Image.LANCZOS).save(out / "ringkas-transparan-png.jpg", quality=88)

    # Remove the intermediate chat-sim folder: contact sheets and review crops are the deliverable.
    shutil.rmtree(chat_dir, ignore_errors=True)
    print(f"Wrote contact sheets and review crops to {out}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
