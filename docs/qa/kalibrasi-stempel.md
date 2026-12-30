# Kalibrasi Stempel & Verifikasi Hardening (T-206, T-505)

Dokumen ini mencatat kalibrasi parameter mesin stempel pada dokumen **sintetis "CONTOH"** (`testdata/samples/`, dibuat `tools/generate_samples.py`), hasil gerbang keterbacaan & hardening FITUR §4.6, nilai final yang dikunci di `WatermarkStyle.kt`, serta verifikasi ulang file ekspor final (T-505). **Tidak ada data pribadi asli** yang dipakai.

| Item | Nilai |
|---|---|
| Tanggal | 30 Desember 2026 |
| Perangkat harness | AVD `Medium_Phone_API_36.1` (Android 16, API 36.1), `emulator-5554` |
| Teks uji normal | Untuk keperluan: `Persyaratan pembukaan rekening` · Dikirim kepada: `PT Bank Contoh` · Tanggal: `30 Desember 2026` |
| Teks uji panjang | 60 karakter `W` di kedua kolom (`panjang_60W_ktp`) |
| Teks uji tanda baca | `Konfirmasi: "Tagihan" (listrik/air) - No. 12/34` · `PT. Maju/Jaya & Rekan (Cabang 2)` (`tanda_baca_kk`) |
| Font | Roboto Bold (`res/font/roboto_bold.ttf`, Apache 2.0) |

## 1. Harness

`app/src/androidTest/java/com/stempeldokumen/app/qa/QaCalibrationHarnessTest.kt`:

| Metode | Yang dilakukan |
|---|---|
| `generateCalibrationArtifacts` (T-206) | Untuk 19 kasus (17 sampel terbaca + 60-W + tanda baca): decode ekspor (`ImagePipeline.decodeForExport`, ≤4096 px) → `WatermarkRenderer` produksi → JPEG kualitas 92; dan decode pratinjau (`decodeForPreview`, ≤1600 px) → `WatermarkRenderer` yang sama → PNG lossless. Artefak ditulis ke `Android/data/com.stempeldokumen.app/files/qa/{exports,previews}` lalu ditarik ke `artifacts/qa/qa`. |
| `exportEverySampleThroughProductionSaverForFinalQa` (T-505) | Matriks yang sama, tetapi lewat **`StampExporter` + `MediaStoreStampSaver` produksi** (decode ≤4096 → render → JPEG 92 → MediaStore `Pictures/StempelDokumen`). Setiap baris MediaStore diverifikasi, isi file dibaca kembali dari URI, disalin ke `qa/final`, lalu baris MediaStore dihapus agar perangkat bersih. |

Perintah:

```powershell
# 1. build + pasang APK debug & APK test, lalu jalankan harness di AVD
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest --console=plain
adb -s emulator-5554 install -r app\build\outputs\apk\debug\app-debug.apk
adb -s emulator-5554 install -r app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk
adb -s emulator-5554 shell am instrument -w `
  -e class com.stempeldokumen.app.qa.QaCalibrationHarnessTest `
  com.stempeldokumen.app.test/androidx.test.runner.AndroidJUnitRunner

# 2. tarik artefak
adb -s emulator-5554 pull /sdcard/Android/data/com.stempeldokumen.app/files/qa artifacts\qa\qa
adb -s emulator-5554 pull /sdcard/Android/data/com.stempeldokumen.app/files/qa/final artifacts\qa-final\final
adb -s emulator-5554 pull /sdcard/Android/data/com.stempeldokumen.app/files/qa/manifest-final.csv artifacts\qa-final\manifest-final.csv

# 3. contact sheet + potongan tinjau 100% (Pillow)
python tools\build_contact_sheets.py
```

`tools/build_contact_sheets.py` menghasilkan contact sheet ekspor, pratinjau, simulasi chat (sisi terpanjang 1280 px + JPEG kualitas 70), crop 6% dari setiap tepi, dan potongan 100% tanpa resampling untuk menilai keterbacaan. Semua gambar di `docs/qa/evidence/kalibrasi/`.

