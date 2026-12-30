#!/usr/bin/env python3
"""Generate synthetic, clearly-fake document samples for Stempel Dokumen (T-205).

Every document is invented and stamped "CONTOH" / "BUKAN DOKUMEN RESMI".
No real ID, family card, or personal data is used anywhere.

Usage:
    python tools/generate_samples.py            # writes testdata/samples/
    python tools/generate_samples.py --out DIR  # custom output directory

Requires: Python 3.10+ and Pillow (>= 10).
"""
from __future__ import annotations

import argparse
import math
import random
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
DEFAULT_OUT = ROOT / "testdata" / "samples"
FONT_BOLD = ROOT / "app" / "src" / "main" / "res" / "font" / "roboto_bold.ttf"

INK = (28, 34, 38)
MUTED = (90, 100, 106)
FAKE_NIK = "0000000000000000"
BANNER = "CONTOH - BUKAN DOKUMEN RESMI"


def font(size: int) -> ImageFont.FreeTypeFont:
    return ImageFont.truetype(str(FONT_BOLD), size)


def diagonal_banner(img: Image.Image, text: str = BANNER) -> None:
    """Draw a large semi-transparent 'CONTOH' banner across the image."""
    layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    w, h = img.size
    f = font(max(36, int(min(w, h) * 0.085)))
    bbox = draw.textbbox((0, 0), text, font=f)
    tw, th = bbox[2] - bbox[0], bbox[3] - bbox[1]
    tile = Image.new("RGBA", (tw + 80, th + 60), (0, 0, 0, 0))
    td = ImageDraw.Draw(tile)
    td.rounded_rectangle((2, 2, tile.width - 3, tile.height - 3), radius=18,
                         outline=(200, 40, 40, 150), width=5)
    td.text(((tile.width - tw) / 2, (tile.height - th) / 2 - bbox[1]), text,
            font=f, fill=(200, 40, 40, 140))
    rotated = tile.rotate(24, expand=True, resample=Image.BICUBIC)
    step_x, step_y = rotated.width + 120, rotated.height + 140
    for y in range(-step_y, h + step_y, step_y):
        for x in range(-step_x // 2, w + step_x, step_x):
            offset = (step_x // 3) if ((y // step_y) % 2) else 0
            layer.alpha_composite(rotated, (x + offset, y))
    img.alpha_composite(layer)


def vertical_gradient(size: tuple[int, int], top: tuple[int, int, int],
                      bottom: tuple[int, int, int]) -> Image.Image:
    w, h = size
    base = Image.new("RGB", (1, h))
    px = base.load()
    for y in range(h):
        t = y / max(1, h - 1)
        px[0, y] = tuple(int(top[i] + (bottom[i] - top[i]) * t) for i in range(3))
    return base.resize((w, h))


# --------------------------------------------------------------------------- KTP

def make_ktp() -> Image.Image:
    """Portrait photo of a synthetic KTP-style card on a light-blue surface."""
    w, h = 1200, 1600
    bg = vertical_gradient((w, h), (201, 224, 240), (176, 207, 228))
    img = bg.convert("RGBA")
    draw = ImageDraw.Draw(img)

    # Card (landscape format, upright) on the portrait photo.
    cx0, cy0, cx1, cy1 = 90, 430, 1110, 1050
    draw.rounded_rectangle((cx0 + 8, cy0 + 12, cx1 + 8, cy1 + 12), radius=28,
                           fill=(120, 150, 172, 90))
    draw.rounded_rectangle((cx0, cy0, cx1, cy1), radius=28, fill=(232, 245, 252, 255),
                           outline=(40, 110, 170, 255), width=6)
    draw.rectangle((cx0 + 6, cy0 + 6, cx1 - 6, cy0 + 88), fill=(28, 118, 176, 255))
    draw.text((cx0 + 34, cy0 + 16), "KARTU TANDA PENDUDUK", font=font(40),
              fill=(255, 255, 255, 255))
    draw.text((cx1 - 360, cy0 + 24), "PROVINSI CONTOH", font=font(26),
              fill=(230, 244, 255, 255))

    draw.text((cx0 + 34, cy0 + 108), "NIK", font=font(30), fill=INK)
    draw.text((cx0 + 140, cy0 + 78), ": " + FAKE_NIK, font=font(58), fill=(10, 30, 50))

    rows = [
        ("Nama", "WARGA CONTOH SATU"),
        ("Tempat/Tgl Lahir", "KOTA CONTOH, 01-01-1990"),
        ("Jenis Kelamin", "LAKI-LAKI    Gol. Darah : O"),
        ("Alamat", "JL. CONTOH RAYA NO. 1"),
        ("RT/RW", "001 / 002"),
        ("Kel/Desa", "DESA CONTOH"),
        ("Kecamatan", "KECAMATAN CONTOH"),
        ("Agama", "CONTOH"),
        ("Status Perkawinan", "BELUM KAWIN"),
        ("Pekerjaan", "PEGAWAI CONTOH"),
        ("Kewarganegaraan", "WNI"),
        ("Berlaku Hingga", "SEUMUR HIDUP"),
    ]
    y = cy0 + 162
    for label, value in rows:
        draw.text((cx0 + 34, y), label, font=font(22), fill=MUTED)
        draw.text((cx0 + 300, y), ": " + value, font=font(22), fill=INK)
        y += 30

    # Photo area (silhouette only, no real face).
    px0, py0, px1, py1 = cx1 - 260, cy0 + 118, cx1 - 40, cy0 + 430
    draw.rectangle((px0, py0, px1, py1), fill=(178, 208, 232, 255), outline=(70, 100, 130, 255), width=3)
    draw.ellipse((px0 + 62, py0 + 44, px0 + 158, py0 + 140), fill=(120, 146, 168, 255))
    draw.pieslice((px0 + 26, py0 + 140, px0 + 194, py0 + 340), 180, 360, fill=(120, 146, 168, 255))
    draw.text((px0 + 8, py0 + 226), "FOTO", font=font(22), fill=(240, 248, 255, 255))

    draw.text((cx0 + 34, cy1 - 46), "Dokumen ini palsu, dibuat khusus untuk pengujian.",
              font=font(20), fill=(150, 40, 40, 255))

    # Handwritten-style signature squiggle.
    pts = [(cx1 - 330, cy1 - 96), (cx1 - 290, cy1 - 120), (cx1 - 250, cy1 - 92),
           (cx1 - 210, cy1 - 122), (cx1 - 160, cy1 - 94), (cx1 - 110, cy1 - 118)]
    draw.line(pts, fill=(30, 60, 110, 255), width=5, joint="curve")

    diagonal_banner(img)
    return img.convert("RGB")


# --------------------------------------------------------------------------- KK

def make_kk() -> Image.Image:
    """Landscape synthetic family card with a dense table and small text."""
    w, h = 1600, 1100
    img = Image.new("RGBA", (w, h), (246, 250, 244, 255))
    draw = ImageDraw.Draw(img)
    draw.rectangle((0, 0, w, 120), fill=(34, 122, 92, 255))
    draw.text((48, 22), "KARTU KELUARGA (CONTOH)", font=font(48), fill=(255, 255, 255, 255))
    draw.text((48, 80), "No. KK : 0000000000000000", font=font(28), fill=(222, 244, 234, 255))
    draw.text((w - 470, 30), "PROVINSI CONTOH", font=font(28), fill=(222, 244, 234, 255))
    draw.text((w - 470, 68), "KABUPATEN CONTOH", font=font(28), fill=(222, 244, 234, 255))

    cols = [("No", 60), ("Nama", 320), ("NIK", 210), ("Jenis Kelamin", 170),
            ("Tempat Lahir", 190), ("Tanggal Lahir", 170), ("Agama", 130),
            ("Pendidikan", 150), ("Pekerjaan", 200)]
    x0, y0 = 32, 152
    row_h = 62
    rows = [
        ("1", "KEPALA KELUARGA CONTOH", FAKE_NIK, "LAKI-LAKI", "KOTA CONTOH", "01-01-1985", "CONTOH", "SLTA", "PEGAWAI CONTOH"),
        ("2", "ISTRI CONTOH", "0000000000000002", "PEREMPUAN", "KOTA CONTOH", "02-02-1987", "CONTOH", "SLTA", "IBU RUMAH TANGGA"),
        ("3", "ANAK CONTOH PERTAMA", "0000000000000003", "LAKI-LAKI", "KOTA CONTOH", "03-03-2010", "CONTOH", "SLTP", "PELAJAR"),
        ("4", "ANAK CONTOH KEDUA", "0000000000000004", "PEREMPUAN", "KOTA CONTOH", "04-04-2013", "CONTOH", "SD", "PELAJAR"),
        ("5", "ANAK CONTOH KETIGA", "0000000000000005", "LAKI-LAKI", "KOTA CONTOH", "05-05-2016", "CONTOH", "TK", "BELUM SEKOLAH"),
        ("6", "ANGGOTA CONTOH LAINNYA", "0000000000000006", "PEREMPUAN", "KOTA CONTOH", "06-06-1958", "CONTOH", "SLTA", "PENSIUNAN"),
    ]
    # header row
    x = x0
    draw.rectangle((x0, y0, x0 + sum(c[1] for c in cols), y0 + row_h), fill=(214, 234, 222, 255))
    for title, cw in cols:
        draw.text((x + 10, y0 + 18), title, font=font(19), fill=(20, 60, 48, 255))
        x += cw
    y = y0 + row_h
    for r, row in enumerate(rows):
        x = x0
        fill = (255, 255, 255, 255) if r % 2 == 0 else (238, 246, 240, 255)
        draw.rectangle((x0, y, x0 + sum(c[1] for c in cols), y + row_h), fill=fill)
        for (title, cw), value in zip(cols, row):
            draw.text((x + 10, y + 19), value, font=font(19), fill=INK)
            x += cw
        y += row_h
    table_w = sum(c[1] for c in cols)
    for i in range(len(rows) + 2):
        yy = y0 + i * row_h
        draw.line((x0, yy, x0 + table_w, yy), fill=(110, 140, 126, 255), width=2)
    x = x0
    for title, cw in cols:
        draw.line((x, y0, x, y0 + row_h * (len(rows) + 1)), fill=(110, 140, 126, 255), width=2)
        x += cw
    draw.line((x0 + table_w, y0, x0 + table_w, y0 + row_h * (len(rows) + 1)), fill=(110, 140, 126, 255), width=2)

    y += 26
    draw.text((48, y), "Alamat : JL. CONTOH RAYA NO. 1, RT 001 / RW 002, DESA CONTOH, KECAMATAN CONTOH",
              font=font(24), fill=INK)
    draw.text((48, y + 40), "Dikeluarkan Tanggal : 30-12-2026    Kepala Keluarga : WARGA CONTOH SATU",
              font=font(24), fill=INK)
    draw.text((48, y + 84), "Dokumen ini palsu dan hanya untuk pengujian perangkat lunak.",
              font=font(22), fill=(150, 40, 40, 255))

    diagonal_banner(img)
    return img.convert("RGB")


# --------------------------------------------------------------------------- Dokumen

def make_dark_doc() -> Image.Image:
    w, h = 1200, 1600
    img = vertical_gradient((w, h), (14, 22, 34), (28, 40, 58)).convert("RGBA")
    draw = ImageDraw.Draw(img)
    draw.rounded_rectangle((70, 70, w - 70, h - 70), radius=24, outline=(120, 160, 200, 255), width=4)
    draw.text((110, 120), "SURAT KETERANGAN", font=font(58), fill=(240, 246, 255, 255))
    draw.text((110, 196), "Nomor: 000/CONTOH/XII/2026", font=font(28), fill=(176, 196, 220, 255))
    body = [
        "Yang bertanda tangan di bawah ini menerangkan bahwa",
        "dokumen ini adalah CONTOH sintetis untuk pengujian.",
        "",
        "Nama       : WARGA CONTOH SATU",
        "NIK        : " + FAKE_NIK,
        "Alamat     : JL. CONTOH RAYA NO. 1, KOTA CONTOH",
        "",
        "Surat ini dibuat pada malam hari dengan latar gelap",
        "untuk menguji keterbacaan stempel pada foto gelap.",
        "Seluruh isi surat bersifat fiktif dan tidak berlaku.",
        "",
        "Demikian keterangan ini dibuat untuk dipergunakan",
        "sebagaimana mestinya dalam pengujian aplikasi.",
    ]
    y = 290
    for line in body:
        draw.text((110, y), line, font=font(34), fill=(226, 234, 244, 255))
        y += 64
    draw.text((760, 1280), "KOTA CONTOH, 30 DESEMBER 2026", font=font(28), fill=(200, 214, 232, 255))
    pts = [(760, 1400), (820, 1360), (880, 1404), (940, 1362), (1000, 1400)]
    draw.line(pts, fill=(180, 208, 238, 255), width=6, joint="curve")
    diagonal_banner(img)
    return img.convert("RGB")


def make_white_doc() -> Image.Image:
    w, h = 1200, 1600
    img = Image.new("RGBA", (w, h), (252, 252, 250, 255))
    draw = ImageDraw.Draw(img)
    draw.text((110, 110), "SURAT PERNYATAAN CONTOH", font=font(52), fill=(40, 44, 48, 255))
    draw.line((110, 190, w - 110, 190), fill=(70, 74, 78, 255), width=3)
    body = [
        "Saya yang bertanda tangan di bawah ini:",
        "Nama    : WARGA CONTOH DUA",
        "NIK     : " + FAKE_NIK,
        "Alamat  : JL. CONTOH NO. 2, KOTA CONTOH",
        "",
        "Dengan ini menyatakan bahwa dokumen ini adalah",
        "contoh sintetis berlatar putih dengan teks tipis",
        "untuk menguji keterbacaan stempel pada kertas terang.",
        "",
        "Isi pernyataan ini fiktif dan hanya dipakai untuk",
        "pengujian perangkat lunak Stempel Dokumen.",
        "",
        "Kota Contoh, 30 Desember 2026",
        "Yang menyatakan,",
    ]
    y = 250
    for line in body:
        draw.text((110, y), line, font=font(34), fill=(64, 68, 72, 255))
        y += 66
    pts = [(130, y + 120), (190, y + 80), (250, y + 124), (310, y + 82), (370, y + 120),
           (430, y + 86), (470, y + 110)]
    draw.line(pts, fill=(60, 70, 110, 255), width=5, joint="curve")
    draw.text((110, 1460), "CONTOH - BUKAN DOKUMEN RESMI", font=font(30), fill=(170, 60, 60, 255))
    diagonal_banner(img)
    return img.convert("RGB")


def make_camera_scene() -> Image.Image:
    """Upright camera-like photo with direction markers (for EXIF tests)."""
    w, h = 1600, 1200
    img = vertical_gradient((w, h), (232, 236, 240), (190, 200, 212)).convert("RGBA")
    draw = ImageDraw.Draw(img)
    # Unbalanced lighting: brighter top-left, darker bottom-right.
    glow = Image.new("L", (w, h), 0)
    gd = ImageDraw.Draw(glow)
    for r in range(700, 0, -10):
        a = int(120 * (1 - r / 700))
        gd.ellipse((260 - r, 180 - r, 260 + r, 180 + r), fill=a)
    white = Image.new("RGBA", (w, h), (255, 255, 255, 255))
    img = Image.composite(white, img, glow.point(lambda v: int(v * 0.7)))
    draw = ImageDraw.Draw(img)
    # Photo content
    draw.rounded_rectangle((360, 250, 1240, 990), radius=28, fill=(250, 248, 240, 255),
                           outline=(40, 60, 80, 255), width=6)
    draw.text((420, 300), "DOKUMEN FOTO KAMERA", font=font(56), fill=INK)
    draw.text((420, 386), "CONTOH SINTETIS - TIDAK RESMI", font=font(30), fill=(170, 50, 50, 255))
    lines = [
        "Nama    : WARGA CONTOH KAMERA",
        "NIK     : " + FAKE_NIK,
        "Alamat  : JL. CONTOH FOTO NO. 3",
        "Kota    : KOTA CONTOH",
        "Tanggal : 30-12-2026",
    ]
    y = 470
    for line in lines:
        draw.text((420, y), line, font=font(36), fill=INK)
        y += 62
    draw.text((420, 870), "ATAS / TOP ^", font=font(46), fill=(20, 90, 150, 255))
    # Arrow pointing up (so EXIF orientation verification is visual).
    draw.polygon([(1120, 330), (1180, 420), (1136, 420), (1136, 520), (1104, 520), (1104, 420), (1060, 420)],
                 fill=(20, 90, 150, 255))
    draw.text((1010, 540), "ATAS", font=font(34), fill=(20, 90, 150, 255))
    draw.text((30, 20), "KIRI ATAS", font=font(30), fill=(60, 70, 80, 255))
    draw.text((w - 220, h - 60), "KANAN BAWAH", font=font(30), fill=(60, 70, 80, 255))
    diagonal_banner(img, "CONTOH")
    return img.convert("RGB")


def make_transparent(mode: str) -> Image.Image:
    """RGBA document with transparent margins/corners and a coloured card."""
    w, h = 900, 1200
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)
    draw.rounded_rectangle((150, 180, 750, 1020), radius=40, fill=(30, 120, 108, 255))
    draw.rounded_rectangle((190, 220, 710, 980), radius=28, outline=(255, 255, 255, 255), width=6)
    draw.text((230, 280), "DOKUMEN", font=font(64), fill=(255, 255, 255, 255))
    draw.text((230, 364), "TRANSPARAN", font=font(64), fill=(255, 255, 255, 255))
    draw.text((230, 470), "CONTOH " + mode, font=font(40), fill=(214, 244, 236, 255))
    for i, line in enumerate(["Latar belakang transparan", "harus menjadi putih saat", "foto diproses."]):
        draw.text((230, 580 + i * 56), line, font=font(36), fill=(232, 250, 245, 255))
    # Transparent "hole" in the middle.
    draw.ellipse((390, 800, 510, 920), fill=(0, 0, 0, 0))
    # Semi-transparent badge (should blend onto white).
    draw.rounded_rectangle((230, 900, 470, 956), radius=16, fill=(255, 255, 255, 140))
    draw.text((252, 912), "SEMI TRANSPARAN", font=font(26), fill=(20, 60, 60, 255))
    return img


def make_doc(size: tuple[int, int], title: str = "DOKUMEN CONTOH",
             subtitle: str = "CONTOH SINTETIS - TIDAK RESMI") -> Image.Image:
    w, h = size
    img = vertical_gradient(size, (238, 242, 246), (214, 224, 232)).convert("RGBA")
    draw = ImageDraw.Draw(img)
    m = max(12, int(min(w, h) * 0.06))
    draw.rounded_rectangle((m, m, w - m, h - m), radius=max(8, m // 2),
                           fill=(252, 252, 248, 255), outline=(90, 110, 124, 255),
                           width=max(2, m // 18))
    title_size = max(10, int(min(w, h) * 0.075))
    draw.text((m * 2, m * 2), title, font=font(title_size), fill=INK)
    draw.text((m * 2, m * 2 + int(title_size * 1.35)), subtitle,
              font=font(max(8, int(title_size * 0.45))), fill=(160, 50, 50, 255))
    body_size = max(8, int(min(w, h) * 0.04))
    y = m * 2 + int(title_size * 2.2)
    for i in range(6):
        line = [
            "Nama    : WARGA CONTOH",
            "NIK     : " + FAKE_NIK,
            "Alamat  : JL. CONTOH NO. 4",
            "Kota    : KOTA CONTOH",
            "Tanggal : 30-12-2026",
            "Keperluan: PENGUJIAN APLIKASI",
        ][i]
        draw.text((m * 2, y), line, font=font(body_size), fill=INK)
        y += int(body_size * 1.6)
        if y > h - m * 2 - body_size:
            break
    if min(w, h) >= 400:
        diagonal_banner(img, "CONTOH")
    return img.convert("RGB")


# --------------------------------------------------------------------------- main

def save(img: Image.Image, path: Path, fmt: str, **kwargs) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path, format=fmt, **kwargs)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, default=DEFAULT_OUT)
    args = parser.parse_args()
    out: Path = args.out
    out.mkdir(parents=True, exist_ok=True)
    random.seed(20261230)

    # 1. Dense synthetic KTP (portrait, light blue)
    save(make_ktp(), out / "ktp_contoh.jpg", "JPEG", quality=88, optimize=True)

    # 2. Dense synthetic KK (landscape, table)
    save(make_kk(), out / "kk_contoh.jpg", "JPEG", quality=88, optimize=True)

    # 3. Dark document
    save(make_dark_doc(), out / "dokumen_gelap.jpg", "JPEG", quality=88, optimize=True)

    # 4. White document
    save(make_white_doc(), out / "dokumen_putih.jpg", "JPEG", quality=88, optimize=True)

    # 5. Camera-like photo with EXIF orientation 90 / 180 / 270
    upright = make_camera_scene()
    save(upright, out / "kamera_tegak.jpg", "JPEG", quality=88, optimize=True)
    exif_90 = Image.Exif()
    exif_90[0x0112] = 6  # rotate 90 CW to display
    save(upright.rotate(90, expand=True), out / "exif_rot90.jpg", "JPEG", quality=88,
         optimize=True, exif=exif_90)
    exif_180 = Image.Exif()
    exif_180[0x0112] = 3
    save(upright.rotate(180, expand=True), out / "exif_rot180.jpg", "JPEG", quality=88,
         optimize=True, exif=exif_180)
    exif_270 = Image.Exif()
    exif_270[0x0112] = 8  # rotate 270 CW (= 90 CCW) to display
    save(upright.rotate(-90, expand=True), out / "exif_rot270.jpg", "JPEG", quality=88,
         optimize=True, exif=exif_270)

    # 6. Transparency
    save(make_transparent("PNG"), out / "transparan.png", "PNG", optimize=True)
    save(make_transparent("WEBP"), out / "transparan.webp", "WEBP", quality=90, lossless=False)

    # 7. Extreme sizes (no upscaling checks: 800x600, 1000x1000; large: 8000x6000)
    save(make_doc((800, 600)), out / "kecil_800x600.jpg", "JPEG", quality=88, optimize=True)
    save(make_doc((1000, 1000)), out / "kotak_1000x1000.jpg", "JPEG", quality=88, optimize=True)
    save(make_doc((8000, 6000)), out / "besar_8000x6000.jpg", "JPEG", quality=82, optimize=True)

    # 8. Extreme aspect ratios 3:1 and 1:3
    save(make_doc((3000, 1000), "DOKUMEN LEBAR 3:1"), out / "lebar_3000x1000.jpg",
         "JPEG", quality=88, optimize=True)
    save(make_doc((1000, 3000), "DOKUMEN TINGGI 1:3"), out / "tinggi_1000x3000.jpg",
         "JPEG", quality=88, optimize=True)

    # 9. Tiny image (no crash, proportional scale)
    tiny = Image.new("RGB", (64, 64), (245, 245, 240))
    td = ImageDraw.Draw(tiny)
    td.rectangle((4, 4, 59, 59), outline=(40, 60, 80), width=2)
    td.text((10, 22), "K", font=font(24), fill=INK)
    save(tiny, out / "mini_64x64.png", "PNG", optimize=True)

    # 10. Animated GIF (first frame must be used by ImageDecoder)
    frames = []
    for color, label in [((220, 70, 70), "FRAME 1"), ((70, 140, 220), "FRAME 2")]:
        fr = Image.new("RGB", (480, 360), color)
        fd = ImageDraw.Draw(fr)
        fd.rectangle((40, 40, 440, 320), fill=(250, 250, 248))
        fd.text((70, 80), "ANIMASI CONTOH", font=font(38), fill=INK)
        fd.text((70, 150), label, font=font(44), fill=(30, 60, 120))
        fd.text((70, 240), "frame pertama dipakai", font=font(26), fill=MUTED)
        frames.append(fr)
    frames[0].save(out / "animasi.gif", save_all=True, append_images=frames[1:],
                   duration=400, loop=0, optimize=True)

    # 11. Corrupt file (not an image)
    (out / "rusak.jpg").write_bytes(
        b"\xff\xd8\xff\xe0\x00\x10JFIF\x00\x01\x01\x00\x00\x01\x00\x01\x00\x00" +
        b"CONTOH-RUSAK-BUKAN-GAMBAR" + bytes(range(256)) * 4
    )

    # Clean up any stale temp file
    for p in sorted(out.iterdir()):
        if p.is_file():
            print(f"{p.name:24s} {p.stat().st_size:>10,d} bytes")


if __name__ == "__main__":
    main()
