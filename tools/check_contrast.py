"""WCAG 2.1 contrast check for the Stempel Dokumen palette (NFR-08, T-407).

Palette values mirror app/src/main/java/com/stempeldokumen/app/ui/theme/Theme.kt.
Pairs checked are the foreground/background combinations actually used by the
screens (see MaterialTheme.colorScheme.* usage in ui/). Exits non-zero when a
text pair is below 4.5:1.

    python tools/check_contrast.py
"""
import sys

LIGHT = {
    "primary": 0x00695C, "onPrimary": 0xFFFFFF,
    "primaryContainer": 0x9FF2E1, "onPrimaryContainer": 0x00201B,
    "secondary": 0x4A635E, "onSecondary": 0xFFFFFF,
    "secondaryContainer": 0xCCE8E1, "onSecondaryContainer": 0x06201C,
    "tertiary": 0x426277, "onTertiary": 0xFFFFFF,
    "tertiaryContainer": 0xC6E7FF, "onTertiaryContainer": 0x001E2E,
    "error": 0xBA1A1A, "onError": 0xFFFFFF,
    "errorContainer": 0xFFDAD6, "onErrorContainer": 0x410002,
    "background": 0xF7FBF8, "onBackground": 0x181D1B,
    "surface": 0xF7FBF8, "onSurface": 0x181D1B,
    "surfaceVariant": 0xDAE5E1, "onSurfaceVariant": 0x3F4946,
    "outline": 0x6F7976, "outlineVariant": 0xBEC9C5,
    "surfaceContainerLowest": 0xFFFFFF, "surfaceContainerLow": 0xF1F5F2,
    "surfaceContainer": 0xEBEFEC, "surfaceContainerHigh": 0xE5EAE7,
    "surfaceContainerHighest": 0xE0E4E1,
}

DARK = {
    "primary": 0x83D5C5, "onPrimary": 0x00382F,
    "primaryContainer": 0x005045, "onPrimaryContainer": 0x9FF2E1,
    "secondary": 0xB1CCC5, "onSecondary": 0x1C3530,
    "secondaryContainer": 0x334B47, "onSecondaryContainer": 0xCCE8E1,
    "tertiary": 0xAACBE4, "onTertiary": 0x113247,
    "tertiaryContainer": 0x2A4A5F, "onTertiaryContainer": 0xC6E7FF,
    "error": 0xFFB4AB, "onError": 0x690005,
    "errorContainer": 0x93000A, "onErrorContainer": 0xFFDAD6,
    "background": 0x0E1513, "onBackground": 0xDDE4E0,
    "surface": 0x0E1513, "onSurface": 0xDDE4E0,
    "surfaceVariant": 0x3F4946, "onSurfaceVariant": 0xBEC9C5,
    "outline": 0x889390, "outlineVariant": 0x3F4946,
    "surfaceContainerLowest": 0x090F0E, "surfaceContainerLow": 0x161D1B,
    "surfaceContainer": 0x1A211F, "surfaceContainerHigh": 0x252B2A,
    "surfaceContainerHighest": 0x303634,
}

# (foreground, background, where used, minimum ratio)
TEXT_PAIRS = [
    ("onSurface", "background", "Teks utama di latar layar", 4.5),
    ("onSurface", "surfaceContainerLow", "Teks utama di kartu", 4.5),
    ("onSurfaceVariant", "background", "Teks sekunder di latar layar", 4.5),
    ("onSurfaceVariant", "surfaceContainerLow", "Teks sekunder di kartu", 4.5),
    ("onBackground", "background", "Judul TopAppBar", 4.5),
    ("onPrimaryContainer", "primaryContainer", "Kartu info beranda", 4.5),
    ("onSecondaryContainer", "secondaryContainer", "Nomor langkah beranda", 4.5),
    ("onErrorContainer", "errorContainer", "Banner error & galat field", 4.5),
    ("error", "background", "Pesan galat kosong pada field", 4.5),
    ("primary", "surfaceContainerLow", "Ikon aksen pada kartu", 4.5),
    ("onPrimary", "primary", "Tombol utama (M3)", 4.5),
    ("onSecondary", "secondary", "Tombol sekunder (M3)", 4.5),
    ("onTertiary", "tertiary", "Tombol tersier (M3)", 4.5),
    ("onSurface", "surfaceContainer", "Dialog & bottom sheet", 4.5),
    ("onSurfaceVariant", "surfaceContainer", "Teks sekunder di bottom sheet", 4.5),
]

NON_TEXT_PAIRS = [
    ("outline", "surface", "Garis tepi field (non-teks, WCAG 1.4.11)", 3.0),
    ("primary", "surface", "Indikator fokus / tombol teks", 3.0),
]


def luminance(hex_value: int) -> float:
    channels = [(hex_value >> 16) & 255, (hex_value >> 8) & 255, hex_value & 255]

    def linear(c: int) -> float:
        c = c / 255.0
        return c / 12.92 if c <= 0.03928 else ((c + 0.055) / 1.055) ** 2.4

    r, g, b = (linear(c) for c in channels)
    return 0.2126 * r + 0.7152 * g + 0.0722 * b


def ratio(a: int, b: int) -> float:
    la, lb = luminance(a), luminance(b)
    hi, lo = max(la, lb), min(la, lb)
    return (hi + 0.05) / (lo + 0.05)


def main() -> int:
    failures = 0
    for name, palette in (("TEMA TERANG", LIGHT), ("TEMA GELAP", DARK)):
        print(f"== {name} ==")
        for label, pairs in (("Teks (>= 4.5:1)", TEXT_PAIRS), ("Non-teks (>= 3:1)", NON_TEXT_PAIRS)):
            print(f"-- {label} --")
            for fg, bg, where, minimum in pairs:
                r = ratio(palette[fg], palette[bg])
                ok = r >= minimum
                if not ok:
                    failures += 1
                print(
                    f"{'OK  ' if ok else 'FAIL'} {r:5.2f}:1  "
                    f"{fg} (#{palette[fg]:06X}) on {bg} (#{palette[bg]:06X})  min {minimum}:1  — {where}"
                )
        print()
    print("HASIL:", "SEMUA LULUS" if failures == 0 else f"{failures} PASANGAN GAGAL")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