## 2. Nilai final yang dikunci di `WatermarkStyle.kt`

Tidak ada penyetelan yang diperlukan: seluruh gerbang di §3 dan §4 lulus pada nilai awal FITUR §4.3–§4.4, dan semua nilai berada di dalam rentang kalibrasi.

| Parameter | Lapis A (utama) | Lapis B (sekunder) | Rentang kalibrasi | Status |
|---|---|---|---|---|
| Sudut | -30° | +30° | Tetap | sesuai |
| Warna fill / stroke | `#FFFFFF` / `#000000` | `#FFFFFF` / `#000000` | Tetap | sesuai |
| Alpha fill | **0.28** | **0.14** | A 0.24–0.32; B 0.10–0.16; B < A | dalam rentang |
| Alpha stroke | **0.28** | **0.14** | A 0.24–0.32; B 0.10–0.16; B < A | dalam rentang |
| Lebar stroke | **0.045 × F** | **0.035 × F** | A 0.035–0.060F; B 0.025–0.050F | dalam rentang |
| Pitch horizontal | `Bw + 1.10 × F` | `Bw + 1.50 × F` | disesuaikan saat kalibrasi | dipertahankan (lulus gerbang) |
| Pitch vertikal | `Bh + 2.20 × F` | `Bh + 3.00 × F` | disesuaikan saat kalibrasi | dipertahankan (lulus gerbang) |
| Stagger baris | 0.50 × pitch horizontal | 0.50 × pitch horizontal, geser 0.25 pitch | Tetap | sesuai |
| Jitter sudut | ±1.2° | ±1.2° | 0–1.5° | dalam rentang |
| Jitter geser | ±2% pitch | ±2% pitch | 0–3% pitch | dalam rentang |
| Jitter alpha | ×0.92–1.08 | ×0.92–1.08 | 0.90–1.10 | dalam rentang |

Alpha efektif setelah jitter: A 0.2576–0.3024 (dalam 0.24–0.32), B 0.1288–0.1512 (dalam 0.10–0.16), tetap B < A.

| Parameter pita bingkai | Nilai final | Rentang kalibrasi | Status |
|---|---|---|---|
| Lebar pita | **0.055 × S** | 0.050–0.060 × S | dalam rentang |
| Ukuran font | **0.015 × S** | Tetap | sesuai |
| Alpha fill | **0.38** | 0.34–0.42 | dalam rentang |
| Alpha stroke | **0.24** | 0.20–0.28 | dalam rentang |
| Lebar stroke | **0.035 × Fpita** | Tetap | sesuai |
| Jarak antar salinan | 1.0 × ukuran font | — | — |

Konstanta lain (FITUR §4.2): `F0 = 0.030 × S`, `Fmin = 0.022 × S`, langkah susut `0.001 × S`, `Wmax = 0.64 × Lw`, tinggi baris `1.20 × F`, jarak antar kelompok `0.25 × F`, kanvas logis sisi terpanjang 1000 unit.

## 3. Gerbang keterbacaan (FITUR §4.6)

| # | Gerbang | Metode | Hasil | Bukti |
|---|---|---|---|---|
| L1 | Semua field kunci dokumen sintetis (NIK, nama, TTL, alamat, teks tabel) terbaca pada tampilan **100% pratinjau dan ekspor** | Inspeksi visual potongan 100% tanpa resampling dari file ekspor (JPEG 92) dan PNG pratinjau | **LULUS** — NIK, Nama, TTL, Alamat, dan seluruh kolom/baris tabel KK terbaca; teks putih pada dokumen gelap dan teks tipis pada dokumen putih tetap terbaca di bawah stempel | `100-ktp-ekspor.jpg`, `100-ktp-pratinjau.png`, `100-kk-ekspor.jpg`, `100-dokumen-putih-ekspor.jpg`, `100-dokumen-gelap-ekspor.jpg`, `100-panjang-60W-ekspor.jpg` |
| L1 | Input panjang 60×`W` tidak terpotong; tanda baca campuran tampil utuh | Inspeksi visual 100% | **LULUS** — blok teks menyusut dan membungkus sampai 3 baris, semua karakter `W` dan tanda baca tampil | `100-panjang-60W-ekspor.jpg`, `100-tanda-baca-ekspor.jpg` |
| L2 | Setelah simulasi kompresi chat (sisi terpanjang 1280 px, JPEG kualitas 70), field kunci masih terbaca dan teks stempel dikenali | Inspeksi visual file hasil kompresi ulang 1280 px/q70 (bukan sekadar pratinjau) | **LULUS** — field kunci KTP & tabel KK tetap terbaca; label `HANYA UNTUK:`, `KEPADA:`, tanggal, dan pita bingkai masih dikenali di semua sampel | `contact-sheet-chat.jpg`, `100-chat-ktp.jpg`, `100-chat-kk.jpg` |
| L3 | Tidak ada kata pada dokumen yang hilang total di area tumpang tindih lapis | Inspeksi visual area tumpang tindih lapis A/B pada potongan 100% (KTP, KK, dokumen putih/gelap) | **LULUS** — tidak ditemukan kata yang hilang total; lapis B (alpha 0.14) tidak menutupi lapis A maupun teks dokumen | `100-ktp-ekspor.jpg`, `100-kk-ekspor.jpg`, `100-dokumen-gelap-ekspor.jpg`, `100-dokumen-putih-ekspor.jpg` |

Catatan L1/L3 untuk dokumen gelap: teks dokumen berwarna terang; garis stroke hitam stempel di tepi glyph sesekali melewati teks terang, tetapi teks tetap terbaca pada 100% dan setelah kompresi chat (lihat `100-dokumen-gelap-ekspor.jpg` dan `contact-sheet-chat.jpg`).

## 4. Gerbang hardening (FITUR §4.6)

| # | Gerbang | Metode | Hasil | Bukti |
|---|---|---|---|---|
| H1 | Crop 6% dari setiap tepi (membuang pita bingkai) tetap menyisakan **kedua lapis** teks di seluruh area dokumen yang tersisa | (a) Visual: crop 6% tiap tepi dari 19 file ekspor. (b) Programatik: `StempelExportInstrumentedTest.finalExportedJpegCarriesBothLayersRibbonOnAllEdgesAndSurvivesSixPercentCrop` pada JPEG final hasil `StampExporter` + `MediaStoreStampSaver` — menghitung piksel klasifikasi lapis A/B di dalam area crop 6% | **LULUS** — kedua lapis (dua arah silang) tetap hadir di seluruh area yang tersisa; piksel lapis A > 0.15% dan lapis B > 0.06% dari luas area crop | `contact-sheet-crop6.jpg`; test `StempelExportInstrumentedTest` |
| H2 | Keempat kuadran, tepi, dan sudut memuat elemen stempel; tidak ada margin bersih > 2% sisi pendek | (a) Programatik (test yang sama): piksel lapis A/B di setiap kuadran; pita bingkai (kelas warna pita) di tepi atas/bawah/kiri/kanan dan keempat sudut. (b) Visual: contact sheet. Lebar pita 0.055 × S = 66 px pada kanvas 1200×1600, jauh melebihi ambang 2% (24 px) | **LULUS** — keempat kuadran memuat lapis A & B; keempat tepi dan keempat sudut memuat pita; tidak ada margin bersih | `contact-sheet-ekspor.jpg`, `contact-sheet-pratinjau.jpg`; test `StempelExportInstrumentedTest` |
| H3 | Menghapus stempel dengan menimpa warna solid di area luas merusak keterbacaan dokumen — konsekuensi desain, bukan bug | Analisis desain + inspeksi contact sheet: stempel menutupi seluruh bidang dokumen (grid diagonal + pita 4 tepi), sehingga penimpaan solid menghapus teks dokumen di area yang sama | **DITERIMA** sebagai konsekuensi desain; dikomunikasikan di README | `contact-sheet-ekspor.jpg` |
| H4 | Uji ini tidak membuktikan kekebalan terhadap inpainting/AI; keterbatasan dikomunikasikan | Pernyataan keterbatasan | **DICATAT** — aplikasi tidak pernah mengklaim "kebal edit"; lihat §7 | `README.md` |

Paritas pratinjau–ekspor (FITUR §4.5) diverifikasi di `StempelExportInstrumentedTest`:

- `previewAndExportArePixelIdenticalForSourcesUpTo1600Px` — untuk KTP, KK, PNG transparan, GIF: bitmap pratinjau dan ekspor identik piksel (0 beda) pada ukuran yang sama.
- `largeSourcePreviewAndExportMatchProportionally` — sumber 8000×6000: pratinjau 1600×1200 vs ekspor 4096×3072 diperkecil, MAE < 6, korelasi > 0.9, dan data berbeda divergen > 1.3×.

## 5. Matriks 19 kasus (harness T-206 = ekspor final T-505)

File ekspor final (lewat `StampExporter` + `MediaStoreStampSaver`) **identik byte-per-byte** dengan file harness T-206 untuk seluruh 19 kasus (SHA-256 dibandingkan satu per satu: 19 sama, 0 berbeda). Karena itu contact sheet di §6 mewakili file final.

| id | Sampel | Ekspor (px) | Ukuran (byte) |
|---|---|---|---|
| `ktp_contoh_jpg` | `ktp_contoh.jpg` | 1200×1600 | 506.880 |
| `kk_contoh_jpg` | `kk_contoh.jpg` | 1600×1100 | 539.488 |
| `dokumen_gelap_jpg` | `dokumen_gelap.jpg` | 1200×1600 | 511.339 |
| `dokumen_putih_jpg` | `dokumen_putih.jpg` | 1200×1600 | 518.200 |
| `kamera_tegak_jpg` | `kamera_tegak.jpg` | 1600×1200 | 516.394 |
| `exif_rot90_jpg` | `exif_rot90.jpg` | 1600×1200 | 516.460 |
| `exif_rot180_jpg` | `exif_rot180.jpg` | 1600×1200 | 516.426 |
| `exif_rot270_jpg` | `exif_rot270.jpg` | 1600×1200 | 516.356 |
| `transparan_png` | `transparan.png` | 900×1200 | 269.110 |
| `transparan_webp` | `transparan.webp` | 900×1200 | 267.731 |
| `kecil_800x600_jpg` | `kecil_800x600.jpg` | 800×600 | 157.636 |
| `kotak_1000x1000_jpg` | `kotak_1000x1000.jpg` | 1000×1000 | 307.015 |
| `besar_8000x6000_jpg` | `besar_8000x6000.jpg` | 4096×3072 | 2.440.853 |
| `lebar_3000x1000_jpg` | `lebar_3000x1000.jpg` | 3000×1000 | 802.209 |
| `tinggi_1000x3000_jpg` | `tinggi_1000x3000.jpg` | 1000×3000 | 807.674 |
| `mini_64x64_png` | `mini_64x64.png` | 64×64 | 2.435 |
| `animasi_gif` | `animasi.gif` | 480×360 | 55.305 |
| `panjang_60W_ktp` | `ktp_contoh.jpg` (60×`W` kedua kolom) | 1200×1600 | 661.920 |
| `tanda_baca_kk` | `kk_contoh.jpg` (tanda baca campuran) | 1600×1100 | 554.764 |

Catatan sampel:

- **EXIF 90°/180°/270°** tampil tegak (uji `realExportPipelineHandlesEverySampleClassWithCleanMetadataAndUntouchedSources` memeriksa kecerahan sudut kiri-atas vs kanan-bawah; `ringkas-exif-rot90.jpg`).
- **PNG/WEBP transparan** dikomposit di atas latar putih (sudut ekspor > 240 di semua kanal; `ringkas-transparan-png.jpg`).
- **GIF** memakai frame pertama (sudut merah).
- **8000×6000** dibatasi ke 4096×3072 tanpa upscale; **64×64** tidak di-upscale.
- **`rusak.jpg`** sengaja rusak dan bukan bagian matriks render; kegagalan decode-nya diuji di `ImagePipelineInstrumentedTest`.
- Semua file ekspor final lolos `assertNoMetadata` (tanpa Exif/XMP/GPS/Photoshop IRB; orientasi tidak ada/normal), RGB opaque, dan baris MediaStore `Pictures/StempelDokumen/` + `image/jpeg` + `is_pending=0`.

## 6. Contact sheet & artefak tinjau

Semua di `docs/qa/evidence/kalibrasi/`:

| Berkas | Isi |
|---|---|
| `contact-sheet-ekspor.jpg` | 19 file ekspor JPEG 92 (sisi terpanjang ≤4096 px) |
| `contact-sheet-pratinjau.jpg` | 19 bitmap pratinjau PNG lossless (≤1600 px) |
| `contact-sheet-chat.jpg` | 19 file ekspor setelah simulasi chat: 1280 px + JPEG q70 |
| `contact-sheet-crop6.jpg` | 19 file ekspor setelah crop 6% setiap tepi |
| `100-ktp-ekspor.jpg`, `100-ktp-pratinjau.png` | Potongan 100% kartu KTP (NIK, Nama, TTL, Alamat) |
| `100-kk-ekspor.jpg` | Potongan 100% tabel KK |
| `100-dokumen-putih-ekspor.jpg`, `100-dokumen-gelap-ekspor.jpg` | Potongan 100% pita teks dokumen putih & gelap |
| `100-panjang-60W-ekspor.jpg`, `100-tanda-baca-ekspor.jpg` | Potongan 100% input panjang & tanda baca |
| `100-chat-ktp.jpg`, `100-chat-kk.jpg` | Potongan 100% file terkompresi chat (KTP, KK) |
| `ringkas-exif-rot90.jpg`, `ringkas-transparan-png.jpg` | Ringkasan hasil orientasi EXIF & transparansi |

## 7. Keterbatasan yang diakui

- Pengujian ini **tidak membuktikan kekebalan terhadap inpainting atau penghapusan berbasis AI**. Stempel dirancang *sulit* dihapus tanpa merusak dokumen, bukan mustahil. Aplikasi tidak pernah mengklaim "kebal edit".
- Crop 6% membuang pita bingkai (memang berada di 5.5% tepi), tetapi kedua lapis teks diagonal tetap ada di seluruh area yang tersisa.
- Seluruh pengujian dilakukan pada **AVD API 36.1** (emulator), bukan perangkat fisik.
- Penilaian keterbacaan L1–L3 adalah **inspeksi visual manusia atas potongan 100%** yang disimpan sebagai bukti; gerbang hardening H1–H2 adalah **pemeriksaan piksel programatik** pada JPEG final.

## 8. Sign-off

| Peran | Nama | Tanggal | Status |
|---|---|---|---|
| QA kalibrasi & hardening (T-206) | Build agent — QA otomatis | 30 Desember 2026 | **DISETUJUI** — gerbang L1–L3 & H1–H4 lulus; nilai final terkunci di `WatermarkStyle.kt` |
| QA visual final (T-505) | Build agent — QA otomatis | 30 Desember 2026 | **DISETUJUI** — 19/19 file ekspor final identik byte dengan harness; tidak ada regresi keterbacaan/hardening; nilai kode = nilai tercatat |
